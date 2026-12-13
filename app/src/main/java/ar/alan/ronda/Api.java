package ar.alan.ronda;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLConnection;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLException;

/**
 * Cliente de la API de Ronda 0.5.
 *
 * Validación de certificados: la de Android, sin tocar nada. No se reemplaza
 * el SSLSocketFactory ni el HostnameVerifier, así que rechaza certificados
 * desconocidos, vencidos o de otro nombre de host.
 *
 * Los errores salen como Error, con un detalle técnico, el código que manda el
 * servidor y una frase corta pensada para decirse en voz alta.
 */
public class Api {

    public static class Error extends Exception {
        public final String corto;
        public final String codigo;
        public final int http;

        public Error(String detalle, String corto) {
            this(detalle, corto, "", 0);
        }

        public Error(String detalle, String corto, String codigo, int http) {
            super(detalle);
            this.corto = corto;
            this.codigo = codigo == null ? "" : codigo;
            this.http = http;
        }

        /** 401: el token no vale más, hay que volver a entrar. */
        public boolean sinSesion() {
            return http == 401;
        }
    }

    public static class Usuario {
        public long id;
        public String nombre = "";
        public boolean admin = false;
        public boolean yo = false;
        /** Presencia: true si el último latido fue hace menos de tres minutos. */
        public boolean enLinea = false;
        /** Cuándo mandó el último latido, en milisegundos. 0 si nunca. */
        public long ultimoLatido = 0;
    }

    /** Alguien que bloqueé. */
    public static class Bloqueado {
        public long id;
        public String nombre = "";
        public long creado = 0;
    }

    /** Un bloqueo visto por el administrador: quién bloqueó a quién. */
    public static class Bloqueo {
        public long creado = 0;
        public long deId = 0;
        public String deNombre = "";
        public long aId = 0;
        public String aNombre = "";
    }

    /** Lo que el servidor sabe de una conversación: último mensaje y hasta dónde leyó. */
    public static class NoLeido {
        /** El otro usuario, o el id del grupo. */
        public long clave;
        public String nombre = "";
        public boolean mundial = false;
        public long ultimoId = 0;
        public long leidoHasta = 0;
        public int noLeidos = 0;
    }

    public static class NoLeidos {
        public int total = 0;
        public long ahora = 0;
        public List<NoLeido> privados = new ArrayList<NoLeido>();
        public List<NoLeido> grupos = new ArrayList<NoLeido>();

        public NoLeido privadoCon(long id) {
            for (int i = 0; i < privados.size(); i++) {
                if (privados.get(i).clave == id) {
                    return privados.get(i);
                }
            }
            return null;
        }

        public NoLeido grupoCon(long id) {
            for (int i = 0; i < grupos.size(); i++) {
                if (grupos.get(i).clave == id) {
                    return grupos.get(i);
                }
            }
            return null;
        }
    }

    public static class Grupo {
        public long id;
        public String nombre = "";
        public boolean mundial = false;
        public long creador = 0;
        public boolean creadorYo = false;
        public int miembros = 0;
    }

    public static class Miembro {
        public boolean yaEstaba = false;
        public String nombre = "";
    }

    public static class Entrada {
        public Usuario usuario = new Usuario();
        public String token = "";
        public boolean nombreAsignado = false;
    }

    /** Frase corta de cualquier error, incluso de los que no son de acá. */
    public static String corto(Exception e) {
        if (e instanceof Error) {
            return ((Error) e).corto;
        }
        return "No pude conectar con el servidor.";
    }

