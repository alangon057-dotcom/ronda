package ar.alan.ronda;

import java.util.HashMap;
import java.util.Map;

/**
 * Lleva la cuenta de cuándo se avisó cada cosa y de cuándo fue el último toque
 * en la pantalla, para que los avisos cortos ("está escribiendo", "entregado",
 * "leído") no se repitan ni se atropellen.
 *
 * Dos reglas, que son las que hacen que no moleste:
 *   - cada aviso tiene su propio intervalo mínimo (no se repite antes de tiempo);
 *   - si la pantalla se tocó hace un instante, se calla: probablemente el lector
 *     de pantalla esté hablando y no hay que pisarlo.
 */
public class Avisos {

    /** Si se tocó la pantalla hace menos que esto, no se avisa nada. */
    public static final long QUIETO_MS = 2500L;

    private static final Map<String, Long> ULTIMOS = new HashMap<String, Long>();
    private static volatile long ultimoToque = 0L;

    /** Se llama en cada toque de pantalla. */
    public static void tocar() {
        ultimoToque = System.currentTimeMillis();
    }

    /** Si hace rato que no se toca la pantalla. */
    public static boolean pantallaQuieta() {
        return System.currentTimeMillis() - ultimoToque >= QUIETO_MS;
    }

    /**
     * Si se puede avisar de esta clave, y si sí, lo anota. Devuelve false si
     * todavía no pasó el intervalo.
     */
    public static synchronized boolean puede(String clave, long cadaMs) {
        long ahora = System.currentTimeMillis();
        Long antes = ULTIMOS.get(clave);
        if (antes != null && ahora - antes < cadaMs) {
            return false;
        }
        ULTIMOS.put(clave, ahora);
        return true;
    }

    /** Para volver a permitir un aviso enseguida (por ejemplo, al cambiar de conversación). */
    public static synchronized void olvidar(String clave) {
        ULTIMOS.remove(clave);
    }

    public static synchronized void olvidarTodo() {
        ULTIMOS.clear();
    }
}
