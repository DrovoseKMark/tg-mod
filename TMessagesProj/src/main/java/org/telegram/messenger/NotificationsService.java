/*
 * This is the source code of Telegram for Android v. 1.3.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.messenger;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;

import com.exteragram.messenger.preferences.TgConfig;
import com.exteragram.messenger.vpn.DrawGramVpnManager;
import com.radolyn.ayugram.AyuConfig;

import org.telegram.ui.LaunchActivity;

public class NotificationsService extends Service {

    private static final int KEEP_ALIVE_NOTIFICATION_ID = 10101;

    @Override
    public void onCreate() {
        super.onCreate();
        ApplicationLoader.postInitApplication();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        boolean vpnEnabled = false;
        try {
            vpnEnabled = TgConfig.getVpnEnabled();
        } catch (Throwable ignore) {
        }

        boolean foregroundWanted = AyuConfig.keepAliveService || vpnEnabled;
        if (foregroundWanted) {
            startKeepAliveForeground(vpnEnabled);
        } else {
            try {
                stopForeground(true);
            } catch (Throwable ignore) {
            }
        }

        if (vpnEnabled) {
            try {
                DrawGramVpnManager.startOnLaunchIfEnabled();
            } catch (Throwable e) {
                FileLog.e("NotificationsService VPN restart failed", e);
            }
        }
        return START_STICKY;
    }

    private void startKeepAliveForeground(boolean vpnEnabled) {
        try {
            NotificationsController.checkOtherNotificationsChannel();
            Intent launchIntent = new Intent(this, LaunchActivity.class);
            launchIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, launchIntent, pendingFlags);

            String title;
            String text;
            if (vpnEnabled) {
                title = "DrawGram VPN";
                String status = "Соединение активно";
                try {
                    status = DrawGramVpnManager.getStatusSummary();
                } catch (Throwable ignore) {
                }
                text = status + " · работает в фоне";
            } else {
                title = LocaleController.getString(R.string.KeepAliveServiceTitle);
                text = LocaleController.getString(R.string.KeepAliveServiceInfo);
            }

            Notification notification = new NotificationCompat.Builder(this, NotificationsController.OTHER_NOTIFICATIONS_CHANNEL)
                    .setSmallIcon(R.drawable.ayu_ghost)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setContentIntent(pendingIntent)
                    .setOngoing(true)
                    .setShowWhen(false)
                    .setOnlyAlertOnce(true)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setCategory(NotificationCompat.CATEGORY_SERVICE)
                    .build();

            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(KEEP_ALIVE_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(KEEP_ALIVE_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(KEEP_ALIVE_NOTIFICATION_ID, notification);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    public void onDestroy() {
        super.onDestroy();
        SharedPreferences preferences = MessagesController.getGlobalNotificationsSettings();
        if (preferences.getBoolean("pushService", true)) {
            Intent intent = new Intent("org.telegram.start");
            intent.setPackage(getPackageName());
            sendBroadcast(intent);
        }
    }
}
