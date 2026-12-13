package ar.alan.ronda;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

/** Pantalla del administrador: resetear la clave de alguien. */
public class AdminActivity extends Activity {

    private EditText campoNombre;
    private EditText campoClave;
    private Button botonResetear;
    private TextView estado;
    private Voz voz;
    private boolean ocupado = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Sesion.hay(this) || !Sesion.admin(this)) {
            finish();
            return;
        }

        setContentView(R.layout.activity_admin);
        campoNombre = (EditText) findViewById(R.id.campo_nombre_usuario);
        campoClave = (EditText) findViewById(R.id.campo_clave_nueva);
        botonResetear = (Button) findViewById(R.id.boton_resetear_clave);
        estado = (TextView) findViewById(R.id.estado);
        voz = new Voz(this, null);

        botonResetear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                resetear();
            }
        });
        findViewById(R.id.boton_volver).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        String ayuda = getString(R.string.admin_ayuda);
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

    private void resetear() {
        if (ocupado) {
            return;
        }
        final String nombre = campoNombre.getText().toString().trim();
        final String clave = campoClave.getText().toString();
        if (nombre.length() == 0) {
            decir(getString(R.string.falta_nombre_usuario));
            campoNombre.requestFocus();
            return;
        }
        if (clave.length() < 4) {
            decir(getString(R.string.clave_corta));
            campoClave.requestFocus();
            return;
        }
        if (!Api.hayRed(this)) {
            decir(getString(R.string.sin_red));
            return;
        }
        ocupado = true;
        botonResetear.setEnabled(false);
        estado.setText(getString(R.string.resetando));
        new Thread(new Runnable() {
            @Override
            public void run() {
                String error = null;
                boolean sinSesion = false;
                try {
                    Api.resetClave(Sesion.token(AdminActivity.this), nombre, clave);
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
                        botonResetear.setEnabled(true);
                        if (fs) {
                            Sesion.borrar(AdminActivity.this);
                            decir(getString(R.string.sesion_vencida));
                            Intent i = new Intent(AdminActivity.this, EntradaActivity.class);
                            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(i);
                            finish();
                            return;
                        }
                        if (fe != null) {
                            Sonidos.reproducir(AdminActivity.this, Sonidos.ERROR);
                            decir(fe);
                            return;
                        }
                        campoClave.setText("");
                        decir(getString(R.string.clave_reseteada, nombre));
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
