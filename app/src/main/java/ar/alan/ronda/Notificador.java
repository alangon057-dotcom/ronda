package ar.alan.ronda;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;

/**
 * Canales de notificación, aviso de mensajes nuevos y alarma de revisión.
 * Hay dos canales de mensajes con sonidos distintos: uno para los privados y
 * otro para los grupos.
 */
public class Notificador {

    private static final String CANAL_PRIVADO = "mensajes_privado";
    private static final String CANAL_GRUPO = "mensajes_grupo";
    private static final String CANAL_AVISOS = "avisos";
    /** Canal de la notificación fija del servicio, sin sonido. */
    private static final String CANAL_SERVICIO = "servicio";
    /** Canal sin sonido ni vibración, para los grupos silenciados. */
    private static final String CANAL_SILENCIADO = "mensajes_silenciados";
    private static final int ID_NOTIFICACION = 71;
    private static final int ID_FALLA = 72;
    private static final int ID_ALARMA = 3;
    private static final int ID_SILENCIADA = 73;
    private static final int ID_MODO_LENTO = 74;
    /** El id de la notificación fija del servicio. */
    public static final int ID_SERVICIO = 70;

    public static void crearCanal(Context contexto) {
        try {
            NotificationManager gestor = (NotificationManager) contexto.getSystemService(Context.NOTIFICATION_SERVICE);
            if (gestor == null || Build.VERSION.SDK_INT < 26) {
                return;
            }
            AudioAttributes atributos = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            NotificationChannel privado = new NotificationChannel(CANAL_PRIVADO, "Mensajes privados",
                    NotificationManager.IMPORTANCE_HIGH);
            privado.setDescription("Avisa cuando alguien te escribe en privado.");
            privado.setSound(sonido(contexto, R.raw.sonido_nuevo), atributos);
            privado.enableVibration(true);
            gestor.createNotificationChannel(privado);

            NotificationChannel grupo = new NotificationChannel(CANAL_GRUPO, "Mensajes de grupos",
                    NotificationManager.IMPORTANCE_HIGH);
            grupo.setDescription("Avisa cuando alguien escribe en un grupo.");
            grupo.setSound(sonido(contexto, R.raw.sonido_grupo), atributos);
            grupo.enableVibration(true);
            gestor.createNotificationChannel(grupo);

            NotificationChannel callado = new NotificationChannel(CANAL_SILENCIADO, "Grupos silenciados",
                    NotificationManager.IMPORTANCE_LOW);
            callado.setDescription("Mensajes de los grupos que silenciaste: llegan, pero sin sonido.");
            callado.setSound(null, null);
            callado.enableVibration(false);
            gestor.createNotificationChannel(callado);

            NotificationChannel servicio = new NotificationChannel(CANAL_SERVICIO, "Ronda conectada",
                    NotificationManager.IMPORTANCE_MIN);
            servicio.setDescription("Mantiene la app atenta a los mensajes nuevos.");
            servicio.setShowBadge(false);
            gestor.createNotificationChannel(servicio);

            NotificationChannel avisos = new NotificationChannel(CANAL_AVISOS, "Avisos de Ronda",
                    NotificationManager.IMPORTANCE_DEFAULT);
            avisos.setDescription("Avisa cuando la app no puede conectarse con el servidor.");
            gestor.createNotificationChannel(avisos);
        } catch (Exception ignorada) {
        }
    }

    private static Uri sonido(Context contexto, int recurso) {
        return Uri.parse("android.resource://" + contexto.getPackageName() + "/" + recurso);
    }

