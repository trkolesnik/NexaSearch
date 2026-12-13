package com.example.manager

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

enum class TranslationLanguage(val code: String, val labelRu: String) {
    RU("ru", "Русский"),
    EN("en", "Английский"),
    UK("uk", "Украинский"),
    DE("de", "Немецкий"),
    FR("fr", "Французский"),
    ES("es", "Испанский"),
    IT("it", "Итальянский"),
    PL("pl", "Польский"),
    TR("tr", "Турецкий"),
    ZH("zh-CN", "Китайский"),
    JA("ja", "Японский"),
    PT("pt", "Португальский"),
    KO("ko", "Корейский"),
    AR("ar", "Арабский"),
    NL("nl", "Нидерландский"),
    CS("cs", "Чешский"),
    KK("kk", "Казахский");

    companion object {
        fun fromCode(code: String): TranslationLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: RU

        fun labelForSource(code: String): String =
            if (code.equals("auto", ignoreCase = true) || code.isBlank()) {
                "Автоопределение"
            } else {
                entries.firstOrNull { it.code.equals(code, ignoreCase = true) }?.labelRu ?: code.uppercase()
            }
    }
}

data class TranslationBatchResult(
    val detectedSourceLang: String?,
    val translatedTexts: List<String>
)

/**
 * Translates extracted DOM text nodes without reloading or breaking WebView state.
 * Supports explicit source & target languages (or auto-detection), batch splitting with a
 * numeric token separator, and secondary endpoint fallback.
 */
class TranslationManager {
    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun translateBatch(
        texts: List<String>,
        targetLangCode: String,
        sourceLangCode: String = "auto"
    ): Result<TranslationBatchResult> = withContext(Dispatchers.IO) {
        if (texts.isEmpty()) {
            return@withContext Result.success(TranslationBatchResult(null, emptyList()))
        }
        val cleanSource = sourceLangCode.ifBlank { "auto" }
        try {
            val out = MutableList(texts.size) { texts[it] }
            var detectedLang: String? = if (cleanSource == "auto") null else cleanSource

            var idx = 0
            while (idx < texts.size) {
                val chunkIndices = mutableListOf<Int>()
                var charBudget = 0
                while (idx < texts.size && chunkIndices.size < 16) {
                    val text = texts[idx]
                    if (charBudget + text.length > 1300 && chunkIndices.isNotEmpty()) break
                    chunkIndices.add(idx)
                    charBudget += text.length + 14
                    idx++
                }

                val joined = chunkIndices.joinToString(separator = DELIMITER) { texts[it] }
                val (srcLang, translatedJoined) = requestSingleTranslation(joined, cleanSource, targetLangCode)
                if (detectedLang == null && !srcLang.isNullOrBlank()) {
                    detectedLang = srcLang
                }
                val parts = translatedJoined.split(SPLIT_REGEX)
                if (parts.size == chunkIndices.size) {
                    chunkIndices.forEachIndexed { localIdx, origIdx ->
                        out[origIdx] = parts[localIdx].trim()
                    }
                } else {
                    for (origIdx in chunkIndices) {
                        val (sLang, singleTranslated) = requestSingleTranslation(
                            texts[origIdx],
                            cleanSource,
                            targetLangCode
                        )
                        if (detectedLang == null && !sLang.isNullOrBlank()) detectedLang = sLang
                        out[origIdx] = singleTranslated
                    }
                }
            }

            Result.success(TranslationBatchResult(detectedLang, out))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun requestSingleTranslation(
        text: String,
        sourceLangCode: String,
        targetLangCode: String
    ): Pair<String?, String> {
        val encoded = URLEncoder.encode(text, "UTF-8")
        val sl = URLEncoder.encode(sourceLangCode.ifBlank { "auto" }, "UTF-8")
        val tl = URLEncoder.encode(targetLangCode, "UTF-8")

        val primaryUrl = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sl&tl=$tl&dt=t&q=$encoded"
        val primaryErr: Exception? = try {
            val req = Request.Builder()
                .url(primaryUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string()
                    if (!body.isNullOrBlank()) {
                        return parseTranslateResponse(body)
                    }
                }
                IllegalStateException("Сервис перевода временно недоступен (HTTP ${resp.code})")
            }
        } catch (e: Exception) {
            e
        }

        // Fallback endpoint
        val fallbackUrl = "https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=$sl&tl=$tl&q=$encoded"
        try {
            val req = Request.Builder()
                .url(fallbackUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string()
                    if (!body.isNullOrBlank()) {
                        return parseFallbackOrSingleResponse(body, sourceLangCode)
                    }
                }
            }
        } catch (_: Exception) {
        }

        throw primaryErr ?: IllegalStateException("Перевод недоступен: проверьте подключение к интернету")
    }

