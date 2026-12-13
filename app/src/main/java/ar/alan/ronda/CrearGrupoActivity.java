package ar.alan.ronda;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

/** Crear un grupo nuevo. */
public class CrearGrupoActivity extends Activity {

    private EditText campo;
    private Button botonCrear;
    private TextView estado;
    private Voz voz;
    private boolean ocupado = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Sesion.hay(this)) {
            finish();
            return;
        }

        setContentView(R.layout.activity_crear_grupo);
        campo = (EditText) findViewById(R.id.campo_nombre_grupo);
        botonCrear = (Button) findViewById(R.id.boton_crear_grupo);
        estado = (TextView) findViewById(R.id.estado);
        voz = new Voz(this, null);

        botonCrear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                crear();
            }
        });
        findViewById(R.id.boton_volver).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        String ayuda = getString(R.string.crear_grupo_ayuda);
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

    private void decir(String texto) {
        estado.setText(texto);
        if (voz != null) {
            voz.decir(texto);
        }
    }

    private void crear() {
        if (ocupado) {
            return;
        }
        final String nombre = campo.getText().toString().trim();
        if (nombre.length() == 0) {
            decir(getString(R.string.crear_grupo_falta_nombre));
            campo.requestFocus();
            return;
        }
        if (!Api.hayRed(this)) {
            decir(getString(R.string.sin_red));
            return;
        }
        ocupado = true;
        botonCrear.setEnabled(false);
        estado.setText(getString(R.string.creando_grupo));
        new Thread(new Runnable() {
            @Override
            public void run() {
                Api.Grupo creado = null;
                String error = null;
                try {
                    creado = Api.crearGrupo(Sesion.token(CrearGrupoActivity.this), nombre);
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final Api.Grupo g = creado;
                final String fe = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        ocupado = false;
                        botonCrear.setEnabled(true);
                        if (fe != null) {
                            Sonidos.reproducir(CrearGrupoActivity.this, Sonidos.ERROR);
                            decir(fe);
                            return;
                        }
                        String nombreFinal = (g != null && g.nombre != null && g.nombre.length() > 0)
                                ? g.nombre : nombre;
                        decir(getString(R.string.grupo_creado, nombreFinal));
                        if (g != null && g.id > 0) {
                            Intent i = new Intent(CrearGrupoActivity.this, ChatActivity.class);
                            i.putExtra("grupo_id", g.id);
                            i.putExtra("nombre", nombreFinal);
                            i.putExtra("mundial", false);
                            i.putExtra("creador_yo", true);
                            startActivity(i);
                        }
                        finish();
                    }
                });
            }
        }).start();
    }
}
