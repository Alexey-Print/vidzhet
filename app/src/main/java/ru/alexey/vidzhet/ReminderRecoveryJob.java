package ru.alexey.vidzhet;

import android.app.job.JobParameters;
import android.app.job.JobService;

// Backup for missed/cancelled daily alarms; no network, foreground service or wake lock.
public class ReminderRecoveryJob extends JobService {
    @Override public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            try { Reminders.schedule(getApplicationContext(), false); }
            catch (RuntimeException e) { android.util.Log.w("Reminders", "Recovery check failed", e); }
            finally { jobFinished(params, false); }
        }, "birthday-recovery").start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        // The check is short and idempotent; another system delivery is safe.
        return true;
    }
}
