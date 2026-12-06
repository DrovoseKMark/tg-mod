package com.radolyn.ayugram.easy;

import org.telegram.messenger.Utilities;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public abstract class EasyWaiter {
    protected final CountDownLatch latch = new CountDownLatch(1);
    protected final int accountId;
    protected final int notificationId;

    protected EasyWaiter(int accountId, int notificationId) {
        this.accountId = accountId;
        this.notificationId = notificationId;
    }

    public boolean await() {
        return await(30);
    }

    public boolean await(int timeoutSeconds) {
        try {
            return latch.await(timeoutSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            return false;
        } finally {
            Utilities.stageQueue.postRunnable(this::cleanup);
        }
    }

    protected abstract void cleanup();
}
