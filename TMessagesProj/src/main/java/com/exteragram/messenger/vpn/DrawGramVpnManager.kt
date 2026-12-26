package com.exteragram.messenger.vpn

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.util.Base64
import com.exteragram.messenger.preferences.TgConfig
import com.exteragram.messenger.updater.DrawGramPatchBridge
import io.nekohasekai.libbox.BridgeOptions
import io.nekohasekai.libbox.BridgeSession
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.ConnectionOwner
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.LocalDNSTransport
import io.nekohasekai.libbox.NeighborUpdateListener
import io.nekohasekai.libbox.NetworkInterface
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.Notification
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.PlatformUser
import io.nekohasekai.libbox.SetupOptions
import io.nekohasekai.libbox.ShellSession
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.SystemProxyStatus
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.BuildVars
import org.telegram.messenger.FileLog
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.voip.Instance
import org.telegram.tgnet.ConnectionsManager
import org.telegram.utils.proxy.ProxySettings
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Embedded in-process VLESS VPN backed by sing-box (libbox.aar).
 * Exposes a local SOCKS5+UDP proxy on 127.0.0.1:<port> without acquiring Android VpnService,
 * and routes Telegram MTProto, VoIP calls, login flows, and OTA downloads through it.
 */
object DrawGramVpnManager {

    data class VlessNode(
        val name: String,
        val uuid: String,
        val server: String,
        val port: Int,
        val flow: String = "",
        val security: String = "none",
        val sni: String = "",
        val fingerprint: String = "",
        val publicKey: String = "",
        val shortId: String = "",
        val transportType: String = "tcp",
        val path: String = "",
        val host: String = "",
        val serviceName: String = "",
        val alpn: List<String> = emptyList(),
        val allowInsecure: Boolean = false,
        val rawUri: String = "",
        val protocol: String = "vless",
        val password: String = "",
        val obfsType: String = "",
        val obfsPassword: String = "",
        val rawOutboundJson: String = ""
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("name", name)
            put("uuid", uuid)
            put("server", server)
            put("port", port)
            put("flow", flow)
            put("security", security)
            put("sni", sni)
            put("fp", fingerprint)
            put("pbk", publicKey)
            put("sid", shortId)
            put("type", transportType)
            put("path", path)
            put("host", host)
            put("serviceName", serviceName)
            put("alpn", JSONArray(alpn))
            put("allowInsecure", allowInsecure)
            put("rawUri", rawUri)
            put("protocol", protocol)
            put("password", password)
            put("obfsType", obfsType)
            put("obfsPassword", obfsPassword)
            put("rawOutboundJson", rawOutboundJson)
        }

