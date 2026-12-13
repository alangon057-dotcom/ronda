package ar.alan.ronda;

import android.app.Application;
import android.os.Bundle;

/** Arranca el servicio de avisos cuando la app tiene sesión. */
public class RondaApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        Push.preparar(this);
        if (!(Config.SOLO_PUSH && Push.configurado())) {
            ReengancheJobService.programar(this);
        }
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(android.app.Activity actividad, Bundle estado) {
            }

            @Override
            public void onActivityStarted(android.app.Activity actividad) {
                PrimerPlano.entrar();
                if (Sesion.hay(RondaApp.this)) {
                    Push.registrarSiHaceFalta(RondaApp.this);
                    AvisoService.asegurar(RondaApp.this);
                    Latido.arrancar(RondaApp.this);
                }
            }

            @Override
            public void onActivityResumed(android.app.Activity actividad) {
            }

            @Override
            public void onActivityPaused(android.app.Activity actividad) {
            }

            @Override
            public void onActivityStopped(android.app.Activity actividad) {
                PrimerPlano.salir();
                if (!PrimerPlano.activo()) {
                    Latido.parar();
                }
            }

            @Override
            public void onActivitySaveInstanceState(android.app.Activity actividad, Bundle estado) {
            }

            @Override
            public void onActivityDestroyed(android.app.Activity actividad) {
            }
        });
    }
}
