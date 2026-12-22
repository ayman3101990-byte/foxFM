package cc.vulpfm.app;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Weekly cache cleanup scheduled with the framework JobScheduler (no extra dependency). */
public class CacheCleanJobService extends JobService {
    @Override public boolean onStartJob(final JobParameters params) {
        new Thread(() -> {
            try {
                CacheCleaner.cleanInBackground(getApplicationContext());
            } finally {
                jobFinished(params, false);
            }
        }, "fox-cache-job").start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        return false;
    }
}
