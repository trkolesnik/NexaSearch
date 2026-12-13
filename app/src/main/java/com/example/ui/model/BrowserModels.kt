package com.example.ui.model

import android.content.Intent
import android.net.http.SslError
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import com.example.data.db.DownloadEntity

enum class AppDestination {
    BROWSER,
    TABS,
    BOOKMARKS,
    HISTORY,
    DOWNLOADS,
    PASSWORDS,
    EXTENSIONS,
    VPN,
    SETTINGS,
    QR_SCANNER,
    PDF_VIEWER
}

data class BrowserTab(
    val id: String,
    val url: String = "",
    val title: String = "Новая вкладка",
    val isPrivate: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val thumbnailPath: String? = null,
    val position: Int = 0,
    val sslIssuer: String? = null,
    val sslSubject: String? = null,
    val pageLoadError: String? = null,
    val blockedTrackersCount: Int = 0,
    val groupName: String? = null
) {
    val isHomePage: Boolean get() = url.isBlank() || url == "about:blank"
    val isSecure: Boolean get() = url.startsWith("https://", ignoreCase = true)
    val isHttpInsecure: Boolean get() = url.startsWith("http://", ignoreCase = true)
}

data class TranslationState(
    val isBarVisible: Boolean = false,
    val isTranslating: Boolean = false,
    val isTranslated: Boolean = false,
    val sourceLangCode: String = "auto",
    val detectedSourceLang: String? = null,
    val targetLangCode: String = "ru",
    val errorMessage: String? = null
)

data class SelectedTextTranslationState(
    val isVisible: Boolean = false,
    val originalText: String = "",
    val translatedText: String = "",
    val sourceLangCode: String = "auto",
    val detectedSourceLang: String? = null,
    val targetLangCode: String = "ru",
    val isTranslating: Boolean = false,
    val errorMessage: String? = null
)

sealed class NexaIslandState {
    data object Hidden : NexaIslandState()
    data class LoadingPage(val domain: String, val progress: Int, val isPrivate: Boolean) : NexaIslandState()
    data class Downloading(
        val downloadId: Long,
        val fileName: String,
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long
    ) : NexaIslandState()
    data class DownloadDone(val download: DownloadEntity) : NexaIslandState()
    data class Notice(val message: String, val isWarning: Boolean = false) : NexaIslandState()
    data class ActiveTabReturn(val domain: String, val title: String) : NexaIslandState()
}

data class LinkLongPressPrompt(
    val url: String,
    val title: String = "",
    val imageUrl: String? = null
)

data class SavePasswordPrompt(
    val host: String,
    val originUrl: String,
    val username: String,
    val password: String,
    val isUpdate: Boolean
)

data class AutofillSuggestion(
    val id: Long,
    val host: String,
    val username: String
)

data class PhishingPrompt(
    val url: String,
    val reason: String,
    val tabId: String
)

data class SslWarningPrompt(
    val url: String,
    val error: SslError,
    val handler: SslErrorHandler
)

data class ExternalIntentPrompt(
    val url: String,
    val intent: Intent
)

data class SitePermissionPrompt(
    val host: String,
    val permissionType: SitePermissionType,
    val webPermissionRequest: PermissionRequest? = null,
    val geoCallback: GeolocationPermissions.Callback? = null,
    val geoOrigin: String? = null
)

enum class SitePermissionType(val labelRu: String) {
    GEOLOCATION("Геолокация"),
    CAMERA("Камера"),
    MICROPHONE("Микрофон"),
    CAMERA_AND_MIC("Камера и микрофон")
}

data class ReaderArticle(
    val title: String,
    val url: String,
    val content: String,
    val author: String? = null,
    val publishedDate: String? = null,
    val images: List<String> = emptyList()
)

data class FindInPageState(
    val isVisible: Boolean = false,
    val query: String = "",
    val activeMatchIndex: Int = 0,
    val totalMatches: Int = 0
)

enum class HistoryClearPeriod(val labelRu: String) {
    LAST_HOUR("За последний час"),
    LAST_24_HOURS("За последние 24 часа"),
    LAST_7_DAYS("За 7 дней"),
    ALL_TIME("За всё время")
}
