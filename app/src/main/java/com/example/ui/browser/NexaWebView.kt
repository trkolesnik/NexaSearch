package com.example.ui.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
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
import android.widget.EditText
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.example.data.db.ExtensionEntity
import com.example.data.db.SitePermissionEntity
import com.example.data.prefs.BrowserSettings
import com.example.data.prefs.UserAgentPreset
import com.example.data.prefs.WebThemeMode
import com.example.ui.model.BrowserTab
import com.example.ui.theme.resolveIsDarkTheme
import com.example.ui.viewmodel.BrowserViewModel
import kotlin.math.abs
import kotlin.math.roundToInt

private class NexaWebView(context: Context) : WebView(context) {
    var keepMediaPlayingInBackground: Boolean = true
    var onHeightShrunkForIme: (() -> Unit)? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (oldh > 0 && h > 0 && oldh - h > 80) {
            onHeightShrunkForIme?.invoke()
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (keepMediaPlayingInBackground && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }
}

internal class NexaPullToRefreshLayout(
    context: Context,
    private val canPull: () -> Boolean,
    private val onPullFraction: (Float) -> Unit,
    private val onRefreshTriggered: () -> Unit
) : FrameLayout(context) {
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val density = context.resources.displayMetrics.density
    private val triggerThresholdPx = 104f * density
    private val maxPullPx = 148f * density

    private var downX = 0f
    private var downY = 0f
    private var startedAtTop = false
    private var isPulling = false
    private var pullPx = 0f
    private var lastScrollChangedAtMs = 0L

    fun notifyWebScrollChanged() {
        lastScrollChangedAtMs = SystemClock.uptimeMillis()
        if (!canPull() && (isPulling || pullPx > 0f)) {
            startedAtTop = false
            resetPull()
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.pointerCount > 1) {
            startedAtTop = false
            resetPull()
            return false
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                isPulling = false
                pullPx = 0f
                val idleSinceScroll = (SystemClock.uptimeMillis() - lastScrollChangedAtMs) > 340L
                startedAtTop = canPull() && idleSinceScroll
            }
            MotionEvent.ACTION_MOVE -> {
                if (!startedAtTop) return false
                if (!canPull()) {
                    startedAtTop = false
                    return false
                }
                val dy = ev.y - downY
                val dx = abs(ev.x - downX)
                if (dy < -touchSlop) {
                    startedAtTop = false
                    return false
                }
                if (dy > touchSlop * 2.8f && dy > dx * 2.0f) {
                    isPulling = true
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                startedAtTop = false
                if (!isPulling) return false
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!isPulling) return super.onTouchEvent(ev)
        if (ev.pointerCount > 1) {
            startedAtTop = false
            resetPull()
            return true
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (!canPull()) {
                    startedAtTop = false
                    resetPull()
                    return true
                }
                val dy = ev.y - downY
                if (dy <= 0f) {
                    pullPx = 0f
                    onPullFraction(0f)
                } else {
                    pullPx = (dy * 0.40f).coerceIn(0f, maxPullPx)
                    onPullFraction((pullPx / triggerThresholdPx).coerceIn(0f, 1.25f))
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val triggered = startedAtTop && pullPx >= triggerThresholdPx && canPull()
                startedAtTop = false
                resetPull()
                if (triggered) {
                    onRefreshTriggered()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                startedAtTop = false
                resetPull()
                return true
            }
        }
        return super.onTouchEvent(ev)
    }

    private fun resetPull() {
        isPulling = false
        pullPx = 0f
        onPullFraction(0f)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findActivity()
    else -> null
}

private class NexaPasswordJsBridge(
    private val viewModel: BrowserViewModel,
    private val tabIdHolder: Array<String>,
    private val pageUrlHolder: Array<String>,
    private val jsEnabledHolder: BooleanArray,
    private val innerScrollBlockedHolder: BooleanArray
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onLoginFormState(hasPasswordField: Boolean, originUrl: String) {
        if (!jsEnabledHolder[0]) return
        val tabId = tabIdHolder[0]
        mainHandler.post {
            viewModel.onLoginFormDetected(tabId, hasPasswordField)
        }
    }

    @JavascriptInterface
    fun onCredentialsSubmitted(username: String?, password: String?, originUrl: String?) {
        if (!jsEnabledHolder[0]) return
        val pwd = password ?: return
        val url = originUrl ?: return
        val tabId = tabIdHolder[0]
        mainHandler.post {
            viewModel.onCredentialsSubmitted(
                tabId = tabId,
                rawUsername = username.orEmpty(),
                rawPassword = pwd,
                originUrl = url
            )
        }
    }

    @JavascriptInterface
    fun onTouchScrollContainer(blocked: Boolean) {
        innerScrollBlockedHolder[0] = blocked
    }

    @JavascriptInterface
    fun onBlobDownloaded(dataUrl: String?, fileName: String?, mimeType: String?) {
        if (dataUrl.isNullOrBlank()) return
        val referer = pageUrlHolder[0]
        mainHandler.post {
            viewModel.downloadHelper.startDownload(
                url = dataUrl,
                mimeType = mimeType,
                refererUrl = referer,
                fileNameHint = fileName
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun NexaWebViewContainer(
    tab: BrowserTab,
    settings: BrowserSettings,
    sitePermissions: List<SitePermissionEntity>,
    viewModel: BrowserViewModel,
    isImeOpen: Boolean = false,
    onOpenFileChooser: (ValueCallback<Array<Uri>>, Array<String>, Boolean) -> Unit,
    onRequestDownloadWithChoice: (url: String, userAgent: String, contentDisposition: String, mimeType: String) -> Unit,
    onCustomViewChanged: (View?) -> Unit,
    onLinkLongPress: (url: String, imageUrl: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val localContext = LocalContext.current
    val activityContext = remember(localContext) { localContext.findActivity() ?: localContext }
    var containerRef by remember { mutableStateOf<NexaPullToRefreshLayout?>(null) }
    var pullFraction by remember(tab.id) { mutableFloatStateOf(0f) }
    var isPullRefreshing by remember(tab.id) { mutableStateOf(false) }

    LaunchedEffect(tab.isLoading) {
        if (!tab.isLoading) {
            isPullRefreshing = false
        }
    }

    LaunchedEffect(isPullRefreshing) {
        if (isPullRefreshing) {
            kotlinx.coroutines.delay(10_000L)
            isPullRefreshing = false
        }
    }

    val currentHost = remember(tab.url) {
        runCatching { Uri.parse(tab.url).host?.lowercase()?.removePrefix("www.") }.getOrNull().orEmpty()
    }
    val sitePerm = remember(sitePermissions, currentHost) {
        if (currentHost.isBlank()) null
        else sitePermissions.firstOrNull { it.host.lowercase().removePrefix("www.") == currentHost }
    }

    val isAppDarkTheme = resolveIsDarkTheme(themeMode = settings.themeMode, isIncognito = tab.isPrivate)
    val shouldDarkenWeb = when (settings.webThemeMode) {
        WebThemeMode.MATCH_APP -> isAppDarkTheme
        WebThemeMode.DARK -> true
        WebThemeMode.LIGHT -> false
    }

    val effectiveJsEnabled = sitePerm?.javascript ?: settings.enableJavaScript
    val effectiveCookiesAllowed = sitePerm?.cookiesAllowed ?: true
    val effectivePopupsBlocked = sitePerm?.popupsBlocked ?: settings.blockPopups
    val effectiveAutoplay = sitePerm?.autoplayAllowed ?: settings.allowAutoplay
    val effectiveDesktop = sitePerm?.desktopMode ?: (settings.userAgentPreset == UserAgentPreset.DESKTOP)
    val effectiveAdBlock = settings.adBlockEnabled && (sitePerm?.adBlockDisabled != true)
    val effectiveTrackerProtection = settings.trackerProtectionEnabled && (sitePerm?.adBlockDisabled != true)

    // Keep live mutable holders for WebView callbacks so settings changes apply immediately
    val tabIdHolder = remember(tab.id) { arrayOf(tab.id) }
    val pageUrlHolder = remember(tab.id) { arrayOf(tab.url) }
    val adBlockEnabledHolder = remember(tab.id) { booleanArrayOf(effectiveAdBlock) }
    val trackerProtectionHolder = remember(tab.id) { booleanArrayOf(effectiveTrackerProtection) }
    val popupsBlockedHolder = remember(tab.id) { booleanArrayOf(effectivePopupsBlocked) }
    val httpsUpgradeHolder = remember(tab.id) { booleanArrayOf(settings.httpsUpgrade) }
    val askDownloadLocationHolder = remember(tab.id) { booleanArrayOf(settings.askDownloadLocation) }
    val doNotTrackHolder = remember(tab.id) { booleanArrayOf(settings.doNotTrack) }
    val shouldDarkenWebHolder = remember(tab.id) { booleanArrayOf(shouldDarkenWeb) }
    val jsEnabledHolder = remember(tab.id) { booleanArrayOf(effectiveJsEnabled) }
    val bgPlaybackHolder = remember(tab.id) { booleanArrayOf(settings.backgroundMediaPlayback) }
    val innerScrollBlockedHolder = remember(tab.id) { booleanArrayOf(false) }
    val isImeOpenHolder = remember(tab.id) { booleanArrayOf(isImeOpen) }

    tabIdHolder[0] = tab.id
    pageUrlHolder[0] = tab.url
    adBlockEnabledHolder[0] = effectiveAdBlock
    trackerProtectionHolder[0] = effectiveTrackerProtection
    popupsBlockedHolder[0] = effectivePopupsBlocked
    httpsUpgradeHolder[0] = settings.httpsUpgrade
    askDownloadLocationHolder[0] = settings.askDownloadLocation
    doNotTrackHolder[0] = settings.doNotTrack
    shouldDarkenWebHolder[0] = shouldDarkenWeb
    jsEnabledHolder[0] = effectiveJsEnabled
    bgPlaybackHolder[0] = settings.backgroundMediaPlayback
    isImeOpenHolder[0] = isImeOpen

    val webViewAndBundle = remember(tab.id) {
        viewModel.webViewPool.getOrCreateWebView(tab.id, activityContext) { ctx ->
            NexaWebView(ctx).apply {
                keepMediaPlayingInBackground = settings.backgroundMediaPlayback
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                isFocusable = true
                isFocusableInTouchMode = true
                addJavascriptInterface(
                    NexaPasswordJsBridge(
                        viewModel = viewModel,
                        tabIdHolder = tabIdHolder,
                        pageUrlHolder = pageUrlHolder,
                        jsEnabledHolder = jsEnabledHolder,
                        innerScrollBlockedHolder = innerScrollBlockedHolder
                    ),
                    "NexaPassBridge"
                )
            }
        }
    }

    val webView = webViewAndBundle.first
    val restoredBundle = webViewAndBundle.second

    LaunchedEffect(isImeOpen, webView, effectiveJsEnabled) {
        if (isImeOpen && effectiveJsEnabled) {
            kotlinx.coroutines.delay(140L)
            webView.evaluateJavascript(NexaWebScripts.ENSURE_FOCUSED_INPUT_VISIBLE_JS, null)
            kotlinx.coroutines.delay(240L)
            webView.evaluateJavascript(NexaWebScripts.ENSURE_FOCUSED_INPUT_VISIBLE_JS, null)
        }
    }

    LaunchedEffect(
        webView,
        effectiveJsEnabled,
        effectiveCookiesAllowed,
        effectivePopupsBlocked,
        effectiveAutoplay,
        effectiveDesktop,
        settings.acceptThirdPartyCookies,
        settings.userAgentPreset,
        settings.customUserAgent,
        settings.pageTextZoom,
        settings.backgroundMediaPlayback,
        shouldDarkenWeb,
        tab.isPrivate
    ) {
        if (webView is NexaWebView) {
            webView.keepMediaPlayingInBackground = settings.backgroundMediaPlayback
            webView.onHeightShrunkForIme = {
                webView.postDelayed({
                    if (jsEnabledHolder[0]) {
                        webView.evaluateJavascript(NexaWebScripts.ENSURE_FOCUSED_INPUT_VISIBLE_JS, null)
                    }
                }, 60L)
                webView.postDelayed({
                    if (jsEnabledHolder[0]) {
                        webView.evaluateJavascript(NexaWebScripts.ENSURE_FOCUSED_INPUT_VISIBLE_JS, null)
                    }
                }, 260L)
            }
        }
        webView.setBackgroundColor(if (shouldDarkenWeb) 0xFF0B0D18.toInt() else 0xFFF5F7FB.toInt())
        webView.settings.apply {
            javaScriptEnabled = effectiveJsEnabled
            domStorageEnabled = true
            @Suppress("DEPRECATION")
            databaseEnabled = !tab.isPrivate
            loadsImagesAutomatically = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = !effectiveAutoplay
            allowFileAccess = true
            allowContentAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            textZoom = settings.pageTextZoom
            javaScriptCanOpenWindowsAutomatically = !effectivePopupsBlocked
            setSupportMultipleWindows(true)
            userAgentString = when {
                effectiveDesktop -> UserAgentPreset.DESKTOP.uaString
                settings.userAgentPreset == UserAgentPreset.IOS_SAFARI -> UserAgentPreset.IOS_SAFARI.uaString
                settings.userAgentPreset == UserAgentPreset.CUSTOM ->
                    settings.customUserAgent.ifBlank { WebSettings.getDefaultUserAgent(webView.context) }
                else -> WebSettings.getDefaultUserAgent(webView.context)
            }
        }
        applyWebDarkening(webView.settings, shouldDarkenWeb)
        if (effectiveJsEnabled && !webView.url.isNullOrBlank()) {
            val allowCssFallback = supportsWebDarkening().not()
            webView.evaluateJavascript(
                NexaWebScripts.buildColorSchemeSyncJs(shouldDarkenWeb, allowCssFallback),
                null
            )
            webView.evaluateJavascript(
                NexaWebScripts.buildBackgroundPlaybackJs(settings.backgroundMediaPlayback),
                null
            )
        }
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(effectiveCookiesAllowed)
        cm.setAcceptThirdPartyCookies(
            webView,
            effectiveCookiesAllowed && settings.acceptThirdPartyCookies && !tab.isPrivate
        )
    }

    DisposableEffect(tab.id, webView) {
        webView.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            containerRef?.notifyWebScrollChanged()
            viewModel.onScrollYChanged(tab.id, scrollY)
            val delta = scrollY - oldScrollY
            if (delta > 18 && scrollY > 120) {
                viewModel.onScrollDirectionChanged(true)
            } else if (delta < -14 || scrollY < 40) {
                viewModel.onScrollDirectionChanged(false)
            }
        }

        webView.setOnLongClickListener { v ->
            val targetWebView = v as? WebView ?: return@setOnLongClickListener false
            val hit = targetWebView.hitTestResult
            val extra = hit.extra
            when (hit.type) {
                WebView.HitTestResult.IMAGE_TYPE -> {
                    if (!extra.isNullOrBlank() && isHttpUrl(extra)) {
                        onLinkLongPress(extra, extra)
                        true
                    } else false
                }
                WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                    val imgUrl = extra?.takeIf { isHttpUrl(it) }
                    val msg = Handler(Looper.getMainLooper()) { m ->
                        val href = m.data.getString("url").orEmpty()
                        val src = m.data.getString("src").orEmpty().ifBlank { imgUrl.orEmpty() }
                        if (isHttpUrl(href) || isHttpUrl(src)) {
                            onLinkLongPress(href.ifBlank { src }, src.takeIf { isHttpUrl(it) })
                        }
                        true
                    }.obtainMessage()
                    targetWebView.requestFocusNodeHref(msg)
                    true
                }
                WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
                    if (!extra.isNullOrBlank() && isHttpUrl(extra)) {
                        onLinkLongPress(extra, null)
                        true
                    } else false
                }
                else -> false
            }
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (url.startsWith("blob:", ignoreCase = true)) {
                val hintName = com.example.manager.DownloadManagerHelper.extractFileNameFromContentDisposition(contentDisposition)
                    .orEmpty()
                webView.evaluateJavascript(
                    NexaWebScripts.buildBlobDownloadJs(url, hintName, mimeType.orEmpty()),
                    null
                )
                return@setDownloadListener
            }
            if (askDownloadLocationHolder[0]) {
                onRequestDownloadWithChoice(url, userAgent, contentDisposition, mimeType)
            } else {
                viewModel.downloadHelper.startDownload(
                    url = url,
                    userAgent = userAgent,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType,
                    refererUrl = pageUrlHolder[0]
                )
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                if (request == null) return null
                val blockedResp = viewModel.adBlockManager.interceptRequest(
                    pageUrl = pageUrlHolder[0],
                    request = request,
                    adBlockEnabled = adBlockEnabledHolder[0],
                    trackerProtectionEnabled = trackerProtectionHolder[0],
                    onBlocked = { _, _ -> viewModel.onAdOrTrackerBlocked(tab.id) }
                )
                return blockedResp ?: super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url ?: return false
                val urlStr = uri.toString()
                val scheme = uri.scheme?.lowercase() ?: ""
                if (scheme == "http" || scheme == "https" || scheme == "file" || scheme == "about" || scheme == "blob" || scheme == "data") {
                    if (httpsUpgradeHolder[0] && scheme == "http" &&
                        request.isForMainFrame &&
                        uri.host !in listOf("localhost", "127.0.0.1") &&
                        uri.host?.startsWith("192.168.") != true
                    ) {
                        val headers = if (doNotTrackHolder[0]) mapOf("DNT" to "1") else emptyMap()
                        view.loadUrl(urlStr.replaceFirst("http://", "https://"), headers)
                        return true
                    }
                    return false
                }
                if (scheme == "intent") {
                    runCatching {
                        val intent = Intent.parseUri(urlStr, Intent.URI_INTENT_SCHEME)
                        viewModel.onExternalAppIntent(urlStr, intent)
                    }
                    return true
                }
                val externalIntent = Intent(Intent.ACTION_VIEW, uri)
                viewModel.onExternalAppIntent(urlStr, externalIntent)
                return true
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                pageUrlHolder[0] = url
                innerScrollBlockedHolder[0] = false
                viewModel.onWebPageStarted(tab.id, url)
                if (jsEnabledHolder[0] && isHttpUrl(url)) {
                    val allowCssFallback = supportsWebDarkening().not()
                    view.evaluateJavascript(
                        NexaWebScripts.buildColorSchemeSyncJs(shouldDarkenWebHolder[0], allowCssFallback),
                        null
                    )
                    view.evaluateJavascript(
                        NexaWebScripts.buildBackgroundPlaybackJs(bgPlaybackHolder[0]),
                        null
                    )
                    view.evaluateJavascript(NexaWebScripts.KEYBOARD_AND_SCROLL_HELPER_JS, null)
                    viewModel.injectExtensionsForPage(tab.id, url, ExtensionEntity.RUN_AT_START, view)
                }
            }

            override fun onPageCommitVisible(view: WebView, url: String) {
                super.onPageCommitVisible(view, url)
                if (jsEnabledHolder[0] && isHttpUrl(url)) {
                    val allowCssFallback = supportsWebDarkening().not()
                    view.evaluateJavascript(
                        NexaWebScripts.buildColorSchemeSyncJs(shouldDarkenWebHolder[0], allowCssFallback),
                        null
                    )
                    view.evaluateJavascript(NexaWebScripts.KEYBOARD_AND_SCROLL_HELPER_JS, null)
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                CookieManager.getInstance().flush()
                view.settings.cacheMode = WebSettings.LOAD_DEFAULT
                isPullRefreshing = false
                if (jsEnabledHolder[0] && isHttpUrl(url)) {
                    val allowCssFallback = supportsWebDarkening().not()
                    view.evaluateJavascript(
                        NexaWebScripts.buildColorSchemeSyncJs(shouldDarkenWebHolder[0], allowCssFallback),
                        null
                    )
                    view.evaluateJavascript(
                        NexaWebScripts.buildBackgroundPlaybackJs(bgPlaybackHolder[0]),
                        null
                    )
                    view.evaluateJavascript(NexaWebScripts.PASSWORD_OBSERVER_JS, null)
                    view.evaluateJavascript(NexaWebScripts.KEYBOARD_AND_SCROLL_HELPER_JS, null)
                    viewModel.injectExtensionsForPage(tab.id, url, ExtensionEntity.RUN_AT_END, view)
                }
                viewModel.onWebPageFinished(tab.id, url, view.title, view)
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                isPullRefreshing = false
                viewModel.onSslError(error.url ?: view.url.orEmpty(), error, handler)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    view.settings.cacheMode = WebSettings.LOAD_DEFAULT
                    isPullRefreshing = false
                    viewModel.onWebPageError(tab.id, error.description?.toString().orEmpty())
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                viewModel.onWebProgressChanged(tab.id, newProgress)
            }

            override fun onReceivedTitle(view: WebView, title: String) {
                viewModel.onWebTitleReceived(tab.id, title)
            }

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                val acceptTypes = fileChooserParams.acceptTypes ?: emptyArray()
                val allowMultiple = fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                onOpenFileChooser(filePathCallback, acceptTypes, allowMultiple)
                return true
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val host = request.origin?.host ?: ""
                viewModel.onPermissionRequest(host, request)
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback
            ) {
                viewModel.onGeolocationRequest(origin, callback)
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                if (popupsBlockedHolder[0] && !isUserGesture) return false
                val href = view?.hitTestResult?.extra
                if (!href.isNullOrBlank() && isHttpUrl(href)) {
                    viewModel.createNewTab(isPrivate = tab.isPrivate, url = href, switchToTab = true)
                    return true
                }
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val tempWebView = WebView(activityContext)
                tempWebView.webViewClient = object : WebViewClient() {
                    private var handled = false
                    private fun openTargetUrl(targetUrl: String?) {
                        if (handled) return
                        handled = true
                        if (!targetUrl.isNullOrBlank() && targetUrl != "about:blank") {
                            viewModel.createNewTab(
                                isPrivate = tab.isPrivate,
                                url = targetUrl,
                                switchToTab = true
                            )
                        }
                        tempWebView.stopLoading()
                        tempWebView.destroy()
                    }

                    override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                        openTargetUrl(request.url?.toString())
                        return true
                    }

                    override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) {
                        openTargetUrl(url)
                    }
                }
                transport.webView = tempWebView
                resultMsg.sendToTarget()
                return true
            }

            override fun onJsAlert(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                val hostTitle = runCatching { Uri.parse(url).host }.getOrNull().orEmpty().ifBlank { "Сайт" }
                runCatching {
                    AlertDialog.Builder(activityContext)
                        .setTitle(hostTitle)
                        .setMessage(message.orEmpty())
                        .setPositiveButton("ОК") { _, _ -> result?.confirm() }
                        .setOnCancelListener { result?.cancel() }
                        .show()
                }.onFailure { result?.confirm() }
                return true
            }

            override fun onJsConfirm(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                val hostTitle = runCatching { Uri.parse(url).host }.getOrNull().orEmpty().ifBlank { "Подтверждение" }
                runCatching {
                    AlertDialog.Builder(activityContext)
                        .setTitle(hostTitle)
                        .setMessage(message.orEmpty())
                        .setPositiveButton("ОК") { _, _ -> result?.confirm() }
                        .setNegativeButton("Отмена") { _, _ -> result?.cancel() }
                        .setOnCancelListener { result?.cancel() }
                        .show()
                }.onFailure { result?.cancel() }
                return true
            }

            override fun onJsPrompt(
                view: WebView?,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult?
            ): Boolean {
                val hostTitle = runCatching { Uri.parse(url).host }.getOrNull().orEmpty().ifBlank { "Ввод" }
                val input = EditText(activityContext).apply {
                    setText(defaultValue.orEmpty())
                }
                runCatching {
                    AlertDialog.Builder(activityContext)
                        .setTitle(hostTitle)
                        .setMessage(message.orEmpty())
                        .setView(input)
                        .setPositiveButton("ОК") { _, _ -> result?.confirm(input.text?.toString().orEmpty()) }
                        .setNegativeButton("Отмена") { _, _ -> result?.cancel() }
                        .setOnCancelListener { result?.cancel() }
                        .show()
                }.onFailure { result?.cancel() }
                return true
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                onCustomViewChanged(view)
            }

            override fun onHideCustomView() {
                onCustomViewChanged(null)
            }
        }

        if (restoredBundle != null) {
            webView.restoreState(restoredBundle)
        } else if (tab.url.isNotBlank() && webView.url == null) {
            val headers = if (settings.doNotTrack) mapOf("DNT" to "1") else emptyMap()
            webView.loadUrl(tab.url, headers)
        }

        onDispose {
            (webView.parent as? ViewGroup)?.removeView(webView)
            containerRef?.removeAllViews()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                NexaPullToRefreshLayout(
                    context = ctx,
                    canPull = {
                        !isImeOpenHolder[0] &&
                            !innerScrollBlockedHolder[0] &&
                            webView.scrollY <= 0 &&
                            !webView.canScrollVertically(-1) &&
                            !tab.isHomePage &&
                            !tab.isLoading
                    },
                    onPullFraction = { frac -> pullFraction = frac },
                    onRefreshTriggered = {
                        isPullRefreshing = true
                        webView.settings.cacheMode = WebSettings.LOAD_NO_CACHE
                        webView.reload()
                    }
                ).also { frame ->
                    containerRef = frame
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

        val showIndicator = pullFraction > 0.08f || isPullRefreshing
        AnimatedVisibility(
            visible = showIndicator,
            enter = fadeIn() + scaleIn(initialScale = 0.75f),
            exit = fadeOut() + scaleOut(targetScale = 0.75f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset {
                    val offsetPx = if (isPullRefreshing) 44 else (pullFraction.coerceIn(0f, 1.25f) * 86f).roundToInt()
                    IntOffset(0, offsetPx)
                }
                .padding(top = 6.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("webview_pull_refresh_indicator")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    if (isPullRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.6.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        CircularProgressIndicator(
                            progress = { pullFraction.coerceIn(0f, 1f) },
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.6.dp,
                            color = if (pullFraction >= 1f) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun supportsWebDarkening(): Boolean =
    WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING) ||
        WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)

@Suppress("DEPRECATION")
private fun applyWebDarkening(webSettings: WebSettings, enableDark: Boolean) {
    if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
        WebSettingsCompat.setAlgorithmicDarkeningAllowed(webSettings, enableDark)
    } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
        WebSettingsCompat.setForceDark(
            webSettings,
            if (enableDark) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
        )
    }
}

private fun isHttpUrl(url: String): Boolean =
    url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
