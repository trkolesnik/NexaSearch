package com.example.manager

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.WebAppActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.math.min

data class WebAppInstallMetadata(
    val startUrl: String,
    val appName: String,
    val host: String,
    val themeColor: Int? = null,
    val iconUrl: String? = null,
    val manifestUrl: String? = null
)

data class WebAppInstallPrompt(
    val metadata: WebAppInstallMetadata,
    val iconBitmap: Bitmap? = null
)

object WebAppInstallHelper {
    const val ACTION_LAUNCH_WEBAPP = "com.nexasearch.browser.ACTION_LAUNCH_WEBAPP"
    const val EXTRA_WEBAPP_URL = "extra_webapp_url"
    const val EXTRA_WEBAPP_TITLE = "extra_webapp_title"
    const val EXTRA_WEBAPP_THEME_COLOR = "extra_webapp_theme_color"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun resolveInstallPrompt(
        pageUrl: String,
        fallbackTitle: String,
        rawJsMeta: String?
    ): WebAppInstallPrompt = withContext(Dispatchers.IO) {
        var meta = parseExtractedWebAppMeta(
            pageUrl = pageUrl,
            fallbackTitle = fallbackTitle,
            rawJsResult = rawJsMeta
        )

        val manifestUrl = meta.manifestUrl
        if (!manifestUrl.isNullOrBlank()) {
            val manifestBody = fetchText(manifestUrl)
            if (!manifestBody.isNullOrBlank()) {
                meta = parseManifestJson(manifestBody, manifestUrl, meta)
            }
        }

        val candidateIcons = buildList {
            meta.iconUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            val schemeHost = runCatching {
                val u = Uri.parse(meta.startUrl)
                if (!u.scheme.isNullOrBlank() && !u.authority.isNullOrBlank()) {
                    "${u.scheme}://${u.authority}"
                } else null
            }.getOrNull()
            if (schemeHost != null) {
                add("$schemeHost/apple-touch-icon.png")
                add("$schemeHost/favicon.ico")
            }
        }.distinct()

        var downloadedIcon: Bitmap? = null
        for (iconCandidate in candidateIcons) {
            downloadedIcon = fetchBitmap(iconCandidate)
            if (downloadedIcon != null) break
        }

        WebAppInstallPrompt(
            metadata = meta,
            iconBitmap = downloadedIcon
        )
    }

    fun parseExtractedWebAppMeta(
        pageUrl: String,
        fallbackTitle: String,
        rawJsResult: String?
    ): WebAppInstallMetadata {
        val host = runCatching { Uri.parse(pageUrl).host?.removePrefix("www.") }.getOrNull()
            .orEmpty()
            .ifBlank { "Веб-приложение" }
        val cleanFallbackName = fallbackTitle
            .trim()
            .ifBlank { host }
            .take(40)

        val jsonObj = decodeJsJsonObject(rawJsResult) ?: return WebAppInstallMetadata(
            startUrl = pageUrl,
            appName = cleanFallbackName,
            host = host
        )

        val appName = listOf(
            jsonObj.optString("siteName"),
            jsonObj.optString("title"),
            cleanFallbackName
        ).firstOrNull { it.isNotBlank() }?.trim()?.take(40) ?: cleanFallbackName

        val manifestRaw = jsonObj.optString("manifestUrl").takeIf { it.isNotBlank() }
        val manifestResolved = manifestRaw?.let { resolveRelativeUrl(pageUrl, it) }
        val iconRaw = jsonObj.optString("iconUrl").takeIf { it.isNotBlank() }
        val iconResolved = iconRaw?.let { resolveRelativeUrl(pageUrl, it) }
        val themeColor = parseCssColor(jsonObj.optString("themeColor"))

        return WebAppInstallMetadata(
            startUrl = pageUrl,
            appName = appName,
            host = host,
            themeColor = themeColor,
            iconUrl = iconResolved,
            manifestUrl = manifestResolved
        )
    }

