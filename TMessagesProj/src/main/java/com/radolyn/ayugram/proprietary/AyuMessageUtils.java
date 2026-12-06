package com.radolyn.ayugram.proprietary;

import android.text.TextUtils;

import com.radolyn.ayugram.AyuConstants;
import com.radolyn.ayugram.AyuUtils;
import com.radolyn.ayugram.database.entities.AyuMessageBase;
import com.radolyn.ayugram.database.entities.DeletedMessage;
import com.radolyn.ayugram.database.entities.DeletedMessageFull;
import com.radolyn.ayugram.database.entities.DeletedMessageReaction;
import com.radolyn.ayugram.database.entities.EditedMessage;
import com.radolyn.ayugram.messages.AyuSavePreferences;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class AyuMessageUtils {
    public static void map(AyuSavePreferences prefs, AyuMessageBase target) {
        TLRPC.Message msg = prefs.getMessage();
        target.userId = prefs.getUserId();
        target.dialogId = prefs.getDialogId();
        target.groupedId = msg.grouped_id;
        target.peerId = msg.peer_id != null ? DialogObject.getPeerDialogId(msg.peer_id) : prefs.getDialogId();
        target.fromId = prefs.getFromId();
        target.topicId = prefs.getTopicId();
        target.messageId = msg.id;
        target.date = msg.date;
        target.flags = msg.flags;
        target.editDate = msg.edit_date;
        target.views = msg.views;
        target.text = msg.message;
        target.textEntities = serializeEntities(msg.entities);

        if (msg.fwd_from != null) {
            target.fwdFlags = msg.fwd_from.flags;
            target.fwdFromId = msg.fwd_from.from_id != null ? DialogObject.getPeerDialogId(msg.fwd_from.from_id) : 0;
            target.fwdName = msg.fwd_from.from_name;
            target.fwdDate = msg.fwd_from.date;
            target.fwdPostAuthor = msg.fwd_from.post_author;
        }

        if (msg.reply_to instanceof TLRPC.TL_messageReplyHeader) {
            TLRPC.TL_messageReplyHeader reply = (TLRPC.TL_messageReplyHeader) msg.reply_to;
            target.replyFlags = reply.flags;
            target.replyMessageId = reply.reply_to_msg_id;
            target.replyPeerId = reply.reply_to_peer_id != null ? DialogObject.getPeerDialogId(reply.reply_to_peer_id) : 0;
            target.replyTopId = reply.reply_to_top_id;
            target.replyForumTopic = reply.forum_topic;
            target.replyQuoteText = reply.quote_text;
            target.replyQuoteEntities = serializeEntities(reply.quote_entities);
        } else if (msg.reply_to != null) {
            target.replyMessageId = msg.reply_to.reply_to_msg_id;
            target.replyTopId = msg.reply_to.reply_to_top_id;
            target.replyForumTopic = msg.reply_to.forum_topic;
        }

        mapMedia(msg, target);
    }

    private static void mapMedia(TLRPC.Message msg, AyuMessageBase target) {
        target.documentType = AyuConstants.DOCUMENT_TYPE_NONE;
        if (msg.media == null) {
            return;
        }
        if (msg.media.photo != null) {
            target.documentType = AyuConstants.DOCUMENT_TYPE_PHOTO;
            target.thumbsSerialized = serializePhotoSizes(msg.media.photo.sizes);
        } else if (msg.media.document != null) {
            TLRPC.Document doc = msg.media.document;
            target.mimeType = doc.mime_type;
            target.documentType = MessageObject.isStickerDocument(doc)
                    ? AyuConstants.DOCUMENT_TYPE_STICKER
                    : AyuConstants.DOCUMENT_TYPE_FILE;
            target.documentSerialized = serializeDocument(doc);
            target.thumbsSerialized = serializePhotoSizes(doc.thumbs);
            target.documentAttributesSerialized = serializeAttributes(doc.attributes);
        }
        if (!TextUtils.isEmpty(msg.attachPath)) {
            target.mediaPath = msg.attachPath;
        }
    }

    public static TLRPC.TL_message map(DeletedMessageFull full, int accountId) {
        if (full == null || full.message == null) {
            return null;
        }
        TLRPC.TL_message msg = mapBase(full.message, accountId);
        msg.ayuDeleted = true;
        if (full.reactions != null && !full.reactions.isEmpty()) {
            TLRPC.TL_messageReactions reactions = new TLRPC.TL_messageReactions();
            for (DeletedMessageReaction r : full.reactions) {
                TLRPC.TL_reactionCount rc = new TLRPC.TL_reactionCount();
                rc.count = r.count;
                rc.chosen = r.selfSelected;
                if (r.selfSelected) {
                    rc.flags |= TLObject.FLAG_0;
                }
                if (r.isCustom) {
                    TLRPC.TL_reactionCustomEmoji custom = new TLRPC.TL_reactionCustomEmoji();
                    custom.document_id = r.documentId;
                    rc.reaction = custom;
                } else {
                    TLRPC.TL_reactionEmoji emoji = new TLRPC.TL_reactionEmoji();
                    emoji.emoticon = r.emoticon;
                    rc.reaction = emoji;
                }
                reactions.results.add(rc);
            }
            msg.reactions = reactions;
        }
        return msg;
    }

    public static TLRPC.TL_message map(EditedMessage edited, int accountId) {
        if (edited == null) {
            return null;
        }
        TLRPC.TL_message msg = mapBase(edited, accountId);
        msg.ayuDeleted = false;
        return msg;
    }

    private static TLRPC.TL_message mapBase(AyuMessageBase src, int accountId) {
        TLRPC.TL_message msg = new TLRPC.TL_message();
        msg.id = src.messageId;
        msg.dialog_id = src.dialogId;
        msg.grouped_id = src.groupedId;
        msg.date = src.date;
        msg.edit_date = src.editDate;
        msg.views = src.views;
        msg.flags = src.flags;
        msg.out = (src.flags & TLObject.FLAG_1) != 0;
        msg.mentioned = (src.flags & TLObject.FLAG_4) != 0;
        msg.silent = (src.flags & TLObject.FLAG_13) != 0;
        msg.post = (src.flags & TLObject.FLAG_14) != 0;
        msg.pinned = (src.flags & TLObject.FLAG_24) != 0;
        msg.noforwards = (src.flags & TLObject.FLAG_26) != 0;

        MessagesController controller = MessagesController.getInstance(accountId);
        msg.peer_id = controller.getPeer(src.peerId != 0 ? src.peerId : src.dialogId);
        if (src.fromId != 0) {
            msg.from_id = controller.getPeer(src.fromId);
            msg.flags |= TLObject.FLAG_8;
        }
        msg.message = src.text != null ? src.text : "";
        ArrayList<TLRPC.MessageEntity> entities = deserializeEntities(src.textEntities);
        if (!entities.isEmpty()) {
            msg.entities = entities;
            msg.flags |= TLObject.FLAG_7;
        }

        if (src.fwdDate != 0 || src.fwdFromId != 0 || !TextUtils.isEmpty(src.fwdName)) {
            TLRPC.TL_messageFwdHeader fwd = new TLRPC.TL_messageFwdHeader();
            fwd.flags = src.fwdFlags;
            fwd.date = src.fwdDate;
            fwd.from_name = src.fwdName;
            fwd.post_author = src.fwdPostAuthor;
            if (src.fwdFromId != 0) {
                fwd.from_id = controller.getPeer(src.fwdFromId);
                fwd.flags |= TLObject.FLAG_0;
            }
            msg.fwd_from = fwd;
            msg.flags |= TLObject.FLAG_2;
        }

        if (src.replyMessageId != 0 || !TextUtils.isEmpty(src.replyQuoteText)) {
            TLRPC.TL_messageReplyHeader reply = new TLRPC.TL_messageReplyHeader();
            reply.flags = src.replyFlags;
            reply.reply_to_msg_id = src.replyMessageId;
            reply.reply_to_top_id = src.replyTopId;
            reply.forum_topic = src.replyForumTopic;
            reply.quote_text = src.replyQuoteText;
            if (!TextUtils.isEmpty(src.replyQuoteText)) {
                reply.quote = true;
                reply.flags |= TLObject.FLAG_6 | TLObject.FLAG_9;
            }
            ArrayList<TLRPC.MessageEntity> quoteEntities = deserializeEntities(src.replyQuoteEntities);
            if (!quoteEntities.isEmpty()) {
                reply.quote_entities = quoteEntities;
                reply.flags |= TLObject.FLAG_7;
            }
            if (src.replyPeerId != 0) {
                reply.reply_to_peer_id = controller.getPeer(src.replyPeerId);
                reply.flags |= TLObject.FLAG_0;
            }
            msg.reply_to = reply;
            msg.flags |= TLObject.FLAG_3;
        }

        restoreMedia(src, msg);
        return msg;
    }

    private static void restoreMedia(AyuMessageBase src, TLRPC.TL_message msg) {
        msg.attachPath = src.mediaPath != null ? src.mediaPath : "";
        boolean hasFile = !TextUtils.isEmpty(src.mediaPath) && new File(src.mediaPath).exists();

        if (src.documentType == AyuConstants.DOCUMENT_TYPE_PHOTO && hasFile) {
            TLRPC.TL_messageMediaPhoto mediaPhoto = new TLRPC.TL_messageMediaPhoto();
            TLRPC.TL_photo photo = new TLRPC.TL_photo();
            photo.id = -Math.abs(src.messageId * 31L + src.date);
            photo.date = src.date;
            TLRPC.TL_photoSize size = new TLRPC.TL_photoSize();
            size.type = "y";
            size.size = (int) new File(src.mediaPath).length();
            android.util.Pair<Integer, Integer> wh = AyuUtils.extractImageSizeFromName(src.mediaPath);
            size.w = wh.first > 0 ? wh.first : 800;
            size.h = wh.second > 0 ? wh.second : 800;
            TLRPC.TL_fileLocationToBeDeprecated loc = new TLRPC.TL_fileLocationToBeDeprecated();
            loc.local_id = src.messageId;
            loc.volume_id = -Math.abs(src.dialogId);
            size.location = loc;
            photo.sizes.add(size);
            mediaPhoto.photo = photo;
            mediaPhoto.flags |= TLObject.FLAG_0;
            msg.media = mediaPhoto;
            msg.flags |= TLObject.FLAG_9;
        } else if ((src.documentType == AyuConstants.DOCUMENT_TYPE_FILE || src.documentType == AyuConstants.DOCUMENT_TYPE_STICKER)
                && (src.documentSerialized != null || hasFile)) {
            TLRPC.TL_messageMediaDocument mediaDoc = new TLRPC.TL_messageMediaDocument();
            TLRPC.Document doc = deserializeDocument(src.documentSerialized);
            if (doc == null) {
                doc = new TLRPC.TL_document();
                doc.id = -Math.abs(src.messageId * 31L + src.date);
                doc.date = src.date;
                doc.mime_type = !TextUtils.isEmpty(src.mimeType) ? src.mimeType : "application/octet-stream";
                if (hasFile) {
                    File f = new File(src.mediaPath);
                    doc.size = f.length();
                    TLRPC.TL_documentAttributeFilename attr = new TLRPC.TL_documentAttributeFilename();
                    attr.file_name = AyuUtils.getReadableFilename(f.getName());
                    doc.attributes.add(attr);
                }
            }
            if (hasFile) {
                doc.localThumbPath = src.mediaPath;
            }
            mediaDoc.document = doc;
            mediaDoc.flags |= TLObject.FLAG_0;
            msg.media = mediaDoc;
            msg.flags |= TLObject.FLAG_9;
        }
    }

    public static byte[] serializeEntities(ArrayList<TLRPC.MessageEntity> list) {
        if (list == null || list.isEmpty()) {
            return null;
        }
        SerializedData stream = new SerializedData();
        try {
            stream.writeInt32(list.size());
            for (TLRPC.MessageEntity entity : list) {
                entity.serializeToStream(stream);
            }
            return stream.toByteArray();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            stream.cleanup();
        }
    }

    public static ArrayList<TLRPC.MessageEntity> deserializeEntities(byte[] data) {
        ArrayList<TLRPC.MessageEntity> res = new ArrayList<>();
        if (data == null || data.length == 0) {
            return res;
        }
        SerializedData stream = new SerializedData(data);
        try {
            int count = stream.readInt32(false);
            for (int i = 0; i < count; i++) {
                TLRPC.MessageEntity e = TLRPC.MessageEntity.TLdeserialize(stream, stream.readInt32(false), false);
                if (e != null) {
                    res.add(e);
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            stream.cleanup();
        }
        return res;
    }

    public static byte[] serializeDocument(TLRPC.Document doc) {
        if (doc == null) {
            return null;
        }
        SerializedData stream = new SerializedData();
        try {
            doc.serializeToStream(stream);
            return stream.toByteArray();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            stream.cleanup();
        }
    }

    public static TLRPC.Document deserializeDocument(byte[] data) {
        if (data == null || data.length == 0) {
            return null;
        }
        SerializedData stream = new SerializedData(data);
        try {
            return TLRPC.Document.TLdeserialize(stream, stream.readInt32(false), false);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            stream.cleanup();
        }
    }

    public static byte[] serializePhotoSizes(ArrayList<TLRPC.PhotoSize> sizes) {
        if (sizes == null || sizes.isEmpty()) {
            return null;
        }
        SerializedData stream = new SerializedData();
        try {
            stream.writeInt32(sizes.size());
            for (TLRPC.PhotoSize s : sizes) {
                s.serializeToStream(stream);
            }
            return stream.toByteArray();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            stream.cleanup();
        }
    }

    public static byte[] serializeAttributes(ArrayList<TLRPC.DocumentAttribute> attrs) {
        if (attrs == null || attrs.isEmpty()) {
            return null;
        }
        SerializedData stream = new SerializedData();
        try {
            stream.writeInt32(attrs.size());
            for (TLRPC.DocumentAttribute attr : attrs) {
                attr.serializeToStream(stream);
            }
            return stream.toByteArray();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            stream.cleanup();
        }
    }
}
