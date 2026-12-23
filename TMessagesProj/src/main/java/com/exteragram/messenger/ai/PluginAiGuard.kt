package com.exteragram.messenger.ai

import com.exteragram.messenger.preferences.TgConfig
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object PluginAiGuard {
    data class ProviderPreset(val name: String, val baseUrl: String, val defaultModel: String)

    @JvmField
    val PRESETS = listOf(
        ProviderPreset("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
        ProviderPreset("OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini"),
        ProviderPreset("Gemini (OpenAI API)", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash"),
        ProviderPreset("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat"),
        ProviderPreset("Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
        ProviderPreset("Ollama / Local", "http://127.0.0.1:11434/v1", "qwen2.5-coder:7b"),
        ProviderPreset("Custom", "", "")
    )

    private val executor = Executors.newSingleThreadExecutor()

    interface Callback {
        fun onSuccess(result: String)
        fun onError(error: String)
    }

    @JvmStatic
    fun analyzePlugin(code: String, description: String, callback: Callback) {
        val system = "Ты аудитор безопасности Python-плагинов для Telegram (exteraGram/DrawGram). " +
            "Проанализируй описание и исходный код. Проверь скрытые сетевые запросы, кражу сессии/токенов, " +
            "доступ к файлам, exec/eval/subprocess, обфускацию (base64/zlib/marshal). " +
            "Ответь кратко на русском:\n" +
            "1. Вердикт: БЕЗОПАСНО / ОСТОРОЖНО / ОПАСНО\n" +
            "2. Найденные риски (или «Критичных рисков не найдено»)\n" +
            "3. Рекомендация: можно ли ставить плагин."
        val user = "Описание плагина:\n$description\n\nКод плагина:\n```python\n${code.take(40000)}\n```"
        requestChat(system, user, callback)
    }

    @JvmStatic
    fun rewritePluginSafely(code: String, description: String, callback: Callback) {
        val system = "Ты разработчик безопасных Python-плагинов для exteraGram/DrawGram. " +
            "На основе описания и исходного кода перепиши плагин с нуля: сохрани только заявленную полезную " +
            "функциональность, полностью удали любые опасные, скрытые или подозрительные вызовы " +
            "(кража данных, лишние запросы, exec/eval/obfuscation, subprocess). " +
            "Верни ТОЛЬКО готовый чистый Python-код без пояснений и без markdown-обёртки."
        val user = "Описание:\n$description\n\nИсходный код:\n```python\n${code.take(40000)}\n```"
        requestChat(system, user, object : Callback {
            override fun onSuccess(result: String) {
                val cleaned = result
                    .removePrefix("```python").removePrefix("```py").removePrefix("```")
                    .removeSuffix("```").trim()
                callback.onSuccess(cleaned)
            }

            override fun onError(error: String) = callback.onError(error)
        })
    }

    private fun requestChat(systemPrompt: String, userPrompt: String, callback: Callback) {
        val baseUrl = TgConfig.pluginAiBaseUrl.trimEnd('/')
        val model = TgConfig.pluginAiModel
        val apiKey = TgConfig.pluginAiApiKey
        if (baseUrl.isEmpty() || model.isEmpty()) {
            AndroidUtilities.runOnUIThread {
                callback.onError("Не указан Base URL или модель ИИ в настройках DrawGram.")
            }
            return
        }
        executor.execute {
            var conn: HttpURLConnection? = null
            try {
                val endpoint = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
                conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20000
                    readTimeout = 90000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    if (apiKey.isNotEmpty()) {
                        setRequestProperty("Authorization", "Bearer $apiKey")
                    }
                }
                val messages = JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", systemPrompt))
                    put(JSONObject().put("role", "user").put("content", userPrompt))
                }
                val body = JSONObject()
                    .put("model", model)
                    .put("messages", messages)
                    .put("temperature", 0.2)
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                    it.write(body.toString())
                }
                val status = conn.responseCode
                val stream = if (status in 200..299) conn.inputStream else conn.errorStream
                val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
                if (status !in 200..299) {
                    AndroidUtilities.runOnUIThread {
                        callback.onError("Ошибка HTTP $status: ${text.take(300)}")
                    }
                    return@execute
                }
                val json = JSONObject(text)
                val content = json
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                AndroidUtilities.runOnUIThread { callback.onSuccess(content.trim()) }
            } catch (e: Exception) {
                AndroidUtilities.runOnUIThread {
                    callback.onError(e.message ?: "Неизвестная ошибка запроса к ИИ")
                }
            } finally {
                conn?.disconnect()
            }
        }
    }
}