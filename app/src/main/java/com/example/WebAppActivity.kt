package com.example

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.ExtensionEntity
import com.example.manager.WebAppInstallHelper
import com.example.manager.WebViewPasskeyHelper
import com.example.ui.browser.NexaWebScripts
import com.example.ui.theme.NexaSearchTheme
import com.example.ui.theme.NexaSecureGreen
import com.example.ui.theme.resolveIsDarkTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class WebAppActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialUrl = intent?.getStringExtra(WebAppInstallHelper.EXTRA_WEBAPP_URL)
            ?.takeIf { it.isNotBlank() }
            ?: intent?.dataString
            ?: "about:blank"
        val initialTitle = intent?.getStringExtra(WebAppInstallHelper.EXTRA_WEBAPP_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: runCatching { Uri.parse(initialUrl).host }.getOrNull().orEmpty().ifBlank { "Веб-приложение" }
        val customThemeArgb = if (intent?.hasExtra(WebAppInstallHelper.EXTRA_WEBAPP_THEME_COLOR) == true) {
            intent.getIntExtra(WebAppInstallHelper.EXTRA_WEBAPP_THEME_COLOR, 0)
        } else {
            null
        }

        val app = application as NexaApplication

        setContent {
            val settings by app.settingsManager.settingsFlow.collectAsStateWithLifecycle(
                initialValue = runBlocking { app.settingsManager.settingsFlow.first() }
            )
            val isDark = resolveIsDarkTheme(themeMode = settings.themeMode, isIncognito = false)

            NexaSearchTheme(
                themeMode = settings.themeMode,
                accentPreset = settings.accentPreset,
                dynamicColor = settings.dynamicColor,
                isIncognito = false,
                uiScaleFactor = settings.uiScalePreset.scaleFactor
            ) {
                val barBgColor = if (customThemeArgb != null) Color(customThemeArgb) else MaterialTheme.colorScheme.surface
                val barIsLight = barBgColor.luminance() > 0.5f

                LaunchedEffect(barIsLight) {
                    enableEdgeToEdge(
                        statusBarStyle = if (barIsLight) {
                            SystemBarStyle.light(barBgColor.toArgb(), barBgColor.toArgb())
                        } else {
                            SystemBarStyle.dark(barBgColor.toArgb())
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                        }
                    )
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = barIsLight
                        isAppearanceLightNavigationBars = !isDark
                    }
                }

                WebAppContent(
                    app = app,
                    initialUrl = initialUrl,
                    initialTitle = initialTitle,
                    barBgColor = barBgColor,
                    barFgColor = if (barIsLight) Color(0xFF11131A) else Color(0xFFF4F6FA),
                    adBlockEnabled = settings.adBlockEnabled,
                    trackerProtectionEnabled = settings.trackerProtectionEnabled,
                    pageTextZoom = settings.pageTextZoom,
                    onExitApp = { finish() }
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebAppContent(
    app: NexaApplication,
    initialUrl: String,
    initialTitle: String,
    barBgColor: Color,
    barFgColor: Color,
    adBlockEnabled: Boolean,
    trackerProtectionEnabled: Boolean,
    pageTextZoom: Int,
    onExitApp: () -> Unit
) {
    val context = LocalContext.current
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var currentTitle by remember { mutableStateOf(initialTitle) }
    var progress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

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

    val webView = remember {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            isFocusable = true
            isFocusableInTouchMode = true
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = true
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                textZoom = pageTextZoom
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                setSupportMultipleWindows(true)
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            WebViewPasskeyHelper.enableForBrowser(this)
        }
    }

    LaunchedEffect(pageTextZoom) {
        webView.settings.textZoom = pageTextZoom
    }

    DisposableEffect(webView) {
        webView.setDownloadListener { url, ua, cd, mime, _ ->
            app.downloadHelper.startDownload(
                url = url,
                userAgent = ua,
                contentDisposition = cd,
                mimeType = mime,
                refererUrl = currentUrl
            )
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                if (request == null) return null
                return app.adBlockManager.interceptRequest(
                    pageUrl = currentUrl,
                    request = request,
                    adBlockEnabled = adBlockEnabled,
                    trackerProtectionEnabled = trackerProtectionEnabled,
                    onBlocked = { _, _ -> }
                ) ?: super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url ?: return false
                val scheme = uri.scheme?.lowercase().orEmpty()
                if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "blob" || scheme == "data") {
                    return false
                }
                runCatching {
                    val intent = if (scheme == "intent") {
                        Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                    } else {
                        Intent(Intent.ACTION_VIEW, uri)
                    }
                    context.startActivity(intent)
                }
                return true
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                currentUrl = url
                isLoading = true
                loadError = null
                canGoBack = view.canGoBack()
                view.evaluateJavascript(NexaWebScripts.KEYBOARD_AND_SCROLL_HELPER_JS, null)
            }

            override fun onPageFinished(view: WebView, url: String) {
                currentUrl = url
                isLoading = false
                canGoBack = view.canGoBack()
                if (!view.title.isNullOrBlank()) {
                    currentTitle = view.title.orEmpty()
                }
                CookieManager.getInstance().flush()
                view.evaluateJavascript(NexaWebScripts.KEYBOARD_AND_SCROLL_HELPER_JS, null)
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                runCatching {
                    AlertDialog.Builder(context)
                        .setTitle("Предупреждение безопасности")
                        .setMessage("Сертификат сайта ${Uri.parse(error.url).host ?: ""} не прошёл проверку. Продолжить?")
                        .setPositiveButton("Продолжить") { _, _ -> handler.proceed() }
                        .setNegativeButton("Отмена") { _, _ -> handler.cancel() }
                        .setOnCancelListener { handler.cancel() }
                        .show()
                }.onFailure { handler.cancel() }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    isLoading = false
                    loadError = error.description?.toString().orEmpty().ifBlank { "Не удалось загрузить страницу" }
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress = newProgress
                isLoading = newProgress < 100
            }

            override fun onReceivedTitle(view: WebView, title: String) {
                if (title.isNotBlank()) currentTitle = title
            }

            override fun onShowFileChooser(
                wv: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                pendingFileCallback?.onReceiveValue(null)
                pendingFileCallback = filePathCallback
                val accept = fileChooserParams.acceptTypes?.filter { it.isNotBlank() }?.toTypedArray()
                    ?: arrayOf("*/*")
                if (fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                    multiFileLauncher.launch(accept)
                } else {
                    singleFileLauncher.launch(accept)
                }
                return true
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val href = view?.hitTestResult?.extra
                if (!href.isNullOrBlank() && (href.startsWith("http://") || href.startsWith("https://"))) {
                    view.loadUrl(href)
                    return true
                }
                return false
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                customFullscreenView = view
            }

            override fun onHideCustomView() {
                customFullscreenView = null
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback
            ) {
                callback.invoke(origin, false, false)
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                request.deny()
            }
        }

        if (webView.url == null) {
            webView.loadUrl(initialUrl)
        }

        onDispose {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
    }

    BackHandler {
        when {
            customFullscreenView != null -> customFullscreenView = null
            webView.canGoBack() -> webView.goBack()
            else -> onExitApp()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
        ) {
            // Clean minimal WebApp header bar
            Surface(
                color = barBgColor,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("webapp_header")
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .padding(start = 14.dp, end = 4.dp)
                    ) {
                        val isHttps = currentUrl.startsWith("https://", ignoreCase = true)
                        Icon(
                            imageVector = if (isHttps) Icons.Rounded.Lock else Icons.Rounded.Public,
                            contentDescription = null,
                            tint = if (isHttps && barFgColor.luminance() < 0.5f) NexaSecureGreen else barFgColor.copy(alpha = 0.78f),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = barFgColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { webView.reload() },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Обновить",
                                tint = barFgColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.MoreVert,
                                    contentDescription = "Меню веб-приложения",
                                    tint = barFgColor,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Открыть в NexaSearch") },
                                    leadingIcon = { Icon(Icons.Rounded.OpenInBrowser, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)).apply {
                                            setClass(context, MainActivity::class.java)
                                            setPackage(context.packageName)
                                        }
                                        context.startActivity(browserIntent)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Поделиться") },
                                    leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, currentTitle)
                                            putExtra(Intent.EXTRA_TEXT, currentUrl)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Поделиться"))
                                    }
                                )
                            }
                        }
                    }
                    if (isLoading && progress in 1..99) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = { ctx ->
                        android.widget.FrameLayout(ctx).also { frame ->
                            webView.overScrollMode = View.OVER_SCROLL_NEVER
                            (webView.parent as? ViewGroup)?.removeView(webView)
                            frame.addView(webView)
                        }
                    },
                    update = { frame ->
                        if (webView.parent !== frame) {
                            (webView.parent as? ViewGroup)?.removeView(webView)
                            frame.removeAllViews()
                            frame.addView(webView)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                val err = loadError
                if (err != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp)
                        ) {
                            Text(
                                text = "Нет подключения",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = {
                                loadError = null
                                webView.reload()
                            }) {
                                Text("Повторить")
                            }
                        }
                    }
                }
            }
        }

        customFullscreenView?.let { custom ->
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        (custom.parent as? ViewGroup)?.removeView(custom)
                        addView(custom)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            )
        }
    }
}
