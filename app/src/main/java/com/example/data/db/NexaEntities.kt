package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "tabs")
data class TabEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val isPrivate: Boolean,
    val position: Int,
    val thumbnailPath: String? = null,
    val lastAccessed: Long = System.currentTimeMillis(),
    val groupName: String? = null
)

@Entity(tableName = "quick_links")
data class QuickLinkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val position: Int,
    val isPinned: Boolean = true,
    val customIconColor: Long = 0L
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val folder: String = "Общие",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "search_queries")
data class SearchQueryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val query: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val systemDownloadId: Long = -1L,
    val fileName: String,
    val url: String,
    val mimeType: String,
    val localUri: String? = null,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val status: String = STATUS_RUNNING,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val STATUS_RUNNING = "RUNNING"
        const val STATUS_PAUSED = "PAUSED"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_CANCELLED = "CANCELLED"
    }
}

@Entity(tableName = "offline_pages")
data class OfflinePageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val filePath: String,
    val sizeBytes: Long = 0L,
    val savedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "site_permissions")
data class SitePermissionEntity(
    @PrimaryKey val host: String,
    val geolocation: Int = STATE_ASK,
    val camera: Int = STATE_ASK,
    val microphone: Int = STATE_ASK,
    val notifications: Int = STATE_ASK,
    val javascript: Boolean = true,
    val cookiesAllowed: Boolean = true,
    val popupsBlocked: Boolean = true,
    val autoplayAllowed: Boolean = true,
    val desktopMode: Boolean? = null,
    val adBlockDisabled: Boolean = false
) {
    companion object {
        const val STATE_ASK = 0
        const val STATE_ALLOW = 1
        const val STATE_BLOCK = 2
    }
}

@Entity(
    tableName = "saved_credentials",
    indices = [Index(value = ["host", "username"], unique = true)]
)
data class SavedCredentialEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val host: String,
    val originUrl: String,
    val username: String,
    val encryptedPassword: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "extensions",
    indices = [Index(value = ["extensionKey"], unique = true)]
)
data class ExtensionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val extensionKey: String,
    val name: String,
    val version: String = "1.0",
    val description: String = "",
    val sourceType: String = SOURCE_BUILTIN,
    val isEnabled: Boolean = true,
    val matchPatternsJson: String = "[\"<all_urls>\"]",
    val excludePatternsJson: String = "[]",
    val scriptContent: String = "",
    val cssContent: String = "",
    val runAt: String = RUN_AT_END,
    val installedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val SOURCE_BUILTIN = "BUILTIN"
        const val SOURCE_CRX = "CRX_DESKTOP"
        const val SOURCE_ZIP = "ZIP_DESKTOP"
        const val SOURCE_USERSCRIPT = "USERSCRIPT"
        const val RUN_AT_START = "document_start"
        const val RUN_AT_END = "document_end"
    }
}