    public static boolean notificacionesActivas(Context contexto) {
        try {
            NotificationManager gestor = (NotificationManager) contexto.getSystemService(Context.NOTIFICATION_SERVICE);
            if (gestor == null) {
                return false;
            }
            if (Build.VERSION.SDK_INT >= 24 && !gestor.areNotificationsEnabled()) {
                return false;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel canal = gestor.getNotificationChannel(CANAL_PRIVADO);
                if (canal != null && canal.getImportance() == NotificationManager.IMPORTANCE_NONE) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static PendingIntent abrirApp(Context contexto) {
        Intent i = new Intent(contexto, UsuariosActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int banderas = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            banderas |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getActivity(contexto, 1, i, banderas);
    }

    public static void notificarMensajes(Context contexto, List<Mensaje> nuevos, long yo) {
        if (nuevos == null || nuevos.isEmpty()) {
            return;
        }
        // Los mensajes de un grupo silenciado llegan igual, pero sin sonido ni vibración.
        List<Mensaje> conSonido = new ArrayList<Mensaje>();
        List<Mensaje> callados = new ArrayList<Mensaje>();
        for (int i = 0; i < nuevos.size(); i++) {
            Mensaje m = nuevos.get(i);
            if (m.grupo > 0 && Almacen.silenciado(contexto, m.grupo)) {
                callados.add(m);
            } else {
                conSonido.add(m);
            }
        }
        if (!conSonido.isEmpty()) {
            notificar(contexto, conSonido, yo, false);
        }
        if (!callados.isEmpty()) {
            notificar(contexto, callados, yo, true);
        }
    }

    private static void notificar(Context contexto, List<Mensaje> nuevos, long yo, boolean silencio) {
        if (nuevos == null || nuevos.isEmpty()) {
            return;
        }
        try {
            crearCanal(contexto);
            boolean deGrupo = false;
            for (int i = 0; i < nuevos.size(); i++) {
                if (nuevos.get(i).grupo > 0) {
                    deGrupo = true;
                    break;
                }
            }
            // Con el micrófono abierto, la notificación sale por el canal callado:
            // si sonara, el sonido quedaría grabado dentro del mensaje de voz.
            boolean callar = Microfono.abierto();
            String canal = (silencio || callar)
                    ? CANAL_SILENCIADO : (deGrupo ? CANAL_GRUPO : CANAL_PRIVADO);

            String titulo;
            StringBuilder cuerpo = new StringBuilder();
            if (nuevos.size() == 1) {
                Mensaje m = nuevos.get(0);
                if (m.grupo > 0) {
                    String donde = m.grupoNombre != null && m.grupoNombre.length() > 0
                            ? m.grupoNombre : "un grupo";
                    titulo = "Mensaje nuevo en " + donde;
                } else {
                    titulo = "Mensaje nuevo de " + m.quien(yo);
                }
                cuerpo.append(m.paraNotificacion(yo));
            } else {
                titulo = nuevos.size() + " mensajes nuevos";
                int desde = Math.max(0, nuevos.size() - 3);
                for (int i = desde; i < nuevos.size(); i++) {
                    if (cuerpo.length() > 0) {
                        cuerpo.append('\n');
                    }
                    cuerpo.append(nuevos.get(i).paraNotificacion(yo));
                }
            }
            if (silencio) {
                titulo = titulo + " (grupo silenciado)";
            }
            NotificationManager gestor = (NotificationManager) contexto.getSystemService(Context.NOTIFICATION_SERVICE);
            if (gestor == null) {
                return;
            }
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                b = new Notification.Builder(contexto, canal);
            } else {
                b = new Notification.Builder(contexto);
            }
            b.setSmallIcon(android.R.drawable.sym_action_chat)
                    .setContentTitle(titulo)
                    .setContentText(cuerpo.toString())
                    .setStyle(new Notification.BigTextStyle().bigText(cuerpo.toString()))
                    .setCategory(Notification.CATEGORY_MESSAGE)
                    .setPriority((silencio || callar) ? Notification.PRIORITY_LOW : Notification.PRIORITY_HIGH)
                    .setContentIntent(abrirApp(contexto))
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(false);
            if (silencio || callar) {
                b.setSound(null);
            }
            gestor.notify(silencio ? ID_SILENCIADA : ID_NOTIFICACION, b.build());
        } catch (Exception ignorada) {
        }
    }

    public static void notificarPrueba(Context contexto) {
        try {
            crearCanal(contexto);
            NotificationManager gestor = (NotificationManager) contexto.getSystemService(Context.NOTIFICATION_SERVICE);
            if (gestor == null) {
                return;
            }
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                b = new Notification.Builder(contexto, CANAL_PRIVADO);
            } else {
                b = new Notification.Builder(contexto);
            }
            b.setSmallIcon(android.R.drawable.sym_action_chat)
                    .setContentTitle("Notificación de prueba")
                    .setContentText("Esta es una prueba. Si podés leer o escuchar esto, las notificaciones de Ronda funcionan.")
                    .setStyle(new Notification.BigTextStyle().bigText(
                            "Esta es una prueba. Si podés leer o escuchar esto, las notificaciones de Ronda funcionan."))
                    .setCategory(Notification.CATEGORY_MESSAGE)
                    .setPriority(Notification.PRIORITY_HIGH)
                    .setContentIntent(abrirApp(contexto))
                    .setAutoCancel(true);
            gestor.notify(ID_NOTIFICACION + 1, b.build());
        } catch (Exception ignorada) {
        }
    }

    public static void notificarFalla(Context contexto, String corto) {
        if (Microfono.abierto()) {
            // Suena: se grabaría. El próximo chequeo fallido lo vuelve a avisar.
            return;
        }
        try {
            crearCanal(contexto);
            NotificationManager gestor = (NotificationManager) contexto.getSystemService(Context.NOTIFICATION_SERVICE);
            if (gestor == null) {
                return;
            }
            String texto = corto == null || corto.length() == 0
                    ? "No puedo conectarme con el servidor. Revisá la conexión."
                    : corto;
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                b = new Notification.Builder(contexto, CANAL_AVISOS);
            } else {
                b = new Notification.Builder(contexto);
            }
            b.setSmallIcon(android.R.drawable.sym_action_chat)
                    .setContentTitle("Ronda no puede conectarse")
                    .setContentText(texto)
                    .setStyle(new Notification.BigTextStyle().bigText(texto))
                    .setCategory(Notification.CATEGORY_ERROR)
                    .setContentIntent(abrirApp(contexto))
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true);
            gestor.notify(ID_FALLA, b.build());
        } catch (Exception ignorada) {
        }
    }