    private static String base() {
        String s = Config.URL_SERVIDOR == null ? "" : Config.URL_SERVIDOR.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    public static boolean hayServidorConfigurado() {
        String s = base();
        return s.startsWith("https://") && !s.contains("example");
    }

    public static boolean hayRed(Context contexto) {
        try {
            ConnectivityManager gestor = (ConnectivityManager) contexto.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (gestor == null) {
                return false;
            }
            NetworkInfo red = gestor.getActiveNetworkInfo();
            return red != null && red.isConnected();
        } catch (Exception e) {
            return false;
        }
    }

    // ---------- cuentas ----------

    public static Entrada registro(String nombre, String clave) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("nombre", nombre);
            cuerpo.put("clave", clave);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el pedido.", "", 0);
        }
        return entradaDe(pedir("POST", "/registro", "", cuerpo));
    }

    public static Entrada login(String nombre, String clave) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("nombre", nombre);
            cuerpo.put("clave", clave);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el pedido.", "", 0);
        }
        return entradaDe(pedir("POST", "/login", "", cuerpo));
    }

    private static Entrada entradaDe(JSONObject respuesta) {
        Entrada e = new Entrada();
        JSONObject u = respuesta.optJSONObject("usuario");
        if (u != null) {
            e.usuario.id = u.optLong("id", 0);
            e.usuario.nombre = u.optString("nombre", "");
            e.usuario.admin = u.optBoolean("admin", false);
        }
        e.token = respuesta.optString("token", "");
        e.nombreAsignado = respuesta.optBoolean("nombre_asignado", false);
        return e;
    }

    public static Usuario yo(String token) throws Error {
        JSONObject respuesta = pedir("GET", "/yo", token, null);
        JSONObject u = respuesta.optJSONObject("usuario");
        Usuario usuario = new Usuario();
        if (u != null) {
            usuario.id = u.optLong("id", 0);
            usuario.nombre = u.optString("nombre", "");
            usuario.admin = u.optBoolean("admin", false);
            usuario.yo = true;
        }
        return usuario;
    }

    public static List<Usuario> usuarios(String token) throws Error {
        JSONObject respuesta = pedir("GET", "/usuarios", token, null);
        List<Usuario> lista = new ArrayList<Usuario>();
        JSONArray a = respuesta.optJSONArray("usuarios");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                Usuario u = new Usuario();
                u.id = o.optLong("id", 0);
                u.nombre = o.optString("nombre", "");
                u.yo = o.optBoolean("yo", false);
                u.admin = o.optBoolean("admin", false);
                u.enLinea = o.optBoolean("en_linea", false);
                u.ultimoLatido = o.optLong("ultimo_latido", 0L);
                lista.add(u);
            }
        }
        return lista;
    }

    // ---------- mensajes ----------

    public static List<Mensaje> mensajes(String token, long con, long desde, int limite) throws Error {
        String ruta = "/mensajes?con=" + con + "&desde=" + desde + "&limite=" + limite;
        JSONObject respuesta = pedir("GET", ruta, token, null);
        return mensajesDe(respuesta);
    }

    public static Mensaje enviarTexto(String token, long para, String texto) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("para", para);
            cuerpo.put("tipo", "texto");
            cuerpo.put("texto", texto);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el mensaje.", "", 0);
        }
        return mensajeDe(pedir("POST", "/mensajes", token, cuerpo));
    }

    public static Mensaje enviarAudio(String token, long para, byte[] audio, int duracionMs) throws Error {
        String base64 = Base64.encodeToString(audio, Base64.NO_WRAP);
        if (base64.length() > Config.MAX_AUDIO_BASE64) {
            throw new Error("audio largo", "El mensaje de voz quedó demasiado largo.", "audio_largo", 413);
        }
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("para", para);
            cuerpo.put("tipo", "audio");
            cuerpo.put("audio", base64);
            cuerpo.put("duracion", duracionMs);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el mensaje de voz.", "", 0);
        }
        return mensajeDe(pedir("POST", "/mensajes", token, cuerpo));
    }

    private static Mensaje mensajeDe(JSONObject respuesta) {
        JSONObject o = respuesta.optJSONObject("mensaje");
        if (o == null) {
            o = respuesta;
        }
        return Mensaje.desdeJson(o);
    }

    // ---------- grupos ----------

    public static List<Grupo> grupos(String token) throws Error {
        JSONObject respuesta = pedir("GET", "/grupos", token, null);
        List<Grupo> lista = new ArrayList<Grupo>();
        JSONArray a = respuesta.optJSONArray("grupos");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null) {
                    lista.add(grupoDe(o));
                }
            }
        }
        return lista;
    }

    private static Grupo grupoDe(JSONObject o) {
        Grupo g = new Grupo();
        g.id = o.optLong("id", 0);
        g.nombre = o.optString("nombre", "");
        g.mundial = o.optBoolean("mundial", false);
        g.creador = o.optLong("creador", 0);
        g.creadorYo = o.optBoolean("creador_yo", false);
        g.miembros = o.optInt("miembros", 0);
        return g;
    }

    public static Grupo crearGrupo(String token, String nombre) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("nombre", nombre);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el pedido.", "", 0);
        }
        JSONObject respuesta = pedir("POST", "/grupos", token, cuerpo);
        JSONObject g = respuesta.optJSONObject("grupo");
        return g == null ? new Grupo() : grupoDe(g);
    }

    public static Miembro sumarMiembro(String token, long grupo, String nombre) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("nombre", nombre);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el pedido.", "", 0);
        }
        JSONObject respuesta = pedir("POST", "/grupos/" + grupo + "/miembros", token, cuerpo);
        Miembro m = new Miembro();
        m.yaEstaba = respuesta.optBoolean("ya_estaba", false);
        JSONObject u = respuesta.optJSONObject("usuario");
        if (u != null) {
            m.nombre = u.optString("nombre", "");
        }
        return m;
    }

    public static void salirGrupo(String token, long grupo) throws Error {
        pedir("POST", "/grupos/" + grupo + "/salir", token, new JSONObject());
    }

    public static void expulsarMiembro(String token, long grupo, String nombre) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("nombre", nombre);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el pedido.", "", 0);
        }
        pedir("POST", "/grupos/" + grupo + "/expulsar", token, cuerpo);
    }

    public static void borrarGrupo(String token, long grupo) throws Error {
        pedir("DELETE", "/grupos/" + grupo, token, null);
    }

    public static List<Mensaje> mensajesGrupo(String token, long grupo, long desde, int limite) throws Error {
        String ruta = "/grupos/" + grupo + "/mensajes?desde=" + desde + "&limite=" + limite;
        JSONObject respuesta = pedir("GET", ruta, token, null);
        return mensajesDe(respuesta);
    }

    public static Mensaje enviarTextoGrupo(String token, long grupo, String texto) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("tipo", "texto");
            cuerpo.put("texto", texto);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el mensaje.", "", 0);
        }
        return mensajeDe(pedir("POST", "/grupos/" + grupo + "/mensajes", token, cuerpo));
    }

    public static Mensaje enviarAudioGrupo(String token, long grupo, byte[] audio, int duracionMs) throws Error {
        String base64 = Base64.encodeToString(audio, Base64.NO_WRAP);
        if (base64.length() > Config.MAX_AUDIO_BASE64) {
            throw new Error("audio largo", "El mensaje de voz quedó demasiado largo.", "audio_largo", 413);
        }
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("tipo", "audio");
            cuerpo.put("audio", base64);
            cuerpo.put("duracion", duracionMs);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el mensaje de voz.", "", 0);
        }
        return mensajeDe(pedir("POST", "/grupos/" + grupo + "/mensajes", token, cuerpo));
    }

    private static List<Mensaje> mensajesDe(JSONObject respuesta) {
        List<Mensaje> lista = new ArrayList<Mensaje>();
        JSONArray a = respuesta.optJSONArray("mensajes");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null) {
                    lista.add(Mensaje.desdeJson(o));
                }
            }
        }
        return lista;
    }

    // ---------- no leídos ----------

    public static NoLeidos noleidos(String token) throws Error {
        JSONObject respuesta = pedir("GET", "/noleidos", token, null);
        NoLeidos n = new NoLeidos();
        n.total = respuesta.optInt("total", 0);
        n.ahora = respuesta.optLong("ahora", 0L);
        JSONArray p = respuesta.optJSONArray("privados");
        if (p != null) {
            for (int i = 0; i < p.length(); i++) {
                JSONObject o = p.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                NoLeido x = new NoLeido();
                x.clave = o.optLong("con", 0L);
                x.nombre = o.optString("nombre", "");
                x.ultimoId = o.optLong("ultimo_id", 0L);
                x.leidoHasta = o.optLong("leido_hasta", 0L);
                x.noLeidos = o.optInt("no_leidos", 0);
                n.privados.add(x);
            }
        }
        JSONArray g = respuesta.optJSONArray("grupos");
        if (g != null) {
            for (int i = 0; i < g.length(); i++) {
                JSONObject o = g.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                NoLeido x = new NoLeido();
                x.clave = o.optLong("grupo", 0L);
                x.nombre = o.optString("nombre", "");
                x.mundial = o.optBoolean("mundial", false);
                x.ultimoId = o.optLong("ultimo_id", 0L);
                x.leidoHasta = o.optLong("leido_hasta", 0L);
                x.noLeidos = o.optInt("no_leidos", 0);
                n.grupos.add(x);
            }
        }
        return n;
    }

    /** Marca leído hasta ese id. El servidor nunca retrocede. */
    public static void marcarLeido(String token, boolean grupo, long clave, long hasta) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put(grupo ? "grupo" : "privado", clave);
            cuerpo.put("hasta", hasta);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el pedido.", "", 0);
        }
        pedir("POST", "/leido", token, cuerpo);
    }

    // ---------- vaciar una conversación (solo para mí) ----------

    /** Marca hasta qué mensaje ya no quiero ver nada. Al otro no le cambia nada. */
    public static void limpiar(String token, boolean grupo, long clave, long hasta) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put(grupo ? "grupo" : "privado", clave);
            cuerpo.put("hasta", hasta);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el pedido.", "", 0);
        }
        pedir("POST", "/limpiar", token, cuerpo);
    }

    // ---------- bloqueos ----------

    public static List<Bloqueado> bloqueados(String token) throws Error {
        JSONObject respuesta = pedir("GET", "/bloqueados", token, null);
        List<Bloqueado> lista = new ArrayList<Bloqueado>();
        JSONArray a = respuesta.optJSONArray("bloqueados");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                Bloqueado b = new Bloqueado();
                b.id = o.optLong("id", 0L);
                b.nombre = o.optString("nombre", "");
                b.creado = o.optLong("creado", 0L);
                lista.add(b);
            }
        }
        return lista;
    }

    /** Si yo tengo bloqueada a esa persona. Sirve para explicar bien el 403. */
    public static boolean esBloqueadoMio(String token, long id) {
        try {
            List<Bloqueado> lista = bloqueados(token);
            for (int i = 0; i < lista.size(); i++) {
                if (lista.get(i).id == id) {
                    return true;
                }
            }
        } catch (Exception ignorada) {
        }
        return false;
    }

    /** Devuelve true si ya estaba bloqueada. */
    public static boolean bloquear(String token, String nombre) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("nombre", nombre);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el pedido.", "", 0);
        }
        JSONObject respuesta = pedir("POST", "/bloquear", token, cuerpo);
        return respuesta.optBoolean("ya_estaba", false);
    }

    public static void desbloquear(String token, String nombre) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("nombre", nombre);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el pedido.", "", 0);
        }
        pedir("POST", "/desbloquear", token, cuerpo);
    }

    /** Todos los bloqueos del sistema, solo para el administrador. */
    public static List<Bloqueo> bloqueosAdmin(String token) throws Error {
        JSONObject respuesta = pedir("GET", "/admin/bloqueos", token, null);
        List<Bloqueo> lista = new ArrayList<Bloqueo>();
        JSONArray a = respuesta.optJSONArray("bloqueos");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                Bloqueo b = new Bloqueo();
                b.creado = o.optLong("creado", 0L);
                JSONObject de = o.optJSONObject("de");
                if (de != null) {
                    b.deId = de.optLong("id", 0L);
                    b.deNombre = de.optString("nombre", "");
                }
                JSONObject para = o.optJSONObject("a");
                if (para != null) {
                    b.aId = para.optLong("id", 0L);
                    b.aNombre = para.optString("nombre", "");
                }
                lista.add(b);
            }
        }
        return lista;
    }

    /** Deshace un bloqueo ajeno: solo administrador. */
    public static void desbloquearAdmin(String token, String de, String a) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("de", de);
            cuerpo.put("a", a);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el pedido.", "", 0);
        }
        pedir("POST", "/admin/desbloquear", token, cuerpo);
    }

    // ---------- presencia ----------

    /** Un latido: dice que la app está abierta. No importa la respuesta. */
    public static void latido(String token) throws Error {
        pedir("POST", "/latido", token, new JSONObject());
    }

    // ---------- push ----------

    /** Le dice al servidor cuál es este teléfono, para que el aviso le llegue al instante. */
    public static void registrarDispositivo(String token, String idPush) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("id", idPush);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el pedido.", "", 0);
        }
        pedir("POST", "/dispositivo", token, cuerpo);
    }

    /** Le avisa al servidor que este teléfono ya no quiere avisos (al cerrar sesión). */
    public static void olvidarDispositivo(String token) throws Error {
        pedir("DELETE", "/dispositivo", token, null);
    }

    // ---------- administración ----------

    /** Borra la cuenta de alguien. Sus mensajes quedan, marcados como de cuenta borrada. */
    public static void borrarUsuario(String token, String nombre) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("nombre", nombre);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el pedido.", "", 0);
        }
        pedir("POST", "/admin/borrar-usuario", token, cuerpo);
    }

    public static void resetClave(String token, String nombre, String claveNueva) throws Error {
        JSONObject cuerpo = new JSONObject();
        try {
            cuerpo.put("nombre", nombre);
            cuerpo.put("clave_nueva", claveNueva);
        } catch (Exception e) {
            throw new Error("cuerpo", "No pude armar el pedido.", "", 0);
        }
        pedir("POST", "/admin/clave", token, cuerpo);
    }

    // ---------- red ----------

    private static JSONObject pedir(String metodo, String ruta, String token, JSONObject cuerpo) throws Error {
        if (!hayServidorConfigurado()) {
            throw new Error("Falta la dirección del servidor.", "Todavía no hay servidor configurado.", "", 0);
        }
        URL url;
        try {
            url = new URL(base() + ruta);
        } catch (Exception e) {
            throw new Error("Dirección inválida: " + e.getMessage(),
                    "La dirección del servidor está mal escrita.", "", 0);
        }
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new Error("La dirección no es https.",
                    "La dirección del servidor tiene que empezar con https.", "", 0);
        }
        HttpsURLConnection https;
        try {
            URLConnection conexion = url.openConnection();
            if (!(conexion instanceof HttpsURLConnection)) {
                throw new Error("La conexión no es HTTPS.", "La conexión no es segura.", "", 0);
            }
            https = (HttpsURLConnection) conexion;
            https.setConnectTimeout(15000);
            https.setReadTimeout(30000);
            https.setRequestMethod(metodo);
            https.setRequestProperty("Accept", "application/json");
            if (token != null && token.length() > 0) {
                https.setRequestProperty("Authorization", "Bearer " + token);
            }
            if (cuerpo != null) {
                byte[] datos = cuerpo.toString().getBytes("UTF-8");
                https.setDoOutput(true);
                https.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                https.setFixedLengthStreamingMode(datos.length);
                OutputStream salida = https.getOutputStream();
                salida.write(datos);
                salida.flush();
                salida.close();
            }
            int codigo = https.getResponseCode();
            if (https.getCipherSuite() == null) {
                throw new Error("La conexión no quedó cifrada.", "La conexión no quedó cifrada.", "", 0);
            }
            String texto;
            if (codigo >= 400) {
                texto = leer(https.getErrorStream());
                throw errorDelServidor(texto, codigo);
            }
            texto = leer(https.getInputStream());
            if (texto == null || texto.trim().length() == 0) {
                throw new Error("Respuesta vacía.", "El servidor respondió vacío.", "", codigo);
            }
            try {
                return new JSONObject(texto);
            } catch (Exception e) {
                throw new Error("Respuesta no JSON: " + e.getMessage(),
                        "El servidor respondió algo que no entiendo.", "", codigo);
            }
        } catch (Error e) {
            throw e;
        } catch (SSLException e) {
            throw new Error("Certificado TLS: " + e.getMessage(),
                    "El certificado del servidor no es válido.", "", 0);
        } catch (UnknownHostException e) {
            throw new Error("No existe el host: " + e.getMessage(),
                    "No encuentro el servidor. Revisá la conexión.", "", 0);
        } catch (SocketTimeoutException e) {
            throw new Error("Tiempo agotado: " + e.getMessage(),
                    "El servidor no respondió a tiempo.", "", 0);
        } catch (IOException e) {
            throw new Error("Error de red: " + e.getMessage(),
                    "No pude conectar con el servidor. Revisá la conexión.", "", 0);
        } catch (Exception e) {
            throw new Error("Error inesperado: " + e.getMessage(),
                    "No pude conectar con el servidor.", "", 0);
        }
    }

    /** Arma el error con el código y el mensaje que manda el servidor. */
    private static Error errorDelServidor(String cuerpo, int codigo) {
        String codigoError = "";
        String mensaje = "";
        try {
            JSONObject o = new JSONObject(cuerpo == null ? "" : cuerpo);
            codigoError = o.optString("error", "");
            mensaje = o.optString("mensaje", "");
        } catch (Exception ignorada) {
        }
        String corto;
        if (mensaje != null && mensaje.length() > 0) {
            corto = mensaje;
        } else if (codigo == 401) {
            corto = "Hay que volver a entrar con el nombre y la clave.";
        } else if (codigo >= 500) {
            corto = "El servidor está fallando. Probá de nuevo en un rato.";
        } else {
            corto = "El servidor rechazó el pedido (" + codigo + ").";
        }
        return new Error("HTTP " + codigo + " " + codigoError, corto, codigoError, codigo);
    }

    private static String leer(InputStream entrada) throws Exception {
        if (entrada == null) {
            return "";
        }
        ByteArrayOutputStream acumulador = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int leidos;
        while ((leidos = entrada.read(buffer)) != -1) {
            acumulador.write(buffer, 0, leidos);
        }
        entrada.close();
        return new String(acumulador.toByteArray(), "UTF-8");
    }
}
