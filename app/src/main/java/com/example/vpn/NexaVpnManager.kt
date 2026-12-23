package com.example.vpn

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.system.measureTimeMillis

/**
 * Manages OS-level VPN tunnels via org.amnezia.awg.backend.GoBackend,
 * with serialized tunnel state transitions, real handshake verification,
 * runtime mobile stability tuning (MTU, PersistentKeepalive, IPv4-only, DNS),
 * and automatic recovery on Wi-Fi <-> Mobile handoffs.
 */
class NexaVpnManager(
    private val context: Context,
    private val cryptoHelper: PasswordCryptoHelper
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val tunnelMutex = Mutex()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(VpnUiState())
    val state: StateFlow<VpnUiState> = _state.asStateFlow()

    @Volatile
    private var backendInstance: GoBackend? = null
    @Volatile
    private var isUserDisconnect = false
    @Volatile
    private var lastConfigTextCache: String? = null
    @Volatile
    private var lastActiveNetworkHandle: Long = -1L
    @Volatile
    private var reconnectAttempts = 0

    private var connectJob: Job? = null
    private var reconnectJob: Job? = null
    private var statsJob: Job? = null
    private var ipCheckJob: Job? = null
    private var networkCallbackRegistered = false

    private val customConfigsMap = mutableMapOf<String, String>()

    private val connectivityManager: ConnectivityManager? =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val caps = connectivityManager?.getNetworkCapabilities(network) ?: return
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return
            val handle = network.networkHandle
            val prev = lastActiveNetworkHandle
            lastActiveNetworkHandle = handle
            if (prev != -1L && prev != handle &&
                !isUserDisconnect &&
                _state.value.status == VpnStatus.CONNECTED &&
                _state.value.autoReconnect
            ) {
                scheduleReconnect("Сеть изменилась — восстанавливаем туннель…", delayMs = 1200L)
            }
        }
    }

    private val tunnel = object : Tunnel {
        override fun getName(): String = TUNNEL_NAME

        override fun onStateChange(newState: Tunnel.State) {
            val cur = _state.value
            if (newState == Tunnel.State.UP) {
                if (cur.status != VpnStatus.CONNECTED) {
                    _state.value = cur.copy(
                        status = VpnStatus.CONNECTED,
                        connectedSinceMs = if (cur.connectedSinceMs > 0L) cur.connectedSinceMs else System.currentTimeMillis(),
                        errorMessage = null
                    )
                }
            } else {
                val shouldReconnect = !isUserDisconnect &&
                    cur.autoReconnect &&
                    cur.status == VpnStatus.CONNECTED &&
                    lastConfigTextCache != null
                _state.value = cur.copy(
                    status = VpnStatus.DISCONNECTED,
                    rxBytes = 0L,
                    txBytes = 0L,
                    connectedSinceMs = 0L,
                    lastHandshakeMs = 0L,
                    isHandshakeEstablished = false,
                    isVerifyingHandshake = false,
                    statusDetailRu = if (shouldReconnect) "Связь прервалась — переподключаемся…" else null
                )
                if (shouldReconnect) {
                    scheduleReconnect("Повторное подключение после обрыва…")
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

    private fun registerNetworkWatcher() {
        if (networkCallbackRegistered) return
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            connectivityManager?.registerNetworkCallback(req, networkCallback)
            networkCallbackRegistered = true
        }
    }

    private fun unregisterNetworkWatcher() {
        if (!networkCallbackRegistered) return
        runCatching {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        }
        networkCallbackRegistered = false
        lastActiveNetworkHandle = -1L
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
        val mtu = prefs.getInt(KEY_MTU, VpnUiState.DEFAULT_SAFE_MTU)
            .takeIf { it in VpnUiState.SUPPORTED_MTU_OPTIONS }
            ?: VpnUiState.DEFAULT_SAFE_MTU
        val ipv4Only = prefs.getBoolean(KEY_IPV4_ONLY, true)
        val usePublicDns = prefs.getBoolean(KEY_USE_PUBLIC_DNS, false)

        _state.value = _state.value.copy(
            servers = combined,
            activeServerId = savedSelectedId,
            autoReconnect = autoReconnect,
            mtu = mtu,
            ipv4Only = ipv4Only,
            usePublicDns = usePublicDns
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
        val wasActive = _state.value.status == VpnStatus.CONNECTED || _state.value.status == VpnStatus.CONNECTING
        prefs.edit().putString(KEY_ACTIVE_SERVER_ID, serverId).apply()
        _state.value = _state.value.copy(activeServerId = serverId, errorMessage = null, statusDetailRu = null)
        if (wasActive) {
            connect(serverId)
        }
    }

    fun setAutoReconnect(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_RECONNECT, enabled).apply()
        _state.value = _state.value.copy(autoReconnect = enabled)
    }

    fun setMtu(mtu: Int) {
        val safeMtu = mtu.takeIf { it in VpnUiState.SUPPORTED_MTU_OPTIONS } ?: VpnUiState.DEFAULT_SAFE_MTU
        prefs.edit().putInt(KEY_MTU, safeMtu).apply()
        val wasConnected = _state.value.status == VpnStatus.CONNECTED
        _state.value = _state.value.copy(mtu = safeMtu)
        if (wasConnected) {
            connect(_state.value.activeServerId)
        }
    }

    fun setIpv4Only(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_IPV4_ONLY, enabled).apply()
        val wasConnected = _state.value.status == VpnStatus.CONNECTED
        _state.value = _state.value.copy(ipv4Only = enabled)
        if (wasConnected) {
            connect(_state.value.activeServerId)
        }
    }

    fun setUsePublicDns(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_USE_PUBLIC_DNS, enabled).apply()
        val wasConnected = _state.value.status == VpnStatus.CONNECTED
        _state.value = _state.value.copy(usePublicDns = enabled)
        if (wasConnected) {
            connect(_state.value.activeServerId)
        }
    }

    fun connect(serverId: String? = null) {
        val targetId = serverId ?: _state.value.activeServerId
        isUserDisconnect = false
        reconnectAttempts = 0
        reconnectJob?.cancel()
        connectJob?.cancel()
        connectJob = scope.launch {
            connectInternal(targetId)
        }
    }

    private fun scheduleReconnect(reasonRu: String, delayMs: Long? = null) {
        if (isUserDisconnect || !_state.value.autoReconnect) return
        if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
            _state.value = _state.value.copy(
                status = VpnStatus.ERROR,
                isVerifyingHandshake = false,
                statusDetailRu = null,
                errorMessage = "Не удалось восстановить связь после нескольких попыток. Попробуйте другой сервер."
            )
            return
        }
        val attempt = reconnectAttempts++
        val waitMs = delayMs ?: when (attempt) {
            0 -> 2000L
            1 -> 5000L
            else -> 10000L
        }
        _state.value = _state.value.copy(statusDetailRu = reasonRu)
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(waitMs)
            if (!isUserDisconnect && _state.value.autoReconnect) {
                connectInternal(_state.value.activeServerId)
            }
        }
    }

    private suspend fun connectInternal(serverId: String) = tunnelMutex.withLock {
        if (isUserDisconnect) return@withLock

        if (needsVpnPermissionIntent() != null) {
            _state.value = _state.value.copy(
                status = VpnStatus.ERROR,
                isVerifyingHandshake = false,
                errorMessage = "Не выдано системное разрешение VPN"
            )
            return@withLock
        }

        val rawConfig = loadRawConfigForServer(serverId)
        if (rawConfig.isNullOrBlank()) {
            _state.value = _state.value.copy(
                status = VpnStatus.ERROR,
                isVerifyingHandshake = false,
                errorMessage = "Не найдена конфигурация выбранного сервера"
            )
            return@withLock
        }

        val validated = AwgConfigParser.parseAndValidate(rawConfig).getOrElse { err ->
            _state.value = _state.value.copy(
                status = VpnStatus.ERROR,
                isVerifyingHandshake = false,
                errorMessage = err.message ?: "Некорректный .conf файл"
            )
            return@withLock
        }

        val curSettings = _state.value
        val optimizedText = AwgConfigParser.applyConnectionOptimizations(
            normalizedText = validated.normalizedText,
            mtuOverride = curSettings.mtu,
            keepaliveSeconds = DEFAULT_KEEPALIVE_SEC,
            ipv4Only = curSettings.ipv4Only,
            usePublicDns = curSettings.usePublicDns
        )

        lastConfigTextCache = optimizedText
        prefs.edit().putString(KEY_ACTIVE_SERVER_ID, serverId).apply()
        statsJob?.cancel()
        ipCheckJob?.cancel()

        _state.value = _state.value.copy(
            status = VpnStatus.CONNECTING,
            activeServerId = serverId,
            errorMessage = null,
            statusDetailRu = "Запуск защищённого туннеля…",
            rxBytes = 0L,
            txBytes = 0L,
            lastHandshakeMs = 0L,
            isHandshakeEstablished = false,
            isVerifyingHandshake = true
        )

        try {
            val awgConfig = Config.parse(BufferedReader(StringReader(optimizedText)))
            val backend = getBackend()
            if (backend.getState(tunnel) == Tunnel.State.UP) {
                runCatching { backend.setState(tunnel, Tunnel.State.DOWN, null) }
                delay(250L)
            }
            if (isUserDisconnect) return@withLock

            val resultState = backend.setState(tunnel, Tunnel.State.UP, awgConfig)
            if (isUserDisconnect) {
                runCatching { backend.setState(tunnel, Tunnel.State.DOWN, null) }
                return@withLock
            }

            if (resultState == Tunnel.State.UP) {
                registerNetworkWatcher()
                _state.value = _state.value.copy(
                    status = VpnStatus.CONNECTED,
                    connectedSinceMs = System.currentTimeMillis(),
                    errorMessage = null,
                    isVerifyingHandshake = true,
                    statusDetailRu = "Проверка ответа сервера…"
                )
                startStatsPolling()
                verifyHandshakeAndCheckIp()
            } else {
                _state.value = _state.value.copy(
                    status = VpnStatus.ERROR,
                    isVerifyingHandshake = false,
                    statusDetailRu = null,
                    errorMessage = "VPN-туннель не перешёл в активное состояние"
                )
            }
        } catch (t: Throwable) {
            _state.value = _state.value.copy(
                status = VpnStatus.ERROR,
                isVerifyingHandshake = false,
                statusDetailRu = null,
                errorMessage = t.message?.take(140) ?: "Не удалось запустить VPN"
            )
        }
    }

    private fun verifyHandshakeAndCheckIp() {
        val prevIp = _state.value.externalIp
        scope.launch {
            var handshakeOk = false
            val startedAt = System.currentTimeMillis()
            while (isActive && !isUserDisconnect && _state.value.status == VpnStatus.CONNECTED) {
                val snap = readTunnelStatsSnapshot()
                if (snap.handshakeMs > 0L || snap.rxBytes > 0L) {
                    handshakeOk = true
                    reconnectAttempts = 0
                    _state.value = _state.value.copy(
                        rxBytes = snap.rxBytes,
                        txBytes = snap.txBytes,
                        lastHandshakeMs = snap.handshakeMs,
                        isHandshakeEstablished = true,
                        isVerifyingHandshake = false,
                        statusDetailRu = "Соединение установлено",
                        errorMessage = null
                    )
                    break
                }
                if (System.currentTimeMillis() - startedAt >= HANDSHAKE_TIMEOUT_MS) {
                    break
                }
                delay(500L)
            }

            if (isUserDisconnect || _state.value.status != VpnStatus.CONNECTED) return@launch

            if (handshakeOk) {
                refreshExternalIpInternal()
                if (!isUserDisconnect && _state.value.status == VpnStatus.CONNECTED &&
                    (_state.value.externalIp == null || _state.value.externalIp == prevIp)
                ) {
                    delay(1200L)
                    refreshExternalIpInternal()
                }
            } else {
                _state.value = _state.value.copy(
                    isHandshakeEstablished = false,
                    isVerifyingHandshake = false,
                    statusDetailRu = "Нет ответа от сервера",
                    errorMessage = "Сервер не отвечает на рукопожатие. Выберите другой сервер или нажмите «Быстрый сервер»."
                )
            }
        }
    }

    fun disconnect() {
        isUserDisconnect = true
        lastConfigTextCache = null
        reconnectAttempts = 0
        connectJob?.cancel()
        connectJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        statsJob?.cancel()
        statsJob = null
        ipCheckJob?.cancel()
        ipCheckJob = null
        unregisterNetworkWatcher()

        _state.value = _state.value.copy(
            status = VpnStatus.DISCONNECTED,
            rxBytes = 0L,
            txBytes = 0L,
            connectedSinceMs = 0L,
            lastHandshakeMs = 0L,
            isHandshakeEstablished = false,
            isVerifyingHandshake = false,
            statusDetailRu = null,
            errorMessage = null
        )

        scope.launch {
            tunnelMutex.withLock {
                runCatching {
                    val backend = backendInstance
                    if (backend != null && backend.getState(tunnel) == Tunnel.State.UP) {
                        backend.setState(tunnel, Tunnel.State.DOWN, null)
                    }
                }
            }
            delay(500L)
            if (isUserDisconnect && _state.value.status == VpnStatus.DISCONNECTED) {
                refreshExternalIpInternal()
            }
        }
    }

    private data class TunnelStatsSnapshot(
        val rxBytes: Long = 0L,
        val txBytes: Long = 0L,
        val handshakeMs: Long = 0L
    )

    private fun readTunnelStatsSnapshot(): TunnelStatsSnapshot {
        return runCatching {
            val backend = backendInstance ?: return TunnelStatsSnapshot()
            val stats = backend.getStatistics(tunnel)
            var latestHs = 0L
            for (peerKey in stats.peers()) {
                val ps = stats.peer(peerKey) ?: continue
                if (ps.latestHandshakeEpochMillis() > latestHs) {
                    latestHs = ps.latestHandshakeEpochMillis()
                }
            }
            TunnelStatsSnapshot(
                rxBytes = stats.totalRx().coerceAtLeast(0L),
                txBytes = stats.totalTx().coerceAtLeast(0L),
                handshakeMs = latestHs
            )
        }.getOrDefault(TunnelStatsSnapshot())
    }

    private fun startStatsPolling() {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive && !isUserDisconnect && _state.value.status == VpnStatus.CONNECTED) {
                val snap = readTunnelStatsSnapshot()
                val cur = _state.value
                val hasTraffic = snap.handshakeMs > 0L || snap.rxBytes > 0L
                val isStale = snap.handshakeMs > 0L &&
                    (System.currentTimeMillis() - snap.handshakeMs > HANDSHAKE_STALE_MS)
                _state.value = cur.copy(
                    rxBytes = snap.rxBytes,
                    txBytes = snap.txBytes,
                    lastHandshakeMs = if (snap.handshakeMs > 0L) snap.handshakeMs else cur.lastHandshakeMs,
                    isHandshakeEstablished = hasTraffic && !isStale,
                    isVerifyingHandshake = cur.isVerifyingHandshake && !hasTraffic,
                    statusDetailRu = when {
                        hasTraffic && !isStale -> "Соединение установлено"
                        isStale -> "Связь устарела — переподключение…"
                        else -> cur.statusDetailRu
                    }
                )
                if (isStale && cur.autoReconnect && reconnectJob?.isActive != true) {
                    scheduleReconnect("Рукопожатие устарело — обновляем туннель…", delayMs = 800L)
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
        if (_state.value.status == VpnStatus.CONNECTED &&
            !_state.value.isHandshakeEstablished &&
            _state.value.isVerifyingHandshake
        ) {
            return@withContext
        }

        _state.value = _state.value.copy(isCheckingIp = true)
        var foundIp: String? = null
        var foundCountry: String? = null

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
            measureAllServerPingsInternal()
        }
    }

    fun selectFastestServer(autoConnectIfDisconnected: Boolean = false) {
        if (_state.value.isPickingBestServer) return
        scope.launch {
            _state.value = _state.value.copy(isPickingBestServer = true, errorMessage = null)
            val results = measureAllServerPingsInternal()
            val best = results
                .filter { it.second != null }
                .minByOrNull { it.second!! }
            _state.value = _state.value.copy(isPickingBestServer = false)
            if (best != null) {
                val (bestId, _) = best
                val shouldConnect = autoConnectIfDisconnected ||
                    _state.value.status == VpnStatus.CONNECTED ||
                    _state.value.status == VpnStatus.CONNECTING
                prefs.edit().putString(KEY_ACTIVE_SERVER_ID, bestId).apply()
                _state.value = _state.value.copy(activeServerId = bestId, errorMessage = null)
                if (shouldConnect && needsVpnPermissionIntent() == null) {
                    connect(bestId)
                }
            } else {
                _state.value = _state.value.copy(
                    errorMessage = "Ни один сервер не ответил на проверку задержки. Проверьте интернет."
                )
            }
        }
    }

    private suspend fun measureAllServerPingsInternal(): List<Pair<String, Int?>> {
        val list = _state.value.servers
        _state.value = _state.value.copy(
            servers = list.map { it.copy(isPinging = true, pingFailed = false) }
        )
        return coroutineScope {
            val results = list.map { srv ->
                async(Dispatchers.IO) {
                    val rtt = measureServerReachabilityMs(srv.endpointHost, srv.endpointPort)
                    srv.id to rtt
                }
            }.awaitAll()
            val resultMap = results.toMap()
            _state.value = _state.value.copy(
                servers = _state.value.servers.map { item ->
                    val rtt = resultMap[item.id]
                    item.copy(
                        pingMs = rtt,
                        isPinging = false,
                        pingFailed = rtt == null
                    )
                }
            )
            results
        }
    }

    /**
     * Measures genuine network round-trip latency against the VPN endpoint host:
     * 1) TCP connect probe on port 443 and endpoint port (an RST/ConnectException still returns real RTT!)
     * 2) Fallback ICMP/echo probe via InetAddress.isReachable(1200)
     * Never fakes RTT from blind UDP send() timing — returns null if unreachable.
     */
    private fun measureServerReachabilityMs(host: String, port: Int): Int? {
        val portsToTry = listOf(443, port).distinct().filter { it in 1..65535 }
        for (targetPort in portsToTry) {
            val probeStart = System.nanoTime()
            var responded = false
            Socket().use { sock ->
                try {
                    sock.connect(InetSocketAddress(host, targetPort), 1200)
                    responded = true
                } catch (_: java.net.ConnectException) {
                    // Remote host replied with TCP RST -> accurate network RTT measured
                    responded = true
                } catch (_: Exception) {
                    responded = false
                }
            }
            if (responded) {
                return ((System.nanoTime() - probeStart) / 1_000_000L).toInt().coerceIn(1, 1500)
            }
        }

        return runCatching {
            val addr = InetAddress.getByName(host)
            val elapsed = measureTimeMillis {
                if (!addr.isReachable(1200)) {
                    throw IllegalStateException("unreachable")
                }
            }
            elapsed.toInt().coerceIn(1, 1500)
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
        private const val KEY_MTU = "vpn_mtu"
        private const val KEY_IPV4_ONLY = "vpn_ipv4_only"
        private const val KEY_USE_PUBLIC_DNS = "vpn_use_public_dns"
        private const val KEY_CUSTOM_SERVERS_JSON = "custom_servers_json"
        private const val TUNNEL_NAME = "nexasearch_vpn"

        private const val DEFAULT_KEEPALIVE_SEC = 25
        private const val HANDSHAKE_TIMEOUT_MS = 9_000L
        private const val HANDSHAKE_STALE_MS = 180_000L
        private const val MAX_RECONNECT_ATTEMPTS = 3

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
