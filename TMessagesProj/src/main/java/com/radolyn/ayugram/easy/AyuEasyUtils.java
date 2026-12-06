package com.radolyn.ayugram.easy;

import android.text.TextUtils;
import android.util.Pair;

import com.radolyn.ayugram.AyuUtils;
import com.radolyn.ayugram.utils.AyuState;

import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.util.ArrayList;

public class AyuEasyUtils {
    public static File loadFile(int accountId, MessageObject msg) {
        if (msg == null || msg.messageOwner == null) {
            return null;
        }
        File existing = FileLoader.getInstance(accountId).getPathToMessage(msg.messageOwner);
        if (existing != null && existing.exists()) {
            return existing;
        }

        if (msg.isPhoto() && msg.messageOwner.media != null && msg.messageOwner.media.photo != null) {
            TLRPC.Photo photo = msg.messageOwner.media.photo;
            TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 2560);
            if (size == null) {
                size = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 1280);
            }
            if (size != null) {
                String attachName = FileLoader.getAttachFileName(size);
                DummyFileLoadWaiter waiter = new DummyFileLoadWaiter(accountId, attachName);
                FileLoader.getInstance(accountId).loadFile(
                        ImageLocation.getForPhoto(size, photo),
                        msg,
                        "jpg",
                        FileLoader.PRIORITY_HIGH,
                        1
                );
                waiter.await(45);
                if (waiter.getLoadedFile() != null && waiter.getLoadedFile().exists()) {
                    return waiter.getLoadedFile();
                }
            }
        } else {
            TLRPC.Document doc = msg.getDocument();
            if (doc != null) {
                String attachName = FileLoader.getAttachFileName(doc);
                DummyFileLoadWaiter waiter = new DummyFileLoadWaiter(accountId, attachName);
                FileLoader.getInstance(accountId).loadFile(doc, msg, FileLoader.PRIORITY_HIGH, 1);
                waiter.await(60);
                if (waiter.getLoadedFile() != null && waiter.getLoadedFile().exists()) {
                    return waiter.getLoadedFile();
                }
            }
        }
        return FileLoader.getInstance(accountId).getPathToMessage(msg.messageOwner);
    }

    public static void sendMessage(
            int accountId,
            long peer,
            MessageObject msg,
            File file,
            MessageObject replyToMsg,
            MessageObject replyToTopMsg,
            int scheduleDate
    ) {
        if (msg == null || msg.messageOwner == null) {
            return;
        }
        AyuState.setAutomaticallyScheduled(scheduleDate != 0, 5);
        try {
            String caption = msg.messageOwner.message;
            ArrayList<TLRPC.MessageEntity> entities = msg.messageOwner.entities;

            if (file != null && file.exists()) {
                String path = file.getAbsolutePath();
                if (msg.isPhoto()) {
                    TLRPC.TL_photo photo = SendMessagesHelper.getInstance(accountId)
                            .generatePhotoSizes(path, null);
                    if (photo != null) {
                        SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                                photo, path, peer, replyToMsg, replyToTopMsg, caption, entities,
                                null, null, true, scheduleDate, 0, 0, msg, false
                        );
                        SendMessagesHelper.getInstance(accountId).sendMessage(params);
                        return;
                    }
                }

                TLRPC.TL_document document = new TLRPC.TL_document();
                TLRPC.Document srcDoc = msg.getDocument();
                if (srcDoc != null) {
                    document.mime_type = srcDoc.mime_type;
                    document.attributes = srcDoc.attributes != null ? new ArrayList<>(srcDoc.attributes) : new ArrayList<>();
                } else {
                    document.mime_type = "application/octet-stream";
                    TLRPC.TL_documentAttributeFilename fn = new TLRPC.TL_documentAttributeFilename();
                    fn.file_name = AyuUtils.getReadableFilename(file.getName());
                    document.attributes.add(fn);
                }
                document.size = file.length();

                if (msg.isVideo() || msg.isRoundVideo()) {
                    Pair<Integer, Integer> dims = AyuUtils.extractImageSizeFromFile(path);
                    if (dims.first > 0 && dims.second > 0) {
                        boolean hasVideoAttr = false;
                        for (TLRPC.DocumentAttribute attr : document.attributes) {
                            if (attr instanceof TLRPC.TL_documentAttributeVideo) {
                                hasVideoAttr = true;
                                break;
                            }
                        }
                        if (!hasVideoAttr) {
                            TLRPC.TL_documentAttributeVideo videoAttr = new TLRPC.TL_documentAttributeVideo();
                            videoAttr.w = dims.first;
                            videoAttr.h = dims.second;
                            videoAttr.round_message = msg.isRoundVideo();
                            document.attributes.add(videoAttr);
                        }
                    }
                }

                SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                        document, null, path, peer, replyToMsg, replyToTopMsg, caption, entities,
                        null, null, true, scheduleDate, 0, 0, msg, null, false
                );
                SendMessagesHelper.getInstance(accountId).sendMessage(params);
                return;
            }

            if (!TextUtils.isEmpty(caption)) {
                SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                        caption, peer, replyToMsg, replyToTopMsg,
                        msg.messageOwner.media != null ? msg.messageOwner.media.webpage : null,
                        true, entities, null, null, true, scheduleDate, 0, null, false
                );
                SendMessagesHelper.getInstance(accountId).sendMessage(params);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static void forwardMessages(
            int accountId,
            ArrayList<MessageObject> messages,
            long peer,
            boolean forwardFromMyName,
            boolean hideCaption,
            boolean notify,
            int scheduleDate
    ) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        AyuState.setAutomaticallyScheduled(scheduleDate != 0, 5);
        SendMessagesHelper.getInstance(accountId).sendMessage(
                messages, peer, forwardFromMyName, hideCaption, notify, scheduleDate, 0L
        );
    }

    public static void sendLocalSaved(int accountId, MessageObject msg, File file) {
        long selfId = UserConfig.getInstance(accountId).getClientUserId();
        Utilities.globalQueue.postRunnable(() -> sendMessage(accountId, selfId, msg, file, null, null, 0));
    }
}
