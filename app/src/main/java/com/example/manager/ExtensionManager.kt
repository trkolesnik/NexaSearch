package com.example.manager

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.db.ExtensionDao
import com.example.data.db.ExtensionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

class ExtensionManager(
    private val context: Context,
    private val extensionDao: ExtensionDao
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val extensionsFlow: Flow<List<ExtensionEntity>> = extensionDao.observeAll()

    suspend fun seedBuiltInExtensionsIfNeeded() = withContext(Dispatchers.IO) {
        val builtins = buildBuiltInCatalog()
        builtins.forEach { ext ->
            val existing = extensionDao.getByKey(ext.extensionKey)
            if (existing == null) {
                extensionDao.upsert(ext)
            }
        }
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) = withContext(Dispatchers.IO) {
        extensionDao.setEnabled(id, enabled)
    }

    suspend fun deleteExtension(ext: ExtensionEntity) = withContext(Dispatchers.IO) {
        if (ext.sourceType != ExtensionEntity.SOURCE_BUILTIN) {
            extensionDao.deleteById(ext.id)
        }
    }

    suspend fun installFromUri(uri: Uri): Result<ExtensionEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = resolveFileName(uri)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Не удалось прочитать выбранный файл")
            if (bytes.size > MAX_PACKAGE_BYTES) {
                error("Файл слишком большой (макс. 20 МБ)")
            }
            val lower = fileName.lowercase()
            when {
                lower.endsWith(".crx") || lower.endsWith(".zip") || looksLikeCrxOrZip(bytes) -> {
                    installFromCrxOrZipBytes(fileName, bytes).getOrThrow()
                }
                lower.endsWith(".js") || lower.endsWith(".txt") -> {
                    installFromUserScript(fileName, bytes.toString(Charsets.UTF_8)).getOrThrow()
                }
                else -> {
                    val text = bytes.toString(Charsets.UTF_8)
                    if (text.contains("==UserScript==") || text.contains("document.") || text.contains("function")) {
                        installFromUserScript(fileName, text).getOrThrow()
                    } else {
                        error("Поддерживаются расширения .crx, .zip и скрипты .user.js")
                    }
                }
            }
        }
    }

    suspend fun installFromUrl(rawUrl: String): Result<ExtensionEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = rawUrl.trim()
            if (!trimmed.startsWith("http://", ignoreCase = true) &&
                !trimmed.startsWith("https://", ignoreCase = true)
            ) {
                error("Укажите корректную ссылку http:// или https://")
            }

            val chromeExtId = extractChromeWebStoreId(trimmed)
            val downloadUrl = if (chromeExtId != null) {
                "https://clients2.google.com/service/update2/crx?response=redirect&prodversion=131.0.0.0&acceptformat=crx2,crx3&x=id%3D${chromeExtId}%26uc"
            } else {
                trimmed
            }

            val req = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Сервер вернул код ${resp.code}. Попробуйте скачать .crx / .zip файл и выбрать его вручную.")
                }
                val bytes = resp.body?.bytes() ?: error("Пустой ответ от сервера")
                if (bytes.isEmpty()) error("Загруженный файл пуст")
                if (bytes.size > MAX_PACKAGE_BYTES) error("Файл слишком большой (макс. 20 МБ)")

                val guessedName = when {
                    chromeExtId != null -> "$chromeExtId.crx"
                    else -> Uri.parse(trimmed).lastPathSegment ?: "extension"
                }
                if (looksLikeCrxOrZip(bytes) || guessedName.endsWith(".crx", true) || guessedName.endsWith(".zip", true)) {
                    installFromCrxOrZipBytes(guessedName, bytes).getOrThrow()
                } else {
                    val text = bytes.toString(Charsets.UTF_8)
                    if (text.trimStart().startsWith("<")) {
                        error("По ссылке открылась HTML-страница вместо файла расширения (.crx / .zip / .user.js)")
                    }
                    installFromUserScript(guessedName, text).getOrThrow()
                }
            }
        }
    }

    suspend fun installFromCrxOrZipBytes(fileName: String, rawBytes: ByteArray): Result<ExtensionEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val zipBytes = extractZipPayloadFromCrxOrZip(rawBytes)
            val entries = readZipEntries(zipBytes)

            val manifestEntryKey = entries.keys.firstOrNull { key ->
                key.equals("manifest.json", ignoreCase = true) ||
                    key.endsWith("/manifest.json", ignoreCase = true)
            } ?: error("В архиве не найден manifest.json")

            val rootPrefix = manifestEntryKey.substringBefore("manifest.json", missingDelimiterValue = "")
            val manifestText = entries[manifestEntryKey]?.toString(Charsets.UTF_8)
                ?: error("Не удалось прочитать manifest.json")
            val manifest = JSONObject(manifestText)

            val localesMap = loadLocalesMap(entries, rootPrefix)
            val rawName = manifest.optString("name", fileName.substringBeforeLast('.'))
            val rawDesc = manifest.optString("description", "")
            val extName = resolveLocalizedMsg(rawName, localesMap).ifBlank { fileName.substringBeforeLast('.') }
            val extDesc = resolveLocalizedMsg(rawDesc, localesMap)
            val extVersion = manifest.optString("version", "1.0")

            val contentScripts = manifest.optJSONArray("content_scripts")
            if (contentScripts == null || contentScripts.length() == 0) {
                error("Расширение «$extName» использует только фоновые API Chrome (service worker) без content_scripts — на Android WebView поддерживаются расширения с контент-скриптами и стилями.")
            }

            val allMatches = linkedSetOf<String>()
            val allExcludes = linkedSetOf<String>()
            val combinedJs = StringBuilder()
            val combinedCss = StringBuilder()
            var runAtStart = false

            for (i in 0 until contentScripts.length()) {
                val block = contentScripts.optJSONObject(i) ?: continue
                val matchesArr = block.optJSONArray("matches") ?: JSONArray()
                val excludesArr = block.optJSONArray("exclude_matches") ?: JSONArray()
                val jsArr = block.optJSONArray("js") ?: JSONArray()
                val cssArr = block.optJSONArray("css") ?: JSONArray()
                val blockRunAt = block.optString("run_at", ExtensionEntity.RUN_AT_END)
                if (blockRunAt == ExtensionEntity.RUN_AT_START) {
                    runAtStart = true
                }

                val blockMatches = mutableListOf<String>()
                for (m in 0 until matchesArr.length()) {
                    val p = matchesArr.optString(m).trim()
                    if (p.isNotBlank()) {
                        blockMatches.add(p)
                        allMatches.add(p)
                    }
                }
                val blockExcludes = mutableListOf<String>()
                for (e in 0 until excludesArr.length()) {
                    val p = excludesArr.optString(e).trim()
                    if (p.isNotBlank()) {
                        blockExcludes.add(p)
                        allExcludes.add(p)
                    }
                }

                for (c in 0 until cssArr.length()) {
                    val cssPath = normalizeArchivePath(rootPrefix, cssArr.optString(c))
                    val cssText = entries[cssPath]?.toString(Charsets.UTF_8)
                    if (!cssText.isNullOrBlank()) {
                        if (contentScripts.length() == 1 || blockMatches.isEmpty()) {
                            combinedCss.append(cssText).append('\n')
                        } else {
                            // Scope CSS block dynamically via JS when multiple blocks target different matches
                            val guard = buildJsUrlMatchGuard(blockMatches, blockExcludes)
                            combinedJs.append(
                                """
                                if ($guard) {
                                    (function(){
                                        var st = document.createElement('style');
                                        st.textContent = ${JSONObject.quote(cssText)};
                                        (document.head || document.documentElement).appendChild(st);
                                    })();
                                }
                                """.trimIndent()
                            ).append('\n')
                        }
                    }
                }

                for (j in 0 until jsArr.length()) {
                    val jsPath = normalizeArchivePath(rootPrefix, jsArr.optString(j))
                    val jsText = entries[jsPath]?.toString(Charsets.UTF_8)
                    if (!jsText.isNullOrBlank()) {
                        if (contentScripts.length() == 1 || blockMatches.isEmpty()) {
                            combinedJs.append("(function(){\n").append(jsText).append("\n})();\n")
                        } else {
                            val guard = buildJsUrlMatchGuard(blockMatches, blockExcludes)
                            combinedJs.append("if ($guard) { (function(){\n").append(jsText).append("\n})(); }\n")
                        }
                    }
                }
            }

            if (combinedJs.isBlank() && combinedCss.isBlank()) {
                error("В расширении «$extName» не найдены исполняемые JS/CSS файлы")
            }

            if (allMatches.isEmpty()) allMatches.add("<all_urls>")

            val key = "pkg_${extName.lowercase().replace(Regex("[^a-zа-я0-9]+"), "_").take(36)}_${rawBytes.contentHashCode().toUInt()}"
            val sourceType = if (looksLikeCrx(rawBytes) || fileName.endsWith(".crx", true)) {
                ExtensionEntity.SOURCE_CRX
            } else {
                ExtensionEntity.SOURCE_ZIP
            }

            val entity = ExtensionEntity(
                extensionKey = key,
                name = extName,
                version = extVersion,
                description = extDesc.ifBlank { "Установлено из пакета для ПК" },
                sourceType = sourceType,
                isEnabled = true,
                matchPatternsJson = JSONArray(allMatches.toList()).toString(),
                excludePatternsJson = JSONArray(allExcludes.toList()).toString(),
                scriptContent = wrapWithWebExtensionShim(key, extName, extVersion, combinedJs.toString()),
                cssContent = combinedCss.toString(),
                runAt = if (runAtStart) ExtensionEntity.RUN_AT_START else ExtensionEntity.RUN_AT_END
            )
            val newId = extensionDao.upsert(entity)
            entity.copy(id = newId)
        }
    }

    suspend fun installFromUserScript(fileName: String, rawText: String): Result<ExtensionEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = rawText.trim()
            if (cleaned.isBlank()) error("Скрипт пуст")

            var name = fileName.substringBeforeLast('.').ifBlank { "Пользовательский скрипт" }
            var version = "1.0"
            var description = ""
            var runAt = ExtensionEntity.RUN_AT_END
            val matches = linkedSetOf<String>()
            val excludes = linkedSetOf<String>()

            val metaStart = cleaned.indexOf("==UserScript==")
            val metaEnd = cleaned.indexOf("==/UserScript==")
            if (metaStart != -1 && metaEnd > metaStart) {
                val block = cleaned.substring(metaStart, metaEnd)
                block.lineSequence().forEach { line ->
                    val stripped = line.trim().removePrefix("//").trim()
                    if (!stripped.startsWith("@")) return@forEach
                    val parts = stripped.split(Regex("\\s+"), limit = 2)
                    val tag = parts.getOrNull(0)?.lowercase().orEmpty()
                    val value = parts.getOrNull(1)?.trim().orEmpty()
                    if (value.isBlank()) return@forEach
                    when (tag) {
                        "@name", "@name:ru" -> name = value
                        "@version" -> version = value
                        "@description", "@description:ru" -> description = value
                        "@match", "@include" -> matches.add(if (value == "*") "<all_urls>" else value)
                        "@exclude" -> excludes.add(value)
                        "@run-at" -> if (value.equals("document-start", true)) runAt = ExtensionEntity.RUN_AT_START
                    }
                }
            }
            if (matches.isEmpty()) matches.add("<all_urls>")

            val key = "us_${name.lowercase().replace(Regex("[^a-zа-я0-9]+"), "_").take(36)}_${cleaned.hashCode().toUInt()}"
            val wrapped = wrapWithWebExtensionShim(key, name, version, cleaned)
            val entity = ExtensionEntity(
                extensionKey = key,
                name = name,
                version = version,
                description = description.ifBlank { "Пользовательский скрипт (.user.js)" },
                sourceType = ExtensionEntity.SOURCE_USERSCRIPT,
                isEnabled = true,
                matchPatternsJson = JSONArray(matches.toList()).toString(),
                excludePatternsJson = JSONArray(excludes.toList()).toString(),
                scriptContent = wrapped,
                cssContent = "",
                runAt = runAt
            )
            val newId = extensionDao.upsert(entity)
            entity.copy(id = newId)
        }
    }

    fun buildInjectionScripts(
        pageUrl: String,
        runAtStage: String,
        extensions: List<ExtensionEntity>
    ): List<String> {
        if (!pageUrl.startsWith("http://", true) && !pageUrl.startsWith("https://", true)) {
            return emptyList()
        }
        return extensions.asSequence()
            .filter { it.isEnabled && it.runAt == runAtStage }
            .filter { matchesUrl(it.matchPatternsJson, it.excludePatternsJson, pageUrl) }
            .mapNotNull { ext ->
                val cssSnippet = if (ext.cssContent.isNotBlank()) {
                    val styleId = JSONObject.quote("__nexa_ext_css_${ext.extensionKey}")
                    val safeCss = JSONObject.quote(ext.cssContent)
                    """
                    (function(){
                        try {
                            var sid = $styleId;
                            if (!document.getElementById(sid)) {
                                var s = document.createElement('style');
                                s.id = sid;
                                s.textContent = $safeCss;
                                (document.head || document.documentElement).appendChild(s);
                            }
                        } catch (e) {}
                    })();
                    """.trimIndent()
                } else ""
                val full = (cssSnippet + "\n" + ext.scriptContent).trim()
                full.takeIf { it.isNotBlank() }
            }
            .toList()
    }

    fun matchesUrl(matchPatternsJson: String, excludePatternsJson: String, url: String): Boolean {
        val matches = parseJsonStringList(matchPatternsJson)
        val excludes = parseJsonStringList(excludePatternsJson)
        if (excludes.any { globPatternToRegex(it).matches(url) }) return false
        if (matches.isEmpty()) return true
        return matches.any { globPatternToRegex(it).matches(url) }
    }

    fun extractChromeWebStoreId(url: String): String? {
        if (!url.contains("chromewebstore.google.com", true) &&
            !url.contains("chrome.google.com/webstore", true)
        ) {
            return null
        }
        val match = Regex("([a-p]{32})").find(url.lowercase())
        return match?.groupValues?.getOrNull(1)
    }

    internal fun extractZipPayloadFromCrxOrZip(raw: ByteArray): ByteArray {
        if (raw.size >= 4 && raw[0] == 0x50.toByte() && raw[1] == 0x4B.toByte()) {
            return raw // Already ZIP
        }
        if (looksLikeCrx(raw) && raw.size >= 16) {
            val version = ByteBuffer.wrap(raw, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val offset = when (version) {
                2 -> {
                    val pubLen = ByteBuffer.wrap(raw, 8, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    val sigLen = ByteBuffer.wrap(raw, 12, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    16 + pubLen + sigLen
                }
                3 -> {
                    val headerLen = ByteBuffer.wrap(raw, 8, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    12 + headerLen
                }
                else -> -1
            }
            if (offset in 12 until raw.size - 4 &&
                raw[offset] == 0x50.toByte() && raw[offset + 1] == 0x4B.toByte()
            ) {
                return raw.copyOfRange(offset, raw.size)
            }
        }
        // Fallback scan for ZIP local file header PK\x03\x04
        for (i in 0 until raw.size - 4) {
            if (raw[i] == 0x50.toByte() && raw[i + 1] == 0x4B.toByte() &&
                raw[i + 2] == 0x03.toByte() && raw[i + 3] == 0x04.toByte()
            ) {
                return raw.copyOfRange(i, raw.size)
            }
        }
        error("Файл не является корректным пакетом .crx или .zip")
    }

    private fun looksLikeCrx(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 'C'.code.toByte() &&
            bytes[1] == 'r'.code.toByte() &&
            bytes[2] == '2'.code.toByte() &&
            bytes[3] == '4'.code.toByte()

    private fun looksLikeCrxOrZip(bytes: ByteArray): Boolean =
        looksLikeCrx(bytes) ||
            (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte())

    private fun readZipEntries(zipBytes: ByteArray): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val cleanName = entry.name.replace('\\', '/').trimStart('/')
                    map[cleanName] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return map
    }

    private fun loadLocalesMap(entries: Map<String, ByteArray>, rootPrefix: String): Map<String, String> {
        val candidates = listOf("${rootPrefix}_locales/ru/messages.json", "${rootPrefix}_locales/en/messages.json")
        val raw = candidates.firstNotNullOfOrNull { entries[it] } ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw.toString(Charsets.UTF_8))
            buildMap {
                obj.keys().forEach { k ->
                    val msg = obj.optJSONObject(k)?.optString("message")
                    if (!msg.isNullOrBlank()) put(k, msg)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun resolveLocalizedMsg(raw: String, locales: Map<String, String>): String {
        if (raw.startsWith("__MSG_") && raw.endsWith("__") && raw.length > 8) {
            val key = raw.substring(6, raw.length - 2)
            return locales[key] ?: raw
        }
        return raw
    }

    private fun normalizeArchivePath(rootPrefix: String, relPath: String): String {
        val clean = relPath.trim().removePrefix("./").trimStart('/')
        return rootPrefix + clean
    }

    private fun resolveFileName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = c.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "extension"
    }

    private fun parseJsonStringList(json: String): List<String> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())

    private fun globPatternToRegex(pattern: String): Regex {
        val p = pattern.trim()
        if (p == "<all_urls>" || p == "*" || p == "*://*/*") {
            return Regex("^https?://.*", RegexOption.IGNORE_CASE)
        }
        // Chrome match pattern: *://*.example.com/*
        val normalized = if (p.startsWith("*://*.")) {
            "https?://([^/]+\\.)?" + p.removePrefix("*://*.")
        } else if (p.startsWith("https://*.")) {
            "https://([^/]+\\.)?" + p.removePrefix("https://*.")
        } else if (p.startsWith("http://*.")) {
            "http://([^/]+\\.)?" + p.removePrefix("http://*.")
        } else {
            p
        }
        val sb = StringBuilder("^")
        var i = 0
        while (i < normalized.length) {
            if (normalized.startsWith("https?://([^/]+\\.)?", i)) {
                sb.append("https?://([^/]+\\.)?")
                i += "https?://([^/]+\\.)?".length
                continue
            }
            if (normalized.startsWith("https://([^/]+\\.)?", i)) {
                sb.append("https://([^/]+\\.)?")
                i += "https://([^/]+\\.)?".length
                continue
            }
            if (normalized.startsWith("http://([^/]+\\.)?", i)) {
                sb.append("http://([^/]+\\.)?")
                i += "http://([^/]+\\.)?".length
                continue
            }
            when (val ch = normalized[i]) {
                '*' -> sb.append(".*")
                '?' -> sb.append('.')
                '.', '+', '(', ')', '[', ']', '{', '}', '^', '$', '|', '\\' -> sb.append('\\').append(ch)
                else -> sb.append(ch)
            }
            i++
        }
        sb.append('$')
        return Regex(sb.toString(), RegexOption.IGNORE_CASE)
    }

    private fun buildJsUrlMatchGuard(matches: List<String>, excludes: List<String>): String {
        val mArr = JSONArray(matches.map { globPatternToRegex(it).pattern }).toString()
        val eArr = JSONArray(excludes.map { globPatternToRegex(it).pattern }).toString()
        return """(function(u){var ms=$mArr,es=$eArr;for(var i=0;i<es.length;i++){if(new RegExp(es[i],'i').test(u))return false;}for(var j=0;j<ms.length;j++){if(new RegExp(ms[j],'i').test(u))return true;}return false;})(window.location.href)"""
    }

    private fun wrapWithWebExtensionShim(key: String, name: String, version: String, scriptBody: String): String {
        val safeKey = JSONObject.quote("nexa_ext_$key")
        val safeName = JSONObject.quote(name)
        val safeVer = JSONObject.quote(version)
        return """
            (function() {
                try {
                    var __storePrefix = $safeKey + ':';
                    var GM_addStyle = function(css) {
                        var s = document.createElement('style');
                        s.textContent = css;
                        (document.head || document.documentElement).appendChild(s);
                        return s;
                    };
                    var GM_getValue = function(k, defVal) {
                        try {
                            var v = localStorage.getItem(__storePrefix + k);
                            return v !== null ? JSON.parse(v) : defVal;
                        } catch (e) { return defVal; }
                    };
                    var GM_setValue = function(k, val) {
                        try { localStorage.setItem(__storePrefix + k, JSON.stringify(val)); } catch (e) {}
                    };
                    var GM_deleteValue = function(k) {
                        try { localStorage.removeItem(__storePrefix + k); } catch (e) {}
                    };
                    var GM_openInTab = function(u) { window.open(u, '_blank'); };
                    var unsafeWindow = window;
                    if (!window.chrome) window.chrome = {};
                    if (!window.chrome.runtime) {
                        window.chrome.runtime = {
                            id: $safeKey,
                            getManifest: function() { return { name: $safeName, version: $safeVer, manifest_version: 3 }; },
                            getURL: function(p) { return p; },
                            sendMessage: function(_msg, cb) { if (typeof cb === 'function') cb({}); },
                            onMessage: { addListener: function() {}, removeListener: function() {} }
                        };
                    }
                    if (!window.chrome.i18n) {
                        window.chrome.i18n = { getMessage: function(k) { return k; } };
                    }
                    if (!window.chrome.storage) {
                        var localApi = {
                            get: function(keys, cb) {
                                var res = {};
                                if (typeof keys === 'string') res[keys] = GM_getValue(keys, undefined);
                                else if (Array.isArray(keys)) keys.forEach(function(k){ res[k] = GM_getValue(k, undefined); });
                                else if (keys && typeof keys === 'object') Object.keys(keys).forEach(function(k){ res[k] = GM_getValue(k, keys[k]); });
                                if (typeof cb === 'function') cb(res);
                                return Promise.resolve(res);
                            },
                            set: function(items, cb) {
                                if (items && typeof items === 'object') Object.keys(items).forEach(function(k){ GM_setValue(k, items[k]); });
                                if (typeof cb === 'function') cb();
                                return Promise.resolve();
                            }
                        };
                        window.chrome.storage = { local: localApi, sync: localApi };
                    }
                    $scriptBody
                } catch (e) {}
            })();
        """.trimIndent()
    }

    private fun buildBuiltInCatalog(): List<ExtensionEntity> = listOf(
        ExtensionEntity(
            extensionKey = "builtin_cookie_banner_hider",
            name = "Скрытие cookie-баннеров",
            version = "1.2",
            description = "Автоматически скрывает всплывающие окна про cookies и согласие GDPR на сайтах.",
            sourceType = ExtensionEntity.SOURCE_BUILTIN,
            isEnabled = true,
            matchPatternsJson = "[\"<all_urls>\"]",
            cssContent = """
                [id*="cookie" i][class*="banner" i],
                [id*="cookie" i][class*="popup" i],
                [id*="cookie" i][class*="consent" i],
                [class*="cookie-banner" i],
                [class*="cookie-consent" i],
                [class*="gdpr-banner" i],
                #onetrust-banner-sdk,
                #CybotCookiebotDialog,
                .fc-consent-root {
                    display: none !important;
                    visibility: hidden !important;
                    pointer-events: none !important;
                }
            """.trimIndent(),
            scriptContent = """
                (function() {
                    if (document.body) {
                        document.body.style.overflow = document.body.style.overflow === 'hidden' ? 'auto' : document.body.style.overflow;
                    }
                })();
            """.trimIndent(),
            runAt = ExtensionEntity.RUN_AT_END
        ),
        ExtensionEntity(
            extensionKey = "builtin_clean_urls",
            name = "Очистка ссылок (без UTM)",
            version = "1.1",
            description = "Удаляет параметры слежки utm_*, fbclid, yclid, gclid из адреса открытых страниц.",
            sourceType = ExtensionEntity.SOURCE_BUILTIN,
            isEnabled = true,
            matchPatternsJson = "[\"<all_urls>\"]",
            scriptContent = """
                (function() {
                    try {
                        var u = new URL(window.location.href);
                        var bad = ['utm_source','utm_medium','utm_campaign','utm_term','utm_content','fbclid','gclid','yclid','ymclid','_openstat','mc_cid','mc_eid'];
                        var changed = false;
                        bad.forEach(function(k) {
                            if (u.searchParams.has(k)) { u.searchParams.delete(k); changed = true; }
                        });
                        if (changed && window.history && window.history.replaceState) {
                            window.history.replaceState(null, '', u.toString());
                        }
                    } catch (e) {}
                })();
            """.trimIndent(),
            runAt = ExtensionEntity.RUN_AT_END
        ),
        ExtensionEntity(
            extensionKey = "builtin_allow_copy",
            name = "Разрешить копирование текста",
            version = "1.0",
            description = "Снимает блокировку выделения, копирования и контекстного меню на защищённых сайтах.",
            sourceType = ExtensionEntity.SOURCE_BUILTIN,
            isEnabled = false,
            matchPatternsJson = "[\"<all_urls>\"]",
            cssContent = "* { -webkit-user-select: text !important; user-select: text !important; }",
            scriptContent = """
                (function() {
                    ['copy','cut','selectstart','contextmenu'].forEach(function(ev) {
                        window.addEventListener(ev, function(e) { e.stopPropagation(); }, true);
                    });
                })();
            """.trimIndent(),
            runAt = ExtensionEntity.RUN_AT_END
        ),
        ExtensionEntity(
            extensionKey = "builtin_yt_no_shorts",
            name = "YouTube без Shorts",
            version = "1.0",
            description = "Скрывает ленту Shorts на главной и в поиске YouTube для спокойного просмотра видео.",
            sourceType = ExtensionEntity.SOURCE_BUILTIN,
            isEnabled = false,
            matchPatternsJson = "[\"*://*.youtube.com/*\"]",
            cssContent = """
                ytm-reel-shelf-renderer,
                ytd-reel-shelf-renderer,
                ytd-rich-section-renderer:has(a[href*="/shorts/"]),
                ytm-pivot-bar-item-renderer:has(.pivot-shorts),
                a[title="Shorts"] {
                    display: none !important;
                }
            """.trimIndent(),
            runAt = ExtensionEntity.RUN_AT_END
        ),
        ExtensionEntity(
            extensionKey = "builtin_force_dark_css",
            name = "Усиленная тёмная тема сайтов",
            version = "1.0",
            description = "Принудительно затемняет упрямые сайты, которые игнорируют системную тёмную тему.",
            sourceType = ExtensionEntity.SOURCE_BUILTIN,
            isEnabled = false,
            matchPatternsJson = "[\"<all_urls>\"]",
            cssContent = """
                html { filter: invert(0.92) hue-rotate(180deg) !important; background: #0e111a !important; }
                img, video, picture, canvas, svg, iframe { filter: invert(1) hue-rotate(180deg) !important; }
            """.trimIndent(),
            runAt = ExtensionEntity.RUN_AT_END
        )
    )

    companion object {
        private const val MAX_PACKAGE_BYTES = 20 * 1024 * 1024
    }
}
