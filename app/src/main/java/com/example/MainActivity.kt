package com.example

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.app.UiModeManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.util.Rational
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.DownloadEntity
import com.example.data.prefs.UserAgentPreset
import com.example.manager.DownloadManagerHelper
import com.example.manager.TranslationLanguage
import com.example.manager.WebAppInstallPrompt
import com.example.ui.browser.NexaWebScripts
import com.example.ui.browser.NexaWebViewContainer
import com.example.ui.components.AutofillSuggestionBar
import com.example.ui.components.LanguagePickerDialog
import com.example.ui.components.NexaAddressBar
import com.example.ui.components.NexaBottomBar
import com.example.ui.components.NexaBrowserMenuSheet
import com.example.ui.components.NexaIslandBar
import com.example.ui.components.NexaKeyboardOmniboxOverlay
import com.example.ui.components.NexaSplashOverlay
import com.example.ui.components.TranslationControlBar
import com.example.ui.model.AppDestination
import com.example.ui.model.SavePasswordPrompt
import com.example.ui.model.SelectedTextTranslationState
import com.example.ui.model.SitePermissionType
import com.example.ui.screens.BlockedRequestsDialog
import com.example.ui.screens.BookmarksScreen
import com.example.ui.screens.ConnectionSecurityDialog
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.ExtensionsScreen
import com.example.ui.screens.ExternalIntentDialog
import com.example.ui.screens.FindInPageBar
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.PasswordsScreen
import com.example.ui.screens.PdfViewerScreen
import com.example.ui.screens.PhishingWarningDialog
import com.example.ui.screens.QrScannerScreen
import com.example.ui.screens.QrShareDialog
import com.example.ui.screens.ReaderModeOverlay
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SitePermissionDialog
import com.example.ui.screens.SiteSettingsDialog
import com.example.ui.screens.SslWarningDialog
import com.example.ui.screens.StartPageScreen
import com.example.ui.screens.TabSwitcherScreen
import com.example.ui.theme.NexaSearchTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.resolveIsDarkTheme
import com.example.ui.viewmodel.BrowserViewModel
import com.example.vpn.VpnScreen
import com.example.vpn.VpnStatus
import kotlinx.coroutines.delay
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private val viewModel: BrowserViewModel by viewModels()
    private var isInPipMode by mutableStateOf(false)
    private var hasHtml5FullscreenVideo by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
            val isFullscreen by viewModel.isFullscreen.collectAsStateWithLifecycle()

            val isDark = resolveIsDarkTheme(
                themeMode = settings.themeMode,
                isIncognito = activeTab?.isPrivate == true
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                var previousAppliedMode by remember { mutableStateOf<ThemeMode?>(null) }
                LaunchedEffect(settings.themeMode) {
                    val mode = settings.themeMode
                    val prev = previousAppliedMode
                    previousAppliedMode = mode
                    if (mode == ThemeMode.SYSTEM && (prev == null || prev == ThemeMode.SYSTEM)) {
                        return@LaunchedEffect
                    }
                    val uiModeManager = getSystemService(UiModeManager::class.java)
                    val targetMode = when (mode) {
                        ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
                        ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                        ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                    }
                    runCatching { uiModeManager?.setApplicationNightMode(targetMode) }
                }
            }

            LaunchedEffect(isDark, isFullscreen, isInPipMode) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
                if (isFullscreen || isInPipMode) {
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }

            NexaSearchTheme(
                themeMode = settings.themeMode,
                accentPreset = settings.accentPreset,
                dynamicColor = settings.dynamicColor,
                isIncognito = activeTab?.isPrivate == true,
                uiScaleFactor = settings.uiScalePreset.scaleFactor
            ) {
                NexaSearchRoot(
                    viewModel = viewModel,
                    isInPipMode = isInPipMode,
                    onEnterPip = { enterBrowserPip() },
                    onHtml5VideoStateChanged = { hasVideo -> hasHtml5FullscreenVideo = hasVideo }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            hasHtml5FullscreenVideo &&
            !isInPipMode
        ) {
            enterBrowserPip()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    private fun enterBrowserPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
                viewModel.showIslandNotice("Картинка в картинке не поддерживается", isWarning = true)
                return
            }
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            runCatching { enterPictureInPictureMode(params) }
                .onFailure {
                    viewModel.showIslandNotice("Не удалось открыть видео в окне", isWarning = true)
                }
        } else {
            viewModel.showIslandNotice("Режим окна доступен с Android 8.0", isWarning = true)
        }
    }

    override fun onActionModeStarted(mode: ActionMode?) {
        super.onActionModeStarted(mode)
        val tab = viewModel.activeTab.value
        if (mode != null &&
            viewModel.destination.value == AppDestination.BROWSER &&
            tab != null &&
            !tab.isHomePage &&
            viewModel.webViewPool.getLiveWebView(tab.id) != null
        ) {
            val menu = mode.menu
            if (menu != null && menu.findItem(ID_ACTION_TRANSLATE_SELECTION) == null) {
                val item = menu.add(Menu.NONE, ID_ACTION_TRANSLATE_SELECTION, Menu.NONE, "Перевести (Nexa)")
                item.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                item.setOnMenuItemClickListener {
                    val wv = viewModel.webViewPool.getLiveWebView(tab.id)
                    wv?.evaluateJavascript(NexaWebScripts.EXTRACT_SELECTED_TEXT_JS) { raw ->
                        val selected = runCatching {
                            JSONObject("{\"v\":$raw}").optString("v", "")
                        }.getOrDefault("").trim()
                        if (selected.isNotBlank()) {
                            viewModel.translateSelectedText(selected)
                        } else {
                            viewModel.showIslandNotice("Выделите фрагмент текста для перевода", isWarning = true)
                        }
                    }
                    mode.finish()
                    true
                }
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(DownloadManagerHelper.EXTRA_OPEN_DOWNLOADS, false) == true) {
            viewModel.navigateTo(AppDestination.DOWNLOADS)
            return
        }
        if (intent?.action == Intent.ACTION_VIEW) {
            val dataUrl = intent.dataString
            if (!dataUrl.isNullOrBlank()) {
                viewModel.createNewTab(isPrivate = false, url = dataUrl, switchToTab = true)
            }
        }
    }

    companion object {
        private const val ID_ACTION_TRANSLATE_SELECTION = 0x4E5801
    }
}

