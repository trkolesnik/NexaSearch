package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.webkit.WebView
import com.example.data.db.NexaDatabase
import com.example.data.db.QuickLinkEntity
import com.example.data.prefs.SettingsManager
import com.example.manager.AdBlockManager
import com.example.manager.DownloadManagerHelper
import com.example.manager.ExtensionManager
import com.example.manager.GoogleAuthManager
import com.example.manager.PasswordCryptoHelper
import com.example.manager.PasswordManager
import com.example.manager.PrivacyManager
import com.example.manager.SearchManager
import com.example.manager.TranslationManager
import com.example.vpn.NexaVpnManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NexaApplication : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: NexaDatabase
        private set
    lateinit var settingsManager: SettingsManager
        private set
    lateinit var searchManager: SearchManager
        private set
    lateinit var privacyManager: PrivacyManager
        private set
    lateinit var downloadHelper: DownloadManagerHelper
        private set
    lateinit var adBlockManager: AdBlockManager
        private set
    lateinit var translationManager: TranslationManager
        private set
    lateinit var passwordCryptoHelper: PasswordCryptoHelper
        private set
    lateinit var passwordManager: PasswordManager
        private set
    lateinit var extensionManager: ExtensionManager
        private set
    lateinit var vpnManager: NexaVpnManager
        private set
    lateinit var googleAuthManager: GoogleAuthManager
        private set

    override fun onCreate() {
        runCatching { WebView.enableSlowWholeDocumentDraw() }
        super.onCreate()
        database = NexaDatabase.getInstance(this)
        settingsManager = SettingsManager(this)
        searchManager = SearchManager(database.historyDao(), database.bookmarkDao(), database.searchQueryDao())
        privacyManager = PrivacyManager(this, database)
        downloadHelper = DownloadManagerHelper(this, database.downloadDao(), settingsManager)
        adBlockManager = AdBlockManager(this)
        translationManager = TranslationManager()
        passwordCryptoHelper = PasswordCryptoHelper(this)
        passwordManager = PasswordManager(database.credentialDao(), passwordCryptoHelper)
        extensionManager = ExtensionManager(this, database.extensionDao())
        vpnManager = NexaVpnManager(this, passwordCryptoHelper)
        googleAuthManager = GoogleAuthManager(this, passwordCryptoHelper)

        createNotificationChannels()
        seedInitialQuickLinksIfNeeded()
        applicationScope.launch {
            extensionManager.seedBuiltInExtensionsIfNeeded()
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_DOWNLOADS,
                getString(R.string.download_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.download_channel_desc)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun seedInitialQuickLinksIfNeeded() {
        applicationScope.launch {
            val quickLinkDao = database.quickLinkDao()
            if (quickLinkDao.count() == 0) {
                quickLinkDao.insertAll(
                    listOf(
                        QuickLinkEntity(title = "Google", url = "https://www.google.com", position = 0),
                        QuickLinkEntity(title = "Яндекс", url = "https://ya.ru", position = 1),
                        QuickLinkEntity(title = "YouTube", url = "https://m.youtube.com", position = 2),
                        QuickLinkEntity(title = "Википедия", url = "https://ru.wikipedia.org", position = 3),
                        QuickLinkEntity(title = "GitHub", url = "https://github.com", position = 4),
                        QuickLinkEntity(title = "Habr", url = "https://habr.com", position = 5)
                    )
                )
            }
        }
    }

    companion object {
        const val CHANNEL_DOWNLOADS = "nexa_downloads_channel"
    }
}
