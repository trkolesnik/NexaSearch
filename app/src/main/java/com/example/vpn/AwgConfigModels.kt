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
    val isPinging: Boolean = false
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
    val autoReconnect: Boolean = true,
    val errorMessage: String? = null,
    val isCheckingIp: Boolean = false
)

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

    fun parseAndValidate(rawText: String, fallbackName: String = "Custom-AWG"): Result<ParsedAwgConfig> {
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
            return Result.failure(IllegalArgumentException("В [Interface] отсутствует PrivateKey"))
        }
        if (addresses.isEmpty()) {
            return Result.failure(IllegalArgumentException("В [Interface] отсутствует Address"))
        }
        if (publicKey.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("В [Peer] отсутствует PublicKey"))
        }
        if (endpoint.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("В [Peer] отсутствует Endpoint"))
        }
        if (allowedIps.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("В [Peer] отсутствует AllowedIPs"))
        }

        val (host, port) = parseEndpoint(endpoint)
            ?: return Result.failure(IllegalArgumentException("Неверный формат Endpoint: $endpoint"))

        val isAwg = jc != null || hasI1 || hasS || hasH
        val obfSummary = buildString {
            append(if (isAwg) "AmneziaWG" else "WireGuard")
            if (jc != null) append(" Jc=$jc")
            if (hasI1) append(" · CPS I1")
        }

        val normalized = cleanedLines.filter { it.isNotEmpty() }.joinToString("\n")
        return Result.success(
            ParsedAwgConfig(
                normalizedText = normalized,
                serverCode = serverCode ?: fallbackName.ifBlank { host },
                endpointHost = host,
                endpointPort = port,
                dnsServers = dns,
                addresses = addresses,
                obfuscationSummary = obfSummary,
                hasAmneziaParams = isAwg
            )
        )
    }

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
