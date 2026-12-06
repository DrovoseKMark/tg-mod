package com.radolyn.ayugram.easy;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;

public class DummyMessageWaiter extends EasyWaiter implements NotificationCenter.NotificationCenterDelegate {
    private final long randomId;
    private MessageObject sentMessage;

    public DummyMessageWaiter(int accountId, long randomId) {
        super(accountId, NotificationCenter.messageReceivedByServer);
        this.randomId = randomId;
        AndroidUtilities.runOnUIThread(() ->
                NotificationCenter.getInstance(accountId).addObserver(this, NotificationCenter.messageReceivedByServer)
        );
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id != NotificationCenter.messageReceivedByServer || args == null || args.length < 3) {
            return;
        }
        if (args[0] instanceof Integer && args[2] instanceof MessageObject) {
            MessageObject msgObj = (MessageObject) args[2];
            if (msgObj.messageOwner != null && msgObj.messageOwner.random_id == randomId) {
                sentMessage = msgObj;
                latch.countDown();
            }
        }
    }

    public MessageObject getSentMessage() {
        return sentMessage;
    }

    @Override
    protected void cleanup() {
        AndroidUtilities.runOnUIThread(() ->
                NotificationCenter.getInstance(accountId).removeObserver(this, NotificationCenter.messageReceivedByServer)
        );
    }
}
