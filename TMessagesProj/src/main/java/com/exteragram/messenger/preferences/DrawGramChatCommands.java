package com.exteragram.messenger.preferences;

import android.text.TextUtils;

import com.exteragram.messenger.updater.DrawGramPatchBridge;
import com.exteragram.messenger.utils.AppUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;

import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Built-in local DrawGram chat commands (.спам, .стоп спам, .мьют) and bulk self-message deletion.
 */
public final class DrawGramChatCommands {
    private static final Pattern SPAM_PATTERN = Pattern.compile(
            "^\\.(?:спам|spam)(?:\\s+(\\d+))?\\s+(.+)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );
    private static final Pattern STOP_SPAM_PATTERN = Pattern.compile(
            "^\\.(?:стоп\\s*спам|stop\\s*spam)$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern MUTE_PATTERN = Pattern.compile(
            "^\\.(?:мьют|мут|mute)(?:\\s+(\\d+)(?:\\s*(?:мин(?:ут[ыа]?)?|m|min))?)?$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern UNMUTE_PATTERN = Pattern.compile(
            "^\\.(?:стоп\\s*(?:мьют|мут)|анмьют|анмут|unmute|stop\\s*mute)$",
            Pattern.CASE_INSENSITIVE
    );

    private static final ConcurrentHashMap<Long, AtomicBoolean> activeSpams = new ConcurrentHashMap<>();

    private DrawGramChatCommands() {
    }

    public static boolean handleOutgoingCommand(int currentAccount, SendMessagesHelper.SendMessageParams params) {
        if (params == null || TextUtils.isEmpty(params.message) || params.peer == 0) {
            return false;
        }
        String raw = params.message.trim();
        if (DrawGramPatchBridge.getInstance().dispatchOutgoingCommand(currentAccount, params.peer, raw)) {
            return true;
        }
        if (!raw.startsWith(".")) {
            return false;
        }
        long peer = params.peer;

        if (STOP_SPAM_PATTERN.matcher(raw).matches()) {
            stopSpam(peer);
            showBulletin(LocaleController.getString(R.string.DrawSpamStopped));
            return true;
        }

        Matcher spamMatcher = SPAM_PATTERN.matcher(raw);
        if (spamMatcher.matches()) {
            String countGroup = spamMatcher.group(1);
            String payload = spamMatcher.group(2) != null ? spamMatcher.group(2).trim() : "";
            if (payload.isEmpty()) {
                return false;
            }
            int count = 0;
            if (!TextUtils.isEmpty(countGroup)) {
                try {
                    count = Integer.parseInt(countGroup);
                } catch (NumberFormatException ignored) {
                    count = 0;
                }
            }
            startSpam(currentAccount, peer, count, payload, params.replyToMsg, params.replyToTopMsg);
            showBulletin(LocaleController.getString(R.string.DrawSpamStarted));
            return true;
        }

        if (UNMUTE_PATTERN.matcher(raw).matches()) {
            TgConfig.setMuteUntilMs(peer, 0L);
            showBulletin(LocaleController.getString(R.string.DrawMuteDisabled));
            return true;
        }

        Matcher muteMatcher = MUTE_PATTERN.matcher(raw);
        if (muteMatcher.matches()) {
            if (!DialogObject.isUserDialog(peer)) {
                return false;
            }
            String minsStr = muteMatcher.group(1);
            int mins = 5;
            if (!TextUtils.isEmpty(minsStr)) {
                try {
                    mins = Integer.parseInt(minsStr);
                } catch (NumberFormatException ignored) {
                    mins = 5;
                }
            }
            if (mins <= 0) {
                TgConfig.setMuteUntilMs(peer, 0L);
                showBulletin(LocaleController.getString(R.string.DrawMuteDisabled));
            } else {
                long until = System.currentTimeMillis() + mins * 60_000L;
                TgConfig.setMuteUntilMs(peer, until);
                showBulletin(LocaleController.formatString(R.string.DrawMuteEnabled, mins));
            }
            return true;
        }

        return false;
    }

    public static void stopSpam(long peer) {
        AtomicBoolean flag = activeSpams.remove(peer);
        if (flag != null) {
            flag.set(false);
        }
    }

    private static void startSpam(
            int account,
            long peer,
            int count,
            String text,
            org.telegram.messenger.MessageObject replyToMsg,
            org.telegram.messenger.MessageObject replyToTopMsg
    ) {
        stopSpam(peer);
        AtomicBoolean running = new AtomicBoolean(true);
        activeSpams.put(peer, running);
        int limit = count <= 0 ? Integer.MAX_VALUE : count;

        Utilities.globalQueue.postRunnable(new Runnable() {
            int sent = 0;

            @Override
            public void run() {
                if (!running.get() || sent >= limit) {
                    activeSpams.remove(peer, running);
                    return;
                }
                sent++;
                AndroidUtilities.runOnUIThread(() -> {
                    if (!running.get()) {
                        return;
                    }
                    SendMessagesHelper.SendMessageParams p = SendMessagesHelper.SendMessageParams.of(
                            text,
                            peer,
                            replyToMsg,
                            replyToTopMsg,
                            null,
                            false,
                            null,
                            null,
                            null,
                            true,
                            0,
                            0,
                            null,
                            false
                    );
                    SendMessagesHelper.getInstance(account).sendMessage(p);
                });
                if (running.get() && sent < limit) {
                    Utilities.globalQueue.postRunnable(this, 350);
                } else {
                    activeSpams.remove(peer, running);
                }
            }
        });
    }

    public static void handleMutedMessageIfNeeded(int account, TLRPC.Message message) {
        if (message == null || message.id <= 0 || message instanceof TLRPC.TL_messageService) {
            return;
        }
        long did = message.dialog_id != 0 ? message.dialog_id : DialogObject.getPeerDialogId(message.peer_id);
        if (did == 0 && message.from_id != null) {
            did = DialogObject.getPeerDialogId(message.from_id);
        }
        if (did <= 0 || !TgConfig.isPeerMuted(did)) {
            return;
        }
        final long targetDialogId = did;
        final int msgId = message.id;
        AndroidUtilities.runOnUIThread(() -> {
            ArrayList<Integer> ids = new ArrayList<>(1);
            ids.add(msgId);
            MessagesController.getInstance(account).deleteMessages(
                    ids,
                    null,
                    null,
                    targetDialogId,
                    0,
                    true,
                    0
            );
        }, 350);
    }

    public static void confirmAndDeleteAllMyMessages(int account, long dialogId, long topicId, BaseFragment fragment) {
        if (fragment == null || fragment.getParentActivity() == null || dialogId == 0) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.DrawDeleteMyMessages));
        builder.setMessage(LocaleController.getString(R.string.DrawDeleteMyMessagesConfirm));
        builder.setPositiveButton(LocaleController.getString(R.string.Delete), (dialog, which) ->
                deleteAllMyMessages(account, dialogId, fragment)
        );
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        AlertDialog alertDialog = builder.create();
        fragment.showDialog(alertDialog);
        if (alertDialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
            ((android.widget.TextView) alertDialog.getButton(AlertDialog.BUTTON_POSITIVE)).setTextColor(
                    org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_text_RedBold)
            );
        }
    }

    private static void deleteAllMyMessages(int account, long dialogId, BaseFragment fragment) {
        MessagesController mc = MessagesController.getInstance(account);
        TLRPC.InputPeer inputPeer = mc.getInputPeer(dialogId);
        if (inputPeer == null) {
            return;
        }
        long selfId = UserConfig.getInstance(account).getClientUserId();
        ArrayList<Integer> collected = new ArrayList<>();
        fetchAndDeleteNextBatch(account, dialogId, inputPeer, selfId, 0, collected, fragment);
    }

    private static void fetchAndDeleteNextBatch(
            int account,
            long dialogId,
            TLRPC.InputPeer inputPeer,
            long selfId,
            int offsetId,
            ArrayList<Integer> collected,
            BaseFragment fragment
    ) {
        TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
        req.peer = inputPeer;
        req.offset_id = offsetId;
        req.limit = 100;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
            if (error != null || !(response instanceof TLRPC.messages_Messages res)) {
                finishBulkDelete(account, dialogId, collected, fragment);
                return;
            }
            int nextOffset = 0;
            for (TLRPC.Message msg : res.messages) {
                if (msg == null) continue;
                if (nextOffset == 0 || msg.id < nextOffset) {
                    nextOffset = msg.id;
                }
                boolean isMine = msg.out || (msg.from_id != null && DialogObject.getPeerDialogId(msg.from_id) == selfId);
                if (isMine && msg.id > 0 && !(msg instanceof TLRPC.TL_messageService)) {
                    collected.add(msg.id);
                }
            }
            if (res.messages.size() >= 100 && nextOffset > 0 && nextOffset != offsetId && collected.size() < 3000) {
                fetchAndDeleteNextBatch(account, dialogId, inputPeer, selfId, nextOffset, collected, fragment);
            } else {
                finishBulkDelete(account, dialogId, collected, fragment);
            }
        });
    }

    private static void finishBulkDelete(int account, long dialogId, ArrayList<Integer> ids, BaseFragment fragment) {
        AndroidUtilities.runOnUIThread(() -> {
            if (!ids.isEmpty()) {
                MessagesController mc = MessagesController.getInstance(account);
                int chunkSize = 100;
                for (int i = 0; i < ids.size(); i += chunkSize) {
                    int end = Math.min(ids.size(), i + chunkSize);
                    ArrayList<Integer> batch = new ArrayList<>(ids.subList(i, end));
                    mc.deleteMessages(batch, null, null, dialogId, 0, true, 0);
                }
            }
            try {
                if (fragment != null) {
                    BulletinFactory.of(fragment)
                            .createSimpleBulletin(R.raw.ic_delete, LocaleController.formatString(R.string.DrawDeleteMyMessagesDone, ids.size()))
                            .show();
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    private static void showBulletin(String text) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                BulletinFactory.global().createSimpleBulletin(R.raw.info, text).show();
            } catch (Throwable ignored) {
            }
        });
    }
}
