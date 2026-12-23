package com.example.manager

import android.content.Context
import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

data class WebViewPasskeyDiagnostics(
    val isFeatureSupported: Boolean,
    val activeSupportMode: Int,
    val webViewPackageName: String?,
    val webViewVersionName: String?
) {
    val isBrowserModeActive: Boolean
        get() = isFeatureSupported &&
            activeSupportMode == WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER

    val statusLabelRu: String
        get() = when {
            !isFeatureSupported -> "Не поддерживается текущей версией WebView"
            activeSupportMode == WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER ->
                "Ключи доступа (Passkeys) включены для сайтов"
            activeSupportMode == WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_APP ->
                "Ограниченный режим (только для привязанных доменов)"
            else -> "Отключено системным компонентом WebView"
        }

    val webViewSummaryRu: String
        get() = if (!webViewVersionName.isNullOrBlank()) {
            "WebView: $webViewVersionName"
        } else {
            "Версия WebView не определена"
        }
}

/**
 * Configures native WebAuthn / Passkey support inside Android WebView using
 * androidx.webkit.WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER.
 */
object WebViewPasskeyHelper {

    @Volatile
    private var lastObservedMode: Int? = null

    fun enableForBrowser(webView: WebView): Int {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION)) {
            lastObservedMode = WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_NONE
            return WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_NONE
        }
        val mode = runCatching {
            WebSettingsCompat.setWebAuthenticationSupport(
                webView.settings,
                WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER
            )
            val actual = WebSettingsCompat.getWebAuthenticationSupport(webView.settings)
            if (actual == WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_NONE) {
                // Fallback check in case browser mode was rejected by older WebView builds
                WebSettingsCompat.setWebAuthenticationSupport(
                    webView.settings,
                    WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_APP
                )
                WebSettingsCompat.getWebAuthenticationSupport(webView.settings)
            } else {
                actual
            }
        }.getOrDefault(WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_NONE)
        lastObservedMode = mode
        return mode
    }

    fun getDiagnostics(context: Context): WebViewPasskeyDiagnostics {
        val pkgInfo = runCatching { WebViewCompat.getCurrentWebViewPackage(context) }.getOrNull()
        val supported = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION)
        }.getOrDefault(false)

        val activeMode = when {
            !supported -> WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_NONE
            lastObservedMode != null -> lastObservedMode!!
            else -> runCatching {
                val probe = WebView(context)
                try {
                    enableForBrowser(probe)
                } finally {
                    probe.destroy()
                }
            }.getOrDefault(WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_NONE)
        }

        return WebViewPasskeyDiagnostics(
            isFeatureSupported = supported,
            activeSupportMode = activeMode,
            webViewPackageName = pkgInfo?.packageName,
            webViewVersionName = pkgInfo?.versionName
        )
    }
}
