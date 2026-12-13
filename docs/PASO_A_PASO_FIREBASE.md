# Paso a paso: proyecto de Firebase para Ronda

Todo esto necesita la sesión de Google de Alan en el navegador (la clave queda en
la caja fuerte). No cuesta plata: FCM entra en el plan Spark y no pide tarjeta.

## 1. Crear el proyecto

1. Abrir `https://console.firebase.google.com/` con la cuenta `alangon057@gmail.com`.
2. "Crear un proyecto" (o "Add project").
   - Nombre: **Ronda**
   - Id: **ronda-push** (si está tomado, `ronda-chat`)
   - Google Analytics: **no** (no hace falta para el push; se puede sumar después).
3. Crear. Esperar a que termine y entrar al proyecto.

## 2. Registrar las dos apps Android

En la pantalla del proyecto, "Agregar app" → Android:

1. Nombre de paquete: `ar.alan.ronda.prueba` (la de prueba). Apodo: "Ronda prueba".
2. Repetir con `ar.alan.ronda` (la real, para cuando la migración sea la de todos).

No hace falta cargar huella SHA-1: FCM no la usa.

## 3. Sacar los cuatro datos de la app

De la pantalla de cada app y de "Configuración del proyecto → General":

| Dato en Config.java | Dónde está |
| --- | --- |
| `FCM_PROYECTO` | `project_id` (Configuración del proyecto → General) |
| `FCM_APP_ID` | `mobilesdk_app_id` (la pantalla de la app, o el `google-services.json`) |
| `FCM_API_KEY` | `current_key` / `apiKey` |
| `FCM_REMITENTE` | "Número del proyecto" (`project_number`), el mismo para las dos apps |

## 4. Cuenta de servicio para que el Worker pueda mandar

1. Configuración del proyecto → **Cuentas de servicio**.
2. "Generar nueva clave privada" → baja un JSON.
3. De ese JSON salen los tres secretos del Worker: `project_id`,
   `client_email` y `private_key`.

**La clave privada no viaja por ningún mensaje.** Se carga directo en el panel de
Cloudflare como secret del Worker (`FCM_PROYECTO`, `FCM_CLIENTE_EMAIL`,
`FCM_CLAVE_PRIVADA`), desde el navegador. Si el agente del servidor prefiere
cargarla él, el archivo se le pasa por un canal que no sea un mensaje.

## 5. Cerrar el círculo

1. Poner los cuatro datos en `Config.java` de la rama `gradle-fcm`.
2. Compilar, verificar el APK (paquete, versionCode, clases, firma) y pasarlo.
3. `GET /salud` del Worker tiene que decir `"push": true`.
4. Probar con el plan de `docs/PRUEBAS_PUSH.md`.

## 6. Cuando esta rama pase a ser la app de todos

`Config.FCM_APP_ID` es el identificador de UNA app (uno por paquete). En esta rama
va el de `ar.alan.ronda.prueba`. Al publicar la versión de todos hay que cambiar
ese valor por el de `ar.alan.ronda`, y también `applicationId` y `versionName` en
`app/build.gradle`, y firmar con la keystore de siempre. Si se deja el app id de
la prueba, el push no le llega a la app real.
