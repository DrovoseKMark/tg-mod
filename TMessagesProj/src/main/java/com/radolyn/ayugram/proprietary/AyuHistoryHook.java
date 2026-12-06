package com.radolyn.ayugram.proprietary;

import android.text.TextUtils;
import android.util.SparseArray;

import com.radolyn.ayugram.AyuConfig;
import com.radolyn.ayugram.database.entities.DeletedMessageFull;
import com.radolyn.ayugram.messages.AyuMessagesController;

import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

public class AyuHistoryHook {
    public static void doHook(
            int currentAccount,
            ArrayList<MessageObject> messArr,
            SparseArray<MessageObject>[] messagesDict,
            long dialogId,
            long topicId,
            int loadType,
            int minMessageId,
            int maxMessageId,
            boolean isScheduled,
            boolean isSecret
    ) {
        if (!AyuConfig.saveDeletedMessages || isScheduled || isSecret || dialogId == 0) {
            return;
        }
        if (messArr == null) {
            return;
        }

        int startId = Integer.MAX_VALUE;
        int endId = 0;

        for (MessageObject obj : messArr) {
            if (obj == null || obj.getId() <= 0) {
                continue;
            }
            if (obj.getId() < startId) {
                startId = obj.getId();
            }
            if (obj.getId() > endId) {
                endId = obj.getId();
            }
        }

        if (minMessageId > 0 && minMessageId != Integer.MIN_VALUE && minMessageId < startId) {
            startId = minMessageId;
        }
        if (maxMessageId > 0 && maxMessageId != Integer.MAX_VALUE && maxMessageId > endId) {
            endId = maxMessageId;
        }
        if (loadType == 0 || endId == 0) {
            endId = Integer.MAX_VALUE;
        }
        if (startId == Integer.MAX_VALUE) {
            startId = 1;
        } else if (loadType == 0) {
            startId = Math.max(1, startId - 50);
        }

        List<DeletedMessageFull> deleted = AyuMessagesController.getInstance().getMessages(
                currentAccount, dialogId, topicId, startId, endId, 50
        );
        if (deleted == null || deleted.isEmpty()) {
            return;
        }

        HashSet<Integer> existingIds = new HashSet<>(messArr.size());
        for (MessageObject obj : messArr) {
            if (obj != null) {
                existingIds.add(obj.getId());
            }
        }

        MessagesController controller = MessagesController.getInstance(currentAccount);
        boolean added = false;
        for (DeletedMessageFull full : deleted) {
            if (full == null || full.message == null) {
                continue;
            }
            int msgId = full.message.messageId;
            if (existingIds.contains(msgId)) {
                continue;
            }
            if (messagesDict != null && messagesDict.length > 0 && messagesDict[0].get(msgId) != null) {
                continue;
            }

            TLRPC.TL_message tlMsg = AyuMessageUtils.map(full, currentAccount);
            if (tlMsg == null) {
                continue;
            }
            if (!TextUtils.isEmpty(tlMsg.attachPath) && tlMsg.media != null) {
                tlMsg.attachPath = full.message.mediaPath;
            }
            MessageObject obj = new MessageObject(currentAccount, tlMsg, controller.getUsers(), controller.getChats(), true, true);
            messArr.add(obj);
            existingIds.add(msgId);
            added = true;
        }

        if (added) {
            Collections.sort(messArr, (a, b) -> Integer.compare(b.getId(), a.getId()));
        }
    }
}
