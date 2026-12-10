package at.mboes.handyscan;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

/**
 * Vordergrunddienst, solange zusammengesetzt wird. Er hält den App-Prozess (und damit die WebView)
 * am Leben und den Prozessor wach, auch wenn die App verlassen wird oder der Bildschirm ausgeht.
 */
public class ScanService extends Service {
    static final String CH_RUN = "run", CH_DONE = "done";
    static final int ID_RUN = 1, ID_DONE = 2;
    static volatile boolean running;
    static volatile String lastText = "";

    private PowerManager.WakeLock wl;

    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel run = new NotificationChannel(CH_RUN, "Zusammensetzen läuft", NotificationManager.IMPORTANCE_LOW);
        run.setShowBadge(false);
        nm.createNotificationChannel(run);
        nm.createNotificationChannel(new NotificationChannel(CH_DONE, "Zusammensetzen fertig", NotificationManager.IMPORTANCE_DEFAULT));
    }

    private static PendingIntent open(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static Notification build(Context c, String text, int percent) {
        Notification.Builder b = new Notification.Builder(c, CH_RUN)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Scan wird zusammengesetzt")
                .setContentText(text == null || text.isEmpty() ? "Bitte warten …" : text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open(c));
        if (percent >= 0) b.setProgress(100, Math.min(100, percent), false);
        else b.setProgress(0, 0, true);
        if (android.os.Build.VERSION.SDK_INT >= 31)
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }

    static void start(Context c) {
        channels(c);
        lastText = "";
        try {
            c.startForegroundService(new Intent(c, ScanService.class));
        } catch (Exception e) {
            Log.e("Handyscan", "Dienst konnte nicht starten", e);
        }
    }

    static void update(Context c, String text, int percent) {
        lastText = text;
        if (!running) return;
        c.getSystemService(NotificationManager.class).notify(ID_RUN, build(c, text, percent));
    }

    /** Arbeit beendet: Dienst stoppen und, falls die App nicht offen ist, Bescheid geben. */
    static void finish(Context c) {
        stop(c);
        if (MainActivity.visible) return;
        Notification n = new Notification.Builder(c, CH_DONE)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Zusammensetzen fertig")
                .setContentText(lastText)
                .setStyle(new Notification.BigTextStyle().bigText(lastText))
                .setAutoCancel(true)
                .setContentIntent(open(c))
                .build();
        c.getSystemService(NotificationManager.class).notify(ID_DONE, n);
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, ScanService.class));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification n = build(this, lastText, -1);
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29)
                startForeground(ID_RUN, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else
                startForeground(ID_RUN, n);
        } catch (Exception e) {
            Log.e("Handyscan", "startForeground", e);
            stopSelf();
            return START_NOT_STICKY;
        }
        running = true;
        if (wl == null) {
            wl = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Handyscan:stitch");
            wl.setReferenceCounted(false);
            wl.acquire(6 * 60 * 60 * 1000L);
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onTimeout(int startId, int fgsType) {
        // Android 15 begrenzt Datenverarbeitung im Hintergrund auf 6 Stunden pro Tag
        stopSelf();
    }

    @Override
    public void onDestroy() {
        running = false;
        if (wl != null && wl.isHeld()) wl.release();
        wl = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}
