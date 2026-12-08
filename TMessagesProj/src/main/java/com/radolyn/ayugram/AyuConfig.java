package com.radolyn.ayugram;

import android.app.Activity;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import org.telegram.messenger.ApplicationLoader;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

public class AyuConfig {
    private static final Object sync = new Object();
    private static boolean configLoaded;

    public static SharedPreferences preferences;
    public static SharedPreferences.Editor editor;

    public static boolean sendReadPackets;
    public static boolean sendOnlinePackets;
    public static boolean sendUploadProgress;
    public static boolean sendOfflinePacketAfterOnline;
    public static boolean markReadAfterSend;
    public static boolean useScheduledMessages;

    public static boolean saveDeletedMessages;
    public static boolean saveMessagesHistory;

    public static boolean saveMedia;
    public static boolean saveMediaInPrivateChats;
    public static boolean saveMediaInPublicChannels;
    public static boolean saveMediaInPrivateChannels;
    public static boolean saveMediaInPublicGroups;
    public static boolean saveMediaInPrivateGroups;
    public static boolean saveMediaNotification;
    public static boolean saveDeletedMessageForBot;
    public static boolean saveForNotifications;
    public static boolean saveReadHistory;

    public static boolean disableAds;
    public static boolean localPremium;
    public static boolean showGhostToggleInDrawer;
    public static boolean showKillButtonInDrawer;
    public static boolean keepAliveService;

    public static String deletedMarkText;
    public static int deletedMarkType;
    public static int deletedMarkColorIndex;
    public static String editedMarkText;
    public static boolean showFromChannel;
    public static boolean regexFiltersInChats;
    public static boolean fadeDeletedMessages;

    public static final int MARK_TYPE_EYE = 0;
    public static final int MARK_TYPE_TRASH = 1;
    public static final int MARK_TYPE_CROSS = 2;
    public static final int MARK_TYPE_NONE = 3;
    public static final int MARK_TYPE_CUSTOM = 4;

    public static final int[] DELETED_MARK_COLORS = new int[] {
            0xFF8E8E93,
            0xFFE52D27,
            0xFFE5483B,
            0xFFD82B6B,
            0xFFAB27C7,
            0xFF8C30F5,
            0xFF5655E3,
            0xFF2B7BF6
    };

    private static ArrayList<RegexFilter> regexFilters;
    private static final Gson gson = new Gson();

    static {
        loadConfig();
    }

    public static class RegexFilter {
        public String text = "";
        public boolean caseInsensitive = true;
        public boolean enabled = true;
        public long dialogId = 0;

        public RegexFilter() {
        }

        public RegexFilter(String text, boolean caseInsensitive, boolean enabled, long dialogId) {
            this.text = text;
            this.caseInsensitive = caseInsensitive;
            this.enabled = enabled;
            this.dialogId = dialogId;
        }
    }

    public static void loadConfig() {
        synchronized (sync) {
            if (configLoaded) {
                return;
            }
            preferences = ApplicationLoader.applicationContext.getSharedPreferences("ayuconfig", Activity.MODE_PRIVATE);
            editor = preferences.edit();

            sendReadPackets = preferences.getBoolean("sendReadPackets", true);
            sendOnlinePackets = preferences.getBoolean("sendOnlinePackets", true);
            sendUploadProgress = preferences.getBoolean("sendUploadProgress", true);
            sendOfflinePacketAfterOnline = preferences.getBoolean("sendOfflinePacketAfterOnline", false);
            markReadAfterSend = preferences.getBoolean("markReadAfterSend", true);
            useScheduledMessages = preferences.getBoolean("useScheduledMessages", false);

            saveDeletedMessages = preferences.getBoolean("saveDeletedMessages", true);
            saveMessagesHistory = preferences.getBoolean("saveMessagesHistory", true);

            saveMedia = preferences.getBoolean("saveMedia", true);
            saveMediaInPrivateChats = preferences.getBoolean("saveMediaInPrivateChats", true);
            saveMediaInPublicChannels = preferences.getBoolean("saveMediaInPublicChannels", false);
            saveMediaInPrivateChannels = preferences.getBoolean("saveMediaInPrivateChannels", true);
            saveMediaInPublicGroups = preferences.getBoolean("saveMediaInPublicGroups", false);
            saveMediaInPrivateGroups = preferences.getBoolean("saveMediaInPrivateGroups", true);
            saveMediaNotification = preferences.getBoolean("saveMediaNotification", true);
            saveDeletedMessageForBot = preferences.getBoolean("saveDeletedMessageForBot", false);
            saveForNotifications = preferences.getBoolean("saveForNotifications", false);
            saveReadHistory = preferences.getBoolean("saveReadHistory", false);

            disableAds = preferences.getBoolean("disableAds", true);
            localPremium = preferences.getBoolean("localPremium", false);
            showGhostToggleInDrawer = preferences.getBoolean("showGhostToggleInDrawer", true);
            showKillButtonInDrawer = preferences.getBoolean("showKillButtonInDrawer", false);
            keepAliveService = preferences.getBoolean("keepAliveService", false);

            deletedMarkText = preferences.getString("deletedMarkText", AyuConstants.DEFAULT_DELETED_MARK);
            deletedMarkType = preferences.getInt("deletedMarkType", MARK_TYPE_EYE);
            deletedMarkColorIndex = preferences.getInt("deletedMarkColorIndex", 1);
            editedMarkText = preferences.getString("editedMarkText", "");
            showFromChannel = preferences.getBoolean("showFromChannel", true);
            regexFiltersInChats = preferences.getBoolean("regexFiltersInChats", false);
            fadeDeletedMessages = preferences.getBoolean("fadeDeletedMessages", true);

            loadRegexFiltersLocked();
            configLoaded = true;
        }
    }

