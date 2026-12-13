# Ronda - rama de migración a Gradle + Firebase (push)

Esta rama es la migración del build de Ronda (antes aapt2 + javac + d8 a mano) a
Gradle, y le agrega notificaciones por Firebase Cloud Messaging (FCM).

La app que usa Alan hoy NO se toca: la versión de todos se sigue publicando desde
la rama principal con el build de siempre. Esta rama se prueba aparte, con otro
paquete (`ar.alan.ronda.prueba`) instalado al lado de la real.

## Qué cambia

- Build con Gradle 8.7 + Android Gradle Plugin 8.4.0, JDK 17, compileSdk 34, minSdk 26.
- Dependencia nueva: `com.google.firebase:firebase-messaging:24.0.0`.
- `Push.java`: arranca Firebase con los datos de `Config` (sin `google-services.json`)
  y le cuenta el identificador del teléfono al servidor.
- `AvisosPush.java`: recibe el aviso. El aviso NO trae el mensaje: solo dice
  "hay algo nuevo". El mensaje lo baja la revisión de siempre (`Chequeo`), así se
  guarda cifrado, se respeta el grupo silenciado y suena igual que hoy.
- Con push configurado, el sondeo de 60 segundos (`AvisoService`) queda apagado
  (`Config.SOLO_PUSH`). Sin push configurado, todo funciona como antes.

## Cómo compilar

```
export JAVA_HOME=/downloads/jdk17
export ANDROID_HOME=/downloads/sdk
/downloads/gradle-8.7/bin/gradle assembleRelease
```

El APK sale en `app/build/outputs/apk/release/app-release.apk`, firmado con
`app/test.keystore` (clave de prueba, solo para esta rama).

## Falta

- Los cuatro datos del proyecto de Firebase en `Config` (`FCM_PROYECTO`,
  `FCM_APP_ID`, `FCM_API_KEY`, `FCM_REMITENTE`). Sin ellos la app usa el sondeo.
- El servidor: `POST /dispositivo` y `DELETE /dispositivo`, y el envío del push.
  El contrato está en `CONTRATO_API_PUSH.md`.
