package com.example.manager

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Patterns
import androidx.camera.core.ImageProxy
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

enum class QrContentType(val labelRu: String) {
    URL("Веб-ссылка"),
    WIFI("Wi-Fi сеть"),
    CONTACT("Контакт"),
    PLAIN_TEXT("Текст"),
    UNKNOWN_SCHEME("Неизвестная схема")
}

data class QrParsedContent(
    val raw: String,
    val type: QrContentType,
    val title: String,
    val displayPreview: String,
    val openUrl: String? = null,
    val wifiSsid: String? = null,
    val wifiSecurity: String? = null,
    val wifiPasswordMasked: Boolean = false,
    val isUnknownSchemeWarning: Boolean = false
)

object QrDecoderHelper {
    private val hints = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "UTF-8"
    )

    fun parseQrContent(rawText: String): QrParsedContent {
        val raw = rawText.trim()
        val lower = raw.lowercase()

        // 1. Wi-Fi QR: WIFI:T:WPA;S:MyNetwork;P:Secret;;
        if (lower.startsWith("wifi:")) {
            val ssid = extractWifiField(raw, "S") ?: "Неизвестная сеть"
            val security = extractWifiField(raw, "T")?.ifBlank { "Открытая" } ?: "WPA/WPA2"
            val hasPassword = !extractWifiField(raw, "P").isNullOrBlank()
            val preview = buildString {
                append("Сеть: ").append(ssid)
                append(" • Защита: ").append(security)
                if (hasPassword) append(" • Пароль скрыт")
            }
            return QrParsedContent(
                raw = raw,
                type = QrContentType.WIFI,
                title = ssid,
                displayPreview = preview,
                wifiSsid = ssid,
                wifiSecurity = security,
                wifiPasswordMasked = hasPassword
            )
        }

        // 2. Contact QR: vCard or MECARD
        if (lower.startsWith("begin:vcard") || lower.startsWith("mecard:")) {
            val name = extractContactField(raw, listOf("FN:", "N:")) ?: "Контакт"
            val phone = extractContactField(raw, listOf("TEL:", "TEL;"))
            val email = extractContactField(raw, listOf("EMAIL:", "EMAIL;"))
            val preview = listOfNotNull(
                name.takeIf { it.isNotBlank() },
                phone?.let { "Тел: $it" },
                email?.let { "Email: $it" }
            ).joinToString(" • ").ifBlank { raw.take(140) }
            return QrParsedContent(
                raw = raw,
                type = QrContentType.CONTACT,
                title = name,
                displayPreview = preview
            )
        }

        // 3. Explicit HTTP / HTTPS URL
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            val parsedUri = runCatching { Uri.parse(raw) }.getOrNull()
            val host = parsedUri?.host?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: raw
            val path = parsedUri?.encodedPath?.takeIf { it.isNotBlank() && it != "/" }.orEmpty()
            val compactUrl = if ((host + path).length > 52) {
                "$host${path.take(28)}…"
            } else {
                "$host$path"
            }
            return QrParsedContent(
                raw = raw,
                type = QrContentType.URL,
                title = host,
                displayPreview = compactUrl,
                openUrl = raw
            )
        }

        // 4. Bare domain without scheme (e.g. habr.com/ru)
        if (!raw.contains(' ') && !raw.contains("://") && !raw.contains(':')) {
            val hostCandidate = raw.substringBefore('/').substringBefore('?')
            if (hostCandidate.contains('.') &&
                hostCandidate.substringAfterLast('.').length >= 2 &&
                Patterns.WEB_URL.matcher("https://$raw").matches()
            ) {
                val cleanHost = hostCandidate.removePrefix("www.")
                return QrParsedContent(
                    raw = raw,
                    type = QrContentType.URL,
                    title = cleanHost,
                    displayPreview = if (raw.length > 52) raw.take(49) + "…" else raw,
                    openUrl = "https://$raw"
                )
            }
        }

        // 5. Unknown / non-web custom schemes (intent://, tel:, mailto:, geo:, etc.) -> safe display only
        val schemeMatch = Regex("^([a-zA-Z][a-zA-Z0-9+.-]{1,24}):").find(raw)
        if (schemeMatch != null && !raw.contains(' ')) {
            val schemeName = schemeMatch.groupValues[1].lowercase()
            return QrParsedContent(
                raw = raw,
                type = QrContentType.UNKNOWN_SCHEME,
                title = "Схема $schemeName:",
                displayPreview = "Небезопасный автозапуск заблокирован. Содержимое: ${raw.take(120)}",
                isUnknownSchemeWarning = true
            )
        }

        // 6. Plain text (no "Open" action)
        return QrParsedContent(
            raw = raw,
            type = QrContentType.PLAIN_TEXT,
            title = "Текстовая заметка",
            displayPreview = raw
        )
    }

    private fun extractWifiField(raw: String, key: String): String? {
        val match = Regex("(?:^|[;:])$key:([^;]*)", RegexOption.IGNORE_CASE).find(raw) ?: return null
        return match.groupValues[1].replace("\\;", ";").replace("\\:", ":").trim()
    }

    private fun extractContactField(raw: String, prefixes: List<String>): String? {
        raw.lines().forEach { line ->
            val trimmed = line.trim()
            for (prefix in prefixes) {
                if (trimmed.startsWith(prefix, ignoreCase = true)) {
                    val value = trimmed.substringAfter(':').trim()
                    if (value.isNotBlank()) return value.replace(";", " ").trim()
                }
            }
        }
        // Fallback for MECARD single-line format: MECARD:N:Ivan;TEL:123;;
        if (raw.startsWith("MECARD:", ignoreCase = true)) {
            val token = prefixes.first().removeSuffix(":")
            val match = Regex("(?:^|[;:])$token:([^;]+)", RegexOption.IGNORE_CASE).find(raw)
            if (match != null) return match.groupValues[1].trim()
        }
        return null
    }

    fun decodeFromImageProxy(image: ImageProxy): List<String> {
        return try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val rowStride = plane.rowStride
            val width = image.width
            val height = image.height
            val data = ByteArray(width * height)
            if (rowStride == width) {
                buffer.get(data)
            } else {
                val rowBuffer = ByteArray(rowStride)
                for (row in 0 until height) {
                    val bytesToRead = minOf(rowStride, buffer.remaining())
                    buffer.get(rowBuffer, 0, bytesToRead)
                    System.arraycopy(rowBuffer, 0, data, row * width, width)
                }
            }
            val source = PlanarYUVLuminanceSource(
                data,
                width,
                height,
                0,
                0,
                width,
                height,
                false
            )
            decodeMultipleFromLuminanceSource(source)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun decodeFromGalleryUri(context: Context, uri: Uri): List<String> = withContext(Dispatchers.IO) {
        val bitmap = loadScaledBitmap(context, uri) ?: return@withContext emptyList()
        try {
            decodeMultipleFromBitmap(bitmap)
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    fun decodeMultipleFromBitmap(bitmap: Bitmap): List<String> {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        val direct = decodeMultipleFromLuminanceSource(source)
        if (direct.isNotEmpty()) return direct

        return if (source.isCropSupported) {
            decodeMultipleFromLuminanceSource(source.invert())
        } else {
            emptyList()
        }
    }

    private fun decodeMultipleFromLuminanceSource(source: LuminanceSource): List<String> {
        val binary = BinaryBitmap(HybridBinarizer(source))
        val multiReader = QRCodeMultiReader()
        val multiResults = runCatching {
            multiReader.decodeMultiple(binary, hints)
                ?.mapNotNull { it.text?.takeIf { t -> t.isNotBlank() } }
                ?.distinct()
                .orEmpty()
        }.getOrDefault(emptyList())

        if (multiResults.isNotEmpty()) return multiResults

        val singleReader = MultiFormatReader()
        val single = runCatching {
            singleReader.decode(binary, hints)?.text?.takeIf { it.isNotBlank() }
        }.getOrNull()
        return if (single != null) listOf(single) else emptyList()
    }

    private fun loadScaledBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            val sampleSize = if (maxDim > 1600) (maxDim / 1600).coerceAtLeast(2) else 1
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        } catch (_: Exception) {
            null
        }
    }
}
