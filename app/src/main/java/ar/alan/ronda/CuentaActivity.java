package ar.alan.ronda;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

/**
 * Tu cuenta. Lo de todos los días no está acá: acá van las cosas que se tocan
 * una vez cada tanto y las que no tienen vuelta atrás, al final.
 */
public class CuentaActivity extends Activity {

    private TextView estado;
    private Voz voz;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Sesion.hay(this)) {
            finish();
            return;
        }

        setContentView(R.layout.activity_cuenta);
        estado = (TextView) findViewById(R.id.estado);
        voz = new Voz(this, null);
        Button botonSalir = (Button) findViewById(R.id.boton_salir);

        boolean admin = Sesion.admin(this);
        findViewById(R.id.boton_resetear).setVisibility(admin ? View.VISIBLE : View.GONE);
        findViewById(R.id.boton_borrar_cuenta).setVisibility(admin ? View.VISIBLE : View.GONE);

        findViewById(R.id.boton_resetear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(CuentaActivity.this, AdminActivity.class));
            }
        });
        findViewById(R.id.boton_borrar_cuenta).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(CuentaActivity.this, BorrarCuentaActivity.class));
            }
        });
        botonSalir.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Almacen.marcarParadaVoluntaria(CuentaActivity.this, true);
                Reenganche.cancelar(CuentaActivity.this);
                ReengancheJobService.cancelar(CuentaActivity.this);
                Notificador.cancelarModoLento(CuentaActivity.this);
                AvisoService.detener(CuentaActivity.this);
                Sesion.borrar(CuentaActivity.this);
                Almacen.limpiarTodo(CuentaActivity.this);
                Latido.parar();
                Intent i = new Intent(CuentaActivity.this, EntradaActivity.class);
                i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(i);
                finish();
            }
        });
        findViewById(R.id.boton_volver).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        String ayuda = getString(admin ? R.string.cuenta_ayuda : R.string.cuenta_ayuda_simple);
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
