package ar.alan.ronda;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONObject;

/**
 * La sesión: token y datos del usuario, guardados cifrados con una clave del
 * Android Keystore. El token nunca queda en texto plano.
 */
public class Sesion {

    private static final String PREFS = "sesion";
    private static final String CLAVE_DATOS = "datos";

    private static SharedPreferences prefs(Context contexto) {
        return contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void guardar(Context contexto, long id, String nombre, boolean admin, String token) {
        try {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("nombre", nombre == null ? "" : nombre);
            o.put("admin", admin);
            o.put("token", token == null ? "" : token);
            byte[] cifrado = Llave.cifrar(Llave.SESION, o.toString().getBytes("UTF-8"));
            String texto = Base64.encodeToString(cifrado, Base64.NO_WRAP);
            prefs(contexto).edit().putString(CLAVE_DATOS, texto).apply();
            Almacen.marcarParadaVoluntaria(contexto, false);
        } catch (Exception ignorada) {
        }
    }

    private static JSONObject datos(Context contexto) {
        String texto = prefs(contexto).getString(CLAVE_DATOS, "");
        if (texto == null || texto.length() == 0) {
            return null;
        }
        try {
            byte[] cifrado = Base64.decode(texto, Base64.NO_WRAP);
            String json = Llave.descifrar(Llave.SESION, cifrado);
            return new JSONObject(json);
        } catch (Exception e) {
            // Si no se puede descifrar, la sesión no sirve: se pide entrar de nuevo.
            borrar(contexto);
            return null;
        }
    }

    public static boolean hay(Context contexto) {
        JSONObject o = datos(contexto);
        return o != null && o.optString("token", "").length() > 0;
    }

    public static String token(Context contexto) {
        JSONObject o = datos(contexto);
        return o == null ? "" : o.optString("token", "");
    }

    public static long id(Context contexto) {
        JSONObject o = datos(contexto);
        return o == null ? 0 : o.optLong("id", 0);
    }

    public static String nombre(Context contexto) {
        JSONObject o = datos(contexto);
        return o == null ? "" : o.optString("nombre", "");
    }

    public static boolean admin(Context contexto) {
        JSONObject o = datos(contexto);
        return o != null && o.optBoolean("admin", false);
    }

    public static void borrar(Context contexto) {
        prefs(contexto).edit().remove(CLAVE_DATOS).apply();
    }
}