        companion object {
            fun fromJson(obj: JSONObject): VlessNode? {
                val protocol = obj.optString("protocol", "vless")
                val uuid = obj.optString("uuid", "")
                val password = obj.optString("password", "")
                val rawOutboundJson = obj.optString("rawOutboundJson", "")
                val server = obj.optString("server", "")
                val port = obj.optInt("port", 0)
                val isTgProxy = protocol == "webproxy" || protocol == "mtproto" || protocol == "socks5"
                if (!isTgProxy && rawOutboundJson.isEmpty() && (server.isEmpty() || port !in 1..65535)) return null
                if (isTgProxy && obj.optString("rawUri", "").isEmpty()) return null
                if (protocol == "vless" && uuid.isEmpty() && rawOutboundJson.isEmpty()) return null
                val alpnArr = obj.optJSONArray("alpn")
                val alpnList = ArrayList<String>()
                if (alpnArr != null) {
                    for (i in 0 until alpnArr.length()) {
                        val s = alpnArr.optString(i, "").trim()
                        if (s.isNotEmpty()) alpnList.add(s)
                    }
                }
                return VlessNode(
                    name = obj.optString("name", "$server:$port"),
                    uuid = uuid,
                    server = server,
                    port = port,
                    flow = obj.optString("flow", ""),
                    security = obj.optString("security", "none"),
                    sni = obj.optString("sni", ""),
                    fingerprint = obj.optString("fp", ""),
                    publicKey = obj.optString("pbk", ""),
                    shortId = obj.optString("sid", ""),
                    transportType = obj.optString("type", "tcp"),
                    path = obj.optString("path", ""),
                    host = obj.optString("host", ""),
                    serviceName = obj.optString("serviceName", ""),
                    alpn = alpnList,
                    allowInsecure = obj.optBoolean("allowInsecure", false),
                    rawUri = obj.optString("rawUri", ""),
                    protocol = protocol,
                    password = password,
                    obfsType = obj.optString("obfsType", ""),
                    obfsPassword = obj.optString("obfsPassword", ""),
                    rawOutboundJson = rawOutboundJson
                )
            }
        }
    }

    private const val PREF_VPN_PROXY_TAG = "drawgram_vpn_active"

    private val executor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "DrawGram-singbox").apply { isDaemon = true }
    }
    private val setupDone = AtomicBoolean(false)

    @Volatile
    private var commandServer: CommandServer? = null

    @Volatile
    var socksPort: Int = 0
        private set

    @Volatile
    var running: Boolean = false
        private set

    @Volatile
    var connecting: Boolean = false
        private set

    @Volatile
    var activeNodeName: String = ""
        private set

    @Volatile
    var lastError: String = ""
        private set

    @Volatile
    var lastLatencyMs: Int = -1
        private set

    @Volatile
    private var monitorFuture: ScheduledFuture<*>? = null

    @Volatile
    private var watchdogFuture: ScheduledFuture<*>? = null

    @JvmStatic
    fun isRunning(): Boolean = running

    @JvmStatic
    fun isConnecting(): Boolean = connecting

    @JvmStatic
    fun getStatusSummary(): String {
        if (!TgConfig.vpnEnabled) {
            return "Выключен"
        }
        if (connecting) {
            return "Подключение..."
        }
        if (running) {
            val label = activeNodeName.ifEmpty { TgConfig.vpnLastNodeName.ifEmpty { "VPN / Прокси" } }
            val ping = if (lastLatencyMs > 0) " (${lastLatencyMs} мс)" else ""
            return "Подключён: $label$ping"
        }
        if (lastError.isNotEmpty()) {
            return "Ошибка: $lastError"
        }
        if (getCachedNodes().isEmpty() && TgConfig.vpnSubUrl.isEmpty() && TgConfig.vpnFreeChannel.isEmpty()) {
            return "Добавьте подписку, канал или vless://"
        }
        return "Готов к запуску"
    }

    @JvmStatic
    fun startOnLaunchIfEnabled() {
        if (!TgConfig.vpnEnabled) {
            executor.execute { clearTelegramProxyIfVpnOwned() }
            return
        }
        if (running || connecting) return
        if (TgConfig.vpnSubUrl.isEmpty() && getCachedNodes().isEmpty() && TgConfig.vpnFreeChannel.isNotEmpty()) {
            refreshSubscriptionAndPingAsync(TgConfig.vpnFreeChannel, true, saveAsSubUrl = false) { _, _, _ -> }
            return
        }
        if (TgConfig.vpnSubUrl.isEmpty() && getCachedNodes().isEmpty()) {
            executor.execute { clearTelegramProxyIfVpnOwned() }
            return
        }
        startOrRestartAsync(forceRefreshSub = false, onComplete = null)
    }

    @JvmStatic
    fun startOrRestartAsync(forceRefreshSub: Boolean, onComplete: ((Boolean, String) -> Unit)? = null) {
        if (!TgConfig.vpnEnabled) {
            stopAsync {
                onComplete?.invoke(false, "VPN выключен")
            }
            return
        }
        connecting = true
        lastError = ""
        scheduleWatchdogLoop()
        AndroidUtilities.runOnUIThread { ApplicationLoader.startPushService() }
        executor.execute {
            val ok = startOrRestartInternal(forceRefreshSub)
            connecting = false
            val msg = if (ok) getStatusSummary() else lastError.ifEmpty { "Не удалось запустить VPN" }
            if (onComplete != null) {
                AndroidUtilities.runOnUIThread { onComplete(ok, msg) }
            }
            AndroidUtilities.runOnUIThread {
                ApplicationLoader.startPushService()
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged)
            }
        }
    }

    @JvmStatic
    fun stopAsync(onComplete: (() -> Unit)? = null) {
        executor.execute {
            stopInternal(clearTelegramProxy = true)
            connecting = false
            if (onComplete != null) {
                AndroidUtilities.runOnUIThread { onComplete() }
            }
            AndroidUtilities.runOnUIThread {
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged)
            }
        }
    }

    @JvmStatic
    fun getActiveJavaProxy(): Proxy {
        val port = socksPort
        if (running && port > 0) {
            return Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port))
        }
        return Proxy.NO_PROXY
    }

    @JvmStatic
    fun getActiveVoipProxy(): Instance.Proxy? {
        val port = socksPort
        if (running && port > 0 && TgConfig.vpnRouteCalls) {
            return Instance.Proxy("127.0.0.1", port, "", "")
        }
        return null
    }

    @JvmStatic
    fun getCachedNodes(): List<VlessNode> {
        val json = TgConfig.vpnNodesJson
        if (json.isNotEmpty()) {
            try {
                val arr = JSONArray(json)
                val list = ArrayList<VlessNode>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    VlessNode.fromJson(obj)?.let { list.add(it) }
                }
                val valid = list.filter { isValidVpnNode(it) }
                if (valid.isNotEmpty()) return valid
            } catch (e: Throwable) {
                FileLog.e("DrawGramVpnManager getCachedNodes failed", e)
            }
        }
        val raw = TgConfig.vpnSubUrl
        if (raw.contains("vless://", ignoreCase = true)) {
            val parsed = parseNodesFromText(raw).filter { isValidVpnNode(it) }
            if (parsed.isNotEmpty()) {
                saveNodes(parsed)
                return parsed
            }
        }
        return emptyList()
    }

    @JvmStatic
    fun refreshSubscriptionAndPingAsync(
        inputText: String,
        enableVpn: Boolean,
        saveAsSubUrl: Boolean = true,
        callback: ((Boolean, List<Pair<VlessNode, Int>>, String) -> Unit)
    ) {
        executor.execute {
            try {
                val trimmed = inputText.trim()
                val sourceInput = if (trimmed.isNotEmpty()) {
                    if (saveAsSubUrl) {
                        TgConfig.vpnSubUrl = trimmed
                    }
                    trimmed
                } else {
                    TgConfig.vpnSubUrl.ifEmpty { TgConfig.vpnFreeChannel }
                }
                val fetched = fetchOrParseAllNodes(sourceInput)
                if (fetched.isEmpty()) {
                    AndroidUtilities.runOnUIThread {
                        callback(false, emptyList(), "Не найдено ни одного WEB/MTProto/VLESS прокси по ссылке или тексту")
                    }
                    return@execute
                }
                saveNodes(fetched)
                val pinged = ArrayList<Pair<VlessNode, Int>>(fetched.size)
                var webCount = 0
                var mtpCount = 0
                var vlessCount = 0
                for (node in fetched) {
                    when (node.protocol) {
                        "webproxy" -> webCount++
                        "mtproto", "socks5" -> mtpCount++
                        else -> vlessCount++
                    }
                    val host = node.server.substringBefore('/')
                    val port = if (node.protocol == "webproxy" && node.port <= 0) 443 else node.port
                    val latency = measureTcpLatency(host, port, 2000)
                    pinged.add(node to latency)
                }
                if (enableVpn) {
                    TgConfig.vpnEnabled = true
                    startOrRestartInternal(forceRefreshSub = false)
                }
                val details = "WEB: $webCount, MTProto: $mtpCount, VLESS: $vlessCount"
                AndroidUtilities.runOnUIThread {
                    callback(true, pinged, "Загружено: ${fetched.size} ($details)")
                }
            } catch (e: Throwable) {
                FileLog.e("DrawGramVpnManager refresh failed", e)
                val err = e.message ?: e.javaClass.simpleName
                AndroidUtilities.runOnUIThread {
                    callback(false, emptyList(), "Ошибка загрузки подписки: $err")
                }
            }
        }
    }

    @JvmStatic
    fun parseNodesFromText(rawText: String): List<VlessNode> {
        if (rawText.isBlank()) return emptyList()
        val direct = parseAnySupportedText(rawText)
        if (direct.isNotEmpty()) return direct

        // Strip #profile-title / #subscription-userinfo header lines before Base64 decoding
        val nonCommentLines = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .joinToString("")
        val cleaned = nonCommentLines.replace(" ", "")
        val normalizedB64 = cleaned.replace('-', '+').replace('_', '/')
        val padded = when (normalizedB64.length % 4) {
            2 -> "$normalizedB64=="
            3 -> "$normalizedB64="
            else -> normalizedB64
        }
        val candidates = listOf(rawText.trim(), nonCommentLines, cleaned, normalizedB64, padded)
        for (candidate in candidates) {
            for (flags in intArrayOf(Base64.DEFAULT, Base64.NO_WRAP, Base64.URL_SAFE)) {
                try {
                    val decoded = String(Base64.decode(candidate, flags), StandardCharsets.UTF_8)
                    val parsed = parseAnySupportedText(decoded)
                    if (parsed.isNotEmpty()) return parsed
                } catch (_: Throwable) {
                }
            }
        }
        return emptyList()
    }

    private fun parseAnySupportedText(text: String): List<VlessNode> {
        val trimmed = text.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val jsonNodes = parseSingBoxJsonOutbounds(trimmed)
            if (jsonNodes.isNotEmpty()) return jsonNodes
        }
        if (trimmed.contains("\nproxies:") || trimmed.startsWith("proxies:")) {
            val yamlNodes = parseClashYamlProxies(trimmed)
            if (yamlNodes.isNotEmpty()) return yamlNodes
        }
        return parseUriLines(trimmed)
    }

    private fun parseClashYamlProxies(yamlText: String): List<VlessNode> {
        val result = ArrayList<VlessNode>()
        var inProxies = false
        var current = HashMap<String, String>()
        fun flushCurrent() {
            if (current.isEmpty()) return
            val type = current["type"]?.lowercase().orEmpty()
            val server = current["server"].orEmpty()
            val port = current["port"]?.toIntOrNull() ?: 0
            val name = current["name"].orEmpty().ifEmpty { "$server:$port" }
            if (server.isNotEmpty() && port in 1..65535) {
                when (type) {
                    "vless" -> {
                        val uuid = current["uuid"].orEmpty()
                        if (uuid.isNotEmpty()) {
                            val sec = if (current["public-key"] != null) "reality" else if (current["tls"] == "true") "tls" else "none"
                            result.add(
                                VlessNode(
                                    name = name,
                                    uuid = uuid,
                                    server = server,
                                    port = port,
                                    flow = current["flow"].orEmpty(),
                                    security = sec,
                                    sni = current["servername"].orEmpty().ifEmpty { current["sni"].orEmpty() },
                                    fingerprint = current["client-fingerprint"].orEmpty(),
                                    publicKey = current["public-key"].orEmpty(),
                                    shortId = current["short-id"].orEmpty(),
                                    transportType = current["network"].orEmpty().lowercase().ifEmpty { "tcp" },
                                    path = current["path"].orEmpty(),
                                    host = current["host"].orEmpty(),
                                    allowInsecure = current["skip-cert-verify"] == "true",
                                    protocol = "vless"
                                )
                            )
                        }
                    }
                    "hysteria2" -> {
                        val pw = current["password"].orEmpty()
                        if (pw.isNotEmpty()) {
                            result.add(
                                VlessNode(
                                    name = name,
                                    uuid = "",
                                    server = server,
                                    port = port,
                                    security = "tls",
                                    sni = current["sni"].orEmpty().ifEmpty { server },
                                    allowInsecure = current["skip-cert-verify"] == "true",
                                    protocol = "hysteria2",
                                    password = pw,
                                    obfsType = current["obfs"].orEmpty(),
                                    obfsPassword = current["obfs-password"].orEmpty()
                                )
                            )
                        }
                    }
                    "trojan" -> {
                        val pw = current["password"].orEmpty()
                        if (pw.isNotEmpty()) {
                            result.add(
                                VlessNode(
                                    name = name,
                                    uuid = "",
                                    server = server,
                                    port = port,
                                    security = "tls",
                                    sni = current["sni"].orEmpty().ifEmpty { server },
                                    allowInsecure = current["skip-cert-verify"] == "true",
                                    protocol = "trojan",
                                    password = pw
                                )
                            )
                        }
                    }
                }
            }
            current = HashMap()
        }
        for (raw in yamlText.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            if (line == "proxies:") {
                inProxies = true
                continue
            }
            if (!inProxies) continue
            if (!raw.startsWith(" ") && !raw.startsWith("-") && line.endsWith(":")) {
                flushCurrent()
                break
            }
            if (line.startsWith("- {") && line.endsWith("}")) {
                flushCurrent()
                val inner = line.removePrefix("- {").removeSuffix("}")
                for (pair in inner.split(",")) {
                    val idx = pair.indexOf(':')
                    if (idx > 0) {
                        val k = pair.substring(0, idx).trim().trim('"', '\'')
                        val v = pair.substring(idx + 1).trim().trim('"', '\'')
                        current[k] = v
                    }
                }
                flushCurrent()
                continue
            }
            val clean = if (line.startsWith("- ")) {
                flushCurrent()
                line.removePrefix("- ").trim()
            } else {
                line
            }
            val idx = clean.indexOf(':')
            if (idx > 0) {
                val k = clean.substring(0, idx).trim().trim('"', '\'')
                val v = clean.substring(idx + 1).trim().trim('"', '\'')
                if (v.isNotEmpty()) current[k] = v
            }
        }
        flushCurrent()
        return result
    }

    private fun parseSingBoxJsonOutbounds(jsonText: String): List<VlessNode> {
        val result = ArrayList<VlessNode>()
        try {
            val outbounds: JSONArray = if (jsonText.startsWith("[")) {
                JSONArray(jsonText)
            } else {
                val root = JSONObject(jsonText)
                root.optJSONArray("outbounds") ?: return emptyList()
            }
            val supportedTypes = setOf("vless", "hysteria2", "trojan", "vmess", "shadowsocks")
            for (i in 0 until outbounds.length()) {
                val obj = outbounds.optJSONObject(i) ?: continue
                val type = obj.optString("type", "").lowercase()
                if (type !in supportedTypes) continue
                val server = obj.optString("server", "")
                val port = obj.optInt("server_port", 0)
                if (server.isEmpty() || port !in 1..65535) continue
                val tagName = obj.optString("tag", "$server:$port").ifEmpty { "$server:$port" }
                val clone = JSONObject(obj.toString())
                clone.put("tag", "vless-out")
                result.add(
                    VlessNode(
                        name = tagName,
                        uuid = obj.optString("uuid", ""),
                        server = server,
                        port = port,
                        protocol = type,
                        password = obj.optString("password", ""),
                        rawOutboundJson = clone.toString()
                    )
                )
            }
        } catch (_: Throwable) {
        }
        return result
    }

    private var lastFreeChannelRefreshMs: Long = 0L

    private fun parseUriLines(text: String): List<VlessNode> {
        val result = ArrayList<VlessNode>()
        val unescaped = text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
        val uriRegex = Regex("""(?:vless|hysteria2|hy2|trojan|vmess)://[^\s"'<>\\]+""", RegexOption.IGNORE_CASE)
        val matches = uriRegex.findAll(unescaped)
        for (match in matches) {
            val line = match.value.trim().trimEnd('.', ',', ';', ')')
            val parsed = when {
                line.startsWith("vless://", ignoreCase = true) -> parseSingleVlessUri(line)
                line.startsWith("hysteria2://", ignoreCase = true) || line.startsWith("hy2://", ignoreCase = true) ->
                    parseSingleHysteria2Uri(line)
                line.startsWith("trojan://", ignoreCase = true) -> parseSingleTrojanUri(line)
                line.startsWith("vmess://", ignoreCase = true) -> parseSingleVmessUri(line)
                else -> null
            }
            if (parsed != null && result.none { it.server == parsed.server && it.port == parsed.port && it.uuid == parsed.uuid && it.password == parsed.password }) {
                result.add(parsed)
            }
        }
        return result
    }

    private fun parseSingleHysteria2Uri(uriStr: String): VlessNode? {
        return try {
            val schemeEnd = uriStr.indexOf("://")
            val normalized = "https://" + uriStr.substring(schemeEnd + 3)
            val uri = Uri.parse(normalized)
            val password = URLDecoder.decode(uri.userInfo.orEmpty(), "UTF-8").trim()
            val server = uri.host?.trim().orEmpty()
            val port = if (uri.port in 1..65535) uri.port else 443
            if (password.isEmpty() || server.isEmpty()) return null
            val fragment = uri.encodedFragment
            val name = if (!fragment.isNullOrEmpty()) {
                URLDecoder.decode(fragment.replace("+", "%2B"), "UTF-8").trim()
            } else {
                "$server:$port"
            }
            fun qp(key: String): String = uri.getQueryParameter(key)?.trim().orEmpty()
            val insecure = qp("insecure").lowercase() in setOf("1", "true") ||
                qp("allowInsecure").lowercase() in setOf("1", "true")
            VlessNode(
                name = name.ifEmpty { "$server:$port" },
                uuid = "",
                server = server,
                port = port,
                security = "tls",
                sni = qp("sni").ifEmpty { server },
                allowInsecure = insecure,
                rawUri = uriStr,
                protocol = "hysteria2",
                password = password,
                obfsType = qp("obfs"),
                obfsPassword = qp("obfs-password")
            )
        } catch (e: Throwable) {
            FileLog.e("DrawGramVpnManager parseSingleHysteria2Uri failed", e)
            null
        }
    }

    private fun parseSingleTrojanUri(uriStr: String): VlessNode? {
        return try {
            val normalized = "https://" + uriStr.substring(9)
            val uri = Uri.parse(normalized)
            val password = URLDecoder.decode(uri.userInfo.orEmpty(), "UTF-8").trim()
            val server = uri.host?.trim().orEmpty()
            val port = if (uri.port in 1..65535) uri.port else 443
            if (password.isEmpty() || server.isEmpty()) return null
            val fragment = uri.encodedFragment
            val name = if (!fragment.isNullOrEmpty()) {
                URLDecoder.decode(fragment.replace("+", "%2B"), "UTF-8").trim()
            } else {
                "$server:$port"
            }
            fun qp(key: String): String = uri.getQueryParameter(key)?.trim().orEmpty()
            val insecure = qp("allowInsecure").lowercase() in setOf("1", "true") ||
                qp("insecure").lowercase() in setOf("1", "true")
            VlessNode(
                name = name.ifEmpty { "$server:$port" },
                uuid = "",
                server = server,
                port = port,
                security = qp("security").lowercase().ifEmpty { "tls" },
                sni = qp("sni").ifEmpty { qp("peer").ifEmpty { server } },
                fingerprint = qp("fp"),
                transportType = qp("type").lowercase().ifEmpty { "tcp" },
                path = qp("path"),
                host = qp("host"),
                serviceName = qp("serviceName"),
                allowInsecure = insecure,
                rawUri = uriStr,
                protocol = "trojan",
                password = password
            )
        } catch (e: Throwable) {
            FileLog.e("DrawGramVpnManager parseSingleTrojanUri failed", e)
            null
        }
    }

    private fun parseSingleVmessUri(uriStr: String): VlessNode? {
        return try {
            val b64 = uriStr.substring(8).trim().replace('-', '+').replace('_', '/')
            val padded = when (b64.length % 4) {
                2 -> "$b64=="
                3 -> "$b64="
                else -> b64
            }
            val json = JSONObject(String(Base64.decode(padded, Base64.DEFAULT), StandardCharsets.UTF_8))
            val server = json.optString("add", "").trim()
            val port = json.optString("port", "0").toIntOrNull() ?: json.optInt("port", 0)
            val uuid = json.optString("id", "").trim()
            if (server.isEmpty() || port !in 1..65535 || uuid.isEmpty()) return null
            val name = json.optString("ps", "$server:$port").ifEmpty { "$server:$port" }
            val net = json.optString("net", "tcp").lowercase().ifEmpty { "tcp" }
            val tls = json.optString("tls", "").lowercase()
            VlessNode(
                name = name,
                uuid = uuid,
                server = server,
                port = port,
                security = if (tls == "tls") "tls" else "none",
                sni = json.optString("sni", "").ifEmpty { json.optString("host", "") },
                fingerprint = json.optString("fp", ""),
                transportType = net,
                path = json.optString("path", ""),
                host = json.optString("host", ""),
                rawUri = uriStr,
                protocol = "vmess"
            )
        } catch (e: Throwable) {
            FileLog.e("DrawGramVpnManager parseSingleVmessUri failed", e)
            null
        }
    }

    private fun parseSingleVlessUri(uriStr: String): VlessNode? {
        return try {
            val normalized = "https://" + uriStr.substring(8)
            val uri = Uri.parse(normalized)
            val userInfo = uri.userInfo ?: return null
            val uuid = URLDecoder.decode(userInfo, "UTF-8").trim()
            val server = uri.host?.trim().orEmpty()
            val port = uri.port
            if (uuid.isEmpty() || server.isEmpty() || port !in 1..65535) return null

            val fragment = uri.encodedFragment
            val name = if (!fragment.isNullOrEmpty()) {
                URLDecoder.decode(fragment.replace("+", "%2B"), "UTF-8").trim()
            } else {
                "$server:$port"
            }

            fun qp(key: String): String = uri.getQueryParameter(key)?.trim().orEmpty()

            val rawFlow = qp("flow")
            val flow = if (rawFlow.equals("xtls-rprx-vision-udp443", ignoreCase = true)) {
                "xtls-rprx-vision"
            } else {
                rawFlow
            }
            val security = qp("security").lowercase().ifEmpty {
                if (qp("pbk").isNotEmpty()) "reality" else "none"
            }
            val alpn = qp("alpn")
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val insecureVal = qp("allowInsecure").lowercase()
            val allowInsecure = insecureVal == "1" || insecureVal == "true"

            VlessNode(
                name = name.ifEmpty { "$server:$port" },
                uuid = uuid,
                server = server,
                port = port,
                flow = flow,
                security = security,
                sni = qp("sni").ifEmpty { qp("peer") },
                fingerprint = qp("fp"),
                publicKey = qp("pbk"),
                shortId = qp("sid"),
                transportType = qp("type").lowercase().ifEmpty { "tcp" },
                path = qp("path"),
                host = qp("host"),
                serviceName = qp("serviceName"),
                alpn = alpn,
                allowInsecure = allowInsecure,
                rawUri = uriStr
            )
        } catch (e: Throwable) {
            FileLog.e("DrawGramVpnManager parseSingleVlessUri failed", e)
            null
        }
    }

    private fun saveNodes(nodes: List<VlessNode>) {
        val arr = JSONArray()
        for (node in nodes) {
            arr.put(node.toJson())
        }
        TgConfig.vpnNodesJson = arr.toString()
    }

    private fun isTelegramDirectProxyNode(node: VlessNode): Boolean {
        return node.protocol == "webproxy" || node.protocol == "mtproto" || node.protocol == "socks5"
    }

    private fun parseTelegramProxyNodes(rawText: String): List<VlessNode> {
        val result = ArrayList<Pair<Int, VlessNode>>()
        val unescaped = rawText
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
        val regex = Regex(
            """(?:https?://(?:t\.me|telegram\.me|telegram\.dog)/(?:webproxy|proxy|socks)|tg://(?:webproxy|proxy|socks))\?[^\s"'<>\\]+""",
            RegexOption.IGNORE_CASE
        )
        val seen = HashSet<String>()
        val bypassKeywords = listOf("обход", "белых", "белый", "whitelist", "white", "bypass", "антиблок", "tls", "росси")
        for (match in regex.findAll(unescaped)) {
            val link = match.value.trim().trimEnd('.', ',', ';', ')', ']')
            if (!seen.add(link)) continue
            val settings = try {
                ProxySettings.fromUri(Uri.parse(link))
            } catch (_: Throwable) {
                null
            } ?: continue
            if (!settings.isValid) continue
            val startCtx = (match.range.first - 160).coerceAtLeast(0)
            val endCtx = (match.range.last + 160).coerceAtMost(unescaped.length)
            val ctx = unescaped.substring(startCtx, endCtx).lowercase()
            val hasBypass = bypassKeywords.any { ctx.contains(it) }
            val (proto, label, baseScore) = when (settings.type) {
                ProxySettings.Type.WEB -> Triple("webproxy", "WEB", 100)
                ProxySettings.Type.MTPROTO -> Triple("mtproto", "MTProto", 20)
                ProxySettings.Type.SOCKS5 -> Triple("socks5", "SOCKS5", 10)
            }
            val score = baseScore + if (hasBypass) 60 else 0
            val host = settings.address.substringBefore('/')
            val port = if (settings.type == ProxySettings.Type.WEB) 443 else settings.port
            val tag = if (hasBypass) " [обход]" else ""
            val name = "$label$tag $host"
            result.add(
                score to VlessNode(
                    name = name,
                    uuid = "",
                    server = settings.address,
                    port = port,
                    rawUri = link,
                    protocol = proto,
                    password = settings.secret
                )
            )
        }
        return result.sortedByDescending { it.first }.map { it.second }
    }

    private fun normalizeChannelInputUrl(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("@") -> "https://t.me/s/" + trimmed.removePrefix("@")
            trimmed.startsWith("https://t.me/", ignoreCase = true) && !trimmed.startsWith("https://t.me/s/", ignoreCase = true) ->
                trimmed.replaceFirst(Regex("^https://t\\.me/", RegexOption.IGNORE_CASE), "https://t.me/s/")
            trimmed.startsWith("http://t.me/", ignoreCase = true) && !trimmed.startsWith("http://t.me/s/", ignoreCase = true) ->
                trimmed.replaceFirst(Regex("^http://t\\.me/", RegexOption.IGNORE_CASE), "https://t.me/s/")
            else -> trimmed
        }
    }

    private fun isValidVpnNode(node: VlessNode): Boolean {
        if (isTelegramDirectProxyNode(node)) {
            return node.rawUri.isNotBlank() && node.server.isNotBlank()
        }
        return node.server.isNotBlank() && node.server != "0.0.0.0" && node.port in 1..65535
    }

    private fun fetchOrParseAllNodes(input: String): List<VlessNode> {
        val result = ArrayList<VlessNode>()
        val directProxies = parseTelegramProxyNodes(input)
        result.addAll(directProxies.filter { isValidVpnNode(it) })
        val direct = parseNodesFromText(input)
        result.addAll(direct.filter { isValidVpnNode(it) })

        val urls = input.split('\n', '\r', ' ')
            .map { normalizeChannelInputUrl(it) }
            .filter { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }

        for (subUrl in urls) {
            try {
                val primaryUa = TgConfig.getSelectedVpnUserAgentValue()
                val candidatesUa = linkedSetOf(
                    primaryUa,
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36",
                    "Happ/5.2.0/android",
                    "INCY/1.0 (Android)",
                    "v2rayNG/1.8.29",
                    "Karing/1.0.28",
                    "exitFy/4.0"
                )
                val fetchedForUrl = ArrayList<VlessNode>()
                var lastBodyPreview = ""
                for (ua in candidatesUa) {
                    try {
                        val body = httpGetDirect(subUrl, ua)
                        lastBodyPreview = body.trim().take(80).replace("\n", " ")
                        val tgProxies = parseTelegramProxyNodes(body)
                        val parsed = parseNodesFromText(body)
                        for (n in (tgProxies + parsed)) {
                            if (!isValidVpnNode(n)) continue
                            val alreadyPresent = fetchedForUrl.any {
                                it.rawUri.isNotEmpty() && it.rawUri == n.rawUri ||
                                    (it.protocol == n.protocol && it.server == n.server && it.port == n.port && it.uuid == n.uuid && it.password == n.password)
                            }
                            if (!alreadyPresent) {
                                fetchedForUrl.add(n)
                            }
                        }
                        if (tgProxies.isNotEmpty()) break
                    } catch (_: Throwable) {
                    }
                }
                if (fetchedForUrl.isEmpty() && lastBodyPreview.isNotEmpty()) {
                    FileLog.w("DrawGramVpnManager sub returned unrecognized body: $lastBodyPreview")
                    lastError = "Ответ сервера: $lastBodyPreview"
                }
                for (n in fetchedForUrl) {
                    if (result.none {
                            it.rawUri.isNotEmpty() && it.rawUri == n.rawUri ||
                                (it.protocol == n.protocol && it.server == n.server && it.port == n.port && it.uuid == n.uuid && it.password == n.password)
                        }
                    ) {
                        result.add(n)
                    }
                }
            } catch (e: Throwable) {
                FileLog.e("DrawGramVpnManager fetchSub failed for $subUrl", e)
                if (result.isEmpty()) throw e
            }
        }
        return result.sortedByDescending { nodePriority(it) }
    }

    private fun nodePriority(node: VlessNode): Int {
        val bypassBonus = if (node.name.contains("обход", ignoreCase = true)) 60 else 0
        return when (node.protocol) {
            "webproxy" -> 100 + bypassBonus
            "vless", "hysteria2", "trojan", "vmess" -> 80 + bypassBonus
            "mtproto" -> 20 + bypassBonus
            "socks5" -> 10 + bypassBonus
            else -> 0
        }
    }

    @JvmStatic
    fun getDeviceHwid(): String {
        val cached = TgConfig.getString("vpn_device_hwid", "")
        if (cached.isNotEmpty()) return cached
        val ctx = ApplicationLoader.applicationContext
        val seed = try {
            val androidId = if (ctx != null) {
                Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID)
            } else {
                null
            }
            if (!androidId.isNullOrBlank()) {
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest(("drawgram:" + androidId).toByteArray(StandardCharsets.UTF_8))
                digest.joinToString("") { "%02x".format(it) }.take(32)
            } else {
                UUID.randomUUID().toString().replace("-", "")
            }
        } catch (_: Throwable) {
            UUID.randomUUID().toString().replace("-", "")
        }
        TgConfig.putString("vpn_device_hwid", seed)
        return seed
    }

    private fun sanitizeHeaderValue(value: String?): String {
        if (value.isNullOrBlank()) return "Android"
        val sb = StringBuilder(value.length)
        for (ch in value) {
            if (ch.code in 0x20..0x7E) sb.append(ch)
        }
        return sb.toString().trim().ifEmpty { "Android" }
    }

    private fun httpGetDirect(targetUrl: String, userAgentOverride: String = TgConfig.getSelectedVpnUserAgentValue()): String {
        var current = targetUrl
        val hwid = getDeviceHwid()
        val deviceModel = sanitizeHeaderValue("${Build.MANUFACTURER} ${Build.MODEL}")
        val osVer = sanitizeHeaderValue(Build.VERSION.RELEASE)
        val localeTag = sanitizeHeaderValue(java.util.Locale.getDefault().language)
        val extraHeaders = DrawGramPatchBridge.getInstance().getSubscriptionHeaders()
        for (redirect in 0 until 6) {
            val url = URL(current)
            val conn = (url.openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 10000
                readTimeout = 15000
                setRequestProperty("User-Agent", userAgentOverride)
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Encoding", "gzip, identity")
                setRequestProperty("X-HWID", hwid)
                setRequestProperty("X-Device-OS", "Android")
                setRequestProperty("X-Ver-OS", osVer)
                setRequestProperty("X-Device-model", deviceModel)
                setRequestProperty("X-Device-Locale", localeTag)
                setRequestProperty("X-App-Version", BuildVars.BUILD_VERSION_STRING)
                if (extraHeaders != null) {
                    for ((k, v) in extraHeaders) {
                        if (!k.isNullOrBlank() && v != null) {
                            setRequestProperty(k, v)
                        }
                    }
                }
            }
            try {
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                    code == HttpURLConnection.HTTP_MOVED_TEMP ||
                    code == HttpURLConnection.HTTP_SEE_OTHER ||
                    code == 307 || code == 308
                ) {
                    val loc = conn.getHeaderField("Location") ?: throw IllegalStateException("Empty redirect")
                    current = URL(url, loc).toString()
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code")
                }
                val baos = ByteArrayOutputStream()
                conn.inputStream.use { rawIn ->
                    val buf = ByteArray(8192)
                    var read: Int
                    while (rawIn.read(buf).also { read = it } != -1) {
                        baos.write(buf, 0, read)
                    }
                }
                val rawBytes = baos.toByteArray()
                val contentEncoding = conn.contentEncoding.orEmpty().lowercase()
                val isGzipMagic = rawBytes.size >= 2 && rawBytes[0] == 0x1f.toByte() && rawBytes[1] == 0x8b.toByte()
                val decodedBytes = if (contentEncoding.contains("gzip") || isGzipMagic) {
                    java.util.zip.GZIPInputStream(rawBytes.inputStream()).use { gz ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var r: Int
                        while (gz.read(buf).also { r = it } != -1) {
                            out.write(buf, 0, r)
                        }
                        out.toByteArray()
                    }
                } else {
                    rawBytes
                }
                return String(decodedBytes, StandardCharsets.UTF_8)
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun startOrRestartInternal(forceRefreshSub: Boolean): Boolean {
        val context = ApplicationLoader.applicationContext ?: run {
            lastError = "Контекст приложения ещё не готов"
            return false
        }

        var nodes = if (!forceRefreshSub) getCachedNodes() else emptyList()
        if (nodes.isEmpty()) {
            val sourceUrl = TgConfig.vpnSubUrl.ifEmpty { TgConfig.vpnFreeChannel }
            if (sourceUrl.isNotEmpty()) {
                try {
                    nodes = fetchOrParseAllNodes(sourceUrl)
                    if (nodes.isNotEmpty()) {
                        saveNodes(nodes)
                    }
                } catch (e: Throwable) {
                    lastError = "Подписка/канал недоступны: ${e.message}"
                    if (!forceRefreshSub) {
                        nodes = getCachedNodes()
                    }
                }
            }
        }
        if (nodes.isEmpty()) {
            lastError = "Нет доступных WEB/MTProto/VLESS прокси"
            return false
        }

        val candidates = buildOrderedCandidates(nodes)

        for ((idx, node) in candidates) {
            if (isTelegramDirectProxyNode(node)) {
                val proxySettings = try {
                    ProxySettings.fromUri(Uri.parse(node.rawUri))
                } catch (_: Throwable) {
                    null
                } ?: continue
                if (!proxySettings.isValid) continue
                val host = proxySettings.address.substringBefore('/')
                val port = if (proxySettings.type == ProxySettings.Type.WEB) 443 else proxySettings.port
                val latency = measureTcpLatency(host, port, 2200)
                if (latency < 0 && candidates.size > 1 && TgConfig.vpnAutoFailover) {
                    continue
                }
                try {
                    stopInternal(clearTelegramProxy = false)
                } catch (_: Throwable) {
                }
                applyDirectTelegramProxy(proxySettings)
                socksPort = 0
                running = true
                activeNodeName = node.name
                lastLatencyMs = latency
                lastError = ""
                TgConfig.vpnLastNodeName = node.name
                if (TgConfig.vpnSelectedIndex >= 0 && TgConfig.vpnSelectedIndex != idx) {
                    TgConfig.vpnSelectedIndex = idx
                }
                scheduleMonitorLoop()
                return true
            }
        }

        if (!ensureLibboxSetup(context)) {
            return false
        }

        var desiredPort = if (socksPort > 0 && isPortReusable(socksPort)) socksPort else allocateLocalPort()
        if (desiredPort <= 0) {
            lastError = "Не найден свободный локальный порт"
            return false
        }

        for ((idx, node) in candidates) {
            if (isTelegramDirectProxyNode(node)) continue
            val latency = measureTcpLatency(node.server, node.port, 2200)
            if (latency < 0 && candidates.size > 1 && TgConfig.vpnAutoFailover) {
                continue
            }
            val configJson = buildSingBoxConfigJson(node, desiredPort)
            try {
                Libbox.checkConfig(configJson)
            } catch (e: Throwable) {
                FileLog.e("DrawGramVpnManager config rejected for ${node.name}", e)
                lastError = "Конфиг ${node.name}: ${e.message}"
                continue
            }

            try {
                val server = ensureCommandServer()
                server.startOrReloadService(configJson, OverrideOptions())
                val localPing = measureTcpLatency("127.0.0.1", desiredPort, 500)
                if (localPing <= 0) {
                    throw IllegalStateException("Локальный SOCKS порт $desiredPort не отвечает")
                }
                socksPort = desiredPort
                running = true
                activeNodeName = node.name
                lastLatencyMs = if (latency > 0) latency else localPing
                lastError = ""
                TgConfig.vpnLastNodeName = node.name
                if (TgConfig.vpnSelectedIndex >= 0 && TgConfig.vpnSelectedIndex != idx) {
                    TgConfig.vpnSelectedIndex = idx
                }
                applyTelegramProxy(desiredPort)
                scheduleMonitorLoop()
                return true
            } catch (e: Throwable) {
                FileLog.e("DrawGramVpnManager startOrReloadService failed for ${node.name}", e)
                lastError = e.message ?: "Ошибка ядра sing-box"
                if (!isPortReusable(desiredPort)) {
                    // The port was stolen between allocation and bind; pick a
                    // fresh one and retry the next candidate.
                    desiredPort = allocateLocalPort()
                    FileLog.d("DrawGramVpnManager local port busy, retrying on $desiredPort")
                }
            }
        }

        val singBoxCandidates = candidates.filterNot { isTelegramDirectProxyNode(it.second) }
        if (singBoxCandidates.isEmpty()) {
            val (_, fallbackProxy) = candidates.first()
            val settings = try {
                ProxySettings.fromUri(Uri.parse(fallbackProxy.rawUri))
            } catch (_: Throwable) {
                null
            }
            if (settings != null && settings.isValid) {
                applyDirectTelegramProxy(settings)
                socksPort = 0
                running = true
                activeNodeName = fallbackProxy.name
                lastLatencyMs = -1
                lastError = ""
                TgConfig.vpnLastNodeName = fallbackProxy.name
                scheduleMonitorLoop()
                return true
            }
            clearTelegramProxyIfVpnOwned()
            return false
        }

        // Last resort if all health checks timed out (e.g. slow LTE handshake), try first valid node anyway
        val (_, fallbackNode) = singBoxCandidates.first()
        val fallbackConfig = buildSingBoxConfigJson(fallbackNode, desiredPort)
        return try {
            Libbox.checkConfig(fallbackConfig)
            val server = ensureCommandServer()
            server.startOrReloadService(fallbackConfig, OverrideOptions())
            if (measureTcpLatency("127.0.0.1", desiredPort, 500) <= 0) {
                throw IllegalStateException("Локальный SOCKS порт $desiredPort не отвечает")
            }
            socksPort = desiredPort
            running = true
            activeNodeName = fallbackNode.name
            lastLatencyMs = -1
            lastError = ""
            TgConfig.vpnLastNodeName = fallbackNode.name
            applyTelegramProxy(desiredPort)
            scheduleMonitorLoop()
            true
        } catch (e: Throwable) {
            FileLog.e("DrawGramVpnManager fallback failed", e)
            lastError = e.message ?: "Серверы недоступны"
            clearTelegramProxyIfVpnOwned()
            false
        }
    }

    private fun buildOrderedCandidates(nodes: List<VlessNode>): List<Pair<Int, VlessNode>> {
        val selected = TgConfig.vpnSelectedIndex
        if (selected in nodes.indices) {
            val ordered = ArrayList<Pair<Int, VlessNode>>(nodes.size)
            ordered.add(selected to nodes[selected])
            if (TgConfig.vpnAutoFailover) {
                for (i in nodes.indices) {
                    if (i != selected) ordered.add(i to nodes[i])
                }
            }
            return ordered
        }
        val measured = nodes.mapIndexed { i, node ->
            val host = node.server.substringBefore('/')
            val port = if (node.protocol == "webproxy" && node.port <= 0) 443 else node.port
            val ms = measureTcpLatency(host, port, 1600)
            Triple(i, node, if (ms > 0) ms else Int.MAX_VALUE)
        }.sortedWith(compareByDescending<Triple<Int, VlessNode, Int>> {
            if (it.third < Int.MAX_VALUE) nodePriority(it.second) else -1
        }.thenBy { it.third })
        return measured.map { it.first to it.second }
    }

    private fun ensureLibboxSetup(context: Context): Boolean {
        if (setupDone.get()) return true
        return try {
            val baseDir = File(context.filesDir, "sb").apply { mkdirs() }
            val workDir = File(baseDir, "w").apply { mkdirs() }
            val tempDir = File(baseDir, "t").apply { mkdirs() }
            val options = SetupOptions().apply {
                basePath = baseDir.absolutePath
                workingPath = workDir.absolutePath
                tempPath = tempDir.absolutePath
                fixAndroidStack = true
                commandServerListenPort = 0
                commandServerSecret = ""
                logMaxLines = 200L
                debug = false
                crashReportSource = "drawgram"
                oomKillerEnabled = false
                oomKillerDisabled = true
            }
            Libbox.setup(options)
            setupDone.set(true)
            true
        } catch (e: Throwable) {
            FileLog.e("DrawGramVpnManager Libbox.setup failed", e)
            lastError = "Libbox setup: ${e.message}"
            false
        }
    }

    private fun ensureCommandServer(): CommandServer {
        commandServer?.let { return it }
        val handler = object : CommandServerHandler {
            override fun connectSSHAgent(): Int = 0
            override fun getSystemProxyStatus(): SystemProxyStatus =
                SystemProxyStatus().apply {
                    available = false
                    enabled = false
                }
            override fun serviceReload() {}
            override fun serviceStop() {}
            override fun setSystemProxyEnabled(enabled: Boolean) {}
            override fun triggerNativeCrash() {}
            override fun writeDebugMessage(message: String?) {
                if (!message.isNullOrEmpty()) {
                    FileLog.d("sing-box: $message")
                }
            }
        }
        val platform = object : PlatformInterface {
            override fun autoDetectInterfaceControl(fd: Int) {}
            override fun cancelNotification(identifier: String?, id: Int) {}
            override fun checkPlatformShell() {}
            override fun clearDNSCache() {}
            override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener?) {}
            override fun closeNeighborMonitor(listener: NeighborUpdateListener?) {}
            override fun createBridge(options: BridgeOptions?): BridgeSession =
                throw UnsupportedOperationException("bridge disabled")
            override fun findConnectionOwner(
                ipProtocol: Int,
                sourceAddress: String?,
                sourcePort: Int,
                destinationAddress: String?,
                destinationPort: Int
            ): ConnectionOwner = ConnectionOwner()
            override fun getInterfaces(): NetworkInterfaceIterator =
                object : NetworkInterfaceIterator {
                    override fun hasNext(): Boolean = false
                    override fun next(): NetworkInterface = throw NoSuchElementException()
                }
            override fun includeAllNetworks(): Boolean = false
            override fun localDNSTransport(): LocalDNSTransport? = null
            override fun lookupSFTPServer(): String = ""
            override fun lookupUser(username: String?): PlatformUser =
                throw UnsupportedOperationException("lookupUser disabled")
            override fun openShellSession(
                user: PlatformUser?,
                command: String?,
                args: StringIterator?,
                workingDir: String?,
                rows: Int,
                cols: Int
            ): ShellSession = throw UnsupportedOperationException("shell disabled")
            override fun openTun(options: TunOptions?): Int =
                throw UnsupportedOperationException("TUN disabled")
            override fun readSystemSSHHostKey(): String = ""
            override fun readWIFIState(): WIFIState? = null
            override fun registerMyInterface(name: String?) {}
            override fun sendNotification(notification: Notification?) {}
            override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener?) {}
            override fun startNeighborMonitor(listener: NeighborUpdateListener?) {}
            override fun tailscaleHostname(): String = ""
            override fun underNetworkExtension(): Boolean = false
            override fun usePlatformAutoDetectInterfaceControl(): Boolean = false
            override fun usePlatformBridge(): Boolean = false
            override fun usePlatformShell(): Boolean = false
        }
        val server = Libbox.newCommandServer(handler, platform)
        server.start()
        commandServer = server
        return server
    }

    private fun stopInternal(clearTelegramProxy: Boolean) {
        monitorFuture?.cancel(false)
        monitorFuture = null
        running = false
        socksPort = 0
        activeNodeName = ""
        lastLatencyMs = -1
        try {
            commandServer?.closeService()
        } catch (e: Throwable) {
            FileLog.e("DrawGramVpnManager closeService", e)
        }
        if (clearTelegramProxy) {
            clearTelegramProxyIfVpnOwned()
        }
        if (!TgConfig.vpnEnabled) {
            watchdogFuture?.cancel(false)
            watchdogFuture = null
            try {
                ApplicationLoader.startPushService()
            } catch (e: Throwable) {
                FileLog.e("DrawGramVpnManager stopPushService", e)
            }
        }
    }

    private fun scheduleMonitorLoop() {
        monitorFuture?.cancel(false)
        monitorFuture = executor.scheduleWithFixedDelay({
            if (!TgConfig.vpnEnabled) {
                stopInternal(clearTelegramProxy = true)
                return@scheduleWithFixedDelay
            }
            val port = socksPort
            val ok = if (port > 0) {
                measureTcpLatency("127.0.0.1", port, 1500) >= 0
            } else {
                val prefs = MessagesController.getGlobalMainSettings()
                val ip = prefs.getString("proxy_ip", "").orEmpty().substringBefore('/')
                val p = prefs.getInt("proxy_port", 443).let { if (it > 0) it else 443 }
                ip.isNotEmpty() && measureTcpLatency(ip, p, 2000) >= 0
            }
            if (!ok) {
                FileLog.w("DrawGramVpnManager: active proxy/tunnel died, rotating")
                var restarted = startOrRestartInternal(forceRefreshSub = false)
                if (!restarted && TgConfig.vpnFreeChannel.isNotEmpty() &&
                    System.currentTimeMillis() - lastFreeChannelRefreshMs > 5 * 60_000L
                ) {
                    lastFreeChannelRefreshMs = System.currentTimeMillis()
                    try {
                        val fresh = fetchOrParseAllNodes(TgConfig.vpnFreeChannel)
                        if (fresh.isNotEmpty()) {
                            saveNodes(fresh)
                            restarted = startOrRestartInternal(forceRefreshSub = false)
                        }
                    } catch (e: Throwable) {
                        FileLog.e("DrawGramVpnManager monitor channel refresh failed", e)
                    }
                }
            }
        }, 45, 45, TimeUnit.SECONDS)
    }

    @Synchronized
    private fun scheduleWatchdogLoop() {
        val existing = watchdogFuture
        if (existing != null && !existing.isCancelled) return
        watchdogFuture = executor.scheduleWithFixedDelay({
            if (!TgConfig.vpnEnabled) {
                watchdogFuture?.cancel(false)
                watchdogFuture = null
                return@scheduleWithFixedDelay
            }
            if (!running && !connecting) {
                FileLog.w("DrawGramVpnManager: VPN enabled but tunnel is down, retrying")
                connecting = true
                var ok = startOrRestartInternal(forceRefreshSub = false)
                if (!ok && TgConfig.vpnFreeChannel.isNotEmpty() &&
                    System.currentTimeMillis() - lastFreeChannelRefreshMs > 5 * 60_000L
                ) {
                    lastFreeChannelRefreshMs = System.currentTimeMillis()
                    try {
                        val fresh = fetchOrParseAllNodes(TgConfig.vpnFreeChannel)
                        if (fresh.isNotEmpty()) {
                            saveNodes(fresh)
                            ok = startOrRestartInternal(forceRefreshSub = false)
                        }
                    } catch (e: Throwable) {
                        FileLog.e("DrawGramVpnManager free channel bg refresh failed", e)
                    }
                }
                connecting = false
                if (ok) {
                    AndroidUtilities.runOnUIThread { ApplicationLoader.startPushService() }
                }
            }
        }, 45, 90, TimeUnit.SECONDS)
    }

    private fun buildSingBoxConfigJson(node: VlessNode, listenPort: Int): String {
        val resolvedServer = resolveServerAddressPreferIpv4(node.server)
        val outbound = if (node.rawOutboundJson.isNotEmpty()) {
            JSONObject(node.rawOutboundJson).apply {
                put("tag", "vless-out")
                if (has("server") && resolvedServer.isNotEmpty()) {
                    put("server", resolvedServer)
                }
            }
        } else {
            JSONObject().apply {
                put("type", node.protocol)
                put("tag", "vless-out")
                put("server", resolvedServer)
                put("server_port", node.port)
                when (node.protocol) {
                    "hysteria2" -> {
                        put("password", node.password)
                        if (node.obfsType.isNotEmpty() && node.obfsPassword.isNotEmpty()) {
                            put("obfs", JSONObject().apply {
                                put("type", node.obfsType)
                                put("password", node.obfsPassword)
                            })
                        }
                    }
                    "trojan" -> {
                        put("password", node.password)
                    }
                    "vmess" -> {
                        put("uuid", node.uuid)
                        put("security", "auto")
                        put("packet_encoding", "xudp")
                    }
                    else -> {
                        put("uuid", node.uuid)
                        put("packet_encoding", "xudp")
                        if (node.flow.isNotEmpty() && (node.transportType == "tcp" || node.transportType == "raw")) {
                            put("flow", node.flow)
                        }
                    }
                }

                if (node.security == "tls" || node.security == "reality" || node.protocol == "hysteria2" || node.protocol == "trojan") {
                    val sniHost = node.sni.ifEmpty { node.host.ifEmpty { node.server } }
                    val tlsObj = JSONObject().apply {
                        put("enabled", true)
                        if (sniHost.isNotEmpty()) {
                            put("server_name", sniHost)
                        }
                        if (node.allowInsecure) {
                            put("insecure", true)
                        }
                        if (node.alpn.isNotEmpty()) {
                            put("alpn", JSONArray(node.alpn))
                        }
                        val fp = node.fingerprint.ifEmpty {
                            if (node.security == "reality") "chrome" else ""
                        }
                        if (fp.isNotEmpty()) {
                            put("utls", JSONObject().apply {
                                put("enabled", true)
                                put("fingerprint", fp)
                            })
                        }
                        if (node.security == "reality") {
                            put("reality", JSONObject().apply {
                                put("enabled", true)
                                put("public_key", node.publicKey)
                                put("short_id", node.shortId)
                            })
                        }
                    }
                    put("tls", tlsObj)
                }

                if (node.protocol != "hysteria2") {
                    when (node.transportType) {
                        "ws" -> {
                            put("transport", JSONObject().apply {
                                put("type", "ws")
                                put("path", node.path.ifEmpty { "/" })
                                val wsHost = node.host.ifEmpty { node.sni.ifEmpty { node.server } }
                                if (wsHost.isNotEmpty()) {
                                    put("headers", JSONObject().apply {
                                        put("Host", wsHost)
                                    })
                                }
                            })
                        }
                        "grpc" -> {
                            put("transport", JSONObject().apply {
                                put("type", "grpc")
                                if (node.serviceName.isNotEmpty()) {
                                    put("service_name", node.serviceName)
                                }
                            })
                        }
                        "http", "h2" -> {
                            put("transport", JSONObject().apply {
                                put("type", "http")
                                put("path", node.path.ifEmpty { "/" })
                                val httpHost = node.host.ifEmpty { node.sni.ifEmpty { node.server } }
                                if (httpHost.isNotEmpty()) {
                                    put("host", JSONArray().apply { put(httpHost) })
                                }
                            })
                        }
                        "httpupgrade" -> {
                            put("transport", JSONObject().apply {
                                put("type", "httpupgrade")
                                put("path", node.path.ifEmpty { "/" })
                                val upHost = node.host.ifEmpty { node.sni.ifEmpty { node.server } }
                                if (upHost.isNotEmpty()) {
                                    put("host", upHost)
                                }
                            })
                        }
                    }
                }
            }
        }

        val root = JSONObject().apply {
            put("log", JSONObject().apply {
                put("disabled", false)
                put("level", "warn")
            })
            put("dns", JSONObject().apply {
                put("servers", JSONArray().apply {
                    put(JSONObject().apply {
                        put("type", "udp")
                        put("tag", "dns-direct")
                        put("server", "77.88.8.8")
                    })
                    put(JSONObject().apply {
                        put("type", "udp")
                        put("tag", "dns-remote")
                        put("server", "8.8.8.8")
                        put("detour", "vless-out")
                    })
                })
                put("final", "dns-remote")
            })
            put("inbounds", JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "socks")
                    put("tag", "socks-in")
                    put("listen", "127.0.0.1")
                    put("listen_port", listenPort)
                })
            })
            put("outbounds", JSONArray().apply {
                put(outbound)
                put(JSONObject().apply {
                    put("type", "direct")
                    put("tag", "direct")
                })
            })
            put("route", JSONObject().apply {
                put("final", "vless-out")
                put("default_domain_resolver", "dns-direct")
                put("auto_detect_interface", false)
            })
        }
        return root.toString()
    }

    private fun resolveServerAddressPreferIpv4(host: String): String {
        if (TextUtils.isEmpty(host)) return host
        // Fast check for IPv4 or IPv6 literal
        val bare = host.removeSurrounding("[", "]")
        if (bare.all { it in '0'..'9' || it == '.' } || bare.contains(':')) {
            return bare
        }
        return try {
            val addrs = InetAddress.getAllByName(host)
            val ipv4 = addrs.firstOrNull { it is Inet4Address }?.hostAddress
            ipv4 ?: addrs.firstOrNull()?.hostAddress ?: host
        } catch (_: Throwable) {
            host
        }
    }

    private fun applyDirectTelegramProxy(settings: ProxySettings) {
        try {
            val prefs = MessagesController.getGlobalMainSettings()
            val editor = prefs.edit()
            settings.toSharedPreferences(editor)
            editor
                .putBoolean("proxy_enabled", true)
                .putBoolean(PREF_VPN_PROXY_TAG, true)
                .remove("proxy_auto_disabled")
                .apply()
            try {
                val info = org.telegram.messenger.SharedConfig.ProxyInfo(settings)
                val stored = com.exteragram.messenger.proxy.ProxyController.getInstance().addProxy(info)
                com.exteragram.messenger.proxy.ProxyController.getInstance().setCurrentProxy(stored)
            } catch (_: Throwable) {
            }
            ConnectionsManager.setProxySettings(true, settings)
            AndroidUtilities.runOnUIThread {
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged)
            }
        } catch (e: Throwable) {
            FileLog.e("DrawGramVpnManager applyDirectTelegramProxy failed", e)
        }
    }

    private fun applyTelegramProxy(port: Int) {
        try {
            val prefs = MessagesController.getGlobalMainSettings()
            prefs.edit()
                .putBoolean("proxy_enabled", true)
                .putString("proxy_ip", "127.0.0.1")
                .putInt("proxy_port", port)
                .putInt("proxy_type", ProxySettings.typeToInt(ProxySettings.Type.SOCKS5))
                .putBoolean(PREF_VPN_PROXY_TAG, true)
                .remove("proxy_user")
                .remove("proxy_pass")
                .remove("proxy_secret")
                .remove("proxy_auto_disabled")
                .apply()
            val settings = ProxySettings.fromSharedPreferences(prefs)
            ConnectionsManager.setProxySettings(true, settings)
        } catch (e: Throwable) {
            FileLog.e("DrawGramVpnManager applyTelegramProxy failed", e)
        }
    }

    private fun clearTelegramProxyIfVpnOwned() {
        try {
            val prefs = MessagesController.getGlobalMainSettings()
            val owned = prefs.getBoolean(PREF_VPN_PROXY_TAG, false)
            val currentIp = prefs.getString("proxy_ip", "")
            val currentPort = prefs.getInt("proxy_port", 0)
            val isStaleLegacyLoopback = "127.0.0.1" == currentIp &&
                (currentPort == 10808 || currentPort == 10809) &&
                measureTcpLatency("127.0.0.1", currentPort, 300) <= 0
            if (owned || ("127.0.0.1" == currentIp && isStaleLegacyLoopback)) {
                prefs.edit()
                    .putBoolean("proxy_enabled", false)
                    .putBoolean(PREF_VPN_PROXY_TAG, false)
                    .remove("proxy_ip")
                    .remove("proxy_port")
                    .remove("proxy_secret")
                    .apply()
                ConnectionsManager.setProxySettings(false, null)
            }
        } catch (e: Throwable) {
            FileLog.e("DrawGramVpnManager clearTelegramProxyIfVpnOwned failed", e)
        }
    }

    private fun allocateLocalPort(): Int {
        // Ask the OS for a free ephemeral loopback port so DrawGram never
        // collides with fixed ports used by other VPN/proxy apps (INCY/ferrum,
        // v2rayNG, NekoBox, Hiddify, etc.).
        return try {
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        } catch (_: Throwable) {
            try {
                Libbox.availablePort(45678)
            } catch (_: Throwable) {
                45678
            }
        }
    }

    private fun isPortReusable(port: Int): Boolean {
        if (running && commandServer != null) return true
        return try {
            ServerSocket(port, 1, InetAddress.getByName("127.0.0.1")).close()
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun measureTcpLatency(host: String, port: Int, timeoutMs: Int): Int {
        if (host.isEmpty() || port !in 1..65535) return -1
        val start = System.currentTimeMillis()
        return try {
            Socket().use { socket ->
                val resolved = resolveServerAddressPreferIpv4(host)
                socket.connect(InetSocketAddress(resolved, port), timeoutMs)
                (System.currentTimeMillis() - start).toInt().coerceAtLeast(1)
            }
        } catch (_: Throwable) {
            -1
        }
    }
}
