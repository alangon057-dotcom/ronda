package ar.alan.ronda;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import java.io.File;

/** La aplicación: actualizarla, escuchar los sonidos y ver los créditos. */
public class AplicacionActivity extends Activity {

    private TextView estado;
    private Button botonActualizacion;
    private Button botonAvisarEscribiendo;
    private Voz voz;
    private boolean buscandoActualizacion = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Sesion.hay(this)) {
            finish();
            return;
        }

        setContentView(R.layout.activity_aplicacion);
        estado = (TextView) findViewById(R.id.estado);
        botonActualizacion = (Button) findViewById(R.id.boton_actualizacion);
        botonAvisarEscribiendo = (Button) findViewById(R.id.boton_avisar_escribiendo);
        voz = new Voz(this, null);
        Sonidos.preparar(this);

        findViewById(R.id.boton_probar_sonidos).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(AplicacionActivity.this, ProbarSonidosActivity.class));
            }
        });
        botonActualizacion.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                buscarActualizacion();
            }
        });
        botonAvisarEscribiendo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean ahora = !Almacen.avisarEscribiendo(AplicacionActivity.this);
                Almacen.guardarAvisarEscribiendo(AplicacionActivity.this, ahora);
                actualizarBotonAvisarEscribiendo();
                decir(getString(ahora ? R.string.avisar_escribiendo_ahora_on
                        : R.string.avisar_escribiendo_ahora_off));
            }
        });
        findViewById(R.id.boton_estado_avisos).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(AplicacionActivity.this, EstadoAvisosActivity.class));
            }
        });
        findViewById(R.id.boton_acerca).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(AplicacionActivity.this, AcercaActivity.class));
            }
        });
        findViewById(R.id.boton_volver).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        actualizarBotonAvisarEscribiendo();
        String ayuda = getString(R.string.aplicacion_ayuda);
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

    private void actualizarBotonAvisarEscribiendo() {
        boolean avisar = Almacen.avisarEscribiendo(this);
        botonAvisarEscribiendo.setText(getString(avisar
                ? R.string.avisar_escribiendo_on : R.string.avisar_escribiendo_off));
        botonAvisarEscribiendo.setContentDescription(getString(avisar
                ? R.string.avisar_escribiendo_on_desc : R.string.avisar_escribiendo_off_desc));
    }

    private void decir(String texto) {
        estado.setText(texto);
        if (voz != null) {
            voz.decir(texto);
        }
    }

    // ---------- actualización ----------

    private void buscarActualizacion() {
        if (buscandoActualizacion) {
            return;
        }
        if (Config.ES_PRUEBA) {
            decir(getString(R.string.prueba_no_actualiza));
            return;
        }
        if (!Api.hayRed(this)) {
            Sonidos.reproducir(this, Sonidos.ERROR);
            decir(getString(R.string.sin_red));
            return;
        }
        // Si falta el permiso de instalar apps, se avisa antes de bajar nada.
        if (!Actualizador.puedeInstalar(this)) {
            decir(getString(R.string.permiso_instalar));
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignorada) {
            }
            return;
        }
        buscandoActualizacion = true;
        botonActualizacion.setEnabled(false);
        decir(getString(R.string.buscando_actualizacion));
        new Thread(new Runnable() {
            @Override
            public void run() {
                String aviso = null;
                String error = null;
                File apk = null;
                try {
                    Actualizador.Info info = Actualizador.consultar();
                    if (info.codigo <= Actualizador.versionInstalada(AplicacionActivity.this)) {
                        aviso = getString(R.string.ya_ultima);
                    } else {
                        String nombre = info.nombre != null && info.nombre.length() > 0
                                ? info.nombre : String.valueOf(info.codigo);
                        aviso = getString(R.string.hay_nueva, nombre);
                        apk = Actualizador.descargar(AplicacionActivity.this, info);
                    }
                } catch (Exception e) {
                    error = Api.corto(e);
                }
                final String fa = aviso;
                final String fe = error;
                final File fapk = apk;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        buscandoActualizacion = false;
                        botonActualizacion.setEnabled(true);
                        if (fe != null) {
                            Sonidos.reproducir(AplicacionActivity.this, Sonidos.ERROR);
                            decir(fe);
                            return;
                        }
                        decir(fa);
                        if (fapk != null) {
                            instalarActualizacion(fapk);
                        }
                    }
                });
            }
        }).start();
    }

    private void instalarActualizacion(File apk) {
        if (!Actualizador.firmaEsperada(this)) {
            Sonidos.reproducir(this, Sonidos.ERROR);
            decir(getString(R.string.firma_instalada_distinta));
            return;
        }
        if (!Actualizador.puedeInstalar(this)) {
            decir(getString(R.string.permiso_instalar));
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignorada) {
            }
            return;
        }
        try {
            decir(getString(R.string.abriendo_instalador));
            Actualizador.instalar(this, apk);
        } catch (Exception e) {
            Sonidos.reproducir(this, Sonidos.ERROR);
            decir(getString(R.string.no_pude_abrir_instalador));
        }
    }
}
