package org.telegram.messenger;

import android.app.Notification;
import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;

import com.exteragram.messenger.preferences.TgConfig;
import com.exteragram.messenger.vpn.DrawGramVpnManager;
import com.radolyn.ayugram.AyuConfig;

/**
 * Last-resort watchdog for OEMs that kill foreground services when the app is
 * removed from recents. It runs at most every 15 minutes and only starts the
 * regular foreground service when it is actually missing.
 */
public class BackgroundWatchdogJobService extends JobService {

    public static final int JOB_ID = 10103;
    private static final int WATCHDOG_NOTIFICATION_ID = 10102;

    @Override
    public boolean onStartJob(JobParameters params) {
        try {
            boolean vpnEnabled = false;
            try {
                vpnEnabled = TgConfig.getVpnEnabled();
            } catch (Throwable ignore) {
            }
            boolean keepAlive = false;
            try {
                keepAlive = AyuConfig.keepAliveService;
            } catch (Throwable ignore) {
            }
            if (!vpnEnabled && !keepAlive) {
                jobFinished(params, false);
                return false;
            }
            if (NotificationsService.isRunning()) {
                if (!vpnEnabled || DrawGramVpnManager.isRunning() || DrawGramVpnManager.isConnecting()) {
                    jobFinished(params, false);
                    return false;
                }
            }
            FileLog.d("BackgroundWatchdogJobService: restarting service vpn=" + vpnEnabled);
            startWatchdogForeground();
            Intent intent = new Intent(this, NotificationsService.class);
            intent.putExtra(NotificationsService.EXTRA_START_FOREGROUND, true);
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(intent);
            } else {
                startService(intent);
            }
        } catch (Throwable e) {
            FileLog.e("BackgroundWatchdogJobService onStartJob failed", e);
        }
        jobFinished(params, false);
        return false;
    }

    @Override
    public void onDestroy() {
        try {
            stopForeground(true);
        } catch (Throwable ignore) {
        }
        super.onDestroy();
    }

    private void startWatchdogForeground() {
        try {
            Notification notification =
                    NotificationsService.buildForegroundNotification(this, TgConfig.getVpnEnabled(), false);
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(WATCHDOG_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(WATCHDOG_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(WATCHDOG_NOTIFICATION_ID, notification);
            }
        } catch (Throwable e) {
            FileLog.e("BackgroundWatchdogJobService startForeground failed", e);
        }
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
