package ar.alan.ronda;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

/**
 * Manda el latido de presencia cada minuto mientras la app está adelante.
 *
 * El servidor marca a alguien "en línea" si su último latido fue hace menos de
 * tres minutos, así que con uno por minuto alcanza. Cuando la app se va atrás
 * se deja de mandar y a los tres minutos la persona figura como ausente.
 *
 * Los errores se ignoran a propósito: si no hay red, el próximo latido lo
 * resuelve, y no tiene sentido interrumpir a nadie por esto.
 */
public class Latido {

    private static final Handler manejador = new Handler(Looper.getMainLooper());

    private static Context app = null;
    private static boolean andando = false;
    private static volatile boolean enviando = false;

    private static final Runnable vuelta = new Runnable() {
        @Override
        public void run() {
            enviar();
            if (andando) {
                manejador.postDelayed(this, Config.INTERVALO_LATIDO_MS);
            }
        }
    };

    /** Arranca (o sigue) el latido. Manda uno enseguida y después cada minuto. */
    public static synchronized void arrancar(Context contexto) {
        if (contexto == null) {
            return;
        }
        app = contexto.getApplicationContext();
        if (andando) {
            return;
        }
        andando = true;
        manejador.removeCallbacks(vuelta);
        manejador.post(vuelta);
    }

    public static synchronized void parar() {
        andando = false;
        manejador.removeCallbacks(vuelta);
    }

    private static void enviar() {
        if (enviando || app == null || !Sesion.hay(app) || !Api.hayServidorConfigurado() || !Api.hayRed(app)) {
            return;
        }
        enviando = true;
        final String token = Sesion.token(app);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Api.latido(token);
                } catch (Exception ignorada) {
                } finally {
                    enviando = false;
                }
            }
        }).start();
    }
}
