package com.example

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.BookmarkEntity
import com.example.data.db.DownloadEntity
import com.example.data.db.ExtensionEntity
import com.example.data.db.HistoryEntity
import com.example.data.db.NexaDatabase
import com.example.data.db.QuickLinkEntity
import com.example.data.db.SavedCredentialEntity
import com.example.data.db.SitePermissionEntity
import com.example.data.db.TabEntity
import com.example.data.prefs.SearchEngine
import com.example.data.prefs.SettingsManager
import com.example.manager.AdBlockManager
import com.example.manager.WebViewPasskeyDiagnostics
import com.example.manager.WebViewPasskeyHelper
import com.example.manager.AdBlockStats
import com.example.manager.BlockedCategory
import com.example.manager.BlockedRequestEntry
import com.example.manager.BookmarkExchangeHelper
import com.example.manager.DownloadManagerHelper
import com.example.manager.ExtensionManager
import com.example.manager.PasswordCryptoHelper
import com.example.manager.PasswordManager
import com.example.manager.PrivacyManager
import com.example.manager.QrContentType
import com.example.manager.QrDecoderHelper
import com.example.manager.SearchManager
import com.example.manager.SearchSuggestion
import com.example.manager.SuggestionSource
import com.example.manager.TranslationLanguage
import com.example.manager.TranslationManager
import com.example.manager.WebAppInstallHelper
import com.example.manager.WebViewPoolManager
import com.example.ui.browser.NexaWebScripts
import com.example.ui.viewmodel.ChromeScrollVisibilityTracker
import com.example.ui.components.AutofillSuggestionBar
import com.example.ui.components.LanguagePickerDialog
import com.example.ui.components.NexaBottomBar
import com.example.ui.components.NexaBrowserMenuSheet
import com.example.ui.components.NexaIslandBar
import com.example.ui.components.NexaKeyboardOmniboxOverlay
import com.example.ui.components.NexaTabCounterButton
import com.example.ui.components.TranslationControlBar
import com.example.ui.model.AppDestination
import com.example.ui.model.AutofillSuggestion
import com.example.ui.model.BrowserTab
import com.example.ui.model.NexaIslandState
import com.example.ui.model.TranslationState
import com.example.ui.screens.BlockedRequestsDialog
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.ExtensionsScreen
import com.example.ui.screens.PasswordsScreen
import com.example.ui.theme.NexaSearchTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.BrowserViewModel
import com.example.vpn.AwgConfigParser
import com.example.vpn.NexaVpnManager
import com.example.vpn.VpnScreen
import com.example.vpn.VpnStatus
import com.example.vpn.VpnUiState
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.robolectric.Robolectric
import org.robolectric.shadows.ShadowSystemClock
import java.io.ByteArrayOutputStream
import java.time.Duration
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NexaBrowserUnitTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: NexaDatabase
    private lateinit var searchManager: SearchManager
    private lateinit var privacyManager: PrivacyManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, NexaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        searchManager = SearchManager(db.historyDao(), db.bookmarkDao(), db.searchQueryDao())
        privacyManager = PrivacyManager(context, db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `search manager distinguishes urls and queries`() {
        assertTrue(searchManager.isLikelyUrl("https://google.com"))
        assertTrue(searchManager.isLikelyUrl("yandex.ru"))
        assertTrue(searchManager.isLikelyUrl("192.168.1.1"))
        assertTrue(searchManager.isLikelyUrl("localhost:8080"))
        assertFalse(searchManager.isLikelyUrl("погода в москве"))
        assertFalse(searchManager.isLikelyUrl("android browser kotlin"))
    }

    @Test
    fun `search manager builds correct engine urls custom template and https upgrade`() {
        val (url1, isUrl1) = searchManager.resolveInputToUrl("habr.com", SearchEngine.GOOGLE)
        assertTrue(isUrl1)
        assertEquals("https://habr.com", url1)

        val (url2, isUrl2) = searchManager.resolveInputToUrl("http://example.com", SearchEngine.GOOGLE, httpsUpgrade = true)
        assertTrue(isUrl2)
        assertEquals("https://example.com", url2)

        val (searchUrl, isUrl3) = searchManager.resolveInputToUrl("kotlin compose", SearchEngine.YANDEX)
        assertFalse(isUrl3)
        assertEquals("https://yandex.ru/search/?text=kotlin+compose", searchUrl)

        val (customUrl, isUrl4) = searchManager.resolveInputToUrl(
            rawInput = "privacy browser",
            engine = SearchEngine.CUSTOM,
            customSearchUrlTemplate = "https://www.startpage.com/sp/search?query=%s"
        )
        assertFalse(isUrl4)
        assertEquals("https://www.startpage.com/sp/search?query=privacy+browser", customUrl)
    }

    @Test
    fun `search manager parses opensearch suggestions json`() {
        val json = """["kot",["kotlin","kotlin coroutines","kotlin multiplatform"]]"""
        val parsed = searchManager.parseOpenSearchSuggestions(json)
        assertEquals(listOf("kotlin", "kotlin coroutines", "kotlin multiplatform"), parsed)
    }

    @Test
    fun `privacy manager flags phishing and allows safe domains`() {
        assertTrue(privacyManager.evaluateUrlSafety("https://sberbank-bonus-verify.ru/login").isSuspicious)
        assertTrue(privacyManager.evaluateUrlSafety("https://user:pass@example.com").isSuspicious)
        assertFalse(privacyManager.evaluateUrlSafety("https://ru.wikipedia.org/wiki/Android").isSuspicious)
    }

    @Test
    fun `room database stores tabs with groupName bookmarks pinned quick links and history`() = runBlocking {
        db.tabDao().upsert(
            TabEntity(
                id = "t1",
                url = "https://habr.com",
                title = "Habr",
                isPrivate = false,
                position = 0,
                groupName = "Работа"
            )
        )
        val storedTabs = db.tabDao().getNormalTabsOnce()
        assertEquals(1, storedTabs.size)
        assertEquals("Работа", storedTabs.first().groupName)

        db.quickLinkDao().insert(
            QuickLinkEntity(
                title = "GitHub",
                url = "https://github.com",
                position = 0,
                isPinned = true,
                customIconColor = 0xFF4F46E5L
            )
        )
        val links = db.quickLinkDao().observeAll().first()
        assertEquals(1, links.size)
        assertTrue(links.first().isPinned)
        assertEquals(0xFF4F46E5L, links.first().customIconColor)

        db.bookmarkDao().insert(BookmarkEntity(title = "Wiki", url = "https://ru.wikipedia.org", folder = "Обучение"))
        assertEquals(listOf("Обучение"), db.bookmarkDao().observeFolders().first())

        db.historyDao().insert(HistoryEntity(title = "Google", url = "https://www.google.com"))
        assertEquals(1, db.historyDao().observeAll().first().size)
    }

    @Test
    fun `qr decoder helper decodes multiple qr codes from a single bitmap`() {
        val qr1 = renderQrBitmap("https://yandex.ru", 240)
        val qr2 = renderQrBitmap("https://habr.com", 240)
        val combined = Bitmap.createBitmap(640, 320, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(combined)
        canvas.drawColor(AndroidColor.WHITE)
        canvas.drawBitmap(qr1, 30f, 40f, null)
        canvas.drawBitmap(qr2, 370f, 40f, null)

        val decoded = QrDecoderHelper.decodeMultipleFromBitmap(combined)
        assertTrue("Expected https://yandex.ru in $decoded", decoded.contains("https://yandex.ru"))
        assertTrue("Expected https://habr.com in $decoded", decoded.contains("https://habr.com"))
    }

    @Test
    fun `incognito mode preserves normal tabs and auto exits when last private tab closes`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>() as NexaApplication
        val vm = BrowserViewModel(app)
        waitUntil { vm.activeTab.value != null }

        vm.createNewTab(isPrivate = false, url = "https://habr.com", switchToTab = true)
        waitUntil { vm.activeTab.value?.url == "https://habr.com" }
        val normalTab = vm.activeTab.value
        assertNotNull(normalTab)
        assertFalse(normalTab!!.isPrivate)
        assertEquals("https://habr.com", normalTab.url)

        // Assign group to normal tab and verify it propagates
        vm.assignTabGroup(normalTab.id, "Разработка")
        assertEquals("Разработка", vm.tabs.value.first { it.id == normalTab.id }.groupName)

        // Enter incognito mode
        vm.enterIncognitoMode()
        waitUntil { vm.activeTab.value?.isPrivate == true }
        val privTab = vm.activeTab.value
        assertNotNull(privTab)
        assertTrue(privTab!!.isPrivate)
        assertTrue(vm.tabs.value.any { it.id == normalTab.id && !it.isPrivate })

        // Private tabs must never be written to persistent TabDao
        val persistedTabs = app.database.tabDao().getNormalTabsOnce()
        assertFalse(persistedTabs.any { it.isPrivate })

        // Switch temporarily back to normal mode and back to private
        vm.switchMode(toPrivate = false)
        waitUntil { vm.activeTab.value?.id == normalTab.id }
        assertEquals(normalTab.id, vm.activeTab.value?.id)

        vm.switchMode(toPrivate = true)
        waitUntil { vm.activeTab.value?.id == privTab.id }
        assertEquals(privTab.id, vm.activeTab.value?.id)

        // Closing the last private tab must exit incognito and restore the normal tab
        vm.closeTab(privTab.id)
        waitUntil { vm.tabs.value.none { it.isPrivate } }
        assertFalse(vm.tabs.value.any { it.isPrivate })
        assertEquals(normalTab.id, vm.activeTab.value?.id)
        assertFalse(vm.activeTab.value!!.isPrivate)
    }

    @Test
    fun `adblock manager supports separate ad and tracker toggles and logs blocked requests`() {
        val adBlock = AdBlockManager(context)
        val pageUrl = "https://habr.com/ru/articles/"

        val trackerReq = fakeWebRequest("https://mc.yandex.ru/metrika/tag.js", isMainFrame = false)
        val adReq = fakeWebRequest("https://securepubads.g.doubleclick.net/gampad/ads", isMainFrame = false)

        // Only tracker protection enabled -> blocks tracker, allows ad
        assertTrue(adBlock.shouldBlockRequest(pageUrl, trackerReq, adBlockEnabled = false, trackerProtectionEnabled = true))
        assertFalse(adBlock.shouldBlockRequest(pageUrl, adReq, adBlockEnabled = false, trackerProtectionEnabled = true))

        // Only adblock enabled -> blocks ad, allows tracker
        assertFalse(adBlock.shouldBlockRequest(pageUrl, trackerReq, adBlockEnabled = true, trackerProtectionEnabled = false))
        assertTrue(adBlock.shouldBlockRequest(pageUrl, adReq, adBlockEnabled = true, trackerProtectionEnabled = false))

        // Intercept records categorized entries in blockedLog
        val interceptedAd = adBlock.interceptRequest(pageUrl, adReq, adBlockEnabled = true, trackerProtectionEnabled = true)
        val interceptedTr = adBlock.interceptRequest(pageUrl, trackerReq, adBlockEnabled = true, trackerProtectionEnabled = true)
        assertNotNull(interceptedAd)
        assertNotNull(interceptedTr)
        assertEquals(2, adBlock.blockedLog.value.size)
        assertEquals(BlockedCategory.TRACKER, adBlock.blockedLog.value[0].category)
        assertEquals(BlockedCategory.AD, adBlock.blockedLog.value[1].category)

        adBlock.clearBlockedLog()
        assertTrue(adBlock.blockedLog.value.isEmpty())

        // Never blocks main frame, Yandex SmartCaptcha, or Google Auth
        val mainFrameReq = fakeWebRequest("https://doubleclick.net/", isMainFrame = true)
        assertFalse(adBlock.shouldBlockRequest(pageUrl, mainFrameReq, enabled = true))
        val captchaReq = fakeWebRequest("https://smartcaptcha.yandexcloud.net/captcha.js", isMainFrame = false)
        val authReq = fakeWebRequest("https://accounts.google.com/gsi/client", isMainFrame = false)
        assertFalse(adBlock.shouldBlockRequest(pageUrl, captchaReq, enabled = true))
        assertFalse(adBlock.shouldBlockRequest(pageUrl, authReq, enabled = true))

        // Site exemption disables blocking for that host
        adBlock.setExemptHosts(setOf("habr.com"))
        assertFalse(adBlock.shouldBlockRequest(pageUrl, trackerReq, enabled = true))

        // Parses EasyList & host file formats
        val parsed = adBlock.parseEasyListAndHostRules(
            """
            ! EasyList comment
            ||ads.example-tracker.org^
            0.0.0.0 telemetry.sample.net
            @@||allowlist.example.org^
            ||smartcaptcha.yandexcloud.net^
            """.trimIndent()
        )
        assertTrue(parsed.contains("ads.example-tracker.org"))
        assertTrue(parsed.contains("telemetry.sample.net"))
        assertFalse(parsed.contains("smartcaptcha.yandexcloud.net"))
    }

    @Test
    fun `qr decoder helper parses urls wifi contacts plain text and blocks unsafe schemes`() {
        val urlParsed = QrDecoderHelper.parseQrContent("https://www.habr.com/ru/articles/12345/?utm_source=test")
        assertEquals(QrContentType.URL, urlParsed.type)
        assertEquals("habr.com", urlParsed.title)
        assertNotNull(urlParsed.openUrl)

        val wifiParsed = QrDecoderHelper.parseQrContent("WIFI:T:WPA;S:NexaOffice;P:SuperSecret123;;")
        assertEquals(QrContentType.WIFI, wifiParsed.type)
        assertEquals("NexaOffice", wifiParsed.wifiSsid)
        assertTrue(wifiParsed.wifiPasswordMasked)
        assertFalse(wifiParsed.displayPreview.contains("SuperSecret123"))
        assertNull(wifiParsed.openUrl)

        val contactParsed = QrDecoderHelper.parseQrContent("BEGIN:VCARD\nFN:Алексей Иванов\nTEL:+79991234567\nEND:VCARD")
        assertEquals(QrContentType.CONTACT, contactParsed.type)
        assertEquals("Алексей Иванов", contactParsed.title)
        assertNull(contactParsed.openUrl)

        val textParsed = QrDecoderHelper.parseQrContent("Заметка без ссылки 12345")
        assertEquals(QrContentType.PLAIN_TEXT, textParsed.type)
        assertNull(textParsed.openUrl)

        val unknownScheme = QrDecoderHelper.parseQrContent("intent://scan/#Intent;scheme=zxing;end")
        assertEquals(QrContentType.UNKNOWN_SCHEME, unknownScheme.type)
        assertTrue(unknownScheme.isUnknownSchemeWarning)
        assertNull(unknownScheme.openUrl)
    }

    @Test
    fun `translation manager parses translated segments and source language labels`() {
        val manager = TranslationManager()
        val mockJson = """[[["Привет, ", "Hello, "],["мир!", "world!"]], null, "en"]"""
        val (srcLang, translated) = manager.parseTranslateResponse(mockJson)
        assertEquals("en", srcLang)
        assertEquals("Привет, мир!", translated)
        assertEquals("Автоопределение", TranslationLanguage.labelForSource("auto"))
        assertEquals("Английский", TranslationLanguage.labelForSource("en"))
    }

    @Test
    fun `room persists per-site settings overrides`() = runBlocking {
        db.sitePermissionDao().upsert(
            SitePermissionEntity(
                host = "example.org",
                javascript = false,
                cookiesAllowed = false,
                popupsBlocked = false,
                autoplayAllowed = false,
                desktopMode = true,
                adBlockDisabled = true
            )
        )
        val loaded = db.sitePermissionDao().getByHost("example.org")
        assertNotNull(loaded)
        assertFalse(loaded!!.javascript)
        assertFalse(loaded.cookiesAllowed)
        assertFalse(loaded.popupsBlocked)
        assertFalse(loaded.autoplayAllowed)
        assertEquals(true, loaded.desktopMode)
        assertTrue(loaded.adBlockDisabled)
    }

    @Test
    fun `tab counter button is strictly square displays exact number and caps over 99`() {
        var clicked = false
        composeTestRule.setContent {
            NexaSearchTheme {
                NexaTabCounterButton(count = 142, isPrivate = false, onClick = { clicked = true })
            }
        }
        composeTestRule.waitForIdle()
        val squareBounds = composeTestRule
            .onNodeWithTag("tab_counter_square_box", useUnmergedTree = true)
            .getBoundsInRoot()
        assertEquals(squareBounds.width.value, squareBounds.height.value, 0.25f)
        composeTestRule.onNodeWithText("99+", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tabs_button").performClick()
        assertTrue(clicked)
    }

    @Test
    fun `password crypto helper and password manager encrypt store and match subdomains safely`() = runBlocking {
        val crypto = PasswordCryptoHelper(context)
        val manager = PasswordManager(db.credentialDao(), crypto)

        val secret = "Пароль_2026!#%"
        val encrypted = crypto.encrypt(secret)
        assertTrue(encrypted.startsWith("v1:"))
        assertNotEquals(secret, encrypted)
        assertEquals(secret, crypto.decrypt(encrypted))

        manager.saveOrUpdate(
            hostOrUrl = "https://www.github.com/login",
            originUrl = "https://github.com/login",
            username = "dev_user",
            plainPassword = secret
        )

        // Exact & subdomain match should return decrypted credential
        val subMatch = manager.findMatchingForUrl("https://auth.github.com/oauth")
        assertEquals(1, subMatch.size)
        assertEquals("dev_user", subMatch.first().username)
        assertEquals(secret, subMatch.first().password)

        // Lookalike suffix must NOT match
        assertTrue(manager.findMatchingForUrl("https://notgithub.com/login").isEmpty())

        // Upsert updates existing (host, username) without duplicates
        manager.saveOrUpdate(
            hostOrUrl = "github.com",
            originUrl = "https://github.com/login",
            username = "dev_user",
            plainPassword = "UpdatedPassword!"
        )
        val updated = manager.findExactDecrypted("github.com", "dev_user")
        assertNotNull(updated)
        assertEquals("UpdatedPassword!", updated!!.password)
        assertEquals(1, db.credentialDao().getAllOnce().size)

        manager.clearAll()
        assertTrue(db.credentialDao().getAllOnce().isEmpty())
    }

    @Test
    fun `viewmodel defaults web theme to system blocks incognito password saving and manages destination backstack`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>() as NexaApplication
        app.passwordManager.clearAll()
        val vm = BrowserViewModel(app)
        waitUntil { vm.activeTab.value != null }

        // Appearance supports strictly Light, Dark, and System default (SYSTEM)
        assertEquals(listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK), ThemeMode.entries)
        assertEquals(ThemeMode.SYSTEM, vm.settings.value.themeMode)

        // Destination backstack: BROWSER -> SETTINGS -> PASSWORDS -> SETTINGS -> BROWSER
        vm.navigateTo(AppDestination.SETTINGS)
        assertEquals(AppDestination.SETTINGS, vm.destination.value)
        vm.navigateTo(AppDestination.PASSWORDS)
        assertEquals(AppDestination.PASSWORDS, vm.destination.value)
        vm.navigateBackDestination()
        assertEquals(AppDestination.SETTINGS, vm.destination.value)
        vm.navigateBackDestination()
        assertEquals(AppDestination.BROWSER, vm.destination.value)
        vm.navigateBackDestination()
        assertEquals(AppDestination.BROWSER, vm.destination.value)

        // Incognito tab must NEVER prompt or save credentials
        vm.enterIncognitoMode()
        waitUntil { vm.activeTab.value?.isPrivate == true }
        val privateTabId = vm.activeTab.value!!.id
        vm.onCredentialsSubmitted(
            tabId = privateTabId,
            rawUsername = "ghost_user",
            rawPassword = "GhostPassword1",
            originUrl = "https://example.org/login"
        )
        waitUntil(300L) { false }
        assertNull(vm.savePasswordPrompt.value)
        assertTrue(app.passwordManager.findMatchingForUrl("https://example.org").isEmpty())

        // Normal tab prompts, persists encrypted password, and ignores unchanged resubmit
        vm.createNewTab(isPrivate = false, url = "https://example.org/login", switchToTab = true)
        waitUntil { vm.activeTab.value?.isPrivate == false && vm.activeTab.value?.url == "https://example.org/login" }
        val normalTabId = vm.activeTab.value!!.id

        vm.onCredentialsSubmitted(
            tabId = normalTabId,
            rawUsername = "alice@example.org",
            rawPassword = "StrongPassword42",
            originUrl = "https://example.org/login"
        )
        waitUntil { vm.savePasswordPrompt.value != null }
        val prompt = vm.savePasswordPrompt.value!!
        assertEquals("example.org", prompt.host)
        assertFalse(prompt.isUpdate)

        vm.savePasswordFromPrompt(prompt.host, prompt.originUrl, prompt.username, prompt.password)
        waitUntil {
            vm.savePasswordPrompt.value == null &&
                runBlocking { app.database.credentialDao().getAllOnce().isNotEmpty() }
        }
        val saved = app.passwordManager.findExactDecrypted("example.org", "alice@example.org")
        assertNotNull(saved)
        assertEquals("StrongPassword42", saved!!.password)

        // Identical resubmission should not prompt again
        vm.onCredentialsSubmitted(
            tabId = normalTabId,
            rawUsername = "alice@example.org",
            rawPassword = "StrongPassword42",
            originUrl = "https://example.org/login"
        )
        waitUntil(300L) { false }
        assertNull(vm.savePasswordPrompt.value)

        app.passwordManager.clearAll()
    }

    @Test
    fun `passwords screen displays entries toggles visibility and filters by query`() {
        val crypto = PasswordCryptoHelper(context)
        val cred1 = SavedCredentialEntity(
            id = 10L,
            host = "github.com",
            originUrl = "https://github.com/login",
            username = "octocat",
            encryptedPassword = crypto.encrypt("OctoSecret99")
        )
        val cred2 = SavedCredentialEntity(
            id = 11L,
            host = "habr.com",
            originUrl = "https://habr.com/auth",
            username = "reader42",
            encryptedPassword = crypto.encrypt("HabrPass123")
        )
        val manager = PasswordManager(db.credentialDao(), crypto)

        composeTestRule.setContent {
            NexaSearchTheme {
                PasswordsScreen(
                    credentials = listOf(cred1, cred2),
                    decryptPassword = { manager.decrypt(it) },
                    onBack = {},
                    onSaveCredential = { _, _, _, _ -> },
                    onDeleteCredential = {},
                    onCopiedNotice = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("password_card_10").assertIsDisplayed()
        composeTestRule.onNodeWithTag("password_card_11").assertIsDisplayed()
        composeTestRule.onNodeWithText("OctoSecret99").assertDoesNotExist()

        composeTestRule.onNodeWithTag("toggle_password_visibility_10").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("OctoSecret99").assertIsDisplayed()

        composeTestRule.onNodeWithTag("passwords_search_input").performTextInput("habr")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("password_card_11").assertIsDisplayed()
        composeTestRule.onNodeWithTag("password_card_10").assertDoesNotExist()
    }

    @Test
    fun `autofill suggestion bar renders matching credentials and invokes callback`() {
        var selectedId = -1L
        composeTestRule.setContent {
            NexaSearchTheme {
                AutofillSuggestionBar(
                    suggestions = listOf(
                        AutofillSuggestion(id = 77L, host = "github.com", username = "octocat@dev.io")
                    ),
                    onSelect = { selectedId = it },
                    onOpenPasswords = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("autofill_suggestion_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("autofill_chip_77").performClick()
        assertEquals(77L, selectedId)
    }

    @Test
    fun `home button triggers on first click and goHome preserves current website tab while switching to start page`() = runBlocking {
        var homeClicks = 0
        composeTestRule.setContent {
            NexaSearchTheme {
                NexaBottomBar(
                    visible = true,
                    canGoBack = true,
                    canGoForward = false,
                    tabCount = 1,
                    isPrivate = false,
                    onBack = {},
                    onForward = {},
                    onHome = { homeClicks++ },
                    onOpenTabs = {},
                    onOpenMenu = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_home_button").performClick()
        assertEquals(1, homeClicks)

        val app = ApplicationProvider.getApplicationContext<Application>() as NexaApplication
        val vm = BrowserViewModel(app)
        waitUntil { vm.activeTab.value != null }

        vm.closeAllTabs(privateOnly = false)
        waitUntil { vm.tabs.value.size == 1 && vm.activeTab.value?.isHomePage == true }

        val firstTabId = vm.activeTab.value!!.id
        vm.loadUrlInTab(firstTabId, "https://habr.com/ru/feed/")
        waitUntil { vm.activeTab.value?.url == "https://habr.com/ru/feed/" }

        // Single call to goHome() preserves the loaded site tab and switches to a Start Page tab
        vm.goHome()
        waitUntil { vm.activeTab.value?.isHomePage == true }
        assertTrue(vm.activeTab.value!!.isHomePage)
        assertFalse(vm.activeTab.value!!.isPrivate)
        assertTrue(vm.tabs.value.any { it.id == firstTabId && it.url == "https://habr.com/ru/feed/" })
        assertEquals(2, vm.tabs.value.size)

        // Same preservation in Incognito mode (switches to a private Start Page tab)
        vm.enterIncognitoMode()
        waitUntil { vm.activeTab.value?.isPrivate == true }
        val privateTabId = vm.activeTab.value!!.id
        vm.loadUrlInTab(privateTabId, "https://example.org/")
        waitUntil { vm.activeTab.value?.url == "https://example.org/" }

        vm.goHome()
        waitUntil { vm.activeTab.value?.isHomePage == true && vm.activeTab.value?.id != privateTabId }
        assertTrue(vm.activeTab.value!!.isPrivate)
        assertTrue(vm.activeTab.value!!.isHomePage)
        assertTrue(vm.tabs.value.any { it.id == privateTabId && it.url == "https://example.org/" && it.isPrivate })
    }

    @Test
    fun `translation control bar triggers swap translate and restore actions`() {
        var swapped = false
        var translated = false
        var restored = false
        composeTestRule.setContent {
            NexaSearchTheme {
                TranslationControlBar(
                    state = TranslationState(
                        isBarVisible = true,
                        isTranslating = false,
                        isTranslated = true,
                        sourceLangCode = "en",
                        targetLangCode = "ru"
                    ),
                    onSelectSourceLang = {},
                    onSelectTargetLang = {},
                    onSwapLanguages = { swapped = true },
                    onTranslate = { translated = true },
                    onShowOriginal = { restored = true },
                    onClose = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("translate_swap_btn").performClick()
        composeTestRule.onNodeWithTag("translate_action_btn").performClick()
        composeTestRule.onNodeWithTag("translate_original_btn").performClick()
        assertTrue(swapped)
        assertTrue(translated)
        assertTrue(restored)
    }

    @Test
    fun `nexa island downloading banner displays filename and cancels download`() {
        var cancelledId = -1L
        composeTestRule.setContent {
            NexaSearchTheme {
                NexaIslandBar(
                    state = NexaIslandState.Downloading(
                        downloadId = 42L,
                        fileName = "nexa_release_build.apk",
                        progressPercent = 65,
                        downloadedBytes = 6_500_000L,
                        totalBytes = 10_000_000L,
                        speedBytesPerSec = 1_200_000L
                    ),
                    onReturnToTab = {},
                    onOpenDownloadsScreen = {},
                    onOpenDownloadFile = {},
                    onCancelDownload = { cancelledId = it },
                    onOpenReader = {},
                    onOpenFindInPage = {},
                    onShare = {},
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nexa_island").assertIsDisplayed()
        composeTestRule.onNodeWithTag("island_downloading_banner", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("nexa_release_build.apk", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("island_cancel_download").performClick()
        assertEquals(42L, cancelledId)
    }

    @Test
    fun `downloads screen filters running paused and completed downloads`() {
        val sampleDownloads = listOf(
            DownloadEntity(
                id = 1L,
                systemDownloadId = -1L,
                fileName = "paused_archive.zip",
                url = "https://example.com/a.zip",
                mimeType = "application/zip",
                totalBytes = 1000L,
                downloadedBytes = 500L,
                status = DownloadEntity.STATUS_PAUSED
            ),
            DownloadEntity(
                id = 2L,
                systemDownloadId = -1L,
                fileName = "finished_doc.pdf",
                url = "https://example.com/b.pdf",
                mimeType = "application/pdf",
                totalBytes = 2000L,
                downloadedBytes = 2000L,
                status = DownloadEntity.STATUS_COMPLETED
            )
        )
        composeTestRule.setContent {
            NexaSearchTheme {
                DownloadsScreen(
                    downloads = sampleDownloads,
                    downloadFolderUri = "",
                    onBack = {},
                    onSelectFolderUri = {},
                    onPause = {},
                    onResume = {},
                    onCancel = {},
                    onRetry = {},
                    onDelete = {},
                    onOpenItem = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("paused_archive.zip").assertIsDisplayed()
        composeTestRule.onNodeWithText("finished_doc.pdf").assertIsDisplayed()

        composeTestRule.onNodeWithTag("download_filter_completed").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("finished_doc.pdf").assertIsDisplayed()
        composeTestRule.onNodeWithText("paused_archive.zip").assertDoesNotExist()
    }

    @Test
    fun `extension manager installs desktop crx3 zip userscripts and builds page scripts`() = runBlocking {
        val manager = ExtensionManager(context, db.extensionDao())
        manager.seedBuiltInExtensionsIfNeeded()
        val builtins = db.extensionDao().observeAll().first()
        assertEquals(5, builtins.size)

        // Chrome Web Store URL ID extraction
        assertEquals(
            "cjpalhdlnbpafiamejdnhcphjbkeiagm",
            manager.extractChromeWebStoreId("https://chromewebstore.google.com/detail/ublock-origin/cjpalhdlnbpafiamejdnhcphjbkeiagm?hl=ru")
        )
        assertNull(manager.extractChromeWebStoreId("https://example.com/plugin.crx"))

        // Build CRX3 package wrapping localized manifest + CSS + JS
        val zipBytes = createZipArchive(
            mapOf(
                "manifest.json" to """
                    {
                      "manifest_version": 3,
                      "name": "__MSG_appName__",
                      "version": "2.4",
                      "description": "Desktop CRX Test",
                      "content_scripts": [
                        {
                          "matches": ["*://*.habr.com/*"],
                          "exclude_matches": ["*://habr.com/admin/*"],
                          "css": ["styles.css"],
                          "js": ["content.js"],
                          "run_at": "document_end"
                        }
                      ]
                    }
                """.trimIndent(),
                "_locales/ru/messages.json" to """{"appName":{"message":"Улучшитель Habr"}}""",
                "styles.css" to "body { letter-spacing: 0.2px; }",
                "content.js" to "window.__habrDesktopExtLoaded = true;"
            )
        )
        val crxHeader = byteArrayOf(0x0A, 0x04, 0x01, 0x02, 0x03, 0x04)
        val crx3Bytes = ByteBuffer.allocate(12 + crxHeader.size + zipBytes.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put("Cr24".toByteArray(Charsets.US_ASCII))
            .putInt(3)
            .putInt(crxHeader.size)
            .put(crxHeader)
            .put(zipBytes)
            .array()

        val crxResult = manager.installFromCrxOrZipBytes("habr_enhancer.crx", crx3Bytes)
        assertTrue(crxResult.isSuccess)
        val installedCrx = crxResult.getOrThrow()
        assertEquals("Улучшитель Habr", installedCrx.name)
        assertEquals(ExtensionEntity.SOURCE_CRX, installedCrx.sourceType)
        assertEquals(ExtensionEntity.RUN_AT_END, installedCrx.runAt)
        assertTrue(installedCrx.cssContent.contains("letter-spacing"))
        assertTrue(installedCrx.scriptContent.contains("window.__habrDesktopExtLoaded = true"))

        // Reject background-only desktop extensions honestly
        val bgOnlyZip = createZipArchive(
            mapOf(
                "manifest.json" to """{"manifest_version":3,"name":"BG Only","version":"1.0","background":{"service_worker":"bg.js"}}""",
                "bg.js" to "console.log('bg');"
            )
        )
        val bgRes = manager.installFromCrxOrZipBytes("bg_only.zip", bgOnlyZip)
        assertTrue(bgRes.isFailure)

        // Userscript installation
        val usResult = manager.installFromUserScript(
            fileName = "dark_helper.user.js",
            rawText = """
                // ==UserScript==
                // @name Auto Scroll Top
                // @version 1.5
                // @match https://example.org/*
                // @run-at document-start
                // ==/UserScript==
                window.__usLoaded = true;
            """.trimIndent()
        )
        assertTrue(usResult.isSuccess)
        val installedUs = usResult.getOrThrow()
        assertEquals("Auto Scroll Top", installedUs.name)
        assertEquals(ExtensionEntity.RUN_AT_START, installedUs.runAt)

        // Injection matching respects matchPatterns & exclude_matches & runAt
        val allExts = db.extensionDao().observeAll().first()
        val habrEndScripts = manager.buildInjectionScripts("https://habr.com/ru/feed/", ExtensionEntity.RUN_AT_END, allExts)
        assertTrue(habrEndScripts.any { it.contains("__habrDesktopExtLoaded") })
        val habrAdminScripts = manager.buildInjectionScripts("https://habr.com/admin/panel", ExtensionEntity.RUN_AT_END, allExts)
        assertFalse(habrAdminScripts.any { it.contains("__habrDesktopExtLoaded") })
        val exampleStartScripts = manager.buildInjectionScripts("https://example.org/test", ExtensionEntity.RUN_AT_START, allExts)
        assertTrue(exampleStartScripts.any { it.contains("__usLoaded") })
    }

    @Test
    fun `extensions screen lists desktop and regular extensions and toggles switch`() {
        var toggled: Pair<String, Boolean>? = null
        val list = listOf(
            ExtensionEntity(
                id = 1L,
                extensionKey = "pkg_test_ext",
                name = "ПК Расширение",
                version = "1.0",
                description = "Из файла .crx",
                sourceType = ExtensionEntity.SOURCE_CRX,
                isEnabled = true
            ),
            ExtensionEntity(
                id = 2L,
                extensionKey = "builtin_cookie_banner_hider",
                name = "Скрытие cookie-баннеров",
                version = "1.2",
                description = "Обычное расширение",
                sourceType = ExtensionEntity.SOURCE_BUILTIN,
                isEnabled = true
            )
        )
        composeTestRule.setContent {
            NexaSearchTheme {
                ExtensionsScreen(
                    extensions = list,
                    isInstalling = false,
                    onBack = {},
                    onToggleExtension = { ext, enabled -> toggled = ext.extensionKey to enabled },
                    onDeleteExtension = {},
                    onInstallFromFileUri = {},
                    onInstallFromUrl = {},
                    onInstallRawScript = { _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("extensions_list")
            .performScrollToNode(hasTestTag("extension_card_pkg_test_ext"))
        composeTestRule.onNodeWithTag("extension_card_pkg_test_ext").assertIsDisplayed()
        composeTestRule.onNodeWithTag("extension_switch_pkg_test_ext").performClick()
        assertEquals("pkg_test_ext" to false, toggled)

        composeTestRule.onNodeWithTag("extensions_list")
            .performScrollToNode(hasTestTag("extension_card_builtin_cookie_banner_hider"))
        composeTestRule.onNodeWithTag("extension_card_builtin_cookie_banner_hider").assertIsDisplayed()
    }

    @Test
    fun `viewmodel switches adjacent tabs and scripts support theme sync and empty-only autofill`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>() as NexaApplication
        val vm = BrowserViewModel(app)
        waitUntil { vm.activeTab.value != null }

        vm.closeAllTabs(privateOnly = false)
        waitUntil { vm.tabs.value.size == 1 && vm.activeTab.value?.isHomePage == true }
        val tab1 = vm.activeTab.value!!.id
        vm.createNewTab(isPrivate = false, url = "https://habr.com", switchToTab = true)
        waitUntil { vm.tabs.value.size == 2 && vm.activeTab.value?.id != tab1 }
        val tab2 = vm.activeTab.value!!.id

        vm.switchAdjacentTab(-1)
        waitUntil { vm.activeTab.value?.id == tab1 }
        assertEquals(tab1, vm.activeTab.value?.id)
        vm.switchAdjacentTab(+1)
        waitUntil { vm.activeTab.value?.id == tab2 }
        assertEquals(tab2, vm.activeTab.value?.id)

        val darkJs = NexaWebScripts.buildColorSchemeSyncJs(isDark = true)
        assertTrue(darkJs.contains("__nexaDesiredDark = true"))
        assertTrue(darkJs.contains("prefers-color-scheme"))
        assertTrue(darkJs.contains("oldFallback.remove()"))
        assertFalse(darkJs.contains("filter:invert"))

        val lightJs = NexaWebScripts.buildColorSchemeSyncJs(isDark = false)
        assertTrue(lightJs.contains("__nexaDesiredDark = false"))
        assertTrue(lightJs.contains("oldUxStyle.remove()"))
        assertFalse(lightJs.contains("filter:invert"))

        val autofillEmptyOnly = NexaWebScripts.buildAutofillJs("user@mail.ru", "pass123", onlyIfEmpty = true)
        assertTrue(autofillEmptyOnly.contains("if (true && pwdEl.value"))
    }

    @Test
    fun `bottom bar horizontal swipe switches adjacent tabs`() {
        val deltas = mutableListOf<Int>()
        composeTestRule.setContent {
            NexaSearchTheme {
                NexaBottomBar(
                    visible = true,
                    canGoBack = true,
                    canGoForward = false,
                    tabCount = 3,
                    isPrivate = false,
                    onBack = {},
                    onForward = {},
                    onHome = {},
                    onOpenTabs = {},
                    onOpenMenu = {},
                    onSwitchTab = { deltas.add(it) }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bottom_bar_surface").performTouchInput { swipeRight() }
        composeTestRule.onNodeWithTag("bottom_bar_surface").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        assertEquals(listOf(-1, 1), deltas)
    }

    @Test
    fun `browser menu sheet exposes pdf pip and quick clear cache actions`() {
        var pdfClicked = false
        var pipClicked = false
        var clearClicked = false
        composeTestRule.setContent {
            NexaSearchTheme {
                NexaBrowserMenuSheet(
                    tab = BrowserTab(
                        id = "t1",
                        url = "https://habr.com/ru/articles/1/",
                        title = "Habr"
                    ),
                    isBookmarked = false,
                    isDesktopUa = false,
                    isAdBlockEnabled = true,
                    sessionBlockedCount = 0,
                    pageZoom = 100,
                    onDismiss = {},
                    onNewTab = {},
                    onNewPrivateTab = {},
                    onExitIncognito = {},
                    onToggleBookmark = {},
                    onOpenBookmarks = {},
                    onOpenHistory = {},
                    onOpenDownloads = {},
                    onOpenPasswords = {},
                    onOpenExtensions = {},
                    onOpenQrScanner = {},
                    onTranslate = {},
                    onReaderMode = {},
                    onFindInPage = {},
                    onToggleAdBlock = {},
                    onSaveOffline = {},
                    onShare = {},
                    onShareQr = {},
                    onTakeScreenshot = {},
                    onSavePdf = { pdfClicked = true },
                    onEnterPip = { pipClicked = true },
                    onFullscreen = {},
                    onToggleDesktopUa = {},
                    onOpenSiteSettings = {},
                    onClearSiteData = { clearClicked = true },
                    onZoomChange = {},
                    onShowSiteInfo = {},
                    onOpenSettings = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_save_pdf_tile").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("menu_pip_tile").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("menu_clear_site_tile").performScrollTo().performClick()
        assertTrue(pdfClicked)
        assertTrue(pipClicked)
        assertTrue(clearClicked)
    }

    @Test
    fun `viewmodel calculates multi page a4 pdf pagination and caps at 25 pages`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>() as NexaApplication
        val vm = BrowserViewModel(app)
        waitUntil { vm.activeTab.value != null }

        val singlePage = vm.calculatePdfPagination(webWidthPx = 1080, contentHeightPx = 1200)
        assertEquals(595, singlePage.pageWidthPt)
        assertEquals(842, singlePage.pageHeightPt)
        assertEquals(1, singlePage.pageCount)

        val multiPage = vm.calculatePdfPagination(webWidthPx = 1080, contentHeightPx = 4200)
        assertTrue(multiPage.pageCount in 2..5)
        assertEquals(595f / 1080f, multiPage.scale, 0.0001f)

        val cappedPage = vm.calculatePdfPagination(webWidthPx = 1080, contentHeightPx = 200_000)
        assertEquals(25, cappedPage.pageCount)
    }

    @Test
    fun `settings manager persists background playback and scripts generate visibility shim`() = runBlocking {
        val settingsMgr = SettingsManager(context)
        assertTrue(settingsMgr.settingsFlow.first().backgroundMediaPlayback)

        settingsMgr.updateBackgroundMediaPlayback(false)
        assertFalse(settingsMgr.settingsFlow.first().backgroundMediaPlayback)
        settingsMgr.updateBackgroundMediaPlayback(true)
        assertTrue(settingsMgr.settingsFlow.first().backgroundMediaPlayback)

        val enabledJs = NexaWebScripts.buildBackgroundPlaybackJs(true)
        assertTrue(enabledJs.contains("window.__nexaBgPlaybackEnabled = true"))
        assertTrue(enabledJs.contains("visibilityState"))
        val disabledJs = NexaWebScripts.buildBackgroundPlaybackJs(false)
        assertTrue(disabledJs.contains("window.__nexaBgPlaybackEnabled = false"))
        assertTrue(NexaWebScripts.PREPARE_VIDEO_FOR_PIP_JS.contains("requestFullscreen"))
        assertTrue(NexaWebScripts.KEYBOARD_AND_SCROLL_HELPER_JS.contains("focusin"))
        assertTrue(NexaWebScripts.KEYBOARD_AND_SCROLL_HELPER_JS.contains("visualViewport"))
        assertTrue(NexaWebScripts.KEYBOARD_AND_SCROLL_HELPER_JS.contains("onTouchScrollContainer"))
    }

    @Test
    fun `chrome scroll visibility tracker hides smoothly with hysteresis and resets at top`() {
        val tracker = ChromeScrollVisibilityTracker()
        assertTrue(tracker.isVisible)

        // Small jitter and scroll near top must keep address bar visible
        assertTrue(tracker.onScroll(scrollY = 20, deltaY = 80, enabled = true, nowMs = 1000L))
        assertTrue(tracker.onScroll(scrollY = 200, deltaY = 2, enabled = true, nowMs = 1100L))
        assertTrue(tracker.onScroll(scrollY = 220, deltaY = 30, enabled = true, nowMs = 1200L))

        // Sustained downward scroll past threshold hides bars
        assertFalse(tracker.onScroll(scrollY = 280, deltaY = 40, enabled = true, nowMs = 1300L))

        // During transition cooldown, resize bounce must NOT flicker bars back immediately
        assertFalse(tracker.onScroll(scrollY = 220, deltaY = -60, enabled = true, nowMs = 1400L))

        // After cooldown, sustained upward scroll reveals bars cleanly
        assertTrue(tracker.onScroll(scrollY = 180, deltaY = -48, enabled = true, nowMs = 1700L))

        // Hide again, then returning to top always restores visibility
        assertFalse(tracker.onScroll(scrollY = 300, deltaY = 80, enabled = true, nowMs = 2100L))
        assertTrue(tracker.onScroll(scrollY = 10, deltaY = -20, enabled = true, nowMs = 2200L))

        // Disabled auto-hide keeps bars permanently visible
        assertTrue(tracker.onScroll(scrollY = 600, deltaY = 150, enabled = false, nowMs = 3000L))

        // Reset restores visible state for tab switch
        assertFalse(tracker.onScroll(scrollY = 600, deltaY = 120, enabled = true, nowMs = 3500L))
        tracker.reset()
        assertTrue(tracker.isVisible)
    }

    @Test
    fun `vpn connection optimizations set safe mtu keepalive ipv4only and optional dns`() {
        val raw = """
            [Interface]
            PrivateKey = ADbZtxdkv5fURBbFF/PgZPfapgGVI2F6Umuk7X7HTWo=
            Address = 10.2.0.2/32, 2a07:b944::2:2/128
            DNS = 10.2.0.1, 2a07:b944::2:1
            MTU = 1420
            [Peer]
            PublicKey = NvI/5pdrQAeqfu1OUOBkWkerh9dPkDP0cePaKOTjo2s=
            Endpoint = 185.184.195.52:51820
            AllowedIPs = 0.0.0.0/0, ::/0
        """.trimIndent()

        val optimized = AwgConfigParser.applyConnectionOptimizations(
            normalizedText = raw,
            mtuOverride = 1280,
            keepaliveSeconds = 25,
            ipv4Only = true,
            usePublicDns = false
        )
        assertTrue(optimized.contains("MTU = 1280"))
        assertTrue(optimized.contains("Address = 10.2.0.2/32"))
        assertFalse(optimized.contains("2a07:b944"))
        assertTrue(optimized.contains("DNS = 10.2.0.1"))
        assertTrue(optimized.contains("AllowedIPs = 0.0.0.0/0"))
        assertFalse(optimized.contains("::/0"))
        assertTrue(optimized.contains("PersistentKeepalive = 25"))

        val withPublicDns = AwgConfigParser.applyConnectionOptimizations(
            normalizedText = raw,
            mtuOverride = 1360,
            keepaliveSeconds = 25,
            ipv4Only = false,
            usePublicDns = true
        )
        assertTrue(withPublicDns.contains("MTU = 1360"))
        assertTrue(withPublicDns.contains("DNS = 1.1.1.1, 8.8.8.8"))
        assertTrue(withPublicDns.contains("::/0"))

        val defaults = VpnUiState()
        assertEquals(1280, defaults.mtu)
        assertTrue(defaults.ipv4Only)
        assertFalse(defaults.usePublicDns)
    }

    @Test
    fun `passkey diagnostics accurately describe browser app and unsupported modes`() {
        val browserOk = WebViewPasskeyDiagnostics(
            isFeatureSupported = true,
            activeSupportMode = androidx.webkit.WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER,
            webViewPackageName = "com.google.android.webview",
            webViewVersionName = "131.0.6778.100"
        )
        assertTrue(browserOk.isBrowserModeActive)
        assertTrue(browserOk.statusLabelRu.contains("включены"))
        assertTrue(browserOk.webViewSummaryRu.contains("131.0"))

        val appOnly = WebViewPasskeyDiagnostics(
            isFeatureSupported = true,
            activeSupportMode = androidx.webkit.WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_APP,
            webViewPackageName = "com.google.android.webview",
            webViewVersionName = "128.0.0.0"
        )
        assertFalse(appOnly.isBrowserModeActive)
        assertTrue(appOnly.statusLabelRu.contains("Ограниченный"))

        val unsupported = WebViewPasskeyDiagnostics(
            isFeatureSupported = false,
            activeSupportMode = androidx.webkit.WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_NONE,
            webViewPackageName = null,
            webViewVersionName = null
        )
        assertFalse(unsupported.isBrowserModeActive)
        assertTrue(unsupported.statusLabelRu.contains("Не поддерживается"))
    }

    @Test
    fun `webview pool wraps context in MutableContextWrapper and rebinds on reuse`() {
        val pool = WebViewPoolManager(context)
        val activity1 = Robolectric.buildActivity(Activity::class.java).create().get()
        val activity2 = Robolectric.buildActivity(Activity::class.java).create().get()

        val (wv1, bundle1) = pool.getOrCreateWebView("tab_a", activity1) { ctx -> WebView(ctx) }
        assertNull(bundle1)
        assertTrue(wv1.context is MutableContextWrapper)
        assertEquals(activity1, (wv1.context as MutableContextWrapper).baseContext)

        val (wv2, _) = pool.getOrCreateWebView("tab_a", activity2) { ctx -> WebView(ctx) }
        assertTrue(wv1 === wv2)
        assertEquals(activity2, (wv2.context as MutableContextWrapper).baseContext)
        pool.releaseAll()
    }

    @Test
    fun `bookmark exchange helper roundtrips netscape html and json`() {
        val sample = listOf(
            BookmarkEntity(id = 1, title = "Habr & IT", url = "https://habr.com/ru/", folder = "Технологии"),
            BookmarkEntity(id = 2, title = "Wikipedia", url = "https://ru.wikipedia.org", folder = "Общее")
        )
        val html = BookmarkExchangeHelper.exportToNetscapeHtml(sample)
        assertTrue(html.contains("NETSCAPE-Bookmark-file-1"))
        assertTrue(html.contains("Технологии"))
        val parsedHtml = BookmarkExchangeHelper.parseImportedBookmarks(html)
        assertEquals(2, parsedHtml.size)
        assertEquals("Habr & IT", parsedHtml[0].title)
        assertEquals("Технологии", parsedHtml[0].folder)

        val json = BookmarkExchangeHelper.exportToJson(sample)
        val parsedJson = BookmarkExchangeHelper.parseImportedBookmarks(json)
        assertEquals(2, parsedJson.size)
        assertEquals("https://ru.wikipedia.org", parsedJson[1].url)
    }

    @Test
    fun `viewmodel duplicates closes other tabs and clears recent sites`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>() as NexaApplication
        val vm = BrowserViewModel(app)
        waitUntil { vm.activeTab.value != null }

        vm.closeAllTabs(privateOnly = false)
        waitUntil { vm.tabs.value.size == 1 }
        vm.createNewTab(isPrivate = false, url = "https://habr.com", switchToTab = true)
        waitUntil { vm.activeTab.value?.url == "https://habr.com" }
        val sourceTabId = vm.activeTab.value!!.id

        vm.duplicateTab(sourceTabId)
        waitUntil { vm.tabs.value.size == 3 }
        assertEquals(2, vm.tabs.value.count { it.url == "https://habr.com" })
        val duplicatedId = vm.activeTab.value!!.id
        assertNotEquals(sourceTabId, duplicatedId)

        vm.closeOtherTabs(duplicatedId)
        waitUntil { vm.tabs.value.size == 1 }
        assertEquals(duplicatedId, vm.tabs.value.single().id)

        db.historyDao().insert(HistoryEntity(title = "A", url = "https://a.example"))
        db.historyDao().insert(HistoryEntity(title = "B", url = "https://b.example"))
        app.database.historyDao().insert(HistoryEntity(title = "A", url = "https://a.example"))
        app.database.historyDao().insert(HistoryEntity(title = "B", url = "https://b.example"))
        vm.deleteRecentSiteByUrl("https://a.example")
        waitUntil {
            runBlocking {
                app.database.historyDao().observeAll().first().none { it.url == "https://a.example" }
            }
        }
        val remaining = app.database.historyDao().observeAll().first()
        assertFalse(remaining.any { it.url == "https://a.example" })
        assertTrue(remaining.any { it.url == "https://b.example" })

        vm.clearRecentSites()
        waitUntil {
            runBlocking { app.database.historyDao().observeAll().first().isEmpty() }
        }
        assertTrue(app.database.historyDao().observeAll().first().isEmpty())
    }

    @Test
    fun `keyboard omnibox overlay submits input and dismisses cleanly`() {
        var submitted: String? = null
        var dismissed = false
        composeTestRule.setContent {
            NexaSearchTheme {
                NexaKeyboardOmniboxOverlay(
                    tab = BrowserTab(id = "t1", url = "", title = "Главная"),
                    suggestions = listOf(
                        SearchSuggestion(
                            text = "habr.com",
                            url = "https://habr.com",
                            source = SuggestionSource.HISTORY
                        )
                    ),
                    onDismiss = { dismissed = true },
                    onQueryChange = {},
                    onSubmit = { submitted = it },
                    onQrScan = {},
                    onVoiceSearch = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("omnibox_keyboard_overlay").assertIsDisplayed()
        try {
            composeTestRule.onNodeWithTag("omnibox_docked_bar").assertIsDisplayed()
        } catch (err: AssertionError) {
            throw AssertionError(
                "omnibox_docked_bar not displayed. Tree:\n" + composeTestRule.onRoot().printToString(),
                err
            )
        }
        composeTestRule.onNodeWithTag("omnibox_input").performTextInput("yandex.ru")
        composeTestRule.onNodeWithTag("omnibox_go_button").performClick()
        assertEquals("yandex.ru", submitted)

        composeTestRule.onNodeWithText("Отмена").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun `language picker searches languages and blocked requests dialog renders log`() {
        var pickedCode = ""
        composeTestRule.setContent {
            NexaSearchTheme {
                LanguagePickerDialog(
                    title = "Перевести на язык",
                    includeAutoDetect = true,
                    selectedCode = "ru",
                    onSelectCode = { pickedCode = it },
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("language_picker_search_input").performTextInput("коре")
        composeTestRule.onNodeWithText("Корейский").performClick()
        assertEquals("ko", pickedCode)
    }

    @Test
    fun `blocked requests dialog displays stats and entries`() {
        var cleared = false
        composeTestRule.setContent {
            NexaSearchTheme {
                BlockedRequestsDialog(
                    stats = AdBlockStats(totalRuleCount = 42, sessionBlockedCount = 2),
                    blockedLog = listOf(
                        BlockedRequestEntry(
                            id = 1L,
                            host = "doubleclick.net",
                            url = "https://doubleclick.net/ad.js",
                            pageHost = "news.example",
                            category = BlockedCategory.AD
                        )
                    ),
                    onClearLog = { cleared = true },
                    onRefreshFilters = {},
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("blocked_requests_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("doubleclick.net").assertIsDisplayed()
        composeTestRule.onNodeWithText("Очистить").performClick()
        assertTrue(cleared)
    }

    @Test
    fun `vpn parser validates all 9 bundled configs avoids technical leaks and rejects invalid conf`() {
        val manager = NexaVpnManager(context, PasswordCryptoHelper(context))
        val servers = manager.state.value.servers
        assertEquals(9, servers.size)
        val expectedIds = listOf(
            "nl_free_245", "ch_free_12", "pl_free_5", "ro_free_30",
            "us_free_122", "ca_free_21", "jp_free_33", "sg_free_21", "mx_free_14"
        )
        val ipRegex = Regex("\\b\\d{1,3}(?:\\.\\d{1,3}){3}\\b")
        expectedIds.forEach { expectedId ->
            val found = servers.firstOrNull { it.id == expectedId }
            assertNotNull("Expected bundled server $expectedId", found)
            assertTrue(found!!.endpointHost.isNotBlank())
            assertTrue(found.endpointPort > 0)
            assertEquals("Усиленная маскировка трафика", found.obfuscationSummary)
            assertFalse(found.obfuscationSummary.contains("AmneziaWG", ignoreCase = true))
            assertFalse(found.obfuscationSummary.contains("Jc="))
            assertFalse(ipRegex.containsMatchIn(found.obfuscationSummary))
            assertFalse(ipRegex.containsMatchIn(found.serverCode))
        }

        val sampleAwg = """
            # Server: TEST-AWG#1
            [Interface]
            PrivateKey = AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=
            Address = 10.2.0.2/32
            DNS = 10.2.0.1
            Jc = 6
            S1 = 44
            H1 = 123456
            I1 = <b 0xc7000000>
            [Peer]
            PublicKey = BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB=
            Endpoint = 198.51.100.1:51820
            AllowedIPs = 0.0.0.0/0
        """.trimIndent()
        val parsed = AwgConfigParser.parseAndValidate(sampleAwg)
        assertTrue(parsed.isSuccess)
        val info = parsed.getOrThrow()
        assertEquals("TEST-AWG#1", info.serverCode)
        assertEquals("198.51.100.1", info.endpointHost)
        assertEquals(51820, info.endpointPort)
        assertTrue(info.hasAmneziaParams)
        assertEquals("Усиленная маскировка трафика", info.obfuscationSummary)

        val unnamed = AwgConfigParser.parseAndValidate(sampleAwg.lineSequence().drop(1).joinToString("\n")).getOrThrow()
        assertEquals("Мой сервер", unnamed.serverCode)

        val masked = AwgConfigParser.maskKey("sSecretKey123456789XYZ=")
        assertFalse(masked.contains("SecretKey123456789"))
        assertTrue(AwgConfigParser.parseAndValidate("[Interface]\nPrivateKey=abc").isFailure)
    }

    @Test
    fun `download manager helper validates content disposition filenames and blocks html error payloads for archives`() {
        assertEquals(
            "portal-archive.zip",
            DownloadManagerHelper.extractFileNameFromContentDisposition("attachment; filename=\"portal-archive.zip\"")
        )
        assertEquals(
            "тест файл.pdf",
            DownloadManagerHelper.extractFileNameFromContentDisposition("attachment; filename*=UTF-8''%D1%82%D0%B5%D1%81%D1%82%20%D1%84%D0%B0%D0%B9%D0%BB.pdf")
        )
        assertEquals(
            "export_data.json",
            DownloadManagerHelper.resolveDownloadFileName(
                url = "blob:https://example.com/uuid-123",
                contentDisposition = null,
                mimeType = "application/json",
                fileNameHint = "export_data.json"
            )
        )

        val htmlBytes = "<!DOCTYPE html><html><head><title>Just a moment...</title></head></html>".toByteArray()
        assertTrue(
            DownloadManagerHelper.isHtmlPayloadForBinaryDownload(
                fileName = "archive.zip",
                responseContentType = "text/html; charset=utf-8",
                firstBytes = htmlBytes
            )
        )
        assertTrue(
            DownloadManagerHelper.isHtmlPayloadForBinaryDownload(
                fileName = "app.apk",
                responseContentType = "application/octet-stream",
                firstBytes = htmlBytes
            )
        )
        val realZipBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
        assertFalse(
            DownloadManagerHelper.isHtmlPayloadForBinaryDownload(
                fileName = "archive.zip",
                responseContentType = "application/zip",
                firstBytes = realZipBytes
            )
        )
    }

    @Test
    fun `settings manager persists translation source lang and dark scripts style focus ring and captcha`() = runBlocking {
        val settingsMgr = SettingsManager(context)
        settingsMgr.updateTranslationSourceLang("de")
        assertEquals("de", settingsMgr.settingsFlow.first().translationSourceLang)
        settingsMgr.updateTranslationSourceLang("auto")

        val darkJs = NexaWebScripts.buildColorSchemeSyncJs(isDark = true)
        assertTrue(darkJs.contains("__nexaDesiredDark = true"))
        assertTrue(darkJs.contains("prefers-color-scheme"))
        assertFalse(darkJs.contains("filter:invert"))
        assertFalse(darkJs.contains("#8B5CF6"))

        assertTrue(NexaWebScripts.KEYBOARD_AND_SCROLL_HELPER_JS.contains("overscroll-behavior-y: none"))
        assertTrue(NexaWebScripts.KEYBOARD_AND_SCROLL_HELPER_JS.contains("__nexaEnsureFocusedVisible"))
        assertTrue(NexaWebScripts.KEYBOARD_AND_SCROLL_HELPER_JS.contains("IFRAME"))
        assertTrue(NexaWebScripts.ENSURE_FOCUSED_INPUT_VISIBLE_JS.contains("__nexaEnsureFocusedVisible"))

        assertTrue(NexaWebScripts.EXTRACT_SELECTED_TEXT_JS.contains("getSelection"))
        val blobJs = NexaWebScripts.buildBlobDownloadJs("blob:https://example.org/1", "report.zip", "application/zip")
        assertTrue(blobJs.contains("onBlobDownloaded"))
        assertTrue(blobJs.contains("report.zip"))
    }

    @Test
    fun `vpn screen and browser menu tile render server list and trigger callbacks`() {
        val manager = NexaVpnManager(context, PasswordCryptoHelper(context))
        var connectClicks = 0
        var selectedServerId = ""
        composeTestRule.setContent {
            NexaSearchTheme {
                VpnScreen(
                    state = manager.state.value.copy(status = VpnStatus.DISCONNECTED),
                    onBack = {},
                    onConnectToggle = { connectClicks++ },
                    onSelectServer = { selectedServerId = it },
                    onMeasurePings = {},
                    onRefreshIp = {},
                    onAutoReconnectChange = {},
                    onImportUri = {},
                    onImportRawText = { _, _ -> },
                    onDeleteServer = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("vpn_connect_button").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, connectClicks)
        composeTestRule.onNodeWithTag("vpn_list")
            .performScrollToNode(hasTestTag("vpn_server_nl_free_245"))
        composeTestRule.onNodeWithTag("vpn_server_nl_free_245").assertIsDisplayed().performClick()
        assertEquals("nl_free_245", selectedServerId)
    }

    @Test
    fun `browser menu sheet displays amneziawg vpn banner and tile and invokes callback`() {
        var vpnClicks = 0
        composeTestRule.setContent {
            NexaSearchTheme {
                NexaBrowserMenuSheet(
                    tab = BrowserTab(id = "t_vpn", url = "https://habr.com", title = "Habr"),
                    isBookmarked = false,
                    isDesktopUa = false,
                    isAdBlockEnabled = true,
                    isVpnConnected = true,
                    vpnServerLabel = "NL-FREE#245",
                    sessionBlockedCount = 0,
                    pageZoom = 100,
                    onDismiss = {},
                    onNewTab = {},
                    onNewPrivateTab = {},
                    onExitIncognito = {},
                    onToggleBookmark = {},
                    onOpenBookmarks = {},
                    onOpenHistory = {},
                    onOpenDownloads = {},
                    onOpenPasswords = {},
                    onOpenExtensions = {},
                    onOpenVpn = { vpnClicks++ },
                    onOpenQrScanner = {},
                    onTranslate = {},
                    onReaderMode = {},
                    onFindInPage = {},
                    onToggleAdBlock = {},
                    onSaveOffline = {},
                    onShare = {},
                    onShareQr = {},
                    onFullscreen = {},
                    onToggleDesktopUa = {},
                    onOpenSiteSettings = {},
                    onClearSiteData = {},
                    onZoomChange = {},
                    onShowSiteInfo = {},
                    onOpenSettings = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_vpn_banner").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("menu_vpn_tile").assertIsDisplayed().performClick()
        assertEquals(2, vpnClicks)
    }

    @Test
    fun `webapp install helper parses metadata manifest builds standalone intent and adaptive icon`() {
        val rawJs = "\"{\\\"title\\\":\\\"GitHub\\\",\\\"siteName\\\":\\\"GitHub\\\",\\\"manifestUrl\\\":\\\"/manifest.json\\\",\\\"iconUrl\\\":\\\"/favicon.png\\\",\\\"themeColor\\\":\\\"#24292f\\\"}\""
        val initial = WebAppInstallHelper.parseExtractedWebAppMeta(
            pageUrl = "https://github.com/trending",
            fallbackTitle = "Trending",
            rawJsResult = rawJs
        )
        assertEquals("GitHub", initial.appName)
        assertEquals("github.com", initial.host)
        assertEquals("https://github.com/manifest.json", initial.manifestUrl)
        assertEquals("https://github.com/favicon.png", initial.iconUrl)
        assertEquals(AndroidColor.parseColor("#24292f"), initial.themeColor)

        val manifestJson = """
            {
              "name": "GitHub Mobile Web",
              "short_name": "GitHub",
              "start_url": "/?source=pwa",
              "theme_color": "rgb(18, 22, 30)",
              "icons": [
                {"src": "/icons/icon-192.png", "sizes": "192x192", "type": "image/png"},
                {"src": "/icons/icon-512.png", "sizes": "512x512", "type": "image/png", "purpose": "maskable"}
              ]
            }
        """.trimIndent()
        val resolved = WebAppInstallHelper.parseManifestJson(
            manifestJson = manifestJson,
            manifestUrl = "https://github.com/manifest.json",
            currentMeta = initial
        )
        assertEquals("https://github.com/?source=pwa", resolved.startUrl)
        assertEquals("https://github.com/icons/icon-512.png", resolved.iconUrl)
        assertEquals(AndroidColor.rgb(18, 22, 30), resolved.themeColor)

        val intent = WebAppInstallHelper.buildLaunchIntent(
            context = context,
            startUrl = resolved.startUrl,
            title = resolved.appName,
            themeColor = resolved.themeColor
        )
        assertEquals(WebAppInstallHelper.ACTION_LAUNCH_WEBAPP, intent.action)
        assertEquals(WebAppActivity::class.java.name, intent.component?.className)
        assertEquals("https://github.com/?source=pwa", intent.getStringExtra(WebAppInstallHelper.EXTRA_WEBAPP_URL))

        val badge = WebAppInstallHelper.buildAdaptiveShortcutBitmap(
            iconBitmap = null,
            appName = "GitHub",
            accentColor = AndroidColor.parseColor("#4F46E5")
        )
        assertEquals(192, badge.width)
        assertEquals(192, badge.height)
    }

    private fun fakeWebRequest(url: String, isMainFrame: Boolean): WebResourceRequest {
        val uri = Uri.parse(url)
        return object : WebResourceRequest {
            override fun getUrl(): Uri = uri
            override fun isForMainFrame(): Boolean = isMainFrame
            override fun isRedirect(): Boolean = false
            override fun hasGesture(): Boolean = false
            override fun getMethod(): String = "GET"
            override fun getRequestHeaders(): MutableMap<String, String> = mutableMapOf()
        }
    }

    private fun waitUntil(timeoutMs: Long = 3000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun renderQrBitmap(content: String, size: Int): Bitmap {
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bmp.setPixel(x, y, if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE)
            }
        }
        return bmp
    }

    private fun createZipArchive(entries: Map<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}
