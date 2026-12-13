package ar.alan.ronda;

/** Lleva la cuenta de si hay alguna pantalla de la app adelante. */
public class PrimerPlano {

    private static int abiertas = 0;

    public static synchronized void entrar() {
        abiertas++;
    }

    public static synchronized void salir() {
        if (abiertas > 0) {
            abiertas--;
        }
    }

    public static synchronized boolean activo() {
        return abiertas > 0;
    }
}
