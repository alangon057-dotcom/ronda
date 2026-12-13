package ar.alan.ronda;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

/**
 * Recibe los avisos del servidor. El aviso es solo un toque en el hombro: no
 * trae el texto del mensaje, solo dice "hay algo nuevo". El mensaje se busca
 * con la misma revisión de siempre (clase Chequeo), así se guarda cifrado, se
 * respeta el grupo silenciado y suena y se dice igual que hoy.
 */
public class AvisosPush extends FirebaseMessagingService {

    @Override
    public void onNewToken(String token) {
        Push.guardarToken(this, token);
        if (Sesion.hay(this)) {
            Push.enviarToken(this, token);
        }
    }

    @Override
    public void onMessageReceived(RemoteMessage mensaje) {
        Push.anotarLlegada(this, System.currentTimeMillis());
        if (PrimerPlano.activo()) {
            // La app está adelante y la pantalla se refresca sola.
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Chequeo.revisar(AvisosPush.this);
                } catch (Exception ignorada) {
                }
            }
        }).start();
    }
}
