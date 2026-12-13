package ar.alan.ronda;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.util.SparseIntArray;

/**
 * Sonidos de confirmación, guardados como archivos en res/raw.
 * Se reproducen con SoundPool: suenan todos a la vez, así que uno no corta al otro,
 * y siguen sonando aunque la pantalla de la app ya no esté adelante.
 */
public class Sonidos {

    /** Mensaje de texto enviado. */
    public static final int ENVIAR_TEXTO = 1;
    /** Empezó a grabar. */
    public static final int GRABAR_EMPEZAR = 2;
    /** Terminó de grabar. */
    public static final int GRABAR_TERMINAR = 3;
    /** Llegó un mensaje nuevo. */
    public static final int MENSAJE_NUEVO = 4;
    /** Algo salió mal. */
    public static final int ERROR = 5;

    private static final int TOTAL = 5;

    private static SoundPool pool;
    private static final SparseIntArray sonidos = new SparseIntArray();
    private static int cargados = 0;
    private static int pendiente = 0;

    private static int recurso(int cual) {
        switch (cual) {
            case ENVIAR_TEXTO:
                return R.raw.sonido_enviado;
            case GRABAR_EMPEZAR:
                return R.raw.sonido_grabando;
            case GRABAR_TERMINAR:
                return R.raw.sonido_fin;
            case MENSAJE_NUEVO:
                return R.raw.sonido_nuevo;
            case ERROR:
                return R.raw.sonido_error;
            default:
                return 0;
        }
    }

    /** Carga los cinco sonidos. Se puede llamar varias veces: solo carga la primera. */
    public static synchronized void preparar(Context contexto) {
        if (pool != null || contexto == null) {
            return;
        }
        try {
            AudioAttributes atributos = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            // Cinco a la vez, para que dos sonidos seguidos no se pisen.
            pool = new SoundPool.Builder().setMaxStreams(5).setAudioAttributes(atributos).build();
            pool.setOnLoadCompleteListener(new SoundPool.OnLoadCompleteListener() {
                @Override
                public void onLoadComplete(SoundPool p, int id, int estado) {
                    cargados++;
                    if (cargados >= TOTAL && pendiente != 0) {
                        int cual = pendiente;
                        pendiente = 0;
                        tocar(cual);
                    }
                }
            });
            int[] cuales = {ENVIAR_TEXTO, GRABAR_EMPEZAR, GRABAR_TERMINAR, MENSAJE_NUEVO, ERROR};
            for (int i = 0; i < cuales.length; i++) {
                int id = pool.load(contexto.getApplicationContext(), recurso(cuales[i]), 1);
                sonidos.put(cuales[i], id);
            }
        } catch (Exception e) {
            pool = null;
        }
    }

    /** Reproduce el sonido del evento pedido. Si todavía está cargando, lo toca al terminar. */
    public static void reproducir(Context contexto, int cual) {
        if (Microfono.abierto()) {
            // Se grabaría dentro del mensaje de voz.
            return;
        }
        if (pool == null) {
            preparar(contexto);
        }
        if (pool == null) {
            return;
        }
        if (cargados < TOTAL || sonidos.get(cual, 0) == 0) {
            pendiente = cual;
            return;
        }
        tocar(cual);
    }

    private static void tocar(int cual) {
        if (pool == null) {
            return;
        }
        int id = sonidos.get(cual, 0);
        if (id == 0) {
            return;
        }
        try {
            pool.play(id, 1.0f, 1.0f, 1, 0, 1.0f);
        } catch (Exception ignorada) {
        }
    }
}
