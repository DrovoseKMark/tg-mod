package com.radolyn.ayugram;

import com.radolyn.ayugram.easy.AyuEasyUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.BulletinFactory;

import java.io.File;
import java.util.ArrayList;

public class AyuForwarder {
    public static boolean isAyuForwardNeeded(int accountId, MessageObject msg) {
        if (msg == null || msg.messageOwner == null) {
            return false;
        }
        if (msg.messageOwner.ayuDeleted || msg.messageOwner.ayuNoforwards || msg.messageOwner.noforwards) {
            return true;
        }
        long dialogId = msg.getDialogId();
        if (MessagesController.getInstance(accountId).isPeerNoForwards(dialogId)) {
            return true;
        }
        if (dialogId < 0) {
            TLRPC.Chat chat = MessagesController.getInstance(accountId).getChat(-dialogId);
            return chat != null && (chat.noforwards || chat.ayuNoforwards)
                    && (ChatObject.isChannelAndNotMegaGroup(chat) || chat.megagroup || chat.gigagroup || chat.noforwards);
        }
        return false;
    }

    public static boolean isFullAyuForwardsNeeded(int accountId, ArrayList<MessageObject> messages) {
        if (messages == null || messages.isEmpty()) {
            return false;
        }
        for (MessageObject msg : messages) {
            if (isAyuForwardNeeded(accountId, msg)) {
                return true;
            }
        }
        return false;
    }

    public static void forwardMessages(
            int accountId,
            ArrayList<MessageObject> messages,
            long toDialogId,
            MessageObject replyToTopMsg,
            int scheduleDate
    ) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            int sent = 0;
            for (MessageObject msg : messages) {
                if (msg == null || msg.messageOwner == null) {
                    continue;
                }
                try {
                    if (!isAyuForwardNeeded(accountId, msg)) {
                        ArrayList<MessageObject> single = new ArrayList<>();
                        single.add(msg);
                        AndroidUtilities.runOnUIThread(() ->
                                AyuEasyUtils.forwardMessages(accountId, single, toDialogId, true, false, true, scheduleDate)
                        );
                    } else {
                        File downloaded = null;
                        if (AyuUtils.isMediaDownloadable(msg, true)) {
                            downloaded = AyuEasyUtils.loadFile(accountId, msg);
                        }
                        final File mediaFile = downloaded;
                        AndroidUtilities.runOnUIThread(() ->
                                AyuEasyUtils.sendMessage(accountId, toDialogId, msg, mediaFile, null, replyToTopMsg, scheduleDate)
                        );
                    }
                    sent++;
                    if (messages.size() > 1) {
                        Thread.sleep(150);
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
            if (sent > 0) {
                AndroidUtilities.runOnUIThread(() ->
                        BulletinFactory.global()
                                .createSimpleBulletin(
                                        R.raw.forward,
                                        LocaleController.getString(R.string.ForwardsRestrictedInfoDeleted)
                                )
                                .show()
                );
            }
        });
    }
}
