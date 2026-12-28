package app.psi.reader;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/**
 * Handles inline action buttons (Restart, Pause) from Phi download notifications.
 */
public final class DownloadActionReceiver extends BroadcastReceiver {
    public static final String ACTION_RESTART = "app.psi.reader.DL_ACTION_RESTART";
    public static final String ACTION_PAUSE_COMICS = "app.psi.reader.DL_ACTION_PAUSE_COMICS";

    public static final String EXTRA_JOB_ID = "phi_dl_job_id";
    public static final String EXTRA_MEDIA_TYPE = "phi_dl_media_type";
    public static final String EXTRA_NOTIF_ID = "phi_dl_notif_id";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String action = intent.getAction();
        final Context appCtx = context.getApplicationContext();

        if (ACTION_RESTART.equals(action)) {
            final String id = intent.getStringExtra(EXTRA_JOB_ID);
            final String mediaType = intent.getStringExtra(EXTRA_MEDIA_TYPE);
            final int notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1);
            if (notifId > 0) {
                try {
                    NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
                    if (nm != null) nm.cancel(notifId);
                } catch (Throwable ignored) {}
            }
            new Thread(() -> {
                try {
                    AniCliWebServer.restartDownloadByType(mediaType, id);
                } catch (Throwable err) {
                    String msg = err.getMessage() != null ? err.getMessage() : "Could not restart download";
                    try {
                        new android.os.Handler(android.os.Looper.getMainLooper()).post(
                            () -> Toast.makeText(appCtx, msg, Toast.LENGTH_LONG).show()
                        );
                    } catch (Throwable ignored) {}
                }
            }, "phi-dl-action-restart").start();
        } else if (ACTION_PAUSE_COMICS.equals(action)) {
            new Thread(() -> {
                try {
                    AniCliWebServer.pauseComicQueue();
                } catch (Throwable ignored) {}
            }, "phi-dl-action-pause").start();
        }
    }
}