@Composable
private fun NexaSearchRoot(
    viewModel: BrowserViewModel,
    isInPipMode: Boolean,
    onEnterPip: () -> Unit,
    onHtml5VideoStateChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val destination by viewModel.destination.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val isOmniboxFocused by viewModel.isOmniboxFocused.collectAsStateWithLifecycle()
    val isFullscreen by viewModel.isFullscreen.collectAsStateWithLifecycle()
    val isTopBarVisible by viewModel.isTopBarVisible.collectAsStateWithLifecycle()
    val isBottomBarVisible by viewModel.isBottomBarVisible.collectAsStateWithLifecycle()
    val islandState by viewModel.islandState.collectAsStateWithLifecycle()
    val quickLinks by viewModel.quickLinks.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
    val allHistory by viewModel.allHistory.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val bookmarkFolders by viewModel.bookmarkFolders.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val offlinePages by viewModel.offlinePages.collectAsStateWithLifecycle()
    val sitePermissions by viewModel.sitePermissions.collectAsStateWithLifecycle()
    val findInPage by viewModel.findInPage.collectAsStateWithLifecycle()
    val readerArticle by viewModel.readerArticle.collectAsStateWithLifecycle()
    val qrShareUrl by viewModel.qrShareUrl.collectAsStateWithLifecycle()
    val webAppInstallPrompt by viewModel.webAppInstallPrompt.collectAsStateWithLifecycle()
    val pdfUriToView by viewModel.pdfUriToView.collectAsStateWithLifecycle()
    val phishingPrompt by viewModel.phishingPrompt.collectAsStateWithLifecycle()
    val sslWarningPrompt by viewModel.sslWarningPrompt.collectAsStateWithLifecycle()
    val externalIntentPrompt by viewModel.externalIntentPrompt.collectAsStateWithLifecycle()
    val sitePermissionPrompt by viewModel.sitePermissionPrompt.collectAsStateWithLifecycle()
    val translationState by viewModel.translationState.collectAsStateWithLifecycle()
    val selectedTextTranslation by viewModel.selectedTextTranslation.collectAsStateWithLifecycle()
    val linkLongPressPrompt by viewModel.linkLongPressPrompt.collectAsStateWithLifecycle()
    val savedCredentials by viewModel.savedCredentials.collectAsStateWithLifecycle()
    val autofillSuggestions by viewModel.autofillSuggestions.collectAsStateWithLifecycle()
    val savePasswordPrompt by viewModel.savePasswordPrompt.collectAsStateWithLifecycle()
    val activeTabScrollY by viewModel.activeTabScrollY.collectAsStateWithLifecycle()
    val extensions by viewModel.extensions.collectAsStateWithLifecycle()
    val isInstallingExtension by viewModel.isInstallingExtension.collectAsStateWithLifecycle()
    val vpnState by viewModel.vpnState.collectAsStateWithLifecycle()
    val adBlockStats by viewModel.adBlockStats.collectAsStateWithLifecycle()
    val blockedRequestsLog by viewModel.blockedRequestsLog.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    var showSplash by remember { mutableStateOf(true) }
    var showMenuSheet by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showSiteSettingsDialog by remember { mutableStateOf(false) }
    var showAdBlockLogDialog by remember { mutableStateOf(false) }
    var showExitDownloadConfirm by remember { mutableStateOf(false) }
    var html5CustomView by remember { mutableStateOf<View?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingDownloadChoice by remember { mutableStateOf<List<String>?>(null) }

    LaunchedEffect(Unit) {
        delay(680L)
        showSplash = false
    }

    LaunchedEffect(Unit) {
        viewModel.autoOpenDownloadEvent.collect { completedItem ->
            viewModel.openDownloadItem(completedItem, context)
        }
    }

    // File chooser for WebView <input type="file">
    val singleFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        pendingFileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        pendingFileCallback = null
    }

    val multiFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pendingFileCallback?.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
        pendingFileCallback = null
    }

    // Download folder picker when askDownloadLocation == true
    val downloadFolderChoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val pending = pendingDownloadChoice
        pendingDownloadChoice = null
        if (pending != null) {
            if (treeUri != null) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                }
            }
            viewModel.downloadHelper.startDownload(
                url = pending[0],
                userAgent = pending[1],
                contentDisposition = pending[2],
                mimeType = pending[3],
                customFolderTreeUri = treeUri?.toString()
            )
        }
    }

    // Notification permission launcher (Android 13+)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    // Voice search launcher
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                viewModel.submitInput(spoken)
            }
        }
    }

    val launchVoiceSearch: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Скажите запрос для NexaSearch")
        }
        runCatching { voiceLauncher.launch(intent) }.onFailure {
            viewModel.showIslandNotice("Голосовой ввод недоступен на устройстве", isWarning = true)
        }
    }

    // Runtime permissions for site camera/mic/geolocation
    val siteRuntimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val allGranted = grants.values.all { it }
        viewModel.resolveSitePermissionPrompt(allow = allGranted, rememberChoice = true)
    }

    // OS VPN permission launcher (VpnService.prepare)
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            viewModel.vpnManager.connect()
        } else {
            viewModel.showIslandNotice("Для работы VPN нужно системное разрешение", isWarning = true)
        }
    }

    val currentTab = activeTab
    val isCurrentBookmarked = remember(bookmarks, currentTab?.url) {
        currentTab != null && !currentTab.isHomePage && bookmarks.any { it.url == currentTab.url }
    }
    val hasRunningDownloads = remember(downloads) {
        downloads.any { it.status == DownloadEntity.STATUS_RUNNING }
    }

    // System Back Button Handling (including active-download warning before exiting app)
    BackHandler(
        enabled = readerArticle != null ||
            findInPage.isVisible ||
            isOmniboxFocused ||
            isFullscreen ||
            html5CustomView != null ||
            destination != AppDestination.BROWSER ||
            (currentTab != null && !currentTab.isHomePage) ||
            hasRunningDownloads
    ) {
        when {
            html5CustomView != null -> html5CustomView = null
            readerArticle != null -> viewModel.closeReaderMode()
            findInPage.isVisible -> viewModel.closeFindInPage()
            isOmniboxFocused -> viewModel.setOmniboxFocused(false)
            isFullscreen -> viewModel.exitFullscreen()
            destination != AppDestination.BROWSER -> viewModel.navigateBackDestination()
            currentTab != null && !currentTab.isHomePage -> viewModel.goBack()
            hasRunningDownloads -> showExitDownloadConfirm = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (destination) {
            AppDestination.TABS -> {
                TabSwitcherScreen(
                    tabs = tabs,
                    activeTabId = currentTab?.id.orEmpty(),
                    showPreviews = settings.showTabGridPreviews,
                    hasClosedTabs = viewModel.hasClosedTabs(),
                    onBack = { viewModel.navigateTo(AppDestination.BROWSER) },
                    onSelectTab = { viewModel.selectTab(it) },
                    onCloseTab = { viewModel.closeTab(it) },
                    onDuplicateTab = { viewModel.duplicateTab(it) },
                    onCloseOtherTabs = { viewModel.closeOtherTabs(it) },
                    onMoveTab = { f, t -> viewModel.moveTab(f, t) },
                    onAssignTabGroup = { tabId, group -> viewModel.assignTabGroup(tabId, group) },
                    onNewTab = { isPriv -> viewModel.createNewTab(isPrivate = isPriv) },
                    onRestoreClosedTab = { viewModel.restoreLastClosedTab() },
                    onCloseAllTabs = { privOnly -> viewModel.closeAllTabs(privOnly) },
                    onExitIncognito = { viewModel.exitIncognitoMode() },
                    onSwitchMode = { toPrivate -> viewModel.switchMode(toPrivate) }
                )
            }

            AppDestination.BOOKMARKS -> {
                BookmarksScreen(
                    bookmarks = bookmarks,
                    folders = bookmarkFolders,
                    offlinePages = offlinePages,
                    onBack = { viewModel.navigateBackDestination() },
                    onOpenUrl = { url ->
                        currentTab?.let { viewModel.loadUrlInTab(it.id, url) }
                        viewModel.navigateTo(AppDestination.BROWSER)
                    },
                    onSaveBookmark = { id, t, u, f -> viewModel.addOrUpdateBookmark(id, t, u, f) },
                    onDeleteBookmark = { viewModel.deleteBookmark(it) },
                    onExportBookmarks = { uri -> viewModel.exportBookmarksToUri(uri) },
                    onImportBookmarks = { uri -> viewModel.importBookmarksFromUri(uri) },
                    onOpenOfflinePage = { viewModel.openOfflinePage(it) },
                    onDeleteOfflinePage = { viewModel.deleteOfflinePage(it) }
                )
            }

            AppDestination.HISTORY -> {
                HistoryScreen(
                    history = allHistory,
                    onBack = { viewModel.navigateBackDestination() },
                    onOpenUrl = { url ->
                        currentTab?.let { viewModel.loadUrlInTab(it.id, url) }
                        viewModel.navigateTo(AppDestination.BROWSER)
                    },
                    onDeleteEntry = { viewModel.deleteHistoryEntry(it) },
                    onClearByPeriod = { viewModel.clearHistoryByPeriod(it) }
                )
            }

            AppDestination.DOWNLOADS -> {
                DownloadsScreen(
                    downloads = downloads,
                    downloadFolderUri = settings.downloadFolderUri,
                    onBack = { viewModel.navigateBackDestination() },
                    onSelectFolderUri = { viewModel.setDownloadFolderUri(it) },
                    onPause = { viewModel.downloadHelper.pauseDownload(it) },
                    onResume = { viewModel.downloadHelper.resumeDownload(it) },
                    onCancel = { viewModel.downloadHelper.cancelDownload(it) },
                    onRetry = { viewModel.downloadHelper.retryDownload(it) },
                    onDelete = { viewModel.downloadHelper.deleteDownload(it) },
                    onOpenItem = { viewModel.openDownloadItem(it, context) }
                )
            }

            AppDestination.PASSWORDS -> {
                PasswordsScreen(
                    credentials = savedCredentials,
                    decryptPassword = { viewModel.passwordManager.decrypt(it) },
                    onBack = { viewModel.navigateBackDestination() },
                    onSaveCredential = { id, host, user, pwd ->
                        viewModel.saveManualCredential(id, host, user, pwd)
                    },
                    onDeleteCredential = { viewModel.deleteCredential(it) },
                    onCopiedNotice = { msg -> viewModel.showIslandNotice(msg) }
                )
            }

            AppDestination.EXTENSIONS -> {
                ExtensionsScreen(
                    extensions = extensions,
                    isInstalling = isInstallingExtension,
                    onBack = { viewModel.navigateBackDestination() },
                    onToggleExtension = { ext, enabled -> viewModel.toggleExtension(ext, enabled) },
                    onDeleteExtension = { ext -> viewModel.deleteExtension(ext) },
                    onInstallFromFileUri = { uri -> viewModel.installExtensionFromUri(uri) },
                    onInstallFromUrl = { url -> viewModel.installExtensionFromUrl(url) },
                    onInstallRawScript = { name, code -> viewModel.installRawUserScript(name, code) }
                )
            }

            AppDestination.VPN -> {
                VpnScreen(
                    state = vpnState,
                    onBack = { viewModel.navigateBackDestination() },
                    onConnectToggle = {
                        if (vpnState.status == VpnStatus.CONNECTED || vpnState.status == VpnStatus.CONNECTING) {
                            viewModel.vpnManager.disconnect()
                        } else {
                            val consentIntent = viewModel.vpnManager.needsVpnPermissionIntent()
                            if (consentIntent != null) {
                                vpnPermissionLauncher.launch(consentIntent)
                            } else {
                                viewModel.vpnManager.connect()
                            }
                        }
                    },
                    onSelectServer = { viewModel.vpnManager.selectServer(it) },
                    onSelectFastestServer = {
                        val consentIntent = viewModel.vpnManager.needsVpnPermissionIntent()
                        if (consentIntent != null && vpnState.status == VpnStatus.DISCONNECTED) {
                            viewModel.vpnManager.selectFastestServer(autoConnectIfDisconnected = false)
                        } else {
                            viewModel.vpnManager.selectFastestServer(autoConnectIfDisconnected = true)
                        }
                    },
                    onMeasurePings = { viewModel.vpnManager.measureAllServerPings() },
                    onRefreshIp = { viewModel.vpnManager.refreshExternalIp() },
                    onAutoReconnectChange = { viewModel.vpnManager.setAutoReconnect(it) },
                    onMtuChange = { viewModel.vpnManager.setMtu(it) },
                    onIpv4OnlyChange = { viewModel.vpnManager.setIpv4Only(it) },
                    onUsePublicDnsChange = { viewModel.vpnManager.setUsePublicDns(it) },
                    onImportUri = { viewModel.importVpnConfigUri(it) },
                    onImportRawText = { name, rawConf -> viewModel.importVpnConfigText(name, rawConf) },
                    onDeleteServer = { viewModel.vpnManager.deleteCustomServer(it) }
                )
            }

            AppDestination.SETTINGS -> {
                SettingsScreen(
                    settings = settings,
                    sitePermissions = sitePermissions,
                    viewModel = viewModel,
                    onBack = { viewModel.navigateBackDestination() },
                    onOpenBookmarks = { viewModel.navigateTo(AppDestination.BOOKMARKS) },
                    onOpenHistory = { viewModel.navigateTo(AppDestination.HISTORY) },
                    onOpenDownloads = { viewModel.navigateTo(AppDestination.DOWNLOADS) },
                    onOpenPasswords = { viewModel.navigateTo(AppDestination.PASSWORDS) },
                    onOpenExtensions = { viewModel.navigateTo(AppDestination.EXTENSIONS) },
                    onOpenVpn = { viewModel.navigateTo(AppDestination.VPN) }
                )
            }

            AppDestination.QR_SCANNER -> {
                QrScannerScreen(
                    onBack = { viewModel.navigateBackDestination() },
                    onResult = { scanned ->
                        viewModel.submitInput(scanned)
                        viewModel.navigateTo(AppDestination.BROWSER)
                    }
                )
            }

            AppDestination.PDF_VIEWER -> {
                val uri = pdfUriToView
                if (uri != null) {
                    PdfViewerScreen(
                        uri = uri,
                        onBack = { viewModel.navigateBackDestination() }
                    )
                } else {
                    viewModel.navigateTo(AppDestination.DOWNLOADS)
                }
            }

            AppDestination.BROWSER -> {
                val tab = currentTab
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        if (!isFullscreen && !isInPipMode && !isOmniboxFocused && tab != null) {
                            Column(
                                modifier = Modifier.windowInsetsPadding(WindowInsets.ime)
                            ) {
                                AutofillSuggestionBar(
                                    suggestions = autofillSuggestions,
                                    onSelect = { credId -> viewModel.autofillCredential(credId) },
                                    onOpenPasswords = { viewModel.navigateTo(AppDestination.PASSWORDS) },
                                    modifier = if (!isImeVisible && !isBottomBarVisible && !tab.isHomePage) {
                                        Modifier.navigationBarsPadding()
                                    } else {
                                        Modifier
                                    }
                                )
                                NexaBottomBar(
                                    visible = (isBottomBarVisible || tab.isHomePage) && !isImeVisible,
                                    canGoBack = !tab.isHomePage,
                                    canGoForward = tab.canGoForward,
                                    tabCount = tabs.size,
                                    isPrivate = tab.isPrivate,
                                    onBack = { viewModel.goBack() },
                                    onForward = { viewModel.goForward() },
                                    onHome = { viewModel.goHome() },
                                    onOpenTabs = { viewModel.navigateTo(AppDestination.TABS) },
                                    onOpenMenu = { showMenuSheet = true },
                                    onSwitchTab = { delta -> viewModel.switchAdjacentTab(delta) }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = if (isFullscreen || isInPipMode) 0.dp else innerPadding.calculateBottomPadding())
                    ) {
                        if (!isFullscreen && !isInPipMode && tab != null) {
                            if (!tab.isHomePage && !isOmniboxFocused && !findInPage.isVisible) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.background)
                                        .statusBarsPadding()
                                )
                            }
                            if (findInPage.isVisible) {
                                FindInPageBar(
                                    state = findInPage,
                                    onQueryChange = { viewModel.updateFindQuery(it) },
                                    onPrev = { viewModel.findNextMatch(false) },
                                    onNext = { viewModel.findNextMatch(true) },
                                    onClose = { viewModel.closeFindInPage() }
                                )
                            } else if (!tab.isHomePage && !isOmniboxFocused) {
                                val shouldShowAddressBar =
                                    isTopBarVisible || isImeVisible || translationState.isBarVisible || !settings.hideBottomBarOnScroll
                                AnimatedVisibility(
                                    visible = shouldShowAddressBar,
                                    enter = expandVertically(
                                        animationSpec = tween(durationMillis = 200),
                                        expandFrom = Alignment.Top
                                    ) + fadeIn(animationSpec = tween(durationMillis = 150)),
                                    exit = shrinkVertically(
                                        animationSpec = tween(durationMillis = 200),
                                        shrinkTowards = Alignment.Top
                                    ) + fadeOut(animationSpec = tween(durationMillis = 130))
                                ) {
                                    NexaAddressBar(
                                        tab = tab,
                                        isFocused = false,
                                        suggestions = suggestions,
                                        onFocusChange = { viewModel.setOmniboxFocused(it) },
                                        onQueryChange = { viewModel.onOmniboxQueryChanged(it) },
                                        onSubmit = { viewModel.submitInput(it) },
                                        onRefreshOrStop = { viewModel.reloadOrStop() },
                                        onShowSecurityInfo = { showSecurityDialog = true },
                                        onShare = {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, tab.title)
                                                putExtra(Intent.EXTRA_TEXT, tab.url)
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, "Поделиться ссылкой"))
                                        },
                                        onQrScan = { viewModel.navigateTo(AppDestination.QR_SCANNER) },
                                        onVoiceSearch = launchVoiceSearch,
                                        onExitIncognito = { viewModel.exitIncognitoMode() },
                                        onSwitchTab = { delta -> viewModel.switchAdjacentTab(delta) },
                                        showStatusBarPadding = false
                                    )
                                }
                                TranslationControlBar(
                                    state = translationState,
                                    onSelectSourceLang = { viewModel.setTranslationSourceLang(it) },
                                    onSelectTargetLang = { viewModel.setTranslationTargetLang(it) },
                                    onSwapLanguages = { viewModel.swapTranslationLanguages() },
                                    onTranslate = { viewModel.translateCurrentPage() },
                                    onShowOriginal = { viewModel.restoreOriginalPageTranslation() },
                                    onClose = { viewModel.dismissTranslationBar() }
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            if (tab == null || tab.isHomePage) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .statusBarsPadding()
                                ) {
                                    StartPageScreen(
                                        isPrivate = tab?.isPrivate == true,
                                        settings = settings,
                                        quickLinks = quickLinks,
                                        recentHistory = recentHistory,
                                        onSearchClick = { viewModel.setOmniboxFocused(true) },
                                        onVoiceSearchClick = launchVoiceSearch,
                                        onQrScanClick = { viewModel.navigateTo(AppDestination.QR_SCANNER) },
                                        onExitIncognito = { viewModel.exitIncognitoMode() },
                                        onSwitchToNormalMode = { viewModel.switchMode(toPrivate = false) },
                                        onOpenUrl = { url ->
                                            tab?.let { viewModel.loadUrlInTab(it.id, url) }
                                        },
                                        onAddQuickLink = { t, u, pin, col ->
                                            viewModel.addQuickLink(t, u, isPinned = pin, customIconColor = col)
                                        },
                                        onUpdateQuickLink = { viewModel.updateQuickLink(it) },
                                        onTogglePinQuickLink = { viewModel.togglePinQuickLink(it) },
                                        onDeleteQuickLink = { viewModel.deleteQuickLink(it) },
                                        onMoveQuickLink = { f, t -> viewModel.moveQuickLink(f, t) },
                                        onSelectWallpaperPreset = { viewModel.setWallpaperPreset(it) },
                                        onCustomWallpaperSelected = { viewModel.saveCustomWallpaperFromUri(it) },
                                        onLayoutStyleChange = { viewModel.setHomeLayoutStyle(it) },
                                        onColumnsChange = { viewModel.setStartPageColumns(it) },
                                        onTransparencyChange = { viewModel.setStartPageTransparency(it) },
                                        onThemeModeChange = { viewModel.setThemeMode(it) },
                                        onAccentPresetChange = {
                                            viewModel.setDynamicColor(false)
                                            viewModel.setAccentPreset(it)
                                        },
                                        onToggleClockWidget = { viewModel.setShowClockWidget(it) },
                                        onToggleQuickLinksWidget = { viewModel.setShowQuickLinksWidget(it) },
                                        onToggleRecentWidget = { viewModel.setShowRecentSitesWidget(it) },
                                        onDeleteRecentUrl = { viewModel.deleteRecentSiteByUrl(it) },
                                        onClearRecentHistory = { viewModel.clearRecentSites() }
                                    )
                                }
                            } else {
                                NexaWebViewContainer(
                                    tab = tab,
                                    settings = settings,
                                    sitePermissions = sitePermissions,
                                    viewModel = viewModel,
                                    isImeOpen = isImeVisible,
                                    onOpenFileChooser = { cb, accept, multiple ->
                                        pendingFileCallback?.onReceiveValue(null)
                                        pendingFileCallback = cb
                                        val mimeTypes = accept.filter { it.isNotBlank() }.ifEmpty { listOf("*/*") }.toTypedArray()
                                        if (multiple) multiFileLauncher.launch(mimeTypes)
                                        else singleFileLauncher.launch(mimeTypes)
                                    },
                                    onRequestDownloadWithChoice = { url, ua, cd, mime ->
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        pendingDownloadChoice = listOf(url, ua, cd, mime)
                                        downloadFolderChoiceLauncher.launch(null)
                                    },
                                    onCustomViewChanged = { view ->
                                        html5CustomView = view
                                        onHtml5VideoStateChanged(view != null)
                                    },
                                    onLinkLongPress = { url, imageUrl ->
                                        viewModel.openLinkLongPressPrompt(url = url, imageUrl = imageUrl)
                                    }
                                )

                                // Floating Scroll-to-Top button on long scrolled pages
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = !isFullscreen && !isInPipMode && activeTabScrollY > 950,
                                    enter = fadeIn() + scaleIn(initialScale = 0.8f),
                                    exit = fadeOut() + scaleOut(targetScale = 0.8f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(14.dp)
                                ) {
                                    SmallFloatingActionButton(
                                        onClick = { viewModel.scrollActiveTabToTop() },
                                        shape = CircleShape,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.testTag("scroll_to_top_fab")
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Наверх")
                                    }
                                }
                            }

                            if (isFullscreen && !isInPipMode) {
                                SmallFloatingActionButton(
                                    onClick = { viewModel.exitFullscreen() },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(16.dp)
                                ) {
                                    Icon(Icons.Default.FullscreenExit, contentDescription = "Выйти из полноэкранного режима")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Keyboard-Docked Omnibox Overlay (sits directly above keyboard when typing)
        if (destination == AppDestination.BROWSER &&
            !isFullscreen &&
            !isInPipMode &&
            isOmniboxFocused &&
            currentTab != null
        ) {
            NexaKeyboardOmniboxOverlay(
                tab = currentTab,
                suggestions = suggestions,
                onDismiss = { viewModel.setOmniboxFocused(false) },
                onQueryChange = { viewModel.onOmniboxQueryChanged(it) },
                onSubmit = { viewModel.submitInput(it) },
                onQrScan = { viewModel.navigateTo(AppDestination.QR_SCANNER) },
                onVoiceSearch = launchVoiceSearch
            )
        }

        // Nexa Island Floating Capsule (positioned cleanly below Address Bar when browsing)
        if (!isFullscreen && !isInPipMode && !isOmniboxFocused) {
            val addressBarVisible = destination == AppDestination.BROWSER &&
                currentTab != null && !currentTab.isHomePage && !findInPage.isVisible
            val translationBarVisible = addressBarVisible && translationState.isBarVisible
            NexaIslandBar(
                state = islandState,
                onReturnToTab = { viewModel.navigateTo(AppDestination.BROWSER) },
                onOpenDownloadsScreen = { viewModel.navigateTo(AppDestination.DOWNLOADS) },
                onOpenDownloadFile = { item -> viewModel.openDownloadItem(item, context) },
                onCancelDownload = { dlId -> viewModel.cancelDownloadById(dlId) },
                onOpenReader = { viewModel.openReaderMode() },
                onOpenFindInPage = { viewModel.openFindInPage() },
                onShare = {
                    currentTab?.let { tab ->
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, tab.url)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Поделиться ссылкой"))
                    }
                },
                onDismiss = { viewModel.dismissIslandNotice() },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = when {
                        translationBarVisible -> 118.dp
                        addressBarVisible -> 66.dp
                        else -> 0.dp
                    })
            )
        }

        // Reader Mode Overlay
        readerArticle?.let { article ->
            ReaderModeOverlay(
                article = article,
                onClose = { viewModel.closeReaderMode() }
            )
        }

        // HTML5 Video Fullscreen Overlay
        html5CustomView?.let { custom ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            (custom.parent as? ViewGroup)?.removeView(custom)
                            addView(custom)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                if (!isInPipMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    SmallFloatingActionButton(
                        onClick = onEnterPip,
                        shape = CircleShape,
                        containerColor = Color.Black.copy(alpha = 0.6f),
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(16.dp)
                            .testTag("fullscreen_pip_button")
                    ) {
                        Icon(
                            Icons.Rounded.PictureInPictureAlt,
                            contentDescription = "Видео в окне"
                        )
                    }
                }
            }
        }

        // Browser Menu Sheet
        if (showMenuSheet && currentTab != null) {
            val activeHost = remember(currentTab.url) {
                runCatching { Uri.parse(currentTab.url).host?.lowercase()?.removePrefix("www.") }.getOrNull().orEmpty()
            }
            val currentSitePerm = remember(sitePermissions, activeHost) {
                if (activeHost.isBlank()) null
                else sitePermissions.firstOrNull { it.host.lowercase().removePrefix("www.") == activeHost }
            }
            val effectiveDesktopUa = currentSitePerm?.desktopMode ?: (settings.userAgentPreset == UserAgentPreset.DESKTOP)
            val effectiveAdBlock = settings.adBlockEnabled && (currentSitePerm?.adBlockDisabled != true)

            val activeVpnServer = remember(vpnState.servers, vpnState.activeServerId) {
                vpnState.servers.firstOrNull { it.id == vpnState.activeServerId }
            }

            NexaBrowserMenuSheet(
                tab = currentTab,
                isBookmarked = isCurrentBookmarked,
                isDesktopUa = effectiveDesktopUa,
                isAdBlockEnabled = effectiveAdBlock,
                isVpnConnected = vpnState.status == VpnStatus.CONNECTED,
                vpnServerLabel = activeVpnServer?.let { if (it.isBuiltIn) it.countryRu else it.serverCode }.orEmpty(),
                sessionBlockedCount = currentTab.blockedTrackersCount,
                pageZoom = settings.pageTextZoom,
                onDismiss = { showMenuSheet = false },
                onNewTab = { viewModel.createNewTab(isPrivate = false) },
                onNewPrivateTab = { viewModel.enterIncognitoMode() },
                onExitIncognito = { viewModel.exitIncognitoMode() },
                onToggleBookmark = { viewModel.toggleBookmarkForCurrentPage() },
                onOpenBookmarks = { viewModel.navigateTo(AppDestination.BOOKMARKS) },
                onOpenHistory = { viewModel.navigateTo(AppDestination.HISTORY) },
                onOpenDownloads = { viewModel.navigateTo(AppDestination.DOWNLOADS) },
                onOpenPasswords = { viewModel.navigateTo(AppDestination.PASSWORDS) },
                onOpenExtensions = { viewModel.navigateTo(AppDestination.EXTENSIONS) },
                onOpenVpn = { viewModel.navigateTo(AppDestination.VPN) },
                onOpenQrScanner = { viewModel.navigateTo(AppDestination.QR_SCANNER) },
                onTranslate = { viewModel.openTranslationBarAndTranslate() },
                onReaderMode = { viewModel.openReaderMode() },
                onFindInPage = { viewModel.openFindInPage() },
                onToggleAdBlock = {
                    if (!currentTab.isHomePage && activeHost.isNotBlank() && settings.adBlockEnabled) {
                        viewModel.toggleSiteAdBlockException(activeHost)
                    } else {
                        viewModel.toggleAdBlockEnabled()
                    }
                },
                onSaveOffline = { viewModel.saveCurrentPageOffline() },
                onShare = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, currentTab.title)
                        putExtra(Intent.EXTRA_TEXT, currentTab.url)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Поделиться страницей"))
                },
                onShareQr = { viewModel.showQrForUrl(currentTab.url) },
                onTakeScreenshot = { viewModel.capturePageScreenshot() },
                onSavePdf = { viewModel.saveCurrentPageAsPdf() },
                onPrint = { viewModel.printCurrentPage(context) },
                onPinToHome = { viewModel.pinCurrentPageToHomeScreen() },
                onOpenAdBlockLog = { showAdBlockLogDialog = true },
                onEnterPip = {
                    viewModel.prepareVideoForPip()
                    onEnterPip()
                },
                onFullscreen = { viewModel.toggleFullscreen() },
                onToggleDesktopUa = {
                    if (activeHost.isNotBlank()) {
                        viewModel.toggleSiteDesktopMode(activeHost)
                    } else {
                        val next = if (settings.userAgentPreset == UserAgentPreset.DESKTOP) {
                            UserAgentPreset.MOBILE
                        } else {
                            UserAgentPreset.DESKTOP
                        }
                        viewModel.setUserAgent(next)
                    }
                },
                onOpenSiteSettings = { showSiteSettingsDialog = true },
                onClearSiteData = {
                    if (activeHost.isNotBlank()) {
                        viewModel.clearSiteDataForCurrentHost(activeHost, currentTab.url)
                    }
                },
                onZoomChange = { viewModel.setPageTextZoom(it) },
                onShowSiteInfo = { showSecurityDialog = true },
                onOpenSettings = { viewModel.navigateTo(AppDestination.SETTINGS) }
            )
        }

        // Dialogs
        if (showSecurityDialog && currentTab != null) {
            ConnectionSecurityDialog(tab = currentTab, onDismiss = { showSecurityDialog = false })
        }

        if (showAdBlockLogDialog) {
            BlockedRequestsDialog(
                stats = adBlockStats,
                blockedLog = blockedRequestsLog,
                onClearLog = { viewModel.clearBlockedRequestsLog() },
                onRefreshFilters = { viewModel.updateAdBlockFilters() },
                onDismiss = { showAdBlockLogDialog = false }
            )
        }

        if (showSiteSettingsDialog && currentTab != null && !currentTab.isHomePage) {
            val activeHost = remember(currentTab.url) {
                runCatching { Uri.parse(currentTab.url).host?.lowercase()?.removePrefix("www.") }.getOrNull().orEmpty()
            }
            val currentSitePerm = remember(sitePermissions, activeHost) {
                if (activeHost.isBlank()) null
                else sitePermissions.firstOrNull { it.host.lowercase().removePrefix("www.") == activeHost }
            }
            if (activeHost.isNotBlank()) {
                SiteSettingsDialog(
                    host = activeHost,
                    isSecure = currentTab.isSecure,
                    existingPerm = currentSitePerm,
                    globalSettings = settings,
                    onSave = { updated ->
                        viewModel.updateSitePermission(updated)
                        showSiteSettingsDialog = false
                    },
                    onClearSiteData = {
                        viewModel.clearSiteDataForCurrentHost(activeHost, currentTab.url)
                        showSiteSettingsDialog = false
                    },
                    onResetSiteSettings = {
                        viewModel.deleteSitePermission(activeHost)
                        showSiteSettingsDialog = false
                    },
                    onDismiss = { showSiteSettingsDialog = false }
                )
            }
        }

        qrShareUrl?.let { url ->
            QrShareDialog(url = url, onDismiss = { viewModel.dismissQrShare() })
        }

        phishingPrompt?.let { prompt ->
            PhishingWarningDialog(
                prompt = prompt,
                onBackToSafety = { viewModel.dismissPhishingWarning() },
                onProceedAnyway = { viewModel.proceedPastPhishingWarning() }
            )
        }

        sslWarningPrompt?.let { prompt ->
            SslWarningDialog(
                prompt = prompt,
                onResolve = { proceed -> viewModel.resolveSslError(proceed) }
            )
        }

        externalIntentPrompt?.let { prompt ->
            ExternalIntentDialog(
                prompt = prompt,
                onConfirm = {
                    viewModel.dismissExternalIntentPrompt()
                    runCatching { context.startActivity(prompt.intent) }.onFailure {
                        viewModel.showIslandNotice("Приложение не найдено", isWarning = true)
                    }
                },
                onDismiss = { viewModel.dismissExternalIntentPrompt() }
            )
        }

        sitePermissionPrompt?.let { prompt ->
            SitePermissionDialog(
                prompt = prompt,
                onResolve = { allow, remember ->
                    if (!allow) {
                        viewModel.resolveSitePermissionPrompt(false, remember)
                    } else {
                        val androidPerms = when (prompt.permissionType) {
                            SitePermissionType.GEOLOCATION -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                            SitePermissionType.CAMERA -> arrayOf(Manifest.permission.CAMERA)
                            SitePermissionType.MICROPHONE -> arrayOf(Manifest.permission.RECORD_AUDIO)
                            SitePermissionType.CAMERA_AND_MIC -> arrayOf(
                                Manifest.permission.CAMERA,
                                Manifest.permission.RECORD_AUDIO
                            )
                        }
                        val allAlreadyGranted = androidPerms.all {
                            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                        }
                        if (allAlreadyGranted) {
                            viewModel.resolveSitePermissionPrompt(true, remember)
                        } else {
                            siteRuntimePermLauncher.launch(androidPerms)
                        }
                    }
                }
            )
        }

        linkLongPressPrompt?.let { prompt ->
            val clipboard = LocalClipboardManager.current
            val imageUrl = prompt.imageUrl
            val hasDistinctLink = prompt.url.isNotBlank() && prompt.url != imageUrl
            AlertDialog(
                onDismissRequest = { viewModel.dismissLinkLongPressPrompt() },
                title = {
                    Text(if (imageUrl != null && !hasDistinctLink) "Изображение" else "Действие со ссылкой")
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = prompt.url,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (imageUrl != null) {
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    viewModel.downloadHelper.startDownload(
                                        url = imageUrl,
                                        userAgent = "",
                                        contentDisposition = "",
                                        mimeType = "image/*",
                                        refererUrl = currentTab?.url.orEmpty()
                                    )
                                    viewModel.dismissLinkLongPressPrompt()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Сохранить изображение")
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.createNewTab(
                                        isPrivate = currentTab?.isPrivate == true,
                                        url = imageUrl,
                                        switchToTab = true
                                    )
                                    viewModel.dismissLinkLongPressPrompt()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Открыть изображение в новой вкладке")
                            }
                        }
                        if (hasDistinctLink || imageUrl == null) {
                            Button(
                                onClick = {
                                    viewModel.createNewTab(isPrivate = false, url = prompt.url, switchToTab = true)
                                    viewModel.dismissLinkLongPressPrompt()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Открыть в новой вкладке")
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.createNewTab(isPrivate = true, url = prompt.url, switchToTab = true)
                                    viewModel.dismissLinkLongPressPrompt()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Открыть в приватной вкладке")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(prompt.url))
                                viewModel.showIslandNotice("Ссылка скопирована")
                                viewModel.dismissLinkLongPressPrompt()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Копировать адрес")
                        }
                        OutlinedButton(
                            onClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, prompt.url)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Поделиться"))
                                viewModel.dismissLinkLongPressPrompt()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Поделиться")
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { viewModel.dismissLinkLongPressPrompt() }) { Text("Закрыть") }
                }
            )
        }

        savePasswordPrompt?.let { prompt ->
            SavePasswordDialog(
                prompt = prompt,
                onSave = { user, pwd ->
                    viewModel.savePasswordFromPrompt(
                        host = prompt.host,
                        originUrl = prompt.originUrl,
                        username = user,
                        password = pwd
                    )
                },
                onDismiss = { viewModel.dismissSavePasswordPrompt() }
            )
        }

        if (showExitDownloadConfirm) {
            AlertDialog(
                onDismissRequest = { showExitDownloadConfirm = false },
                title = { Text("Идёт загрузка файла") },
                text = {
                    Text("Сейчас выполняется скачивание. Закрытие браузера может прервать активные загрузки.")
                },
                confirmButton = {
                    Button(onClick = {
                        showExitDownloadConfirm = false
                        (context as? Activity)?.finish()
                    }) {
                        Text("Выйти")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showExitDownloadConfirm = false }) {
                        Text("Остаться")
                    }
                }
            )
        }

        if (selectedTextTranslation.isVisible) {
            SelectedTextTranslationDialog(
                state = selectedTextTranslation,
                onSelectSourceLang = { src ->
                    viewModel.translateSelectedText(
                        rawText = selectedTextTranslation.originalText,
                        sourceLangCode = src,
                        targetLangCode = selectedTextTranslation.targetLangCode
                    )
                },
                onSelectTargetLang = { tgt ->
                    viewModel.translateSelectedText(
                        rawText = selectedTextTranslation.originalText,
                        sourceLangCode = selectedTextTranslation.sourceLangCode,
                        targetLangCode = tgt
                    )
                },
                onRetry = {
                    viewModel.translateSelectedText(
                        rawText = selectedTextTranslation.originalText,
                        sourceLangCode = selectedTextTranslation.sourceLangCode,
                        targetLangCode = selectedTextTranslation.targetLangCode
                    )
                },
                onCopiedNotice = { viewModel.showIslandNotice("Перевод скопирован") },
                onDismiss = { viewModel.dismissSelectedTextTranslation() }
            )
        }

        webAppInstallPrompt?.let { prompt ->
            WebAppInstallDialog(
                prompt = prompt,
                onConfirm = { customTitle -> viewModel.confirmWebAppInstall(customTitle) },
                onDismiss = { viewModel.dismissWebAppInstallPrompt() }
            )
        }

        // Branded Splash Screen Overlay
        NexaSplashOverlay(visible = showSplash)
    }
}

