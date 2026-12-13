package ar.alan.ronda;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Buscar una persona por nombre, sin recorrer la lista entera. */
public class BuscarActivity extends Activity {

    private EditText campo;
    private Button botonBuscar;
    private LinearLayout lista;
    private TextView estado;
    private Voz voz;
    private boolean ocupado = false;

    private final List<Api.Usuario> todos = new ArrayList<Api.Usuario>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Sesion.hay(this)) {
            finish();
            return;
        }

        setContentView(R.layout.activity_buscar);
        campo = (EditText) findViewById(R.id.campo_busqueda);
        botonBuscar = (Button) findViewById(R.id.boton_buscar);
        lista = (LinearLayout) findViewById(R.id.lista_resultados);
        estado = (TextView) findViewById(R.id.estado);
        voz = new Voz(this, null);

        botonBuscar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                buscar();
            }
        });
        findViewById(R.id.boton_volver).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        String ayuda = getString(R.string.buscar_ayuda);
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

    private void buscar() {
        if (ocupado) {
            return;
        }
        final String texto = campo.getText().toString().trim();
        if (texto.length() == 0) {
            decir(getString(R.string.buscar_falta_nombre));
            campo.requestFocus();
            return;
        }
        if (!Api.hayRed(this)) {
            decir(getString(R.string.sin_red));
            return;
        }
        ocupado = true;
        botonBuscar.setEnabled(false);
        estado.setText(getString(R.string.buscando_persona));
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<Api.Usuario> traidos = null;
                String error = null;
                try {
                    traidos = Api.usuarios(Sesion.token(BuscarActivity.this));
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final List<Api.Usuario> ft = traidos;
                final String fe = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        ocupado = false;
                        botonBuscar.setEnabled(true);
                        if (fe != null) {
                            Sonidos.reproducir(BuscarActivity.this, Sonidos.ERROR);
                            decir(fe);
                            return;
                        }
                        todos.clear();
                        if (ft != null) {
                            todos.addAll(ft);
                        }
                        mostrarResultados(texto);
                    }
                });
            }
        }).start();
    }

    private void mostrarResultados(String buscado) {
        String aguja = sinAcentos(buscado.toLowerCase(java.util.Locale.US));
        List<Api.Usuario> encontrados = new ArrayList<Api.Usuario>();
        for (int i = 0; i < todos.size(); i++) {
            Api.Usuario u = todos.get(i);
            if (u.yo) {
                continue;
            }
            if (sinAcentos(u.nombre.toLowerCase(java.util.Locale.US)).contains(aguja)) {
                encontrados.add(u);
            }
        }

        lista.removeAllViews();
        if (encontrados.isEmpty()) {
            decir(getString(R.string.buscar_sin_resultados, buscado));
            return;
        }
        StringBuilder nombres = new StringBuilder();
        for (int i = 0; i < encontrados.size(); i++) {
            final Api.Usuario u = encontrados.get(i);
            if (nombres.length() > 0) {
                nombres.append(", ");
            }
            nombres.append(u.nombre);
            Button fila = new Button(this);
            fila.setText(getString(R.string.hablar_con, u.nombre));
            fila.setTextSize(20f);
            fila.setMinHeight(72);
            fila.setAllCaps(false);
            fila.setContentDescription(getString(R.string.hablar_con_desc, u.nombre));
            fila.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent i = new Intent(BuscarActivity.this, ChatActivity.class);
                    i.putExtra("otro_id", u.id);
                    i.putExtra("otro_nombre", u.nombre);
                    startActivity(i);
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            p.setMargins(0, 0, 0, 6);
            lista.addView(fila, p);
        }
        if (encontrados.size() == 1) {
            decir(getString(R.string.buscar_un_resultado, encontrados.get(0).nombre));
        } else {
            decir(getString(R.string.buscar_varios_resultados, encontrados.size(), nombres.toString()));
        }
    }

    private static String sinAcentos(String texto) {
        return texto.replace('á', 'a').replace('é', 'e').replace('í', 'i')
                .replace('ó', 'o').replace('ú', 'u').replace('ü', 'u').replace('ñ', 'n');
    }
}
