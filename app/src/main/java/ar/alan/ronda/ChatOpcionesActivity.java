package ar.alan.ronda;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Más de esta conversación: buscar un texto adentro, actualizar, elegir la
 * velocidad de los audios y, al final, lo que no tiene vuelta atrás: bloquear
 * a la persona (solo en privados) y vaciar el chat.
 *
 * Lo de todos los días (escribir, mandar audio, leer los nuevos) queda en la
 * conversación, no acá.
 */
public class ChatOpcionesActivity extends Activity {

    /** Cuántos resultados de la búsqueda se leen como mucho. */
    private static final int MAX_RESULTADOS_BUSQUEDA = 10;

    private String clave = "";
    private String titulo = "";
    private boolean esGrupo = false;
    private long otroId = 0;

    private EditText campoBuscar;
    private Button botonVelocidad;
    private Button botonBloquear;
    private Button botonVaciar;
    private TextView estado;
    private Voz voz;

    private boolean ocupado = false;
    private boolean confirmandoBloqueo = false;
    private boolean confirmandoVaciar = false;
    private boolean bloqueadoAhora = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Sesion.hay(this)) {
            finish();
            return;
        }
        clave = getIntent().getStringExtra("clave");
        if (clave == null) {
            clave = "";
        }
        titulo = getIntent().getStringExtra("nombre");
        if (titulo == null) {
            titulo = "";
        }
        esGrupo = getIntent().getBooleanExtra("es_grupo", false);
        otroId = getIntent().getLongExtra("otro_id", 0);

        setContentView(R.layout.activity_chat_opciones);
        setTitle(getString(R.string.chat_opciones));
        estado = (TextView) findViewById(R.id.estado);
        campoBuscar = (EditText) findViewById(R.id.campo_buscar_chat);
        botonVelocidad = (Button) findViewById(R.id.boton_velocidad);
        botonBloquear = (Button) findViewById(R.id.boton_bloquear_persona);
        botonVaciar = (Button) findViewById(R.id.boton_vaciar);
        voz = new Voz(this, null);
        Sonidos.preparar(this);

        botonBloquear.setVisibility(esGrupo ? View.GONE : View.VISIBLE);

        findViewById(R.id.boton_buscar_chat).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                buscar();
            }
        });
        findViewById(R.id.boton_actualizar).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // Vuelve a la conversación pidiéndole que busque mensajes nuevos ahora.
                Intent datos = new Intent();
                datos.putExtra("actualizar", true);
                setResult(RESULT_OK, datos);
                finish();
            }
        });
        botonVelocidad.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                alternarVelocidad();
            }
        });
        botonBloquear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tocarBloquear();
            }
        });
        botonVaciar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tocarVaciar();
            }
        });
        findViewById(R.id.boton_volver).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        actualizarBotonVelocidad();
        String ayuda = getString(esGrupo
                ? R.string.chat_opciones_ayuda_grupo : R.string.chat_opciones_ayuda, titulo);
        estado.setText(ayuda);
        voz.decir(ayuda);
        if (!esGrupo) {
            consultarBloqueo();
        }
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

    // ---------- buscar dentro de la conversación ----------

    private void buscar() {
        String consulta = campoBuscar.getText().toString().trim();
        if (consulta.length() == 0) {
            Sonidos.reproducir(this, Sonidos.ERROR);
            decir(getString(R.string.buscar_chat_falta));
            campoBuscar.requestFocus();
            return;
        }
        String aguja = normalizar(consulta);
        List<Mensaje> guardados = Almacen.leer(this, clave);
        List<Mensaje> hallados = new ArrayList<Mensaje>();
        for (int i = 0; i < guardados.size(); i++) {
            Mensaje m = guardados.get(i);
            if (m.esAudio()) {
                continue;
            }
            if (m.texto != null && normalizar(m.texto).contains(aguja)) {
                hallados.add(m);
            }
        }
        if (hallados.isEmpty()) {
            Sonidos.reproducir(this, Sonidos.ERROR);
            decir(getString(R.string.buscar_chat_sin, consulta));
            return;
        }
        long yo = Sesion.id(this);
        int cuantos = Math.min(MAX_RESULTADOS_BUSQUEDA, hallados.size());
        String linea;
        if (hallados.size() == 1) {
            linea = getString(R.string.buscar_chat_uno, consulta);
        } else if (cuantos < hallados.size()) {
            linea = getString(R.string.buscar_chat_varios, hallados.size(), consulta, cuantos);
        } else {
            linea = getString(R.string.buscar_chat_varios_todos, hallados.size(), consulta);
        }
        voz.decir(linea);
        estado.setText(linea);
        for (int i = 0; i < cuantos; i++) {
            // Del más nuevo al más viejo: lo último es lo que más le interesa.
            Mensaje m = hallados.get(hallados.size() - 1 - i);
            voz.agregar(getString(R.string.buscar_chat_resultado, m.quien(yo), fecha(m.creado), m.texto));
        }
    }

    /** Minúsculas y sin acentos, para que "arbol" encuentre "árbol". */
    private String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        String t = texto.toLowerCase(new Locale("es", "AR"));
        t = t.replace('á', 'a').replace('é', 'e').replace('í', 'i')
                .replace('ó', 'o').replace('ú', 'u').replace('ü', 'u')
                .replace('ñ', 'n').replace('Á', 'a').replace('É', 'e')
                .replace('Í', 'i').replace('Ó', 'o').replace('Ú', 'u')
                .replace('Ñ', 'n');
        return t;
    }

    private String fecha(long cuando) {
        if (cuando <= 0) {
            return "sin fecha";
        }
        return new SimpleDateFormat("d 'de' MMMM 'a las' HH:mm", new Locale("es", "AR"))
                .format(new Date(cuando));
    }

    // ---------- velocidad de los audios ----------

    private void alternarVelocidad() {
        boolean rapidaAhora = Almacen.velocidadAudio(this) > 1.01f;
        float nueva = rapidaAhora ? 1f : 1.5f;
        Almacen.guardarVelocidadAudio(this, nueva);
        actualizarBotonVelocidad();
        decir(getString(rapidaAhora ? R.string.velocidad_ahora_normal : R.string.velocidad_ahora_rapida));
    }

    private void actualizarBotonVelocidad() {
        boolean rapida = Almacen.velocidadAudio(this) > 1.01f;
        botonVelocidad.setText(getString(rapida ? R.string.velocidad_normal : R.string.velocidad_rapida));
        botonVelocidad.setContentDescription(getString(rapida
                ? R.string.velocidad_normal_desc : R.string.velocidad_rapida_desc));
    }

    // ---------- bloquear / desbloquear ----------

    /** Pregunta al servidor si esta persona ya está bloqueada, para el nombre del botón. */
    private void consultarBloqueo() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean bloqueado = Api.esBloqueadoMio(Sesion.token(ChatOpcionesActivity.this), otroId);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        bloqueadoAhora = bloqueado;
                        actualizarBotonBloquear();
                    }
                });
            }
        }).start();
    }

    private void actualizarBotonBloquear() {
        if (bloqueadoAhora) {
            botonBloquear.setText(getString(R.string.desbloquear_persona));
            botonBloquear.setContentDescription(getString(R.string.desbloquear_persona_desc));
        } else {
            botonBloquear.setText(getString(R.string.bloquear_persona));
            botonBloquear.setContentDescription(getString(R.string.bloquear_persona_desc));
        }
    }

    private void tocarBloquear() {
        if (ocupado) {
            return;
        }
        if (!confirmandoBloqueo) {
            confirmandoBloqueo = true;
            if (bloqueadoAhora) {
                botonBloquear.setText(getString(R.string.desbloquear_persona_confirmar));
                botonBloquear.setContentDescription(getString(R.string.desbloquear_persona_confirmar));
                decir(getString(R.string.desbloquear_persona_seguro, titulo));
            } else {
                botonBloquear.setText(getString(R.string.bloquear_persona_confirmar));
                botonBloquear.setContentDescription(getString(R.string.bloquear_persona_confirmar));
                decir(getString(R.string.bloquear_persona_seguro, titulo));
            }
            return;
        }
        if (!Api.hayRed(this)) {
            decir(getString(R.string.sin_red));
            return;
        }
        ocupado = true;
        botonBloquear.setEnabled(false);
        final boolean desbloqueando = bloqueadoAhora;
        estado.setText(getString(desbloqueando ? R.string.desbloqueando : R.string.bloqueando));
        new Thread(new Runnable() {
            @Override
            public void run() {
                String error = null;
                boolean sinSesion = false;
                boolean yaEstaba = false;
                try {
                    if (desbloqueando) {
                        Api.desbloquear(Sesion.token(ChatOpcionesActivity.this), titulo);
                    } else {
                        yaEstaba = Api.bloquear(Sesion.token(ChatOpcionesActivity.this), titulo);
                    }
                } catch (Api.Error e) {
                    error = e.corto;
                    sinSesion = e.sinSesion();
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final String fe = error;
                final boolean fs = sinSesion;
                final boolean ya = yaEstaba;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        ocupado = false;
                        botonBloquear.setEnabled(true);
                        confirmandoBloqueo = false;
                        if (fs) {
                            Sesion.borrar(ChatOpcionesActivity.this);
                            decir(getString(R.string.sesion_vencida));
                            irAEntrada();
                            return;
                        }
                        if (fe != null) {
                            Sonidos.reproducir(ChatOpcionesActivity.this, Sonidos.ERROR);
                            actualizarBotonBloquear();
                            decir(fe);
                            return;
                        }
                        if (desbloqueando) {
                            bloqueadoAhora = false;
                            actualizarBotonBloquear();
                            decir(getString(R.string.desbloqueada, titulo));
                            return;
                        }
                        bloqueadoAhora = true;
                        actualizarBotonBloquear();
                        decir(getString(ya ? R.string.ya_bloqueada : R.string.bloqueada, titulo));
                        // La conversación desaparece de la lista: se vuelve a Chats.
                        Intent datos = new Intent();
                        datos.putExtra("bloqueado", true);
                        setResult(RESULT_OK, datos);
                        finish();
                    }
                });
            }
        }).start();
    }

    // ---------- vaciar el chat ----------

    private void tocarVaciar() {
        if (ocupado) {
            return;
        }
        final long hasta = Almacen.ultimoId(this, clave);
        if (hasta <= 0 && Almacen.leer(this, clave).isEmpty()) {
            Sonidos.reproducir(this, Sonidos.ERROR);
            decir(getString(R.string.chat_ya_vacio));
            return;
        }
        if (!confirmandoVaciar) {
            confirmandoVaciar = true;
            botonVaciar.setText(getString(R.string.vaciar_chat_confirmar));
            botonVaciar.setContentDescription(getString(R.string.vaciar_chat_confirmar));
            decir(getString(R.string.vaciar_chat_seguro));
            return;
        }
        if (!Api.hayRed(this)) {
            decir(getString(R.string.sin_red));
            return;
        }
        ocupado = true;
        botonVaciar.setEnabled(false);
        estado.setText(getString(R.string.vaciando_chat));
        new Thread(new Runnable() {
            @Override
            public void run() {
                String error = null;
                boolean sinSesion = false;
                try {
                    Api.limpiar(Sesion.token(ChatOpcionesActivity.this), esGrupo,
                            esGrupo ? Long.parseLong(clave.substring(1)) : otroId, hasta);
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
                        botonVaciar.setEnabled(true);
                        confirmandoVaciar = false;
                        botonVaciar.setText(getString(R.string.vaciar_chat));
                        botonVaciar.setContentDescription(getString(R.string.vaciar_chat_desc));
                        if (fs) {
                            Sesion.borrar(ChatOpcionesActivity.this);
                            decir(getString(R.string.sesion_vencida));
                            irAEntrada();
                            return;
                        }
                        if (fe != null) {
                            Sonidos.reproducir(ChatOpcionesActivity.this, Sonidos.ERROR);
                            decir(fe);
                            return;
                        }
                        // Se borra la copia del teléfono y se deja el marcador donde estaba,
                        // así no vuelve a bajar lo que ya no quiere ver.
                        Almacen.borrarConversacion(ChatOpcionesActivity.this, clave);
                        if (hasta > 0) {
                            Almacen.guardarUltimoId(ChatOpcionesActivity.this, clave, hasta);
                            Almacen.guardarOidoHasta(ChatOpcionesActivity.this, clave, hasta);
                            Almacen.marcarOidoInicializado(ChatOpcionesActivity.this, clave);
                        }
                        decir(getString(R.string.chat_vaciado));
                        Intent datos = new Intent();
                        datos.putExtra("vaciado", true);
                        setResult(RESULT_OK, datos);
                        finish();
                    }
                });
            }
        }).start();
    }

    private void irAEntrada() {
        Intent i = new Intent(this, EntradaActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }
}
