package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TabEntity::class,
        QuickLinkEntity::class,
        BookmarkEntity::class,
        HistoryEntity::class,
        SearchQueryEntity::class,
        DownloadEntity::class,
        OfflinePageEntity::class,
        SitePermissionEntity::class,
        SavedCredentialEntity::class,
        ExtensionEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class NexaDatabase : RoomDatabase() {
    abstract fun tabDao(): TabDao
    abstract fun quickLinkDao(): QuickLinkDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun searchQueryDao(): SearchQueryDao
    abstract fun downloadDao(): DownloadDao
    abstract fun offlinePageDao(): OfflinePageDao
    abstract fun sitePermissionDao(): SitePermissionDao
    abstract fun credentialDao(): CredentialDao
    abstract fun extensionDao(): ExtensionDao

    companion object {
        @Volatile
        private var INSTANCE: NexaDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE quick_links ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE quick_links ADD COLUMN customIconColor INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE site_permissions ADD COLUMN cookiesAllowed INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE site_permissions ADD COLUMN popupsBlocked INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE site_permissions ADD COLUMN autoplayAllowed INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE site_permissions ADD COLUMN desktopMode INTEGER")
                db.execSQL("ALTER TABLE site_permissions ADD COLUMN adBlockDisabled INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tabs ADD COLUMN groupName TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_credentials` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `host` TEXT NOT NULL,
                        `originUrl` TEXT NOT NULL,
                        `username` TEXT NOT NULL,
                        `encryptedPassword` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_saved_credentials_host_username` ON `saved_credentials` (`host`, `username`)"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `extensions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `extensionKey` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `version` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `matchPatternsJson` TEXT NOT NULL,
                        `excludePatternsJson` TEXT NOT NULL,
                        `scriptContent` TEXT NOT NULL,
                        `cssContent` TEXT NOT NULL,
                        `runAt` TEXT NOT NULL,
                        `installedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_extensions_extensionKey` ON `extensions` (`extensionKey`)"
                )
            }
        }

        fun getInstance(context: Context): NexaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NexaDatabase::class.java,
                    "nexasearch_browser.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
