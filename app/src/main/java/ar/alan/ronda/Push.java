package ar.alan.ronda;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;

/**
 * Push por Firebase Cloud Messaging.
 *
 * La app sigue andando igual sin push: si esta compilación no trae los datos del
 * proyecto, o el teléfono no tiene Google Play Services, se queda con el sondeo
 * de siempre (AvisoService). El push no reemplaza nada: avisa que hay algo nuevo
 * y el trabajo lo hace la misma revisión de siempre (clase Chequeo), así los
 * avisos se ven y se dicen igual que hoy.
 */
public class Push {

    private static final String PREFS = "push";
    private static final String CLAVE_TOKEN = "token";
    private static final String CLAVE_ULTIMO = "ultimo_aviso";
    private static final String ETIQUETA = "RondaPush";

    /** Si esta compilación trae los datos del proyecto de Firebase. */
    public static boolean configurado() {
        return Config.FCM_APP_ID.length() > 0
                && Config.FCM_PROYECTO.length() > 0
                && Config.FCM_API_KEY.length() > 0
                && Config.FCM_REMITENTE.length() > 0;
    }

    private static SharedPreferences prefs(Context contexto) {
        return contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /**
     * Arranca Firebase con los datos de Config, sin google-services.json: así el
     * proyecto se compila sin el plugin de Google y los datos quedan en un solo
     * archivo. Devuelve false si no se puede (sin Play Services, por ejemplo).
     */
    public static boolean preparar(Context contexto) {
        if (!configurado()) {
            return false;
        }
        try {
            if (FirebaseApp.getApps(contexto).isEmpty()) {
                FirebaseOptions opciones = new FirebaseOptions.Builder()
                        .setApplicationId(Config.FCM_APP_ID)
                        .setApiKey(Config.FCM_API_KEY)
                        .setProjectId(Config.FCM_PROYECTO)
                        .setGcmSenderId(Config.FCM_REMITENTE)
                        .build();
                FirebaseApp.initializeApp(contexto, opciones);
            }
            return true;
        } catch (Throwable e) {
            Log.w(ETIQUETA, "No se pudo arrancar Firebase; se usa el sondeo de siempre.");
            return false;
        }
    }

    public static String tokenGuardado(Context contexto) {
        String t = prefs(contexto).getString(CLAVE_TOKEN, "");
        return t == null ? "" : t;
    }

    public static void guardarToken(Context contexto, String token) {
        if (token == null || token.length() == 0) {
            return;
        }
        prefs(contexto).edit().putString(CLAVE_TOKEN, token).apply();
    }

    /** Si el teléfono tiene los servicios de Google: sin ellos no hay push. */
    public static boolean hayServicios(Context contexto) {
        // Por reflexión: así esta clase compila aunque los servicios de Google no
        // estén en el classpath de compilación. Si no están en el teléfono, no hay push.
        try {
            Class<?> clase = Class.forName("com.google.android.gms.common.GoogleApiAvailability");
            Object instancia = clase.getMethod("getInstance").invoke(null);
            Object codigo = clase.getMethod("isGooglePlayServicesAvailable", Context.class)
                    .invoke(instancia, contexto);
            return Integer.valueOf(0).equals(codigo);
        } catch (Throwable e) {
            return false;
        }
    }

    /** "apagado", "sin_servicios", "sin_registro" o "listo". */
    public static String estado(Context contexto) {
        if (!configurado()) {
            return "apagado";
        }
        if (!hayServicios(contexto)) {
            return "sin_servicios";
        }
        if (tokenGuardado(contexto).length() == 0) {
            return "sin_registro";
        }
        return "listo";
    }

    /** Cuándo llegó el último aviso por push (milisegundos), 0 si ninguno. */
    public static long ultimaLlegada(Context contexto) {
        return prefs(contexto).getLong(CLAVE_ULTIMO, 0L);
    }

    public static void anotarLlegada(Context contexto, long cuando) {
        prefs(contexto).edit().putLong(CLAVE_ULTIMO, cuando).apply();
    }

    /**
     * Pide el identificador del teléfono y se lo cuenta al servidor. Se llama al
     * arrancar la app y después de entrar; no hace nada sin sesión.
     */
    public static void registrar(Context contexto) {
        if (!configurado() || !Sesion.hay(contexto)) {
            return;
        }
        final Context app = contexto.getApplicationContext();
        try {
            if (!preparar(app)) {
                return;
            }
            FirebaseMessaging.getInstance().getToken()
                    .addOnCompleteListener(new OnCompleteListener<String>() {
                        @Override
                        public void onComplete(Task<String> tarea) {
                            if (!tarea.isSuccessful() || tarea.getResult() == null) {
                                return;
                            }
                            String token = tarea.getResult();
                            boolean nuevo = !token.equals(tokenGuardado(app));
                            guardarToken(app, token);
                            if (nuevo || Sesion.hay(app)) {
                                enviarToken(app, token);
                            }
                        }
                    });
        } catch (Throwable e) {
            Log.w(ETIQUETA, "No se pudo pedir el identificador de push.");
        }
    }

    /** Igual que registrar, pero solo si todavía no hay identificador guardado. */
    public static void registrarSiHaceFalta(Context contexto) {
        if (!configurado()) {
            return;
        }
        if (tokenGuardado(contexto).length() == 0) {
            registrar(contexto);
        }
    }

    /** Le cuenta el identificador al servidor, en un hilo aparte. */
    public static void enviarToken(final Context contexto, final String token) {
        if (token == null || token.length() == 0 || !Sesion.hay(contexto)) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Api.registrarDispositivo(Sesion.token(contexto), token);
                } catch (Exception e) {
                    // Si falla, se reintenta en el próximo arranque: no se avisa nada.
                    Log.w(ETIQUETA, "No pude avisarle al servidor del teléfono: " + Api.corto(e));
                }
            }
        }).start();
    }
}
