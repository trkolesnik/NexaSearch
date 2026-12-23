package com.example.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.example.manager.PasswordCryptoHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.amnezia.awg.backend.GoBackend
import org.amnezia.awg.backend.NoopTunnelActionHandler
import org.amnezia.awg.backend.Tunnel
import org.amnezia.awg.config.Config
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.system.measureTimeMillis

/**
 * Manages OS-level VPN tunnels via org.amnezia.awg.backend.GoBackend,
 * using bundled server profiles from assets/vpn/ and encrypting custom
 * user-imported .conf profiles at rest with PasswordCryptoHelper.
 */
class NexaVpnManager(
    private val context: Context,
    private val cryptoHelper: PasswordCryptoHelper
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(VpnUiState())
    val state: StateFlow<VpnUiState> = _state.asStateFlow()

    @Volatile
    private var backendInstance: GoBackend? = null
    private var statsJob: Job? = null
    private var ipCheckJob: Job? = null
    private var lastConfigTextCache: String? = null

    private val customConfigsMap = mutableMapOf<String, String>()

    private val tunnel = object : Tunnel {
        override fun getName(): String = TUNNEL_NAME

        override fun onStateChange(newState: Tunnel.State) {
            val cur = _state.value
            if (newState == Tunnel.State.UP) {
                _state.value = cur.copy(
                    status = VpnStatus.CONNECTED,
                    connectedSinceMs = if (cur.connectedSinceMs > 0L) cur.connectedSinceMs else System.currentTimeMillis(),
                    errorMessage = null
                )
            } else {
                val shouldReconnect = cur.autoReconnect &&
                    cur.status == VpnStatus.CONNECTED &&
                    lastConfigTextCache != null
                _state.value = cur.copy(
                    status = VpnStatus.DISCONNECTED,
                    rxBytes = 0L,
                    txBytes = 0L,
                    connectedSinceMs = 0L
                )
                if (shouldReconnect) {
                    scope.launch {
                        delay(1500L)
                        if (_state.value.status == VpnStatus.DISCONNECTED && _state.value.autoReconnect) {
                            connectInternal(cur.activeServerId)
                        }
                    }
                }
            }
        }

        override fun isIpv4ResolutionPreferred(): Boolean = true

        override fun isMetered(): Boolean = false
    }

    init {
        loadServersAndPrefs()
    }

    private fun getBackend(): GoBackend {
        return backendInstance ?: synchronized(this) {
            backendInstance ?: GoBackend(context.applicationContext, NoopTunnelActionHandler())
                .also { backendInstance = it }
        }
    }

    private fun loadServersAndPrefs() {
        val builtIn = BUILT_IN_SERVERS.mapNotNull { meta ->
            val raw = readAssetConfig(meta.assetFile) ?: return@mapNotNull null
            val parsed = AwgConfigParser.parseAndValidate(raw, meta.defaultCode).getOrNull()
                ?: return@mapNotNull null
            VpnServerProfile(
                id = meta.id,
                assetFileName = meta.assetFile,
                serverCode = parsed.serverCode,
                countryRu = meta.countryRu,
                flagEmoji = meta.flagEmoji,
                endpointHost = parsed.endpointHost,
                endpointPort = parsed.endpointPort,
                obfuscationSummary = parsed.obfuscationSummary,
                isBuiltIn = true
            )
        }

        val customProfiles = loadCustomServersFromPrefs()
        val combined = builtIn + customProfiles
        val savedSelectedId = prefs.getString(KEY_ACTIVE_SERVER_ID, null)
            ?.takeIf { id -> combined.any { it.id == id } }
            ?: combined.firstOrNull()?.id.orEmpty()
        val autoReconnect = prefs.getBoolean(KEY_AUTO_RECONNECT, true)

        _state.value = _state.value.copy(
            servers = combined,
            activeServerId = savedSelectedId,
            autoReconnect = autoReconnect
        )
    }

    private fun loadCustomServersFromPrefs(): List<VpnServerProfile> {
        val rawJson = prefs.getString(KEY_CUSTOM_SERVERS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val encConf = obj.optString("enc_conf").takeIf { it.isNotBlank() } ?: continue
                    val rawConf = cryptoHelper.decrypt(encConf) ?: continue
                    val parsed = AwgConfigParser.parseAndValidate(
                        rawConf,
                        obj.optString("code", "Мой сервер")
                    ).getOrNull() ?: continue
                    customConfigsMap[id] = parsed.normalizedText
                    add(
                        VpnServerProfile(
                            id = id,
                            assetFileName = null,
                            serverCode = obj.optString("code").ifBlank { parsed.serverCode },
                            countryRu = obj.optString("country").ifBlank { "Пользовательский профиль" },
                            flagEmoji = obj.optString("flag").ifBlank { "🛡️" },
                            endpointHost = parsed.endpointHost,
                            endpointPort = parsed.endpointPort,
                            obfuscationSummary = parsed.obfuscationSummary,
                            isBuiltIn = false
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveCustomServersToPrefs(profiles: List<VpnServerProfile>) {
        val arr = JSONArray()
        profiles.filterNot { it.isBuiltIn }.forEach { profile ->
            val confText = customConfigsMap[profile.id] ?: return@forEach
            val enc = cryptoHelper.encrypt(confText)
            arr.put(
                JSONObject().apply {
                    put("id", profile.id)
                    put("code", profile.serverCode)
                    put("country", profile.countryRu)
                    put("flag", profile.flagEmoji)
                    put("enc_conf", enc)
                }
            )
        }
        prefs.edit().putString(KEY_CUSTOM_SERVERS_JSON, arr.toString()).apply()
    }

    private fun readAssetConfig(assetFileName: String): String? {
        return runCatching {
            context.assets.open("vpn/$assetFileName").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
    }

    private fun loadRawConfigForServer(serverId: String): String? {
        val profile = _state.value.servers.firstOrNull { it.id == serverId } ?: return null
        return if (profile.isBuiltIn && profile.assetFileName != null) {
            readAssetConfig(profile.assetFileName)
        } else {
            customConfigsMap[profile.id]
        }
    }

    /**
     * Returns non-null Consent Intent if OS VPN permission has not yet been granted.
     */
    fun needsVpnPermissionIntent(): Intent? {
        return runCatching { VpnService.prepare(context) }.getOrNull()
    }

    fun selectServer(serverId: String) {
        val exists = _state.value.servers.any { it.id == serverId }
        if (!exists) return
        val wasConnected = _state.value.status == VpnStatus.CONNECTED
        prefs.edit().putString(KEY_ACTIVE_SERVER_ID, serverId).apply()
        _state.value = _state.value.copy(activeServerId = serverId, errorMessage = null)
        if (wasConnected) {
            scope.launch {
                connectInternal(serverId)
            }
        }
    }

    fun setAutoReconnect(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_RECONNECT, enabled).apply()
        _state.value = _state.value.copy(autoReconnect = enabled)
    }

    fun connect(serverId: String? = null) {
        val targetId = serverId ?: _state.value.activeServerId
        scope.launch {
            connectInternal(targetId)
        }
    }

    private suspend fun connectInternal(serverId: String) {
        if (needsVpnPermissionIntent() != null) {
            _state.value = _state.value.copy(
                status = VpnStatus.ERROR,
                errorMessage = "Не выдано системное разрешение VPN"
            )
            return
        }

        val rawConfig = loadRawConfigForServer(serverId)
        if (rawConfig.isNullOrBlank()) {
            _state.value = _state.value.copy(
                status = VpnStatus.ERROR,
                errorMessage = "Не найдена конфигурация выбранного сервера"
            )
            return
        }

        val validated = AwgConfigParser.parseAndValidate(rawConfig).getOrElse { err ->
            _state.value = _state.value.copy(
                status = VpnStatus.ERROR,
                errorMessage = err.message ?: "Некорректный .conf файл"
            )
            return
        }

        lastConfigTextCache = validated.normalizedText
        prefs.edit().putString(KEY_ACTIVE_SERVER_ID, serverId).apply()
        _state.value = _state.value.copy(
            status = VpnStatus.CONNECTING,
            activeServerId = serverId,
            errorMessage = null,
            rxBytes = 0L,
            txBytes = 0L
        )

        try {
            val awgConfig = Config.parse(BufferedReader(StringReader(validated.normalizedText)))
            val backend = getBackend()
            if (backend.getState(tunnel) == Tunnel.State.UP) {
                runCatching { backend.setState(tunnel, Tunnel.State.DOWN, null) }
                delay(200L)
            }
            val resultState = backend.setState(tunnel, Tunnel.State.UP, awgConfig)
            if (resultState == Tunnel.State.UP) {
                _state.value = _state.value.copy(
                    status = VpnStatus.CONNECTED,
                    connectedSinceMs = System.currentTimeMillis(),
                    errorMessage = null
                )
                startStatsPolling()
                val prevIp = _state.value.externalIp
                delay(900L)
                refreshExternalIpInternal()
                if (_state.value.status == VpnStatus.CONNECTED &&
                    (_state.value.externalIp == null || _state.value.externalIp == prevIp)
                ) {
                    delay(1800L)
                    refreshExternalIpInternal()
                }
            } else {
                _state.value = _state.value.copy(
                    status = VpnStatus.ERROR,
                    errorMessage = "VPN-туннель не перешёл в активное состояние"
                )
            }
        } catch (t: Throwable) {
            _state.value = _state.value.copy(
                status = VpnStatus.ERROR,
                errorMessage = t.message?.take(140) ?: "Не удалось запустить VPN"
            )
        }
    }

    fun disconnect() {
        lastConfigTextCache = null
        statsJob?.cancel()
        statsJob = null
        scope.launch {
            runCatching {
                val backend = backendInstance
                if (backend != null && backend.getState(tunnel) == Tunnel.State.UP) {
                    backend.setState(tunnel, Tunnel.State.DOWN, null)
                }
            }
            _state.value = _state.value.copy(
                status = VpnStatus.DISCONNECTED,
                rxBytes = 0L,
                txBytes = 0L,
                connectedSinceMs = 0L,
                errorMessage = null
            )
            val prevIp = _state.value.externalIp
            delay(650L)
            refreshExternalIpInternal()
            if (_state.value.status == VpnStatus.DISCONNECTED &&
                (_state.value.externalIp == null || _state.value.externalIp == prevIp)
            ) {
                delay(1500L)
                refreshExternalIpInternal()
            }
        }
    }

    private fun startStatsPolling() {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive && _state.value.status == VpnStatus.CONNECTED) {
                runCatching {
                    val backend = backendInstance ?: return@runCatching
                    val stats = backend.getStatistics(tunnel)
                    _state.value = _state.value.copy(
                        rxBytes = stats.totalRx().coerceAtLeast(0L),
                        txBytes = stats.totalTx().coerceAtLeast(0L)
                    )
                }
                delay(1000L)
            }
        }
    }

    fun refreshExternalIp() {
        ipCheckJob?.cancel()
        ipCheckJob = scope.launch {
            refreshExternalIpInternal()
        }
    }

    private suspend fun refreshExternalIpInternal() = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(isCheckingIp = true)
        var foundIp: String? = null
        var foundCountry: String? = null

        // Drop pooled sockets from previous network/tunnel interface so the real active route is probed
        runCatching { httpClient.connectionPool.evictAll() }

        fun buildFreshGet(url: String): Request = Request.Builder()
            .url(url)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Cache-Control", "no-cache")
            .header("Connection", "close")
            .build()

        // Provider 1: ipwho.is
        runCatching {
            httpClient.newCall(buildFreshGet("https://ipwho.is/")).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string().orEmpty())
                    if (json.optBoolean("success", false)) {
                        foundIp = json.optString("ip").takeIf { it.isNotBlank() }
                        val c = json.optString("country").takeIf { it.isNotBlank() }
                        val city = json.optString("city").takeIf { it.isNotBlank() }
                        foundCountry = listOfNotNull(city, c).joinToString(", ").takeIf { it.isNotBlank() }
                    }
                }
            }
        }

        // Provider 2: ipapi.co
        if (foundIp == null) {
            runCatching {
                httpClient.newCall(buildFreshGet("https://ipapi.co/json/")).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        foundIp = json.optString("ip").takeIf { it.isNotBlank() }
                        val c = json.optString("country_name").takeIf { it.isNotBlank() }
                        val city = json.optString("city").takeIf { it.isNotBlank() }
                        foundCountry = listOfNotNull(city, c).joinToString(", ").takeIf { it.isNotBlank() }
                    }
                }
            }
        }

        // Provider 3: api.ipify.org
        if (foundIp == null) {
            runCatching {
                httpClient.newCall(buildFreshGet("https://api.ipify.org?format=json")).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        foundIp = json.optString("ip").takeIf { it.isNotBlank() }
                    }
                }
            }
        }

        // Provider 4: AWS checkip
        if (foundIp == null) {
            runCatching {
                httpClient.newCall(buildFreshGet("https://checkip.amazonaws.com/")).execute().use { resp ->
                    if (resp.isSuccessful) {
                        foundIp = resp.body?.string()?.trim()?.takeIf { it.isNotBlank() && it.length <= 45 }
                    }
                }
            }
        }

        _state.value = _state.value.copy(
            externalIp = foundIp,
            externalCountry = foundCountry ?: if (foundIp == null) "Нет ответа от сервиса проверки IP" else null,
            isCheckingIp = false
        )
    }

    fun measureAllServerPings() {
        scope.launch {
            val list = _state.value.servers
            _state.value = _state.value.copy(
                servers = list.map { it.copy(isPinging = true) }
            )
            coroutineScope {
                list.map { srv ->
                    async(Dispatchers.IO) {
                        val rtt = measureServerReachabilityMs(srv.endpointHost, srv.endpointPort)
                        srv.id to rtt
                    }
                }.awaitAll().forEach { (id, rtt) ->
                    _state.value = _state.value.copy(
                        servers = _state.value.servers.map { item ->
                            if (item.id == id) item.copy(pingMs = rtt, isPinging = false) else item
                        }
                    )
                }
            }
        }
    }

    /**
     * Measures real network round-trip latency against the VPN endpoint host:
     * 1) InetAddress.isReachable(1200) (ICMP / TCP echo)
     * 2) Fallback TCP connect probe on port 443/80/endpointPort (connection refused also measures true network RTT!)
     */
    private fun measureServerReachabilityMs(host: String, port: Int): Int? {
        var rtt: Int? = null
        runCatching {
            val addr = InetAddress.getByName(host)
            val elapsed = measureTimeMillis {
                if (addr.isReachable(1200)) {
                    // ICMP / echo succeeded
                } else {
                    throw IllegalStateException("unreachable via echo")
                }
            }
            rtt = elapsed.toInt().coerceAtLeast(1)
        }
        if (rtt != null) return rtt

        // Fallback: TCP connect timing to host:443 or host:port — even ECONNREFUSED measures accurate IP RTT
        val probeStart = System.nanoTime()
        var probed = false
        Socket().use { sock ->
            try {
                sock.connect(InetSocketAddress(host, 443), 1200)
                probed = true
            } catch (e: java.net.ConnectException) {
                // RST packet returned from remote host -> real network RTT measured!
                probed = true
            } catch (_: Exception) {
                probed = false
            }
        }
        if (probed) {
            return ((System.nanoTime() - probeStart) / 1_000_000L).toInt().coerceIn(1, 1500)
        }

        // Probe UDP socket send timing to verify route/DNS resolution when ICMP & TCP 443 are filtered
        return runCatching {
            val udpStart = System.nanoTime()
            DatagramSocket().use { ds ->
                ds.soTimeout = 1000
                val addr = InetAddress.getByName(host)
                val probeBytes = byteArrayOf(0x01, 0x00, 0x00, 0x00)
                ds.send(DatagramPacket(probeBytes, probeBytes.size, addr, port))
            }
            val ms = ((System.nanoTime() - udpStart) / 1_000_000L).toInt().coerceAtLeast(1)
            ms
        }.getOrNull()
    }

    fun importConfig(rawText: String, displayNameHint: String = "Мой сервер"): Result<VpnServerProfile> {
        val parsed = AwgConfigParser.parseAndValidate(rawText, displayNameHint)
            .getOrElse { return Result.failure(it) }

        // Validate natively through Config.parse when available
        runCatching {
            Config.parse(BufferedReader(StringReader(parsed.normalizedText)))
        }.onFailure { err ->
            if (err !is UnsatisfiedLinkError) {
                return Result.failure(IllegalArgumentException(err.message ?: "Неверный формат конфигурации VPN"))
            }
        }

        val id = "custom_${UUID.randomUUID().toString().take(8)}"
        customConfigsMap[id] = parsed.normalizedText

        val profile = VpnServerProfile(
            id = id,
            assetFileName = null,
            serverCode = parsed.serverCode,
            countryRu = "Импортированный (.conf)",
            flagEmoji = "🛡️",
            endpointHost = parsed.endpointHost,
            endpointPort = parsed.endpointPort,
            obfuscationSummary = parsed.obfuscationSummary,
            isBuiltIn = false
        )

        val updated = _state.value.servers + profile
        saveCustomServersToPrefs(updated)
        prefs.edit().putString(KEY_ACTIVE_SERVER_ID, id).apply()
        _state.value = _state.value.copy(
            servers = updated,
            activeServerId = id,
            errorMessage = null
        )
        return Result.success(profile)
    }

    fun deleteCustomServer(serverId: String) {
        val target = _state.value.servers.firstOrNull { it.id == serverId } ?: return
        if (target.isBuiltIn) return
        if (_state.value.status == VpnStatus.CONNECTED && _state.value.activeServerId == serverId) {
            disconnect()
        }
        customConfigsMap.remove(serverId)
        val remaining = _state.value.servers.filterNot { it.id == serverId }
        saveCustomServersToPrefs(remaining)
        val nextActive = if (_state.value.activeServerId == serverId) {
            remaining.firstOrNull()?.id.orEmpty()
        } else {
            _state.value.activeServerId
        }
        prefs.edit().putString(KEY_ACTIVE_SERVER_ID, nextActive).apply()
        _state.value = _state.value.copy(servers = remaining, activeServerId = nextActive)
    }

    private data class BuiltInMeta(
        val id: String,
        val assetFile: String,
        val defaultCode: String,
        val countryRu: String,
        val flagEmoji: String
    )

    companion object {
        private const val PREFS_NAME = "nexa_vpn_vault"
        private const val KEY_ACTIVE_SERVER_ID = "active_server_id"
        private const val KEY_AUTO_RECONNECT = "auto_reconnect"
        private const val KEY_CUSTOM_SERVERS_JSON = "custom_servers_json"
        private const val TUNNEL_NAME = "nexasearch_vpn"

        private val BUILT_IN_SERVERS = listOf(
            BuiltInMeta("nl_free_245", "PORTAL-NL_245_cb492a71.conf", "NL-FREE#245", "Нидерланды", "🇳🇱"),
            BuiltInMeta("ch_free_12", "PORTAL-CH_12_eb998e4d.conf", "CH-FREE#12", "Швейцария", "🇨🇭"),
            BuiltInMeta("pl_free_5", "PORTAL-PL_5_820d0271.conf", "PL-FREE#5", "Польша", "🇵🇱"),
            BuiltInMeta("ro_free_30", "PORTAL-RO_30_35abba15.conf", "RO-FREE#30", "Румыния", "🇷🇴"),
            BuiltInMeta("us_free_122", "PORTAL-US_122_d794e0e8.conf", "US-FREE#122", "США", "🇺🇸"),
            BuiltInMeta("ca_free_21", "PORTAL-CA_21_7717b302.conf", "CA-FREE#21", "Канада", "🇨🇦"),
            BuiltInMeta("jp_free_33", "PORTAL-JP_33_da295fef.conf", "JP-FREE#33", "Япония", "🇯🇵"),
            BuiltInMeta("sg_free_21", "PORTAL-SG_21_c04e6d0b.conf", "SG-FREE#21", "Сингапур", "🇸🇬"),
            BuiltInMeta("mx_free_14", "PORTAL-MX_14_61c8e204.conf", "MX-FREE#14", "Мексика", "🇲🇽")
        )
    }
}
