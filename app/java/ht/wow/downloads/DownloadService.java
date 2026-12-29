package ht.wow.downloads;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Kontinye telechaje menm lè moun nan soti nan aplikasyon an. */
public class DownloadService extends Service {
    private static final String CHANNEL = "downloads";
    private static final int NOTE = 1;
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wake;
    private long lastNote;

    static void enqueue(Context c, String url, String referer, String kind, String quality) {
        Store.init(c);
        Item i = new Item();
        i.id = UUID.randomUUID().toString();
        i.url = url; i.referer = referer; i.kind = kind; i.quality = quality;
        i.time = System.currentTimeMillis();
        Store.add(i);
        start(c, i);
    }

    static void retry(Context c, Item i) {
        i.error = ""; i.progress = -1; i.speed = ""; i.eta = ""; i.status = Item.QUEUED;
        Store.save();
        start(c, i);
    }

    private static void start(Context c, Item i) {
        Intent n = new Intent(c, DownloadService.class).putExtra("id", i.id);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(n); else c.startService(n);
    }

    @Override public void onCreate() {
        super.onCreate();
        Store.init(this);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, T.s(this, "channel"), NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
        wake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wow:downloads");
        wake.setReferenceCounted(false);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTE, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(NOTE, note());
        final Item i = intent == null ? null : Store.get(intent.getStringExtra("id"));
        if (i == null) { finishIfIdle(); return START_NOT_STICKY; }
        wake.acquire(2L * 3600 * 1000);
        pool.execute(() -> work(i));
        return START_NOT_STICKY;
    }

    private void work(Item i) {
        if (Item.QUEUED.equals(i.status)) {
            Engine e = Engine.get(this);
            try {
                e.download(i, this::refresh);
            } catch (InterruptedException x) {
                i.status = Item.CANCELED;
            } catch (Exception x) {
                if (!Item.CANCELED.equals(i.status)) {
                    i.error = Links.explain(x instanceof java.net.UnknownHostException ? "unknownhost" : String.valueOf(x.getMessage()));
                    i.status = Item.ERROR;
                }
            }
            i.speed = ""; i.eta = "";
            Store.save();
        }
        main.post(this::finishIfIdle);
    }

    private void finishIfIdle() {
        if (Store.activeCount() > 0) { show(); return; }
        if (wake.isHeld()) wake.release();
        stopForeground(true);
        stopSelf();
    }

    private void refresh() {
        long now = System.currentTimeMillis();
        if (now - lastNote < 1000) return;
        lastNote = now;
        main.post(() -> { if (Store.activeCount() > 0) show(); });
    }

    private void show() { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(NOTE, note()); }

    private Notification note() {
        Item i = Store.firstRunning();
        int n = Store.activeCount();
        String title = i == null || i.title.isEmpty() ? "Wow Downloads" : i.title;
        String text = n > 1 ? T.s(this, "many").replace("#", String.valueOf(n)) : i != null && i.progress >= 0 ? i.progress + "%  " + i.speed : T.s(this, "preparing");
        Intent open = new Intent(this, MainActivity.class).putExtra("tab", "list");
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_note).setColor(0xFF0A4DFF).setContentTitle(title).setContentText(text)
                .setContentIntent(pi).setOngoing(true).setOnlyAlertOnce(true)
                .setProgress(100, i == null ? 0 : Math.max(0, i.progress), i == null || i.progress < 0);
        return b.build();
    }

    @Override public void onDestroy() { if (wake != null && wake.isHeld()) wake.release(); pool.shutdown(); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
