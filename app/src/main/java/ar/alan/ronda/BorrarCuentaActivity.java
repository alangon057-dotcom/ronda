package ar.alan.ronda;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

/**
 * Pantalla del administrador: borrar la cuenta de alguien.
 * Sus mensajes quedan en las conversaciones, marcados como de una cuenta borrada.
 */
public class BorrarCuentaActivity extends Activity {

    private EditText campoNombre;
    private Button botonBorrar;
    private TextView estado;
    private Voz voz;
    private boolean ocupado = false;
    private boolean confirmando = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Sesion.hay(this) || !Sesion.admin(this)) {
            finish();
            return;
        }

        setContentView(R.layout.activity_borrar_cuenta);
        campoNombre = (EditText) findViewById(R.id.campo_nombre_cuenta);
        botonBorrar = (Button) findViewById(R.id.boton_borrar_cuenta);
        estado = (TextView) findViewById(R.id.estado);
        voz = new Voz(this, null);

        botonBorrar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                borrar();
            }
        });
        findViewById(R.id.boton_volver).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        String ayuda = getString(R.string.borrar_cuenta_ayuda);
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

    private void borrar() {
        if (ocupado) {
            return;
        }
        final String nombre = campoNombre.getText().toString().trim();
        if (nombre.length() == 0) {
            decir(getString(R.string.falta_nombre_usuario));
            campoNombre.requestFocus();
            return;
        }
        if (!confirmando) {
            confirmando = true;
            botonBorrar.setText(getString(R.string.borrar_cuenta_confirmar));
            botonBorrar.setContentDescription(getString(R.string.borrar_cuenta_confirmar));
            decir(getString(R.string.borrar_cuenta_seguro, nombre));
            return;
        }
        if (!Api.hayRed(this)) {
            decir(getString(R.string.sin_red));
            return;
        }
        ocupado = true;
        botonBorrar.setEnabled(false);
        estado.setText(getString(R.string.borrando_cuenta));
        new Thread(new Runnable() {
            @Override
            public void run() {
                String error = null;
                boolean sinSesion = false;
                try {
                    Api.borrarUsuario(Sesion.token(BorrarCuentaActivity.this), nombre);
                } catch (Api.Error e) {
                    error = e.corto;
                    sinSesion = e.sinSesion();
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final String fe = error;
                final boolean fs = sinSesion;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        ocupado = false;
                        botonBorrar.setEnabled(true);
                        confirmando = false;
                        botonBorrar.setText(getString(R.string.boton_borrar_cuenta));
                        botonBorrar.setContentDescription(getString(R.string.boton_borrar_cuenta_desc));
                        if (fs) {
                            Sesion.borrar(BorrarCuentaActivity.this);
                            decir(getString(R.string.sesion_vencida));
                            Intent i = new Intent(BorrarCuentaActivity.this, EntradaActivity.class);
                            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(i);
                            finish();
                            return;
                        }
                        if (fe != null) {
                            Sonidos.reproducir(BorrarCuentaActivity.this, Sonidos.ERROR);
                            decir(fe);
                            return;
                        }
                        campoNombre.setText("");
                        decir(getString(R.string.cuenta_borrada, nombre));
                    }
                });
            }
        }).start();
    }

    private void decir(String texto) {
        estado.setText(texto);
        if (voz != null) {
            voz.decir(texto);
        }
    }
}
