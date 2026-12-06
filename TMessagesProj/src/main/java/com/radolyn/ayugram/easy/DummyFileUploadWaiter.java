package com.radolyn.ayugram.easy;

import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.tgnet.TLRPC;

public class DummyFileUploadWaiter extends EasyWaiter implements NotificationCenter.NotificationCenterDelegate {
    private final String expectedPath;
    private TLRPC.InputFile uploadedFile;
    private TLRPC.InputEncryptedFile uploadedEncryptedFile;

    public DummyFileUploadWaiter(int accountId, String path) {
        super(accountId, NotificationCenter.fileUploaded);
        this.expectedPath = path;
        AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter.getInstance(accountId).addObserver(this, NotificationCenter.fileUploaded);
            NotificationCenter.getInstance(accountId).addObserver(this, NotificationCenter.fileUploadFailed);
        });
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (args == null || args.length == 0 || !(args[0] instanceof String)) {
            return;
        }
        String location = (String) args[0];
        if (!TextUtils.equals(location, expectedPath)) {
            return;
        }
        if (id == NotificationCenter.fileUploaded) {
            if (args.length > 1 && args[1] instanceof TLRPC.InputFile) {
                uploadedFile = (TLRPC.InputFile) args[1];
            }
            if (args.length > 2 && args[2] instanceof TLRPC.InputEncryptedFile) {
                uploadedEncryptedFile = (TLRPC.InputEncryptedFile) args[2];
            }
            latch.countDown();
        } else if (id == NotificationCenter.fileUploadFailed) {
            latch.countDown();
        }
    }

    public TLRPC.InputFile getUploadedFile() {
        return uploadedFile;
    }

    public TLRPC.InputEncryptedFile getUploadedEncryptedFile() {
        return uploadedEncryptedFile;
    }

    @Override
    protected void cleanup() {
        AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter.getInstance(accountId).removeObserver(this, NotificationCenter.fileUploaded);
            NotificationCenter.getInstance(accountId).removeObserver(this, NotificationCenter.fileUploadFailed);
        });
    }
}
