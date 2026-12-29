package ht.wow.downloads;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

/** Tcheke de fwa pa jou si gen yon nouvo vèsyon aplikasyon an, epi avèti moun nan yon sèl fwa pou chak vèsyon. */
public class UpdateJob extends JobService {
    private static final int JOB = 7, NOTE = 2;
    private static final String CHANNEL = "updates";

    static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        for (JobInfo j : js.getAllPendingJobs()) if (j.getId() == JOB) return;
        js.schedule(new JobInfo.Builder(JOB, new ComponentName(c, UpdateJob.class))
                .setPeriodic(12L * 3600 * 1000).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }

    private static String base(Context c) { return c.getString(R.string.update_base); }

    /** Mande sit la ki dènye vèsyon ki genyen. */
    static void check(Context c) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(base(c) + "/releases/latest").openConnection();
        h.setConnectTimeout(20000);
        h.setReadTimeout(20000);
        h.setInstanceFollowRedirects(false);
        String tag;
        try { tag = Links.releaseTag(h.getHeaderField("Location")); } finally { h.disconnect(); }
        if (!tag.isEmpty()) T.prefs(c).edit().putString("latest", tag).apply();
    }

    /** Non nouvo vèsyon an, oswa vid si aplikasyon an ajou. */
    static String available(Context c) {
        String tag = T.prefs(c).getString("latest", "");
        return Links.build(tag) > installed(c) ? tag.substring(1) : "";
    }

    static String apkUrl(Context c) {
        boolean modern = Build.SUPPORTED_64_BIT_ABIS.length > 0;
        return base(c) + "/releases/latest/download/" + (modern ? "WowDownloads.apk" : "WowDownloads-ansyen.apk");
    }

    @SuppressWarnings("deprecation")
    private static int installed(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; }
        catch (android.content.pm.PackageManager.NameNotFoundException e) { return Integer.MAX_VALUE; }
    }

    @Override public boolean onStartJob(final JobParameters p) {
        new Thread(() -> {
            boolean again = false;
            try { check(this); announce(); } catch (IOException e) { again = true; }
            jobFinished(p, again);
        }).start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { return true; }

    private void announce() {
        String v = available(this);
        if (v.isEmpty() || v.equals(T.prefs(this).getString("announced", ""))) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (!nm.areNotificationsEnabled()) return;
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel(CHANNEL, T.s(this, "updates"), NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent pi = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class).putExtra("tab", "home"),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        nm.notify(NOTE, b.setSmallIcon(R.drawable.ic_note).setColor(0xFF0A4DFF).setContentTitle(T.s(this, "newver"))
                .setContentText(T.s(this, "newtap").replace("#", v)).setContentIntent(pi).setAutoCancel(true).build());
        T.prefs(this).edit().putString("announced", v).apply();
    }

    static void clear(Context c) { ((NotificationManager) c.getSystemService(NOTIFICATION_SERVICE)).cancel(NOTE); }
}
