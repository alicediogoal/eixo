package io.github.alicediogoal.eixo.widgets;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Busca os dados em segundo plano: a cada 30 minutos e pouco depois de o Eixo ser aberto por um widget. */
public final class SyncJob extends JobService {
    private static final int PERIODIC = 1, SOON = 2;

    private static JobInfo.Builder job(Context c, int id) {
        return new JobInfo.Builder(id, new ComponentName(c, SyncJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
    }
    static void ensure(Context c) {
        JobScheduler s = c.getSystemService(JobScheduler.class);
        if (s.getPendingJob(PERIODIC) == null) s.schedule(job(c, PERIODIC).setPeriodic(30 * 60_000L).setPersisted(true).build());
    }
    static void soon(Context c, long delayMs) {
        c.getSystemService(JobScheduler.class).schedule(job(c, SOON).setMinimumLatency(delayMs).build());
    }

    @Override public boolean onStartJob(JobParameters p) {
        new Thread(() -> {
            try { Cloud.sync(this); } catch (Exception e) { /* sem conexão: fica a última cópia e o próximo ciclo tenta de novo */ }
            Widgets.renderAll(this);
            jobFinished(p, false);
        }).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) { return false; }
}
