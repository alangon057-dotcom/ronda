package ar.alan.ronda;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * La alarma de reenganche: si hay sesión y no cerró sesión a mano, vuelve a
 * levantar el servicio de avisos. Si Android no deja arrancarlo en ese momento,
 * no se insiste: quedan el trabajo periódico y la alarma de los 15 minutos.
 */
public class ReviveReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context contexto, Intent intent) {
        try {
            if (!Sesion.hay(contexto) || Almacen.paradaVoluntaria(contexto)) {
                return;
            }
            AvisoService.asegurar(contexto);
        } catch (Exception ignorada) {
        }
    }
}
