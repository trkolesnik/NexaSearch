package com.example.vpn

enum class VpnStatus(val labelRu: String) {
    DISCONNECTED("Отключён"),
    CONNECTING("Подключение…"),
    CONNECTED("Подключён"),
    ERROR("Ошибка подключения")
}

data class VpnServerProfile(
    val id: String,
    val assetFileName: String? = null,
    val serverCode: String,
    val countryRu: String,
    val flagEmoji: String,
    val endpointHost: String,
    val endpointPort: Int,
    val obfuscationSummary: String,
    val isBuiltIn: Boolean = true,
    val pingMs: Int? = null,
    val isPinging: Boolean = false,
    val pingFailed: Boolean = false
) {
    val endpoint: String get() = "$endpointHost:$endpointPort"
}

data class VpnUiState(
    val status: VpnStatus = VpnStatus.DISCONNECTED,
    val servers: List<VpnServerProfile> = emptyList(),
    val activeServerId: String = "nl_free_245",
    val externalIp: String? = null,
    val externalCountry: String? = null,
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val connectedSinceMs: Long = 0L,
    val lastHandshakeMs: Long = 0L,
    val isHandshakeEstablished: Boolean = false,
    val isVerifyingHandshake: Boolean = false,
    val statusDetailRu: String? = null,
    val autoReconnect: Boolean = true,
    val mtu: Int = DEFAULT_SAFE_MTU,
    val ipv4Only: Boolean = true,
    val usePublicDns: Boolean = false,
    val errorMessage: String? = null,
    val isCheckingIp: Boolean = false,
    val isPickingBestServer: Boolean = false
) {
    companion object {
        const val DEFAULT_SAFE_MTU = 1280
        val SUPPORTED_MTU_OPTIONS = listOf(1280, 1360, 1420)
    }
}

data class ParsedAwgConfig(
    val normalizedText: String,
    val serverCode: String,
    val endpointHost: String,
    val endpointPort: Int,
    val dnsServers: List<String>,
    val addresses: List<String>,
    val obfuscationSummary: String,
    val hasAmneziaParams: Boolean
)

object AwgConfigParser {
    private val serverCommentRegex = Regex("^#\\s*Server:\\s*(.+)$", RegexOption.IGNORE_CASE)

    fun parseAndValidate(rawText: String, fallbackName: String = "Мой сервер"): Result<ParsedAwgConfig> {
        val cleanedLines = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lines()
            .map { it.trim() }

        if (cleanedLines.none { it.isNotEmpty() }) {
            return Result.failure(IllegalArgumentException("Файл конфигурации пуст"))
        }

        var inInterface = false
        var inPeer = false
        var hasInterface = false
        var hasPeer = false

        var privateKey: String? = null
        var publicKey: String? = null
        var endpoint: String? = null
        var allowedIps: String? = null
        val addresses = mutableListOf<String>()
        val dns = mutableListOf<String>()
        var serverCode: String? = null

        var jc: Int? = null
        var hasI1 = false
        var hasS = false
        var hasH = false

        for (line in cleanedLines) {
            if (line.isEmpty()) continue
            if (line.startsWith("#") || line.startsWith(";")) {
                val match = serverCommentRegex.matchEntire(line)
                if (match != null) {
                    serverCode = match.groupValues[1].trim()
                }
                continue
            }
            if (line.equals("[Interface]", ignoreCase = true)) {
                inInterface = true
                inPeer = false
                hasInterface = true
                continue
            }
            if (line.equals("[Peer]", ignoreCase = true)) {
                inInterface = false
                inPeer = true
                hasPeer = true
                continue
            }
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) continue
            val key = line.substring(0, eqIdx).trim()
            val value = line.substring(eqIdx + 1).trim()
            if (value.isEmpty()) continue

            if (inInterface) {
                when (key.lowercase()) {
                    "privatekey" -> privateKey = value
                    "address" -> addresses.addAll(value.split(',').map { it.trim() }.filter { it.isNotEmpty() })
                    "dns" -> dns.addAll(value.split(',').map { it.trim() }.filter { it.isNotEmpty() })
                    "jc" -> jc = value.toIntOrNull()
                    "i1", "i2", "i3", "i4", "i5" -> hasI1 = true
                    "s1", "s2", "s3", "s4" -> hasS = true
                    "h1", "h2", "h3", "h4" -> hasH = true
                }
            } else if (inPeer) {
                when (key.lowercase()) {
                    "publickey" -> publicKey = value
                    "endpoint" -> endpoint = value
                    "allowedips" -> allowedIps = value
                }
            }
        }

