package com.exteragram.messenger.preferences

import android.app.Activity
import android.content.SharedPreferences
import com.exteragram.messenger.ExteraConfig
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
        get() = preferences.getBoolean("maxRoundVideoQuality", true)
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
        get() = preferences.getBoolean("unlimitedRoundVideoDuration", true)
        set(value) {
            preferences.edit().putBoolean("unlimitedRoundVideoDuration", value).apply()
        }

    @JvmStatic
    var seamlessCameraSwitch: Boolean
        get() = preferences.getBoolean("seamlessCameraSwitch", true)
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
        get() = preferences.getBoolean("hideArchive", ExteraConfig.getHideArchiveFolder())
        set(value) {
            preferences.edit().putBoolean("hideArchive", value).apply()
            ExteraConfig.setHideArchiveFolder(value)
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
    var spoofDeviceModel: String
        get() = preferences.getString("spoofDeviceModel", "") ?: ""
        set(value) {
            preferences.edit().putString("spoofDeviceModel", value.trim()).apply()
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
