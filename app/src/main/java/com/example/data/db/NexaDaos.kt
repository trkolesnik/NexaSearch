package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TabDao {
    @Query("SELECT * FROM tabs WHERE isPrivate = 0 ORDER BY position ASC")
    fun observeNormalTabs(): Flow<List<TabEntity>>

    @Query("SELECT * FROM tabs WHERE isPrivate = 0 ORDER BY position ASC")
    suspend fun getNormalTabsOnce(): List<TabEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tab: TabEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tabs: List<TabEntity>)

    @Query("DELETE FROM tabs WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tabs WHERE isPrivate = 0")
    suspend fun deleteAllNormal()
}

@Dao
interface QuickLinkDao {
    @Query("SELECT * FROM quick_links ORDER BY position ASC")
    fun observeAll(): Flow<List<QuickLinkEntity>>

    @Query("SELECT COUNT(*) FROM quick_links")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(link: QuickLinkEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(links: List<QuickLinkEntity>)

    @Update
    suspend fun update(link: QuickLinkEntity)

    @Update
    suspend fun updateAll(links: List<QuickLinkEntity>)

    @Query("DELETE FROM quick_links WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT DISTINCT folder FROM bookmarks ORDER BY folder ASC")
    fun observeFolders(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE url = :url)")
    fun observeIsBookmarked(url: String): Flow<Boolean>

    @Query("SELECT * FROM bookmarks WHERE url = :url LIMIT 1")
    suspend fun findByUrl(url: String): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Update
    suspend fun update(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("DELETE FROM bookmarks")
    suspend fun clearAll()
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 500")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE url != '' GROUP BY url ORDER BY MAX(visitedAt) DESC LIMIT 8")
    fun observeRecentUnique(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' ORDER BY visitedAt DESC LIMIT 50")
    suspend fun search(query: String): List<HistoryEntity>

    @Insert
    suspend fun insert(entry: HistoryEntity)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("DELETE FROM history WHERE visitedAt >= :sinceTimestamp")
    suspend fun deleteSince(sinceTimestamp: Long)

    @Query("DELETE FROM history")
    suspend fun clearAll()
}

@Dao
interface SearchQueryDao {
    @Query("SELECT * FROM search_queries ORDER BY timestamp DESC LIMIT 30")
    fun observeRecent(): Flow<List<SearchQueryEntity>>

    @Query("SELECT * FROM search_queries WHERE query LIKE '%' || :prefix || '%' ORDER BY timestamp DESC LIMIT 8")
    suspend fun search(prefix: String): List<SearchQueryEntity>

    @Query("DELETE FROM search_queries WHERE query = :query")
    suspend fun deleteByQuery(query: String)

    @Insert
    suspend fun insert(entity: SearchQueryEntity)

    @Query("DELETE FROM search_queries")
    suspend fun clearAll()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status = 'RUNNING'")
    suspend fun getRunningOnce(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(download: DownloadEntity): Long

    @Update
    suspend fun update(download: DownloadEntity)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloads")
    suspend fun clearAll()
}

@Dao
interface OfflinePageDao {
    @Query("SELECT * FROM offline_pages ORDER BY savedAt DESC")
    fun observeAll(): Flow<List<OfflinePageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(page: OfflinePageEntity): Long

    @Query("DELETE FROM offline_pages WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM offline_pages")
    suspend fun clearAll()
}

@Dao
interface SitePermissionDao {
    @Query("SELECT * FROM site_permissions ORDER BY host ASC")
    fun observeAll(): Flow<List<SitePermissionEntity>>

    @Query("SELECT * FROM site_permissions WHERE host = :host LIMIT 1")
    suspend fun getByHost(host: String): SitePermissionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(permission: SitePermissionEntity)

    @Query("DELETE FROM site_permissions WHERE host = :host")
    suspend fun deleteByHost(host: String)

    @Query("DELETE FROM site_permissions")
    suspend fun clearAll()
}

@Dao
interface CredentialDao {
    @Query("SELECT * FROM saved_credentials ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<SavedCredentialEntity>>

    @Query("SELECT * FROM saved_credentials ORDER BY updatedAt DESC")
    suspend fun getAllOnce(): List<SavedCredentialEntity>

    @Query("SELECT * FROM saved_credentials WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SavedCredentialEntity?

    @Query("SELECT * FROM saved_credentials WHERE host = :host AND username = :username LIMIT 1")
    suspend fun findExact(host: String, username: String): SavedCredentialEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(credential: SavedCredentialEntity): Long

    @Query("DELETE FROM saved_credentials WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM saved_credentials")
    suspend fun clearAll()
}

@Dao
interface ExtensionDao {
    @Query("SELECT * FROM extensions ORDER BY CASE WHEN sourceType = 'BUILTIN' THEN 1 ELSE 0 END ASC, installedAt DESC")
    fun observeAll(): Flow<List<ExtensionEntity>>

    @Query("SELECT * FROM extensions")
    suspend fun getAllOnce(): List<ExtensionEntity>

    @Query("SELECT * FROM extensions WHERE extensionKey = :key LIMIT 1")
    suspend fun getByKey(key: String): ExtensionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(extension: ExtensionEntity): Long

    @Query("UPDATE extensions SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM extensions WHERE id = :id")
    suspend fun deleteById(id: Long)
}

