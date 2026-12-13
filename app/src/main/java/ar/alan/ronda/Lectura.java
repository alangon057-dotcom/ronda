package ar.alan.ronda;

import android.content.Context;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Base64;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lee de corrido los mensajes nuevos de una conversación: los de texto con voz
 * y los de voz reproduciéndolos, uno atrás del otro y en orden.
 *
 * Va de a uno: no arranca el siguiente hasta que terminó de hablar o de sonar
 * el anterior, así no se pisan. Se puede cortar en cualquier momento.
 */
public class Lectura {

    public interface Fin {
        /**
         * @param leidos  cuántos alcanzó a leer.
         * @param total   cuántos había para leer.
         * @param cortada true si lo cortó él.
         */
        void alTerminar(int leidos, int total, boolean cortada);
    }

    private final Context contexto;
    private final Handler manejador = new Handler(Looper.getMainLooper());
    private final List<Mensaje> cola = new ArrayList<Mensaje>();

    private TextToSpeech tts;
    private boolean listo = false;
    private boolean activa = false;
    /** Lo que se dice antes de arrancar con los mensajes ("Leyendo 4 mensajes nuevos"). */
    private String encabezado = null;
    private boolean encabezadoPendiente = false;

    private int indice = 0;
    private int leidos = 0;
    /** El id del último mensaje que se terminó de leer o de reproducir. */
    private long ultimoProcesado = 0;
    private long yo = 0;
    private float velocidad = 1f;
    private Fin fin;

    private MediaPlayer reproductor;
    private File temporal;
    private boolean audioPendiente = false;
    private Mensaje mensajeAudio = null;

    public Lectura(Context contexto) {
        this.contexto = contexto.getApplicationContext();
    }

    public boolean activa() {
        return activa;
    }

    /** El id del último mensaje que llegó a leer o a reproducir entero. */
    public long ultimoProcesado() {
        return ultimoProcesado;
    }

    /** Arranca a leer la lista, en el orden en que viene. */
    public void empezar(List<Mensaje> mensajes, long yo, float velocidad, String encabezado, Fin fin) {
        cola.clear();
        if (mensajes != null) {
            cola.addAll(mensajes);
        }
        this.yo = yo;
        this.velocidad = velocidad > 1.01f ? 1.5f : 1f;
        this.fin = fin;
        this.indice = 0;
        this.leidos = 0;
        this.ultimoProcesado = 0;
        this.audioPendiente = false;
        this.mensajeAudio = null;
        this.encabezado = encabezado;
        this.encabezadoPendiente = encabezado != null && encabezado.length() > 0;
        this.activa = true;
        if (tts == null) {
            prepararTts();
        } else if (listo) {
            arrancarCola();
        }
    }

    /** Dice el encabezado (si hay) y después empieza con el primer mensaje. */
    private void arrancarCola() {
        if (!activa) {
            return;
        }
        if (encabezadoPendiente) {
            hablarAhora(encabezado);
        } else {
            siguiente();
        }
    }

    /** Corta la lectura ahora mismo. */
    public void detener() {
        if (!activa) {
            return;
        }
        terminar(true);
    }

