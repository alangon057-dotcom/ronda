package ar.alan.ronda;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Pantalla principal: la lista de chats, grupos primero y después las personas. */
public class UsuariosActivity extends Activity {

    private LinearLayout lista;
    private ScrollView desplazador;
    private TextView estado;

    private Voz voz;

    private final List<Api.Grupo> grupos = new ArrayList<Api.Grupo>();
    private final List<Api.Usuario> usuarios = new ArrayList<Api.Usuario>();
    private Api.NoLeidos noLeidos = new Api.NoLeidos();

    private String firmaDibujada = null;
    private boolean cargando = false;
    private boolean anunciado = false;

    private final Handler manejador = new Handler(Looper.getMainLooper());
    private Runnable refresco;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Sesion.hay(this)) {
            irAEntrada();
            return;
        }

        setContentView(R.layout.activity_usuarios);
        setTitle(getString(R.string.chats_titulo));
        lista = (LinearLayout) findViewById(R.id.lista_usuarios);
        desplazador = (ScrollView) findViewById(R.id.desplazador);
        estado = (TextView) findViewById(R.id.estado);
        voz = new Voz(this, null);
        Sonidos.preparar(this);

        findViewById(R.id.boton_mas).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(UsuariosActivity.this, MasActivity.class));
            }
        });
        findViewById(R.id.boton_volver).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                volverAlFondo();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        Notificador.cancelar(this);
        String fallaFondo = Almacen.fallaChequeoPendiente(this);
        if (fallaFondo != null) {
            Almacen.marcarFallaChequeoVista(this);
            Sonidos.reproducir(this, Sonidos.ERROR);
            decir(getString(R.string.falla_fondo, fallaFondo, hora()));
        }
        cargar(!anunciado);
        programarRefresco();
    }

    @Override
    protected void onPause() {
        super.onPause();
        cancelarRefresco();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        cancelarRefresco();
        if (voz != null) {
            voz.cerrar();
        }
    }

    /** Cada medio minuto se refresca sola: así se ven los no leídos y quién está en línea. */
    private void programarRefresco() {
        cancelarRefresco();
        refresco = new Runnable() {
            @Override
            public void run() {
                cargar(false);
                manejador.postDelayed(this, Config.REFRESCO_LISTA_MS);
            }
        };
        manejador.postDelayed(refresco, Config.REFRESCO_LISTA_MS);
    }

    private void cancelarRefresco() {
        if (refresco != null) {
            manejador.removeCallbacks(refresco);
            refresco = null;
        }
    }

    private String hora() {
        return new java.text.SimpleDateFormat("HH:mm", new java.util.Locale("es", "AR"))
                .format(new java.util.Date());
    }

    private void decir(String texto) {
        estado.setText(texto);
        if (voz != null) {
            voz.decir(texto);
        }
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
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<Api.Grupo> gruposTraidos = null;
                List<Api.Usuario> usuariosTraidos = null;
                Api.NoLeidos noLeidosTraidos = null;
                String error = null;
                boolean sinSesion = false;
                try {
                    Api.yo(Sesion.token(UsuariosActivity.this));
                    gruposTraidos = Api.grupos(Sesion.token(UsuariosActivity.this));
                    usuariosTraidos = Api.usuarios(Sesion.token(UsuariosActivity.this));
                } catch (Api.Error e) {
                    error = e.corto;
                    sinSesion = e.sinSesion();
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                if (error == null) {
                    // Los no leídos van aparte: si fallan, la lista igual se muestra.
                    try {
                        noLeidosTraidos = Api.noleidos(Sesion.token(UsuariosActivity.this));
                    } catch (Exception ignorada) {
                    }
                }
                final List<Api.Grupo> fg = gruposTraidos;
                final List<Api.Usuario> fu = usuariosTraidos;
                final Api.NoLeidos fn = noLeidosTraidos;
                final String fe = error;
                final boolean fs = sinSesion;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        cargando = false;
                        if (fs) {
                            Sesion.borrar(UsuariosActivity.this);
                            decir(getString(R.string.sesion_vencida));
                            irAEntrada();
                            return;
                        }
                        if (fe != null) {
                            estado.setText(fe);
                            return;
                        }
                        grupos.clear();
                        if (fg != null) {
                            grupos.addAll(fg);
                        }
                        usuarios.clear();
                        if (fu != null) {
                            usuarios.addAll(fu);
                        }
                        if (fn != null) {
                            noLeidos = fn;
                        }
                        ordenar();
                        dibujar(anunciar);
                    }
                });
            }
        }).start();
    }

    /** El grupo mundial siempre primero; después lo último que tuvo movimiento; el resto por nombre. */
    private void ordenar() {
        final Map<String, Long> momentos = Almacen.ultimosMomentos(this);
        Collections.sort(grupos, new Comparator<Api.Grupo>() {
            @Override
            public int compare(Api.Grupo a, Api.Grupo b) {
                if (a.mundial != b.mundial) {
                    return a.mundial ? -1 : 1;
                }
                long ma = momentos.containsKey("g" + a.id) ? momentos.get("g" + a.id) : -1L;
                long mb = momentos.containsKey("g" + b.id) ? momentos.get("g" + b.id) : -1L;
                if (ma != mb) {
                    return ma > mb ? -1 : 1;
                }
                return a.nombre.compareToIgnoreCase(b.nombre);
            }
        });
        Collections.sort(usuarios, new Comparator<Api.Usuario>() {
            @Override
            public int compare(Api.Usuario a, Api.Usuario b) {
                long ma = momentos.containsKey(String.valueOf(a.id)) ? momentos.get(String.valueOf(a.id)) : -1L;
                long mb = momentos.containsKey(String.valueOf(b.id)) ? momentos.get(String.valueOf(b.id)) : -1L;
                if (ma != mb) {
                    return ma > mb ? -1 : 1;
                }
                return a.nombre.compareToIgnoreCase(b.nombre);
            }
        });
    }

    private int nuevosGrupo(long id) {
        Api.NoLeido n = noLeidos.grupoCon(id);
        return n == null ? 0 : n.noLeidos;
    }

    private int nuevosPrivado(long id) {
        Api.NoLeido n = noLeidos.privadoCon(id);
        return n == null ? 0 : n.noLeidos;
    }

    private void dibujar(boolean anunciar) {
        long ahora = noLeidos.ahora > 0 ? noLeidos.ahora : System.currentTimeMillis();
        StringBuilder firma = new StringBuilder();
        for (int i = 0; i < grupos.size(); i++) {
            Api.Grupo g = grupos.get(i);
            firma.append('g').append(g.id).append(':').append(g.miembros).append(':')
                    .append(nuevosGrupo(g.id)).append(',');
        }
        for (int i = 0; i < usuarios.size(); i++) {
            Api.Usuario u = usuarios.get(i);
            firma.append('u').append(u.id).append(':').append(u.nombre).append(':')
                    .append(nuevosPrivado(u.id)).append(':').append(tonoPresencia(u, ahora)).append(',');
        }
        boolean cambio = firmaDibujada == null || !firma.toString().equals(firmaDibujada);
        if (!cambio) {
            return;
        }
        firmaDibujada = firma.toString();

        lista.removeAllViews();
        int cuantosGrupos = 0;
        for (int i = 0; i < grupos.size(); i++) {
            final Api.Grupo g = grupos.get(i);
            cuantosGrupos++;
            int nuevos = nuevosGrupo(g.id);
            Button fila = new Button(this);
            String texto;
            String descripcion;
            if (nuevos == 1) {
                texto = getString(R.string.fila_grupo_un_nuevo, g.nombre, g.miembros);
                descripcion = getString(R.string.fila_grupo_desc_un_nuevo, g.nombre, g.miembros);
            } else if (nuevos > 1) {
                texto = getString(R.string.fila_grupo_nuevos, g.nombre, g.miembros, nuevos);
                descripcion = getString(R.string.fila_grupo_desc_nuevos, g.nombre, g.miembros, nuevos);
            } else {
                texto = getString(R.string.fila_grupo, g.nombre, g.miembros);
                descripcion = getString(R.string.fila_grupo_desc, g.nombre, g.miembros);
            }
            fila.setText(texto);
            fila.setTextSize(20f);
            fila.setMinHeight(72);
            fila.setAllCaps(false);
            fila.setContentDescription(descripcion);
            fila.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent i = new Intent(UsuariosActivity.this, ChatActivity.class);
                    i.putExtra("grupo_id", g.id);
                    i.putExtra("nombre", g.nombre);
                    i.putExtra("mundial", g.mundial);
                    i.putExtra("creador_yo", g.creadorYo);
                    startActivity(i);
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            p.setMargins(0, 0, 0, 6);
            lista.addView(fila, p);
        }

        int otras = 0;
        for (int i = 0; i < usuarios.size(); i++) {
            final Api.Usuario u = usuarios.get(i);
            if (u.yo) {
                continue;
            }
            otras++;
            int nuevos = nuevosPrivado(u.id);
            String presencia = presencia(u, ahora);
            Button fila = new Button(this);
            String texto = u.nombre;
            String descripcion;
            if (presencia != null && nuevos == 1) {
                texto = u.nombre + ", " + presencia + ", " + getString(R.string.nuevo_uno);
                descripcion = getString(R.string.fila_chat_desc_presencia_un_nuevo, u.nombre, presencia);
            } else if (presencia != null && nuevos > 1) {
                texto = u.nombre + ", " + presencia + ", " + getString(R.string.nuevos_varios, nuevos);
                descripcion = getString(R.string.fila_chat_desc_presencia_nuevos, u.nombre, presencia, nuevos);
            } else if (presencia != null) {
                texto = u.nombre + ", " + presencia;
                descripcion = getString(R.string.fila_chat_desc_presencia, u.nombre, presencia);
            } else if (nuevos == 1) {
                texto = u.nombre + ", " + getString(R.string.nuevo_uno);
                descripcion = getString(R.string.fila_chat_desc_un_nuevo, u.nombre);
            } else if (nuevos > 1) {
                texto = u.nombre + ", " + getString(R.string.nuevos_varios, nuevos);
                descripcion = getString(R.string.fila_chat_desc_nuevos, u.nombre, nuevos);
            } else {
                descripcion = getString(R.string.fila_chat_desc, u.nombre);
            }
            fila.setText(texto);
            fila.setTextSize(20f);
            fila.setMinHeight(72);
            fila.setAllCaps(false);
            fila.setContentDescription(descripcion);
            fila.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent i = new Intent(UsuariosActivity.this, ChatActivity.class);
                    i.putExtra("otro_id", u.id);
                    i.putExtra("nombre", u.nombre);
                    startActivity(i);
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            p.setMargins(0, 0, 0, 6);
            lista.addView(fila, p);
        }

        if (cuantosGrupos == 0 && otras == 0) {
            TextView vacio = new TextView(this);
            vacio.setText(getString(R.string.sin_usuarios));
            vacio.setTextSize(18f);
            vacio.setPadding(8, 16, 8, 16);
            lista.addView(vacio);
            if (anunciar) {
                anunciado = true;
                decir(getString(R.string.sin_usuarios));
            }
            return;
        }
        if (anunciar) {
            anunciado = true;
            decir(resumen(cuantosGrupos, otras));
        }
    }

    private String resumen(int cuantosGrupos, int otras) {
        String g = cuantosGrupos == 1 ? "1 grupo" : cuantosGrupos + " grupos";
        String p = otras == 1 ? "1 persona" : otras + " personas";
        String cuenta = g + " y " + p;
        int total = noLeidos.total;
        if (total == 1) {
            return getString(R.string.chats_estado_resumen_un_nuevo, cuenta);
        }
        if (total > 1) {
            return getString(R.string.chats_estado_resumen_nuevos, cuenta, total);
        }
        return getString(R.string.chats_estado_resumen, cuenta);
    }

    /** "en línea" o "hace X", o null si nunca se conectó. */
    private String presencia(Api.Usuario u, long ahora) {
        if (u.enLinea) {
            return getString(R.string.presencia_en_linea);
        }
        if (u.ultimoLatido <= 0) {
            return null;
        }
        long segundos = Math.max(0, ahora - u.ultimoLatido) / 1000;
        if (segundos < 120) {
            return getString(R.string.presencia_ahora);
        }
        long minutos = segundos / 60;
        if (minutos < 60) {
            return getString(R.string.presencia_minutos, (int) minutos);
        }
        long horas = minutos / 60;
        if (horas < 24) {
            return getString(R.string.presencia_horas, (int) horas);
        }
        return getString(R.string.presencia_dias, (int) (horas / 24));
    }

    /**
     * Versión corta de la presencia, para saber si hay que redibujar.
     * No lleva los minutos exactos: así la lista no se rearma cada minuto
     * mientras él la está recorriendo con el lector.
     */
    private String tonoPresencia(Api.Usuario u, long ahora) {
        if (u.enLinea) {
            return "L";
        }
        if (u.ultimoLatido <= 0) {
            return "0";
        }
        long minutos = Math.max(0, ahora - u.ultimoLatido) / 60000;
        if (minutos < 60) {
            return "m";
        }
        if (minutos < 60 * 24) {
            return "h";
        }
        return "d";
    }

    /** Desde Chats, volver no cierra la app: la deja en segundo plano. */
    private void volverAlFondo() {
        decir(getString(R.string.a_segundo_plano));
        moveTaskToBack(true);
    }

    @Override
    public void onBackPressed() {
        volverAlFondo();
    }

    private void irAEntrada() {
        Intent i = new Intent(this, EntradaActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }
}
