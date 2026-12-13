# Push en el servidor

`fcm.js` es el módulo que manda los avisos. No necesita dependencias: firma la
cuenta de servicio con WebCrypto (el Worker ya lo trae).

## Cargar los secretos (una vez)

Del archivo JSON de la cuenta de servicio del proyecto de Firebase:

```
wrangler secret put FCM_PROYECTO       # project_id
wrangler secret put FCM_CLIENTE_EMAIL  # client_email
wrangler secret put FCM_CLAVE_PRIVADA  # private_key (el PEM completo)
```

La clave privada es un secreto: va como secret del Worker, nunca en el código ni
en un mensaje.

## Rutas nuevas

- `POST /dispositivo` con `{"id": "<id de FCM>"}` y `Authorization: Bearer <token>`
  → guarda el teléfono del usuario en la tabla `dispositivos`.
- `DELETE /dispositivo` con el mismo encabezado → borra todos los teléfonos de
  ese usuario (se usa al cerrar sesión).

```sql
CREATE TABLE IF NOT EXISTS dispositivos (
  usuario_id INTEGER NOT NULL,
  id TEXT NOT NULL,
  creado INTEGER NOT NULL,
  PRIMARY KEY (usuario_id, id)
);
```

## Mandar el aviso al entrar un mensaje

Después de guardar el mensaje y de contestar al que lo mandó:

```js
import { enviarAviso } from "./fcm.js";

// destinatarios: los ids de los teléfonos de quienes tienen que recibirlo
const resultado = await enviarAviso(env, destinatarios, { tipo: "mensaje" });
for (const muerto of resultado.muertos) {
  await env.DB.prepare("DELETE FROM dispositivos WHERE id = ?").bind(muerto).run();
}
```

Conviene envolverlo en `ctx.waitUntil(...)` para no demorar la respuesta del
mensaje. Si el push falla, el mensaje igual quedó guardado y la app lo baja con
su revisión de siempre: el aviso es un extra, no el camino.