    public void cerrar() {
        detener();
        soltar();
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Exception ignorada) {
            }
            tts = null;
            listo = false;
        }
    }

    // ---------- voz ----------

    private void prepararTts() {
        try {
            tts = new TextToSpeech(contexto, new TextToSpeech.OnInitListener() {
                @Override
                public void onInit(int estado) {
                    if (estado == TextToSpeech.SUCCESS && tts != null) {
                        int r = tts.setLanguage(new Locale("es", "AR"));
                        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                            tts.setLanguage(Locale.getDefault());
                        }
                        tts.setSpeechRate(0.95f);
                        try {
                            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                                @Override
                                public void onStart(String id) {
                                }

                                @Override
                                public void onDone(String id) {
                                    manejador.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            cuandoTerminaDeHablar();
                                        }
                                    });
                                }

                                @Override
                                public void onError(String id) {
                                    manejador.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            cuandoTerminaDeHablar();
                                        }
                                    });
                                }
                            });
                        } catch (Exception ignorada) {
                        }
                        listo = true;
                    } else {
                        listo = false;
                    }
                    if (listo && activa) {
                        arrancarCola();
                    } else if (!listo && activa) {
                        // Sin motor de voz no se puede leer: se corta para no dejar el botón trabado.
                        terminar(true);
                    }
                }
            });
        } catch (Exception e) {
            listo = false;
        }
    }

    private void hablar(String texto) {
        if (!activa) {
            return;
        }
        hablarAhora(texto);
    }

    private void hablarAhora(String texto) {
        if (!activa || tts == null) {
            return;
        }
        try {
            int resultado = tts.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "l" + System.nanoTime());
            if (resultado == TextToSpeech.ERROR) {
                // Si el motor rechaza el texto, se sigue igual para no trabarse.
                manejador.post(new Runnable() {
                    @Override
                    public void run() {
                        cuandoTerminaDeHablar();
                    }
                });
            }
        } catch (Exception e) {
            manejador.post(new Runnable() {
                @Override
                public void run() {
                    cuandoTerminaDeHablar();
                }
            });
        }
    }

    /** Llamado cuando el motor de voz terminó (o falló) con lo que le mandamos. */
    private void cuandoTerminaDeHablar() {
        if (!activa) {
            return;
        }
        if (encabezadoPendiente) {
            encabezadoPendiente = false;
            siguiente();
            return;
        }
        if (audioPendiente && mensajeAudio != null) {
            Mensaje m = mensajeAudio;
            audioPendiente = false;
            mensajeAudio = null;
            reproducir(m);
            return;
        }
        avanzar();
    }

    /** Pasa al mensaje siguiente, acordándose de cuál fue el último que se terminó. */
    private void avanzar() {
        if (indice < cola.size()) {
            ultimoProcesado = cola.get(indice).id;
        }
        indice++;
        leidos++;
        siguiente();
    }

    // ---------- orden ----------

    private void siguiente() {
        if (!activa) {
            return;
        }
        if (indice >= cola.size()) {
            terminar(false);
            return;
        }
        Mensaje m = cola.get(indice);
        if (m.esAudio()) {
            if (m.audio != null && m.audio.length() > 0) {
                audioPendiente = true;
                mensajeAudio = m;
                hablar(encabezadoAudio(m));
            } else {
                hablar(m.quien(yo) + " mandó un mensaje de voz que ya no está guardado en el teléfono.");
            }
            return;
        }
        hablar(m.quien(yo) + " dijo: " + m.texto);
    }

    private String encabezadoAudio(Mensaje m) {
        int segundos = m.duracion > 0 ? Math.max(1, m.duracion / 1000) : 0;
        if (segundos > 0) {
            return m.quien(yo) + ", mensaje de voz de " + segundos + " segundos.";
        }
        return m.quien(yo) + ", mensaje de voz.";
    }

    // ---------- audio ----------

    private void reproducir(Mensaje m) {
        try {
            byte[] datos = Base64.decode(m.audio, Base64.DEFAULT);
            File f = new File(contexto.getCacheDir(), "lectura.m4a");
            FileOutputStream salida = new FileOutputStream(f);
            salida.write(datos);
            salida.flush();
            salida.close();
            soltar();
            temporal = f;
            reproductor = new MediaPlayer();
            reproductor.setDataSource(f.getAbsolutePath());
            reproductor.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    manejador.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!activa) {
                                return;
                            }
                            soltar();
                            avanzar();
                        }
                    });
                }
            });
            reproductor.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int que, int extra) {
                    manejador.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!activa) {
                                return;
                            }
                            soltar();
                            indice++;
                            siguiente();
                        }
                    });
                    return true;
                }
            });
            reproductor.prepare();
            if (velocidad > 1.01f) {
                try {
                    reproductor.setPlaybackParams(new PlaybackParams().setSpeed(velocidad));
                } catch (Exception ignorada) {
                }
            }
            reproductor.start();
        } catch (Exception e) {
            // No se pudo reproducir: se saltea y sigue con el próximo.
            soltar();
            indice++;
            siguiente();
        }
    }

    private void soltar() {
        try {
            if (reproductor != null) {
                if (reproductor.isPlaying()) {
                    reproductor.stop();
                }
                reproductor.release();
            }
        } catch (Exception ignorada) {
        } finally {
            reproductor = null;
        }
        try {
            if (temporal != null && temporal.exists()) {
                temporal.delete();
            }
        } catch (Exception ignorada) {
        } finally {
            temporal = null;
        }
    }

    // ---------- final ----------

    private void terminar(boolean cortada) {
        boolean eraActiva = activa;
        activa = false;
        int leidosFinal = leidos;
        int total = cola.size();
        soltar();
        if (tts != null) {
            try {
                tts.stop();
            } catch (Exception ignorada) {
            }
        }
        if (eraActiva && fin != null) {
            Fin f = fin;
            fin = null;
            f.alTerminar(leidosFinal, total, cortada);
        }
    }
}