    fun parseManifestJson(
        manifestJson: String,
        manifestUrl: String,
        currentMeta: WebAppInstallMetadata
    ): WebAppInstallMetadata {
        return runCatching {
            val obj = JSONObject(manifestJson)
            val shortName = obj.optString("short_name").trim()
            val fullName = obj.optString("name").trim()
            val resolvedName = when {
                shortName.isNotBlank() -> shortName
                fullName.isNotBlank() -> fullName
                else -> currentMeta.appName
            }.take(40)

            val rawStartUrl = obj.optString("start_url").trim()
            val resolvedStartUrl = if (rawStartUrl.isNotBlank()) {
                resolveRelativeUrl(manifestUrl, rawStartUrl) ?: currentMeta.startUrl
            } else {
                currentMeta.startUrl
            }

            val resolvedThemeColor = parseCssColor(obj.optString("theme_color"))
                ?: parseCssColor(obj.optString("background_color"))
                ?: currentMeta.themeColor

            var bestIconUrl: String? = null
            var bestScore = -1
            val iconsArr = obj.optJSONArray("icons")
            if (iconsArr != null) {
                for (i in 0 until iconsArr.length()) {
                    val iconObj = iconsArr.optJSONObject(i) ?: continue
                    val src = iconObj.optString("src").trim()
                    if (src.isBlank()) continue
                    val type = iconObj.optString("type").lowercase()
                    if (type.contains("svg") || src.endsWith(".svg", ignoreCase = true)) continue
                    val sizes = iconObj.optString("sizes")
                    val maxDim = sizes.split(' ', 'x', 'X')
                        .mapNotNull { it.trim().toIntOrNull() }
                        .maxOrNull() ?: 64
                    val purposeBonus = if (iconObj.optString("purpose").contains("maskable", true)) 32 else 0
                    val score = maxDim + purposeBonus
                    if (score > bestScore) {
                        val absIcon = resolveRelativeUrl(manifestUrl, src)
                        if (absIcon != null) {
                            bestScore = score
                            bestIconUrl = absIcon
                        }
                    }
                }
            }

            currentMeta.copy(
                startUrl = resolvedStartUrl,
                appName = resolvedName,
                themeColor = resolvedThemeColor,
                iconUrl = bestIconUrl ?: currentMeta.iconUrl
            )
        }.getOrDefault(currentMeta)
    }

