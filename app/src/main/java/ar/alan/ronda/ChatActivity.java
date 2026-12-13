package ar.alan.ronda;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Conversación: privada con una persona, o un grupo. */
public class ChatActivity extends Activity {

    private static final int REQ_MIC = 1001;
    private static final int REQ_NOTIF = 1002;
    private static final int REQ_GRUPO = 1003;
    private static final int REQ_OPCIONES = 1004;

    /** Cuánto hay que mantener apretado para que cuente como "mantener" y no como toque. */
    private static final long UMBRAL_MANTENER_MS = 400;
    /** Si hubo un toque de verdad hace menos que esto, se ignora el click que manda el lector. */
    private static final long VENTANA_TOQUE_MS = 600;
    /** Cuántos píxeles hay que deslizar hacia arriba para bloquear la grabación. */
    private static final float UMBRAL_DESLIZAR_PX = 120f;
    /** Espera entre el sonido de "empieza la grabación" y la apertura del micrófono. */
    private static final long RETARDO_MIC_MS = 300L;

    private long otroId;
    private long grupoId;
    private boolean esGrupo;
    private boolean mundial;
    private boolean creadorYo;
    private String titulo = "";
    private String clave = "";

    private ScrollView desplazador;
    private LinearLayout lista;
    private EditText campo;
    private Button botonEnviar;
    private Button botonGrabar;
    private Button botonOpcionesGrupo;
    private Button botonLeer;
    private Button botonMasConversacion;
    private TextView estado;

    private Voz voz;
    private Lectura lectura;
    private Grabador grabador = new Grabador();
    private MediaPlayer reproductor;
    private File archivoAudio;

    private final Handler manejador = new Handler(Looper.getMainLooper());
    private Runnable refresco;

    private final List<Mensaje> mensajes = new ArrayList<Mensaje>();
    private String firmaDibujada = null;
    private boolean primeraCarga = true;
    private boolean refrescando = false;
    private boolean avisandoFalla = false;
    private boolean cortadoAutomatico = false;
    private boolean porMantener = false;
    private boolean bloqueada = false;
    /** Se está por abrir el micrófono (entre el sonido y la grabación). */
    private boolean abriendo = false;
    private float yInicial = 0f;
    private boolean tocando = false;
    private long ultimoToque = 0L;
    private Runnable inicioPorMantener;

    private boolean marcadoAlEntrar = false;
    private boolean avisadoSinLeer = false;
    private boolean avisadoBloqueo = false;

    /** Quién está escribiendo según el servidor, o null si nadie. */
    private String escribiendoNombre = null;
    /** Cuántos avisos de "está escribiendo" se dijeron en esta tanda (máximo dos). */
    private int avisosEscribiendo = 0;
    /** Cuándo se mandó cada mensaje propio, para no avisar "entregado" al toque. */
    private final java.util.Map<Long, Long> enviados = new java.util.HashMap<Long, Long>();
    private int lecturaTotal = 0;

    /** A los 30 segundos corta sola la grabación y manda el audio. */
    private final Runnable corteAutomatico = new Runnable() {
        @Override
        public void run() {
            if (grabador.grabando()) {
                cortadoAutomatico = true;
                terminarGrabacion();
            }
        }
    };

