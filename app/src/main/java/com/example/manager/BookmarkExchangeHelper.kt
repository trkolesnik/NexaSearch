package com.example.manager

import com.example.data.db.BookmarkEntity
import org.json.JSONArray
import org.json.JSONObject

data class ImportedBookmarkRecord(
    val title: String,
    val url: String,
    val folder: String
)

/**
 * Serializes and parses bookmarks in Netscape HTML Bookmark format (standard Chrome/Safari/Firefox/Edge export)
 * and JSON arrays so users can back up and migrate bookmarks cleanly.
 */
object BookmarkExchangeHelper {

    fun exportToNetscapeHtml(bookmarks: List<BookmarkEntity>): String {
        val grouped = bookmarks.groupBy { it.folder.trim().ifBlank { "Общие" } }
        return buildString {
            appendLine("<!DOCTYPE NETSCAPE-Bookmark-file-1>")
            appendLine("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">")
            appendLine("<TITLE>Закладки NexaSearch</TITLE>")
            appendLine("<H1>Закладки NexaSearch</H1>")
            appendLine("<DL><p>")
            grouped.forEach { (folder, items) ->
                appendLine("    <DT><H3>${escapeHtml(folder)}</H3>")
                appendLine("    <DL><p>")
                items.forEach { bm ->
                    val addDateSec = (bm.createdAt / 1000L).coerceAtLeast(0L)
                    appendLine(
                        "        <DT><A HREF=\"${escapeHtml(bm.url)}\" ADD_DATE=\"$addDateSec\">${escapeHtml(bm.title.ifBlank { bm.url })}</A>"
                    )
                }
                appendLine("    </DL><p>")
            }
            appendLine("</DL><p>")
        }
    }

    fun exportToJson(bookmarks: List<BookmarkEntity>): String {
        val arr = JSONArray()
        bookmarks.forEach { bm ->
            arr.put(
                JSONObject().apply {
                    put("title", bm.title)
                    put("url", bm.url)
                    put("folder", bm.folder)
                    put("createdAt", bm.createdAt)
                }
            )
        }
        return arr.toString(2)
    }

    fun parseImportedBookmarks(rawContent: String): List<ImportedBookmarkRecord> {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return emptyList()

        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            val fromJson = parseJsonBookmarks(trimmed)
            if (fromJson.isNotEmpty()) return fromJson
        }
        return parseNetscapeHtml(trimmed)
    }

    private fun parseJsonBookmarks(rawJson: String): List<ImportedBookmarkRecord> {
        return runCatching {
            val arr = if (rawJson.startsWith("[")) {
                JSONArray(rawJson)
            } else {
                JSONObject(rawJson).optJSONArray("bookmarks") ?: JSONArray()
            }
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val rawUrl = obj.optString("url").trim()
                    val normalizedUrl = normalizeBookmarkUrl(rawUrl) ?: continue
                    val title = obj.optString("title").trim().ifBlank { normalizedUrl }
                    val folder = obj.optString("folder").trim().ifBlank { "Импортированные" }
                    add(ImportedBookmarkRecord(title = title, url = normalizedUrl, folder = folder))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseNetscapeHtml(html: String): List<ImportedBookmarkRecord> {
        val results = mutableListOf<ImportedBookmarkRecord>()
        val folderStack = ArrayDeque<String>()
        var pendingFolderName: String? = null

        val tokenRegex = Regex(
            pattern = "<H3[^>]*>(.*?)</H3>|<A\\b([^>]*)>(.*?)</A>|<DL\\b[^>]*>|</DL\\s*>",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val hrefRegex = Regex(
            pattern = """\bHREF\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""",
            option = RegexOption.IGNORE_CASE
        )

        tokenRegex.findAll(html).forEach { match ->
            val rawTag = match.value
            when {
                match.groups[1] != null -> {
                    val folderTitle = unescapeHtml(stripInnerTags(match.groups[1]!!.value)).trim()
                    if (folderTitle.isNotBlank()) {
                        pendingFolderName = folderTitle
                    }
                }
                match.groups[2] != null -> {
                    val attrs = match.groups[2]!!.value
                    val hrefMatch = hrefRegex.find(attrs)
                    val rawHref = hrefMatch?.let { m ->
                        m.groups[1]?.value ?: m.groups[2]?.value ?: m.groups[3]?.value
                    }?.let(::unescapeHtml)?.trim().orEmpty()
                    val normalizedUrl = normalizeBookmarkUrl(rawHref)
                    if (normalizedUrl != null) {
                        val rawTitle = unescapeHtml(stripInnerTags(match.groups[3]?.value.orEmpty())).trim()
                        val folder = folderStack.lastOrNull()?.takeIf { it.isNotBlank() } ?: "Общие"
                        results.add(
                            ImportedBookmarkRecord(
                                title = rawTitle.ifBlank { normalizedUrl },
                                url = normalizedUrl,
                                folder = folder
                            )
                        )
                    }
                }
                rawTag.startsWith("<DL", ignoreCase = true) -> {
                    val nextFolder = pendingFolderName ?: folderStack.lastOrNull() ?: ""
                    folderStack.addLast(nextFolder)
                    pendingFolderName = null
                }
                rawTag.startsWith("</DL", ignoreCase = true) -> {
                    if (folderStack.isNotEmpty()) folderStack.removeLast()
                    pendingFolderName = null
                }
            }
        }
        return results
    }

    private fun normalizeBookmarkUrl(raw: String): String? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        val lower = clean.lowercase()
        return if (lower.startsWith("http://") || lower.startsWith("https://")) {
            clean
        } else {
            null
        }
    }

    private fun stripInnerTags(value: String): String =
        value.replace(Regex("<[^>]+>"), "")

    private fun escapeHtml(text: String): String = buildString(text.length) {
        text.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    private fun unescapeHtml(text: String): String =
        text.replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
}
