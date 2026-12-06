package com.radolyn.ayugram.utils;

import com.radolyn.ayugram.AyuConfig;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.tl.TL_account;

public class AyuGhostUtils {
    public static int getScheduleTime() {
        return 12;
    }

    public static int getScheduleTime(int currentTime) {
        return currentTime + getScheduleTime();
    }

    public static void performOffline(int accountId) {
        if (!AyuConfig.sendOfflinePacketAfterOnline) {
            return;
        }
        TL_account.updateStatus req = new TL_account.updateStatus();
        req.offline = true;
        ConnectionsManager.getInstance(accountId).sendRequest(req, (response, error) -> {
        });
    }
}
