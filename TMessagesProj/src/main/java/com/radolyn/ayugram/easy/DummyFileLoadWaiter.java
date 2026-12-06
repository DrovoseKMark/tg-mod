package com.radolyn.ayugram.easy;

import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;

import java.io.File;

public class DummyFileLoadWaiter extends EasyWaiter implements NotificationCenter.NotificationCenterDelegate {
    private final String expectedFilename;
    private File loadedFile;

    public DummyFileLoadWaiter(int accountId, String filename) {
        super(accountId, NotificationCenter.fileLoaded);
        this.expectedFilename = filename;
        AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter.getInstance(accountId).addObserver(this, NotificationCenter.fileLoaded);
            NotificationCenter.getInstance(accountId).addObserver(this, NotificationCenter.fileLoadFailed);
        });
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (args == null || args.length == 0 || !(args[0] instanceof String)) {
            return;
        }
        String location = (String) args[0];
        if (!TextUtils.equals(location, expectedFilename)) {
            return;
        }
        if (id == NotificationCenter.fileLoaded && args.length > 1 && args[1] instanceof File) {
            loadedFile = (File) args[1];
            latch.countDown();
        } else if (id == NotificationCenter.fileLoadFailed) {
            latch.countDown();
        }
    }

    public File getLoadedFile() {
        return loadedFile;
    }

    @Override
    protected void cleanup() {
        AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter.getInstance(accountId).removeObserver(this, NotificationCenter.fileLoaded);
            NotificationCenter.getInstance(accountId).removeObserver(this, NotificationCenter.fileLoadFailed);
        });
    }
}
