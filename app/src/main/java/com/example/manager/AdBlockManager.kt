package com.example.manager

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

enum class BlockedCategory(val labelRu: String) {
    AD("Реклама"),
    TRACKER("Трекер")
}

data class BlockedRequestEntry(
    val id: Long,
    val host: String,
    val url: String,
    val pageHost: String,
    val category: BlockedCategory,
    val timestamp: Long = System.currentTimeMillis()
)

data class AdBlockStats(
    val totalRuleCount: Int = 0,
    val sessionBlockedCount: Int = 0,
    val lastUpdatedMillis: Long = 0L,
    val isUpdating: Boolean = false
)

/**
 * EasyList / EasyPrivacy domain & path filter engine designed for mobile WebView:
 * - Zero impact on main frame navigation, OAuth flows, CAPTCHA iframes, or payment checkouts
 * - Independent Ad Block and Tracker Protection toggles with categorized request logging
 * - Supports per-site exemptions and online filter refreshes
 */
class AdBlockManager(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val filterFile = File(context.filesDir, "adblock_filters.txt")

    @Volatile
    private var adBlockedDomains: Set<String> = defaultAdServerDomains()

    @Volatile
    private var trackerBlockedDomains: Set<String> = defaultPrivacyTrackerDomains()

    @Volatile
    private var exemptHosts: Set<String> = emptySet()

    private val sessionBlockedCounter = AtomicInteger(0)
    private val entryIdSeq = AtomicLong(1L)

    private val _stats = MutableStateFlow(
        AdBlockStats(
            totalRuleCount = adBlockedDomains.size + trackerBlockedDomains.size,
            sessionBlockedCount = 0,
            lastUpdatedMillis = if (filterFile.exists()) filterFile.lastModified() else 0L
        )
    )
    val stats: StateFlow<AdBlockStats> = _stats.asStateFlow()

    private val _blockedLog = MutableStateFlow<List<BlockedRequestEntry>>(emptyList())
    val blockedLog: StateFlow<List<BlockedRequestEntry>> = _blockedLog.asStateFlow()

    init {
        loadSavedFiltersIfAvailable()
    }

    fun setExemptHosts(hosts: Set<String>) {
        exemptHosts = hosts.map { it.lowercase().removePrefix("www.") }.toSet()
    }

    fun getRuleCount(): Int = adBlockedDomains.size + trackerBlockedDomains.size

    fun clearBlockedLog() {
        _blockedLog.value = emptyList()
    }

    fun classifyBlockedRequest(
        pageUrl: String?,
        request: WebResourceRequest,
        adBlockEnabled: Boolean,
        trackerProtectionEnabled: Boolean
    ): BlockedCategory? {
        if (!adBlockEnabled && !trackerProtectionEnabled) return null
        if (request.isForMainFrame) return null

        val reqUri = request.url ?: return null
        val scheme = reqUri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null

        val pageHost = pageUrl?.let { runCatching { Uri.parse(it).host?.lowercase()?.removePrefix("www.") }.getOrNull() }
        if (pageHost != null && isHostInSet(pageHost, exemptHosts)) {
            return null
        }

        val reqHost = reqUri.host?.lowercase()?.removePrefix("www.") ?: return null

        // Critical safeguard: never block auth, OAuth, payment checkouts, or CAPTCHA verification providers
        if (isHostInSet(reqHost, protectedAuthAndCaptchaDomains)) {
            return null
        }

        val isSameSite = pageHost != null &&
            (reqHost == pageHost || reqHost.endsWith(".$pageHost") || pageHost.endsWith(".$reqHost"))

        val fullUrlLower = reqUri.toString().lowercase()

        if (trackerProtectionEnabled) {
            if (!isSameSite && isHostInSet(reqHost, trackerBlockedDomains)) {
                return BlockedCategory.TRACKER
            }
            if (trackerUrlPathFragments.any { fullUrlLower.contains(it) }) {
                return BlockedCategory.TRACKER
            }
        }

        if (adBlockEnabled) {
            if (!isSameSite && isHostInSet(reqHost, adBlockedDomains)) {
                return BlockedCategory.AD
            }
            if (adUrlPathFragments.any { fullUrlLower.contains(it) }) {
                return BlockedCategory.AD
            }
        }

        return null
    }

    fun shouldBlockRequest(
        pageUrl: String?,
        request: WebResourceRequest,
        enabled: Boolean
    ): Boolean = classifyBlockedRequest(pageUrl, request, enabled, enabled) != null

    fun shouldBlockRequest(
        pageUrl: String?,
        request: WebResourceRequest,
        adBlockEnabled: Boolean,
        trackerProtectionEnabled: Boolean
    ): Boolean = classifyBlockedRequest(pageUrl, request, adBlockEnabled, trackerProtectionEnabled) != null

    fun interceptRequest(
        pageUrl: String?,
        request: WebResourceRequest,
        adBlockEnabled: Boolean,
        trackerProtectionEnabled: Boolean = adBlockEnabled,
        onBlocked: ((host: String, category: BlockedCategory) -> Unit)? = null
    ): WebResourceResponse? {
        val category = classifyBlockedRequest(pageUrl, request, adBlockEnabled, trackerProtectionEnabled)
        if (category != null) {
            val count = sessionBlockedCounter.incrementAndGet()
            _stats.value = _stats.value.copy(sessionBlockedCount = count)
            val reqUrl = request.url?.toString().orEmpty()
            val reqHost = request.url?.host?.lowercase()?.removePrefix("www.").orEmpty()
            val pageHost = pageUrl?.let {
                runCatching { Uri.parse(it).host?.lowercase()?.removePrefix("www.") }.getOrNull()
            }.orEmpty()

            val entry = BlockedRequestEntry(
                id = entryIdSeq.getAndIncrement(),
                host = reqHost,
                url = reqUrl,
                pageHost = pageHost,
                category = category
            )
            synchronized(_blockedLog) {
                val updated = listOf(entry) + _blockedLog.value
                _blockedLog.value = if (updated.size > 150) updated.take(150) else updated
            }
            onBlocked?.invoke(reqHost, category)
            return WebResourceResponse(
                "text/plain",
                "utf-8",
                ByteArrayInputStream(ByteArray(0))
            )
        }
        return null
    }

    suspend fun updateFiltersFromNetwork(): Result<Int> = withContext(Dispatchers.IO) {
        _stats.value = _stats.value.copy(isUpdating = true)
        try {
            val combinedAds = LinkedHashSet(defaultAdServerDomains())
            val combinedTrackers = LinkedHashSet(defaultPrivacyTrackerDomains())
            var fetchedAny = false

            runCatching {
                val req = Request.Builder()
                    .url("https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&showintro=0&mimetype=plaintext")
                    .header("User-Agent", "NexaSearch/2.1 Android")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val parsed = parseEasyListAndHostRules(resp.body?.string().orEmpty(), maxRules = 15000)
                        if (parsed.isNotEmpty()) {
                            combinedAds.addAll(parsed)
                            fetchedAny = true
                        }
                    }
                }
            }

            runCatching {
                val req = Request.Builder()
                    .url("https://v.firebog.net/hosts/Easyprivacy.txt")
                    .header("User-Agent", "NexaSearch/2.1 Android")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val parsed = parseEasyListAndHostRules(resp.body?.string().orEmpty(), maxRules = 15000)
                        if (parsed.isNotEmpty()) {
                            combinedTrackers.addAll(parsed)
                            fetchedAny = true
                        }
                    }
                }
            }

            if (!fetchedAny) {
                _stats.value = _stats.value.copy(isUpdating = false)
                return@withContext Result.failure(IllegalStateException("Нет сети или сервер списков недоступен"))
            }

            combinedAds.removeAll(protectedAuthAndCaptchaDomains)
            combinedTrackers.removeAll(protectedAuthAndCaptchaDomains)
            val serialized = buildList {
                combinedAds.forEach { add("AD:$it") }
                combinedTrackers.forEach { add("TR:$it") }
            }
            filterFile.writeText(serialized.joinToString("\n"))
            adBlockedDomains = combinedAds
            trackerBlockedDomains = combinedTrackers
            val totalRules = combinedAds.size + combinedTrackers.size
            val now = System.currentTimeMillis()
            _stats.value = _stats.value.copy(
                totalRuleCount = totalRules,
                lastUpdatedMillis = now,
                isUpdating = false
            )
            Result.success(totalRules)
        } catch (e: Exception) {
            _stats.value = _stats.value.copy(isUpdating = false)
            Result.failure(e)
        }
    }

    internal fun parseEasyListAndHostRules(rawText: String, maxRules: Int = 20000): Set<String> {
        val result = LinkedHashSet<String>()
        rawText.lineSequence().forEach { rawLine ->
            if (result.size >= maxRules) return@forEach
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("#") || line.startsWith("[")) return@forEach
            if (line.contains("##") || line.contains("#@#") || line.startsWith("@@")) return@forEach

            val candidate: String? = when {
                line.startsWith("||") -> {
                    line.removePrefix("||")
                        .substringBefore("^")
                        .substringBefore("/")
                        .substringBefore("$")
                }
                line.startsWith("0.0.0.0 ") || line.startsWith("127.0.0.1 ") -> {
                    line.substringAfter(" ").substringBefore("#").trim()
                }
                !line.contains("/") && !line.contains("*") && line.contains(".") -> line
                else -> null
            }

            val clean = candidate?.lowercase()?.removePrefix("www.")?.trim()
            if (!clean.isNullOrBlank() &&
                clean.contains('.') &&
                !clean.contains(' ') &&
                clean.length in 4..120 &&
                !isHostInSet(clean, protectedAuthAndCaptchaDomains)
            ) {
                result.add(clean)
            }
        }
        return result
    }

    private fun loadSavedFiltersIfAvailable() {
        runCatching {
            if (filterFile.exists()) {
                val savedAds = LinkedHashSet(defaultAdServerDomains())
                val savedTrackers = LinkedHashSet(defaultPrivacyTrackerDomains())
                filterFile.readLines().forEach { line ->
                    val trimmed = line.trim().lowercase()
                    when {
                        trimmed.startsWith("ad:") -> {
                            val d = trimmed.removePrefix("ad:")
                            if (d.contains('.')) savedAds.add(d)
                        }
                        trimmed.startsWith("tr:") -> {
                            val d = trimmed.removePrefix("tr:")
                            if (d.contains('.')) savedTrackers.add(d)
                        }
                        trimmed.isNotBlank() && trimmed.contains('.') -> savedAds.add(trimmed)
                    }
                }
                savedAds.removeAll(protectedAuthAndCaptchaDomains)
                savedTrackers.removeAll(protectedAuthAndCaptchaDomains)
                adBlockedDomains = savedAds
                trackerBlockedDomains = savedTrackers
                _stats.value = _stats.value.copy(
                    totalRuleCount = savedAds.size + savedTrackers.size,
                    lastUpdatedMillis = filterFile.lastModified()
                )
            }
        }
    }

    private fun isHostInSet(host: String, domainSet: Set<String>): Boolean {
        if (domainSet.isEmpty()) return false
        var current = host
        while (true) {
            if (domainSet.contains(current)) return true
            val dot = current.indexOf('.')
            if (dot == -1 || dot >= current.lastIndex) break
            current = current.substring(dot + 1)
        }
        return false
    }

    companion object {
        private val protectedAuthAndCaptchaDomains = setOf(
            "smartcaptcha.yandexcloud.net",
            "captcha-api.yandex.ru",
            "captcha-api.yandex.com",
            "passport.yandex.ru",
            "passport.yandex.com",
            "oauth.yandex.ru",
            "accounts.google.com",
            "apis.google.com",
            "recaptcha.net",
            "www.recaptcha.net",
            "hcaptcha.com",
            "challenges.cloudflare.com",
            "github.com",
            "auth.vk.com",
            "id.vk.com",
            "3ds.yoomoney.ru",
            "pay.sber.ru",
            "checkout.stripe.com"
        )

        private val adUrlPathFragments = listOf(
            "/pagead/js/adsbygoogle",
            "/pagead/show_ads",
            "doubleclick.net/gampad",
            "googlesyndication.com/pagead",
            "yandex.ru/ads/",
            "an.yandex.ru/meta",
            "/adfox/",
            "/banner/ad"
        )

        private val trackerUrlPathFragments = listOf(
            "mc.yandex.ru/watch/",
            "mc.yandex.ru/metrika/",
            "google-analytics.com/analytics.js",
            "googletagmanager.com/gtag/js"
        )

        fun defaultAdServerDomains(): Set<String> = setOf(
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "adservice.google.com",
            "adservice.google.ru",
            "pagead2.googlesyndication.com",
            "ads.youtube.com",
            "an.yandex.ru",
            "yandexadexchange.net",
            "ads.adfox.ru",
            "adfox.ru",
            "adriver.ru",
            "begun.ru",
            "ad.mail.ru",
            "r.mail.ru",
            "mytarget.mail.ru",
            "taboola.com",
            "outbrain.com",
            "criteo.com",
            "criteo.net",
            "pubmatic.com",
            "rubiconproject.com",
            "openx.net",
            "adnxs.com",
            "casalemedia.com",
            "smartadserver.com",
            "amazon-adsystem.com",
            "moatads.com",
            "adsrvr.org",
            "serving-sys.com",
            "bidswitch.net",
            "3lift.com",
            "mediavine.com",
            "mgid.com",
            "teads.tv",
            "advertising.com",
            "popads.net",
            "popcash.net",
            "propellerads.com",
            "exoclick.com"
        )

        fun defaultPrivacyTrackerDomains(): Set<String> = setOf(
            "google-analytics.com",
            "ssl.google-analytics.com",
            "googletagmanager.com",
            "mc.yandex.ru",
            "mc.yandex.com",
            "top-fwz1.mail.ru",
            "counter.yadro.ru",
            "scorecardresearch.com",
            "quantserve.com",
            "appsflyer.com",
            "app.adjust.com",
            "adjust.com",
            "branch.io",
            "amplitude.com",
            "mixpanel.com",
            "segment.io",
            "api.segment.io",
            "hotjar.com",
            "clarity.ms",
            "fullstory.com",
            "mouseflow.com",
            "newrelic.com",
            "bam.nr-data.net",
            "sentry.io",
            "omtrdc.net",
            "demdex.net",
            "krxd.net",
            "bluekai.com",
            "rlcdn.com",
            "tapad.com",
            "branchster.com",
            "connect.facebook.net",
            "pixel.facebook.com",
            "ads-twitter.com",
            "analytics.twitter.com",
            "ads.linkedin.com",
            "snap.licdn.com",
            "analytics.tiktok.com"
        )

        fun defaultEasyListAndPrivacyDomains(): Set<String> =
            defaultAdServerDomains() + defaultPrivacyTrackerDomains()
    }
}