    private static void loadRegexFiltersLocked() {
        String raw = preferences.getString("regexFilters", "[]");
        try {
            Type listType = new TypeToken<List<RegexFilter>>() {}.getType();
            List<RegexFilter> parsed = gson.fromJson(raw, listType);
            regexFilters = parsed != null ? new ArrayList<>(parsed) : new ArrayList<>();
        } catch (Throwable ignored) {
            regexFilters = new ArrayList<>();
        }
    }

    public static ArrayList<RegexFilter> getRegexFilters() {
        synchronized (sync) {
            if (!configLoaded) {
                loadConfig();
            }
            if (regexFilters == null) {
                regexFilters = new ArrayList<>();
            }
            return regexFilters;
        }
    }

    public static void saveRegexFilters() {
        synchronized (sync) {
            if (editor != null) {
                editor.putString("regexFilters", gson.toJson(getRegexFilters())).apply();
            }
        }
    }

    public static boolean isGhostModeActive() {
        return !sendReadPackets && !sendOnlinePackets && !sendUploadProgress;
    }

    public static void setGhostMode(boolean enabled) {
        sendReadPackets = !enabled;
        sendOnlinePackets = !enabled;
        sendUploadProgress = !enabled;
        sendOfflinePacketAfterOnline = enabled;
        editor.putBoolean("sendReadPackets", sendReadPackets);
        editor.putBoolean("sendOnlinePackets", sendOnlinePackets);
        editor.putBoolean("sendUploadProgress", sendUploadProgress);
        editor.putBoolean("sendOfflinePacketAfterOnline", sendOfflinePacketAfterOnline);
        editor.apply();
    }

    public static void toggleGhostMode() {
        setGhostMode(!isGhostModeActive());
    }

    public static boolean isSaveDeletedMessageForBots() {
        return saveDeletedMessageForBot;
    }

    public static void putBoolean(String key, boolean value) {
        editor.putBoolean(key, value).apply();
    }

    public static void putString(String key, String value) {
        editor.putString(key, value).apply();
    }

    public static void putInt(String key, int value) {
        editor.putInt(key, value).apply();
    }

    public static int getDeletedMarkColor() {
        int idx = Math.max(0, Math.min(deletedMarkColorIndex, DELETED_MARK_COLORS.length - 1));
        return DELETED_MARK_COLORS[idx];
    }

    public static int getDeletedMarkDrawableRes() {
        switch (deletedMarkType) {
            case MARK_TYPE_EYE:
                return org.telegram.messenger.R.drawable.msg_seen;
            case MARK_TYPE_TRASH:
                return org.telegram.messenger.R.drawable.msg_delete;
            case MARK_TYPE_CROSS:
                return org.telegram.messenger.R.drawable.msg_close;
            default:
                return 0;
        }
    }

    public static String getDeletedMark() {
        return deletedMarkText == null || deletedMarkText.isEmpty()
                ? AyuConstants.DEFAULT_DELETED_MARK
                : deletedMarkText;
    }

    public static String getEditedMark() {
        return editedMarkText == null ? "" : editedMarkText;
    }
}