@Composable
private fun WebAppInstallDialog(
    prompt: WebAppInstallPrompt,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var titleInput by remember(prompt.metadata.startUrl) { mutableStateOf(prompt.metadata.appName) }
    val previewBitmap = remember(prompt.iconBitmap) { prompt.iconBitmap?.asImageBitmap() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Установить приложение") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = prompt.metadata.themeColor?.let { Color(it) }
                            ?: MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            if (previewBitmap != null) {
                                Image(
                                    bitmap = previewBitmap,
                                    contentDescription = prompt.metadata.appName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(14.dp))
                                )
                            } else {
                                Text(
                                    text = prompt.metadata.appName.firstOrNull()?.uppercaseChar()?.toString() ?: "N",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = prompt.metadata.host,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Откроется как отдельное приложение",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Название на экране") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("webapp_install_title_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(titleInput) },
                enabled = titleInput.isNotBlank(),
                modifier = Modifier.testTag("webapp_install_confirm_btn")
            ) {
                Text("Установить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
private fun SelectedTextTranslationDialog(
    state: SelectedTextTranslationState,
    onSelectSourceLang: (String) -> Unit,
    onSelectTargetLang: (String) -> Unit,
    onRetry: () -> Unit,
    onCopiedNotice: () -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var pickSource by remember { mutableStateOf(false) }
    var pickTarget by remember { mutableStateOf(false) }

    val sourceLabel = remember(state.sourceLangCode, state.detectedSourceLang) {
        if (state.sourceLangCode.equals("auto", ignoreCase = true) && !state.detectedSourceLang.isNullOrBlank()) {
            "Авто (${TranslationLanguage.labelForSource(state.detectedSourceLang)})"
        } else {
            TranslationLanguage.labelForSource(state.sourceLangCode)
        }
    }
    val targetLabel = TranslationLanguage.fromCode(state.targetLangCode).labelRu

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("selected_text_translation_dialog"),
        icon = { Icon(Icons.Rounded.Translate, contentDescription = null) },
        title = { Text("Перевод фрагмента") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { pickSource = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(sourceLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(
                        onClick = {
                            val resolvedSrc = if (state.sourceLangCode == "auto") {
                                state.detectedSourceLang ?: "en"
                            } else {
                                state.sourceLangCode
                            }
                            onSelectSourceLang(state.targetLangCode)
                            onSelectTargetLang(resolvedSrc)
                        }
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = "Поменять языки")
                    }
                    OutlinedButton(
                        onClick = { pickTarget = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(targetLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.originalText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                HorizontalDivider()

                when {
                    state.isTranslating -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.4.dp)
                            Text("Переводим выделенный текст…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    state.errorMessage != null -> {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        OutlinedButton(onClick = onRetry) { Text("Повторить") }
                    }

                    else -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.translatedText,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!state.isTranslating && state.translatedText.isNotBlank()) {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(state.translatedText))
                        onCopiedNotice()
                        onDismiss()
                    }
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Копировать")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )

    if (pickSource) {
        LanguagePickerDialog(
            title = "Исходный язык",
            includeAutoDetect = true,
            selectedCode = state.sourceLangCode,
            onSelectCode = {
                pickSource = false
                onSelectSourceLang(it)
            },
            onDismiss = { pickSource = false }
        )
    }

    if (pickTarget) {
        LanguagePickerDialog(
            title = "Перевести на язык",
            includeAutoDetect = false,
            selectedCode = state.targetLangCode,
            onSelectCode = {
                pickTarget = false
                onSelectTargetLang(it)
            },
            onDismiss = { pickTarget = false }
        )
    }
}

@Composable
private fun SavePasswordDialog(
    prompt: SavePasswordPrompt,
    onSave: (username: String, password: String) -> Unit,
    onDismiss: () -> Unit
) {
    var username by remember(prompt) { mutableStateOf(prompt.username) }
    var password by remember(prompt) { mutableStateOf(prompt.password) }
    var showPwd by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (prompt.isUpdate) "Обновить пароль?" else "Сохранить пароль?")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Сайт: ${prompt.host}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Логин или email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Пароль") },
                    singleLine = true,
                    visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPwd = !showPwd }) {
                            Icon(
                                if (showPwd) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showPwd) "Скрыть" else "Показать"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = password.isNotBlank(),
                onClick = { onSave(username, password) }
            ) {
                Text(if (prompt.isUpdate) "Обновить" else "Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Не сейчас") }
        }
    )
}
