package com.example.manager

import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebView
import java.io.File
import java.io.FileOutputStream

/**
 * Memory-conscious WebView pool for 6GB RAM Android devices:
 * Keeps at most MAX_LIVE_WEBVIEWS attached in memory and saves WebView navigation Bundles
 * when older tabs are evicted, restoring them seamlessly on tab switch.
 */
class WebViewPoolManager(private val context: Context) {
    private val maxLiveWebViews = 3
    private val liveWebViews = LinkedHashMap<String, WebView>(4, 0.75f, true)
    private val savedBundles = HashMap<String, Bundle>()
    private val thumbDir: File = File(context.cacheDir, "tab_thumbs").apply { mkdirs() }

    fun getOrCreateWebView(
        tabId: String,
        hostContext: Context = context,
        factory: (Context) -> WebView
    ): Pair<WebView, Bundle?> {
        val existing = liveWebViews[tabId]
        if (existing != null) {
            (existing.context as? MutableContextWrapper)?.baseContext = hostContext
            return existing to null
        }

        if (liveWebViews.size >= maxLiveWebViews) {
            val eldestKey = liveWebViews.keys.firstOrNull()
            if (eldestKey != null) {
                evictWebView(eldestKey)
            }
        }

        val wrappedContext = MutableContextWrapper(hostContext)
        val webView = factory(wrappedContext)
        liveWebViews[tabId] = webView
        val bundle = savedBundles.remove(tabId)
        return webView to bundle
    }

    fun getLiveWebView(tabId: String): WebView? = liveWebViews[tabId]

    private fun evictWebView(tabId: String) {
        val webView = liveWebViews.remove(tabId) ?: return
        val bundle = Bundle()
        webView.saveState(bundle)
        savedBundles[tabId] = bundle
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.stopLoading()
        webView.destroy()
    }

    fun destroyTab(tabId: String) {
        savedBundles.remove(tabId)
        val webView = liveWebViews.remove(tabId)
        if (webView != null) {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.destroy()
        }
        File(thumbDir, "$tabId.jpg").delete()
    }

    fun destroyAllPrivate(privateTabIds: List<String>) {
        privateTabIds.forEach { destroyTab(it) }
    }

    fun captureThumbnail(tabId: String, webView: WebView): String? {
        if (webView.width <= 0 || webView.height <= 0) return null
        return try {
            val scale = 0.28f
            val targetW = (webView.width * scale).toInt().coerceIn(120, 360)
            val targetH = (webView.height * scale).toInt().coerceIn(160, 520)
            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.scale(targetW.toFloat() / webView.width, targetH.toFloat() / webView.height)
            webView.draw(canvas)
            val outFile = File(thumbDir, "$tabId.jpg")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 72, fos)
            }
            bitmap.recycle()
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun releaseAll() {
        liveWebViews.values.forEach { webView ->
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
        liveWebViews.clear()
        savedBundles.clear()
    }
}
