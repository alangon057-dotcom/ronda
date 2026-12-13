package ar.alan.ronda;

import android.content.Context;
import android.media.MediaRecorder;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;

/** Graba un mensaje de voz en un archivo temporal y devuelve los bytes para mandar. */
public class Grabador {

    private MediaRecorder grabador;
    private File archivo;
    private long inicio;
    private int ultimaDuracion;

    public boolean grabando() {
        return grabador != null;
    }

    public void empezar(Context contexto) throws Exception {
        archivo = new File(contexto.getCacheDir(), "voz.m4a");
        if (archivo.exists()) {
            archivo.delete();
        }
        if (Build.VERSION.SDK_INT >= 31) {
            grabador = new MediaRecorder(contexto);
        } else {
            grabador = new MediaRecorder();
        }
        grabador.setAudioSource(MediaRecorder.AudioSource.MIC);
        grabador.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        grabador.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        grabador.setAudioSamplingRate(44100);
        grabador.setAudioEncodingBitRate(64000);
        grabador.setOutputFile(archivo.getAbsolutePath());
        grabador.prepare();
        grabador.start();
        inicio = System.currentTimeMillis();
    }

    public int duracion() {
        return (int) (System.currentTimeMillis() - inicio);
    }

    public int ultimaDuracion() {
        return ultimaDuracion;
    }

    /** Corta la grabación y devuelve los bytes del audio. */
    public byte[] terminar() throws Exception {
        ultimaDuracion = duracion();
        MediaRecorder g = grabador;
        grabador = null;
        if (g != null) {
            try {
                g.stop();
            } catch (Exception e) {
                try {
                    g.reset();
                } catch (Exception ignorada) {
                }
                try {
                    g.release();
                } catch (Exception ignorada) {
                }
                throw new Exception("La grabación salió muy corta. Probá de nuevo.");
            }
            try {
                g.release();
            } catch (Exception ignorada) {
            }
        }
        if (archivo == null || !archivo.exists() || archivo.length() == 0) {
            throw new Exception("No se grabó nada. Probá de nuevo.");
        }
        byte[] datos = leer(archivo);
        archivo.delete();
        return datos;
    }

    /** Suelta todo sin mandar nada. */
    public void cancelar() {
        MediaRecorder g = grabador;
        grabador = null;
        if (g != null) {
            try {
                g.stop();
            } catch (Exception ignorada) {
            }
            try {
                g.release();
            } catch (Exception ignorada) {
            }
        }
        if (archivo != null && archivo.exists()) {
            archivo.delete();
        }
    }

    private static byte[] leer(File f) throws Exception {
        FileInputStream entrada = new FileInputStream(f);
        ByteArrayOutputStream acumulador = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int leidos;
        while ((leidos = entrada.read(buffer)) != -1) {
            acumulador.write(buffer, 0, leidos);
        }
        entrada.close();
        return acumulador.toByteArray();
    }
}
