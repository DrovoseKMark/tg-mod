package com.radolyn.ayugram;

import android.text.TextUtils;

import com.exteragram.messenger.utils.chats.ChatUtils;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.regex.Pattern;

public class AyuFilter {
    private static final HashMap<String, Pattern> patternCache = new HashMap<>();

    public static void invalidateCache() {
        patternCache.clear();
    }

    private static Pattern compileFilter(AyuConfig.RegexFilter filter) {
        if (filter == null || !filter.enabled || TextUtils.isEmpty(filter.text)) {
            return null;
        }
        String cacheKey = (filter.caseInsensitive ? "i:" : "s:") + filter.text;
        Pattern cached = patternCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        try {
            int flags = filter.caseInsensitive
                    ? (Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.DOTALL)
                    : Pattern.DOTALL;
            Pattern compiled = Pattern.compile(filter.text, flags);
            patternCache.put(cacheKey, compiled);
            return compiled;
        } catch (Throwable e) {
            FileLog.e("AyuFilter invalid regex: " + filter.text, e);
            return null;
        }
    }

    public static boolean isFiltered(MessageObject msg, MessageObject.GroupedMessages group) {
        if (msg == null || msg.isOutOwner() || msg.messageOwner instanceof TLRPC.TL_messageService) {
            return false;
        }
        ArrayList<AyuConfig.RegexFilter> filters = AyuConfig.getRegexFilters();
        if (filters == null || filters.isEmpty()) {
            return false;
        }

        CharSequence textSeq = ChatUtils.getInstance().getMessageText(msg, group);
        if (TextUtils.isEmpty(textSeq)) {
            if (msg.messageOwner != null && !TextUtils.isEmpty(msg.messageOwner.message)) {
                textSeq = msg.messageOwner.message;
            } else {
                return false;
            }
        }
        String text = textSeq.toString();
        long dialogId = msg.getDialogId();

        for (AyuConfig.RegexFilter filter : filters) {
            if (filter == null || !filter.enabled) {
                continue;
            }
            if (filter.dialogId != 0 && filter.dialogId != dialogId) {
                continue;
            }
            Pattern pattern = compileFilter(filter);
            if (pattern != null && pattern.matcher(text).find()) {
                return true;
            }
        }
        return false;
    }
}
