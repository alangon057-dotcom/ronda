package ar.alan.ronda;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Revisión periódica de la alarma: delega en Chequeo. */
public class ChequeoReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(final Context contexto, Intent intent) {
        final PendingResult resultado = goAsync();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Chequeo.revisar(contexto);
                    if (!AvisoService.estaCorriendo() && Sesion.hay(contexto)
                            && !Almacen.paradaVoluntaria(contexto)) {
                        AvisoService.asegurar(contexto);
                    }
                } catch (Exception ignorada) {
                } finally {
                    resultado.finish();
                }
            }
        }).start();
    }
}
