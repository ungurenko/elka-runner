package com.ungurenko.elkarunner;

import android.app.*;
import android.app.job.*;
import android.content.*;
import java.util.concurrent.TimeUnit;

public final class UpdateJob extends JobService {
    static final int ID = 390;
    private static final String CHANNEL = "updates";
    private Thread worker;

    static void schedule(Context c) {
        JobScheduler scheduler = c.getSystemService(JobScheduler.class);
        if (scheduler.getPendingJob(ID) == null)
            scheduler.schedule(new JobInfo.Builder(ID, new ComponentName(c, UpdateJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(TimeUnit.DAYS.toMillis(1)).setPersisted(true).build());
    }

    @Override public boolean onStartJob(JobParameters params) {
        worker = new Thread(() -> {
            try {
                Release release = Release.check(this);
                if (!Thread.currentThread().isInterrupted()) {
                    SharedPreferences prefs = getSharedPreferences("updates", MODE_PRIVATE);
                    NotificationManager nm = getSystemService(NotificationManager.class);
                    if (release == null) nm.cancel(ID);
                    else if (nm.areNotificationsEnabled() && !release.version.equals(prefs.getString("sent", ""))) {
                        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Обновления игры",
                                NotificationManager.IMPORTANCE_LOW));
                        PendingIntent open = PendingIntent.getActivity(this, 0,
                                new Intent(this, MainActivity.class).setAction("open.update"),
                                PendingIntent.FLAG_IMMUTABLE);
                        nm.notify(ID, new Notification.Builder(this, CHANNEL)
                                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                                .setContentTitle("Ёлка-раннер · версия " + release.version)
                                .setContentText("Откройте игру, чтобы обновить её")
                                .setContentIntent(open).setAutoCancel(true)
                                .build());
                        prefs.edit().putString("sent", release.version).apply();
                    }
                }
            } catch (Exception e) { android.util.Log.w("UpdateJob", "Check failed", e); }
            finally { if (!Thread.currentThread().isInterrupted()) jobFinished(params, false); }
        });
        worker.start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        worker.interrupt();
        return true;
    }
}
