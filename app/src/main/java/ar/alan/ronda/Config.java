package ar.alan.ronda;

/**
 * Todo lo que se cambia a mano. Para apuntar la app a otro servidor
 * alcanza con tocar la primera constante.
 */
public class Config {

    // ---------- Push (Firebase Cloud Messaging) ----------
    /** true en las compilaciones de prueba: no pisa la app real ni se actualiza sola. */
    public static final boolean ES_PRUEBA = true;

    /** Mientras sea true, los avisos van solo por push (el sondeo queda apagado). */
    public static final boolean SOLO_PUSH = true;

    /** Datos del proyecto de Firebase. Si están vacíos, la app usa el sondeo de siempre. */
    public static final String FCM_PROYECTO = "";
    public static final String FCM_APP_ID = "";
    public static final String FCM_API_KEY = "";
    public static final String FCM_REMITENTE = "";

    /** Dirección del servidor (Cloudflare Worker), con https. Si termina en barra, se ignora. */
    public static final String URL_SERVIDOR = "https://ronda.ronda-servidor.workers.dev";

    /** Cada cuánto se refresca sola la pantalla del chat mientras está abierta. */
    public static final long REFRESCO_PANTALLA_MS = 20L * 1000L;

    /** Cada cuánto se manda el latido de presencia mientras la app está abierta. */
    public static final long INTERVALO_LATIDO_MS = 60L * 1000L;

    /** Cada cuánto se refresca sola la lista de chats (para los no leídos y quién está en línea). */
    public static final long REFRESCO_LISTA_MS = 30L * 1000L;

    /** Cuántos mensajes nuevos lee de corrido como máximo, para no quedarse una hora leyendo. */
    public static final int MAX_LECTURA = 30;

    /** Cada cuánto el sistema reengancha el servicio de avisos (trabajo periódico). */
    public static final long INTERVALO_REENGANCHE_MS = 15L * 60L * 1000L;

    /** Cuánto se espera antes de volver a levantar el servicio cuando se cae. */
    public static final long ESPERA_REENGANCHE_MS = 60L * 1000L;

    /** Cada cuánto se puede volver a avisar que los avisos quedaron en modo lento. */
    public static final long ESPERA_AVISO_LENTO_MS = 6L * 60L * 60L * 1000L;

    /** Si el último chequeo es más viejo que esto, los avisos están frenados. */
    public static final long CHEQUEO_VIEJO_MS = 5L * 60L * 1000L;

    /** Cada cuánto revisa en segundo plano si hay mensajes nuevos. */
    public static final long INTERVALO_CHEQUEO_MS = 15L * 60L * 1000L;

    /** Duración máxima de un mensaje de voz: la app corta sola a los 30 segundos. */
    public static final int DURACION_MAX_AUDIO_MS = 30 * 1000;

    /** Tope de un audio ya codificado en base64 (el servidor corta en 600.000). */
    public static final int MAX_AUDIO_BASE64 = 600 * 1000;

    /** Cuántos mensajes se piden de una al servidor (el servidor acepta hasta 50). */
    public static final int LIMITE_MENSAJES = 15;

    /** Cuántos mensajes se guardan por conversación en el teléfono. */
    public static final int MAX_GUARDADOS = 200;

    /** De los guardados, a cuántos se les conserva el audio. A los más viejos se les borra. */
    public static final int MAX_AUDIO_GUARDADOS = 30;

    /** Largo máximo de un texto que se acepta del servidor. */
    public static final int MAX_TEXTO_MENSAJE = 4000;

    /** Cuántos chequeos de fondo seguidos tienen que fallar para avisar con una notificación. */
    public static final int FALLAS_PARA_AVISAR = 3;

    /** version.txt publicado en GitHub releases (mismo esquema que la app de música). */
    public static final String URL_VERSION =
            "https://github.com/alangon057-dotcom/ronda/releases/latest/download/version.txt";

    /** APK publicado en GitHub releases. */
    public static final String URL_APK =
            "https://github.com/alangon057-dotcom/ronda/releases/latest/download/app.apk";

    /** SHA-256 del certificado con el que tiene que estar firmada la app. */
    public static final String FIRMA_ESPERADA =
            "1713ae7ab14e9c7e384ac6c6508aab5123ceed7a4d0a44bb17141f8460326bb8";

    /** Nombre del APK descargado en la caché. */
    public static final String NOMBRE_APK = "ronda-actualizacion.apk";

    /** Tope de la descarga del APK. */
    public static final long MAX_APK = 50L * 1024L * 1024L;
}