    internal fun parseTranslateResponse(jsonBody: String): Pair<String?, String> {
        val root = JSONArray(jsonBody)
        val sentences = root.optJSONArray(0) ?: return null to ""
        val sb = StringBuilder()
        for (i in 0 until sentences.length()) {
            val pair = sentences.optJSONArray(i) ?: continue
            val segment = pair.optString(0)
            if (!segment.isNullOrEmpty() && segment != "null") {
                sb.append(segment)
            }
        }
        val detected = root.optString(2).takeIf { it.isNotBlank() && it != "null" }
        return detected to sb.toString()
    }

    private fun parseFallbackOrSingleResponse(jsonBody: String, sourceLangCode: String): Pair<String?, String> {
        val arr = JSONArray(jsonBody)
        val first = arr.opt(0)
        return when (first) {
            is String -> (if (sourceLangCode == "auto") null else sourceLangCode) to first
            is JSONArray -> {
                val sentence = first.optString(0)
                val detected = first.optString(1).takeIf { it.isNotBlank() && it != "null" }
                detected to sentence
            }
            else -> parseTranslateResponse(jsonBody)
        }
    }

    companion object {
        private const val DELIMITER = "\n@@917@@\n"
        private val SPLIT_REGEX = Regex("\\s*@@\\s*917\\s*@@\\s*")

        val EXTRACT_NODES_JS = """
            (function() {
                if (window.__nexaTransEntries && window.__nexaTransEntries.length > 0 && window.__nexaIsTranslated) {
                    return JSON.stringify(window.__nexaTransEntries.map(function(e){ return e.orig; }));
                }
                if (!document.body) return '[]';
                var skipTags = { 'SCRIPT':1, 'STYLE':1, 'NOSCRIPT':1, 'CODE':1, 'PRE':1, 'TEXTAREA':1, 'INPUT':1, 'SELECT':1, 'SVG':1 };
                var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, {
                    acceptNode: function(node) {
                        var parent = node.parentElement;
                        if (!parent) return NodeFilter.FILTER_REJECT;
                        if (skipTags[parent.tagName]) return NodeFilter.FILTER_REJECT;
                        if (parent.isContentEditable) return NodeFilter.FILTER_REJECT;
                        var txt = node.nodeValue ? node.nodeValue.trim() : '';
                        if (txt.length < 2) return NodeFilter.FILTER_REJECT;
                        if (/^[\d\s.,:;!?@#%^&*()\-+=_/\\|<>[\]{}${'$'}~`'"]+$/.test(txt)) return NodeFilter.FILTER_REJECT;
                        return NodeFilter.FILTER_ACCEPT;
                    }
                });
                var entries = [];
                var node;
                while ((node = walker.nextNode()) && entries.length < 320) {
                    entries.push({ node: node, orig: node.nodeValue });
                }
                window.__nexaOrigTitle = document.title || '';
                window.__nexaTransEntries = entries;
                return JSON.stringify(entries.map(function(e){ return e.orig; }));
            })();
        """.trimIndent()

        fun buildApplyTranslationJs(translatedListJson: String): String = """
            (function() {
                var list = $translatedListJson;
                var entries = window.__nexaTransEntries || [];
                for (var i = 0; i < entries.length && i < list.length; i++) {
                    if (typeof list[i] === 'string' && list[i].length > 0) {
                        var orig = entries[i].orig || '';
                        var leadSpace = orig.match(/^\s*/)[0];
                        var trailSpace = orig.match(/\s*$/)[0];
                        entries[i].node.nodeValue = leadSpace + list[i].trim() + trailSpace;
                    }
                }
                window.__nexaIsTranslated = true;
            })();
        """.trimIndent()

        val RESTORE_ORIGINAL_JS = """
            (function() {
                var entries = window.__nexaTransEntries || [];
                for (var i = 0; i < entries.length; i++) {
                    entries[i].node.nodeValue = entries[i].orig;
                }
                if (window.__nexaOrigTitle) {
                    document.title = window.__nexaOrigTitle;
                }
                window.__nexaIsTranslated = false;
            })();
        """.trimIndent()
    }
}
