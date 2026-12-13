/*
 * SFX Ambiance — sons d'ambiance pour Android
 * Copyright (C) 2026 TheZuzul
 *
 * Ce programme est un logiciel libre : vous pouvez le redistribuer et/ou le
 * modifier selon les termes de la Licence publique générale GNU (GNU GPL),
 * publiée par la Free Software Foundation, soit la version 3 de la licence,
 * soit (à votre choix) toute version ultérieure.
 *
 * Ce programme est distribué dans l'espoir qu'il sera utile, mais SANS AUCUNE
 * GARANTIE, sans même la garantie implicite de QUALITÉ MARCHANDE ou
 * d'ADÉQUATION À UN USAGE PARTICULIER. Voir le fichier LICENSE (texte officiel
 * en anglais) ou <https://www.gnu.org/licenses/>.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package fr.prive.ambiance;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.IBinder;

/** Service de premier plan : permet aux sons de continuer écran éteint / appli en arrière-plan. */
public class PlaybackService extends Service {

    private static final String CHANNEL = "ambiance_playback";
    private static final String ACTION_STOP = "fr.prive.ambiance.STOP_ALL";
    private static final int NOTIF_ID = 1;
    private static boolean running = false;

    static void sync(Context c, int count) {
        try {
            if (count > 0) {
                Intent i = new Intent(c, PlaybackService.class);
                i.putExtra("count", count);
                if (!running) c.startForegroundService(i);
                else c.startService(i);
            } else if (running) {
                c.stopService(new Intent(c, PlaybackService.class));
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        running = true;
        int count = intent != null ? intent.getIntExtra("count", 1) : 1;
        try {
            Notification n = build(count);
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (Exception ignored) {
        }
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            AudioEngine.get(this).stopAll();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private Notification build(int count) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Lecture des sons", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, PlaybackService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("SFX Ambiance")
                .setContentText(count + (count > 1 ? " sons actifs" : " son actif"))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, R.drawable.ic_notif), "Tout arrêter", stop).build())
                .build();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // L'utilisateur a balayé l'appli : on coupe tout proprement.
        AudioEngine.get(this).stopAll();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        running = false;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
