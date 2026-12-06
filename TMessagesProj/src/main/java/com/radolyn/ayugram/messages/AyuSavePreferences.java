package com.radolyn.ayugram.messages;

import com.radolyn.ayugram.AyuConfig;

import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

public class AyuSavePreferences {
    private final int accountId;
    private final long userId;
    private final long dialogId;
    private final long fromId;
    private final long topicId;
    private final int messageId;
    private final int date;
    private TLRPC.Message message;

    public AyuSavePreferences(TLRPC.Message msg, int accountId, long userId, long dialogId, long topicId) {
        this.accountId = accountId;
        this.userId = userId;
        this.dialogId = dialogId;
        this.topicId = topicId;
        this.message = msg;
        this.messageId = msg != null ? msg.id : 0;
        this.date = msg != null ? msg.date : (int) (System.currentTimeMillis() / 1000L);
        this.fromId = msg != null && msg.from_id != null ? DialogObject.getPeerDialogId(msg.from_id) : dialogId;
    }

    public static AyuSavePreferences fromMessage(int accountId, TLRPC.Message msg) {
        long userId = UserConfig.getInstance(accountId).getClientUserId();
        long dialogId = msg != null ? MessageObject.getDialogId(msg) : 0;
        long topicId = msg != null ? MessageObject.getTopicId(accountId, msg, false) : 0;
        return new AyuSavePreferences(msg, accountId, userId, dialogId, topicId);
    }

    public int getAccountId() {
        return accountId;
    }

    public long getUserId() {
        return userId;
    }

    public long getDialogId() {
        return dialogId;
    }

    public long getFromId() {
        return fromId;
    }

    public long getTopicId() {
        return topicId;
    }

    public int getMessageId() {
        return messageId;
    }

    public int getDate() {
        return date;
    }

    public TLRPC.Message getMessage() {
        return message;
    }

    public void setMessage(TLRPC.Message message) {
        this.message = message;
    }

    public boolean isSaveMedia() {
        if (!AyuConfig.saveMedia) {
            return false;
        }
        if (dialogId >= 0) {
            return AyuConfig.saveMediaInPrivateChats;
        }
        TLRPC.Chat chat = MessagesController.getInstance(accountId).getChat(-dialogId);
        if (chat == null) {
            return false;
        }
        boolean isPublic = ChatObject.isPublic(chat);
        boolean isChannel = ChatObject.isChannelAndNotMegaGroup(chat);
        if (isChannel) {
            return isPublic ? AyuConfig.saveMediaInPublicChannels : AyuConfig.saveMediaInPrivateChannels;
        }
        return isPublic ? AyuConfig.saveMediaInPublicGroups : AyuConfig.saveMediaInPrivateGroups;
    }

    public boolean isBot() {
        if (dialogId <= 0) {
            return false;
        }
        TLRPC.User user = MessagesController.getInstance(accountId).getUser(dialogId);
        return user != null && user.bot;
    }
}
