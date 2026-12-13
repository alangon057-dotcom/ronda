package ar.alan.ronda;

import android.content.Context;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

/** Envuelve el TTS de Android para hablar en español rioplatense. */
public class Voz {

    public interface Aviso {
        void cuandoListo(boolean disponible);
    }

    private TextToSpeech tts;
    private boolean listo = false;
    /** Lo que se pidió decir antes de que el TTS estuviera listo. */
    private String pendiente = null;

    public Voz(Context contexto, final Aviso aviso) {
        tts = new TextToSpeech(contexto, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                if (status == TextToSpeech.SUCCESS && tts != null) {
                    int r = tts.setLanguage(new Locale("es", "AR"));
                    if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts.setLanguage(Locale.getDefault());
                    }
                    tts.setSpeechRate(0.95f);
                    listo = true;
                } else {
                    listo = false;
                }
                if (listo && pendiente != null) {
                    String texto = pendiente;
                    pendiente = null;
                    tts.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "p" + System.nanoTime());
                }
                if (aviso != null) {
                    aviso.cuandoListo(listo);
                }
            }
        });
    }

    public boolean estaListo() {
        return listo;
    }

    public void decir(String texto) {
        if (texto == null || texto.length() == 0) {
            return;
        }
        if (Microfono.abierto()) {
            // Se grabaría dentro del mensaje de voz.
            return;
        }
        if (listo && tts != null) {
            pendiente = null;
            tts.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "d" + System.nanoTime());
        } else {
            // Todavía no está listo el TTS: se guarda y se dice apenas arranque.
            pendiente = texto;
        }
    }

    public void agregar(String texto) {
        if (texto == null || texto.length() == 0) {
            return;
        }
        if (Microfono.abierto()) {
            return;
        }
        if (listo && tts != null) {
            tts.speak(texto, TextToSpeech.QUEUE_ADD, null, "a" + System.nanoTime());
        } else {
            pendiente = (pendiente == null ? "" : pendiente + " ") + texto;
        }
    }

    /**
     * Dice algo corto solo si no está hablando nada: si ya está hablando, se
     * calla. Se usa para los avisos que no valen interrumpir (el "está
     * escribiendo" o una tilde), para no pisar lo que él esté escuchando.
     */
    public void avisar(String texto) {
        if (texto == null || texto.length() == 0) {
            return;
        }
        if (Microfono.abierto()) {
            return;
        }
        if (listo && tts != null && !hablando()) {
            tts.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "v" + System.nanoTime());
        }
    }

    /** Si el motor de voz está hablando en este momento. */
    public boolean hablando() {
        try {
            return tts != null && tts.isSpeaking();
        } catch (Exception e) {
            return false;
        }
    }

    public void callar() {
        if (tts != null) {
            tts.stop();
        }
    }

    public void cerrar() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
            listo = false;
        }
    }
}
