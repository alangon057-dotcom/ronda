package ar.alan.ronda;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;

/** Pantalla para escuchar los cinco sonidos, uno por uno. */
public class ProbarSonidosActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_probar_sonidos);

        Sonidos.preparar(this);

        boton(R.id.son_enviado, Sonidos.ENVIAR_TEXTO);
        boton(R.id.son_grabando, Sonidos.GRABAR_EMPEZAR);
        boton(R.id.son_fin, Sonidos.GRABAR_TERMINAR);
        boton(R.id.son_nuevo, Sonidos.MENSAJE_NUEVO);
        boton(R.id.son_error, Sonidos.ERROR);

        Button volver = (Button) findViewById(R.id.boton_volver);
        volver.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
    }

    private void boton(int id, final int cual) {
        Button b = (Button) findViewById(id);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Sonidos.reproducir(ProbarSonidosActivity.this, cual);
            }
        });
    }
}
