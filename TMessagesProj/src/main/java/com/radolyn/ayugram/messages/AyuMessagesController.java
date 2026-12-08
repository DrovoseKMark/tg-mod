package com.radolyn.ayugram.messages;

import android.text.TextUtils;

import com.exteragram.messenger.preferences.TgConfig;
import com.radolyn.ayugram.AyuConfig;
import com.radolyn.ayugram.AyuConstants;
import com.radolyn.ayugram.AyuUtils;
import com.radolyn.ayugram.database.AyuData;
import com.radolyn.ayugram.database.entities.AyuMessageBase;
import com.radolyn.ayugram.database.entities.DeletedMessage;
import com.radolyn.ayugram.database.entities.DeletedMessageFull;
import com.radolyn.ayugram.database.entities.DeletedMessageReaction;
import com.radolyn.ayugram.database.entities.EditedMessage;
import com.radolyn.ayugram.easy.AyuEasyUtils;
import com.radolyn.ayugram.proprietary.AyuMessageUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.BulletinFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class AyuMessagesController {
    private static volatile AyuMessagesController instance;

    private AyuMessagesController() {
    }

    public void deleteDeletedMessages(int accountId, long dialogId, List<Integer> messageIds) {
        if (messageIds == null || messageIds.isEmpty()) {
            return;
        }
        long userId = UserConfig.getInstance(accountId).getClientUserId();
        ArrayList<Integer> idsCopy = new ArrayList<>(messageIds);
        Utilities.globalQueue.postRunnable(() -> {
            try {
                for (Integer id : idsCopy) {
                    if (id != null && id > 0) {
                        if (dialogId != 0) {
                            AyuData.getDeletedMessageDao().delete(userId, dialogId, id);
                        } else {
                            AyuData.getDeletedMessageDao().deleteByMessageId(userId, id);
                        }
                    }
                }
            } catch (Throwable e) {
                FileLog.e("AyuMessagesController deleteDeletedMessages failed", e);
            }
        });
    }

    public static AyuMessagesController getInstance() {
        if (instance == null) {
            synchronized (AyuMessagesController.class) {
                if (instance == null) {
                    instance = new AyuMessagesController();
                }
            }
        }
        return instance;
    }

    public void onMessageDeleted(AyuSavePreferences prefs) {
        if (prefs == null || prefs.getMessage() == null || !AyuConfig.saveDeletedMessages) {
            return;
        }
        if (prefs.getDialogId() == prefs.getUserId()) {
            return;
        }
        if (TgConfig.isPeerMuted(prefs.getDialogId())) {
            return;
        }
        if (prefs.isBot() && !AyuConfig.isSaveDeletedMessageForBots()) {
            return;
        }
        TLRPC.Message msg = prefs.getMessage();
        if (msg.id <= 0 || msg instanceof TLRPC.TL_messageService) {
            return;
        }

        Utilities.globalQueue.postRunnable(() -> {
            try {
                if (AyuData.getDeletedMessageDao().existsAnyTopic(prefs.getUserId(), prefs.getDialogId(), prefs.getMessageId())) {
                    return;
                }

                DeletedMessage entity = new DeletedMessage();
                entity.entityCreateDate = (int) (System.currentTimeMillis() / 1000L);
                AyuMessageUtils.map(prefs, entity);
                if (prefs.isSaveMedia()) {
                    copyMediaInternal(msg, entity, prefs.getAccountId());
                }

                long deletedId = AyuData.getDeletedMessageDao().insert(entity);
                if (msg.reactions != null && msg.reactions.results != null) {
                    for (TLRPC.ReactionCount count : msg.reactions.results) {
                        if (count == null || count.reaction == null) {
                            continue;
                        }
                        DeletedMessageReaction reaction = new DeletedMessageReaction();
                        reaction.deletedMessageId = deletedId;
                        reaction.count = count.count;
                        reaction.selfSelected = count.chosen;
                        if (count.reaction instanceof TLRPC.TL_reactionEmoji) {
                            reaction.isCustom = false;
                            reaction.emoticon = ((TLRPC.TL_reactionEmoji) count.reaction).emoticon;
                        } else if (count.reaction instanceof TLRPC.TL_reactionCustomEmoji) {
                            reaction.isCustom = true;
                            reaction.documentId = ((TLRPC.TL_reactionCustomEmoji) count.reaction).document_id;
                        } else {
                            continue;
                        }
                        AyuData.getDeletedMessageDao().insertReaction(reaction);
                    }
                }

                AndroidUtilities.runOnUIThread(() ->
                        NotificationCenter.getInstance(prefs.getAccountId())
                                .postNotificationName(AyuConstants.MESSAGES_DELETED_NOTIFICATION, prefs.getDialogId(), prefs.getMessageId())
                );
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    public void onMessageEdited(AyuSavePreferences prefs, TLRPC.Message newMessage, boolean force) {
        if (prefs == null || prefs.getMessage() == null || !AyuConfig.saveMessagesHistory) {
            return;
        }
        if (prefs.isBot() && !AyuConfig.isSaveDeletedMessageForBots()) {
            return;
        }
        TLRPC.Message oldMsg = prefs.getMessage();
        if (oldMsg.id <= 0 || oldMsg instanceof TLRPC.TL_messageService) {
            return;
        }

        boolean textChanged = newMessage == null || !TextUtils.equals(oldMsg.message, newMessage.message);
        boolean mediaChanged = newMessage == null || hasMediaChanged(oldMsg, newMessage);
        if (!force && !textChanged && !mediaChanged) {
            return;
        }

        Utilities.globalQueue.postRunnable(() -> {
            try {
                EditedMessage last = AyuData.getEditedMessageDao().getLastRevision(
                        prefs.getUserId(), prefs.getDialogId(), prefs.getMessageId()
                );
                if (last != null && TextUtils.equals(last.text, oldMsg.message) && last.editDate == oldMsg.edit_date) {
                    return;
                }

                EditedMessage entity = new EditedMessage();
                entity.entityCreateDate = (int) (System.currentTimeMillis() / 1000L);
                AyuMessageUtils.map(prefs, entity);
                if (prefs.isSaveMedia() && TextUtils.isEmpty(entity.mediaPath)) {
                    copyMediaInternal(oldMsg, entity, prefs.getAccountId());
                }
                AyuData.getEditedMessageDao().insert(entity);

                AndroidUtilities.runOnUIThread(() ->
                        NotificationCenter.getInstance(prefs.getAccountId())
                                .postNotificationName(AyuConstants.MESSAGE_EDITED_NOTIFICATION, prefs.getDialogId(), prefs.getMessageId())
                );
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    private static boolean hasMediaChanged(TLRPC.Message oldMsg, TLRPC.Message newMsg) {
        String oldName = FileLoader.getMessageFileName(oldMsg);
        String newName = FileLoader.getMessageFileName(newMsg);
        return !TextUtils.equals(oldName, newName);
    }

    private void copyMediaInternal(TLRPC.Message msg, AyuMessageBase target, int accountId) {
        try {
            File src = FileLoader.getInstance(accountId).getPathToMessage(msg);
            if ((src == null || !src.exists()) && !TextUtils.isEmpty(msg.attachPath)) {
                File attach = new File(msg.attachPath);
                if (attach.exists()) {
                    src = attach;
                }
            }
            if (src == null || !src.exists()) {
                MessageObject tmp = new MessageObject(accountId, msg, false, false);
                if (AyuUtils.isMediaDownloadable(tmp, false)) {
                    src = AyuEasyUtils.loadFile(accountId, tmp);
                }
            }
            if (src == null || !src.exists() || src.length() <= 0) {
                return;
            }
            File dst = new File(
                    AyuUtils.getAttachmentsDirectory(),
                    msg.id + "_" + AyuUtils.generateRandomString(6) + AyuUtils.getExtension(src.getName())
            );
            if (AyuUtils.copyFile(src, dst)) {
                target.mediaPath = dst.getAbsolutePath();
                if (AyuConfig.saveMediaNotification && msg.media != null && msg.ttl_period > 0) {
                    AndroidUtilities.runOnUIThread(() ->
                            BulletinFactory.global()
                                    .createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.SecretMediaSaved))
                                    .show()
                    );
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public List<DeletedMessageFull> getMessages(int accountId, long dialogId, long topicId, int startId, int endId, int limit) {
        long userId = UserConfig.getInstance(accountId).getClientUserId();
        if (topicId > 0) {
            return AyuData.getDeletedMessageDao().getMessages(userId, dialogId, topicId, startId, endId, limit);
        }
        return AyuData.getDeletedMessageDao().getMessagesAllTopics(userId, dialogId, startId, endId, limit);
    }

    public List<DeletedMessageFull> getMessagesGrouped(int accountId, long dialogId, long groupedId) {
        long userId = UserConfig.getInstance(accountId).getClientUserId();
        return AyuData.getDeletedMessageDao().getMessagesGrouped(userId, dialogId, groupedId);
    }

    public DeletedMessageFull getMessage(int accountId, long dialogId, int messageId) {
        long userId = UserConfig.getInstance(accountId).getClientUserId();
        return AyuData.getDeletedMessageDao().getMessage(userId, dialogId, messageId);
    }

    public boolean hasDeletedMessages(int accountId, long dialogId) {
        if (!AyuConfig.saveDeletedMessages || TgConfig.isPeerMuted(dialogId)) {
            return false;
        }
        long userId = UserConfig.getInstance(accountId).getClientUserId();
        return AyuData.getDeletedMessageDao().hasMessagesForDialog(userId, dialogId);
    }

    public TLRPC.TL_message getLastDeletedMessage(int accountId, long dialogId) {
        if (!AyuConfig.saveDeletedMessages || TgConfig.isPeerMuted(dialogId)) {
            return null;
        }
        long userId = UserConfig.getInstance(accountId).getClientUserId();
        DeletedMessageFull full = AyuData.getDeletedMessageDao().getLastMessage(userId, dialogId);
        if (full == null || full.message == null) {
            return null;
        }
        TLRPC.TL_message tlMsg = AyuMessageUtils.map(full, accountId);
        if (tlMsg != null && !TextUtils.isEmpty(tlMsg.attachPath) && tlMsg.media != null) {
            tlMsg.attachPath = full.message.mediaPath;
        }
        return tlMsg;
    }

    public List<EditedMessage> getRevisions(int accountId, long dialogId, int messageId) {
        long userId = UserConfig.getInstance(accountId).getClientUserId();
        return AyuData.getEditedMessageDao().getAllRevisions(userId, dialogId, messageId);
    }

    public boolean hasRevisions(int accountId, long dialogId, int messageId) {
        long userId = UserConfig.getInstance(accountId).getClientUserId();
        return AyuData.getEditedMessageDao().hasAnyRevisions(userId, dialogId, messageId);
    }

    public void delete(int accountId, long dialogId, int messageId) {
        long userId = UserConfig.getInstance(accountId).getClientUserId();
        AyuData.getDeletedMessageDao().delete(userId, dialogId, messageId);
    }

    public void clean() {
        Utilities.globalQueue.postRunnable(() -> {
            try {
                AyuData.clean();
                File dir = AyuUtils.getAttachmentsDirectory();
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }
}