        if (!hasInterface || !hasPeer) {
            return Result.failure(IllegalArgumentException("Конфигурация должна содержать секции [Interface] и [Peer]"))
        }
        if (privateKey.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("В конфигурации отсутствует приватный ключ"))
        }
        if (addresses.isEmpty()) {
            return Result.failure(IllegalArgumentException("В конфигурации отсутствует адрес туннеля"))
        }
        if (publicKey.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("В конфигурации отсутствует публичный ключ"))
        }
        if (endpoint.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("В конфигурации не указан адрес сервера"))
        }
        if (allowedIps.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("В конфигурации не указаны разрешённые сети"))
        }

        val (host, port) = parseEndpoint(endpoint)
            ?: return Result.failure(IllegalArgumentException("Неверный формат адреса сервера в файле"))

        val isAwg = jc != null || hasI1 || hasS || hasH
        val obfSummary = if (isAwg) "Усиленная маскировка трафика" else "Защищённый туннель"

        val normalized = cleanedLines.filter { it.isNotEmpty() }.joinToString("\n")
        return Result.success(
            ParsedAwgConfig(
                normalizedText = normalized,
                serverCode = serverCode ?: fallbackName.ifBlank { "Мой сервер" },
                endpointHost = host,
                endpointPort = port,
                dnsServers = dns,
                addresses = addresses,
                obfuscationSummary = obfSummary,
                hasAmneziaParams = isAwg
            )
        )
    }

    /**
     * Applies runtime stability tuning without mutating the user's original stored .conf file:
     * - Forces safe MTU (e.g. 1280) to prevent LTE/CGNAT fragmentation stalls.
     * - Injects PersistentKeepalive (default 25s) into [Peer] when absent so NAT mappings stay open.
     * - Optionally limits Address, DNS, and AllowedIPs to IPv4 only to avoid IPv6 timeout hangs.
     * - Optionally overrides DNS with fast public resolvers (1.1.1.1, 8.8.8.8).
     */
    fun applyConnectionOptimizations(
        normalizedText: String,
        mtuOverride: Int = VpnUiState.DEFAULT_SAFE_MTU,
        keepaliveSeconds: Int = 25,
        ipv4Only: Boolean = true,
        usePublicDns: Boolean = false
    ): String {
        val safeMtu = mtuOverride.coerceIn(1280, 1420)
        val lines = normalizedText.lines()
        val out = mutableListOf<String>()

        var section = ""
        var sawMtu = false
        var sawDns = false
        var peerHasKeepalive = false
        var hasSeenPeer = false

        fun flushPeerKeepaliveIfNeeded() {
            if (section == "peer" && !peerHasKeepalive && keepaliveSeconds > 0) {
                out.add("PersistentKeepalive = $keepaliveSeconds")
            }
        }

        fun flushInterfaceDefaultsIfNeeded() {
            if (section == "interface") {
                if (!sawMtu) {
                    out.add("MTU = $safeMtu")
                    sawMtu = true
                }
                if (!sawDns && usePublicDns) {
                    out.add("DNS = 1.1.1.1, 8.8.8.8")
                    sawDns = true
                }
            }
        }

        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.equals("[Interface]", ignoreCase = true)) {
                flushPeerKeepaliveIfNeeded()
                section = "interface"
                out.add(line)
                continue
            }
            if (line.equals("[Peer]", ignoreCase = true)) {
                flushInterfaceDefaultsIfNeeded()
                flushPeerKeepaliveIfNeeded()
                section = "peer"
                hasSeenPeer = true
                peerHasKeepalive = false
                out.add(line)
                continue
            }
            if (line.startsWith("#") || line.startsWith(";")) {
                out.add(line)
                continue
            }

            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) {
                out.add(line)
                continue
            }
            val key = line.substring(0, eqIdx).trim()
            val value = line.substring(eqIdx + 1).trim()
            val keyLower = key.lowercase()

            when {
                section == "interface" && keyLower == "mtu" -> {
                    sawMtu = true
                    out.add("MTU = $safeMtu")
                }
                section == "interface" && keyLower == "address" && ipv4Only -> {
                    val v4 = filterIpv4List(value)
                    out.add("Address = ${if (v4.isNotEmpty()) v4.joinToString(", ") else value}")
                }
                section == "interface" && keyLower == "dns" -> {
                    sawDns = true
                    if (usePublicDns) {
                        out.add("DNS = 1.1.1.1, 8.8.8.8")
                    } else if (ipv4Only) {
                        val v4 = filterIpv4List(value)
                        if (v4.isNotEmpty()) {
                            out.add("DNS = ${v4.joinToString(", ")}")
                        } else {
                            out.add("DNS = 1.1.1.1, 8.8.8.8")
                        }
                    } else {
                        out.add("DNS = $value")
                    }
                }
                section == "peer" && keyLower == "allowedips" && ipv4Only -> {
                    val v4 = filterIpv4List(value)
                    out.add("AllowedIPs = ${if (v4.isNotEmpty()) v4.joinToString(", ") else value}")
                }
                section == "peer" && keyLower == "persistentkeepalive" -> {
                    peerHasKeepalive = true
                    val parsed = value.toIntOrNull()
                    if (parsed == null || parsed <= 0) {
                        out.add("PersistentKeepalive = $keepaliveSeconds")
                    } else {
                        out.add("PersistentKeepalive = $parsed")
                    }
                }
                else -> out.add(line)
            }
        }

        if (section == "interface") {
            flushInterfaceDefaultsIfNeeded()
        } else if (hasSeenPeer) {
            flushPeerKeepaliveIfNeeded()
        }
        return out.joinToString("\n")
    }

    private fun filterIpv4List(csv: String): List<String> =
        csv.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.contains(':') }

    fun parseEndpoint(endpoint: String): Pair<String, Int>? {
        val trimmed = endpoint.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("[")) {
            val closeIdx = trimmed.indexOf("]:")
            if (closeIdx <= 1) null
            else {
                val host = trimmed.substring(1, closeIdx)
                val port = trimmed.substring(closeIdx + 2).toIntOrNull() ?: return null
                if (port in 1..65535) host to port else null
            }
        } else {
            val colonIdx = trimmed.lastIndexOf(':')
            if (colonIdx <= 0) null
            else {
                val host = trimmed.substring(0, colonIdx).trim()
                val port = trimmed.substring(colonIdx + 1).trim().toIntOrNull() ?: return null
                if (host.isNotEmpty() && port in 1..65535) host to port else null
            }
        }
    }

    fun maskKey(key: String): String {
        val clean = key.trim()
        if (clean.length <= 10) return "••••••"
        return "${clean.take(4)}••••${clean.takeLast(4)}"
    }
}
