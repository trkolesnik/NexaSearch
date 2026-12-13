package com.example.manager

import android.net.Uri
import android.util.Patterns
import com.example.data.db.BookmarkDao
import com.example.data.db.HistoryDao
import com.example.data.db.SearchQueryDao
import com.example.data.db.SearchQueryEntity
import com.example.data.prefs.SearchEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SearchSuggestion(
    val text: String,
    val url: String? = null,
    val source: SuggestionSource
)

enum class SuggestionSource {
    QUERY_HISTORY,
    WEB_SUGGESTION,
    BOOKMARK,
    HISTORY,
    DIRECT_URL
}

class SearchManager(
    private val historyDao: HistoryDao,
    private val bookmarkDao: BookmarkDao,
    private val searchQueryDao: SearchQueryDao
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    fun isLikelyUrl(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty() || trimmed.contains(' ')) return false
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("file://", ignoreCase = true) ||
            trimmed.startsWith("about:", ignoreCase = true)
        ) {
            return true
        }
        if (trimmed.startsWith("localhost", ignoreCase = true)) return true
        if (Patterns.IP_ADDRESS.matcher(trimmed.substringBefore(':').substringBefore('/')).matches()) return true
        val hostPart = trimmed.substringBefore('/').substringBefore('?')
        return hostPart.contains('.') &&
            !hostPart.startsWith('.') &&
            !hostPart.endsWith('.') &&
            hostPart.substringAfterLast('.').length >= 2 &&
            Patterns.WEB_URL.matcher("https://$trimmed").matches()
    }

    fun resolveInputToUrl(
        rawInput: String,
        engine: SearchEngine,
        httpsUpgrade: Boolean = false,
        customSearchUrlTemplate: String = ""
    ): Pair<String, Boolean> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return "" to false

        return if (isLikelyUrl(trimmed)) {
            val normalized = when {
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                trimmed.startsWith("http://", ignoreCase = true) -> {
                    if (httpsUpgrade && !isLocalAddress(trimmed)) {
                        "https://" + trimmed.removePrefix("http://")
                    } else {
                        trimmed
                    }
                }
                trimmed.startsWith("file://", ignoreCase = true) ||
                    trimmed.startsWith("about:", ignoreCase = true) -> trimmed
                isLocalAddress("http://$trimmed") -> "http://$trimmed"
                else -> "https://$trimmed"
            }
            normalized to true
        } else {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val template = if (engine == SearchEngine.CUSTOM && customSearchUrlTemplate.isNotBlank()) {
                val t = customSearchUrlTemplate.trim()
                val withScheme = if (t.startsWith("http://", ignoreCase = true) || t.startsWith("https://", ignoreCase = true)) {
                    t
                } else {
                    "https://$t"
                }
                if (withScheme.contains("%s")) withScheme else "${withScheme.trimEnd('?', '&')}${if (withScheme.contains('?')) "&" else "?"}q=%s"
            } else {
                engine.searchUrlTemplate
            }
            template.replace("%s", encoded) to false
        }
    }

    private fun isLocalAddress(url: String): Boolean {
        val host = Uri.parse(url).host?.lowercase() ?: return false
        return host == "localhost" ||
            host == "127.0.0.1" ||
            host.startsWith("192.168.") ||
            host.startsWith("10.")
    }

    suspend fun recordSearchQuery(query: String, isIncognito: Boolean) {
        if (isIncognito) return
        val clean = query.trim()
        if (clean.isNotEmpty() && !isLikelyUrl(clean)) {
            searchQueryDao.deleteByQuery(clean)
            searchQueryDao.insert(SearchQueryEntity(query = clean))
        }
    }

    suspend fun getSuggestions(
        query: String,
        engine: SearchEngine,
        fetchRemote: Boolean,
        customSearchUrlTemplate: String = ""
    ): List<SearchSuggestion> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            val recentQueries = searchQueryDao.search("").map {
                SearchSuggestion(text = it.query, source = SuggestionSource.QUERY_HISTORY)
            }
            return@withContext recentQueries.take(6)
        }

        val results = mutableListOf<SearchSuggestion>()
        if (isLikelyUrl(trimmed)) {
            val (resolved, _) = resolveInputToUrl(trimmed, engine, customSearchUrlTemplate = customSearchUrlTemplate)
            results.add(
                SearchSuggestion(
                    text = trimmed,
                    url = resolved,
                    source = SuggestionSource.DIRECT_URL
                )
            )
        }

        searchQueryDao.search(trimmed).take(3).forEach { q ->
            results.add(SearchSuggestion(text = q.query, source = SuggestionSource.QUERY_HISTORY))
        }

        historyDao.search(trimmed).distinctBy { it.url }.take(3).forEach { h ->
            results.add(
                SearchSuggestion(
                    text = h.title.ifBlank { h.url },
                    url = h.url,
                    source = SuggestionSource.HISTORY
                )
            )
        }

        if (fetchRemote && engine.suggestUrlTemplate != null && trimmed.length >= 2) {
            fetchRemoteSuggestions(trimmed, engine).forEach { suggestion ->
                if (results.none { it.text.equals(suggestion, ignoreCase = true) && it.url == null }) {
                    results.add(SearchSuggestion(text = suggestion, source = SuggestionSource.WEB_SUGGESTION))
                }
            }
        }

        results.take(10)
    }

    private fun fetchRemoteSuggestions(query: String, engine: SearchEngine): List<String> {
        val template = engine.suggestUrlTemplate ?: return emptyList()
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val request = Request.Builder()
                .url(template.replace("%s", encoded))
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string() ?: return emptyList()
                parseOpenSearchSuggestions(body)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun parseOpenSearchSuggestions(jsonBody: String): List<String> {
        return try {
            val root = JSONArray(jsonBody)
            if (root.length() >= 2) {
                val arr = root.optJSONArray(1) ?: return emptyList()
                buildList {
                    for (i in 0 until arr.length().coerceAtMost(6)) {
                        val item = arr.optString(i)
                        if (item.isNotBlank()) add(item)
                    }
                }
            } else {
                emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
