package com.example.ui.viewmodel

import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.core.content.FileProvider
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.NexaApplication
import com.example.R
import com.example.data.db.BookmarkEntity
import com.example.data.db.DownloadEntity
import com.example.data.db.ExtensionEntity
import com.example.data.db.HistoryEntity
import com.example.data.db.OfflinePageEntity
import com.example.data.db.QuickLinkEntity
import com.example.data.db.SavedCredentialEntity
import com.example.data.db.SitePermissionEntity
import com.example.data.db.TabEntity
import com.example.data.prefs.BrowserSettings
import com.example.data.prefs.HomeLayoutStyle
import com.example.data.prefs.SearchEngine
import com.example.data.prefs.UiScalePreset
import com.example.data.prefs.UserAgentPreset
import com.example.data.prefs.WallpaperPreset
import com.example.manager.BlockedRequestEntry
import com.example.manager.BookmarkExchangeHelper
import com.example.manager.DownloadEvent
import com.example.manager.GoogleAuthManager
import com.example.manager.GoogleAuthUiState
import com.example.manager.SearchSuggestion
import com.example.manager.TranslationLanguage
import com.example.manager.TranslationManager
import com.example.manager.WebAppInstallHelper
import com.example.manager.WebAppInstallPrompt
import com.example.manager.WebViewPoolManager
import com.example.ui.browser.NexaWebScripts
import com.example.ui.model.AppDestination
import com.example.ui.model.AutofillSuggestion
import com.example.ui.model.BrowserTab
import com.example.ui.model.ExternalIntentPrompt
import com.example.ui.model.FindInPageState
import com.example.ui.model.HistoryClearPeriod
import com.example.ui.model.LinkLongPressPrompt
import com.example.ui.model.NexaIslandState
import com.example.ui.model.PhishingPrompt
import com.example.ui.model.ReaderArticle
import com.example.ui.model.SavePasswordPrompt
import com.example.ui.model.SelectedTextTranslationState
import com.example.ui.model.SitePermissionPrompt
import com.example.ui.model.SitePermissionType
import com.example.ui.model.SslWarningPrompt
import com.example.ui.model.TranslationState
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.ThemeMode
import com.example.vpn.VpnUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.UUID
import kotlin.math.ceil

/**
 * Pure scroll-direction tracker with cumulative delta hysteresis and transition cooldown
 * so address and bottom bars hide/show smoothly without jitter or WebView resize feedback loops.
 */
