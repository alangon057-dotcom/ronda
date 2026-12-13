package ar.alan.ronda;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

/** Pantalla Acerca de: créditos, versión y qué hace cada sonido. */
public class AcercaActivity extends Activity {

    private Voz voz;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_acerca);
        voz = new Voz(this, null);

        String version = "";
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            version = info.versionName;
        } catch (Exception ignorada) {
        }

        // Lo primero que se escucha al entrar son los créditos.
        TextView credito = (TextView) findViewById(R.id.credito);
        credito.setText(getString(R.string.acerca_credito));
        credito.setContentDescription(getString(R.string.acerca_credito_desc));
        voz.decir(getString(R.string.acerca_credito));

        TextView texto = (TextView) findViewById(R.id.acerca_texto);
        texto.setText(getString(R.string.acerca_texto, version));
        texto.setContentDescription(getString(R.string.acerca_texto, version));

        Button volver = (Button) findViewById(R.id.boton_volver);
        volver.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (voz != null) {
            voz.cerrar();
        }
    }
}
