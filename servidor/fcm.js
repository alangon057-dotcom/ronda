/**
 * Avisos al instante para el Worker de Ronda (Firebase Cloud Messaging, API v1).
 *
 * No necesita ninguna librería: la cuenta de servicio se firma con WebCrypto,
 * que es lo que el Worker ya trae.
 *
 * Secretos que hay que cargar en el Worker (wrangler secret put):
 *   FCM_PROYECTO         id del proyecto de Firebase, por ejemplo "ronda-push"
 *   FCM_CLIENTE_EMAIL    client_email de la cuenta de servicio
 *   FCM_CLAVE_PRIVADA    private_key de la cuenta de servicio, tal cual viene (PEM)
 *
 * Uso, después de guardar un mensaje:
 *   ctx.waitUntil(enviarAviso(env, tokensDeLosDestinatarios, { tipo: "mensaje" }));
 */

const URL_TOKEN = "https://oauth2.googleapis.com/token";
const ALCANCE = "https://www.googleapis.com/auth/firebase.messaging";

// El token de acceso vale una hora: se guarda mientras el proceso viva.
let cache = { token: null, vence: 0 };

function base64url(bytes) {
  const b = new Uint8Array(bytes);
  let texto = "";
  for (let i = 0; i < b.length; i++) {
    texto += String.fromCharCode(b[i]);
  }
  return btoa(texto).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function textoBase64url(texto) {
  return base64url(new TextEncoder().encode(texto));
}

/** Convierte el PEM de la cuenta de servicio en bytes que WebCrypto entiende. */
export function pemAClave(pem) {
  const limpio = String(pem).replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const binario = atob(limpio);
  const bytes = new Uint8Array(binario.length);
  for (let i = 0; i < binario.length; i++) {
    bytes[i] = binario.charCodeAt(i);
  }
  return bytes.buffer;
}

/** El JWT que Google pide para cambiar por un token de acceso (RS256). */
export async function firmarJWT(clienteEmail, clavePrivadaPem, ahoraSegundos) {
  const ahora = ahoraSegundos || Math.floor(Date.now() / 1000);
  const cabecera = textoBase64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const cuerpo = textoBase64url(JSON.stringify({
    iss: clienteEmail,
    scope: ALCANCE,
    aud: URL_TOKEN,
    iat: ahora,
    exp: ahora + 3600,
  }));
  const sinFirma = cabecera + "." + cuerpo;
  const clave = await crypto.subtle.importKey(
    "pkcs8",
    pemAClave(clavePrivadaPem),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const firma = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    clave,
    new TextEncoder().encode(sinFirma),
  );
  return sinFirma + "." + base64url(firma);
}

/** Token de acceso para mandar avisos. Se reusa hasta que esté por vencer. */
export async function tokenAcceso(env, ahoraSegundos) {
  const ahora = ahoraSegundos || Math.floor(Date.now() / 1000);
  if (cache.token && cache.vence - 120 > ahora) {
    return cache.token;
  }
  const jwt = await firmarJWT(env.FCM_CLIENTE_EMAIL, env.FCM_CLAVE_PRIVADA, ahora);
  const respuesta = await fetch(URL_TOKEN, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: jwt,
    }),
  });
  if (!respuesta.ok) {
    throw new Error("No pude pedir el token de FCM: " + respuesta.status);
  }
  const datos = await respuesta.json();
  cache = {
    token: datos.access_token,
    vence: ahora + (datos.expires_in || 3600),
  };
  return cache.token;
}

/**
 * Manda el aviso a una lista de teléfonos. Devuelve los que ya no sirven
 * (el usuario desinstaló o cambió de teléfono) para borrarlos de la base.
 *
 * El aviso va solo de datos, sin "notification": la app decide qué hacer.
 */
export async function enviarAviso(env, tokens, datos) {
  const salida = { enviados: 0, muertos: [], errores: [] };
  if (!tokens || tokens.length === 0) {
    return salida;
  }
  const token = await tokenAcceso(env);
  const url = "https://fcm.googleapis.com/v1/projects/" + env.FCM_PROYECTO + "/messages:send";
  for (const destino of tokens) {
    const cuerpo = JSON.stringify({
      message: {
        token: destino,
        data: datos || { tipo: "mensaje" },
        android: { priority: "high" },
      },
    });
    let respuesta;
    try {
      respuesta = await fetch(url, {
        method: "POST",
        headers: {
          "Authorization": "Bearer " + token,
          "Content-Type": "application/json",
        },
        body: cuerpo,
      });
    } catch (e) {
      salida.errores.push(String(e));
      continue;
    }
    if (respuesta.ok) {
      salida.enviados++;
      continue;
    }
    const detalle = await respuesta.text();
    // 404 UNREGISTERED / 400 INVALID_ARGUMENT: ese teléfono ya no existe.
    if (respuesta.status === 404 || detalle.includes("UNREGISTERED") || detalle.includes("INVALID_ARGUMENT")) {
      salida.muertos.push(destino);
    } else {
      salida.errores.push(respuesta.status + " " + detalle.slice(0, 200));
    }
  }
  return salida;
}

/** Solo para las pruebas: limpia el token guardado. */
export function olvidarToken() {
  cache = { token: null, vence: 0 };
}
