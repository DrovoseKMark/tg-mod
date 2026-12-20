package com.exteragram.messenger.backup

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.ui.ActionBar.INavigationLayout
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AyuSettingsTransfer {
    const val REQUEST_IMPORT_SETTINGS = 9472

    private val EXCLUDED_KEYS = setOf(
        "otaToken",
        "vpnSubUrl",
        "vpnNodesJson",
        "authKey",
        "authKeyId",
        "sessionId"
    )

    private fun writePrefsToJson(prefsName: String): JsonObject {
        val ctx = ApplicationLoader.applicationContext
        val prefs = ctx.getSharedPreferences(prefsName, Activity.MODE_PRIVATE)
        val root = JsonObject()
        for ((key, value) in prefs.all) {
            if (value == null || EXCLUDED_KEYS.contains(key)) continue
            val entry = JsonObject()
            when (value) {
                is Boolean -> {
                    entry.addProperty("t", "b")
                    entry.addProperty("v", value)
                }
                is Int -> {
                    entry.addProperty("t", "i")
                    entry.addProperty("v", value)
                }
                is Long -> {
                    entry.addProperty("t", "l")
                    entry.addProperty("v", value)
                }
                is Float -> {
                    entry.addProperty("t", "f")
                    entry.addProperty("v", value)
                }
                is String -> {
                    entry.addProperty("t", "s")
                    entry.addProperty("v", value)
                }
                is Set<*> -> {
                    val arr = JsonArray()
                    value.forEach { item ->
                        if (item is String) arr.add(item)
                    }
                    entry.addProperty("t", "ss")
                    entry.add("v", arr)
                }
            }
            if (entry.has("t")) {
                root.add(key, entry)
            }
        }
        return root
    }

    private fun readJsonIntoPrefs(prefsName: String, obj: JsonObject): Int {
        val ctx = ApplicationLoader.applicationContext
        val editor = ctx.getSharedPreferences(prefsName, Activity.MODE_PRIVATE).edit()
        var count = 0
        for ((key, elem) in obj.entrySet()) {
            if (EXCLUDED_KEYS.contains(key)) continue
            try {
                if (elem.isJsonObject) {
                    val entry = elem.asJsonObject
                    val t = entry.get("t")?.asString ?: continue
                    val v = entry.get("v") ?: continue
                    when (t) {
                        "b" -> { editor.putBoolean(key, v.asBoolean); count++ }
                        "i" -> { editor.putInt(key, v.asInt); count++ }
                        "l" -> { editor.putLong(key, v.asLong); count++ }
                        "f" -> { editor.putFloat(key, v.asFloat); count++ }
                        "s" -> { editor.putString(key, v.asString); count++ }
                        "ss" -> {
                            val set = HashSet<String>()
                            v.asJsonArray.forEach { item ->
                                if (item.isJsonPrimitive) set.add(item.asString)
                            }
                            editor.putStringSet(key, set)
                            count++
                        }
                    }
                } else if (elem.isJsonPrimitive) {
                    // Support flat AyuGram JSON export maps
                    val prim = elem.asJsonPrimitive
                    when {
                        prim.isBoolean -> { editor.putBoolean(key, prim.asBoolean); count++ }
                        prim.isNumber -> {
                            val numStr = prim.asString
                            if (numStr.contains('.') || numStr.contains('e') || numStr.contains('E')) {
                                editor.putFloat(key, prim.asFloat)
                            } else {
                                val lv = prim.asLong
                                if (lv in Int.MIN_VALUE..Int.MAX_VALUE) {
                                    editor.putInt(key, lv.toInt())
                                } else {
                                    editor.putLong(key, lv)
                                }
                            }
                            count++
                        }
                        prim.isString -> { editor.putString(key, prim.asString); count++ }
                    }
                }
            } catch (e: Throwable) {
                FileLog.e("AyuSettingsTransfer skip key=$key", e)
            }
        }
        editor.apply()
        return count
    }

    @JvmStatic
    fun exportAndShare(activity: Activity): Boolean {
        return try {
            val bundle = JsonObject()
            bundle.addProperty("format", "drawgram-backup-v1")
            bundle.addProperty("exportedAt", System.currentTimeMillis())
            bundle.add("ayuconfig", writePrefsToJson("ayuconfig"))
            bundle.add("tgconfig", writePrefsToJson("tgconfig"))

            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
            val outDir = File(activity.cacheDir, "backups")
            if (!outDir.exists()) outDir.mkdirs()
            val outFile = File(outDir, "drawgram-ayu-settings-$stamp.json")
            outFile.writeText(
                GsonBuilder().setPrettyPrinting().create().toJson(bundle),
                StandardCharsets.UTF_8
            )

            val uri = FileProvider.getUriForFile(
                activity,
                ApplicationLoader.getApplicationId() + ".provider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "DrawGram / AyuGram settings backup")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(Intent.createChooser(shareIntent, "Сохранить бэкап настроек"))
            true
        } catch (e: Throwable) {
            FileLog.e("AyuSettingsTransfer export failed", e)
            false
        }
    }

    @JvmStatic
    fun handleImportUri(
        activity: Activity,
        parentLayout: INavigationLayout?,
        uri: Uri
    ): String {
        return try {
            val fileName = getDisplayName(activity, uri).lowercase(Locale.ROOT)
            val tempFile = File(activity.cacheDir, if (fileName.endsWith(".extera")) "import_temp.extera" else "import_temp.json")
            activity.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output -> input.copyTo(output) }
            } ?: return "Не удалось открыть выбранный файл"

            if (fileName.endsWith(".extera")) {
                PreferencesUtils.getInstance().importSettings(tempFile, activity, parentLayout)
                return "Запущен импорт настроек exteraGram (.extera)"
            }

            val text = tempFile.readText(StandardCharsets.UTF_8)
            val parsed = JsonParser.parseString(text)
            if (!parsed.isJsonObject) {
                return "Файл не является JSON-бэкапом настроек"
            }
            val root = parsed.asJsonObject
            var imported = 0
            if (root.has("ayuconfig") && root.get("ayuconfig").isJsonObject) {
                imported += readJsonIntoPrefs("ayuconfig", root.getAsJsonObject("ayuconfig"))
            }
            if (root.has("tgconfig") && root.get("tgconfig").isJsonObject) {
                imported += readJsonIntoPrefs("tgconfig", root.getAsJsonObject("tgconfig"))
            }
            if (imported == 0) {
                // Fallback: flat AyuGram JSON export
                imported = readJsonIntoPrefs("ayuconfig", root)
            }
            if (imported > 0) {
                "Импортировано $imported настроек (перезапустите DrawGram для применения всех опций AyuGram)"
            } else {
                "Подходящих настроек в файле не найдено"
            }
        } catch (e: Throwable) {
            FileLog.e("AyuSettingsTransfer import failed", e)
            "Ошибка импорта: ${e.message ?: "неизвестная ошибка"}"
        }
    }

    private fun getDisplayName(activity: Activity, uri: Uri): String {
        return try {
            activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) ?: "" else ""
            } ?: (uri.lastPathSegment ?: "")
        } catch (_: Throwable) {
            uri.lastPathSegment ?: ""
        }
    }
}