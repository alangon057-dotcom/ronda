package ar.alan.ronda;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

/**
 * Menú principal de opciones. Tres entradas nada más, agrupadas por para qué sirven:
 * la gente, la aplicación y la cuenta. Lo de todos los días no vive acá: está en Chats
 * y en la conversación.
 */
public class MasActivity extends Activity {

    private TextView estado;
    private Voz voz;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Sesion.hay(this)) {
            finish();
            return;
        }

        setContentView(R.layout.activity_mas);
        estado = (TextView) findViewById(R.id.estado);
        voz = new Voz(this, null);
        Sonidos.preparar(this);

        findViewById(R.id.boton_personas_grupos).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MasActivity.this, PersonasGruposActivity.class));
            }
        });
        findViewById(R.id.boton_aplicacion).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MasActivity.this, AplicacionActivity.class));
            }
        });
        findViewById(R.id.boton_cuenta).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MasActivity.this, CuentaActivity.class));
            }
        });
        findViewById(R.id.boton_volver).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        String ayuda = getString(R.string.mas_ayuda);
        estado.setText(ayuda);
        voz.decir(ayuda);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (voz != null) {
            voz.cerrar();
        }
    }
}
