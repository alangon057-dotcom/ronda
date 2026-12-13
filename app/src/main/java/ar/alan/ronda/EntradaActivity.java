package ar.alan.ronda;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

/** Pantalla de entrada: registrarse o entrar con nombre y clave. */
public class EntradaActivity extends Activity {

    private EditText campoNombre;
    private EditText campoClave;
    private Button botonEntrar;
    private Button botonRegistro;
    private TextView estado;
    private Voz voz;
    private boolean ocupado = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Sesion.hay(this)) {
            irAUsuarios();
            return;
        }

        setContentView(R.layout.activity_entrada);
        campoNombre = (EditText) findViewById(R.id.campo_nombre);
        campoClave = (EditText) findViewById(R.id.campo_clave);
        botonEntrar = (Button) findViewById(R.id.boton_entrar);
        botonRegistro = (Button) findViewById(R.id.boton_registro);
        estado = (TextView) findViewById(R.id.estado);
        voz = new Voz(this, null);

        botonEntrar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                entrar(false);
            }
        });
        botonRegistro.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                entrar(true);
            }
        });
        findViewById(R.id.boton_acerca).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(EntradaActivity.this, AcercaActivity.class));
            }
        });

        String aviso = getString(R.string.entrada_ayuda);
        estado.setText(aviso);
        voz.decir(aviso);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (voz != null) {
            voz.cerrar();
        }
    }

    private void entrar(final boolean registro) {
        if (ocupado) {
            return;
        }
        final String nombre = campoNombre.getText().toString().trim();
        final String clave = campoClave.getText().toString();
        if (nombre.length() == 0) {
            decir(getString(R.string.falta_nombre));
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
        botonEntrar.setEnabled(false);
        botonRegistro.setEnabled(false);
        estado.setText(registro ? getString(R.string.registrando) : getString(R.string.entrando));
        new Thread(new Runnable() {
            @Override
            public void run() {
                Api.Entrada resultado = null;
                String error = null;
                try {
                    resultado = registro ? Api.registro(nombre, clave) : Api.login(nombre, clave);
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final Api.Entrada r = resultado;
                final String fe = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        ocupado = false;
                        botonEntrar.setEnabled(true);
                        botonRegistro.setEnabled(true);
                        if (fe != null) {
                            Sonidos.reproducir(EntradaActivity.this, Sonidos.ERROR);
                            decir(fe);
                            return;
                        }
                        if (r == null || r.token.length() == 0) {
                            Sonidos.reproducir(EntradaActivity.this, Sonidos.ERROR);
                            decir(getString(R.string.entrada_rara));
                            return;
                        }
                        Sesion.guardar(EntradaActivity.this, r.usuario.id, r.usuario.nombre,
                                r.usuario.admin, r.token);
                        String saludo;
                        if (r.nombreAsignado) {
                            saludo = getString(R.string.nombre_asignado, r.usuario.nombre);
                        } else {
                            saludo = getString(R.string.bienvenida, r.usuario.nombre);
                        }
                        if (r.usuario.admin) {
                            saludo = saludo + " " + getString(R.string.sos_admin);
                        }
                        decir(saludo);
                        irAUsuarios();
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

    private void irAUsuarios() {
        Intent i = new Intent(this, UsuariosActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }
}
