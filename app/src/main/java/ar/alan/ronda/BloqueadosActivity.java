package ar.alan.ronda;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Bloqueados: la lista de las personas que bloqueé, para desbloquearlas con un
 * toque. Si soy administrador, puedo ver además todos los bloqueos del sistema
 * y deshacer cualquiera.
 */
public class BloqueadosActivity extends Activity {

    private LinearLayout lista;
    private TextView estado;
    private Button botonTodos;
    private Voz voz;

    private final List<Api.Bloqueado> mios = new ArrayList<Api.Bloqueado>();
    private final List<Api.Bloqueo> todos = new ArrayList<Api.Bloqueo>();
    private boolean verTodos = false;
    private boolean cargando = false;
    private boolean ocupado = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Sesion.hay(this)) {
            finish();
            return;
        }

        setContentView(R.layout.activity_bloqueados);
        estado = (TextView) findViewById(R.id.estado);
        lista = (LinearLayout) findViewById(R.id.lista_bloqueados);
        botonTodos = (Button) findViewById(R.id.boton_todos_bloqueos);
        voz = new Voz(this, null);
        Sonidos.preparar(this);

        botonTodos.setVisibility(Sesion.admin(this) ? View.VISIBLE : View.GONE);
        botonTodos.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                verTodos = !verTodos;
                actualizarBotonTodos();
                cargar(true);
            }
        });
        findViewById(R.id.boton_volver).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        actualizarBotonTodos();
    }

    @Override
    protected void onResume() {
        super.onResume();
        cargar(true);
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

    private void actualizarBotonTodos() {
        botonTodos.setText(getString(verTodos ? R.string.bloqueados_mios : R.string.bloqueados_todos));
        botonTodos.setContentDescription(getString(verTodos
                ? R.string.bloqueados_mios_desc : R.string.bloqueados_todos_desc));
    }

    // ---------- carga ----------

    private void cargar(final boolean anunciar) {
        if (cargando) {
            return;
        }
        if (!Api.hayRed(this)) {
            estado.setText(getString(R.string.sin_red));
            return;
        }
        cargando = true;
        final boolean pedirTodos = verTodos && Sesion.admin(this);
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<Api.Bloqueado> listaMios = null;
                List<Api.Bloqueo> listaTodos = null;
                String error = null;
                boolean sinSesion = false;
                try {
                    if (pedirTodos) {
                        listaTodos = Api.bloqueosAdmin(Sesion.token(BloqueadosActivity.this));
                    } else {
                        listaMios = Api.bloqueados(Sesion.token(BloqueadosActivity.this));
                    }
                } catch (Api.Error e) {
                    error = e.corto;
                    sinSesion = e.sinSesion();
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final List<Api.Bloqueado> fm = listaMios;
                final List<Api.Bloqueo> ft = listaTodos;
                final String fe = error;
                final boolean fs = sinSesion;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        cargando = false;
                        if (fs) {
                            Sesion.borrar(BloqueadosActivity.this);
                            decir(getString(R.string.sesion_vencida));
                            irAEntrada();
                            return;
                        }
                        if (fe != null) {
                            Sonidos.reproducir(BloqueadosActivity.this, Sonidos.ERROR);
                            estado.setText(fe);
                            if (anunciar) {
                                voz.decir(fe);
                            }
                            return;
                        }
                        mios.clear();
                        if (fm != null) {
                            mios.addAll(fm);
                        }
                        todos.clear();
                        if (ft != null) {
                            todos.addAll(ft);
                        }
                        dibujar(anunciar);
                    }
                });
            }
        }).start();
    }

    private void dibujar(boolean anunciar) {
        lista.removeAllViews();
        if (verTodos) {
            if (todos.isEmpty()) {
                TextView vacio = new TextView(this);
                vacio.setText(getString(R.string.bloqueados_todos_nadie));
                vacio.setTextSize(18f);
                vacio.setPadding(8, 16, 8, 16);
                lista.addView(vacio);
                if (anunciar) {
                    decir(getString(R.string.bloqueados_todos_nadie));
                }
                return;
            }
            for (int i = 0; i < todos.size(); i++) {
                final Api.Bloqueo b = todos.get(i);
                Button fila = new Button(this);
                fila.setText(getString(R.string.fila_bloqueo, b.deNombre, b.aNombre));
                fila.setTextSize(20f);
                fila.setMinHeight(72);
                fila.setAllCaps(false);
                fila.setContentDescription(getString(R.string.fila_bloqueo_desc, b.deNombre, b.aNombre));
                fila.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        desbloquearAjeno(b);
                    }
                });
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                p.setMargins(0, 0, 0, 6);
                lista.addView(fila, p);
            }
            if (anunciar) {
                decir(getString(R.string.bloqueados_todos_cuantos, todos.size()));
            }
            return;
        }

        if (mios.isEmpty()) {
            TextView vacio = new TextView(this);
            vacio.setText(getString(R.string.bloqueados_nadie));
            vacio.setTextSize(18f);
            vacio.setPadding(8, 16, 8, 16);
            lista.addView(vacio);
            if (anunciar) {
                decir(getString(R.string.bloqueados_nadie));
            }
            return;
        }
        for (int i = 0; i < mios.size(); i++) {
            final Api.Bloqueado b = mios.get(i);
            Button fila = new Button(this);
            fila.setText(b.nombre);
            fila.setTextSize(20f);
            fila.setMinHeight(72);
            fila.setAllCaps(false);
            fila.setContentDescription(getString(R.string.fila_bloqueado_desc, b.nombre));
            fila.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    desbloquear(b.nombre);
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            p.setMargins(0, 0, 0, 6);
            lista.addView(fila, p);
        }
        if (anunciar) {
            if (mios.size() == 1) {
                decir(getString(R.string.bloqueados_uno, mios.get(0).nombre));
            } else {
                StringBuilder nombres = new StringBuilder();
                for (int i = 0; i < mios.size(); i++) {
                    if (i > 0) {
                        nombres.append(i == mios.size() - 1 ? " y " : ", ");
                    }
                    nombres.append(mios.get(i).nombre);
                }
                decir(getString(R.string.bloqueados_cuantos, mios.size(), nombres.toString()));
            }
        }
    }

    // ---------- desbloquear ----------

    private void desbloquear(final String nombre) {
        if (ocupado) {
            return;
        }
        if (!Api.hayRed(this)) {
            decir(getString(R.string.sin_red));
            return;
        }
        ocupado = true;
        estado.setText(getString(R.string.desbloqueando));
        new Thread(new Runnable() {
            @Override
            public void run() {
                String error = null;
                try {
                    Api.desbloquear(Sesion.token(BloqueadosActivity.this), nombre);
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final String fe = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        ocupado = false;
                        if (fe != null) {
                            Sonidos.reproducir(BloqueadosActivity.this, Sonidos.ERROR);
                            decir(fe);
                            return;
                        }
                        decir(getString(R.string.desbloqueada, nombre));
                        cargar(false);
                    }
                });
            }
        }).start();
    }

    private void desbloquearAjeno(final Api.Bloqueo b) {
        if (ocupado) {
            return;
        }
        if (!Api.hayRed(this)) {
            decir(getString(R.string.sin_red));
            return;
        }
        ocupado = true;
        estado.setText(getString(R.string.desbloqueando));
        new Thread(new Runnable() {
            @Override
            public void run() {
                String error = null;
                try {
                    Api.desbloquearAdmin(Sesion.token(BloqueadosActivity.this), b.deNombre, b.aNombre);
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final String fe = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        ocupado = false;
                        if (fe != null) {
                            Sonidos.reproducir(BloqueadosActivity.this, Sonidos.ERROR);
                            decir(fe);
                            return;
                        }
                        decir(getString(R.string.desbloqueada_admin, b.aNombre, b.deNombre));
                        cargar(false);
                    }
                });
            }
        }).start();
    }

    private void irAEntrada() {
        android.content.Intent i = new android.content.Intent(this, EntradaActivity.class);
        i.setFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }
}
