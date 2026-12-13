package com.example.manager

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.example.MainActivity
import com.example.NexaApplication
import com.example.R
import com.example.data.db.DownloadDao
import com.example.data.db.DownloadEntity
import com.example.data.prefs.SettingsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.SequenceInputStream
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

sealed class DownloadEvent {
    data class Started(val downloadId: Long, val fileName: String) : DownloadEvent()
    data class Completed(val download: DownloadEntity, val autoOpen: Boolean) : DownloadEvent()
    data class Failed(val fileName: String, val reason: String) : DownloadEvent()
}

class DownloadManagerHelper(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val settingsManager: SettingsManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val systemDm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
    private val activeOkHttpJobs = ConcurrentHashMap<Long, Job>()
    private var pollingJob: Job? = null

    private val _events = MutableSharedFlow<DownloadEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<DownloadEvent> = _events

    init {
        startSystemPollingIfNeeded()
    }

    fun startDownload(
        url: String,
        userAgent: String? = null,
        contentDisposition: String? = null,
        mimeType: String? = null,
        customFolderTreeUri: String? = null,
        refererUrl: String? = null,
        fileNameHint: String? = null
    ) {
        scope.launch {
            val resolvedMime = resolvePreferredMime(url, contentDisposition, mimeType)
            val fileName = resolveDownloadFileName(
                url = url,
                contentDisposition = contentDisposition,
                mimeType = resolvedMime,
                fileNameHint = fileNameHint
            )
            val settings = settingsManager.settingsFlow.first()
            val targetTreeUri = customFolderTreeUri ?: settings.downloadFolderUri

            if (url.startsWith("http", ignoreCase = true) || url.startsWith("data:", ignoreCase = true)) {
                startDirectStreamToSafOrInternal(
                    url = url,
                    initialFileName = fileName,
                    initialMimeType = resolvedMime,
                    contentDisposition = contentDisposition,
                    refererUrl = refererUrl,
                    safTreeUri = targetTreeUri,
                    userAgent = userAgent,
                    existingRowId = null,
                    resumeFromBytes = 0L
                )
            } else {
                startSystemDownload(url, fileName, resolvedMime, userAgent, refererUrl, settings.downloadNotifications)
            }
        }
    }

    private suspend fun startSystemDownload(
        url: String,
        fileName: String,
        mimeType: String,
        userAgent: String?,
        refererUrl: String?,
        showNotification: Boolean
    ) {
        try {
            val request = DownloadManager.Request(url.toUri()).apply {
                setTitle(fileName)
                setDescription("Скачивание через NexaSearch")
                setMimeType(mimeType)
                if (!userAgent.isNullOrBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
                val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
                if (!cookie.isNullOrBlank()) {
                    addRequestHeader("Cookie", cookie)
                }
                if (!refererUrl.isNullOrBlank()) {
                    addRequestHeader("Referer", refererUrl)
                }
                setNotificationVisibility(
                    if (showNotification) DownloadManager.Request.VISIBILITY_VISIBLE
                    else DownloadManager.Request.VISIBILITY_HIDDEN
                )
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "NexaSearch/$fileName")
            }
            val sysId = systemDm.enqueue(request)
            val destUri = "Downloads/NexaSearch/$fileName"
            val rowId = downloadDao.insert(
                DownloadEntity(
                    systemDownloadId = sysId,
                    fileName = fileName,
                    url = url,
                    mimeType = mimeType,
                    localUri = destUri,
                    status = DownloadEntity.STATUS_RUNNING
                )
            )
            _events.tryEmit(DownloadEvent.Started(rowId, fileName))
            startSystemPollingIfNeeded()
        } catch (_: Exception) {
            startDirectStreamToSafOrInternal(
                url = url,
                initialFileName = fileName,
                initialMimeType = mimeType,
                contentDisposition = null,
                refererUrl = refererUrl,
                safTreeUri = "",
                userAgent = userAgent,
                existingRowId = null,
                resumeFromBytes = 0L
            )
        }
    }

    private suspend fun startDirectStreamToSafOrInternal(
        url: String,
        initialFileName: String,
        initialMimeType: String,
        contentDisposition: String?,
        refererUrl: String?,
        safTreeUri: String,
        userAgent: String?,
        existingRowId: Long?,
        resumeFromBytes: Long
    ) {
        var currentFileName = initialFileName
        var currentMimeType = initialMimeType
        val rowId = if (existingRowId != null && existingRowId > 0L) {
            downloadDao.getById(existingRowId)?.let { cur ->
                downloadDao.update(cur.copy(status = DownloadEntity.STATUS_RUNNING, speedBytesPerSec = 0L))
            }
            existingRowId
        } else {
            downloadDao.insert(
                DownloadEntity(
                    systemDownloadId = -1L,
                    fileName = currentFileName,
                    url = if (url.startsWith("data:", true)) "blob://local/$currentFileName" else url,
                    mimeType = currentMimeType,
                    status = DownloadEntity.STATUS_RUNNING
                )
            )
        }
        _events.tryEmit(DownloadEvent.Started(rowId, currentFileName))

        val job = scope.launch {
            try {
                val cfg = settingsManager.settingsFlow.first()
                if (url.startsWith("data:", ignoreCase = true)) {
                    val base64Part = url.substringAfter("base64,", "")
                    val bytes = android.util.Base64.decode(base64Part, android.util.Base64.DEFAULT)
                    val targetUri = writeBytesToTarget(bytes, currentFileName, currentMimeType, safTreeUri)
                    val completed = downloadDao.getById(rowId)?.copy(
                        localUri = targetUri.toString(),
                        totalBytes = bytes.size.toLong(),
                        downloadedBytes = bytes.size.toLong(),
                        status = DownloadEntity.STATUS_COMPLETED
                    )
                    if (completed != null) {
                        downloadDao.update(completed)
                        notifyCompletionIfEnabled(completed)
                        _events.tryEmit(DownloadEvent.Completed(completed, cfg.autoOpenDownloads))
                    }
                    return@launch
                }

                val internalDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "NexaSearch").apply {
                    mkdirs()
                }
                val initialPartFile = File(internalDir, "${rowId}_$currentFileName")
                val existingDiskBytes = if (initialPartFile.exists()) initialPartFile.length() else 0L
                val resumeOffset = if (safTreeUri.isBlank() && existingDiskBytes > 0L && resumeFromBytes > 0L) {
                    existingDiskBytes.coerceAtMost(resumeFromBytes)
                } else 0L
                val canResumeInternal = resumeOffset > 0L

                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("Accept", "*/*")
                if (!userAgent.isNullOrBlank()) reqBuilder.header("User-Agent", userAgent)
                val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
                if (!cookie.isNullOrBlank()) reqBuilder.header("Cookie", cookie)
                if (!refererUrl.isNullOrBlank()) reqBuilder.header("Referer", refererUrl)
                if (canResumeInternal) {
                    reqBuilder.header("Range", "bytes=$resumeOffset-")
                }

                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Сервер вернул HTTP ${resp.code}")
                    }
                    val body = resp.body ?: throw IllegalStateException("Пустой ответ сервера")
                    val finalRequestUrl = resp.request.url.toString()
                    val respCd = resp.header("Content-Disposition") ?: contentDisposition
                    val respContentType = resp.header("Content-Type")
                    val cleanRespMime = respContentType?.substringBefore(';')?.trim()?.lowercase()

                    if (!cleanRespMime.isNullOrBlank() && cleanRespMime != "application/octet-stream") {
                        currentMimeType = cleanRespMime
                    }
                    val resolvedPostRedirectName = resolveDownloadFileName(
                        url = finalRequestUrl,
                        contentDisposition = respCd,
                        mimeType = currentMimeType,
                        fileNameHint = null
                    )
                    if (resolvedPostRedirectName.isNotBlank() &&
                        (currentFileName == "downloadfile.bin" || !respCd.isNullOrBlank() || resolvedPostRedirectName.contains('.'))
                    ) {
                        currentFileName = resolvedPostRedirectName
                    }

                    val rawStream = body.byteStream()
                    val headBuffer = ByteArray(512)
                    val headLen = rawStream.read(headBuffer).coerceAtLeast(0)
                    val headSlice = if (headLen > 0) headBuffer.copyOf(headLen) else ByteArray(0)

                    if (isHtmlPayloadForBinaryDownload(currentFileName, cleanRespMime, headSlice)) {
                        throw IllegalStateException("Сервер вернул HTML-страницу вместо файла (проверка защиты или авторизация)")
                    }

                    val combinedInput = if (headLen > 0) {
                        SequenceInputStream(ByteArrayInputStream(headSlice), rawStream)
                    } else {
                        ByteArrayInputStream(ByteArray(0))
                    }

                    val isPartialAppend = canResumeInternal && resp.code == 206
                    val contentLen = body.contentLength()
                    val total = when {
                        isPartialAppend && contentLen > 0 -> resumeOffset + contentLen
                        contentLen > 0 -> contentLen
                        else -> -1L
                    }

                    val finalPartFile = File(internalDir, "${rowId}_$currentFileName")
                    val (outStream, targetUri) = if (safTreeUri.isNotBlank()) {
                        openTargetOutputStream(currentFileName, currentMimeType, safTreeUri)
                            ?: throw IllegalStateException("Не удалось создать файл")
                    } else {
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", finalPartFile)
                        FileOutputStream(finalPartFile, isPartialAppend) to uri
                    }

                    var downloaded = if (isPartialAppend) resumeOffset else 0L
                    downloadDao.getById(rowId)?.let { cur ->
                        downloadDao.update(
                            cur.copy(
                                fileName = currentFileName,
                                mimeType = currentMimeType,
                                localUri = targetUri.toString(),
                                totalBytes = total,
                                downloadedBytes = downloaded
                            )
                        )
                    }

                    var lastReportTime = System.currentTimeMillis()
                    var lastReportBytes = downloaded
                    val buffer = ByteArray(16 * 1024)

                    outStream.use { out ->
                        combinedInput.use { input ->
                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                out.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastReportTime >= 450L) {
                                    val speed = ((downloaded - lastReportBytes) * 1000L) / (now - lastReportTime).coerceAtLeast(1L)
                                    lastReportTime = now
                                    lastReportBytes = downloaded
                                    downloadDao.getById(rowId)?.let { cur ->
                                        val updated = cur.copy(
                                            totalBytes = total,
                                            downloadedBytes = downloaded,
                                            speedBytesPerSec = speed
                                        )
                                        downloadDao.update(updated)
                                        notifyProgressIfEnabled(updated)
                                    }
                                }
                            }
                        }
                    }

                    if (!isActive) return@use

                    val finalUri = if (safTreeUri.isBlank()) {
                        exportToPublicDownloadsIfPossible(finalPartFile, currentFileName, currentMimeType) ?: targetUri
                    } else {
                        targetUri
                    }

                    val finalSize = if (total > 0) total else downloaded
                    val completed = downloadDao.getById(rowId)?.copy(
                        fileName = currentFileName,
                        mimeType = currentMimeType,
                        localUri = finalUri.toString(),
                        totalBytes = finalSize,
                        downloadedBytes = downloaded,
                        speedBytesPerSec = 0L,
                        status = DownloadEntity.STATUS_COMPLETED
                    )
                    if (completed != null) {
                        downloadDao.update(completed)
                        cancelProgressNotification(completed.id)
                        notifyCompletionIfEnabled(completed)
                        _events.tryEmit(DownloadEvent.Completed(completed, cfg.autoOpenDownloads))
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                downloadDao.getById(rowId)?.let { cur ->
                    cancelProgressNotification(cur.id)
                    if (cur.status != DownloadEntity.STATUS_CANCELLED && cur.status != DownloadEntity.STATUS_PAUSED) {
                        downloadDao.update(cur.copy(status = DownloadEntity.STATUS_FAILED, speedBytesPerSec = 0L))
                        _events.tryEmit(DownloadEvent.Failed(currentFileName, e.message ?: "Ошибка сети"))
                    }
                }
            } finally {
                activeOkHttpJobs.remove(rowId)
            }
        }
        activeOkHttpJobs[rowId] = job
    }

    private fun exportToPublicDownloadsIfPossible(
        sourceFile: File,
        fileName: String,
        mimeType: String
    ): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !sourceFile.exists()) return null
        return runCatching {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(android.provider.MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                put(android.provider.MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/NexaSearch")
                put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            } ?: return null
            values.clear()
            values.put(android.provider.MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            sourceFile.delete()
            uri
        }.getOrNull()
    }

    private fun openTargetOutputStream(
        fileName: String,
        mimeType: String,
        safTreeUri: String
    ): Pair<java.io.OutputStream, Uri>? {
        if (safTreeUri.isNotBlank()) {
            val treeUri = Uri.parse(safTreeUri)
            val docId = android.provider.DocumentsContract.getTreeDocumentId(treeUri)
            val parentUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val createdUri = android.provider.DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                mimeType,
                fileName
            )
            if (createdUri != null) {
                val stream = context.contentResolver.openOutputStream(createdUri)
                if (stream != null) return stream to createdUri
            }
        }
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "NexaSearch")
        if (!dir.exists()) dir.mkdirs()
        val destFile = uniqueFile(dir, fileName)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destFile)
        return FileOutputStream(destFile) to uri
    }

    private fun writeBytesToTarget(bytes: ByteArray, fileName: String, mimeType: String, safTreeUri: String): Uri {
        val (stream, uri) = openTargetOutputStream(fileName, mimeType, safTreeUri)
            ?: throw IllegalStateException("Cannot open file")
        stream.use { it.write(bytes) }
        return uri
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "")
        var idx = 1
        while (candidate.exists()) {
            val nextName = if (ext.isNotEmpty()) "${base}_$idx.$ext" else "${base}_$idx"
            candidate = File(dir, nextName)
            idx++
        }
        return candidate
    }

    private fun startSystemPollingIfNeeded() {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            while (isActive) {
                val running = downloadDao.getRunningOnce().filter { it.systemDownloadId > 0 }
                if (running.isEmpty()) {
                    delay(1500L)
                    if (downloadDao.getRunningOnce().none { it.systemDownloadId > 0 }) {
                        pollingJob = null
                        break
                    }
                } else {
                    for (item in running) {
                        pollSingleSystemDownload(item)
                    }
                    delay(600L)
                }
            }
        }
    }

    private suspend fun pollSingleSystemDownload(item: DownloadEntity) {
        val query = DownloadManager.Query().setFilterById(item.systemDownloadId)
        var cursor: Cursor? = null
        try {
            cursor = systemDm.query(query)
            if (cursor != null && cursor.moveToFirst()) {
                val statusCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val bytesCol = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val totalCol = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                val uriCol = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)

                val sysStatus = if (statusCol >= 0) cursor.getInt(statusCol) else DownloadManager.STATUS_RUNNING
                val downloaded = if (bytesCol >= 0) cursor.getLong(bytesCol) else item.downloadedBytes
                val total = if (totalCol >= 0) cursor.getLong(totalCol) else item.totalBytes
                val localUri = if (uriCol >= 0) cursor.getString(uriCol) else item.localUri

                val speed = ((downloaded - item.downloadedBytes).coerceAtLeast(0L) * 1000L) / 600L

                when (sysStatus) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val cfg = settingsManager.settingsFlow.first()
                        val contentUri = systemDm.getUriForDownloadedFile(item.systemDownloadId)?.toString() ?: localUri
                        val updated = item.copy(
                            downloadedBytes = if (total > 0) total else downloaded,
                            totalBytes = total,
                            speedBytesPerSec = 0L,
                            localUri = contentUri,
                            status = DownloadEntity.STATUS_COMPLETED
                        )
                        downloadDao.update(updated)
                        notifyCompletionIfEnabled(updated)
                        _events.tryEmit(DownloadEvent.Completed(updated, cfg.autoOpenDownloads))
                    }
                    DownloadManager.STATUS_FAILED -> {
                        downloadDao.update(item.copy(status = DownloadEntity.STATUS_FAILED, speedBytesPerSec = 0L))
                        _events.tryEmit(DownloadEvent.Failed(item.fileName, "Сбой загрузки"))
                    }
                    else -> {
                        val updated = item.copy(
                            downloadedBytes = downloaded,
                            totalBytes = total,
                            speedBytesPerSec = speed
                        )
                        downloadDao.update(updated)
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            cursor?.close()
        }
    }

    fun pauseDownload(item: DownloadEntity) {
        scope.launch {
            downloadDao.update(item.copy(status = DownloadEntity.STATUS_PAUSED, speedBytesPerSec = 0L))
            if (item.systemDownloadId > 0) {
                systemDm.remove(item.systemDownloadId)
            }
            activeOkHttpJobs.remove(item.id)?.cancel()
            cancelProgressNotification(item.id)
        }
    }

    fun resumeDownload(item: DownloadEntity) {
        scope.launch {
            val settings = settingsManager.settingsFlow.first()
            startDirectStreamToSafOrInternal(
                url = item.url,
                initialFileName = item.fileName,
                initialMimeType = item.mimeType,
                contentDisposition = null,
                refererUrl = null,
                safTreeUri = settings.downloadFolderUri,
                userAgent = null,
                existingRowId = item.id,
                resumeFromBytes = item.downloadedBytes
            )
        }
    }

    fun cancelDownload(item: DownloadEntity) {
        scope.launch {
            downloadDao.update(item.copy(status = DownloadEntity.STATUS_CANCELLED, speedBytesPerSec = 0L))
            if (item.systemDownloadId > 0) {
                systemDm.remove(item.systemDownloadId)
            }
            activeOkHttpJobs.remove(item.id)?.cancel()
            cancelProgressNotification(item.id)
        }
    }

    fun cancelDownloadById(downloadId: Long) {
        scope.launch {
            downloadDao.getById(downloadId)?.let { item ->
                downloadDao.update(item.copy(status = DownloadEntity.STATUS_CANCELLED, speedBytesPerSec = 0L))
                if (item.systemDownloadId > 0) {
                    systemDm.remove(item.systemDownloadId)
                }
                activeOkHttpJobs.remove(item.id)?.cancel()
                cancelProgressNotification(item.id)
            }
        }
    }

    fun retryDownload(item: DownloadEntity) {
        scope.launch {
            downloadDao.deleteById(item.id)
            startDownload(url = item.url, mimeType = item.mimeType)
        }
    }

    fun deleteDownload(item: DownloadEntity) {
        scope.launch {
            if (item.systemDownloadId > 0 && item.status == DownloadEntity.STATUS_RUNNING) {
                systemDm.remove(item.systemDownloadId)
            }
            activeOkHttpJobs.remove(item.id)?.cancel()
            cancelProgressNotification(item.id)
            downloadDao.deleteById(item.id)
        }
    }

    fun openDownloadedFile(item: DownloadEntity): Intent? {
        val uriString = item.localUri ?: return null
        if (!uriString.startsWith("content://") && !uriString.startsWith("file://")) return null
        val uri = Uri.parse(uriString)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun openDownloadsScreenPendingIntent(requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_OPEN_DOWNLOADS, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun canPostNotifications(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    private suspend fun notifyProgressIfEnabled(item: DownloadEntity) {
        val settings = settingsManager.settingsFlow.first()
        if (!settings.downloadNotifications || !canPostNotifications()) return
        val pct = if (item.totalBytes > 0) ((item.downloadedBytes * 100) / item.totalBytes).toInt().coerceIn(0, 100) else 0
        val pi = openDownloadsScreenPendingIntent(item.id.toInt() + 5000)
        val notification = NotificationCompat.Builder(context, NexaApplication.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(item.fileName)
            .setContentText(if (item.totalBytes > 0) "$pct% • Загрузка через NexaSearch" else "Загрузка через NexaSearch…")
            .setProgress(100, pct, item.totalBytes <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
        val nm = context.getSystemService(NotificationManager::class.java)
        nm?.notify(item.id.toInt() + 2000, notification)
    }

    private fun cancelProgressNotification(downloadId: Long) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm?.cancel(downloadId.toInt() + 2000)
    }

    private suspend fun notifyCompletionIfEnabled(item: DownloadEntity) {
        val settings = settingsManager.settingsFlow.first()
        if (!settings.downloadNotifications || !canPostNotifications()) return
        val pi = openDownloadsScreenPendingIntent(item.id.toInt() + 1000)
        val notification = NotificationCompat.Builder(context, NexaApplication.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Загрузка завершена")
            .setContentText(item.fileName)
            .setStyle(NotificationCompat.BigTextStyle().bigText("${item.fileName}\nНажмите, чтобы открыть загрузки NexaSearch"))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        val nm = context.getSystemService(NotificationManager::class.java)
        nm?.notify(item.id.toInt() + 1000, notification)
    }

    companion object {
        const val EXTRA_OPEN_DOWNLOADS = "extra_open_downloads"

        private val BINARY_OR_ARCHIVE_EXTENSIONS = setOf(
            "zip", "rar", "7z", "tar", "gz", "bz2", "xz",
            "apk", "xapk", "apks", "pdf", "exe", "msi", "dmg", "iso", "img", "bin",
            "crx", "conf", "mp4", "mkv", "avi", "mp3", "flac", "wav",
            "png", "jpg", "jpeg", "webp", "gif", "docx", "xlsx", "pptx"
        )

        fun extractFileNameFromContentDisposition(contentDisposition: String?): String? {
            if (contentDisposition.isNullOrBlank()) return null
            val utf8Match = Regex("filename\\*\\s*=\\s*(?:UTF-8|utf-8)''([^;\\r\\n]+)")
                .find(contentDisposition)?.groupValues?.getOrNull(1)?.trim()
            if (!utf8Match.isNullOrBlank()) {
                return runCatching { URLDecoder.decode(utf8Match, "UTF-8") }.getOrDefault(utf8Match)
                    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                    .takeIf { it.isNotBlank() }
            }
            val quotedMatch = Regex("filename\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                .find(contentDisposition)?.groupValues?.getOrNull(1)?.trim()
            if (!quotedMatch.isNullOrBlank()) {
                return quotedMatch.replace(Regex("[\\\\/:*?\"<>|]"), "_").takeIf { it.isNotBlank() }
            }
            val plainMatch = Regex("filename\\s*=\\s*([^;\\r\\n]+)", RegexOption.IGNORE_CASE)
                .find(contentDisposition)?.groupValues?.getOrNull(1)?.trim()?.trim('"')
            return plainMatch?.replace(Regex("[\\\\/:*?\"<>|]"), "_")?.takeIf { it.isNotBlank() }
        }

        fun resolvePreferredMime(url: String, contentDisposition: String?, mimeType: String?): String {
            val cleaned = mimeType?.substringBefore(';')?.trim()?.takeIf {
                it.isNotBlank() && it != "application/octet-stream"
            }
            if (cleaned != null) return cleaned
            val cdName = extractFileNameFromContentDisposition(contentDisposition)
            val extFromCd = cdName?.substringAfterLast('.', "")?.lowercase().orEmpty()
            if (extFromCd.isNotBlank()) {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(extFromCd)?.let { return it }
            }
            val extFromUrl = MimeTypeMap.getFileExtensionFromUrl(url)?.lowercase().orEmpty()
            if (extFromUrl.isNotBlank()) {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(extFromUrl)?.let { return it }
            }
            return "application/octet-stream"
        }

        fun resolveDownloadFileName(
            url: String,
            contentDisposition: String?,
            mimeType: String,
            fileNameHint: String? = null
        ): String {
            val cdName = extractFileNameFromContentDisposition(contentDisposition)
            if (!cdName.isNullOrBlank()) return cdName
            if (!fileNameHint.isNullOrBlank()) {
                return fileNameHint.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            }
            if (url.startsWith("data:", ignoreCase = true)) {
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.ifBlank { null } ?: "bin"
                return "nexa_file_${System.currentTimeMillis()}.$ext"
            }
            return URLUtil.guessFileName(url, contentDisposition, mimeType)
        }

        fun isHtmlPayloadForBinaryDownload(
            fileName: String,
            responseContentType: String?,
            firstBytes: ByteArray
        ): Boolean {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            if (ext !in BINARY_OR_ARCHIVE_EXTENSIONS) return false
            val mime = responseContentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            if (mime == "text/html" || mime == "application/xhtml+xml") return true
            if (firstBytes.isEmpty()) return false
            val head = String(firstBytes, Charsets.UTF_8).trimStart().lowercase()
            return head.startsWith("<!doctype html") ||
                head.startsWith("<html") ||
                head.startsWith("<head") ||
                (head.startsWith("<script") && !ext.equals("js", ignoreCase = true))
        }
    }
}
