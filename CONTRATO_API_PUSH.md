# Contrato para el push (servidor Ronda)

Lo que necesita la app para que el aviso llegue al instante. Todo lo demás de la
API queda igual.

## 1. Guardar el teléfono

`POST /dispositivo`
- Cabecera: `Authorization: Bearer <token>` (el mismo de siempre).
- Cuerpo: `{"id": "<identificador de FCM>"}`. Es un texto largo (150-200 caracteres),
  no un número. Un usuario puede tener varios teléfonos.
- Respuesta: `200 {"ok": true}`.
- Se puede llamar muchas veces con el mismo id: no duplica.

`DELETE /dispositivo`
- Cabecera: `Authorization: Bearer <token>`.
- Borra todos los teléfonos de ese usuario (se usa al cerrar sesión).

Tabla nueva sugerida (D1):

```sql
CREATE TABLE dispositivos (
  usuario_id INTEGER NOT NULL,
  id TEXT NOT NULL,
  creado INTEGER NOT NULL,
  PRIMARY KEY (usuario_id, id)
);
```

## 2. Mandar el aviso

Cuando entra un mensaje (`POST /mensajes` y el de grupos), después de guardarlo y
antes de responder, mandar un push a los teléfonos de cada destinatario que no sea
el autor. En grupos, a todos los miembros menos el autor.

- Endpoint: `POST https://fcm.googleapis.com/v1/projects/<proyecto>/messages:send`
- Autorización: `Bearer <token de acceso OAuth2>` sacado de la cuenta de servicio
  del proyecto de Firebase (JWT RS256 firmado con la clave privada; el Worker lo
  puede firmar con WebCrypto, `crypto.subtle.sign` con `RSASSA-PKCS1-v1_5`).
  El token vale una hora: conviene guardarlo en memoria y renovarlo.
- Cuerpo: mensaje **solo de datos**, sin `notification`, para que la app decida:

```json
{
  "message": {
    "token": "<id del teléfono>",
    "data": {"tipo": "mensaje"},
    "android": {"priority": "high"}
  }
}
```

- `priority: high` es lo que despierta el teléfono cuando la app está dormida.
- Si FCM responde 404 `UNREGISTERED` o 400 `INVALID_ARGUMENT`, borrar ese id de
  `dispositivos`.
- El envío no puede demorar la respuesta del mensaje: mandarlo después de
  contestar (o con `ctx.waitUntil`).

## 3. Lo que NO cambia

- El sondeo de la app sigue existiendo como respaldo.
- Los mensajes no viajan por el push: el push solo avisa que hay algo nuevo.
