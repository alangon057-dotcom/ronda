package ar.alan.ronda;

import org.json.JSONObject;

/** Un mensaje de una conversación, de texto o de voz. */
public class Mensaje {

    public long id;
    public long de;
    public String deNombre = "";
    /** La cuenta de quien lo mandó ya no existe: el mensaje queda, marcado. */
    public boolean deBorrado = false;
    public long para;
    /** 0 = privado; si no, el id del grupo. */
    public long grupo;
    /** Nombre del grupo, para el aviso. No se guarda en el archivo. */
    public String grupoNombre = "";
    public String tipo = "texto";
    public String texto = "";
    public String audio = "";
    public long creado;
    public int duracion;
    /** Para los mensajes propios: 0 enviado, 1 entregado, 2 leído. */
    public int estado = 0;

    /** "enviado", "entregado" o "leído", para leerlo en el renglón. */
    public String estadoPalabra() {
        if (estado >= 2) {
            return "leído";
        }
        if (estado == 1) {
            return "entregado";
        }
        return "enviado";
    }

    public boolean esAudio() {
        return "audio".equals(tipo);
    }

    public boolean esMio(long yo) {
        return de == yo;
    }

    public static Mensaje desdeJson(JSONObject o) {
        Mensaje m = new Mensaje();
        m.id = o.optLong("id", 0L);
        m.de = o.optLong("de", 0L);
        m.deNombre = o.optString("de_nombre", "");
        m.deBorrado = o.optBoolean("de_borrado", false);
        m.para = o.optLong("para", 0L);
        m.grupo = o.optLong("grupo", 0L);
        m.tipo = o.optString("tipo", "texto");
        m.texto = o.optString("texto", "");
        if (m.texto != null && m.texto.length() > Config.MAX_TEXTO_MENSAJE) {
            m.texto = m.texto.substring(0, Config.MAX_TEXTO_MENSAJE) + "…";
        }
        m.audio = o.optString("audio", "");
        // Un audio más grande que el tope no se acepta: se deja el mensaje sin audio.
        if (m.audio != null && m.audio.length() > Config.MAX_AUDIO_BASE64) {
            m.audio = "";
        }
        m.creado = o.optLong("creado", 0L);
        m.duracion = o.optInt("duracion", 0);
        m.estado = o.optInt("estado", 0);
        return m;
    }

    public JSONObject aJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("de", de);
            o.put("de_nombre", deNombre);
            o.put("de_borrado", deBorrado);
            o.put("para", para);
            o.put("grupo", grupo);
            o.put("tipo", tipo);
            o.put("texto", texto);
            o.put("audio", audio);
            o.put("creado", creado);
            o.put("duracion", duracion);
            o.put("estado", estado);
        } catch (Exception ignorada) {
        }
        return o;
    }

    /** Cómo se nombra al que escribió. */
    public String quien(long yo) {
        if (esMio(yo)) {
            return "Vos";
        }
        String nombre = deNombre != null && deNombre.trim().length() > 0
                ? deNombre.trim() : "Alguien";
        if (deBorrado) {
            return nombre + " (cuenta borrada)";
        }
        return nombre;
    }

    /** Texto que se muestra y se lee en voz alta para este mensaje. */
    public String paraMostrar(long yo) {
        if (esAudio()) {
            int segundos = duracion > 0 ? Math.max(1, duracion / 1000) : 0;
            if (segundos > 0) {
                return quien(yo) + ": mensaje de voz de " + segundos + " segundos";
            }
            return quien(yo) + ": mensaje de voz";
        }
        return quien(yo) + ": " + texto;
    }

    /** Texto corto para la notificación. */
    public String paraNotificacion(long yo) {
        if (esAudio()) {
            return quien(yo) + " mandó un mensaje de voz";
        }
        String t = texto == null ? "" : texto.trim();
        if (t.length() > 120) {
            t = t.substring(0, 120) + "…";
        }
        return quien(yo) + ": " + t;
    }
}
