package app.psi.reader;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import org.json.JSONObject;

import java.util.Map;

/**
 * Foreground Service keeping anime, manhwa, and manga downloads alive in the background
 * with a live progress notification plus push notifications for completion and failures
 * (including direct Restart and Switch Source actions).
 */
public final class DownloadService extends Service {
    public static final String CHANNEL_PROGRESS = "phi_dl_progress";
    public static final String CHANNEL_ALERTS = "phi_dl_alerts";
    public static final int NOTIF_PROGRESS_ID = 7100;

    public static final String ACTION_SYNC = "app.psi.reader.DL_SYNC";
    public static final String ACTION_STOP = "app.psi.reader.DL_STOP";

    public static final String EXTRA_ROUTE = "phi_dl_route";
    public static final String EXTRA_ACTION = "phi_dl_action";
    public static final String EXTRA_EVENT_JSON = "phi_dl_event_json";

    private static volatile boolean running = false;
    private PowerManager.WakeLock wakeLock;
    private WifiManager.WifiLock wifiLock;
    private final Handler stopHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingStopRunnable;

    public static boolean isRunning() {
        return running;
    }

    public static void ensureChannels(Context ctx) {
        if (ctx == null || Build.VERSION.SDK_INT < 26) return;
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            NotificationChannel progress = new NotificationChannel(
                CHANNEL_PROGRESS,
                "Active Downloads",
                NotificationManager.IMPORTANCE_LOW
            );
            progress.setDescription("Ongoing anime, manhwa, and manga download progress");
            progress.setShowBadge(false);
            progress.enableLights(false);
            progress.enableVibration(false);
            nm.createNotificationChannel(progress);

            NotificationChannel alerts = new NotificationChannel(
                CHANNEL_ALERTS,
                "Download Alerts",
                NotificationManager.IMPORTANCE_HIGH
            );
            alerts.setDescription("Notifications when downloads finish or fail");
            alerts.setShowBadge(true);
            nm.createNotificationChannel(alerts);
        } catch (Throwable ignored) {}
    }

    public static boolean canPostNotifications(Context ctx) {
        if (ctx == null) return false;
        if (Build.VERSION.SDK_INT >= 33) {
            return ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    public static void syncState(Context ctx, Map<String, Object> snapshot) {
        if (ctx == null || snapshot == null) return;
        Context appCtx = ctx.getApplicationContext();
        ensureChannels(appCtx);

        int active = 0;
        Object ac = snapshot.get("activeCount");
        if (ac instanceof Number) active = ((Number) ac).intValue();

        if (active > 0) {
            if (running) {
                updateProgressNotification(appCtx, snapshot);
            } else {
                Intent i = new Intent(appCtx, DownloadService.class);
                i.setAction(ACTION_SYNC);
                try {
                    if (Build.VERSION.SDK_INT >= 26) {
                        appCtx.startForegroundService(i);
                    } else {
                        appCtx.startService(i);
                    }
                } catch (Throwable ignored) {
                    // Fallback: still post notification if OS disallowed foreground start from background
                    updateProgressNotification(appCtx, snapshot);
                }
            }
        } else if (running) {
            try {
                Intent stop = new Intent(appCtx, DownloadService.class);
                stop.setAction(ACTION_STOP);
                appCtx.startService(stop);
            } catch (Throwable ignored) {
                try {
                    appCtx.stopService(new Intent(appCtx, DownloadService.class));
                } catch (Throwable ignored2) {}
            }
        }
    }

    public static void postTerminalNotification(Context ctx, Map<String, Object> event) {
        if (ctx == null || event == null) return;
        Context appCtx = ctx.getApplicationContext();
        ensureChannels(appCtx);
        if (!canPostNotifications(appCtx)) return;

        try {
            NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            String status = str(event.get("status"));
            String id = str(event.get("id"));
            String mediaType = str(event.get("mediaType"));
            String title = str(event.get("title"));
            String label = str(event.get("label"));
            String source = str(event.get("source"));
            String error = str(event.get("error"));
            if (title.isEmpty()) title = "Phi Download";
            String itemLine = label.isEmpty() ? title : (title + " — " + label);
            int notifId = alertNotifId(id + "|" + status);

            JSONObject evJson = new JSONObject();
            for (Map.Entry<String, Object> e : event.entrySet()) {
                try {
                    evJson.put(e.getKey(), e.getValue());
                } catch (Throwable ignored) {}
            }

            if ("completed".equals(status)) {
                Intent openIntent = new Intent(appCtx, MainActivity.class);
                openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                openIntent.putExtra(EXTRA_ROUTE, "downloaded");
                PendingIntent openPi = PendingIntent.getActivity(
                    appCtx, notifId, openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );

                Notification n = new Notification.Builder(appCtx, CHANNEL_ALERTS)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("Download Complete")
                    .setContentText(itemLine)
                    .setStyle(new Notification.BigTextStyle().bigText(itemLine + " is ready to read/watch offline."))
                    .setContentIntent(openPi)
                    .setAutoCancel(true)
                    .setPriority(Notification.PRIORITY_DEFAULT)
                    .build();
                nm.notify(notifId, n);
            } else if ("failed".equals(status)) {
                String shortErr = error.length() > 140 ? (error.substring(0, 140) + "…") : error;
                String bodyText = shortErr.isEmpty()
                    ? (itemLine + " failed. Tap to restart or switch source.")
                    : (itemLine + " · " + shortErr);

                // Tapping notification body or "Switch Source" opens prompt inside Phi
                Intent promptIntent = new Intent(appCtx, MainActivity.class);
                promptIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                promptIntent.putExtra(EXTRA_ROUTE, "downloaded");
                promptIntent.putExtra(EXTRA_ACTION, "switch_source");
                promptIntent.putExtra(EXTRA_EVENT_JSON, evJson.toString());
                PendingIntent promptPi = PendingIntent.getActivity(
                    appCtx, notifId + 1, promptIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );

                // "Restart" broadcast restarts the job immediately in the background
                Intent restartIntent = new Intent(appCtx, DownloadActionReceiver.class);
                restartIntent.setAction(DownloadActionReceiver.ACTION_RESTART);
                restartIntent.putExtra(DownloadActionReceiver.EXTRA_JOB_ID, id);
                restartIntent.putExtra(DownloadActionReceiver.EXTRA_MEDIA_TYPE, mediaType);
                restartIntent.putExtra(DownloadActionReceiver.EXTRA_NOTIF_ID, notifId);
                PendingIntent restartPi = PendingIntent.getBroadcast(
                    appCtx, notifId + 2, restartIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );

                String switchLabel = "anime".equalsIgnoreCase(mediaType) ? "Pick Server" : "Switch Source";
                Notification.Builder nb = new Notification.Builder(appCtx, CHANNEL_ALERTS)
                    .setSmallIcon(android.R.drawable.stat_notify_error)
                    .setContentTitle("Download Failed" + (source.isEmpty() ? "" : " (" + source + ")"))
                    .setContentText(bodyText)
                    .setStyle(new Notification.BigTextStyle().bigText(bodyText))
                    .setContentIntent(promptPi)
                    .setAutoCancel(true)
                    .setPriority(Notification.PRIORITY_HIGH)
                    .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_menu_rotate, "Restart", restartPi
                    ).build())
                    .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_menu_sort_by_size, switchLabel, promptPi
                    ).build());
                nm.notify(notifId, nb.build());
            }
        } catch (Throwable ignored) {}
    }

    private static Notification buildProgressNotification(Context appCtx, Map<String, Object> snapshot) {
        int active = 0;
        int pct = 0;
        int comicActive = 0;
        String detail = "";
        if (snapshot != null) {
            Object ac = snapshot.get("activeCount");
            if (ac instanceof Number) active = ((Number) ac).intValue();
            Object pc = snapshot.get("percent");
            if (pc instanceof Number) pct = ((Number) pc).intValue();
            Object ca = snapshot.get("comicActive");
            if (ca instanceof Number) comicActive = ((Number) ca).intValue();
            detail = str(snapshot.get("detail"));
        }
        String title = active <= 1
            ? "Downloading in background"
            : ("Downloading " + active + " items (" + pct + "%)");
        String text = detail.isEmpty() ? "Phi is saving your downloads offline…" : detail;

        Intent openIntent = new Intent(appCtx, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        openIntent.putExtra(EXTRA_ROUTE, "downloaded");
        PendingIntent openPi = PendingIntent.getActivity(
            appCtx, NOTIF_PROGRESS_ID, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification.Builder nb = new Notification.Builder(appCtx, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPi)
            .setProgress(100, Math.max(0, Math.min(100, pct)), pct <= 0);

        if (comicActive > 0) {
            Intent pauseIntent = new Intent(appCtx, DownloadActionReceiver.class);
            pauseIntent.setAction(DownloadActionReceiver.ACTION_PAUSE_COMICS);
            PendingIntent pausePi = PendingIntent.getBroadcast(
                appCtx, NOTIF_PROGRESS_ID + 1, pauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            nb.addAction(new Notification.Action.Builder(
                android.R.drawable.ic_media_pause, "Pause", pausePi
            ).build());
        }
        return nb.build();
    }

    private static void updateProgressNotification(Context appCtx, Map<String, Object> snapshot) {
        if (!canPostNotifications(appCtx)) return;
        try {
            NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(NOTIF_PROGRESS_ID, buildProgressNotification(appCtx, snapshot));
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public void onCreate() {
        super.onCreate();
        ensureChannels(this);
        running = true;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_SYNC;
        Map<String, Object> snap = AniCliWebServer.getActiveDownloadSnapshot();
        int active = 0;
        Object ac = snap.get("activeCount");
        if (ac instanceof Number) active = ((Number) ac).intValue();

        Notification notif = buildProgressNotification(this, snap);
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_PROGRESS_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(NOTIF_PROGRESS_ID, notif);
            }
        } catch (Throwable ignored) {
            try { startForeground(NOTIF_PROGRESS_ID, notif); } catch (Throwable ignored2) {}
        }

        if (ACTION_STOP.equals(action) || active <= 0) {
            if (active > 0) {
                cancelPendingStop();
                acquireWakeLock();
                return START_NOT_STICKY;
            }
            // Brief grace window so transitions between chapters don't drop Wi-Fi lock or bounce service
            if (pendingStopRunnable == null) {
                pendingStopRunnable = () -> {
                    pendingStopRunnable = null;
                    Map<String, Object> cur = AniCliWebServer.getActiveDownloadSnapshot();
                    int still = 0;
                    Object sc = cur.get("activeCount");
                    if (sc instanceof Number) still = ((Number) sc).intValue();
                    if (still > 0) return;
                    releaseWakeLock();
                    running = false;
                    try { stopForeground(STOP_FOREGROUND_REMOVE); } catch (Throwable ignored) {}
                    stopSelf();
                };
                stopHandler.postDelayed(pendingStopRunnable, 3000L);
            }
            return START_NOT_STICKY;
        }

        cancelPendingStop();
        acquireWakeLock();
        return START_NOT_STICKY;
    }

    private void cancelPendingStop() {
        if (pendingStopRunnable != null) {
            stopHandler.removeCallbacks(pendingStopRunnable);
            pendingStopRunnable = null;
        }
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // Keep active background downloads alive even if the user swipes Phi from Recents
        Map<String, Object> snap = AniCliWebServer.getActiveDownloadSnapshot();
        int active = 0;
        Object ac = snap.get("activeCount");
        if (ac instanceof Number) active = ((Number) ac).intValue();
        if (active > 0) {
            acquireWakeLock();
            updateProgressNotification(this, snap);
            return;
        }
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        cancelPendingStop();
        running = false;
        releaseWakeLock();
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_PROGRESS_ID);
        } catch (Throwable ignored) {}
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void acquireWakeLock() {
        try {
            if (wakeLock == null) {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Phi:DownloadWakeLock");
                    wakeLock.setReferenceCounted(false);
                }
            }
            if (wakeLock != null && !wakeLock.isHeld()) {
                wakeLock.acquire(60L * 60L * 1000L);
            }
        } catch (Throwable ignored) {}
        try {
            if (wifiLock == null) {
                WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                if (wm != null) {
                    int mode = Build.VERSION.SDK_INT >= 29
                        ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                        : WifiManager.WIFI_MODE_FULL_HIGH_PERF;
                    wifiLock = wm.createWifiLock(mode, "Phi:DownloadWifiLock");
                    wifiLock.setReferenceCounted(false);
                }
            }
            if (wifiLock != null && !wifiLock.isHeld()) {
                wifiLock.acquire();
            }
        } catch (Throwable ignored) {}
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
        } catch (Throwable ignored) {}
        try {
            if (wifiLock != null && wifiLock.isHeld()) {
                wifiLock.release();
            }
        } catch (Throwable ignored) {}
    }

    private static int alertNotifId(String key) {
        return 7200 + Math.abs((key == null ? "" : key).hashCode() % 10000);
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }
}
