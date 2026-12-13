package ar.alan.ronda;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

/** Opciones de un grupo: sumar gente, expulsar, salir, borrar. */
public class GrupoActivity extends Activity {

    private long grupoId;
    private String nombre = "";
    private boolean mundial;
    private boolean creadorYo;

    private EditText campoSumar;
    private EditText campoExpulsar;
    private Button botonSumar;
    private Button botonExpulsar;
    private Button botonSalir;
    private Button botonBorrar;
    private Button botonSilenciar;
    private TextView estado;
    private Voz voz;
    private boolean ocupado = false;
    private boolean confirmandoBorrar = false;
    private boolean confirmandoSalir = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Sesion.hay(this)) {
            finish();
            return;
        }
        grupoId = getIntent().getLongExtra("grupo_id", 0);
        nombre = getIntent().getStringExtra("nombre");
        if (nombre == null) {
            nombre = "";
        }
        mundial = getIntent().getBooleanExtra("mundial", false);
        creadorYo = getIntent().getBooleanExtra("creador_yo", false);
        if (grupoId == 0) {
            finish();
            return;
        }

        setContentView(R.layout.activity_grupo);
        setTitle(getString(R.string.grupo_opciones_titulo, nombre));

        campoSumar = (EditText) findViewById(R.id.campo_sumar);
        campoExpulsar = (EditText) findViewById(R.id.campo_expulsar);
        botonSumar = (Button) findViewById(R.id.boton_sumar);
        botonExpulsar = (Button) findViewById(R.id.boton_expulsar);
        botonSalir = (Button) findViewById(R.id.boton_salir_grupo);
        botonBorrar = (Button) findViewById(R.id.boton_borrar_grupo);
        botonSilenciar = (Button) findViewById(R.id.boton_silenciar);
        estado = (TextView) findViewById(R.id.estado);
        voz = new Voz(this, null);

        boolean puedeAdministrar = !mundial && (creadorYo || Sesion.admin(this));

        // En el grupo mundial no se suma, no se expulsa, no se sale ni se borra.
        if (mundial || !puedeAdministrar) {
            campoSumar.setVisibility(View.GONE);
            botonSumar.setVisibility(View.GONE);
            campoExpulsar.setVisibility(View.GONE);
            botonExpulsar.setVisibility(View.GONE);
        }
        if (mundial || !puedeAdministrar) {
            botonBorrar.setVisibility(View.GONE);
        }
        if (mundial) {
            botonSalir.setVisibility(View.GONE);
        }

        botonSumar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sumar();
            }
        });
        botonExpulsar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                expulsar();
            }
        });
        botonSalir.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                salir();
            }
        });
        botonSilenciar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                alternarSilencio();
            }
        });
        actualizarBotonSilencio();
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

        String ayuda;
        if (mundial) {
            ayuda = getString(R.string.grupo_mundial_ayuda);
        } else if (puedeAdministrar) {
            ayuda = getString(R.string.grupo_admin_ayuda, nombre);
        } else {
            ayuda = getString(R.string.grupo_miembro_ayuda, nombre);
        }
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

    /** Silencia el grupo o le devuelve el sonido. Queda guardado en el teléfono. */
    private void alternarSilencio() {
        boolean estabaSilenciado = Almacen.silenciado(this, grupoId);
        Almacen.guardarSilenciado(this, grupoId, !estabaSilenciado);
        actualizarBotonSilencio();
        if (estabaSilenciado) {
            decir(getString(R.string.grupo_con_sonido, nombre));
        } else {
            decir(getString(R.string.grupo_silenciado, nombre));
        }
    }

    private void actualizarBotonSilencio() {
        boolean silenciado = Almacen.silenciado(this, grupoId);
        botonSilenciar.setText(getString(silenciado ? R.string.activar_sonido_grupo : R.string.silenciar_grupo));
        botonSilenciar.setContentDescription(getString(silenciado
                ? R.string.activar_sonido_grupo_desc : R.string.silenciar_grupo_desc));
    }

    private void sumar() {
        if (ocupado) {
            return;
        }
        final String persona = campoSumar.getText().toString().trim();
        if (persona.length() == 0) {
            decir(getString(R.string.falta_nombre_usuario));
            campoSumar.requestFocus();
            return;
        }
        if (!Api.hayRed(this)) {
            decir(getString(R.string.sin_red));
            return;
        }
        ocupado = true;
        botonSumar.setEnabled(false);
        estado.setText(getString(R.string.sumando));
        new Thread(new Runnable() {
            @Override
            public void run() {
                Api.Miembro resultado = null;
                String error = null;
                try {
                    resultado = Api.sumarMiembro(Sesion.token(GrupoActivity.this), grupoId, persona);
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final Api.Miembro r = resultado;
                final String fe = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        ocupado = false;
                        botonSumar.setEnabled(true);
                        if (fe != null) {
                            Sonidos.reproducir(GrupoActivity.this, Sonidos.ERROR);
                            decir(fe);
                            return;
                        }
                        campoSumar.setText("");
                        if (r != null && r.yaEstaba) {
                            decir(getString(R.string.ya_estaba, r.nombre));
                        } else {
                            decir(getString(R.string.sumo_bien, r == null ? persona : r.nombre));
                        }
                    }
                });
            }
        }).start();
    }

    private void expulsar() {
        if (ocupado) {
            return;
        }
        final String persona = campoExpulsar.getText().toString().trim();
        if (persona.length() == 0) {
            decir(getString(R.string.falta_nombre_usuario));
            campoExpulsar.requestFocus();
            return;
        }
        if (!Api.hayRed(this)) {
            decir(getString(R.string.sin_red));
            return;
        }
        ocupado = true;
        botonExpulsar.setEnabled(false);
        estado.setText(getString(R.string.expulsando));
        new Thread(new Runnable() {
            @Override
            public void run() {
                String error = null;
                try {
                    Api.expulsarMiembro(Sesion.token(GrupoActivity.this), grupoId, persona);
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final String fe = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        ocupado = false;
                        botonExpulsar.setEnabled(true);
                        if (fe != null) {
                            Sonidos.reproducir(GrupoActivity.this, Sonidos.ERROR);
                            decir(fe);
                            return;
                        }
                        campoExpulsar.setText("");
                        decir(getString(R.string.expulse_bien, persona));
                    }
                });
            }
        }).start();
    }

    private void salir() {
        if (ocupado) {
            return;
        }
        if (!confirmandoSalir) {
            confirmandoSalir = true;
            botonSalir.setText(getString(R.string.salir_grupo_confirmar));
            decir(getString(R.string.salir_grupo_seguro, nombre));
            return;
        }
        if (!Api.hayRed(this)) {
            decir(getString(R.string.sin_red));
            return;
        }
        ocupado = true;
        botonSalir.setEnabled(false);
        estado.setText(getString(R.string.saliendo));
        new Thread(new Runnable() {
            @Override
            public void run() {
                String error = null;
                try {
                    Api.salirGrupo(Sesion.token(GrupoActivity.this), grupoId);
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final String fe = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        ocupado = false;
                        botonSalir.setEnabled(true);
                        confirmandoSalir = false;
                        botonSalir.setText(getString(R.string.salir_grupo));
                        if (fe != null) {
                            Sonidos.reproducir(GrupoActivity.this, Sonidos.ERROR);
                            decir(fe);
                            return;
                        }
                        decir(getString(R.string.saliste_grupo, nombre));
                        setResult(RESULT_OK);
                        finish();
                    }
                });
            }
        }).start();
    }

    private void borrar() {
        if (ocupado) {
            return;
        }
        if (!confirmandoBorrar) {
            confirmandoBorrar = true;
            botonBorrar.setText(getString(R.string.borrar_grupo_confirmar));
            decir(getString(R.string.borrar_grupo_seguro, nombre));
            return;
        }
        if (!Api.hayRed(this)) {
            decir(getString(R.string.sin_red));
            return;
        }
        ocupado = true;
        botonBorrar.setEnabled(false);
        estado.setText(getString(R.string.borrando));
        new Thread(new Runnable() {
            @Override
            public void run() {
                String error = null;
                try {
                    Api.borrarGrupo(Sesion.token(GrupoActivity.this), grupoId);
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final String fe = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        ocupado = false;
                        botonBorrar.setEnabled(true);
                        confirmandoBorrar = false;
                        botonBorrar.setText(getString(R.string.borrar_grupo));
                        if (fe != null) {
                            Sonidos.reproducir(GrupoActivity.this, Sonidos.ERROR);
                            decir(fe);
                            return;
                        }
                        decir(getString(R.string.borre_grupo, nombre));
                        setResult(RESULT_OK);
                        finish();
                    }
                });
            }
        }).start();
    }
}
