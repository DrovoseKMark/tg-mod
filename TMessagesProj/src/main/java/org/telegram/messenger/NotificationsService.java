/*
 * This is the source code of Telegram for Android v. 1.3.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.messenger;

import android.app.AlarmManager;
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
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.format.DateFormat;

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
    private static final String KEEP_ALIVE_SILENT_CHANNEL_ID = "drawgram_background_service_silent";

    private static volatile boolean running;
    private static volatile boolean foregroundStarted;
    private static volatile boolean heartbeatScheduled;
    private static volatile int lastConnectionState = -1;
    private static volatile String lastEvent = "";

    /*
     * Diagnostics: the persistent notification is refreshed every 30 seconds
     * with the current time, the MTProto connection state and the last
     * background event (task swipe, FCM push, incoming call update). This
     * makes it possible to see on the phone whether the service survived the
     * swipe and whether call pushes reach the app.
     */
    private static final long HEARTBEAT_INTERVAL_FAST_MS = 60 * 1000L;
    private static final long HEARTBEAT_INTERVAL_ECO_MS = 15 * 60 * 1000L;
    private static final Handler heartbeatHandler = new Handler(Looper.getMainLooper());

    private static int getVpnNotificationMode() {
        try {
            return TgConfig.getVpnNotificationMode();
        } catch (Throwable ignore) {
            return 0;
        }
    }

    private static long getCurrentHeartbeatIntervalMs() {
        int mode = getVpnNotificationMode();
        if (mode == 1) {
            return HEARTBEAT_INTERVAL_FAST_MS;
        } else if (mode == 2) {
            return HEARTBEAT_INTERVAL_ECO_MS;
        }
        return 0L;
    }

    private static final Runnable heartbeatRunnable = new Runnable() {
        @Override
        public void run() {
            long interval = getCurrentHeartbeatIntervalMs();
            if (!running || !foregroundStarted || !isVpnEnabled() || interval <= 0L) {
                heartbeatScheduled = false;
                return;
            }
            enableBackgroundConnectionAllAccounts();
            refreshForegroundNotification();
            heartbeatHandler.postDelayed(this, interval);
        }
    };

    public static boolean isRunning() {
        return running;
    }

    public static void noteDiagnosticEvent(String label) {
        if (label == null) {
            return;
        }
        try {
            String time = String.valueOf(DateFormat.format("HH:mm:ss", System.currentTimeMillis()));
            lastEvent = label + " " + time;
            if (running && foregroundStarted) {
                heartbeatHandler.post(NotificationsService::refreshForegroundNotification);
            }
        } catch (Throwable ignore) {
        }
    }

    private static void scheduleHeartbeat() {
        try {
            long interval = getCurrentHeartbeatIntervalMs();
            heartbeatHandler.removeCallbacks(heartbeatRunnable);
            if (interval <= 0L) {
                heartbeatScheduled = false;
                return;
            }
            heartbeatScheduled = true;
            heartbeatHandler.postDelayed(heartbeatRunnable, interval);
        } catch (Throwable ignore) {
        }
    }

    private static void updateConnectionDiagnostics() {
        try {
            int state = -1;
            int selected = UserConfig.selectedAccount;
            if (selected >= 0 && selected < UserConfig.MAX_ACCOUNT_COUNT
                    && UserConfig.getInstance(selected).isClientActivated()) {
                state = ConnectionsManager.getInstance(selected).getConnectionState();
            } else {
                for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                    if (UserConfig.getInstance(a).isClientActivated()) {
                        state = ConnectionsManager.getInstance(a).getConnectionState();
                        break;
                    }
                }
            }
            lastConnectionState = state;
        } catch (Throwable ignore) {
        }
    }

    private static String connectionStateLabel(int state) {
        switch (state) {
            case ConnectionsManager.ConnectionStateConnected:
            case ConnectionsManager.ConnectionStateUpdating:
                return "ok";
            case ConnectionsManager.ConnectionStateConnecting:
                return "connecting";
            case ConnectionsManager.ConnectionStateWaitingForNetwork:
                return "no-net";
            case ConnectionsManager.ConnectionStateConnectingToProxy:
                return "proxy";
            default:
                return "?";
        }
    }

    private static String buildDiagnosticText(boolean vpnEnabled) {
        StringBuilder sb = new StringBuilder();
        sb.append(DateFormat.format("HH:mm:ss", System.currentTimeMillis()));
        if (vpnEnabled) {
            sb.append(" · net:").append(connectionStateLabel(lastConnectionState));
        }
        if (lastEvent.length() > 0) {
            sb.append(" · ").append(lastEvent);
        }
        return sb.toString();
    }

    private static void refreshForegroundNotification() {
        Context context = ApplicationLoader.applicationContext;
        if (context == null || !running || !foregroundStarted) {
            return;
        }
        try {
            updateConnectionDiagnostics();
            Notification notification = buildForegroundNotification(context, isVpnEnabled(), false);
            NotificationManager notificationManager =
                    (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (notificationManager != null) {
                notificationManager.notify(KEEP_ALIVE_NOTIFICATION_ID, notification);
            }
        } catch (Throwable e) {
            FileLog.e("NotificationsService heartbeat update failed", e);
        }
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

    private static final int QUIET_HOURS_ALARM_REQUEST_CODE = 10102;

    public static void reconcileServiceState(Context context) {
        if (context == null) {
            return;
        }
        try {
            scheduleQuietHoursAlarm(context);
            Intent intent = new Intent(context, NotificationsService.class);
            boolean quiet = TgConfig.isInQuietHoursNow();
            boolean vpnEnabled = isVpnEnabled();
            boolean keepAlive = isKeepAliveEnabled();
            boolean vpnOnly = TgConfig.getVpnOnlyKeepAlive();
            boolean wantFg = !quiet && (vpnOnly ? vpnEnabled : (vpnEnabled || keepAlive));
            intent.putExtra(EXTRA_START_FOREGROUND, wantFg);
            if (wantFg && Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Throwable e) {
            FileLog.e("NotificationsService reconcile failed", e);
        }
    }

    private static void scheduleQuietHoursAlarm(Context context) {
        if (context == null) {
            return;
        }
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent alarmIntent = new Intent(context, NotificationsService.class);
            boolean currentlyQuiet = TgConfig.isInQuietHoursNow();
            boolean wakeFg = currentlyQuiet && (TgConfig.getVpnOnlyKeepAlive() ? isVpnEnabled() : (isVpnEnabled() || isKeepAliveEnabled()));
            alarmIntent.putExtra(EXTRA_START_FOREGROUND, wakeFg);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            PendingIntent pi = (wakeFg && Build.VERSION.SDK_INT >= 26)
                    ? PendingIntent.getForegroundService(context, QUIET_HOURS_ALARM_REQUEST_CODE, alarmIntent, flags)
                    : PendingIntent.getService(context, QUIET_HOURS_ALARM_REQUEST_CODE, alarmIntent, flags);
            am.cancel(pi);
            if (!TgConfig.getQuietHoursEnabled()) {
                return;
            }
            long triggerAt = TgConfig.getNextQuietHoursBoundaryMs();
            if (Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            }
        } catch (Throwable e) {
            FileLog.e("NotificationsService quiet hours alarm failed", e);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        boolean vpnEnabled = isVpnEnabled();
        boolean keepAlive = isKeepAliveEnabled();
        boolean vpnOnly = TgConfig.getVpnOnlyKeepAlive();
        boolean quietHours = TgConfig.isInQuietHoursNow();
        boolean foregroundWanted = !quietHours && (vpnOnly ? vpnEnabled : (vpnEnabled || keepAlive));

        scheduleQuietHoursAlarm(this);

        if (quietHours) {
            if (intent != null && intent.getBooleanExtra(EXTRA_START_FOREGROUND, false) && Build.VERSION.SDK_INT >= 26) {
                startKeepAliveForeground(false, true);
            }
            foregroundStarted = false;
            heartbeatScheduled = false;
            heartbeatHandler.removeCallbacks(heartbeatRunnable);
            try {
                DrawGramVpnManager.stopAsync(null);
            } catch (Throwable ignore) {
            }
            try {
                stopForeground(true);
            } catch (Throwable ignore) {
            }
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        // A sticky restart delivers a null intent. In that case the service
        // has to be restored as a foreground service whenever the user still
        // wants it; an explicit startService() for the push-only mode carries
        // EXTRA_START_FOREGROUND=false and must not show a notification.
        boolean mustBeForeground = intent != null
                ? intent.getBooleanExtra(EXTRA_START_FOREGROUND, foregroundWanted)
                : foregroundWanted;

        FileLog.d("NotificationsService: start vpn=" + vpnEnabled
                + " keepAlive=" + keepAlive + " foreground=" + mustBeForeground);

        // Store the preference before postInitApplication(): the native
        // MTProto client reads it while it is being initialized. Always keep
        // push connection on so incoming calls arrive even without VPN.
        ensurePushConnectionPreference();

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

        try {
            enableBackgroundConnection();
        } catch (Throwable e) {
            FileLog.e("NotificationsService background connection failed", e);
        }

        if (vpnEnabled) {
            try {
                DrawGramVpnManager.startOnLaunchIfEnabled();
            } catch (Throwable e) {
                FileLog.e("NotificationsService VPN restart failed", e);
            }
        }

        if (mustBeForeground) {
            // Refresh the notification with the real VPN status.
            updateConnectionDiagnostics();
            startKeepAliveForeground(vpnEnabled, false);
            if (vpnEnabled) {
                scheduleHeartbeat();
            } else {
                heartbeatScheduled = false;
                heartbeatHandler.removeCallbacks(heartbeatRunnable);
            }
        } else {
            foregroundStarted = false;
            heartbeatScheduled = false;
            heartbeatHandler.removeCallbacks(heartbeatRunnable);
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
            foregroundStarted = true;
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
        String content;
        if (vpnEnabled) {
            title = "DrawGram VPN";
            String status = null;
            if (!initial) {
                try {
                    status = DrawGramVpnManager.getStatusSummary();
                } catch (Throwable ignore) {
                }
            }
            content = status != null && status.length() > 0
                    ? status
                    : context.getString(R.string.KeepAliveServiceInfo);
        } else {
            title = context.getString(R.string.KeepAliveServiceTitle);
            content = context.getString(R.string.KeepAliveServiceInfo);
        }
        String fullText = content;
        try {
            fullText = content + " · " + buildDiagnosticText(vpnEnabled);
        } catch (Throwable ignore) {
        }

        boolean silentMode = getVpnNotificationMode() == 0;
        if (silentMode) {
            return new NotificationCompat.Builder(context, KEEP_ALIVE_SILENT_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ayu_ghost)
                    .setContentTitle(vpnEnabled ? "DrawGram VPN" : title)
                    .setContentText(vpnEnabled ? "Активен" : content)
                    .setContentIntent(pendingIntent)
                    .setOngoing(true)
                    .setSilent(true)
                    .setShowWhen(false)
                    .setOnlyAlertOnce(true)
                    .setPriority(NotificationCompat.PRIORITY_MIN)
                    .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                    .setCategory(NotificationCompat.CATEGORY_SERVICE)
                    .build();
        }
        return new NotificationCompat.Builder(context, KEEP_ALIVE_CHANNEL_ID)
                .setSmallIcon(R.drawable.ayu_ghost)
                .setContentTitle(title)
                .setContentText(fullText)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(fullText))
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

            NotificationChannel silentChannel = new NotificationChannel(
                    KEEP_ALIVE_SILENT_CHANNEL_ID,
                    "DrawGram VPN (тихий)",
                    NotificationManager.IMPORTANCE_MIN);
            silentChannel.setShowBadge(false);
            silentChannel.setSound(null, null);
            silentChannel.enableVibration(false);
            silentChannel.enableLights(false);
            silentChannel.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
            notificationManager.createNotificationChannel(silentChannel);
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
        enableBackgroundConnectionAllAccounts();
    }

    private static void enableBackgroundConnectionAllAccounts() {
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
        noteDiagnosticEvent("swipe");
        if (TgConfig.isInQuietHoursNow() || (TgConfig.getVpnOnlyKeepAlive() && !isVpnEnabled()) || (!isVpnEnabled() && !isKeepAliveEnabled())) {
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
        foregroundStarted = false;
        heartbeatScheduled = false;
        try {
            heartbeatHandler.removeCallbacks(heartbeatRunnable);
        } catch (Throwable ignore) {
        }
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
