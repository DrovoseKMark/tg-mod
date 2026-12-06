package com.exteragram.messenger.preferences

import android.app.Activity
import android.content.SharedPreferences
import org.telegram.messenger.ApplicationLoader

/**
 * Configuration holder for the user's custom "TG" settings section.
 * Add new preferences here and expose them in [TgPreferencesActivity].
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