    /** Qué decir cuando termina (o se corta) la lectura de los mensajes nuevos. */
    private final Lectura.Fin finLectura = new Lectura.Fin() {
        @Override
        public void alTerminar(int leidos, int total, boolean cortada) {
            botonLeer.setText(getString(R.string.leer_nuevos));
            botonLeer.setContentDescription(getString(R.string.leer_nuevos_desc));
            if (lectura != null) {
                long ultimo = lectura.ultimoProcesado();
                if (ultimo > Almacen.oidoHasta(ChatActivity.this, clave)) {
                    Almacen.guardarOidoHasta(ChatActivity.this, clave, ultimo);
                }
            }
            String aviso;
            if (cortada && leidos == 0) {
                aviso = getString(R.string.lectura_cortada_cero);
            } else if (cortada && leidos == 1) {
                aviso = getString(R.string.lectura_cortada_uno, total);
            } else if (cortada) {
                aviso = getString(R.string.lectura_cortada, leidos, total);
            } else if (lecturaTotal > total) {
                aviso = getString(R.string.lectura_recortada, total, lecturaTotal);
            } else if (leidos == 1) {
                aviso = getString(R.string.lectura_fin_uno);
            } else {
                aviso = getString(R.string.lectura_fin, leidos);
            }
            mostrarEstado(aviso, true);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Sesion.hay(this)) {
            irAEntrada();
            return;
        }
        grupoId = getIntent().getLongExtra("grupo_id", 0);
        esGrupo = grupoId > 0;
        otroId = getIntent().getLongExtra("otro_id", 0);
        titulo = getIntent().getStringExtra("nombre");
        if (titulo == null) {
            titulo = "";
        }
        mundial = getIntent().getBooleanExtra("mundial", false);
        creadorYo = getIntent().getBooleanExtra("creador_yo", false);
        if (!esGrupo && otroId == 0) {
            finish();
            return;
        }
        clave = esGrupo ? ("g" + grupoId) : String.valueOf(otroId);

        setContentView(R.layout.activity_chat);
        setTitle(getString(R.string.chat_con, titulo));

        desplazador = (ScrollView) findViewById(R.id.desplazador);
        lista = (LinearLayout) findViewById(R.id.lista_mensajes);
        campo = (EditText) findViewById(R.id.campo_texto);
        botonEnviar = (Button) findViewById(R.id.boton_enviar);
        botonGrabar = (Button) findViewById(R.id.boton_grabar);
        botonOpcionesGrupo = (Button) findViewById(R.id.boton_opciones_grupo);
        botonLeer = (Button) findViewById(R.id.boton_leer_nuevos);
        botonMasConversacion = (Button) findViewById(R.id.boton_mas_conversacion);
        estado = (TextView) findViewById(R.id.estado);

        voz = new Voz(this, null);
        lectura = new Lectura(this);
        Sonidos.preparar(this);
        Notificador.crearCanal(this);
        Notificador.programarChequeo(this);

        botonOpcionesGrupo.setVisibility(esGrupo ? View.VISIBLE : View.GONE);
        findViewById(R.id.boton_bloquear).setVisibility(View.GONE);
        findViewById(R.id.boton_bloquear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bloquearGrabacion();
            }
        });
        botonOpcionesGrupo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(ChatActivity.this, GrupoActivity.class);
                i.putExtra("grupo_id", grupoId);
                i.putExtra("nombre", titulo);
                i.putExtra("mundial", mundial);
                i.putExtra("creador_yo", creadorYo);
                startActivityForResult(i, REQ_GRUPO);
            }
        });

        botonEnviar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                enviarTexto();
            }
        });
        botonGrabar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // Si viene de un toque de verdad, ya lo manejó el OnTouchListener.
                if (System.currentTimeMillis() - ultimoToque < VENTANA_TOQUE_MS) {
                    return;
                }
                tocarBotonGrabar();
            }
        });
        botonGrabar.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent evento) {
                switch (evento.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        tocando = true;
                        yInicial = evento.getY();
                        ultimoToque = System.currentTimeMillis();
                        manejador.removeCallbacks(inicioPorMantener);
                        inicioPorMantener = new Runnable() {
                            @Override
                            public void run() {
                                if (tocando && !grabador.grabando()) {
                                    porMantener = true;
                                    empezarGrabacion(true);
                                }
                            }
                        };
                        manejador.postDelayed(inicioPorMantener, UMBRAL_MANTENER_MS);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (grabador.grabando() && !bloqueada
                                && (yInicial - evento.getY()) > UMBRAL_DESLIZAR_PX) {
                            bloquearGrabacion();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        tocando = false;
                        ultimoToque = System.currentTimeMillis();
                        manejador.removeCallbacks(inicioPorMantener);
                        if (abriendo) {
                            // Soltó antes de que se abriera el micrófono.
                            manejador.removeCallbacks(abrirMicrofono);
                            abriendo = false;
                            Microfono.cerrar();
                            estado.setText(getString(R.string.estado_inicial));
                            return true;
                        }
                        if (grabador.grabando()) {
                            porMantener = false;
                            terminarGrabacion();
                        } else {
                            tocarBotonGrabar();
                        }
                        return true;
                    default:
                        return true;
                }
            }
        });
        botonGrabar.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (!grabador.grabando()) {
                    empezarGrabacion(false);
                }
                return true;
            }
        });
        findViewById(R.id.boton_cancelar).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cancelarGrabacion();
            }
        });
        botonLeer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (lectura != null && lectura.activa()) {
                    lectura.detener();
                } else {
                    leerNuevos();
                }
            }
        });
        findViewById(R.id.boton_mas_conversacion).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(ChatActivity.this, ChatOpcionesActivity.class);
                i.putExtra("clave", clave);
                i.putExtra("nombre", titulo);
                i.putExtra("es_grupo", esGrupo);
                i.putExtra("otro_id", otroId);
                startActivityForResult(i, REQ_OPCIONES);
            }
        });
        findViewById(R.id.boton_volver).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        limpiarTemporales();
        mensajes.clear();
        mensajes.addAll(Almacen.leer(this, clave));
        dibujarLista(!mensajes.isEmpty());
        if (esGrupo) {
            if (mensajes.isEmpty()) {
                mostrarEstado(getString(R.string.grupo_entrada_vacio, titulo), true);
            } else {
                mostrarEstado(getString(R.string.grupo_entrada, titulo, mensajes.size()), true);
            }
        } else {
            if (mensajes.isEmpty()) {
                mostrarEstado(getString(R.string.chat_entrada_vacio, titulo), true);
            } else {
                mostrarEstado(getString(R.string.chat_entrada, titulo, mensajes.size()), true);
            }
        }
        pedirPermisoNotificaciones();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent evento) {
        // Sirve para saber si está tocando la pantalla: si acaba de tocar, el
        // lector de pantalla probablemente esté hablando y no hay que pisarlo.
        Avisos.tocar();
        return super.dispatchTouchEvent(evento);
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent datos) {
        super.onActivityResult(pedido, resultado, datos);
        if (pedido == REQ_GRUPO && resultado == RESULT_OK) {
            // Salió del grupo o lo borró: la conversación ya no existe para él.
            finish();
            return;
        }
        if (pedido != REQ_OPCIONES || resultado != RESULT_OK || datos == null) {
            return;
        }
        if (datos.getBooleanExtra("bloqueado", false)) {
            // Bloqueó a la persona: la conversación ya no está en su lista.
            finish();
            return;
        }
        if (datos.getBooleanExtra("vaciado", false)) {
            mensajes.clear();
            mensajes.addAll(Almacen.leer(this, clave));
            firmaDibujada = null;
            primeraCarga = false;
            dibujarLista(false);
            return;
        }
        if (datos.getBooleanExtra("actualizar", false)) {
            refrescar(true);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Notificador.cancelar(this);
        programarRefrescoAutomatico();
        refrescar(false);
    }

    @Override
    protected void onPause() {
        super.onPause();
        cancelarRefrescoAutomatico();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        cancelarRefrescoAutomatico();
        manejador.removeCallbacks(corteAutomatico);
        manejador.removeCallbacks(abrirMicrofono);
        try {
            grabador.cancelar();
        } catch (Exception ignorada) {
        }
        Microfono.cerrar();
        if (lectura != null) {
            lectura.cerrar();
        }
        soltarReproductor();
        borrarArchivoAudio();
        if (voz != null) {
            voz.cerrar();
        }
    }

    private void pedirPermisoNotificaciones() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permisos, int[] resultados) {
        super.onRequestPermissionsResult(requestCode, permisos, resultados);
        boolean concedido = resultados.length > 0 && resultados[0] == PackageManager.PERMISSION_GRANTED;
        if (requestCode == REQ_NOTIF) {
            if (!concedido) {
                mostrarEstado(getString(R.string.notificaciones_bloqueadas), true);
            }
            return;
        }
        if (requestCode == REQ_MIC) {
            if (concedido) {
                mostrarEstado(getString(R.string.mic_listo), true);
            } else {
                mostrarEstado(getString(R.string.mic_bloqueado), true);
            }
        }
    }

    // ---------- no leídos ----------

    /**
     * Deja listo el marcador de "leído de corrido" y le avisa al servidor hasta dónde leyó.
     * Se puede llamar desde un hilo de fondo.
     */
    private void asegurarMarcadores() {
        boolean primera = !Almacen.oidoInicializado(this, clave);
        if (primera) {
            long desde;
            try {
                Api.NoLeidos nl = Api.noleidos(Sesion.token(this));
                Api.NoLeido n = esGrupo ? nl.grupoCon(grupoId) : nl.privadoCon(otroId);
                desde = n == null ? 0 : n.leidoHasta;
            } catch (Exception e) {
                // Sin red: se arranca desde lo último que hay en el teléfono, así no
                // le lee de golpe todo el historial viejo.
                desde = Almacen.ultimoId(this, clave);
            }
            Almacen.guardarOidoHasta(this, clave, desde);
            Almacen.marcarOidoInicializado(this, clave);
        }
    }

    /** Marca leído en el servidor hasta el último mensaje conocido. */
    private void marcarLeidoEnServidor() {
        if (!Api.hayServidorConfigurado() || !Api.hayRed(this)) {
            return;
        }
        final long hasta = Almacen.ultimoId(this, clave);
        if (hasta <= 0) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Api.marcarLeido(Sesion.token(ChatActivity.this), esGrupo,
                            esGrupo ? grupoId : otroId, hasta);
                } catch (Exception ignorada) {
                }
            }
        }).start();
    }

    private int contarSinLeer() {
        long oido = Almacen.oidoHasta(this, clave);
        long yo = Sesion.id(this);
        int cuenta = 0;
        for (int i = 0; i < mensajes.size(); i++) {
            Mensaje m = mensajes.get(i);
            if (m.id > oido && !m.esMio(yo)) {
                cuenta++;
            }
        }
        return cuenta;
    }

    // ---------- leer de corrido ----------

    private void leerNuevos() {
        if (!Api.hayServidorConfigurado()) {
            mostrarEstado(getString(R.string.sin_servidor), true);
            return;
        }
        botonLeer.setEnabled(false);
        estado.setText(getString(R.string.preparando_lectura));
        new Thread(new Runnable() {
            @Override
            public void run() {
                asegurarMarcadores();
                // Se trae lo que falte antes de leer: si no, el botón podría decir
                // "no hay mensajes nuevos" con mensajes sin bajar todavía.
                List<Mensaje> traidos = null;
                try {
                    if (Api.hayRed(ChatActivity.this)) {
                        long desde = Almacen.ultimoId(ChatActivity.this, clave);
                        if (esGrupo) {
                            traidos = Api.mensajesGrupo(Sesion.token(ChatActivity.this), grupoId, desde,
                                    Config.LIMITE_MENSAJES);
                        } else {
                            traidos = Api.mensajes(Sesion.token(ChatActivity.this), otroId, desde,
                                    Config.LIMITE_MENSAJES);
                        }
                    }
                } catch (Exception ignorada) {
                }
                if (traidos != null && esGrupo) {
                    for (int i = 0; i < traidos.size(); i++) {
                        traidos.get(i).grupoNombre = titulo;
                    }
                }
                final List<Mensaje> f = traidos;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        botonLeer.setEnabled(true);
                        if (f != null && !f.isEmpty()) {
                            incorporar(f);
                            marcadoAlEntrar = true;
                            marcarLeidoEnServidor();
                        }
                        arrancarLectura(pendientesDeLeer());
                    }
                });
            }
        }).start();
    }

    private List<Mensaje> pendientesDeLeer() {
        long oido = Almacen.oidoHasta(this, clave);
        long yo = Sesion.id(this);
        List<Mensaje> pendientes = new ArrayList<Mensaje>();
        for (int i = 0; i < mensajes.size(); i++) {
            Mensaje m = mensajes.get(i);
            if (m.id > oido && !m.esMio(yo)) {
                pendientes.add(m);
            }
        }
        Collections.sort(pendientes, new Comparator<Mensaje>() {
            @Override
            public int compare(Mensaje a, Mensaje b) {
                return a.id < b.id ? -1 : (a.id > b.id ? 1 : 0);
            }
        });
        return pendientes;
    }

    private void arrancarLectura(List<Mensaje> pendientes) {
        if (Microfono.abierto()) {
            return;
        }
        if (pendientes == null || pendientes.isEmpty()) {
            Sonidos.reproducir(this, Sonidos.ERROR);
            mostrarEstado(getString(R.string.lectura_nada), true);
            return;
        }
        lecturaTotal = pendientes.size();
        List<Mensaje> cola = pendientes;
        if (cola.size() > Config.MAX_LECTURA) {
            cola = new ArrayList<Mensaje>(cola.subList(cola.size() - Config.MAX_LECTURA, cola.size()));
        }
        if (lectura == null) {
            lectura = new Lectura(this);
        }
        if (lectura.activa()) {
            lectura.detener();
        }
        soltarReproductor();
        voz.callar();
        String encabezado = cola.size() == 1
                ? getString(R.string.lectura_empezando_uno)
                : getString(R.string.lectura_empezando, cola.size());
        botonLeer.setText(getString(R.string.cortar_lectura));
        botonLeer.setContentDescription(getString(R.string.cortar_lectura_desc));
        estado.setText(encabezado);
        lectura.empezar(cola, Sesion.id(this), Almacen.velocidadAudio(this), encabezado, finLectura);
    }

    // ---------- refresco ----------

    private void programarRefrescoAutomatico() {
        cancelarRefrescoAutomatico();
        refresco = new Runnable() {
            @Override
            public void run() {
                refrescar(false);
                manejador.postDelayed(this, Config.REFRESCO_PANTALLA_MS);
            }
        };
        manejador.postDelayed(refresco, Config.REFRESCO_PANTALLA_MS);
    }

    private void cancelarRefrescoAutomatico() {
        if (refresco != null) {
            manejador.removeCallbacks(refresco);
            refresco = null;
        }
    }

    private void refrescar(final boolean manual) {
        if (refrescando) {
            return;
        }
        if (!Api.hayServidorConfigurado()) {
            mostrarEstado(getString(R.string.sin_servidor), manual);
            return;
        }
        if (!Api.hayRed(this)) {
            mostrarEstado(getString(R.string.sin_red), manual);
            return;
        }
        refrescando = true;
        final long desde = Almacen.ultimoId(this, clave);
        new Thread(new Runnable() {
            @Override
            public void run() {
                // Antes de traer mensajes, se deja listo el marcador de lectura.
                asegurarMarcadores();
                List<Mensaje> nuevos = null;
                String error = null;
                boolean sinSesion = false;
                boolean bloqueado = false;
                try {
                    if (esGrupo) {
                        nuevos = Api.mensajesGrupo(Sesion.token(ChatActivity.this), grupoId, desde,
                                Config.LIMITE_MENSAJES);
                    } else {
                        nuevos = Api.mensajes(Sesion.token(ChatActivity.this), otroId, desde,
                                Config.LIMITE_MENSAJES);
                    }
                } catch (Api.Error e) {
                    sinSesion = e.sinSesion();
                    if ("bloqueado".equals(e.codigo) && !esGrupo) {
                        bloqueado = true;
                        boolean mio = Api.esBloqueadoMio(Sesion.token(ChatActivity.this), otroId);
                        error = getString(mio ? R.string.no_podes_ver_bloqueaste
                                : R.string.no_podes_ver_te_bloqueo);
                    } else {
                        error = e.corto;
                    }
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                if (nuevos != null && esGrupo) {
                    for (int i = 0; i < nuevos.size(); i++) {
                        nuevos.get(i).grupoNombre = titulo;
                    }
                }
                final List<Mensaje> traidos = nuevos;
                final String falla = error;
                final boolean fs = sinSesion;
                final boolean fbloq = bloqueado;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        refrescando = false;
                        if (fs) {
                            Sesion.borrar(ChatActivity.this);
                            mostrarEstado(getString(R.string.sesion_vencida), true);
                            irAEntrada();
                            return;
                        }
                        aplicar(traidos, falla, manual, fbloq);
                    }
                });
            }
        }).start();
    }

    private void aplicar(List<Mensaje> traidos, String falla, boolean manual, boolean bloqueado) {
        if (bloqueado) {
            if (!avisadoBloqueo) {
                avisadoBloqueo = true;
                Sonidos.reproducir(this, Sonidos.ERROR);
                mostrarEstado(falla, true);
            } else {
                estado.setText(falla);
            }
            return;
        }
        if (falla != null) {
            boolean hablar = manual || !avisandoFalla;
            avisandoFalla = true;
            if (hablar) {
                Sonidos.reproducir(this, Sonidos.ERROR);
            }
            mostrarEstado(getString(R.string.error_conexion, falla, hora()), hablar);
            return;
        }
        avisandoFalla = false;
        if (traidos == null || traidos.isEmpty()) {
            mostrarEstado(getString(R.string.sin_novedades, hora()), manual);
            primeraCarga = false;
            if (!marcadoAlEntrar) {
                marcadoAlEntrar = true;
                marcarLeidoEnServidor();
            }
            avisarSinLeer();
            revisarEscribiendo();
            return;
        }
        long yo = Sesion.id(this);
        List<Mensaje> deOtros = incorporar(traidos);
        primeraCarga = false;
        if (!deOtros.isEmpty()) {
            Sonidos.reproducir(this, Sonidos.MENSAJE_NUEVO);
            if (lectura == null || !lectura.activa()) {
                int cuantos = Math.min(3, deOtros.size());
                for (int i = 0; i < cuantos; i++) {
                    voz.agregar("Mensaje nuevo. " + deOtros.get(i).paraMostrar(yo));
                }
            }
            mostrarEstado(getString(R.string.hay_nuevos, deOtros.size(), hora()), false);
        } else {
            mostrarEstado(getString(R.string.actualizado, hora()), manual);
        }
        if (!marcadoAlEntrar || !deOtros.isEmpty()) {
            marcadoAlEntrar = true;
            marcarLeidoEnServidor();
        }
        avisarSinLeer();
        revisarEscribiendo();
    }

    /**
     * Mete los mensajes que no estaban, actualiza las tildes de los que ya
     * estaban y guarda. Devuelve los de otros que recién aparecen. No habla.
     */
    private List<Mensaje> incorporar(List<Mensaje> traidos) {
        List<Mensaje> deOtros = new ArrayList<Mensaje>();
        if (traidos == null || traidos.isEmpty()) {
            return deOtros;
        }
        long yo = Sesion.id(this);
        long maximo = Almacen.ultimoId(this, clave);
        List<Mensaje> conTilde = new ArrayList<Mensaje>();
        for (int i = 0; i < traidos.size(); i++) {
            Mensaje m = traidos.get(i);
            if (!contiene(m.id)) {
                mensajes.add(m);
                if (m.id > maximo) {
                    maximo = m.id;
                }
                if (!primeraCarga && !m.esMio(yo)) {
                    deOtros.add(m);
                }
            } else if (m.estado > 0) {
                Mensaje guardado = buscar(m.id);
                if (guardado != null && m.estado > guardado.estado) {
                    guardado.estado = m.estado;
                    if (guardado.esMio(yo)) {
                        conTilde.add(guardado);
                    }
                }
            }
        }
        Collections.sort(mensajes, new Comparator<Mensaje>() {
            @Override
            public int compare(Mensaje a, Mensaje b) {
                return a.id < b.id ? -1 : (a.id > b.id ? 1 : 0);
            }
        });
        Almacen.guardarUltimoId(this, clave, maximo);
        Almacen.guardar(this, clave, mensajes);
        dibujarLista(!primeraCarga);
        avisarTildes(conTilde);
        return deOtros;
    }

    private Mensaje buscar(long id) {
        for (int i = 0; i < mensajes.size(); i++) {
            if (mensajes.get(i).id == id) {
                return mensajes.get(i);
            }
        }
        return null;
    }

    /**
     * Las tildes: una sola vez por mensaje y bien corto. "entregado" solo si
     * tardó más de cinco segundos (si llega al toque, él ya escuchó "Mensaje
     * enviado" y decirlo es ruido). En grupos no se dice nada: la tilde queda
     * en el renglón, para que el lector la lea cuando él quiera.
     */
    private void avisarTildes(List<Mensaje> cambiados) {
        if (cambiados == null || cambiados.isEmpty() || esGrupo) {
            return;
        }
        if (lectura != null && lectura.activa()) {
            return;
        }
        long ahora = System.currentTimeMillis();
        int leidos = 0;
        int entregados = 0;
        for (int i = 0; i < cambiados.size(); i++) {
            Mensaje m = cambiados.get(i);
            if (m.estado >= 2) {
                leidos++;
            } else if (m.estado == 1) {
                Long cuando = enviados.get(m.id);
                if (cuando == null || ahora - cuando >= 5000L) {
                    entregados++;
                }
            }
        }
        String texto;
        if (leidos > 0 && entregados > 0) {
            texto = getString(R.string.tildes_mixto, leidos, entregados);
        } else if (leidos > 0) {
            texto = leidos == 1 ? getString(R.string.tilde_leido)
                    : getString(R.string.tildes_leidos, leidos);
        } else if (entregados > 0) {
            texto = entregados == 1 ? getString(R.string.tilde_entregado)
                    : getString(R.string.tildes_entregados, entregados);
        } else {
            return;
        }
        if (voz.hablando()) {
            voz.agregar(texto);
        } else {
            voz.avisar(texto);
        }
    }

    /**
     * El "está escribiendo": una vez al empezar, otra a los 30 segundos si
     * sigue, y nada más. Nunca corta, nunca mientras lee de corrido, y se calla
     * si él acaba de tocar la pantalla o si apagó el aviso.
     */
    private void revisarEscribiendo() {
        if (escribiendoNombre == null || escribiendoNombre.length() == 0) {
            avisosEscribiendo = 0;
            Avisos.olvidar("escribiendo_" + clave);
            return;
        }
        if (!Almacen.avisarEscribiendo(this) || avisosEscribiendo >= 2) {
            return;
        }
        if (lectura != null && lectura.activa()) {
            return;
        }
        if (!Avisos.pantallaQuieta() || voz.hablando()) {
            return;
        }
        if (avisosEscribiendo == 0) {
            voz.avisar(getString(R.string.esta_escribiendo, escribiendoNombre));
            avisosEscribiendo = 1;
            Avisos.puede("escribiendo_" + clave, 30000L);
        } else if (Avisos.puede("escribiendo_" + clave, 30000L)) {
            voz.avisar(getString(R.string.esta_escribiendo_sigue, escribiendoNombre));
            avisosEscribiendo = 2;
        }
    }

    /** Una sola vez al entrar: cuántos mensajes nuevos hay en esta conversación. */
    private void avisarSinLeer() {
        if (avisadoSinLeer) {
            return;
        }
        avisadoSinLeer = true;
        int sinLeer = contarSinLeer();
        if (sinLeer > 0) {
            voz.agregar(sinLeer == 1
                    ? getString(R.string.hay_sin_leer_uno)
                    : getString(R.string.hay_sin_leer, sinLeer));
        }
    }

    private boolean contiene(long id) {
        for (int i = 0; i < mensajes.size(); i++) {
            if (mensajes.get(i).id == id) {
                return true;
            }
        }
        return false;
    }

    private String hora() {
        return new java.text.SimpleDateFormat("HH:mm", new java.util.Locale("es", "AR"))
                .format(new java.util.Date());
    }

    private void mostrarEstado(String texto, boolean decirlo) {
        estado.setText(texto);
        if (decirlo && (lectura == null || !lectura.activa())) {
            voz.decir(texto);
        }
    }

    // ---------- lista ----------

    private void dibujarLista(boolean bajarAlFinal) {
        final long yo = Sesion.id(this);
        StringBuilder firma = new StringBuilder();
        for (int i = 0; i < mensajes.size(); i++) {
            firma.append(mensajes.get(i).id).append(',');
        }
        boolean cambio = firmaDibujada == null || !firma.toString().equals(firmaDibujada);
        if (!cambio) {
            return;
        }
        firmaDibujada = firma.toString();

        lista.removeAllViews();
        if (mensajes.isEmpty()) {
            TextView vacio = new TextView(this);
            vacio.setText(getString(R.string.chat_vacio));
            vacio.setTextSize(18f);
            vacio.setPadding(8, 16, 8, 16);
            lista.addView(vacio);
            return;
        }
        for (int i = 0; i < mensajes.size(); i++) {
            final Mensaje m = mensajes.get(i);
            Button fila = new Button(this);
            fila.setText(m.paraMostrar(yo));
            fila.setTextSize(18f);
            fila.setMinHeight(64);
            fila.setAllCaps(false);
            fila.setContentDescription(descripcion(m, yo));
            fila.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (lectura != null && lectura.activa()) {
                        lectura.detener();
                    }
                    if (m.esAudio()) {
                        reproducirAudio(m);
                    } else {
                        voz.decir(m.paraMostrar(Sesion.id(ChatActivity.this)));
                    }
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            p.setMargins(0, 0, 0, 6);
            lista.addView(fila, p);
        }
        if (bajarAlFinal) {
            desplazador.post(new Runnable() {
                @Override
                public void run() {
                    desplazador.fullScroll(View.FOCUS_DOWN);
                }
            });
        }
    }

    private String descripcion(Mensaje m, long yo) {
        String base;
        String comoTocarlo;
        if (m.esAudio()) {
            int segundos = m.duracion > 0 ? Math.max(1, m.duracion / 1000) : 0;
            base = m.quien(yo) + ", mensaje de voz";
            if (segundos > 0) {
                base = base + " de " + segundos + " segundos";
            }
            comoTocarlo = " Tocá dos veces para escucharlo.";
        } else {
            base = m.paraMostrar(yo);
            comoTocarlo = " Tocá dos veces para que lo lea de nuevo.";
        }
        if (m.esMio(yo)) {
            base = base + ", " + m.estadoPalabra();
        }
        return base + "." + comoTocarlo;
    }

    // ---------- enviar ----------

    private void enviarTexto() {
        final String texto = campo.getText().toString().trim();
        if (texto.length() == 0) {
            Sonidos.reproducir(this, Sonidos.ERROR);
            mostrarEstado(getString(R.string.escribi_algo), true);
            campo.requestFocus();
            return;
        }
        if (!Api.hayRed(this)) {
            Sonidos.reproducir(this, Sonidos.ERROR);
            mostrarEstado(getString(R.string.sin_red), true);
            return;
        }
        botonEnviar.setEnabled(false);
        estado.setText(getString(R.string.enviando));
        new Thread(new Runnable() {
            @Override
            public void run() {
                Mensaje creado = null;
                String error = null;
                boolean sinSesion = false;
                try {
                    if (esGrupo) {
                        creado = Api.enviarTextoGrupo(Sesion.token(ChatActivity.this), grupoId, texto);
                    } else {
                        creado = Api.enviarTexto(Sesion.token(ChatActivity.this), otroId, texto);
                    }
                } catch (Api.Error e) {
                    sinSesion = e.sinSesion();
                    if ("bloqueado".equals(e.codigo) && !esGrupo) {
                        boolean mio = Api.esBloqueadoMio(Sesion.token(ChatActivity.this), otroId);
                        error = getString(mio ? R.string.no_podes_escribir_bloqueaste
                                : R.string.no_podes_escribir_te_bloqueo);
                    } else {
                        error = e.corto;
                    }
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final Mensaje fm = creado;
                final String fe = error;
                final boolean fs = sinSesion;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        botonEnviar.setEnabled(true);
                        if (fs) {
                            Sesion.borrar(ChatActivity.this);
                            mostrarEstado(getString(R.string.sesion_vencida), true);
                            irAEntrada();
                            return;
                        }
                        if (fe != null) {
                            Sonidos.reproducir(ChatActivity.this, Sonidos.ERROR);
                            mostrarEstado(fe, true);
                            return;
                        }
                        campo.setText("");
                        Sonidos.reproducir(ChatActivity.this, Sonidos.ENVIAR_TEXTO);
                        mostrarEstado(getString(R.string.enviado), true);
                        if (fm != null && fm.id > 0) {
                            enviados.put(fm.id, System.currentTimeMillis());
                            if (!contiene(fm.id)) {
                                mensajes.add(fm);
                            }
                            if (fm.id > Almacen.ultimoId(ChatActivity.this, clave)) {
                                Almacen.guardarUltimoId(ChatActivity.this, clave, fm.id);
                            }
                            Almacen.guardar(ChatActivity.this, clave, mensajes);
                            dibujarLista(true);
                        } else {
                            refrescar(true);
                        }
                    }
                });
            }
        }).start();
    }

    // ---------- grabar ----------

    private void tocarBotonGrabar() {
        if (grabador.grabando()) {
            porMantener = false;
            terminarGrabacion();
            return;
        }
        empezarGrabacion(false);
    }

    private void empezarGrabacion(boolean mantener) {
        if (grabador.grabando() || abriendo) {
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Sonidos.reproducir(this, Sonidos.ERROR);
            mostrarEstado(getString(R.string.pido_mic), true);
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        // Nada de voz mientras graba: se grabaría y le llegaría a la otra persona.
        // Se corta la lectura y la reproducción, se avisa con el sonido de siempre
        // y el micrófono se abre un instante después, para que el sonido no quede
        // adentro del mensaje.
        if (lectura != null) {
            lectura.detener();
        }
        soltarReproductor();
        Sonidos.reproducir(this, Sonidos.GRABAR_EMPEZAR);
        Microfono.abrir();
        abriendo = true;
        porMantener = mantener;
        // El texto sí queda en pantalla (el lector lo puede leer cuando quiera),
        // pero la app no lo dice en voz alta.
        estado.setText(getString(mantener ? R.string.grabando_mantener : R.string.grabando_tocar));
        manejador.removeCallbacks(abrirMicrofono);
        manejador.postDelayed(abrirMicrofono, RETARDO_MIC_MS);
    }

    /** Abre el micrófono, ya con la app en silencio. */
    private final Runnable abrirMicrofono = new Runnable() {
        @Override
        public void run() {
            abriendo = false;
            try {
                grabador.empezar(ChatActivity.this);
                manejador.removeCallbacks(corteAutomatico);
                manejador.postDelayed(corteAutomatico, Config.DURACION_MAX_AUDIO_MS);
                bloqueada = false;
                botonGrabar.setText(getString(R.string.terminar_grabacion));
                botonGrabar.setContentDescription(getString(R.string.terminar_grabacion_desc));
                findViewById(R.id.boton_cancelar).setVisibility(View.VISIBLE);
                findViewById(R.id.boton_bloquear).setVisibility(View.VISIBLE);
                // Mientras graba quedan solo los botones de la grabación.
                botonLeer.setVisibility(View.GONE);
                botonMasConversacion.setVisibility(View.GONE);
            } catch (Exception e) {
                Microfono.cerrar();
                Sonidos.reproducir(ChatActivity.this, Sonidos.ERROR);
                estado.setText(getString(R.string.error_grabar));
            }
        }
    };

    /** Bloquea la grabación: sigue grabando aunque suelte el dedo, hasta tocar Enviar. */
    private void bloquearGrabacion() {
        if (!grabador.grabando() || bloqueada) {
            return;
        }
        bloqueada = true;
        botonGrabar.setText(getString(R.string.enviar_audio));
        botonGrabar.setContentDescription(getString(R.string.enviar_audio_desc));
        findViewById(R.id.boton_bloquear).setVisibility(View.GONE);
        mostrarEstado(getString(R.string.grabacion_bloqueada), true);
    }

    /** Descarta el audio sin mandarlo. */
    private void cancelarGrabacion() {
        if (!grabador.grabando()) {
            return;
        }
        manejador.removeCallbacks(corteAutomatico);
        porMantener = false;
        try {
            grabador.cancelar();
        } catch (Exception ignorada) {
        }
        Microfono.cerrar();
        Sonidos.reproducir(this, Sonidos.GRABAR_TERMINAR);
        bloqueada = false;
        botonGrabar.setText(getString(R.string.grabar));
        botonGrabar.setContentDescription(getString(R.string.grabar_desc));
        findViewById(R.id.boton_cancelar).setVisibility(View.GONE);
        findViewById(R.id.boton_bloquear).setVisibility(View.GONE);
        botonLeer.setVisibility(View.VISIBLE);
        botonMasConversacion.setVisibility(View.VISIBLE);
        mostrarEstado(getString(R.string.grabacion_cancelada), true);
    }

    private void terminarGrabacion() {
        manejador.removeCallbacks(corteAutomatico);
        byte[] datos = null;
        int duracion = 0;
        String error = null;
        try {
            datos = grabador.terminar();
            duracion = grabador.ultimaDuracion();
        } catch (Exception e) {
            error = e.getMessage() == null ? getString(R.string.error_grabar) : e.getMessage();
        }
        Microfono.cerrar();
        bloqueada = false;
        botonGrabar.setText(getString(R.string.grabar));
        botonGrabar.setContentDescription(getString(R.string.grabar_desc));
        findViewById(R.id.boton_cancelar).setVisibility(View.GONE);
        findViewById(R.id.boton_bloquear).setVisibility(View.GONE);
        botonLeer.setVisibility(View.VISIBLE);
        botonMasConversacion.setVisibility(View.VISIBLE);
        porMantener = false;
        if (error != null || datos == null) {
            Sonidos.reproducir(this, Sonidos.ERROR);
            mostrarEstado(error == null ? getString(R.string.error_grabar) : error, true);
            return;
        }
        Sonidos.reproducir(this, Sonidos.GRABAR_TERMINAR);
        if (cortadoAutomatico) {
            cortadoAutomatico = false;
            mostrarEstado(getString(R.string.audio_cortado), true);
        }
        if (duracion < 700) {
            Sonidos.reproducir(this, Sonidos.ERROR);
            mostrarEstado(getString(R.string.audio_corto), true);
            return;
        }
        enviarAudio(datos, duracion);
    }

    private void enviarAudio(final byte[] datos, final int duracion) {
        if (!Api.hayRed(this)) {
            Sonidos.reproducir(this, Sonidos.ERROR);
            mostrarEstado(getString(R.string.sin_red), true);
            return;
        }
        botonGrabar.setEnabled(false);
        estado.setText(getString(R.string.enviando_audio));
        new Thread(new Runnable() {
            @Override
            public void run() {
                Mensaje creado = null;
                String error = null;
                boolean sinSesion = false;
                try {
                    if (esGrupo) {
                        creado = Api.enviarAudioGrupo(Sesion.token(ChatActivity.this), grupoId, datos, duracion);
                    } else {
                        creado = Api.enviarAudio(Sesion.token(ChatActivity.this), otroId, datos, duracion);
                    }
                } catch (Api.Error e) {
                    sinSesion = e.sinSesion();
                    if ("bloqueado".equals(e.codigo) && !esGrupo) {
                        boolean mio = Api.esBloqueadoMio(Sesion.token(ChatActivity.this), otroId);
                        error = getString(mio ? R.string.no_podes_escribir_bloqueaste
                                : R.string.no_podes_escribir_te_bloqueo);
                    } else {
                        error = e.corto;
                    }
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final Mensaje fm = creado;
                final String fe = error;
                final boolean fs = sinSesion;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        botonGrabar.setEnabled(true);
                        if (fs) {
                            Sesion.borrar(ChatActivity.this);
                            mostrarEstado(getString(R.string.sesion_vencida), true);
                            irAEntrada();
                            return;
                        }
                        if (fe != null) {
                            Sonidos.reproducir(ChatActivity.this, Sonidos.ERROR);
                            mostrarEstado(fe, true);
                            return;
                        }
                        mostrarEstado(getString(R.string.audio_enviado), true);
                        if (fm != null && fm.id > 0) {
                            if (!contiene(fm.id)) {
                                mensajes.add(fm);
                            }
                            if (fm.id > Almacen.ultimoId(ChatActivity.this, clave)) {
                                Almacen.guardarUltimoId(ChatActivity.this, clave, fm.id);
                            }
                            Almacen.guardar(ChatActivity.this, clave, mensajes);
                            dibujarLista(true);
                        } else {
                            refrescar(true);
                        }
                    }
                });
            }
        }).start();
    }

    // ---------- audio ----------

    private void reproducirAudio(Mensaje m) {
        if (Microfono.abierto()) {
            return;
        }
        if (m.audio == null || m.audio.length() == 0) {
            mostrarEstado(getString(R.string.audio_no_guardado), true);
            return;
        }
        try {
            byte[] datos = Base64.decode(m.audio, Base64.DEFAULT);
            File f = new File(getCacheDir(), "escuchar.m4a");
            FileOutputStream salida = new FileOutputStream(f);
            salida.write(datos);
            salida.flush();
            salida.close();
            soltarReproductor();
            archivoAudio = f;
            reproductor = new MediaPlayer();
            reproductor.setDataSource(f.getAbsolutePath());
            reproductor.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    soltarReproductor();
                    borrarArchivoAudio();
                }
            });
            reproductor.prepare();
            float velocidad = Almacen.velocidadAudio(this);
            if (velocidad > 1.01f) {
                try {
                    reproductor.setPlaybackParams(new PlaybackParams().setSpeed(velocidad));
                } catch (Exception ignorada) {
                }
            }
            reproductor.start();
            voz.decir(getString(velocidad > 1.01f ? R.string.escuchando_audio_rapido : R.string.escuchando_audio));
        } catch (Exception e) {
            Sonidos.reproducir(this, Sonidos.ERROR);
            mostrarEstado(getString(R.string.error_audio), true);
        }
    }

    private void limpiarTemporales() {
        try {
            File[] basura = {
                    new File(getCacheDir(), "voz.m4a"),
                    new File(getCacheDir(), "escuchar.m4a"),
                    new File(getCacheDir(), "lectura.m4a")};
            for (int i = 0; i < basura.length; i++) {
                if (basura[i].exists()) {
                    basura[i].delete();
                }
            }
        } catch (Exception ignorada) {
        }
    }

    private void borrarArchivoAudio() {
        try {
            if (archivoAudio != null && archivoAudio.exists()) {
                archivoAudio.delete();
            }
        } catch (Exception ignorada) {
        } finally {
            archivoAudio = null;
        }
    }

    private void soltarReproductor() {
        try {
            if (reproductor != null) {
                if (reproductor.isPlaying()) {
                    reproductor.stop();
                }
                reproductor.release();
            }
        } catch (Exception ignorada) {
        } finally {
            reproductor = null;
        }
    }

    private void irAEntrada() {
        Intent i = new Intent(this, EntradaActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }
}
