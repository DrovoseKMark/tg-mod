/*
 * This is the source code of Telegram for Android v. 1.3.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.messenger;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;

import com.exteragram.messenger.preferences.TgConfig;
import com.exteragram.messenger.vpn.DrawGramVpnManager;
import com.radolyn.ayugram.AyuConfig;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.ui.LaunchActivity;

public class NotificationsService extends Service {

    public static final String EXTRA_START_FOREGROUND = "drawgram_start_foreground";

    private static final int KEEP_ALIVE_NOTIFICATION_ID = 10101;
    private static final String KEEP_ALIVE_CHANNEL_ID = "drawgram_background_service";

    private static volatile boolean running;

    public static boolean isRunning() {
        return running;
    }

    private static boolean isVpnEnabled() {
        try {
            return TgConfig.getVpnEnabled();
        } catch (Throwable ignore) {
            return false;
        }
    }

    private static boolean isKeepAliveEnabled() {
        try {
            return AyuConfig.keepAliveService;
        } catch (Throwable ignore) {
            return false;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        /*
         * Do not call ApplicationLoader.postInitApplication() here.
         * Android gives a service started with startForegroundService() only
         * five seconds to call startForeground(). Telegram initialization
         * (native libraries, accounts, network) can easily take longer on a
         * cold start, which used to kill the service right after the app was
         * swiped away from recents.
         */
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        boolean vpnEnabled = isVpnEnabled();
        boolean keepAlive = isKeepAliveEnabled();
        boolean foregroundWanted = vpnEnabled || keepAlive;

        // A sticky restart delivers a null intent. In that case the service
        // has to be restored as a foreground service whenever the user still
        // wants it; an explicit startService() for the push-only mode carries
        // EXTRA_START_FOREGROUND=false and must not show a notification.
        boolean mustBeForeground = intent != null
                ? intent.getBooleanExtra(EXTRA_START_FOREGROUND, foregroundWanted)
                : foregroundWanted;

        FileLog.d("NotificationsService: start vpn=" + vpnEnabled
                + " keepAlive=" + keepAlive + " foreground=" + mustBeForeground);

        if (vpnEnabled) {
            // Store the preference before postInitApplication(): the native
            // MTProto client reads it while it is being initialized.
            ensurePushConnectionPreference();
        }

        // Satisfy the five-second foreground-service deadline before doing
        // any heavy initialization.
        if (mustBeForeground) {
            startKeepAliveForeground(vpnEnabled, true);
        }

        try {
            ApplicationLoader.postInitApplication();
        } catch (Throwable e) {
            FileLog.e("NotificationsService postInitApplication failed", e);
        }

        if (vpnEnabled) {
            try {
                enableBackgroundConnection();
            } catch (Throwable e) {
                FileLog.e("NotificationsService background connection failed", e);
            }
            try {
                DrawGramVpnManager.startOnLaunchIfEnabled();
            } catch (Throwable e) {
                FileLog.e("NotificationsService VPN restart failed", e);
            }
        }

        if (mustBeForeground) {
            // Refresh the notification with the real VPN status.
            startKeepAliveForeground(vpnEnabled, false);
        } else {
            try {
                stopForeground(true);
            } catch (Throwable ignore) {
            }
        }

        return START_STICKY;
    }

    private void startKeepAliveForeground(boolean vpnEnabled, boolean initial) {
        try {
            Notification notification = buildForegroundNotification(this, vpnEnabled, initial);
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(KEEP_ALIVE_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(KEEP_ALIVE_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(KEEP_ALIVE_NOTIFICATION_ID, notification);
            }
        } catch (Throwable e) {
            FileLog.e("NotificationsService startForeground failed", e);
        }
    }

    public static Notification buildForegroundNotification(Context context, boolean vpnEnabled, boolean initial) {
        ensureForegroundChannel(context);

        Intent launchIntent = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (launchIntent == null) {
            launchIntent = new Intent(context, LaunchActivity.class);
        }
        launchIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title;
        String text;
        if (vpnEnabled) {
            title = "DrawGram VPN";
            String status = null;
            if (!initial) {
                try {
                    status = DrawGramVpnManager.getStatusSummary();
                } catch (Throwable ignore) {
                }
            }
            text = status != null && status.length() > 0
                    ? status
                    : context.getString(R.string.KeepAliveServiceInfo);
        } else {
            title = context.getString(R.string.KeepAliveServiceTitle);
            text = context.getString(R.string.KeepAliveServiceInfo);
        }

        return new NotificationCompat.Builder(context, KEEP_ALIVE_CHANNEL_ID)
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
    }

    private static void ensureForegroundChannel(Context context) {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        try {
            NotificationManager notificationManager =
                    (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (notificationManager == null) {
                return;
            }
            NotificationChannel channel = new NotificationChannel(
                    KEEP_ALIVE_CHANNEL_ID,
                    context.getString(R.string.KeepAliveServiceTitle),
                    NotificationManager.IMPORTANCE_LOW);
            channel.setShowBadge(false);
            notificationManager.createNotificationChannel(channel);
        } catch (Throwable e) {
            FileLog.e("NotificationsService channel creation failed", e);
        }
    }

    private void ensurePushConnectionPreference() {
        try {
            SharedPreferences preferences = MessagesController.getGlobalNotificationsSettings();
            if (!preferences.getBoolean("pushConnection", false)) {
                preferences.edit().putBoolean("pushConnection", true).apply();
            }
        } catch (Throwable e) {
            FileLog.e("NotificationsService push connection preference failed", e);
        }
    }

    private void enableBackgroundConnection() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            try {
                if (UserConfig.getInstance(a).isClientActivated()) {
                    ConnectionsManager.getInstance(a).setPushConnectionEnabled(true);
                }
            } catch (Throwable e) {
                FileLog.e("NotificationsService push connection failed for account " + a, e);
            }
        }
    }

    private void sendRestartBroadcast() {
        try {
            Intent intent = new Intent("org.telegram.start");
            intent.setPackage(getPackageName());
            sendBroadcast(intent);
        } catch (Throwable e) {
            FileLog.e("NotificationsService restart broadcast failed", e);
        }
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        if (!isVpnEnabled() && !isKeepAliveEnabled()) {
            return;
        }
        FileLog.d("NotificationsService: task removed, requesting restart");
        try {
            Intent restartIntent = new Intent(getApplicationContext(), NotificationsService.class);
            restartIntent.putExtra(EXTRA_START_FOREGROUND, true);
            if (Build.VERSION.SDK_INT >= 26) {
                getApplicationContext().startForegroundService(restartIntent);
            } else {
                getApplicationContext().startService(restartIntent);
            }
        } catch (Throwable e) {
            FileLog.e("NotificationsService onTaskRemoved failed", e);
        }
        sendRestartBroadcast();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        running = false;
        super.onDestroy();
        boolean vpnEnabled = isVpnEnabled();
        boolean keepAlive = isKeepAliveEnabled();
        boolean pushService = true;
        try {
            pushService = MessagesController.getGlobalNotificationsSettings().getBoolean("pushService", true);
        } catch (Throwable ignore) {
        }
        if (vpnEnabled || keepAlive || pushService) {
            sendRestartBroadcast();
        }
    }
}