class ChromeScrollVisibilityTracker(
    private val topAlwaysVisiblePx: Int = 36,
    private val hideAfterScrollPx: Int = 160,
    private val hideDeltaPx: Int = 64,
    private val showDeltaPx: Int = 42,
    private val jitterDeadzonePx: Int = 3,
    private val transitionCooldownMs: Long = 320L
) {
    private var accumulatedDelta: Int = 0
    private var lastTransitionAtMs: Long = -transitionCooldownMs
    var isVisible: Boolean = true
        private set

    fun reset() {
        accumulatedDelta = 0
        isVisible = true
        lastTransitionAtMs = -transitionCooldownMs
    }

    fun onScroll(
        scrollY: Int,
        deltaY: Int,
        enabled: Boolean,
        nowMs: Long = android.os.SystemClock.uptimeMillis()
    ): Boolean {
        if (!enabled || scrollY <= topAlwaysVisiblePx) {
            accumulatedDelta = 0
            if (!isVisible) {
                isVisible = true
                lastTransitionAtMs = nowMs
            }
            return isVisible
        }
        if (kotlin.math.abs(deltaY) < jitterDeadzonePx) return isVisible
        if (nowMs - lastTransitionAtMs < transitionCooldownMs) return isVisible

        if ((deltaY > 0 && accumulatedDelta < 0) || (deltaY < 0 && accumulatedDelta > 0)) {
            accumulatedDelta = deltaY
        } else {
            accumulatedDelta += deltaY
        }

        if (isVisible && scrollY > hideAfterScrollPx && accumulatedDelta >= hideDeltaPx) {
            isVisible = false
            accumulatedDelta = 0
            lastTransitionAtMs = nowMs
        } else if (!isVisible && accumulatedDelta <= -showDeltaPx) {
            isVisible = true
            accumulatedDelta = 0
            lastTransitionAtMs = nowMs
        }
        return isVisible
    }
}

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NexaApplication
    private val db = app.database
    val settingsManager = app.settingsManager
    val searchManager = app.searchManager
    val privacyManager = app.privacyManager
    val downloadHelper = app.downloadHelper
    val adBlockManager = app.adBlockManager
    val translationManager = app.translationManager
    val passwordManager = app.passwordManager
    val extensionManager = app.extensionManager
    val vpnManager = app.vpnManager
    val vpnState: StateFlow<VpnUiState> = vpnManager.state
    val googleAuthManager: GoogleAuthManager = app.googleAuthManager
    val googleAuthState: StateFlow<GoogleAuthUiState> = googleAuthManager.state
    val adBlockStats = adBlockManager.stats
    val blockedRequestsLog: StateFlow<List<BlockedRequestEntry>> = adBlockManager.blockedLog
    val webViewPool = WebViewPoolManager(application)

    val settings: StateFlow<BrowserSettings> = settingsManager.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, BrowserSettings())

    val quickLinks: StateFlow<List<QuickLinkEntity>> = db.quickLinkDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentHistory: StateFlow<List<HistoryEntity>> = db.historyDao().observeRecentUnique()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allHistory: StateFlow<List<HistoryEntity>> = db.historyDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarks: StateFlow<List<BookmarkEntity>> = db.bookmarkDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarkFolders: StateFlow<List<String>> = db.bookmarkDao().observeFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<DownloadEntity>> = db.downloadDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val offlinePages: StateFlow<List<OfflinePageEntity>> = db.offlinePageDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sitePermissions: StateFlow<List<SitePermissionEntity>> = db.sitePermissionDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedCredentials: StateFlow<List<SavedCredentialEntity>> = passwordManager.credentialsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val extensions: StateFlow<List<ExtensionEntity>> = extensionManager.extensionsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _isInstallingExtension = MutableStateFlow(false)
    val isInstallingExtension: StateFlow<Boolean> = _isInstallingExtension.asStateFlow()

    private val _tabs = MutableStateFlow<List<BrowserTab>>(emptyList())
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow("")
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    val activeTab: StateFlow<BrowserTab?> = combine(_tabs, _activeTabId) { list, activeId ->
        list.firstOrNull { it.id == activeId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _destination = MutableStateFlow(AppDestination.BROWSER)
    val destination: StateFlow<AppDestination> = _destination.asStateFlow()

    private val _suggestions = MutableStateFlow<List<SearchSuggestion>>(emptyList())
    val suggestions: StateFlow<List<SearchSuggestion>> = _suggestions.asStateFlow()

    private val _isOmniboxFocused = MutableStateFlow(false)
    val isOmniboxFocused: StateFlow<Boolean> = _isOmniboxFocused.asStateFlow()

    private val _isFullscreen = MutableStateFlow(false)
    val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

    private val chromeScrollTracker = ChromeScrollVisibilityTracker()

    private val _isTopBarVisible = MutableStateFlow(true)
    val isTopBarVisible: StateFlow<Boolean> = _isTopBarVisible.asStateFlow()

    private val _isBottomBarVisible = MutableStateFlow(true)
    val isBottomBarVisible: StateFlow<Boolean> = _isBottomBarVisible.asStateFlow()

    private val _findInPage = MutableStateFlow(FindInPageState())
    val findInPage: StateFlow<FindInPageState> = _findInPage.asStateFlow()

    private val _readerArticle = MutableStateFlow<ReaderArticle?>(null)
    val readerArticle: StateFlow<ReaderArticle?> = _readerArticle.asStateFlow()

    private val _qrShareUrl = MutableStateFlow<String?>(null)
    val qrShareUrl: StateFlow<String?> = _qrShareUrl.asStateFlow()

    private val _webAppInstallPrompt = MutableStateFlow<WebAppInstallPrompt?>(null)
    val webAppInstallPrompt: StateFlow<WebAppInstallPrompt?> = _webAppInstallPrompt.asStateFlow()

    private val _pdfUriToView = MutableStateFlow<Uri?>(null)
    val pdfUriToView: StateFlow<Uri?> = _pdfUriToView.asStateFlow()

    private val _phishingPrompt = MutableStateFlow<PhishingPrompt?>(null)
    val phishingPrompt: StateFlow<PhishingPrompt?> = _phishingPrompt.asStateFlow()

    private val _sslWarningPrompt = MutableStateFlow<SslWarningPrompt?>(null)
    val sslWarningPrompt: StateFlow<SslWarningPrompt?> = _sslWarningPrompt.asStateFlow()

    private val _externalIntentPrompt = MutableStateFlow<ExternalIntentPrompt?>(null)
    val externalIntentPrompt: StateFlow<ExternalIntentPrompt?> = _externalIntentPrompt.asStateFlow()

    private val _sitePermissionPrompt = MutableStateFlow<SitePermissionPrompt?>(null)
    val sitePermissionPrompt: StateFlow<SitePermissionPrompt?> = _sitePermissionPrompt.asStateFlow()

    private val _translationState = MutableStateFlow(TranslationState())
    val translationState: StateFlow<TranslationState> = _translationState.asStateFlow()

    private val _selectedTextTranslation = MutableStateFlow(SelectedTextTranslationState())
    val selectedTextTranslation: StateFlow<SelectedTextTranslationState> = _selectedTextTranslation.asStateFlow()

    private val _linkLongPressPrompt = MutableStateFlow<LinkLongPressPrompt?>(null)
    val linkLongPressPrompt: StateFlow<LinkLongPressPrompt?> = _linkLongPressPrompt.asStateFlow()

    private val _savePasswordPrompt = MutableStateFlow<SavePasswordPrompt?>(null)
    val savePasswordPrompt: StateFlow<SavePasswordPrompt?> = _savePasswordPrompt.asStateFlow()

    private val _loginFormDetected = MutableStateFlow(false)
    private val _activeTabScrollY = MutableStateFlow(0)
    val activeTabScrollY: StateFlow<Int> = _activeTabScrollY.asStateFlow()

    val autofillSuggestions: StateFlow<List<AutofillSuggestion>> = combine(
        activeTab,
        savedCredentials,
        _loginFormDetected,
        settings
    ) { tab, creds, hasLoginForm, cfg ->
        if (!cfg.passwordAutofillEnabled || !hasLoginForm || tab == null || tab.isHomePage) {
            return@combine emptyList()
        }
        val pageHost = passwordManager.normalizeHost(tab.url)
        if (pageHost.isBlank()) return@combine emptyList()
        creds.filter { cred -> passwordManager.hostsMatch(pageHost, cred.host) }
            .map { cred -> AutofillSuggestion(id = cred.id, host = cred.host, username = cred.username) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _autoOpenDownloadEvent = MutableSharedFlow<DownloadEntity>(extraBufferCapacity = 4)
    val autoOpenDownloadEvent: SharedFlow<DownloadEntity> = _autoOpenDownloadEvent.asSharedFlow()

    private val _islandNotice = MutableStateFlow<NexaIslandState>(NexaIslandState.Hidden)
    private var noticeJob: Job? = null
    private var suggestionJob: Job? = null
    private val closedTabStack = ArrayDeque<BrowserTab>()
    private val destinationBackStack = ArrayDeque<AppDestination>()
    private val bypassedPhishingUrls = mutableSetOf<String>()
    private val autoTranslatedUrls = mutableSetOf<String>()
    private val autoFilledTabUrls = mutableSetOf<String>()
    private val resetHomeTabIds = mutableSetOf<String>()
    private var lastNormalTabId: String = ""

    val islandState: StateFlow<NexaIslandState> = combine(
        settings,
        activeTab,
        _destination,
        downloads,
        _islandNotice
    ) { cfg, tab, dest, dlList, notice ->
        if (!cfg.showNexaIsland) return@combine NexaIslandState.Hidden
        if (notice !is NexaIslandState.Hidden) return@combine notice

        val runningDl = dlList.firstOrNull { it.status == DownloadEntity.STATUS_RUNNING }
        if (runningDl != null) {
            val pct = if (runningDl.totalBytes > 0) {
                ((runningDl.downloadedBytes * 100) / runningDl.totalBytes).toInt().coerceIn(0, 100)
            } else 0
            return@combine NexaIslandState.Downloading(
                downloadId = runningDl.id,
                fileName = runningDl.fileName,
                progressPercent = pct,
                downloadedBytes = runningDl.downloadedBytes,
                totalBytes = runningDl.totalBytes,
                speedBytesPerSec = runningDl.speedBytesPerSec
            )
        }

        // Only show active tab return pill on secondary screens (tabs/bookmarks/history/downloads/settings)
        // Page loading progress is shown cleanly by the single progress bar in NexaAddressBar.
        if (dest != AppDestination.BROWSER && tab != null && !tab.isHomePage) {
            val domain = Uri.parse(tab.url).host ?: "Вкладка"
            return@combine NexaIslandState.ActiveTabReturn(domain, tab.title)
        }

        NexaIslandState.Hidden
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), NexaIslandState.Hidden)

    init {
        restoreTabs()
        observeDownloadEvents()
        observeAdBlockExemptions()
    }

    private fun observeAdBlockExemptions() {
        viewModelScope.launch {
            sitePermissions.collect { list ->
                val exempt = list.filter { it.adBlockDisabled }.map { it.host }.toSet()
                adBlockManager.setExemptHosts(exempt)
            }
        }
    }

    private fun restoreTabs() {
        viewModelScope.launch {
            val cfg = settingsManager.settingsFlow.first()
            _translationState.value = _translationState.value.copy(
                sourceLangCode = cfg.translationSourceLang,
                targetLangCode = cfg.translationTargetLang
            )
            val saved = if (cfg.restoreTabsOnLaunch) db.tabDao().getNormalTabsOnce() else emptyList()
            val existingTabs = _tabs.value
            if (saved.isNotEmpty()) {
                val restored = saved.mapIndexed { idx, e ->
                    BrowserTab(
                        id = e.id,
                        url = e.url,
                        title = e.title.ifBlank { "Новая вкладка" },
                        isPrivate = false,
                        thumbnailPath = e.thumbnailPath,
                        position = idx,
                        groupName = e.groupName
                    )
                }
                if (existingTabs.isEmpty()) {
                    _tabs.value = restored
                    val targetActive = restored.firstOrNull { it.id == cfg.activeTabId }?.id ?: restored.first().id
                    _activeTabId.value = targetActive
                    lastNormalTabId = targetActive
                } else {
                    val existingIds = existingTabs.map { it.id }.toSet()
                    val merged = (restored.filterNot { it.id in existingIds } + existingTabs)
                        .mapIndexed { idx, t -> t.copy(position = idx) }
                    _tabs.value = merged
                }
            } else if (existingTabs.isEmpty()) {
                createNewTab(isPrivate = false, url = "")
            }
        }
    }

    private fun observeDownloadEvents() {
        viewModelScope.launch {
            downloadHelper.events.collect { event ->
                when (event) {
                    is DownloadEvent.Started -> showIslandNotice("Скачивание: ${event.fileName}")
                    is DownloadEvent.Completed -> {
                        showIslandState(NexaIslandState.DownloadDone(event.download), 5000L)
                        if (event.autoOpen) {
                            _autoOpenDownloadEvent.tryEmit(event.download)
                        }
                    }
                    is DownloadEvent.Failed -> showIslandNotice("Ошибка загрузки: ${event.fileName}", isWarning = true)
                }
            }
        }
    }

    fun cancelDownloadById(downloadId: Long) {
        downloadHelper.cancelDownloadById(downloadId)
    }

    fun showIslandNotice(message: String, isWarning: Boolean = false, durationMs: Long = 2600L) {
        showIslandState(NexaIslandState.Notice(message, isWarning), durationMs)
    }

    private fun showIslandState(state: NexaIslandState, durationMs: Long) {
        noticeJob?.cancel()
        _islandNotice.value = state
        noticeJob = viewModelScope.launch {
            delay(durationMs)
            _islandNotice.value = NexaIslandState.Hidden
        }
    }

    fun dismissIslandNotice() {
        noticeJob?.cancel()
        _islandNotice.value = NexaIslandState.Hidden
    }

    fun navigateTo(dest: AppDestination) {
        val current = _destination.value
        if (current == dest) return
        if (dest == AppDestination.BROWSER) {
            destinationBackStack.clear()
        } else {
            if (current == AppDestination.BROWSER) {
                captureActiveThumbnail()
                destinationBackStack.clear()
            } else {
                destinationBackStack.addLast(current)
            }
        }
        _destination.value = dest
    }

    fun navigateBackDestination() {
        val prev = destinationBackStack.removeLastOrNull() ?: AppDestination.BROWSER
        _destination.value = prev
    }

    fun createNewTab(isPrivate: Boolean = false, url: String = "", switchToTab: Boolean = true) {
        val currentList = _tabs.value
        val curActive = activeTab.value
        if (isPrivate && curActive != null && !curActive.isPrivate) {
            lastNormalTabId = curActive.id
        }
        val newTab = BrowserTab(
            id = UUID.randomUUID().toString(),
            url = url,
            title = if (isPrivate) "Приватная вкладка" else "Новая вкладка",
            isPrivate = isPrivate,
            position = currentList.size
        )
        _tabs.value = currentList + newTab
        if (switchToTab) {
            _activeTabId.value = newTab.id
            destinationBackStack.clear()
            _destination.value = AppDestination.BROWSER
            showBrowserChrome()
            _loginFormDetected.value = false
            _activeTabScrollY.value = 0
            if (!isPrivate) {
                lastNormalTabId = newTab.id
                persistActiveTabId(newTab.id)
            }
        }
        if (!isPrivate) persistNormalTabs()
    }

    fun selectTab(tabId: String) {
        val target = _tabs.value.firstOrNull { it.id == tabId } ?: return
        val curActive = activeTab.value
        if (target.isPrivate && curActive != null && !curActive.isPrivate) {
            lastNormalTabId = curActive.id
        }
        captureActiveThumbnail()
        _activeTabId.value = tabId
        destinationBackStack.clear()
        _destination.value = AppDestination.BROWSER
        showBrowserChrome()
        _findInPage.value = FindInPageState()
        _loginFormDetected.value = false
        _activeTabScrollY.value = 0
        if (!target.isPrivate) {
            lastNormalTabId = tabId
            persistActiveTabId(tabId)
        }
    }

    fun enterIncognitoMode() {
        val cur = activeTab.value
        if (cur != null && !cur.isPrivate) {
            lastNormalTabId = cur.id
        }
        val existingPrivate = _tabs.value.lastOrNull { it.isPrivate }
        if (existingPrivate != null) {
            selectTab(existingPrivate.id)
        } else {
            createNewTab(isPrivate = true, url = "", switchToTab = true)
        }
    }

    fun switchMode(toPrivate: Boolean) {
        if (toPrivate) {
            enterIncognitoMode()
        } else {
            val normals = _tabs.value.filterNot { it.isPrivate }
            val target = normals.firstOrNull { it.id == lastNormalTabId } ?: normals.firstOrNull()
            if (target != null) {
                selectTab(target.id)
            } else {
                createNewTab(isPrivate = false, url = "", switchToTab = true)
            }
        }
    }

    fun exitIncognitoMode() {
        val privIds = _tabs.value.filter { it.isPrivate }.map { it.id }
        val firstPrivWv = privIds.firstNotNullOfOrNull { webViewPool.getLiveWebView(it) }
        privacyManager.clearIncognitoSessionData(firstPrivWv)
        webViewPool.destroyAllPrivate(privIds)

        val normals = _tabs.value.filterNot { it.isPrivate }.mapIndexed { i, t -> t.copy(position = i) }
        if (normals.isEmpty()) {
            val fresh = BrowserTab(
                id = UUID.randomUUID().toString(),
                title = "Новая вкладка",
                isPrivate = false,
                position = 0
            )
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
            lastNormalTabId = fresh.id
            persistActiveTabId(fresh.id)
        } else {
            _tabs.value = normals
            val targetNormal = normals.firstOrNull { it.id == lastNormalTabId } ?: normals.first()
            _activeTabId.value = targetNormal.id
            lastNormalTabId = targetNormal.id
            persistActiveTabId(targetNormal.id)
        }
        _destination.value = AppDestination.BROWSER
        showBrowserChrome()
        _findInPage.value = FindInPageState()
        persistNormalTabs()
        showIslandNotice("Приватный режим завершён")
    }

    fun closeTab(tabId: String) {
        val list = _tabs.value
        val index = list.indexOfFirst { it.id == tabId }
        if (index == -1) return
        val closing = list[index]
        if (!closing.isPrivate) {
            closedTabStack.addLast(closing)
            if (closedTabStack.size > 15) closedTabStack.removeFirst()
        } else {
            privacyManager.clearIncognitoSessionData(webViewPool.getLiveWebView(tabId))
        }
        webViewPool.destroyTab(tabId)
        autoTranslatedUrls.removeAll { it.startsWith("$tabId|") }
        val remaining = list.filterNot { it.id == tabId }.mapIndexed { i, t -> t.copy(position = i) }

        // If closing the last private tab, cleanly exit incognito and return to normal mode
        if (closing.isPrivate && remaining.none { it.isPrivate }) {
            val normals = remaining
            if (normals.isEmpty()) {
                val fresh = BrowserTab(
                    id = UUID.randomUUID().toString(),
                    title = "Новая вкладка",
                    isPrivate = false,
                    position = 0
                )
                _tabs.value = listOf(fresh)
                _activeTabId.value = fresh.id
                lastNormalTabId = fresh.id
                persistActiveTabId(fresh.id)
            } else {
                _tabs.value = normals
                val targetNormal = normals.firstOrNull { it.id == lastNormalTabId } ?: normals.first()
                _activeTabId.value = targetNormal.id
                lastNormalTabId = targetNormal.id
                persistActiveTabId(targetNormal.id)
            }
            _destination.value = AppDestination.BROWSER
            showBrowserChrome()
            persistNormalTabs()
            showIslandNotice("Приватный режим завершён")
            return
        }

        if (remaining.isEmpty()) {
            val replacement = BrowserTab(
                id = UUID.randomUUID().toString(),
                title = "Новая вкладка",
                isPrivate = false,
                position = 0
            )
            _tabs.value = listOf(replacement)
            _activeTabId.value = replacement.id
            lastNormalTabId = replacement.id
            persistActiveTabId(replacement.id)
        } else {
            _tabs.value = remaining
            if (_activeTabId.value == tabId) {
                val sameMode = remaining.filter { it.isPrivate == closing.isPrivate }
                val pool = sameMode.ifEmpty { remaining }
                val nextTab = pool.firstOrNull { it.id == lastNormalTabId }
                    ?: pool[(index).coerceAtMost(pool.lastIndex)]
                _activeTabId.value = nextTab.id
                if (!nextTab.isPrivate) {
                    lastNormalTabId = nextTab.id
                    persistActiveTabId(nextTab.id)
                }
            }
        }
        persistNormalTabs()
    }

    fun restoreLastClosedTab() {
        val last = closedTabStack.removeLastOrNull() ?: return
        val restored = last.copy(id = UUID.randomUUID().toString(), position = _tabs.value.size)
        _tabs.value = _tabs.value + restored
        _activeTabId.value = restored.id
        lastNormalTabId = restored.id
        _destination.value = AppDestination.BROWSER
        persistActiveTabId(restored.id)
        persistNormalTabs()
        showIslandNotice("Вкладка восстановлена")
    }

    fun hasClosedTabs(): Boolean = closedTabStack.isNotEmpty()

    fun closeAllTabs(privateOnly: Boolean = false) {
        if (privateOnly) {
            exitIncognitoMode()
            return
        }
        val list = _tabs.value
        list.forEach {
            if (it.isPrivate) privacyManager.clearIncognitoSessionData(webViewPool.getLiveWebView(it.id))
            webViewPool.destroyTab(it.id)
        }
        val fresh = BrowserTab(id = UUID.randomUUID().toString())
        _tabs.value = listOf(fresh)
        _activeTabId.value = fresh.id
        lastNormalTabId = fresh.id
        _destination.value = AppDestination.BROWSER
        persistActiveTabId(fresh.id)
        persistNormalTabs()
        showIslandNotice("Все вкладки закрыты")
    }

    fun moveTab(fromIndex: Int, toIndex: Int) {
        val list = _tabs.value.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        _tabs.value = list.mapIndexed { idx, tab -> tab.copy(position = idx) }
        persistNormalTabs()
    }

    fun duplicateTab(tabId: String) {
        val src = _tabs.value.firstOrNull { it.id == tabId } ?: return
        val copyId = UUID.randomUUID().toString()
        val copy = src.copy(
            id = copyId,
            thumbnailPath = null,
            position = _tabs.value.size
        )
        _tabs.value = _tabs.value + copy
        _activeTabId.value = copyId
        destinationBackStack.clear()
        _destination.value = AppDestination.BROWSER
        showBrowserChrome()
        _loginFormDetected.value = false
        _activeTabScrollY.value = 0
        if (!copy.isPrivate) {
            lastNormalTabId = copyId
            persistActiveTabId(copyId)
        }
        persistNormalTabs()
        showIslandNotice("Вкладка продублирована")
    }

    fun closeOtherTabs(keepTabId: String) {
        val target = _tabs.value.firstOrNull { it.id == keepTabId } ?: return
        val toClose = _tabs.value.filter { it.id != keepTabId && it.isPrivate == target.isPrivate }
        if (toClose.isEmpty()) return
        toClose.forEach { closing ->
            if (!closing.isPrivate) {
                closedTabStack.addLast(closing)
                if (closedTabStack.size > 15) closedTabStack.removeFirst()
            } else {
                privacyManager.clearIncognitoSessionData(webViewPool.getLiveWebView(closing.id))
            }
            webViewPool.destroyTab(closing.id)
            autoTranslatedUrls.removeAll { it.startsWith("${closing.id}|") }
        }
        val closeIds = toClose.map { it.id }.toSet()
        val remaining = _tabs.value
            .filterNot { it.id in closeIds }
            .mapIndexed { idx, t -> t.copy(position = idx) }
        _tabs.value = remaining
        _activeTabId.value = target.id
        if (!target.isPrivate) {
            lastNormalTabId = target.id
            persistActiveTabId(target.id)
        }
        persistNormalTabs()
        showIslandNotice("Закрыто вкладок: ${toClose.size}")
    }

    fun assignTabGroup(tabId: String, groupName: String?) {
        val cleaned = groupName?.trim()?.takeIf { it.isNotBlank() }
        updateTab(tabId) { it.copy(groupName = cleaned) }
        persistNormalTabs()
    }

    fun openLinkLongPressPrompt(url: String, title: String = "", imageUrl: String? = null) {
        val validUrl = url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
        val validImg = !imageUrl.isNullOrBlank() &&
            (imageUrl.startsWith("http://", ignoreCase = true) || imageUrl.startsWith("https://", ignoreCase = true))
        if (validUrl || validImg) {
            _linkLongPressPrompt.value = LinkLongPressPrompt(
                url = if (validUrl) url else imageUrl.orEmpty(),
                title = title,
                imageUrl = if (validImg) imageUrl else null
            )
        }
    }

    fun dismissLinkLongPressPrompt() {
        _linkLongPressPrompt.value = null
    }

    fun captureActiveThumbnail() {
        val cur = activeTab.value ?: return
        if (cur.isHomePage || cur.isPrivate) return
        val wv = webViewPool.getLiveWebView(cur.id) ?: return
        val path = webViewPool.captureThumbnail(cur.id, wv)
        if (path != null) {
            updateTab(cur.id) { it.copy(thumbnailPath = path) }
        }
    }

    fun submitInput(rawInput: String, targetTabId: String? = null) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return
        val cfg = settings.value
        val (resolvedUrl, isDirectUrl) = searchManager.resolveInputToUrl(
            rawInput = trimmed,
            engine = cfg.searchEngine,
            httpsUpgrade = cfg.httpsUpgrade,
            customSearchUrlTemplate = cfg.customSearchUrlTemplate
        )
        val tabId = targetTabId ?: activeTab.value?.id ?: return
        val tab = _tabs.value.firstOrNull { it.id == tabId }
        viewModelScope.launch {
            if (!isDirectUrl) {
                searchManager.recordSearchQuery(trimmed, tab?.isPrivate == true)
            }
        }
        loadUrlInTab(tabId, resolvedUrl)
        setOmniboxFocused(false)
        _destination.value = AppDestination.BROWSER
    }

    fun loadUrlInTab(tabId: String, url: String) {
        val cfg = settings.value
        if (cfg.phishingProtection && !bypassedPhishingUrls.contains(url)) {
            val safety = privacyManager.evaluateUrlSafety(url)
            if (safety.isSuspicious) {
                _phishingPrompt.value = PhishingPrompt(url = url, reason = safety.reasonRu, tabId = tabId)
                return
            }
        }
        resetHomeTabIds.remove(tabId)
        updateTab(tabId) {
            it.copy(
                url = url,
                isLoading = true,
                progress = 12,
                sslIssuer = null,
                sslSubject = null,
                pageLoadError = null
            )
        }
        val liveWv = webViewPool.getLiveWebView(tabId)
        if (liveWv != null && liveWv.url != url) {
            val headers = if (cfg.doNotTrack) mapOf("DNT" to "1") else emptyMap()
            liveWv.loadUrl(url, headers)
        }
        persistNormalTabs()
    }

    fun proceedPastPhishingWarning() {
        val prompt = _phishingPrompt.value ?: return
        bypassedPhishingUrls.add(prompt.url)
        _phishingPrompt.value = null
        loadUrlInTab(prompt.tabId, prompt.url)
    }

    fun dismissPhishingWarning() {
        _phishingPrompt.value = null
    }

    fun goHome() {
        val current = activeTab.value
        _isOmniboxFocused.value = false
        showBrowserChrome()
        _findInPage.value = FindInPageState()
        _readerArticle.value = null
        _linkLongPressPrompt.value = null
        _savePasswordPrompt.value = null
        _loginFormDetected.value = false
        _activeTabScrollY.value = 0
        destinationBackStack.clear()
        _destination.value = AppDestination.BROWSER

        if (current == null) {
            createNewTab(isPrivate = false, url = "", switchToTab = true)
            return
        }

        if (current.isHomePage) {
            return
        }

        // Keep the current website tab intact (with its loaded WebView & history)
        // and switch immediately to an existing or new Start Page tab in the same mode.
        captureActiveThumbnail()

        val existingHomeTab = _tabs.value.lastOrNull {
            it.isHomePage && it.isPrivate == current.isPrivate && it.id != current.id
        }
        if (existingHomeTab != null) {
            _activeTabId.value = existingHomeTab.id
            if (!existingHomeTab.isPrivate) {
                lastNormalTabId = existingHomeTab.id
                persistActiveTabId(existingHomeTab.id)
            }
            persistNormalTabs()
        } else {
            createNewTab(isPrivate = current.isPrivate, url = "", switchToTab = true)
        }
    }

    private fun resetTabToHome(tabId: String) {
        resetHomeTabIds.add(tabId)
        webViewPool.destroyTab(tabId)
        updateTab(tabId) {
            it.copy(
                url = "",
                title = if (it.isPrivate) "Приватная вкладка" else "Новая вкладка",
                isLoading = false,
                progress = 0,
                canGoBack = false,
                canGoForward = false,
                sslIssuer = null,
                sslSubject = null,
                pageLoadError = null
            )
        }
        showBrowserChrome()
        _findInPage.value = FindInPageState()
        _loginFormDetected.value = false
        _activeTabScrollY.value = 0
        autoTranslatedUrls.removeAll { it.startsWith("$tabId|") }
        persistNormalTabs()
    }

    fun goBack(): Boolean {
        val tab = activeTab.value ?: return false
        if (tab.isHomePage) return false
        val wv = webViewPool.getLiveWebView(tab.id)
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
            return true
        }
        resetTabToHome(tab.id)
        return true
    }

    fun goForward() {
        val tab = activeTab.value ?: return
        val wv = webViewPool.getLiveWebView(tab.id)
        if (wv != null && wv.canGoForward()) {
            wv.goForward()
        }
    }

    fun reloadOrStop() {
        val tab = activeTab.value ?: return
        val wv = webViewPool.getLiveWebView(tab.id) ?: return
        if (tab.isLoading) {
            wv.stopLoading()
            updateTab(tab.id) { it.copy(isLoading = false) }
        } else if (!tab.isHomePage) {
            autoTranslatedUrls.removeAll { it.startsWith("${tab.id}|") }
            wv.settings.cacheMode = WebSettings.LOAD_NO_CACHE
            wv.reload()
        }
    }

    fun onWebPageStarted(tabId: String, url: String) {
        if (tabId in resetHomeTabIds || url == "about:blank") return
        if (activeTab.value?.id == tabId) {
            _translationState.value = TranslationState(
                sourceLangCode = settings.value.translationSourceLang,
                targetLangCode = settings.value.translationTargetLang
            )
            _loginFormDetected.value = false
            _activeTabScrollY.value = 0
            showBrowserChrome()
        }
        updateTab(tabId) {
            it.copy(
                url = url,
                isLoading = true,
                progress = 15,
                pageLoadError = null,
                blockedTrackersCount = 0,
                canGoBack = webViewPool.getLiveWebView(tabId)?.canGoBack() ?: false,
                canGoForward = webViewPool.getLiveWebView(tabId)?.canGoForward() ?: false
            )
        }
    }

    fun onAdOrTrackerBlocked(tabId: String) {
        if (tabId in resetHomeTabIds) return
        viewModelScope.launch {
            updateTab(tabId) { it.copy(blockedTrackersCount = it.blockedTrackersCount + 1) }
            settingsManager.incrementAdBlockCount(1L)
        }
    }

    fun onWebProgressChanged(tabId: String, progress: Int) {
        if (tabId in resetHomeTabIds) return
        updateTab(tabId) {
            it.copy(progress = progress, isLoading = progress < 100)
        }
    }

    fun onWebTitleReceived(tabId: String, title: String) {
        if (tabId in resetHomeTabIds || title.isBlank()) return
        updateTab(tabId) { it.copy(title = title) }
    }

    fun onWebPageError(tabId: String, errorDescription: String) {
        if (tabId in resetHomeTabIds) return
        updateTab(tabId) {
            it.copy(
                isLoading = false,
                progress = 100,
                pageLoadError = errorDescription.ifBlank { "Не удалось загрузить страницу" }
            )
        }
    }

    fun onWebPageFinished(tabId: String, url: String, title: String?, webView: WebView) {
        if (tabId in resetHomeTabIds || url == "about:blank") return
        val resolvedTitle = title?.takeIf { it.isNotBlank() } ?: (Uri.parse(url).host ?: url)
        val cert = webView.certificate
        updateTab(tabId) {
            it.copy(
                url = url,
                title = resolvedTitle,
                isLoading = false,
                progress = 100,
                canGoBack = webView.canGoBack(),
                canGoForward = webView.canGoForward(),
                sslIssuer = cert?.issuedBy?.dName,
                sslSubject = cert?.issuedTo?.dName
            )
        }
        val tab = _tabs.value.firstOrNull { it.id == tabId }
        if (tab != null && !tab.isPrivate && settings.value.saveHistory && url.startsWith("http")) {
            viewModelScope.launch {
                db.historyDao().insert(HistoryEntity(title = resolvedTitle, url = url))
            }
        }
        persistNormalTabs()
        if (settings.value.autoTranslateEnabled &&
            activeTab.value?.id == tabId &&
            url.startsWith("http", ignoreCase = true)
        ) {
            val key = "$tabId|$url"
            if (autoTranslatedUrls.add(key)) {
                openTranslationBarAndTranslate(settings.value.translationTargetLang)
            }
        }
    }

    fun onSslError(url: String, error: SslError, handler: SslErrorHandler) {
        _sslWarningPrompt.value = SslWarningPrompt(url, error, handler)
    }

    fun resolveSslError(proceed: Boolean) {
        val prompt = _sslWarningPrompt.value ?: return
        if (proceed) prompt.handler.proceed() else prompt.handler.cancel()
        _sslWarningPrompt.value = null
    }

    fun onExternalAppIntent(url: String, intent: Intent) {
        if (!settings.value.allowExternalAppIntents) {
            showIslandNotice("Переход во внешнее приложение запрещён настройками", isWarning = true)
            return
        }
        _externalIntentPrompt.value = ExternalIntentPrompt(url, intent)
    }

    fun dismissExternalIntentPrompt() {
        _externalIntentPrompt.value = null
    }

    fun onPermissionRequest(host: String, request: PermissionRequest) {
        val resources = request.resources ?: emptyArray()
        val hasVideo = resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
        val hasAudio = resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
        if (!hasVideo && !hasAudio) {
            request.deny()
            return
        }
        viewModelScope.launch {
            val sitePerm = db.sitePermissionDao().getByHost(host)
            val cfg = settings.value
            val videoDecision = sitePerm?.camera ?: if (cfg.defaultCameraAllow) SitePermissionEntity.STATE_ALLOW else SitePermissionEntity.STATE_ASK
            val audioDecision = sitePerm?.microphone ?: if (cfg.defaultMicrophoneAllow) SitePermissionEntity.STATE_ALLOW else SitePermissionEntity.STATE_ASK

            val denied = (hasVideo && videoDecision == SitePermissionEntity.STATE_BLOCK) ||
                (hasAudio && audioDecision == SitePermissionEntity.STATE_BLOCK)
            if (denied) {
                request.deny()
                return@launch
            }

            val autoAllowed = (!hasVideo || videoDecision == SitePermissionEntity.STATE_ALLOW) &&
                (!hasAudio || audioDecision == SitePermissionEntity.STATE_ALLOW)
            if (autoAllowed) {
                request.grant(resources)
                return@launch
            }

            val type = when {
                hasVideo && hasAudio -> SitePermissionType.CAMERA_AND_MIC
                hasVideo -> SitePermissionType.CAMERA
                else -> SitePermissionType.MICROPHONE
            }
            _sitePermissionPrompt.value = SitePermissionPrompt(
                host = host,
                permissionType = type,
                webPermissionRequest = request
            )
        }
    }

    fun onGeolocationRequest(origin: String, callback: GeolocationPermissions.Callback) {
        val host = Uri.parse(origin).host ?: origin
        viewModelScope.launch {
            val sitePerm = db.sitePermissionDao().getByHost(host)
            val decision = sitePerm?.geolocation ?: if (settings.value.defaultGeolocationAllow) {
                SitePermissionEntity.STATE_ALLOW
            } else {
                SitePermissionEntity.STATE_ASK
            }
            when (decision) {
                SitePermissionEntity.STATE_ALLOW -> callback.invoke(origin, true, false)
                SitePermissionEntity.STATE_BLOCK -> callback.invoke(origin, false, false)
                else -> _sitePermissionPrompt.value = SitePermissionPrompt(
                    host = host,
                    permissionType = SitePermissionType.GEOLOCATION,
                    geoCallback = callback,
                    geoOrigin = origin
                )
            }
        }
    }

    fun resolveSitePermissionPrompt(allow: Boolean, rememberChoice: Boolean) {
        val prompt = _sitePermissionPrompt.value ?: return
        _sitePermissionPrompt.value = null

        prompt.webPermissionRequest?.let { req ->
            if (allow) req.grant(req.resources) else req.deny()
        }
        prompt.geoCallback?.let { cb ->
            cb.invoke(prompt.geoOrigin ?: "", allow, rememberChoice)
        }

        if (rememberChoice) {
            viewModelScope.launch {
                val current = db.sitePermissionDao().getByHost(prompt.host) ?: SitePermissionEntity(host = prompt.host)
                val stateVal = if (allow) SitePermissionEntity.STATE_ALLOW else SitePermissionEntity.STATE_BLOCK
                val updated = when (prompt.permissionType) {
                    SitePermissionType.GEOLOCATION -> current.copy(geolocation = stateVal)
                    SitePermissionType.CAMERA -> current.copy(camera = stateVal)
                    SitePermissionType.MICROPHONE -> current.copy(microphone = stateVal)
                    SitePermissionType.CAMERA_AND_MIC -> current.copy(camera = stateVal, microphone = stateVal)
                }
                db.sitePermissionDao().upsert(updated)
            }
        }
    }

    fun setOmniboxFocused(focused: Boolean) {
        _isOmniboxFocused.value = focused
        if (focused) {
            showBrowserChrome()
            onOmniboxQueryChanged(activeTab.value?.url ?: "")
        }
    }

    fun onOmniboxQueryChanged(query: String) {
        suggestionJob?.cancel()
        suggestionJob = viewModelScope.launch {
            delay(140)
            val cfg = settings.value
            val list = searchManager.getSuggestions(
                query = query,
                engine = cfg.searchEngine,
                fetchRemote = cfg.enableSearchSuggestions,
                customSearchUrlTemplate = cfg.customSearchUrlTemplate
            )
            _suggestions.value = list
        }
    }

    private fun showBrowserChrome() {
        chromeScrollTracker.reset()
        _isTopBarVisible.value = true
        _isBottomBarVisible.value = true
    }

    fun onWebScrollChanged(tabId: String, scrollY: Int, deltaY: Int) {
        if (activeTab.value?.id != tabId) return
        _activeTabScrollY.value = scrollY
        val enabled = settings.value.hideBottomBarOnScroll &&
            !_isFullscreen.value &&
            !_isOmniboxFocused.value &&
            !_findInPage.value.isVisible &&
            !_translationState.value.isBarVisible &&
            activeTab.value?.isHomePage != true
        val visible = chromeScrollTracker.onScroll(scrollY = scrollY, deltaY = deltaY, enabled = enabled)
        if (_isTopBarVisible.value != visible) _isTopBarVisible.value = visible
        if (_isBottomBarVisible.value != visible) _isBottomBarVisible.value = visible
    }

    fun onScrollDirectionChanged(scrollingDown: Boolean) {
        if (!settings.value.hideBottomBarOnScroll || _isFullscreen.value || _isOmniboxFocused.value) {
            showBrowserChrome()
            return
        }
        val visible = !scrollingDown
        _isTopBarVisible.value = visible
        _isBottomBarVisible.value = visible
    }

    fun onScrollYChanged(tabId: String, scrollY: Int) {
        if (activeTab.value?.id == tabId) {
            _activeTabScrollY.value = scrollY
            if (scrollY <= 36) showBrowserChrome()
        }
    }

    fun scrollActiveTabToTop() {
        val tab = activeTab.value ?: return
        val wv = webViewPool.getLiveWebView(tab.id) ?: return
        wv.evaluateJavascript("window.scrollTo({top:0,behavior:'smooth'});", null)
        wv.scrollTo(0, 0)
        _activeTabScrollY.value = 0
        showBrowserChrome()
    }

    // Password Manager & Autofill
    fun onLoginFormDetected(tabId: String, hasPasswordField: Boolean) {
        if (activeTab.value?.id == tabId) {
            _loginFormDetected.value = hasPasswordField
        }
        if (!hasPasswordField || !settings.value.passwordAutofillEnabled) return
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        if (tab.isHomePage || tab.isPrivate) return
        val wv = webViewPool.getLiveWebView(tabId) ?: return
        val key = "$tabId|${tab.url}"
        if (!autoFilledTabUrls.add(key)) return
        viewModelScope.launch {
            val matches = passwordManager.findMatchingForUrl(tab.url)
            if (matches.size == 1) {
                val cred = matches.first()
                val js = NexaWebScripts.buildAutofillJs(
                    username = cred.username,
                    password = cred.password,
                    onlyIfEmpty = true
                )
                withContext(Dispatchers.Main) {
                    wv.evaluateJavascript(js, null)
                }
            }
        }
    }

    fun onCredentialsSubmitted(tabId: String, rawUsername: String, rawPassword: String, originUrl: String) {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        if (tab.isPrivate || !settings.value.passwordSavingEnabled) return
        if (!originUrl.startsWith("http://", ignoreCase = true) && !originUrl.startsWith("https://", ignoreCase = true)) {
            return
        }
        if (rawPassword.isBlank()) return
        val host = passwordManager.normalizeHost(originUrl)
        if (host.isBlank()) return
        val cleanUser = rawUsername.trim()
        viewModelScope.launch {
            val existing = passwordManager.findExactDecrypted(host, cleanUser)
            if (existing?.password == rawPassword) return@launch
            _savePasswordPrompt.value = SavePasswordPrompt(
                host = host,
                originUrl = originUrl,
                username = cleanUser,
                password = rawPassword,
                isUpdate = existing != null
            )
        }
    }

    fun savePasswordFromPrompt(host: String, originUrl: String, username: String, password: String) {
        val cleanHost = passwordManager.normalizeHost(host)
        if (cleanHost.isBlank() || password.isBlank()) {
            _savePasswordPrompt.value = null
            return
        }
        viewModelScope.launch {
            passwordManager.saveOrUpdate(
                hostOrUrl = cleanHost,
                originUrl = originUrl,
                username = username.trim().ifBlank { cleanHost },
                plainPassword = password
            )
            _savePasswordPrompt.value = null
            showIslandNotice("Пароль сохранён для $cleanHost")
        }
    }

    fun dismissSavePasswordPrompt() {
        _savePasswordPrompt.value = null
    }

    fun autofillCredential(credentialId: Long) {
        val tab = activeTab.value ?: return
        if (tab.isHomePage) return
        val wv = webViewPool.getLiveWebView(tab.id) ?: return
        viewModelScope.launch {
            val cred = passwordManager.getDecryptedById(credentialId) ?: return@launch
            if (!passwordManager.hostsMatch(tab.url, cred.host)) return@launch
            val js = NexaWebScripts.buildAutofillJs(cred.username, cred.password)
            withContext(Dispatchers.Main) {
                wv.evaluateJavascript(js, null)
            }
            showIslandNotice("Подставлено: ${cred.username.ifBlank { cred.host }}")
        }
    }

    fun saveManualCredential(id: Long?, hostOrUrl: String, username: String, password: String) {
        val cleanHost = passwordManager.normalizeHost(hostOrUrl)
        if (cleanHost.isBlank() || password.isBlank()) return
        viewModelScope.launch {
            if (id == null || id == 0L) {
                passwordManager.saveOrUpdate(
                    hostOrUrl = cleanHost,
                    originUrl = "https://$cleanHost",
                    username = username.trim().ifBlank { cleanHost },
                    plainPassword = password
                )
                showIslandNotice("Пароль сохранён")
            } else {
                passwordManager.updateById(
                    id = id,
                    hostOrUrl = cleanHost,
                    username = username.trim().ifBlank { cleanHost },
                    plainPassword = password
                )
                showIslandNotice("Пароль обновлён")
            }
        }
    }

    fun deleteCredential(id: Long) {
        viewModelScope.launch {
            passwordManager.deleteById(id)
        }
    }

    // Extensions & Userscripts
    fun toggleExtension(ext: ExtensionEntity, enabled: Boolean) {
        viewModelScope.launch {
            extensionManager.setEnabled(ext.id, enabled)
            showIslandNotice(if (enabled) "Включено: ${ext.name}" else "Отключено: ${ext.name}")
            withContext(Dispatchers.Main) {
                activeTab.value?.let { if (!it.isHomePage) webViewPool.getLiveWebView(it.id)?.reload() }
            }
        }
    }

    fun deleteExtension(ext: ExtensionEntity) {
        viewModelScope.launch {
            extensionManager.deleteExtension(ext)
            showIslandNotice("Удалено: ${ext.name}")
        }
    }

    fun installExtensionFromUri(uri: Uri) {
        if (_isInstallingExtension.value) return
        _isInstallingExtension.value = true
        viewModelScope.launch {
            val res = extensionManager.installFromUri(uri)
            _isInstallingExtension.value = false
            res.onSuccess { installed ->
                showIslandNotice("Установлено: ${installed.name}")
            }.onFailure { err ->
                showIslandNotice(err.message ?: "Не удалось установить расширение", isWarning = true)
            }
        }
    }

    fun installExtensionFromUrl(url: String) {
        if (_isInstallingExtension.value) return
        _isInstallingExtension.value = true
        viewModelScope.launch {
            val res = extensionManager.installFromUrl(url)
            _isInstallingExtension.value = false
            res.onSuccess { installed ->
                showIslandNotice("Установлено: ${installed.name}")
            }.onFailure { err ->
                showIslandNotice(err.message ?: "Ошибка загрузки расширения", isWarning = true)
            }
        }
    }

    fun installRawUserScript(name: String, code: String) {
        viewModelScope.launch {
            val fileName = name.trim().ifBlank { "script" } + ".user.js"
            val res = extensionManager.installFromUserScript(fileName, code)
            res.onSuccess { installed ->
                showIslandNotice("Скрипт добавлен: ${installed.name}")
            }.onFailure { err ->
                showIslandNotice(err.message ?: "Ошибка скрипта", isWarning = true)
            }
        }
    }

    fun injectExtensionsForPage(tabId: String, pageUrl: String, runAtStage: String, webView: WebView) {
        if (tabId in resetHomeTabIds) return
        val scripts = extensionManager.buildInjectionScripts(
            pageUrl = pageUrl,
            runAtStage = runAtStage,
            extensions = extensions.value
        )
        scripts.forEach { js ->
            webView.evaluateJavascript(js, null)
        }
    }

    // Quick Tab Swipe & Page Screenshot
    fun switchAdjacentTab(delta: Int) {
        val current = activeTab.value ?: return
        val modeTabs = _tabs.value.filter { it.isPrivate == current.isPrivate }
        if (modeTabs.size <= 1) return
        val idx = modeTabs.indexOfFirst { it.id == current.id }
        if (idx == -1) return
        val nextIdx = (idx + delta).coerceIn(0, modeTabs.lastIndex)
        if (nextIdx != idx) {
            selectTab(modeTabs[nextIdx].id)
        }
    }

    fun capturePageScreenshot() {
        val tab = activeTab.value ?: return
        if (tab.isHomePage) return
        val wv = webViewPool.getLiveWebView(tab.id) ?: return
        if (wv.width <= 0 || wv.height <= 0) {
            showIslandNotice("Страница ещё не отрисована", isWarning = true)
            return
        }
        val bitmap = Bitmap.createBitmap(wv.width, wv.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        wv.draw(canvas)

        viewModelScope.launch(Dispatchers.IO) {
            val fileName = "NexaSearch_${System.currentTimeMillis()}.png"
            val saved = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/NexaSearch")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = app.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("MediaStore insert failed")
                    resolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } else {
                    val dir = File(app.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: app.filesDir, "NexaSearch").apply {
                        mkdirs()
                    }
                    FileOutputStream(File(dir, fileName)).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                }
                true
            }.getOrDefault(false)
            bitmap.recycle()
            if (saved) {
                showIslandNotice("Скриншот сохранён в Изображения")
            } else {
                showIslandNotice("Не удалось сохранить скриншот", isWarning = true)
            }
        }
    }

    fun prepareVideoForPip() {
        val tab = activeTab.value ?: return
        if (tab.isHomePage) return
        val wv = webViewPool.getLiveWebView(tab.id) ?: return
        wv.evaluateJavascript(NexaWebScripts.PREPARE_VIDEO_FOR_PIP_JS, null)
    }

    fun saveCurrentPageAsPdf() {
        val tab = activeTab.value ?: return
        if (tab.isHomePage) return
        val wv = webViewPool.getLiveWebView(tab.id) ?: return
        if (wv.width <= 0 || wv.height <= 0) {
            showIslandNotice("Страница ещё не отрисована", isWarning = true)
            return
        }
        @Suppress("DEPRECATION")
        val contentHeightPx = (wv.contentHeight * wv.scale).toInt().coerceAtLeast(wv.height)
        val pdfDocument = runCatching {
            buildWebPdfDocument(
                webWidthPx = wv.width,
                contentHeightPx = contentHeightPx,
                drawWebView = { canvas -> wv.draw(canvas) }
            )
        }.getOrNull()

        if (pdfDocument == null) {
            showIslandNotice("Не удалось сформировать PDF", isWarning = true)
            return
        }

        val rawTitle = tab.title.ifBlank { Uri.parse(tab.url).host ?: "NexaSearch" }
        val safeName = rawTitle.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(42).ifBlank { "page" }
        val fileName = "${safeName}_${System.currentTimeMillis()}.pdf"

        viewModelScope.launch(Dispatchers.IO) {
            var savedUri: Uri? = null
            var byteCount = 0L
            try {
                val pdfBytes = ByteArrayOutputStream().use { baos ->
                    pdfDocument.writeTo(baos)
                    baos.toByteArray()
                }
                byteCount = pdfBytes.size.toLong()

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/NexaSearch")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = app.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: error("MediaStore Downloads insert failed")
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(pdfBytes)
                    } ?: error("Failed to open PDF output stream")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    savedUri = uri
                } else {
                    val dir = File(app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: app.filesDir, "NexaSearch").apply {
                        mkdirs()
                    }
                    val outFile = File(dir, fileName)
                    FileOutputStream(outFile).use { out ->
                        out.write(pdfBytes)
                    }
                    savedUri = runCatching {
                        FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", outFile)
                    }.getOrElse { Uri.fromFile(outFile) }
                }
            } catch (_: Exception) {
                savedUri = null
            } finally {
                runCatching { pdfDocument.close() }
            }

            val finalUri = savedUri
            if (finalUri != null) {
                val entry = DownloadEntity(
                    fileName = fileName,
                    url = tab.url,
                    mimeType = "application/pdf",
                    totalBytes = byteCount,
                    downloadedBytes = byteCount,
                    status = DownloadEntity.STATUS_COMPLETED,
                    localUri = finalUri.toString()
                )
                val insertedId = db.downloadDao().insert(entry)
                val completed = entry.copy(id = insertedId)
                showIslandState(NexaIslandState.DownloadDone(completed), 5500L)
            } else {
                showIslandNotice("Не удалось сохранить PDF", isWarning = true)
            }
        }
    }

    internal data class PdfPaginationPlan(
        val pageWidthPt: Int,
        val pageHeightPt: Int,
        val scale: Float,
        val pageSlicePx: Float,
        val pageCount: Int
    )

    internal fun calculatePdfPagination(webWidthPx: Int, contentHeightPx: Int): PdfPaginationPlan {
        val pageWidthPt = 595
        val pageHeightPt = 842
        val safeWidth = webWidthPx.coerceAtLeast(1)
        val scale = pageWidthPt.toFloat() / safeWidth.toFloat()
        val pageSlicePx = (pageHeightPt.toFloat() / scale).coerceAtLeast(1f)
        val totalHeight = contentHeightPx.coerceAtLeast(safeWidth)
        val pageCount = ceil(totalHeight / pageSlicePx).toInt().coerceIn(1, 25)
        return PdfPaginationPlan(
            pageWidthPt = pageWidthPt,
            pageHeightPt = pageHeightPt,
            scale = scale,
            pageSlicePx = pageSlicePx,
            pageCount = pageCount
        )
    }

    internal fun buildWebPdfDocument(
        webWidthPx: Int,
        contentHeightPx: Int,
        drawWebView: (Canvas) -> Unit
    ): PdfDocument {
        val plan = calculatePdfPagination(webWidthPx, contentHeightPx)
        val document = PdfDocument()
        for (idx in 0 until plan.pageCount) {
            val pageInfo = PdfDocument.PageInfo.Builder(plan.pageWidthPt, plan.pageHeightPt, idx + 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            canvas.save()
            canvas.scale(plan.scale, plan.scale)
            canvas.translate(0f, -idx * plan.pageSlicePx)
            drawWebView(canvas)
            canvas.restore()
            document.finishPage(page)
        }
        return document
    }

    fun toggleFullscreen() {
        _isFullscreen.value = !_isFullscreen.value
    }

    fun exitFullscreen() {
        _isFullscreen.value = false
    }

    // Find in Page
    fun openFindInPage() {
        showBrowserChrome()
        _findInPage.value = FindInPageState(isVisible = true)
    }

    fun closeFindInPage() {
        activeTab.value?.let { webViewPool.getLiveWebView(it.id)?.clearMatches() }
        _findInPage.value = FindInPageState(isVisible = false)
    }

    fun updateFindQuery(query: String) {
        _findInPage.value = _findInPage.value.copy(query = query)
        val tab = activeTab.value ?: return
        val wv = webViewPool.getLiveWebView(tab.id) ?: return
        if (query.isBlank()) {
            wv.clearMatches()
            _findInPage.value = _findInPage.value.copy(activeMatchIndex = 0, totalMatches = 0)
        } else {
            wv.setFindListener { activeOrdinal, numberOfMatches, _ ->
                _findInPage.value = _findInPage.value.copy(
                    activeMatchIndex = if (numberOfMatches > 0) activeOrdinal + 1 else 0,
                    totalMatches = numberOfMatches
                )
            }
            wv.findAllAsync(query)
        }
    }

    fun findNextMatch(forward: Boolean) {
        val tab = activeTab.value ?: return
        webViewPool.getLiveWebView(tab.id)?.findNext(forward)
    }

    // Rich Reader Mode (title, author, date, article images, structured text)
    fun openReaderMode() {
        val tab = activeTab.value ?: return
        val wv = webViewPool.getLiveWebView(tab.id) ?: return
        val js = """
            (function() {
                var title = (document.querySelector('h1') && document.querySelector('h1').innerText.trim()) || document.title || '';
                var authorMeta = document.querySelector('meta[name="author"], meta[property="article:author"], [rel="author"], .author, .post-author');
                var author = authorMeta ? (authorMeta.getAttribute('content') || authorMeta.innerText || '').trim() : '';
                var dateMeta = document.querySelector('meta[property="article:published_time"], meta[name="pubdate"], time');
                var pubDate = dateMeta ? (dateMeta.getAttribute('content') || dateMeta.getAttribute('datetime') || dateMeta.innerText || '').trim() : '';
                var article = document.querySelector('article') || document.querySelector('[role="main"]') || document.querySelector('main') || document.body;
                var paragraphs = article ? Array.from(article.querySelectorAll('p, h2, h3, blockquote, li')) : [];
                var text = paragraphs.map(function(el){ return el.innerText.trim(); }).filter(function(t){ return t.length > 20; }).join('\n\n');
                if (!text && article) text = article.innerText;
                var imgs = article ? Array.from(article.querySelectorAll('img')).map(function(im){ return im.currentSrc || im.src || ''; }).filter(function(src){ return src.indexOf('http') === 0 && src.indexOf('favicon') === -1 && src.indexOf('avatar') === -1; }) : [];
                var uniqImgs = [];
                imgs.forEach(function(u){ if (uniqImgs.indexOf(u) === -1 && uniqImgs.length < 6) uniqImgs.push(u); });
                return JSON.stringify({
                    title: title,
                    author: author.substring(0, 100),
                    publishedDate: pubDate.substring(0, 60),
                    images: uniqImgs,
                    text: text.substring(0, 45000)
                });
            })();
        """.trimIndent()
        wv.evaluateJavascript(js) { raw ->
            try {
                val unquoted = JSONObject("{\"v\":$raw}").getString("v")
                val obj = JSONObject(unquoted)
                val title = obj.optString("title", tab.title).ifBlank { tab.title }
                val text = obj.optString("text", "")
                val author = obj.optString("author", "").takeIf { it.isNotBlank() }
                val pubDate = obj.optString("publishedDate", "").takeIf { it.isNotBlank() }
                val imagesArr = obj.optJSONArray("images")
                val images = buildList {
                    if (imagesArr != null) {
                        for (i in 0 until imagesArr.length()) {
                            val u = imagesArr.optString(i)
                            if (u.isNotBlank()) add(u)
                        }
                    }
                }
                if (text.isBlank()) {
                    showIslandNotice("Не удалось извлечь текст для режима чтения", isWarning = true)
                } else {
                    _readerArticle.value = ReaderArticle(
                        title = title,
                        url = tab.url,
                        content = text,
                        author = author,
                        publishedDate = pubDate,
                        images = images
                    )
                }
            } catch (_: Exception) {
                showIslandNotice("Страница не поддерживает режим чтения", isWarning = true)
            }
        }
    }

    fun closeReaderMode() {
        _readerArticle.value = null
    }

    // Real in-page DOM translation with two-way source & target selection and restore to original
    fun openTranslationBarAndTranslate(targetLangCode: String = settings.value.translationTargetLang) {
        val tab = activeTab.value ?: return
        if (tab.isHomePage) return
        val sourceCode = _translationState.value.sourceLangCode
        _translationState.value = _translationState.value.copy(
            isBarVisible = true,
            targetLangCode = targetLangCode,
            errorMessage = null
        )
        translateCurrentPage(targetLangCode = targetLangCode, sourceLangCode = sourceCode)
    }

    fun setTranslationSourceLang(sourceLangCode: String) {
        val cur = _translationState.value
        _translationState.value = cur.copy(
            sourceLangCode = sourceLangCode,
            errorMessage = null
        )
        viewModelScope.launch { settingsManager.updateTranslationSourceLang(sourceLangCode) }
        if (cur.isBarVisible) {
            translateCurrentPage(targetLangCode = cur.targetLangCode, sourceLangCode = sourceLangCode)
        }
    }

    fun setTranslationTargetLang(targetLangCode: String) {
        val cur = _translationState.value
        _translationState.value = cur.copy(
            targetLangCode = targetLangCode,
            errorMessage = null
        )
        viewModelScope.launch { settingsManager.updateTranslationTargetLang(targetLangCode) }
        if (cur.isBarVisible) {
            translateCurrentPage(targetLangCode = targetLangCode, sourceLangCode = cur.sourceLangCode)
        }
    }

    fun swapTranslationLanguages() {
        val cur = _translationState.value
        val currentSrc = if (cur.sourceLangCode == "auto") {
            cur.detectedSourceLang
        } else {
            cur.sourceLangCode
        }
        val nextSource: String
        val nextTarget: String
        if (!currentSrc.isNullOrBlank()) {
            val normalizedSrc = TranslationLanguage.fromCode(currentSrc).code
            nextSource = cur.targetLangCode
            nextTarget = normalizedSrc
        } else {
            nextSource = cur.targetLangCode
            nextTarget = if (cur.targetLangCode.equals("ru", ignoreCase = true)) "en" else "ru"
        }
        _translationState.value = cur.copy(
            sourceLangCode = nextSource,
            targetLangCode = nextTarget,
            errorMessage = null
        )
        viewModelScope.launch {
            settingsManager.updateTranslationSourceLang(nextSource)
            settingsManager.updateTranslationTargetLang(nextTarget)
        }
        if (cur.isBarVisible) {
            translateCurrentPage(targetLangCode = nextTarget, sourceLangCode = nextSource)
        }
    }

    fun translateCurrentPage(
        targetLangCode: String = _translationState.value.targetLangCode,
        sourceLangCode: String = _translationState.value.sourceLangCode
    ) {
        val tab = activeTab.value ?: return
        if (tab.isHomePage) return
        val wv = webViewPool.getLiveWebView(tab.id) ?: return
        viewModelScope.launch { settingsManager.updateTranslationTargetLang(targetLangCode) }
        _translationState.value = _translationState.value.copy(
            isBarVisible = true,
            isTranslating = true,
            sourceLangCode = sourceLangCode,
            targetLangCode = targetLangCode,
            errorMessage = null
        )
        wv.evaluateJavascript(TranslationManager.EXTRACT_NODES_JS) { raw ->
            viewModelScope.launch {
                try {
                    val unquoted = JSONObject("{\"v\":$raw}").getString("v")
                    val arr = JSONArray(unquoted)
                    val texts = List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
                    if (texts.isEmpty()) {
                        _translationState.value = _translationState.value.copy(
                            isTranslating = false,
                            errorMessage = "На странице не найден текст для перевода"
                        )
                        return@launch
                    }
                    val res = translationManager.translateBatch(
                        texts = texts,
                        targetLangCode = targetLangCode,
                        sourceLangCode = sourceLangCode
                    )
                    res.onSuccess { batch ->
                        val translatedJson = JSONArray(batch.translatedTexts).toString()
                        val applyJs = TranslationManager.buildApplyTranslationJs(translatedJson)
                        wv.evaluateJavascript(applyJs, null)
                        _translationState.value = _translationState.value.copy(
                            isTranslating = false,
                            isTranslated = true,
                            detectedSourceLang = batch.detectedSourceLang ?: _translationState.value.detectedSourceLang,
                            errorMessage = null
                        )
                    }.onFailure { err ->
                        _translationState.value = _translationState.value.copy(
                            isTranslating = false,
                            errorMessage = err.message ?: "Не удалось перевести страницу"
                        )
                    }
                } catch (_: Exception) {
                    _translationState.value = _translationState.value.copy(
                        isTranslating = false,
                        errorMessage = "Ошибка обработки текста страницы"
                    )
                }
            }
        }
    }

    fun restoreOriginalPageTranslation() {
        val tab = activeTab.value ?: return
        val wv = webViewPool.getLiveWebView(tab.id) ?: return
        wv.evaluateJavascript(TranslationManager.RESTORE_ORIGINAL_JS, null)
        _translationState.value = _translationState.value.copy(
            isTranslating = false,
            isTranslated = false,
            errorMessage = null
        )
    }

    fun dismissTranslationBar() {
        if (_translationState.value.isTranslated) {
            restoreOriginalPageTranslation()
        }
        _translationState.value = TranslationState(
            sourceLangCode = settings.value.translationSourceLang,
            targetLangCode = settings.value.translationTargetLang
        )
    }

    fun translateSelectedText(
        rawText: String,
        sourceLangCode: String = _selectedTextTranslation.value.sourceLangCode.ifBlank { settings.value.translationSourceLang },
        targetLangCode: String = _selectedTextTranslation.value.targetLangCode.ifBlank { settings.value.translationTargetLang }
    ) {
        val clean = rawText.trim().take(4000)
        if (clean.isBlank()) return
        _selectedTextTranslation.value = SelectedTextTranslationState(
            isVisible = true,
            originalText = clean,
            translatedText = "",
            sourceLangCode = sourceLangCode,
            detectedSourceLang = null,
            targetLangCode = targetLangCode,
            isTranslating = true,
            errorMessage = null
        )
        viewModelScope.launch {
            val res = translationManager.translateBatch(
                texts = listOf(clean),
                targetLangCode = targetLangCode,
                sourceLangCode = sourceLangCode
            )
            res.onSuccess { batch ->
                val translated = batch.translatedTexts.firstOrNull().orEmpty().trim()
                _selectedTextTranslation.value = _selectedTextTranslation.value.copy(
                    translatedText = translated,
                    detectedSourceLang = batch.detectedSourceLang,
                    isTranslating = false,
                    errorMessage = if (translated.isBlank()) "Пустой ответ от сервиса перевода" else null
                )
            }.onFailure { err ->
                _selectedTextTranslation.value = _selectedTextTranslation.value.copy(
                    isTranslating = false,
                    errorMessage = err.message ?: "Не удалось перевести выделенный текст"
                )
            }
        }
    }

    fun dismissSelectedTextTranslation() {
        _selectedTextTranslation.value = SelectedTextTranslationState(
            sourceLangCode = settings.value.translationSourceLang,
            targetLangCode = settings.value.translationTargetLang
        )
    }

    // VPN profile import helpers
    fun importVpnConfigUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val fileName = runCatching {
                app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Мой сервер"

            val rawText = runCatching {
                app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()

            if (rawText.isNullOrBlank()) {
                showIslandNotice("Не удалось прочитать .conf файл", isWarning = true)
                return@launch
            }
            val hint = fileName.substringBeforeLast('.').ifBlank { "Мой сервер" }
            vpnManager.importConfig(rawText, hint)
                .onSuccess { profile ->
                    showIslandNotice("Сервер добавлен: ${profile.serverCode}")
                }
                .onFailure { err ->
                    showIslandNotice(err.message ?: "Ошибка импорта конфигурации VPN", isWarning = true)
                }
        }
    }

    fun importVpnConfigText(name: String, rawConf: String) {
        val hint = name.trim().ifBlank { "Мой сервер" }
        vpnManager.importConfig(rawConf, hint)
            .onSuccess { profile ->
                showIslandNotice("Сервер добавлен: ${profile.serverCode}")
            }
            .onFailure { err ->
                showIslandNotice(err.message ?: "Неверный формат конфигурации VPN", isWarning = true)
            }
    }

    // Save page offline
    fun saveCurrentPageOffline() {
        val tab = activeTab.value ?: return
        if (tab.isHomePage) return
        val wv = webViewPool.getLiveWebView(tab.id) ?: return
        val dir = File(app.filesDir, "offline_pages").apply { mkdirs() }
        val fileName = "page_${System.currentTimeMillis()}.mht"
        val outFile = File(dir, fileName)
        wv.saveWebArchive(outFile.absolutePath, false) { savedPath ->
            if (savedPath != null) {
                viewModelScope.launch {
                    val file = File(savedPath)
                    db.offlinePageDao().insert(
                        OfflinePageEntity(
                            title = tab.title.ifBlank { tab.url },
                            url = tab.url,
                            filePath = savedPath,
                            sizeBytes = file.length()
                        )
                    )
                    showIslandNotice("Страница сохранена офлайн")
                }
            } else {
                showIslandNotice("Не удалось сохранить страницу", isWarning = true)
            }
        }
    }

    fun openOfflinePage(page: OfflinePageEntity) {
        val file = File(page.filePath)
        if (!file.exists()) {
            showIslandNotice("Файл офлайн-страницы не найден", isWarning = true)
            return
        }
        createNewTab(isPrivate = false, url = Uri.fromFile(file).toString(), switchToTab = true)
    }

    fun deleteOfflinePage(page: OfflinePageEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            File(page.filePath).delete()
            db.offlinePageDao().deleteById(page.id)
        }
    }

    // Print page
    fun printCurrentPage(activityContext: android.content.Context) {
        val tab = activeTab.value ?: return
        if (tab.isHomePage) return
        val wv = webViewPool.getLiveWebView(tab.id) ?: return
        val printManager = activityContext.getSystemService(PrintManager::class.java)
        val jobName = "NexaSearch - ${tab.title.take(30)}"
        val adapter = wv.createPrintDocumentAdapter(jobName)
        printManager?.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    // Install current site as a standalone WebApp on home screen
    fun pinCurrentPageToHomeScreen() {
        prepareWebAppInstall()
    }

    fun prepareWebAppInstall() {
        val tab = activeTab.value ?: return
        if (tab.isHomePage || tab.url.isBlank()) return
        val wv = webViewPool.getLiveWebView(tab.id)
        if (wv != null && settings.value.enableJavaScript) {
            wv.evaluateJavascript(NexaWebScripts.EXTRACT_WEBAPP_META_JS) { rawMeta ->
                viewModelScope.launch {
                    _webAppInstallPrompt.value = WebAppInstallHelper.resolveInstallPrompt(
                        pageUrl = tab.url,
                        fallbackTitle = tab.title,
                        rawJsMeta = rawMeta
                    )
                }
            }
        } else {
            viewModelScope.launch {
                _webAppInstallPrompt.value = WebAppInstallHelper.resolveInstallPrompt(
                    pageUrl = tab.url,
                    fallbackTitle = tab.title,
                    rawJsMeta = null
                )
            }
        }
    }

    fun dismissWebAppInstallPrompt() {
        _webAppInstallPrompt.value = null
    }

    fun confirmWebAppInstall(customTitle: String) {
        val prompt = _webAppInstallPrompt.value ?: return
        _webAppInstallPrompt.value = null
        val requested = WebAppInstallHelper.requestPinWebAppShortcut(
            context = app,
            metadata = prompt.metadata,
            customTitle = customTitle,
            iconBitmap = prompt.iconBitmap
        )
        if (requested) {
            val label = customTitle.trim().ifBlank { prompt.metadata.appName }
            showIslandNotice("Приложение «$label» добавлено на экран")
        } else {
            showIslandNotice("Лаунчер не поддерживает добавление веб-приложений", isWarning = true)
        }
    }

    // QR Share & PDF Viewer
    fun showQrForUrl(url: String) {
        _qrShareUrl.value = url
    }

    fun dismissQrShare() {
        _qrShareUrl.value = null
    }

    fun openPdfUri(uri: Uri) {
        _pdfUriToView.value = uri
        _destination.value = AppDestination.PDF_VIEWER
    }

    fun openDownloadItem(item: DownloadEntity, context: android.content.Context) {
        val uriString = item.localUri
        if (uriString != null && (item.mimeType == "application/pdf" || item.fileName.endsWith(".pdf", true))) {
            openPdfUri(Uri.parse(uriString))
            return
        }
        val intent = downloadHelper.openDownloadedFile(item)
        if (intent != null) {
            runCatching { context.startActivity(intent) }.onFailure {
                showIslandNotice("Нет приложения для открытия файла", isWarning = true)
            }
        } else {
            showIslandNotice("Файл недоступен", isWarning = true)
        }
    }

    // Bookmarks & Quick Links
    fun toggleBookmarkForCurrentPage() {
        val tab = activeTab.value ?: return
        if (tab.isHomePage) return
        viewModelScope.launch {
            val existing = db.bookmarkDao().findByUrl(tab.url)
            if (existing != null) {
                db.bookmarkDao().deleteById(existing.id)
                showIslandNotice("Удалено из закладок")
            } else {
                db.bookmarkDao().insert(
                    BookmarkEntity(
                        title = tab.title.ifBlank { tab.url },
                        url = tab.url,
                        folder = "Общие"
                    )
                )
                showIslandNotice("Добавлено в закладки")
            }
        }
    }

    fun addOrUpdateBookmark(id: Long?, title: String, url: String, folder: String) {
        viewModelScope.launch {
            val cleanFolder = folder.trim().ifBlank { "Общие" }
            val normalizedUrl = if (url.startsWith("http")) url else "https://$url"
            if (id == null || id == 0L) {
                db.bookmarkDao().insert(BookmarkEntity(title = title.ifBlank { normalizedUrl }, url = normalizedUrl, folder = cleanFolder))
            } else {
                db.bookmarkDao().update(BookmarkEntity(id = id, title = title.ifBlank { normalizedUrl }, url = normalizedUrl, folder = cleanFolder))
            }
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { db.bookmarkDao().deleteById(id) }
    }

    fun exportBookmarksToUri(uri: Uri, asJson: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = bookmarks.value
            if (current.isEmpty()) {
                showIslandNotice("Список закладок пуст", isWarning = true)
                return@launch
            }
            val payload = if (asJson) {
                BookmarkExchangeHelper.exportToJson(current)
            } else {
                BookmarkExchangeHelper.exportToNetscapeHtml(current)
            }
            val ok = runCatching {
                app.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                } ?: error("Cannot open output stream")
                true
            }.getOrDefault(false)
            if (ok) {
                showIslandNotice("Экспортировано закладок: ${current.size}")
            } else {
                showIslandNotice("Не удалось экспортировать закладки", isWarning = true)
            }
        }
    }

    fun importBookmarksFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val raw = runCatching {
                app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (raw.isNullOrBlank()) {
                showIslandNotice("Не удалось прочитать файл закладок", isWarning = true)
                return@launch
            }
            val parsed = BookmarkExchangeHelper.parseImportedBookmarks(raw)
            if (parsed.isEmpty()) {
                showIslandNotice("Закладки в файле не найдены", isWarning = true)
                return@launch
            }
            val existingUrls = bookmarks.value.map { it.url }.toMutableSet()
            var added = 0
            parsed.forEach { entry ->
                if (existingUrls.add(entry.url)) {
                    db.bookmarkDao().insert(
                        BookmarkEntity(
                            title = entry.title,
                            url = entry.url,
                            folder = entry.folder
                        )
                    )
                    added++
                }
            }
            if (added > 0) {
                showIslandNotice("Импортировано закладок: $added")
            } else {
                showIslandNotice("Все закладки из файла уже сохранены")
            }
        }
    }

    fun addQuickLink(
        title: String,
        url: String,
        isPinned: Boolean = true,
        customIconColor: Long = 0L
    ) {
        viewModelScope.launch {
            val normalizedUrl = if (url.startsWith("http")) url else "https://$url"
            val pos = quickLinks.value.size
            db.quickLinkDao().insert(
                QuickLinkEntity(
                    title = title.ifBlank { normalizedUrl },
                    url = normalizedUrl,
                    position = pos,
                    isPinned = isPinned,
                    customIconColor = customIconColor
                )
            )
        }
    }

    fun updateQuickLink(link: QuickLinkEntity) {
        viewModelScope.launch { db.quickLinkDao().update(link) }
    }

    fun togglePinQuickLink(link: QuickLinkEntity) {
        viewModelScope.launch {
            db.quickLinkDao().update(link.copy(isPinned = !link.isPinned))
        }
    }

    fun deleteQuickLink(id: Long) {
        viewModelScope.launch { db.quickLinkDao().deleteById(id) }
    }

    fun moveQuickLink(fromIndex: Int, toIndex: Int) {
        val list = quickLinks.value.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        val reindexed = list.mapIndexed { idx, q -> q.copy(position = idx) }
        viewModelScope.launch { db.quickLinkDao().updateAll(reindexed) }
    }

    // History management
    fun deleteHistoryEntry(id: Long) {
        viewModelScope.launch { db.historyDao().deleteById(id) }
    }

    fun deleteRecentSiteByUrl(url: String) {
        viewModelScope.launch {
            db.historyDao().deleteByUrl(url)
            showIslandNotice("Сайт убран из недавних")
        }
    }

    fun clearRecentSites() {
        viewModelScope.launch {
            db.historyDao().clearAll()
            showIslandNotice("Список недавних сайтов очищен")
        }
    }

    fun clearHistoryByPeriod(period: HistoryClearPeriod) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            when (period) {
                HistoryClearPeriod.LAST_HOUR -> db.historyDao().deleteSince(now - 3_600_000L)
                HistoryClearPeriod.LAST_24_HOURS -> db.historyDao().deleteSince(now - 86_400_000L)
                HistoryClearPeriod.LAST_7_DAYS -> db.historyDao().deleteSince(now - 7 * 86_400_000L)
                HistoryClearPeriod.ALL_TIME -> db.historyDao().clearAll()
            }
            showIslandNotice("История очищена")
        }
    }

    // Custom wallpaper from Photo Picker
    fun saveCustomWallpaperFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val outFile = File(app.filesDir, "custom_wallpaper.jpg")
                app.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                }
                settingsManager.updateWallpaper(WallpaperPreset.CUSTOM, outFile.absolutePath)
                showIslandNotice("Фон стартовой страницы обновлён")
            } catch (_: Exception) {
                showIslandNotice("Не удалось загрузить изображение", isWarning = true)
            }
        }
    }

    // Clear data from settings
    fun clearData(
        history: Boolean,
        searchQueries: Boolean,
        cookies: Boolean,
        cache: Boolean,
        webStorage: Boolean,
        offlinePages: Boolean,
        passwords: Boolean = false
    ) {
        viewModelScope.launch {
            val activeWv = activeTab.value?.let { webViewPool.getLiveWebView(it.id) }
            privacyManager.clearBrowsingData(
                clearHistory = history,
                clearSearchQueries = searchQueries,
                clearCookies = cookies,
                clearCache = cache,
                clearWebStorage = webStorage,
                clearOfflinePages = offlinePages,
                clearPasswords = passwords,
                activeWebView = activeWv
            )
            showIslandNotice("Выбранные данные очищены")
        }
    }

    fun updateSitePermission(entity: SitePermissionEntity) {
        viewModelScope.launch {
            db.sitePermissionDao().upsert(entity)
            activeTab.value?.let { tab ->
                val activeHost = Uri.parse(tab.url).host?.lowercase()?.removePrefix("www.")
                if (activeHost == entity.host.lowercase().removePrefix("www.")) {
                    webViewPool.getLiveWebView(tab.id)?.reload()
                }
            }
        }
    }

    fun deleteSitePermission(host: String) {
        viewModelScope.launch {
            db.sitePermissionDao().deleteByHost(host)
            showIslandNotice("Настройки для $host сброшены")
        }
    }

    fun clearSiteDataForCurrentHost(host: String, fullOriginUrl: String) {
        viewModelScope.launch {
            withContext(Dispatchers.Main) {
                if (fullOriginUrl.isNotBlank()) {
                    WebStorage.getInstance().deleteOrigin(fullOriginUrl)
                }
                val cm = CookieManager.getInstance()
                val cookieStr = cm.getCookie(fullOriginUrl).orEmpty()
                cookieStr.split(';').forEach { pair ->
                    val name = pair.substringBefore('=').trim()
                    if (name.isNotBlank()) {
                        cm.setCookie(fullOriginUrl, "$name=; Expires=Thu, 01 Jan 1970 00:00:01 GMT; Path=/")
                        cm.setCookie("https://$host", "$name=; Expires=Thu, 01 Jan 1970 00:00:01 GMT; Path=/")
                    }
                }
                cm.flush()
                activeTab.value?.let { tab ->
                    webViewPool.getLiveWebView(tab.id)?.apply {
                        clearCache(false)
                        reload()
                    }
                }
            }
            showIslandNotice("Кэш и данные сайта $host очищены")
        }
    }

    fun toggleSiteDesktopMode(host: String) {
        if (host.isBlank()) return
        val cleanHost = host.lowercase().removePrefix("www.")
        viewModelScope.launch {
            val current = db.sitePermissionDao().getByHost(cleanHost) ?: SitePermissionEntity(host = cleanHost)
            val currentEffective = current.desktopMode ?: (settings.value.userAgentPreset == UserAgentPreset.DESKTOP)
            db.sitePermissionDao().upsert(current.copy(desktopMode = !currentEffective))
            delay(60)
            withContext(Dispatchers.Main) {
                activeTab.value?.let { webViewPool.getLiveWebView(it.id)?.reload() }
            }
        }
    }

    fun toggleSiteAdBlockException(host: String) {
        if (host.isBlank()) return
        val cleanHost = host.lowercase().removePrefix("www.")
        viewModelScope.launch {
            val current = db.sitePermissionDao().getByHost(cleanHost) ?: SitePermissionEntity(host = cleanHost)
            db.sitePermissionDao().upsert(current.copy(adBlockDisabled = !current.adBlockDisabled))
            withContext(Dispatchers.Main) {
                activeTab.value?.let { webViewPool.getLiveWebView(it.id)?.reload() }
            }
        }
    }

    fun toggleAdBlockEnabled() = viewModelScope.launch {
        val next = !settings.value.adBlockEnabled
        settingsManager.updateAdBlockEnabled(next)
        showIslandNotice(if (next) "Блокировка рекламы включена" else "Блокировка рекламы выключена")
        withContext(Dispatchers.Main) {
            activeTab.value?.let { webViewPool.getLiveWebView(it.id)?.reload() }
        }
    }

    fun updateAdBlockFilters() = viewModelScope.launch {
        val res = adBlockManager.updateFiltersFromNetwork()
        res.onSuccess { count ->
            settingsManager.updateAdBlockLastUpdated(System.currentTimeMillis())
            showIslandNotice("Фильтры обновлены: $count правил")
        }.onFailure { err ->
            showIslandNotice(err.message ?: "Ошибка обновления фильтров", isWarning = true)
        }
    }

    fun resetAdBlockStats() = viewModelScope.launch { settingsManager.resetAdBlockCount() }
    fun clearBlockedRequestsLog() = adBlockManager.clearBlockedLog()

    fun addBlockedExceptionHost(rawHostOrUrl: String) {
        val trimmed = rawHostOrUrl.trim().lowercase()
        if (trimmed.isBlank()) return
        val extractedHost = if (trimmed.contains("://")) {
            runCatching { Uri.parse(trimmed).host }.getOrNull() ?: trimmed
        } else {
            trimmed.substringBefore('/').substringBefore(':')
        }
        val cleanHost = extractedHost.removePrefix("www.").trim()
        if (!cleanHost.contains('.')) return
        viewModelScope.launch {
            val current = db.sitePermissionDao().getByHost(cleanHost) ?: SitePermissionEntity(host = cleanHost)
            db.sitePermissionDao().upsert(current.copy(adBlockDisabled = true))
            showIslandNotice("Исключение добавлено: $cleanHost")
        }
    }

    // Settings shortcuts
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsManager.updateThemeMode(mode) }
    fun setAccentPreset(preset: AccentPreset) = viewModelScope.launch { settingsManager.updateAccentPreset(preset) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { settingsManager.updateDynamicColor(enabled) }
    fun setUiScalePreset(preset: UiScalePreset) = viewModelScope.launch { settingsManager.updateUiScalePreset(preset) }
    fun setSearchEngine(engine: SearchEngine) = viewModelScope.launch { settingsManager.updateSearchEngine(engine) }
    fun setCustomSearch(name: String, template: String) = viewModelScope.launch {
        settingsManager.updateCustomSearch(name, template)
    }
    fun setSearchSuggestions(enabled: Boolean) = viewModelScope.launch { settingsManager.updateSearchSuggestions(enabled) }
    fun setWallpaperPreset(preset: WallpaperPreset) = viewModelScope.launch { settingsManager.updateWallpaper(preset) }
    fun setHomeLayoutStyle(style: HomeLayoutStyle) = viewModelScope.launch { settingsManager.updateHomeLayoutStyle(style) }
    fun setShowClockWidget(show: Boolean) = viewModelScope.launch { settingsManager.updateShowClockWidget(show) }
    fun setShowQuickLinksWidget(show: Boolean) = viewModelScope.launch { settingsManager.updateShowQuickLinksWidget(show) }
    fun setShowRecentSitesWidget(show: Boolean) = viewModelScope.launch { settingsManager.updateShowRecentSitesWidget(show) }
    fun setStartPageColumns(columns: Int) = viewModelScope.launch { settingsManager.updateStartPageColumns(columns) }
    fun setStartPageTransparency(alpha: Float) = viewModelScope.launch { settingsManager.updateStartPageTransparency(alpha) }
    fun setHideBottomBarOnScroll(hide: Boolean) = viewModelScope.launch {
        settingsManager.updateHideBottomBarOnScroll(hide)
        if (!hide) showBrowserChrome()
    }
    fun setShowNexaIsland(show: Boolean) = viewModelScope.launch { settingsManager.updateShowNexaIsland(show) }
    fun setRestoreTabsOnLaunch(restore: Boolean) = viewModelScope.launch { settingsManager.updateRestoreTabsOnLaunch(restore) }
    fun setShowTabGridPreviews(show: Boolean) = viewModelScope.launch { settingsManager.updateShowTabGridPreviews(show) }
    fun setSaveHistory(save: Boolean) = viewModelScope.launch { settingsManager.updateSaveHistory(save) }
    fun setBlockPopups(block: Boolean) = viewModelScope.launch { settingsManager.updateBlockPopups(block) }
    fun setEnableJavaScript(enable: Boolean) = viewModelScope.launch { settingsManager.updateEnableJavaScript(enable) }
    fun setAcceptThirdPartyCookies(accept: Boolean) = viewModelScope.launch { settingsManager.updateAcceptThirdPartyCookies(accept) }
    fun setAllowAutoplay(allow: Boolean) = viewModelScope.launch { settingsManager.updateAllowAutoplay(allow) }
    fun setAdBlockEnabled(enabled: Boolean) = viewModelScope.launch { settingsManager.updateAdBlockEnabled(enabled) }
    fun setTrackerProtectionEnabled(enabled: Boolean) = viewModelScope.launch { settingsManager.updateTrackerProtectionEnabled(enabled) }
    fun setPhishingProtection(enabled: Boolean) = viewModelScope.launch { settingsManager.updatePhishingProtection(enabled) }
    fun setHttpsUpgrade(enabled: Boolean) = viewModelScope.launch { settingsManager.updateHttpsUpgrade(enabled) }
    fun setDoNotTrack(enabled: Boolean) = viewModelScope.launch { settingsManager.updateDoNotTrack(enabled) }
    fun setAllowExternalIntents(allow: Boolean) = viewModelScope.launch { settingsManager.updateAllowExternalIntents(allow) }
    fun setDefaultGeo(allow: Boolean) = viewModelScope.launch { settingsManager.updateDefaultGeolocation(allow) }
    fun setDefaultCamera(allow: Boolean) = viewModelScope.launch { settingsManager.updateDefaultCamera(allow) }
    fun setDefaultMic(allow: Boolean) = viewModelScope.launch { settingsManager.updateDefaultMicrophone(allow) }
    fun setDefaultNotif(allow: Boolean) = viewModelScope.launch { settingsManager.updateDefaultNotifications(allow) }
    fun setDownloadNotifications(enabled: Boolean) = viewModelScope.launch { settingsManager.updateDownloadNotifications(enabled) }
    fun setDownloadFolderUri(uri: String) = viewModelScope.launch { settingsManager.updateDownloadFolderUri(uri) }
    fun setAskDownloadLocation(ask: Boolean) = viewModelScope.launch { settingsManager.updateAskDownloadLocation(ask) }
    fun setAutoOpenDownloads(enabled: Boolean) = viewModelScope.launch { settingsManager.updateAutoOpenDownloads(enabled) }
    fun setAutoTranslateEnabled(enabled: Boolean) = viewModelScope.launch { settingsManager.updateAutoTranslateEnabled(enabled) }
    fun signInWithGoogle(activity: android.app.Activity) = viewModelScope.launch {
        googleAuthManager.signInWithGoogle(activity)
    }
    fun signOutGoogle(activity: android.app.Activity? = null) = viewModelScope.launch {
        googleAuthManager.signOut(activity)
    }
    fun setPasswordSavingEnabled(enabled: Boolean) = viewModelScope.launch { settingsManager.updatePasswordSavingEnabled(enabled) }
    fun setPasswordAutofillEnabled(enabled: Boolean) = viewModelScope.launch { settingsManager.updatePasswordAutofillEnabled(enabled) }
    fun setBackgroundMediaPlayback(enabled: Boolean) = viewModelScope.launch {
        settingsManager.updateBackgroundMediaPlayback(enabled)
    }
    fun setUserAgent(preset: UserAgentPreset, custom: String? = null) = viewModelScope.launch {
        settingsManager.updateUserAgent(preset, custom)
        activeTab.value?.let { webViewPool.getLiveWebView(it.id)?.reload() }
    }
    fun setPageTextZoom(zoom: Int) = viewModelScope.launch { settingsManager.updatePageTextZoom(zoom) }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _tabs.value = _tabs.value.map { if (it.id == tabId) transform(it) else it }
    }

    private fun persistNormalTabs() {
        viewModelScope.launch(Dispatchers.IO) {
            val normals = _tabs.value.filterNot { it.isPrivate }.mapIndexed { idx, t ->
                TabEntity(
                    id = t.id,
                    url = t.url,
                    title = t.title,
                    isPrivate = false,
                    position = idx,
                    thumbnailPath = t.thumbnailPath,
                    groupName = t.groupName
                )
            }
            db.tabDao().deleteAllNormal()
            if (normals.isNotEmpty()) {
                db.tabDao().upsertAll(normals)
            }
        }
    }

    private fun persistActiveTabId(tabId: String) {
        viewModelScope.launch { settingsManager.updateActiveTabId(tabId) }
    }

    override fun onCleared() {
        webViewPool.releaseAll()
        super.onCleared()
    }
}
