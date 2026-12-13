package ar.alan.ronda;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Copia local de las conversaciones, cifrada con una clave del Android Keystore.
 *
 * El archivo chats.bin tiene un objeto JSON por conversación: {"<id del otro>": [mensajes]}.
 * Si no se puede descifrar, se aparta, se arranca vacío y se avisa: la app nunca se cierra por eso.
 */
public class Almacen {

    private static final String PREFS = "ronda";
    private static final String ARCHIVO = "chats.bin";
    private static final String ARCHIVO_APARTADO = "chats.apartado";

    private static boolean problemaDeLectura = false;

    /** Devuelve true una sola vez si la última lectura del archivo falló. */
    public static boolean huboProblemaDeLectura() {
        boolean valor = problemaDeLectura;
        problemaDeLectura = false;
        return valor;
    }

    private static SharedPreferences prefs(Context contexto) {
        return contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------- último mensaje visto, por conversación ----------

    /** La clave de una conversación: el id del otro usuario, o "g" y el id del grupo. */
    public static long ultimoId(Context contexto, String clave) {
        return prefs(contexto).getLong("ultimo_" + clave, 0L);
    }

    public static void guardarUltimoId(Context contexto, String clave, long id) {
        prefs(contexto).edit().putLong("ultimo_" + clave, id).apply();
    }

    // ---------- marcadores de lectura ----------

    /**
     * Hasta qué mensaje ya se leyeron de corrido los nuevos en esta conversación.
     * Arranca en el leído que tiene el servidor, para no leer de nuevo lo viejo.
     */
    public static long oidoHasta(Context contexto, String clave) {
        return prefs(contexto).getLong("oido_" + clave, 0L);
    }

    public static void guardarOidoHasta(Context contexto, String clave, long id) {
        prefs(contexto).edit().putLong("oido_" + clave, id).apply();
    }

    /** Si ya se preguntó al servidor por dónde venía la lectura de esta conversación. */
    public static boolean oidoInicializado(Context contexto, String clave) {
        return prefs(contexto).getBoolean("oido_listo_" + clave, false);
    }

    public static void marcarOidoInicializado(Context contexto, String clave) {
        prefs(contexto).edit().putBoolean("oido_listo_" + clave, true).apply();
    }

    // ---------- estado de los avisos ----------

    /** Cuándo se revisó por última vez si había mensajes nuevos. */
    public static long ultimoChequeo(Context contexto) {
        return prefs(contexto).getLong("chequeo_ms", 0L);
    }

    public static void guardarUltimoChequeo(Context contexto, long cuando) {
        prefs(contexto).edit().putLong("chequeo_ms", cuando).apply();
    }

    /** Cuando cerró sesión: el servicio no tiene que volver solo. */
    public static boolean paradaVoluntaria(Context contexto) {
        return prefs(contexto).getBoolean("parada_voluntaria", false);
    }

    public static void marcarParadaVoluntaria(Context contexto, boolean parada) {
        prefs(contexto).edit().putBoolean("parada_voluntaria", parada).apply();
    }

    /** Cuándo se avisó por última vez que los avisos quedaron en modo lento. */
    public static long ultimoAvisoLento(Context contexto) {
        return prefs(contexto).getLong("aviso_lento_ms", 0L);
    }

    public static void marcarAvisoLento(Context contexto, long cuando) {
        prefs(contexto).edit().putLong("aviso_lento_ms", cuando).apply();
    }

    // ---------- grupos silenciados ----------

    public static boolean silenciado(Context contexto, long grupo) {
        return prefs(contexto).getBoolean("silen_" + grupo, false);
    }

    public static void guardarSilenciado(Context contexto, long grupo, boolean silencio) {
        prefs(contexto).edit().putBoolean("silen_" + grupo, silencio).apply();
    }

    // ---------- avisos por voz ----------

    /** Si la app avisa en voz alta cuando la otra persona está escribiendo. */
    public static boolean avisarEscribiendo(Context contexto) {
        return prefs(contexto).getBoolean("avisar_escribiendo", true);
    }

    public static void guardarAvisarEscribiendo(Context contexto, boolean avisar) {
        prefs(contexto).edit().putBoolean("avisar_escribiendo", avisar).apply();
    }

    // ---------- velocidad de los audios ----------

    /** 1.0 = normal, 1.5 = uno y medio. Se acuerda la última que eligió. */
    public static float velocidadAudio(Context contexto) {
        float v = prefs(contexto).getFloat("vel_audio", 1f);
        return v > 1.01f ? 1.5f : 1f;
    }

    public static void guardarVelocidadAudio(Context contexto, float velocidad) {
        prefs(contexto).edit().putFloat("vel_audio", velocidad > 1.01f ? 1.5f : 1f).apply();
    }

    // ---------- fallas del chequeo de fondo ----------

    public static void anotarFallaChequeo(Context contexto, String corto) {
        int veces = prefs(contexto).getInt("falla_veces", 0) + 1;
        prefs(contexto).edit()
                .putInt("falla_veces", veces)
                .putString("falla_corto", corto)
                .putBoolean("falla_vista", false)
                .apply();
    }

    public static int vecesFallaChequeo(Context contexto) {
        return prefs(contexto).getInt("falla_veces", 0);
    }

    public static String fallaChequeoPendiente(Context contexto) {
        String corto = prefs(contexto).getString("falla_corto", "");
        if (corto == null || corto.length() == 0) {
            return null;
        }
        if (prefs(contexto).getBoolean("falla_vista", true)) {
            return null;
        }
        return corto;
    }

    public static void marcarFallaChequeoVista(Context contexto) {
        prefs(contexto).edit().putBoolean("falla_vista", true).apply();
    }

    public static void limpiarFallaChequeo(Context contexto) {
        prefs(contexto).edit()
                .putInt("falla_veces", 0)
                .putString("falla_corto", "")
                .putBoolean("falla_vista", true)
                .apply();
    }

    // ---------- archivo cifrado ----------

    private static File archivo(Context contexto) {
        return new File(contexto.getFilesDir(), ARCHIVO);
    }

    private static JSONObject leerTodo(Context contexto) {
        File f = archivo(contexto);
        if (!f.exists()) {
            return new JSONObject();
        }
        try {
            byte[] datos = leerBytes(f);
            String texto = Llave.descifrar(Llave.MENSAJES, datos);
            return new JSONObject(texto);
        } catch (Exception e) {
            problemaDeLectura = true;
            apartar(f);
            return new JSONObject();
        }
    }

    private static void apartar(File f) {
        try {
            File apartado = new File(f.getParentFile(), ARCHIVO_APARTADO);
            if (apartado.exists()) {
                apartado.delete();
            }
            f.renameTo(apartado);
        } catch (Exception ignorada) {
        }
    }

    private static void escribirTodo(Context contexto, JSONObject todo) {
        File destino = archivo(contexto);
        File temporal = new File(contexto.getFilesDir(), ARCHIVO + ".tmp");
        FileOutputStream salida = null;
        try {
            byte[] cifrado = Llave.cifrar(Llave.MENSAJES, todo.toString().getBytes("UTF-8"));
            salida = new FileOutputStream(temporal);
            salida.write(cifrado);
            salida.flush();
            salida.close();
            salida = null;
            if (destino.exists() && !destino.delete()) {
                return;
            }
            temporal.renameTo(destino);
        } catch (Exception ignorada) {
        } finally {
            try {
                if (salida != null) {
                    salida.close();
                }
            } catch (Exception ignorada) {
            }
        }
    }

    /** Lee la conversación con otro usuario. Nunca tira excepción. */
    public static List<Mensaje> leer(Context contexto, String clave) {
        List<Mensaje> lista = new ArrayList<Mensaje>();
        JSONObject todo = leerTodo(contexto);
        JSONArray a = todo.optJSONArray(clave);
        if (a == null) {
            return lista;
        }
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) {
                lista.add(Mensaje.desdeJson(o));
            }
        }
        return lista;
    }

    /**
     * Guarda la conversación con otro usuario, con escritura atómica.
     * Se guardan los últimos MAX_GUARDADOS mensajes, pero el audio solo de los últimos
     * MAX_AUDIO_GUARDADOS: a los más viejos se les deja el texto y se les borra el audio.
     */
    public static void guardar(Context contexto, String clave, List<Mensaje> lista) {
        JSONObject todo = leerTodo(contexto);
        JSONArray a = new JSONArray();
        int desde = Math.max(0, lista.size() - Config.MAX_GUARDADOS);
        int desdeConAudio = lista.size() - Config.MAX_AUDIO_GUARDADOS;
        for (int i = desde; i < lista.size(); i++) {
            JSONObject o = lista.get(i).aJson();
            if (i < desdeConAudio) {
                try {
                    o.put("audio", "");
                } catch (Exception ignorada) {
                }
            }
            a.put(o);
        }
        try {
            todo.put(clave, a);
        } catch (Exception ignorada) {
        }
        escribirTodo(contexto, todo);
    }

    /** Agrega a la copia local los mensajes que todavía no estaban. */
    public static void agregar(Context contexto, String clave, List<Mensaje> nuevos) {
        if (nuevos == null || nuevos.isEmpty()) {
            return;
        }
        List<Mensaje> actuales = leer(contexto, clave);
        for (int i = 0; i < nuevos.size(); i++) {
            Mensaje m = nuevos.get(i);
            boolean estaba = false;
            for (int j = 0; j < actuales.size(); j++) {
                if (actuales.get(j).id == m.id) {
                    estaba = true;
                    break;
                }
            }
            if (!estaba) {
                actuales.add(m);
            }
        }
        guardar(contexto, clave, actuales);
    }

    /** Borra la copia local de una conversación: se usa al vaciar un chat. */
    public static void borrarConversacion(Context contexto, String clave) {
        JSONObject todo = leerTodo(contexto);
        try {
            todo.remove(clave);
        } catch (Exception ignorada) {
        }
        escribirTodo(contexto, todo);
    }

    /** Momento del último mensaje conocido de cada conversación, para ordenar la lista. */
    public static java.util.Map<String, Long> ultimosMomentos(Context contexto) {
        java.util.Map<String, Long> momentos = new java.util.HashMap<String, Long>();
        JSONObject todo = leerTodo(contexto);
        java.util.Iterator<String> claves = todo.keys();
        while (claves.hasNext()) {
            String clave = claves.next();
            JSONArray a = todo.optJSONArray(clave);
            if (a == null || a.length() == 0) {
                continue;
            }
            JSONObject ultimo = a.optJSONObject(a.length() - 1);
            if (ultimo == null) {
                continue;
            }
            momentos.put(clave, ultimo.optLong("creado", 0L));
        }
        return momentos;
    }

    /** Borra todo lo guardado: se usa al cerrar sesión. */
    public static void limpiarTodo(Context contexto) {
        try {
            File f = archivo(contexto);
            if (f.exists()) {
                f.delete();
            }
        } catch (Exception ignorada) {
        }
        SharedPreferences.Editor editor = prefs(contexto).edit();
        java.util.Map<String, ?> todo = prefs(contexto).getAll();
        for (String clave : todo.keySet()) {
            if (clave.startsWith("ultimo_") || clave.startsWith("oido_")
                    || clave.startsWith("oido_listo_") || clave.startsWith("silen_")
                    || clave.startsWith("vel_audio") || clave.startsWith("chequeo_ms")
                    || clave.startsWith("aviso_lento_ms")) {
                editor.remove(clave);
            }
        }
        editor.apply();
    }

    private static byte[] leerBytes(File f) throws Exception {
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
