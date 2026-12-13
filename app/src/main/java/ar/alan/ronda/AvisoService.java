package ar.alan.ronda;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * Servicio en primer plano que revisa si hay mensajes nuevos cada minuto,
 * para que la notificación llegue sin abrir la app. Cuando la app está
 * adelante no revisa: la pantalla ya se refresca sola.
 *
 * La notificación fija dice a qué hora fue el último chequeo, así se puede ver
 * de un vistazo si está andando.
 *
 * Si el sistema lo frena, se avisa una vez y quedan armados dos reenganches:
 * una alarma para volver a levantarlo y un trabajo periódico del sistema que
 * además revisa mensajes por su cuenta si el servicio no puede arrancar.
 */
public class AvisoService extends Service {

    private static final long INTERVALO_MS = 60L * 1000L;

    private static volatile boolean corriendo = false;

    private final Handler manejador = new Handler(Looper.getMainLooper());
    private boolean revisando = false;

    private final Runnable vuelta = new Runnable() {
        @Override
        public void run() {
            revisar();
            manejador.postDelayed(this, INTERVALO_MS);
        }
    };

    /** Si el servicio está andando ahora mismo. */
    public static boolean estaCorriendo() {
        return corriendo;
    }

    public static void asegurar(Context contexto) {
        // Con push andando, el sondeo no hace falta: lo deja el push.
        if (Config.SOLO_PUSH && Push.configurado()) {
            return;
        }
        try {
            Intent i = new Intent(contexto, AvisoService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                contexto.startForegroundService(i);
            } else {
                contexto.startService(i);
            }
        } catch (Exception ignorada) {
            // Si Android no deja arrancarlo en ese momento, quedan el trabajo
            // periódico y el chequeo de 15 minutos.
        }
    }

    public static void detener(Context contexto) {
        try {
            contexto.stopService(new Intent(contexto, AvisoService.class));
        } catch (Exception ignorada) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        corriendo = true;
        try {
            Notificador.crearCanal(this);
            startForeground(Notificador.ID_SERVICIO,
                    Notificador.notificacionServicio(this, Notificador.textoUltimoChequeo(this)));
            Notificador.cancelarModoLento(this);
        } catch (Exception ignorada) {
        }
        manejador.postDelayed(vuelta, INTERVALO_MS);
    }

    @Override
    public int onStartCommand(Intent intent, int banderas, int idArranque) {
        return START_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent raiz) {
        // Sacó la app de la lista de recientes: se vuelve a enganchar solo.
        if (!Almacen.paradaVoluntaria(this)) {
            Reenganche.programar(this, 5000L);
        }
        super.onTaskRemoved(raiz);
    }

    @Override
    public void onDestroy() {
        corriendo = false;
        manejador.removeCallbacks(vuelta);
        if (!Almacen.paradaVoluntaria(this)) {
            // El sistema lo frenó: se avisa una vez y quedan los reenganches.
            Notificador.avisarModoLento(this);
            Reenganche.programar(this, Config.ESPERA_REENGANCHE_MS);
            ReengancheJobService.programar(this);
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void revisar() {
        if (revisando || !Sesion.hay(this)) {
            return;
        }
        if (PrimerPlano.activo()) {
            // La app está adelante y ya se refresca sola: se anota igual, así la
            // notificación y el estado de los avisos no dicen que está frenado.
            Almacen.guardarUltimoChequeo(this, System.currentTimeMillis());
            actualizarNotificacion();
            return;
        }
        revisando = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Chequeo.revisar(AvisoService.this);
                } catch (Exception ignorada) {
                } finally {
                    revisando = false;
                    manejador.post(new Runnable() {
                        @Override
                        public void run() {
                            actualizarNotificacion();
                        }
                    });
                }
            }
        }).start();
    }

    private void actualizarNotificacion() {
        Notificador.actualizarServicio(this, Notificador.textoUltimoChequeo(this));
    }
}
