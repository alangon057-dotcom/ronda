package ar.alan.ronda;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/**
 * Trabajo periódico del sistema (cada 15 minutos) que se encarga de que el
 * servicio de avisos vuelva a estar andando. Es el camino que sobrevive a que
 * Android mate el proceso y a que se reinicie el teléfono.
 *
 * Si el servicio no se puede levantar (porque Android no deja arrancar un
 * servicio en primer plano desde atrás), igual hace la revisión acá mismo, así
 * los mensajes no se pierden: llegan cada 15 minutos en vez de al instante.
 */
public class ReengancheJobService extends JobService {

    private static final int ID_TRABAJO = 21;

    public static void programar(Context contexto) {
        try {
            JobScheduler planificador = (JobScheduler) contexto.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (planificador == null) {
                return;
            }
            JobInfo trabajo = new JobInfo.Builder(ID_TRABAJO,
                    new ComponentName(contexto, ReengancheJobService.class))
                    .setPeriodic(Config.INTERVALO_REENGANCHE_MS)
                    .setPersisted(true)
                    .build();
            planificador.schedule(trabajo);
        } catch (Exception ignorada) {
        }
    }

    public static void cancelar(Context contexto) {
        try {
            JobScheduler planificador = (JobScheduler) contexto.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (planificador != null) {
                planificador.cancel(ID_TRABAJO);
            }
        } catch (Exception ignorada) {
        }
    }

    @Override
    public boolean onStartJob(final JobParameters parametros) {
        final Context contexto = this;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (Sesion.hay(contexto) && !Almacen.paradaVoluntaria(contexto)
                            && !AvisoService.estaCorriendo()) {
                        AvisoService.asegurar(contexto);
                        // Por si el servicio no arranca, se revisa acá mismo.
                        Chequeo.revisar(contexto);
                    }
                } catch (Exception ignorada) {
                } finally {
                    jobFinished(parametros, false);
                }
            }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters parametros) {
        return true;
    }
}
