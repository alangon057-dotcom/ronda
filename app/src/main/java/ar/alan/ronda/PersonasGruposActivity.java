package ar.alan.ronda;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

/** Personas y grupos: buscar a alguien para hablarle y crear un grupo. */
public class PersonasGruposActivity extends Activity {

    private TextView estado;
    private Voz voz;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Sesion.hay(this)) {
            finish();
            return;
        }

        setContentView(R.layout.activity_personas_grupos);
        estado = (TextView) findViewById(R.id.estado);
        voz = new Voz(this, null);

        findViewById(R.id.boton_buscar_persona).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(PersonasGruposActivity.this, BuscarActivity.class));
            }
        });
        findViewById(R.id.boton_crear_grupo).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(PersonasGruposActivity.this, CrearGrupoActivity.class));
            }
        });
        findViewById(R.id.boton_bloqueados).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(PersonasGruposActivity.this, BloqueadosActivity.class));
            }
        });
        findViewById(R.id.boton_volver).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        String ayuda = getString(R.string.personas_grupos_ayuda);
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
