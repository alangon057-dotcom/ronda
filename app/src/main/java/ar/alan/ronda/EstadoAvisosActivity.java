package ar.alan.ronda;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Estado de los avisos: dice por voz si el servicio está andando, cuándo fue el
 * último chequeo y, si se frenó, qué hacer. Además deja reengancharlo con un toque.
 */
public class EstadoAvisosActivity extends Activity {

    private TextView estado;
    private Voz voz;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Sesion.hay(this)) {
            finish();
            return;
        }

        setContentView(R.layout.activity_estado_avisos);
        estado = (TextView) findViewById(R.id.estado);
        voz = new Voz(this, null);
        Sonidos.preparar(this);

        findViewById(R.id.boton_reenganchar).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                reenganchar();
            }
        });
        findViewById(R.id.boton_volver).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        decir(informe());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (voz != null) {
            voz.cerrar();
        }
    }

    private void decir(String texto) {
        estado.setText(texto);
        if (voz != null) {
            voz.decir(texto);
        }
    }

    /** El estado, en una frase que se pueda decir en voz alta. */
    private String informe() {
        if (Config.SOLO_PUSH) {
            String estado = Push.estado(this);
            if ("apagado".equals(estado)) {
                return getString(R.string.estado_push_apagado);
            }
            if ("sin_servicios".equals(estado)) {
                return getString(R.string.estado_push_sin_servicios);
            }
            if ("sin_registro".equals(estado)) {
                // Se reintenta al abrir la pantalla: si sigue así, algo frena el registro.
                Push.registrar(this);
                return getString(R.string.estado_push_sin_registro);
            }
            long ultimoPush = Push.ultimaLlegada(this);
            if (ultimoPush <= 0) {
                return getString(R.string.estado_push_nunca);
            }
            return getString(R.string.estado_push, hora(ultimoPush));
        }
        boolean andando = AvisoService.estaCorriendo();
        long ultimo = Almacen.ultimoChequeo(this);
        long ahora = System.currentTimeMillis();
        boolean alDia = ultimo > 0 && (ahora - ultimo) < Config.CHEQUEO_VIEJO_MS;
        String hora = hora(ultimo);
        if (andando && alDia) {
            return getString(R.string.avisos_andando, hora);
        }
        if (alDia) {
            // Hubo chequeo hace poquito pero el servicio no está: está en modo lento.
            return getString(R.string.avisos_lentos, hora);
        }
        if (ultimo > 0) {
            return getString(R.string.avisos_frenados, hora);
        }
        return getString(R.string.avisos_nunca);
    }

    private String hora(long cuando) {
        return new SimpleDateFormat("HH:mm", new Locale("es", "AR")).format(new Date(cuando));
    }

    private void reenganchar() {
        if (Config.SOLO_PUSH) {
            // Con push no hay nada que reenganchar: se vuelve a pedir el registro
            // del teléfono y se dice cómo está.
            Push.registrar(this);
            decir(informe());
            return;
        }
        if (!Api.hayServidorConfigurado()) {
            decir(getString(R.string.sin_servidor));
            return;
        }
        decir(getString(R.string.avisos_reenganchando));
        Almacen.marcarParadaVoluntaria(this, false);
        ReengancheJobService.programar(this);
        Notificador.programarChequeo(this);
        Notificador.cancelarModoLento(this);
        AvisoService.asegurar(this);
        Reenganche.programar(this, Config.ESPERA_REENGANCHE_MS);
        decir(getString(R.string.avisos_reenganchados));
    }
}
