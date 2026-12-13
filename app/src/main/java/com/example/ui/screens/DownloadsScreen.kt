package com.example.ui.screens

import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.DownloadEntity
import com.example.ui.theme.NexaDangerRed
import com.example.ui.theme.NexaSecureGreen
import com.example.ui.theme.NexaWarningAmber

private enum class DownloadFilterTab(val labelRu: String) {
    ALL("Все"),
    ACTIVE("Активные"),
    COMPLETED("Завершённые"),
    STOPPED("Пауза и ошибки")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    downloadFolderUri: String,
    onBack: () -> Unit,
    onSelectFolderUri: (String) -> Unit,
    onPause: (DownloadEntity) -> Unit,
    onResume: (DownloadEntity) -> Unit,
    onCancel: (DownloadEntity) -> Unit,
    onRetry: (DownloadEntity) -> Unit,
    onDelete: (DownloadEntity) -> Unit,
    onOpenItem: (DownloadEntity) -> Unit
) {
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf(DownloadFilterTab.ALL) }

    val filteredDownloads = remember(downloads, selectedFilter) {
        when (selectedFilter) {
            DownloadFilterTab.ALL -> downloads
            DownloadFilterTab.ACTIVE -> downloads.filter { it.status == DownloadEntity.STATUS_RUNNING }
            DownloadFilterTab.COMPLETED -> downloads.filter { it.status == DownloadEntity.STATUS_COMPLETED }
            DownloadFilterTab.STOPPED -> downloads.filter {
                it.status == DownloadEntity.STATUS_PAUSED ||
                    it.status == DownloadEntity.STATUS_FAILED ||
                    it.status == DownloadEntity.STATUS_CANCELLED
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            onSelectFolderUri(uri.toString())
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Загрузки") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = { folderPicker.launch(null) }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Папка сохранения")
                    }
                },
                modifier = Modifier.statusBarsPadding()
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Папка сохранения", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = if (downloadFolderUri.isBlank()) "Системная папка Downloads/NexaSearch"
                            else downloadFolderUri,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            val opened = if (downloadFolderUri.isNotBlank()) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(Uri.parse(downloadFolderUri), "vnd.android.document/directory")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }.isSuccess
                            } else false
                            if (!opened) {
                                val sysOk = runCatching {
                                    context.startActivity(
                                        Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }.isSuccess
                                if (!sysOk) {
                                    Toast.makeText(context, "Папка Downloads/NexaSearch", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("downloads_open_folder_btn")
                    ) {
                        Text("Открыть", maxLines = 1)
                    }
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = { folderPicker.launch(null) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Выбрать", maxLines = 1)
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(DownloadFilterTab.entries) { tab ->
                    FilterChip(
                        selected = selectedFilter == tab,
                        onClick = { selectedFilter = tab },
                        label = { Text(tab.labelRu) },
                        modifier = Modifier.testTag("download_filter_${tab.name.lowercase()}")
                    )
                }
            }

            if (filteredDownloads.isEmpty()) {
                EmptyIllustrationState(
                    title = if (downloads.isEmpty()) "Загрузок пока нет" else "Нет загрузок в этой категории",
                    subtitle = "Скачанные PDF, ZIP, APK, изображения и документы отобразятся здесь с датой и путём к файлу."
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    items(filteredDownloads, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(enabled = item.status == DownloadEntity.STATUS_COMPLETED) {
                                    onOpenItem(item)
                                }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        imageVector = when (item.status) {
                                            DownloadEntity.STATUS_COMPLETED -> Icons.Default.CheckCircle
                                            DownloadEntity.STATUS_PAUSED -> Icons.Default.Pause
                                            DownloadEntity.STATUS_FAILED, DownloadEntity.STATUS_CANCELLED -> Icons.Default.Cancel
                                            else -> Icons.Default.Description
                                        },
                                        contentDescription = null,
                                        tint = when (item.status) {
                                            DownloadEntity.STATUS_COMPLETED -> NexaSecureGreen
                                            DownloadEntity.STATUS_PAUSED -> NexaWarningAmber
                                            DownloadEntity.STATUS_FAILED, DownloadEntity.STATUS_CANCELLED -> NexaDangerRed
                                            else -> MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(28.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        val extBadge = item.fileName
                                            .substringAfterLast('.', "")
                                            .uppercase()
                                            .take(6)
                                            .ifBlank { "FILE" }
                                        val sourceHost = remember(item.url) {
                                            runCatching { Uri.parse(item.url).host?.removePrefix("www.") }
                                                .getOrNull()
                                                .orEmpty()
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = extBadge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = item.fileName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        val pct = if (item.totalBytes > 0) {
                                            ((item.downloadedBytes * 100) / item.totalBytes).toInt().coerceIn(0, 100)
                                        } else null
                                        val statusText = when (item.status) {
                                            DownloadEntity.STATUS_RUNNING -> {
                                                val speed = if (item.speedBytesPerSec > 0) "${formatBytes(item.speedBytesPerSec)}/с • " else ""
                                                val pctStr = if (pct != null) "$pct% • " else ""
                                                "$pctStr$speed${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}"
                                            }
                                            DownloadEntity.STATUS_PAUSED -> {
                                                val pctStr = if (pct != null) "$pct% • " else ""
                                                "Пауза • $pctStr${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}"
                                            }
                                            DownloadEntity.STATUS_COMPLETED ->
                                                "${formatBytes(item.totalBytes)} • ${formatDateTime(item.createdAt)}"
                                            DownloadEntity.STATUS_CANCELLED -> "Отменено • ${formatDateTime(item.createdAt)}"
                                            else -> "Ошибка загрузки • ${formatDateTime(item.createdAt)}"
                                        }
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        val locationLabel = buildString {
                                            if (sourceHost.isNotBlank()) {
                                                append(sourceHost)
                                                append(" • ")
                                            }
                                            append(
                                                when {
                                                    !item.localUri.isNullOrBlank() && item.localUri.startsWith("Downloads/") -> item.localUri
                                                    !item.localUri.isNullOrBlank() -> "Downloads/NexaSearch"
                                                    else -> "Downloads/NexaSearch"
                                                }
                                            )
                                        }
                                        Text(
                                            text = locationLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        when (item.status) {
                                            DownloadEntity.STATUS_RUNNING -> {
                                                IconButton(
                                                    onClick = { onPause(item) },
                                                    modifier = Modifier.testTag("download_pause_${item.id}")
                                                ) {
                                                    Icon(Icons.Default.Pause, contentDescription = "Пауза")
                                                }
                                                IconButton(onClick = { onCancel(item) }) {
                                                    Icon(Icons.Default.Cancel, contentDescription = "Отменить")
                                                }
                                            }
                                            DownloadEntity.STATUS_PAUSED -> {
                                                IconButton(
                                                    onClick = { onResume(item) },
                                                    modifier = Modifier.testTag("download_resume_${item.id}")
                                                ) {
                                                    Icon(Icons.Default.PlayArrow, contentDescription = "Возобновить")
                                                }
                                                IconButton(onClick = { onCancel(item) }) {
                                                    Icon(Icons.Default.Cancel, contentDescription = "Отменить")
                                                }
                                            }
                                            DownloadEntity.STATUS_FAILED, DownloadEntity.STATUS_CANCELLED -> {
                                                IconButton(onClick = { onRetry(item) }) {
                                                    Icon(Icons.Default.Refresh, contentDescription = "Повторить")
                                                }
                                                IconButton(onClick = { onDelete(item) }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Удалить")
                                                }
                                            }
                                            else -> {
                                                IconButton(
                                                    onClick = {
                                                        val local = item.localUri
                                                        val shareIntent = if (!local.isNullOrBlank() && local.startsWith("content://")) {
                                                            Intent(Intent.ACTION_SEND).apply {
                                                                type = item.mimeType.ifBlank { "*/*" }
                                                                putExtra(Intent.EXTRA_STREAM, Uri.parse(local))
                                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                            }
                                                        } else {
                                                            Intent(Intent.ACTION_SEND).apply {
                                                                type = "text/plain"
                                                                putExtra(Intent.EXTRA_TEXT, item.url)
                                                            }
                                                        }
                                                        runCatching {
                                                            context.startActivity(Intent.createChooser(shareIntent, "Поделиться файлом"))
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("download_share_${item.id}")
                                                ) {
                                                    Icon(Icons.Default.Share, contentDescription = "Поделиться")
                                                }
                                                IconButton(onClick = { onDelete(item) }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Удалить")
                                                }
                                            }
                                        }
                                    }
                                }

                                if (item.status == DownloadEntity.STATUS_COMPLETED) {
                                    Spacer(Modifier.height(6.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.End,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        TextButton(
                                            onClick = { onOpenItem(item) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("download_open_${item.id}")
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text("Открыть")
                                        }
                                    }
                                }

                                if (item.status == DownloadEntity.STATUS_RUNNING || item.status == DownloadEntity.STATUS_PAUSED) {
                                    Spacer(Modifier.height(8.dp))
                                    val progress = if (item.totalBytes > 0) {
                                        (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else null
                                    if (progress != null) {
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
