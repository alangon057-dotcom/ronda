package ar.alan.ronda;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Deja armada una alarma para volver a levantar el servicio de avisos cuando
 * el sistema lo frena o cuando se saca la app de la lista de recientes.
 *
 * Es una alarma sola, que se dispara una vez. No usa alarmas exactas porque
 * para esto no hacen falta (y en Android 12 para arriba piden un permiso aparte).
 */
public class Reenganche {

    private static final int ID_ALARMA = 5;

    public static void programar(Context contexto, long enMs) {
        try {
            AlarmManager gestor = (AlarmManager) contexto.getSystemService(Context.ALARM_SERVICE);
            if (gestor == null) {
                return;
            }
            Intent i = new Intent(contexto, ReviveReceiver.class);
            int banderas = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) {
                banderas |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pendiente = PendingIntent.getBroadcast(contexto, ID_ALARMA, i, banderas);
            long cuando = System.currentTimeMillis() + Math.max(1000L, enMs);
            if (Build.VERSION.SDK_INT >= 23) {
                gestor.setAndAllowWhileIdle(AlarmManager.RTC, cuando, pendiente);
            } else {
                gestor.set(AlarmManager.RTC, cuando, pendiente);
            }
        } catch (Exception ignorada) {
        }
    }

    public static void cancelar(Context contexto) {
        try {
            AlarmManager gestor = (AlarmManager) contexto.getSystemService(Context.ALARM_SERVICE);
            if (gestor == null) {
                return;
            }
            Intent i = new Intent(contexto, ReviveReceiver.class);
            int banderas = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) {
                banderas |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pendiente = PendingIntent.getBroadcast(contexto, ID_ALARMA, i, banderas);
            gestor.cancel(pendiente);
        } catch (Exception ignorada) {
        }
    }
}
