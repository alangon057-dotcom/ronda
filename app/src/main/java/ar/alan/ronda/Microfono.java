package ar.alan.ronda;

/**
 * Mientras el micrófono está abierto, la app tiene que quedarse callada.
 *
 * No es solo por molestia: lo que la app diga en ese momento lo está grabando
 * el micrófono, así que le llegaría a la otra persona dentro del mensaje de voz.
 * Por eso, mientras esto está abierto, no se habla y no se reproduce ningún
 * sonido de la app.
 */
public class Microfono {

    private static volatile boolean abierto = false;

    /** Desde acá, nada de voz ni sonidos hasta cerrar(). */
    public static void abrir() {
        abierto = true;
    }

    public static void cerrar() {
        abierto = false;
    }

    public static boolean abierto() {
        return abierto;
    }
}