    fun parseCssColor(raw: String?): Int? {
        val text = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (text.startsWith("#")) {
            val hex = text.substring(1)
            val expanded = when (hex.length) {
                3 -> hex.map { "$it$it" }.joinToString("")
                4 -> hex.map { "$it$it" }.joinToString("")
                6, 8 -> hex
                else -> return null
            }
            return runCatching { Color.parseColor("#$expanded") }.getOrNull()
        }
        val rgbMatch = Regex("rgba?\\(\\s*(\\d+)\\s*,\\s*(\\d+)\\s*,\\s*(\\d+)", RegexOption.IGNORE_CASE)
            .find(text)
        if (rgbMatch != null) {
            val r = rgbMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 255) ?: return null
            val g = rgbMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 255) ?: return null
            val b = rgbMatch.groupValues[3].toIntOrNull()?.coerceIn(0, 255) ?: return null
            return Color.rgb(r, g, b)
        }
        return null
    }

    fun buildLaunchIntent(
        context: Context,
        startUrl: String,
        title: String,
        themeColor: Int?
    ): Intent {
        return Intent(ACTION_LAUNCH_WEBAPP, Uri.parse(startUrl)).apply {
            setClass(context, WebAppActivity::class.java)
            setPackage(context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            putExtra(EXTRA_WEBAPP_URL, startUrl)
            putExtra(EXTRA_WEBAPP_TITLE, title)
            if (themeColor != null) {
                putExtra(EXTRA_WEBAPP_THEME_COLOR, themeColor)
            }
        }
    }

    fun requestPinWebAppShortcut(
        context: Context,
        metadata: WebAppInstallMetadata,
        customTitle: String,
        iconBitmap: Bitmap?
    ): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val finalTitle = customTitle.trim().ifBlank { metadata.appName }.ifBlank { metadata.host }
        val intent = buildLaunchIntent(
            context = context,
            startUrl = metadata.startUrl,
            title = finalTitle,
            themeColor = metadata.themeColor
        )
        val adaptiveBitmap = buildAdaptiveShortcutBitmap(
            iconBitmap = iconBitmap,
            appName = finalTitle,
            accentColor = metadata.themeColor ?: 0xFF4F46E5.toInt()
        )
        val shortcut = ShortcutInfoCompat.Builder(context, "nexa_webapp_${metadata.startUrl.hashCode()}")
            .setShortLabel(finalTitle.take(24))
            .setLongLabel(finalTitle.take(48))
            .setIcon(IconCompat.createWithAdaptiveBitmap(adaptiveBitmap))
            .setIntent(intent)
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }

    fun buildAdaptiveShortcutBitmap(
        iconBitmap: Bitmap?,
        appName: String,
        accentColor: Int
    ): Bitmap {
        val size = 192
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        if (iconBitmap != null && !iconBitmap.isRecycled) {
            canvas.drawColor(Color.WHITE)
            val safeSize = 112
            val left = (size - safeSize) / 2
            val top = (size - safeSize) / 2
            val scale = min(
                safeSize.toFloat() / iconBitmap.width.coerceAtLeast(1),
                safeSize.toFloat() / iconBitmap.height.coerceAtLeast(1)
            )
            val drawW = (iconBitmap.width * scale).toInt().coerceAtLeast(1)
            val drawH = (iconBitmap.height * scale).toInt().coerceAtLeast(1)
            val dst = Rect(
                left + (safeSize - drawW) / 2,
                top + (safeSize - drawH) / 2,
                left + (safeSize + drawW) / 2,
                top + (safeSize + drawH) / 2
            )
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(iconBitmap, null, dst, paint)
        } else {
            canvas.drawColor(accentColor)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(38, 255, 255, 255)
            }
            canvas.drawRoundRect(RectF(42f, 42f, 150f, 150f), 28f, 28f, bgPaint)

            val initial = appName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "N"
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isLightColor(accentColor)) Color.parseColor("#11131A") else Color.WHITE
                textSize = 66f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val fm = textPaint.fontMetrics
            val baseline = size / 2f - (fm.ascent + fm.descent) / 2f
            canvas.drawText(initial, size / 2f, baseline, textPaint)
        }
        return out
    }

    private fun isLightColor(color: Int): Boolean {
        val r = Color.red(color) / 255.0
        val g = Color.green(color) / 255.0
        val b = Color.blue(color) / 255.0
        return (0.2126 * r + 0.7152 * g + 0.0722 * b) > 0.58
    }

    private fun decodeJsJsonObject(raw: String?): JSONObject? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank() || trimmed == "null") return null
        return runCatching {
            if (trimmed.startsWith("\"")) {
                val unwrapped = JSONObject("{\"v\":$trimmed}").optString("v")
                JSONObject(unwrapped)
            } else {
                JSONObject(trimmed)
            }
        }.getOrNull()
    }

    private fun resolveRelativeUrl(baseUrl: String, relative: String): String? {
        return runCatching {
            URI(baseUrl).resolve(relative.trim()).toString()
        }.getOrNull()?.takeIf {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }
    }

    private fun fetchText(url: String): String? {
        return runCatching {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()?.take(256_000)
            }
        }.getOrNull()
    }

    private fun fetchBitmap(url: String): Bitmap? {
        return runCatching {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                if (bytes.isEmpty() || bytes.size > 2_000_000) return null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        }.getOrNull()
    }
}
