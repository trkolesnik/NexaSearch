package com.example.manager

import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import com.example.data.db.NexaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class PhishingCheckResult(
    val isSuspicious: Boolean,
    val reasonRu: String = ""
)

class PrivacyManager(
    private val context: Context,
    private val database: NexaDatabase
) {
    private val knownPhishingDomains = setOf(
        "login-apple-verify.com",
        "secure-paypal-update.com",
        "sberbank-bonus-verify.ru",
        "gosuslugi-vyplata-info.ru",
        "tinkoff-podarok-check.ru",
        "yandex-prize-claim.ru",
        "vk-free-stickers-auth.ru",
        "telegram-premium-free-gift.com",
        "wallet-connect-airdrop-claim.xyz"
    )

    private val highRiskPatterns = listOf(
        "xn--"
    )

    private val brandSpoofKeywords = listOf(
        "sberbank", "gosuslugi", "tinkoff", "vtb", "paypal", "appleid", "binance", "metamask"
    )

    fun evaluateUrlSafety(url: String): PhishingCheckResult {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return PhishingCheckResult(false)
        val host = uri.host?.lowercase() ?: return PhishingCheckResult(false)

        if (knownPhishingDomains.any { host == it || host.endsWith(".$it") }) {
            return PhishingCheckResult(
                isSuspicious = true,
                reasonRu = "Домен $host находится в локальном списке известных фишинговых ресурсов."
            )
        }

        if (highRiskPatterns.any { host.contains(it) } &&
            brandSpoofKeywords.any { url.lowercase().contains(it) }
        ) {
            return PhishingCheckResult(
                isSuspicious = true,
                reasonRu = "Обнаружен подозрительный IDN/Punycode-домен ($host), возможная подмена адреса."
            )
        }

        if (!uri.userInfo.isNullOrBlank()) {
            return PhishingCheckResult(
                isSuspicious = true,
                reasonRu = "URL содержит скрытые учётные данные (@), что часто используется для фишинга."
            )
        }

        return PhishingCheckResult(false)
    }

    suspend fun clearBrowsingData(
        clearHistory: Boolean,
        clearSearchQueries: Boolean,
        clearCookies: Boolean,
        clearCache: Boolean,
        clearWebStorage: Boolean,
        clearOfflinePages: Boolean,
        clearPasswords: Boolean = false,
        activeWebView: WebView?
    ) {
        if (clearHistory) {
            withContext(Dispatchers.IO) { database.historyDao().clearAll() }
        }
        if (clearSearchQueries) {
            withContext(Dispatchers.IO) { database.searchQueryDao().clearAll() }
        }
        if (clearCookies) {
            withContext(Dispatchers.Main) {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
            }
        }
        if (clearCache) {
            withContext(Dispatchers.Main) {
                activeWebView?.clearCache(true)
            }
            withContext(Dispatchers.IO) {
                context.cacheDir.listFiles()?.forEach { file ->
                    if (file.name != "tab_thumbs") file.deleteRecursively()
                }
            }
        }
        if (clearWebStorage) {
            withContext(Dispatchers.Main) {
                WebStorage.getInstance().deleteAllData()
            }
        }
        if (clearOfflinePages) {
            withContext(Dispatchers.IO) {
                val offlineDir = File(context.filesDir, "offline_pages")
                offlineDir.deleteRecursively()
                database.offlinePageDao().clearAll()
            }
        }
        if (clearPasswords) {
            withContext(Dispatchers.IO) { database.credentialDao().clearAll() }
        }
    }

    fun clearIncognitoSessionData(webView: WebView? = null) {
        runCatching {
            webView?.stopLoading()
            webView?.clearHistory()
            webView?.clearFormData()
            webView?.clearCache(true)
            val cm = CookieManager.getInstance()
            cm.removeSessionCookies(null)
            cm.flush()
        }
    }
}
