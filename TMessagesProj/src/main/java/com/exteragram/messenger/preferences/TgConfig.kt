package com.exteragram.messenger.preferences

import android.app.Activity
import android.content.SharedPreferences
import com.exteragram.messenger.hideArchiveFolder
import org.telegram.messenger.ApplicationLoader

/**
 * Configuration holder for the custom "DrawGram" settings section,
 * including local names and chat command states.
 */
object TgConfig {
    private const val PREFS_NAME = "tgconfig"
    private val preferences: SharedPreferences by lazy {
        ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Activity.MODE_PRIVATE)
    }

    @JvmStatic
    var showTgBadge: Boolean
        get() = preferences.getBoolean("showTgBadge", true)
        set(value) {
            preferences.edit().putBoolean("showTgBadge", value).apply()
        }

    @JvmStatic
    var unlimitedForward: Boolean
        get() = preferences.getBoolean("unlimitedForward", true)
        set(value) {
            preferences.edit().putBoolean("unlimitedForward", value).apply()
        }

    @JvmStatic
    var skipCallConfirmation: Boolean
        get() = preferences.getBoolean("skipCallConfirmation", true)
        set(value) {
            preferences.edit().putBoolean("skipCallConfirmation", value).apply()
        }

    @JvmStatic
    var maxRoundVideoQuality: Boolean
        get() = true
        set(value) {
            preferences.edit().putBoolean("maxRoundVideoQuality", value).apply()
        }

    @JvmStatic
    var optimizeVideoQuality: Boolean
        get() = preferences.getBoolean("optimizeVideoQuality", true)
        set(value) {
            preferences.edit().putBoolean("optimizeVideoQuality", value).apply()
        }

    @JvmStatic
    var unlimitedRoundVideoDuration: Boolean
        get() = true
        set(value) {
            preferences.edit().putBoolean("unlimitedRoundVideoDuration", value).apply()
        }

    @JvmStatic
    var seamlessCameraSwitch: Boolean
        get() = true
        set(value) {
            preferences.edit().putBoolean("seamlessCameraSwitch", value).apply()
        }

    @JvmStatic
    var hideStatusBar: Boolean
        get() = preferences.getBoolean("hideStatusBar", false)
        set(value) {
            preferences.edit().putBoolean("hideStatusBar", value).apply()
        }

    @JvmStatic
    var hideArchive: Boolean
        get() = preferences.getBoolean("hideArchive", hideArchiveFolder)
        set(value) {
            preferences.edit().putBoolean("hideArchive", value).apply()
            hideArchiveFolder = value
        }

    @JvmStatic
    var customHeaderText: String
        get() = preferences.getString("customHeaderText", "") ?: ""
        set(value) {
            preferences.edit().putString("customHeaderText", value.trim()).apply()
        }

    /**
     * 0 = tap preview + swipe up/down
     * 1 = swipe up/down only
     * 2 = tap preview only
     * 3 = button only
     */
    @JvmStatic
    var cameraFlipGestureMode: Int
        get() = preferences.getInt("cameraFlipGestureMode", 0)
        set(value) {
            preferences.edit().putInt("cameraFlipGestureMode", value.coerceIn(0, 3)).apply()
        }

    @JvmStatic
    var vpnFreeChannel: String
        get() = preferences.getString("vpnFreeChannel", "https://t.me/s/vless_free_configs") ?: "https://t.me/s/vless_free_configs"
        set(value) {
            preferences.edit().putString("vpnFreeChannel", value.trim()).apply()
        }



    @JvmStatic
    var spoofDeviceModel: String
        get() = preferences.getString("spoofDeviceModel", "") ?: ""
        set(value) {
            preferences.edit().putString("spoofDeviceModel", value.trim()).apply()
        }

    @JvmStatic
    var localStarsBalance: Long
        get() = preferences.getLong("localStarsBalance", -1L)
        set(value) {
            preferences.edit().putLong("localStarsBalance", value).apply()
        }

    @JvmStatic
    var localGramBalance: String
        get() = preferences.getString("localGramBalance", "") ?: ""
        set(value) {
            preferences.edit().putString("localGramBalance", value.trim()).apply()
        }

    @JvmStatic
    var localTonWalletEnabled: Boolean
        get() = preferences.getBoolean("localTonWalletEnabled", false)
        set(value) {
            preferences.edit().putBoolean("localTonWalletEnabled", value).apply()
        }

    @JvmStatic
    var localNftBgEnabled: Boolean
        get() = preferences.getBoolean("localNftBgEnabled", false)
        set(value) {
            preferences.edit().putBoolean("localNftBgEnabled", value).apply()
        }

    @JvmStatic
    var localPhoneNumber: String
        get() = preferences.getString("localPhoneNumber", "") ?: ""
        set(value) {
            preferences.edit().putString("localPhoneNumber", value.trim()).apply()
        }

    @JvmStatic
    var pluginAiPreset: String
        get() = preferences.getString("pluginAiPreset", "OpenRouter") ?: "OpenRouter"
        set(value) {
            preferences.edit().putString("pluginAiPreset", value.trim()).apply()
        }

    @JvmStatic
    var pluginAiBaseUrl: String
        get() = preferences.getString("pluginAiBaseUrl", "https://openrouter.ai/api/v1") ?: "https://openrouter.ai/api/v1"
        set(value) {
            preferences.edit().putString("pluginAiBaseUrl", value.trim().trimEnd('/')).apply()
        }

    @JvmStatic
    var pluginAiApiKey: String
        get() = preferences.getString("pluginAiApiKey", "") ?: ""
        set(value) {
            preferences.edit().putString("pluginAiApiKey", value.trim()).apply()
        }

    @JvmStatic
    var pluginAiModel: String
        get() = preferences.getString("pluginAiModel", "openai/gpt-4o-mini") ?: "openai/gpt-4o-mini"
        set(value) {
            preferences.edit().putString("pluginAiModel", value.trim()).apply()
        }

    @JvmStatic
    var otaRepo: String
        get() = preferences.getString("otaRepo", "DrovoseKMark/tg-mod") ?: "DrovoseKMark/tg-mod"
        set(value) {
            val cleaned = value.trim().ifEmpty { "DrovoseKMark/tg-mod" }
            preferences.edit().putString("otaRepo", cleaned).apply()
        }

    @JvmStatic
    var otaToken: String
        get() = preferences.getString("otaToken", "") ?: ""
        set(value) {
            preferences.edit().putString("otaToken", value.trim()).apply()
        }

    @JvmStatic
    var autoCheckOta: Boolean
        get() = preferences.getBoolean("autoCheckOta", true)
        set(value) {
            preferences.edit().putBoolean("autoCheckOta", value).apply()
        }

    @JvmStatic
    var vpnEnabled: Boolean
        get() = preferences.getBoolean("vpnEnabled", false)
        set(value) {
            preferences.edit().putBoolean("vpnEnabled", value).apply()
        }

    @JvmStatic
    var vpnSubUrl: String
        get() = preferences.getString("vpnSubUrl", "") ?: ""
        set(value) {
            preferences.edit().putString("vpnSubUrl", value.trim()).apply()
        }

    @JvmStatic
    var vpnNodesJson: String
        get() = preferences.getString("vpnNodesJson", "") ?: ""
        set(value) {
            preferences.edit().putString("vpnNodesJson", value).apply()
        }

    /** -1 = auto-select lowest latency reachable server; >= 0 = explicit index */
    @JvmStatic
    var vpnSelectedIndex: Int
        get() = preferences.getInt("vpnSelectedIndex", -1)
        set(value) {
            preferences.edit().putInt("vpnSelectedIndex", value).apply()
        }

    @JvmStatic
    var vpnRouteCalls: Boolean
        get() = preferences.getBoolean("vpnRouteCalls", true)
        set(value) {
            preferences.edit().putBoolean("vpnRouteCalls", value).apply()
        }

    @JvmStatic
    var vpnForceTcpCalls: Boolean
        get() = preferences.getBoolean("vpnForceTcpCalls", false)
        set(value) {
            preferences.edit().putBoolean("vpnForceTcpCalls", value).apply()
        }

    @JvmStatic
    var vpnAutoOnlyWhenBlocked: Boolean
        get() = preferences.getBoolean("vpnAutoOnlyWhenBlocked", false)
        set(value) {
            preferences.edit().putBoolean("vpnAutoOnlyWhenBlocked", value).apply()
        }

    @JvmStatic
    var vpnAutoFailover: Boolean
        get() = preferences.getBoolean("vpnAutoFailover", true)
        set(value) {
            preferences.edit().putBoolean("vpnAutoFailover", value).apply()
        }

    @JvmStatic
    var vpnLastNodeName: String
        get() = preferences.getString("vpnLastNodeName", "") ?: ""
        set(value) {
            preferences.edit().putString("vpnLastNodeName", value).apply()
        }

    /**
     * 0 = silent/minimal notification (default, no timer)
     * 1 = live notification updated every 60 seconds
     * 2 = eco notification updated every 15 minutes
     */
    @JvmStatic
    var vpnNotificationMode: Int
        get() = preferences.getInt("vpnNotificationMode", 0).coerceIn(0, 2)
        set(value) {
            preferences.edit().putInt("vpnNotificationMode", value.coerceIn(0, 2)).apply()
        }

    @JvmStatic
    var vpnOnlyKeepAlive: Boolean
        get() = preferences.getBoolean("vpnOnlyKeepAlive", false)
        set(value) {
            preferences.edit().putBoolean("vpnOnlyKeepAlive", value).apply()
        }

    @JvmStatic
    var quietHoursEnabled: Boolean
        get() = preferences.getBoolean("quietHoursEnabled", false)
        set(value) {
            preferences.edit().putBoolean("quietHoursEnabled", value).apply()
        }

    /** Minutes since midnight [0..1439], default 22:00 */
    @JvmStatic
    var quietHoursStartMinutes: Int
        get() = preferences.getInt("quietHoursStartMinutes", 22 * 60).coerceIn(0, 1439)
        set(value) {
            preferences.edit().putInt("quietHoursStartMinutes", value.coerceIn(0, 1439)).apply()
        }

    /** Minutes since midnight [0..1439], default 08:00 */
    @JvmStatic
    var quietHoursEndMinutes: Int
        get() = preferences.getInt("quietHoursEndMinutes", 8 * 60).coerceIn(0, 1439)
        set(value) {
            preferences.edit().putInt("quietHoursEndMinutes", value.coerceIn(0, 1439)).apply()
        }

    @JvmStatic
    var hideTopMenuButton: Boolean
        get() = preferences.getBoolean("hideTopMenuButton", true)
        set(value) {
            preferences.edit().putBoolean("hideTopMenuButton", value).apply()
        }

    /**
     * 0 = right of tabs
     * 1 = left of tabs
     * 2 = hidden
     */
    @JvmStatic
    var bottomSearchPosition: Int
        get() {
            if (!preferences.getBoolean("showBottomSearchButton", true)) return 2
            return preferences.getInt("bottomSearchPosition", 0).coerceIn(0, 2)
        }
        set(value) {
            val v = value.coerceIn(0, 2)
            preferences.edit()
                .putInt("bottomSearchPosition", v)
                .putBoolean("showBottomSearchButton", v != 2)
                .apply()
        }

    @JvmStatic
    var hideSettingsTab: Boolean
        get() = preferences.getBoolean("hideSettingsTab", false)
        set(value) {
            preferences.edit().putBoolean("hideSettingsTab", value).apply()
        }

    @JvmStatic
    var hideProfileTab: Boolean
        get() = preferences.getBoolean("hideProfileTab", false)
        set(value) {
            preferences.edit().putBoolean("hideProfileTab", value).apply()
        }

    /**
     * Comma-separated order of MainTabsActivity indices:
     * 0=CHATS, 1=CONTACTS, 2=SETTINGS, 3=CALLS, 4=PROFILE, 5=FEED
     */
    @JvmStatic
    var bottomTabsOrder: String
        get() = preferences.getString("bottomTabsOrder", "0,5,1,2,3,4") ?: "0,5,1,2,3,4"
        set(value) {
            preferences.edit().putString("bottomTabsOrder", value).apply()
        }

    @JvmStatic
    fun getBottomTabsOrderArray(): IntArray {
        val defaults = intArrayOf(0, 5, 1, 2, 3, 4)
        val result = ArrayList<Int>(6)
        bottomTabsOrder.split(',').forEach { token ->
            val id = token.trim().toIntOrNull()
            if (id != null && id in 0..5 && !result.contains(id)) {
                result.add(id)
            }
        }
        for (d in defaults) {
            if (!result.contains(d)) result.add(d)
        }
        return result.toIntArray()
    }

    @JvmStatic
    fun setBottomTabsOrderList(order: List<Int>) {
        val cleaned = ArrayList<Int>(6)
        for (id in order) {
            if (id in 0..5 && !cleaned.contains(id)) cleaned.add(id)
        }
        for (d in intArrayOf(0, 5, 1, 2, 3, 4)) {
            if (!cleaned.contains(d)) cleaned.add(d)
        }
        bottomTabsOrder = cleaned.joinToString(",")
    }

    @JvmStatic
    fun resetUiCustomization() {
        preferences.edit()
            .putString("bottomTabsOrder", "0,5,1,2,3,4")
            .putBoolean("hideSettingsTab", false)
            .putBoolean("hideProfileTab", false)
            .putBoolean("hideTopMenuButton", true)
            .putBoolean("showBottomSearchButton", true)
            .putInt("bottomSearchPosition", 0)
            .apply()
    }

    @JvmStatic
    var showBottomSearchButton: Boolean
        get() = preferences.getBoolean("showBottomSearchButton", true)
        set(value) {
            preferences.edit().putBoolean("showBottomSearchButton", value).apply()
        }

    @JvmStatic
    fun formatMinutesHHmm(totalMinutes: Int): String {
        val m = totalMinutes.coerceIn(0, 1439)
        val h = m / 60
        val min = m % 60
        return String.format(java.util.Locale.US, "%02d:%02d", h, min)
    }

    @JvmStatic
    fun isInQuietHoursNow(): Boolean {
        if (!quietHoursEnabled) return false
        if (!org.telegram.messenger.ApplicationLoader.mainInterfacePaused) return false
        val start = quietHoursStartMinutes
        val end = quietHoursEndMinutes
        if (start == end) return false
        val cal = java.util.Calendar.getInstance()
        val nowMin = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        return if (start < end) {
            nowMin in start until end
        } else {
            nowMin >= start || nowMin < end
        }
    }

    @JvmStatic
    fun getNextQuietHoursBoundaryMs(): Long {
        val start = quietHoursStartMinutes
        val end = quietHoursEndMinutes
        val targetMin = if (isInQuietHoursNow()) end else start
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        cal.set(java.util.Calendar.HOUR_OF_DAY, targetMin / 60)
        cal.set(java.util.Calendar.MINUTE, targetMin % 60)
        if (cal.timeInMillis <= System.currentTimeMillis() + 5_000L) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    @JvmStatic
    var vpnUserAgentIndex: Int
        get() = preferences.getInt("vpnUserAgentIndex", 0)
        set(value) {
            preferences.edit().putInt("vpnUserAgentIndex", value).apply()
        }

    @JvmStatic
    fun getSelectedVpnUserAgentLabel(): String = when (vpnUserAgentIndex) {
        1 -> "INCY (Инси)"
        2 -> "Karing"
        3 -> "NekoBox"
        4 -> "v2rayNG"
        5 -> "Hiddify"
        6 -> "Clash Meta"
        7 -> "exitFy"
        else -> "Happ"
    }

    @JvmStatic
    fun getSelectedVpnUserAgentValue(): String = when (vpnUserAgentIndex) {
        1 -> "INCY/1.0 (Android)"
        2 -> "Karing/1.0.28"
        3 -> "NekoBox/Android/1.3.8 (Prefer ClashMeta Format)"
        4 -> "v2rayNG/1.8.29"
        5 -> "HiddifyNext/2.0.5 (android)"
        6 -> "ClashMetaForAndroid/2.11.0"
        7 -> "exitFy/4.0"
        else -> "Happ/5.2.0/android"
    }

    @JvmStatic
    fun getLocalName(id: Long): String? {
        if (id == 0L) return null
        val v = preferences.getString("local_name_$id", null)
        return if (v.isNullOrBlank()) null else v
    }

    @JvmStatic
    fun setLocalName(id: Long, name: String?) {
        if (id == 0L) return
        val editor = preferences.edit()
        if (name.isNullOrBlank()) {
            editor.remove("local_name_$id")
        } else {
            editor.putString("local_name_$id", name.trim())
        }
        editor.apply()
    }

    @JvmStatic
    fun getMuteUntilMs(dialogId: Long): Long {
        if (dialogId == 0L) return 0L
        return preferences.getLong("mute_until_$dialogId", 0L)
    }

    @JvmStatic
    fun setMuteUntilMs(dialogId: Long, untilMs: Long) {
        if (dialogId == 0L) return
        val editor = preferences.edit()
        if (untilMs <= 0L) {
            editor.remove("mute_until_$dialogId")
        } else {
            editor.putLong("mute_until_$dialogId", untilMs)
        }
        editor.apply()
    }

    @JvmStatic
    fun isPeerMuted(dialogId: Long): Boolean {
        val until = getMuteUntilMs(dialogId)
        if (until <= 0L) return false
        if (System.currentTimeMillis() >= until) {
            setMuteUntilMs(dialogId, 0L)
            return false
        }
        return true
    }

    fun getBoolean(key: String, defaultValue: Boolean = false): Boolean =
        preferences.getBoolean(key, defaultValue)

    fun putBoolean(key: String, value: Boolean) {
        preferences.edit().putBoolean(key, value).apply()
    }

    fun getString(key: String, defaultValue: String = ""): String =
        preferences.getString(key, defaultValue) ?: defaultValue

    fun putString(key: String, value: String) {
        preferences.edit().putString(key, value).apply()
    }
}