    public static void cancelarFalla(Context contexto) {
        try {
            NotificationManager gestor = (NotificationManager) contexto.getSystemService(Context.NOTIFICATION_SERVICE);
            if (gestor != null) {
                gestor.cancel(ID_FALLA);
            }
        } catch (Exception ignorada) {
        }
    }

    public static void cancelar(Context contexto) {
        try {
            NotificationManager gestor = (NotificationManager) contexto.getSystemService(Context.NOTIFICATION_SERVICE);
            if (gestor != null) {
                gestor.cancel(ID_NOTIFICACION);
            }
        } catch (Exception ignorada) {
        }
    }

    // ---------- notificación fija del servicio ----------

    /** "Último chequeo 18:57", o que todavía no chequeó. */
    public static String textoUltimoChequeo(Context contexto) {
        long cuando = Almacen.ultimoChequeo(contexto);
        if (cuando <= 0) {
            return "Todavía no chequeó";
        }
        String hora = new java.text.SimpleDateFormat("HH:mm", new java.util.Locale("es", "AR"))
                .format(new java.util.Date(cuando));
        return "Último chequeo " + hora;
    }

    public static Notification notificacionServicio(Context contexto, String texto) {
        crearCanal(contexto);
        Intent abrir = new Intent(contexto, UsuariosActivity.class);
        abrir.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int banderas = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            banderas |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pendiente = PendingIntent.getActivity(contexto, 3, abrir, banderas);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            b = new Notification.Builder(contexto, CANAL_SERVICIO);
        } else {
            b = new Notification.Builder(contexto);
        }
        return b.setSmallIcon(android.R.drawable.sym_action_chat)
                .setContentTitle("Ronda, atenta a los mensajes")
                .setContentText(texto)
                .setStyle(new Notification.BigTextStyle().bigText(texto))
                .setPriority(Notification.PRIORITY_MIN)
                .setContentIntent(pendiente)
                .setOngoing(true)
                .build();
    }

    /** Vuelve a poner la notificación fija con la hora del último chequeo. */
    public static void actualizarServicio(Context contexto, String texto) {
        try {
            NotificationManager gestor = (NotificationManager) contexto.getSystemService(Context.NOTIFICATION_SERVICE);
            if (gestor != null) {
                gestor.notify(ID_SERVICIO, notificacionServicio(contexto, texto));
            }
        } catch (Exception ignorada) {
        }
    }

    // ---------- modo lento ----------

    /**
     * Avisa una sola vez cada tanto que el sistema frenó el servicio y que los
     * avisos pasaron a revisarse cada 15 minutos, sin repetirse todo el tiempo.
     */
    public static void avisarModoLento(Context contexto) {
        try {
            long ahora = System.currentTimeMillis();
            long antes = Almacen.ultimoAvisoLento(contexto);
            if (antes > 0 && ahora - antes < Config.ESPERA_AVISO_LENTO_MS) {
                return;
            }
            Almacen.marcarAvisoLento(contexto, ahora);
            crearCanal(contexto);
            NotificationManager gestor = (NotificationManager) contexto.getSystemService(Context.NOTIFICATION_SERVICE);
            if (gestor == null) {
                return;
            }
            String texto = "El teléfono frenó los avisos al instante. Ronda se sigue fijando cada 15 minutos. "
                    + "Para que vuelvan al instante, abrí Ronda.";
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                b = new Notification.Builder(contexto, CANAL_AVISOS);
            } else {
                b = new Notification.Builder(contexto);
            }
            b.setSmallIcon(android.R.drawable.sym_action_chat)
                    .setContentTitle("Los avisos quedaron en modo lento")
                    .setContentText(texto)
                    .setStyle(new Notification.BigTextStyle().bigText(texto))
                    .setCategory(Notification.CATEGORY_STATUS)
                    .setContentIntent(abrirApp(contexto))
                    .setAutoCancel(true);
            gestor.notify(ID_MODO_LENTO, b.build());
        } catch (Exception ignorada) {
        }
    }

    public static void cancelarModoLento(Context contexto) {
        try {
            NotificationManager gestor = (NotificationManager) contexto.getSystemService(Context.NOTIFICATION_SERVICE);
            if (gestor != null) {
                gestor.cancel(ID_MODO_LENTO);
            }
        } catch (Exception ignorada) {
        }
    }

    /** Revisión de respaldo sin despertar el teléfono: RTC (no WAKEUP) e inexacta. */
    public static void programarChequeo(Context contexto) {
        try {
            AlarmManager gestor = (AlarmManager) contexto.getSystemService(Context.ALARM_SERVICE);
            if (gestor == null) {
                return;
            }
            Intent i = new Intent(contexto, ChequeoReceiver.class);
            int banderas = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) {
                banderas |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pendiente = PendingIntent.getBroadcast(contexto, ID_ALARMA, i, banderas);
            gestor.setInexactRepeating(AlarmManager.RTC,
                    System.currentTimeMillis() + Config.INTERVALO_CHEQUEO_MS,
                    Config.INTERVALO_CHEQUEO_MS, pendiente);
        } catch (Exception ignorada) {
        }
    }
}
