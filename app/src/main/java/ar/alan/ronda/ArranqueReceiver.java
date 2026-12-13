package ar.alan.ronda;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Cuando se reinicia el teléfono (o se actualiza la app), vuelve a programar la revisión. */
public class ArranqueReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context contexto, Intent intent) {
        try {
            Notificador.crearCanal(contexto);
            Notificador.programarChequeo(contexto);
            ReengancheJobService.programar(contexto);
            if (Sesion.hay(contexto) && !Almacen.paradaVoluntaria(contexto)) {
                AvisoService.asegurar(contexto);
                Reenganche.programar(contexto, Config.ESPERA_REENGANCHE_MS);
            }
        } catch (Exception ignorada) {
        }
    }
}
