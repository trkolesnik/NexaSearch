package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "nexasearch_settings")

enum class SearchEngine(
    val id: String,
    val labelRu: String,
    val searchUrlTemplate: String,
    val suggestUrlTemplate: String?
) {
    GOOGLE(
        id = "google",
        labelRu = "Google",
        searchUrlTemplate = "https://www.google.com/search?q=%s",
        suggestUrlTemplate = "https://suggestqueries.google.com/complete/search?client=firefox&q=%s"
    ),
    YANDEX(
        id = "yandex",
        labelRu = "Яндекс",
        searchUrlTemplate = "https://yandex.ru/search/?text=%s",
        suggestUrlTemplate = "https://suggest.yandex.ru/suggest-ya.cgi?part=%s&v=4"
    ),
    BING(
        id = "bing",
        labelRu = "Bing",
        searchUrlTemplate = "https://www.bing.com/search?q=%s",
        suggestUrlTemplate = "https://api.bing.com/osjson.aspx?query=%s"
    ),
    DUCKDUCKGO(
        id = "ddg",
        labelRu = "DuckDuckGo",
        searchUrlTemplate = "https://duckduckgo.com/?q=%s",
        suggestUrlTemplate = "https://duckduckgo.com/ac/?q=%s&type=list"
    ),
    BRAVE(
        id = "brave",
        labelRu = "Brave Search",
        searchUrlTemplate = "https://search.brave.com/search?q=%s",
        suggestUrlTemplate = "https://search.brave.com/api/suggest?q=%s"
    ),
    CUSTOM(
        id = "custom",
        labelRu = "Свой поиск",
        searchUrlTemplate = "https://www.google.com/search?q=%s",
        suggestUrlTemplate = null
    );

    companion object {
        fun fromId(id: String): SearchEngine = entries.firstOrNull { it.id == id } ?: GOOGLE
    }
}

enum class UiScalePreset(val id: String, val labelRu: String, val scaleFactor: Float) {
    COMPACT("compact", "Компактный", 0.90f),
    STANDARD("standard", "Стандартный", 1.0f),
    LARGE("large", "Крупный", 1.12f);

    companion object {
        fun fromId(id: String): UiScalePreset = entries.firstOrNull { it.id == id } ?: STANDARD
    }
}

enum class WallpaperPreset(val id: String, val labelRu: String) {
    AURORA("aurora", "Северное сияние"),
    COSMOS("cosmos", "Орбитальный космос"),
    MINIMAL("minimal", "Чистый градиент"),
    CUSTOM("custom", "Своё фото");

    companion object {
        fun fromId(id: String): WallpaperPreset = entries.firstOrNull { it.id == id } ?: AURORA
    }
}

enum class HomeLayoutStyle(val id: String, val labelRu: String) {
    EDITORIAL("editorial", "Просторный"),
    COMPACT("compact", "Компактный");

    companion object {
        fun fromId(id: String): HomeLayoutStyle = entries.firstOrNull { it.id == id } ?: EDITORIAL
    }
}

enum class UserAgentPreset(val id: String, val labelRu: String, val uaString: String?) {
    MOBILE("mobile", "Мобильный (по умолчанию)", null),
    DESKTOP(
        "desktop",
        "Десктоп (ПК)",
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    ),
    IOS_SAFARI(
        "ios",
        "Safari (iPhone)",
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1"
    ),
    CUSTOM("custom", "Пользовательский", null);

    companion object {
        fun fromId(id: String): UserAgentPreset = entries.firstOrNull { it.id == id } ?: MOBILE
    }
}

enum class WebThemeMode(val id: String, val labelRu: String) {
    MATCH_APP("match_app", "Как в системе"),
    LIGHT("light", "Светлая"),
    DARK("dark", "Тёмная");

    companion object {
        fun fromId(id: String): WebThemeMode = entries.firstOrNull { it.id == id } ?: MATCH_APP
    }
}

data class BrowserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPreset: AccentPreset = AccentPreset.VIOLET,
    val dynamicColor: Boolean = false,
    val uiScalePreset: UiScalePreset = UiScalePreset.STANDARD,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val customSearchName: String = "",
    val customSearchUrlTemplate: String = "",
    val enableSearchSuggestions: Boolean = true,
    val wallpaperPreset: WallpaperPreset = WallpaperPreset.AURORA,
    val customWallpaperPath: String = "",
    val homeLayoutStyle: HomeLayoutStyle = HomeLayoutStyle.EDITORIAL,
    val showClockWidget: Boolean = true,
    val showQuickLinksWidget: Boolean = true,
    val showRecentSitesWidget: Boolean = true,
    val startPageColumns: Int = 4,
    val startPageTransparency: Float = 0.90f,
    val hideBottomBarOnScroll: Boolean = true,
    val showNexaIsland: Boolean = true,
    val restoreTabsOnLaunch: Boolean = true,
    val showTabGridPreviews: Boolean = true,
    val saveHistory: Boolean = true,
    val blockPopups: Boolean = true,
    val enableJavaScript: Boolean = true,
    val acceptThirdPartyCookies: Boolean = true,
    val allowAutoplay: Boolean = true,
    val adBlockEnabled: Boolean = true,
    val trackerProtectionEnabled: Boolean = true,
    val adBlockBlockedCount: Long = 0L,
    val adBlockLastUpdated: Long = 0L,
    val phishingProtection: Boolean = true,
    val httpsUpgrade: Boolean = false,
    val doNotTrack: Boolean = false,
    val allowExternalAppIntents: Boolean = true,
    val defaultGeolocationAllow: Boolean = false,
    val defaultCameraAllow: Boolean = false,
    val defaultMicrophoneAllow: Boolean = false,
    val defaultNotificationsAllow: Boolean = false,
    val downloadNotifications: Boolean = true,
    val downloadFolderUri: String = "",
    val askDownloadLocation: Boolean = false,
    val autoOpenDownloads: Boolean = false,
    val userAgentPreset: UserAgentPreset = UserAgentPreset.MOBILE,
    val customUserAgent: String = "",
    val pageTextZoom: Int = 100,
    val activeTabId: String = "",
    val translationSourceLang: String = "auto",
    val translationTargetLang: String = "ru",
    val autoTranslateEnabled: Boolean = false,
    val webThemeMode: WebThemeMode = WebThemeMode.MATCH_APP,
    val passwordSavingEnabled: Boolean = true,
    val passwordAutofillEnabled: Boolean = true,
    val backgroundMediaPlayback: Boolean = true
)

class SettingsManager(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val UI_SCALE_PRESET = stringPreferencesKey("ui_scale_preset")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val CUSTOM_SEARCH_NAME = stringPreferencesKey("custom_search_name")
        val CUSTOM_SEARCH_URL = stringPreferencesKey("custom_search_url")
        val SEARCH_SUGGESTIONS = booleanPreferencesKey("search_suggestions")
        val WALLPAPER_PRESET = stringPreferencesKey("wallpaper_preset")
        val CUSTOM_WALLPAPER_PATH = stringPreferencesKey("custom_wallpaper_path")
        val HOME_LAYOUT_STYLE = stringPreferencesKey("home_layout_style")
        val SHOW_CLOCK_WIDGET = booleanPreferencesKey("show_clock_widget")
        val SHOW_QUICK_LINKS_WIDGET = booleanPreferencesKey("show_quick_links_widget")
        val SHOW_RECENT_SITES_WIDGET = booleanPreferencesKey("show_recent_sites_widget")
        val START_PAGE_COLUMNS = intPreferencesKey("start_page_columns")
        val START_PAGE_TRANSPARENCY = floatPreferencesKey("start_page_transparency")
        val HIDE_BOTTOM_BAR_ON_SCROLL = booleanPreferencesKey("hide_bottom_bar_on_scroll")
        val SHOW_NEXA_ISLAND = booleanPreferencesKey("show_nexa_island")
        val RESTORE_TABS_ON_LAUNCH = booleanPreferencesKey("restore_tabs_on_launch")
        val SHOW_TAB_GRID_PREVIEWS = booleanPreferencesKey("show_tab_grid_previews")
        val SAVE_HISTORY = booleanPreferencesKey("save_history")
        val BLOCK_POPUPS = booleanPreferencesKey("block_popups")
        val ENABLE_JAVASCRIPT = booleanPreferencesKey("enable_javascript")
        val ACCEPT_THIRD_PARTY_COOKIES = booleanPreferencesKey("accept_third_party_cookies")
        val ALLOW_AUTOPLAY = booleanPreferencesKey("allow_autoplay")
        val AD_BLOCK_ENABLED = booleanPreferencesKey("ad_block_enabled")
        val TRACKER_PROTECTION_ENABLED = booleanPreferencesKey("tracker_protection_enabled")
        val AD_BLOCK_COUNT = longPreferencesKey("ad_block_count")
        val AD_BLOCK_UPDATED = longPreferencesKey("ad_block_updated")
        val PHISHING_PROTECTION = booleanPreferencesKey("phishing_protection")
        val HTTPS_UPGRADE = booleanPreferencesKey("https_upgrade")
        val DO_NOT_TRACK = booleanPreferencesKey("do_not_track")
        val ALLOW_EXTERNAL_INTENTS = booleanPreferencesKey("allow_external_intents")
        val DEFAULT_GEO_ALLOW = booleanPreferencesKey("default_geo_allow")
        val DEFAULT_CAMERA_ALLOW = booleanPreferencesKey("default_camera_allow")
        val DEFAULT_MIC_ALLOW = booleanPreferencesKey("default_mic_allow")
        val DEFAULT_NOTIF_ALLOW = booleanPreferencesKey("default_notif_allow")
        val DOWNLOAD_NOTIFICATIONS = booleanPreferencesKey("download_notifications")
        val DOWNLOAD_FOLDER_URI = stringPreferencesKey("download_folder_uri")
        val ASK_DOWNLOAD_LOCATION = booleanPreferencesKey("ask_download_location")
        val AUTO_OPEN_DOWNLOADS = booleanPreferencesKey("auto_open_downloads")
        val USER_AGENT_PRESET = stringPreferencesKey("user_agent_preset")
        val CUSTOM_USER_AGENT = stringPreferencesKey("custom_user_agent")
        val PAGE_TEXT_ZOOM = intPreferencesKey("page_text_zoom")
        val ACTIVE_TAB_ID = stringPreferencesKey("active_tab_id")
        val TRANSLATION_SOURCE_LANG = stringPreferencesKey("translation_source_lang")
        val TRANSLATION_LANG = stringPreferencesKey("translation_lang")
        val AUTO_TRANSLATE_ENABLED = booleanPreferencesKey("auto_translate_enabled")
        val FORCE_DARK_WEB_PAGES = booleanPreferencesKey("force_dark_web_pages")
        val WEB_THEME_MODE = stringPreferencesKey("web_theme_mode")
        val PASSWORD_SAVING_ENABLED = booleanPreferencesKey("password_saving_enabled")
        val PASSWORD_AUTOFILL_ENABLED = booleanPreferencesKey("password_autofill_enabled")
        val BACKGROUND_MEDIA_PLAYBACK = booleanPreferencesKey("background_media_playback")
    }

    val settingsFlow: Flow<BrowserSettings> = context.dataStore.data.map { prefs ->
        BrowserSettings(
            themeMode = ThemeMode.fromId(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.id),
            accentPreset = AccentPreset.fromId(prefs[Keys.ACCENT_PRESET] ?: AccentPreset.VIOLET.id),
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            uiScalePreset = UiScalePreset.fromId(prefs[Keys.UI_SCALE_PRESET] ?: UiScalePreset.STANDARD.id),
            searchEngine = SearchEngine.fromId(prefs[Keys.SEARCH_ENGINE] ?: SearchEngine.GOOGLE.id),
            customSearchName = prefs[Keys.CUSTOM_SEARCH_NAME] ?: "",
            customSearchUrlTemplate = prefs[Keys.CUSTOM_SEARCH_URL] ?: "",
            enableSearchSuggestions = prefs[Keys.SEARCH_SUGGESTIONS] ?: true,
            wallpaperPreset = WallpaperPreset.fromId(prefs[Keys.WALLPAPER_PRESET] ?: WallpaperPreset.AURORA.id),
            customWallpaperPath = prefs[Keys.CUSTOM_WALLPAPER_PATH] ?: "",
            homeLayoutStyle = HomeLayoutStyle.fromId(prefs[Keys.HOME_LAYOUT_STYLE] ?: HomeLayoutStyle.EDITORIAL.id),
            showClockWidget = prefs[Keys.SHOW_CLOCK_WIDGET] ?: true,
            showQuickLinksWidget = prefs[Keys.SHOW_QUICK_LINKS_WIDGET] ?: true,
            showRecentSitesWidget = prefs[Keys.SHOW_RECENT_SITES_WIDGET] ?: true,
            startPageColumns = (prefs[Keys.START_PAGE_COLUMNS] ?: 4).coerceIn(3, 5),
            startPageTransparency = (prefs[Keys.START_PAGE_TRANSPARENCY] ?: 0.90f).coerceIn(0.45f, 1.0f),
            hideBottomBarOnScroll = prefs[Keys.HIDE_BOTTOM_BAR_ON_SCROLL] ?: true,
            showNexaIsland = prefs[Keys.SHOW_NEXA_ISLAND] ?: true,
            restoreTabsOnLaunch = prefs[Keys.RESTORE_TABS_ON_LAUNCH] ?: true,
            showTabGridPreviews = prefs[Keys.SHOW_TAB_GRID_PREVIEWS] ?: true,
            saveHistory = prefs[Keys.SAVE_HISTORY] ?: true,
            blockPopups = prefs[Keys.BLOCK_POPUPS] ?: true,
            enableJavaScript = prefs[Keys.ENABLE_JAVASCRIPT] ?: true,
            acceptThirdPartyCookies = prefs[Keys.ACCEPT_THIRD_PARTY_COOKIES] ?: true,
            allowAutoplay = prefs[Keys.ALLOW_AUTOPLAY] ?: true,
            adBlockEnabled = prefs[Keys.AD_BLOCK_ENABLED] ?: true,
            trackerProtectionEnabled = prefs[Keys.TRACKER_PROTECTION_ENABLED] ?: true,
            adBlockBlockedCount = prefs[Keys.AD_BLOCK_COUNT] ?: 0L,
            adBlockLastUpdated = prefs[Keys.AD_BLOCK_UPDATED] ?: 0L,
            phishingProtection = prefs[Keys.PHISHING_PROTECTION] ?: true,
            httpsUpgrade = prefs[Keys.HTTPS_UPGRADE] ?: false,
            doNotTrack = prefs[Keys.DO_NOT_TRACK] ?: false,
            allowExternalAppIntents = prefs[Keys.ALLOW_EXTERNAL_INTENTS] ?: true,
            defaultGeolocationAllow = prefs[Keys.DEFAULT_GEO_ALLOW] ?: false,
            defaultCameraAllow = prefs[Keys.DEFAULT_CAMERA_ALLOW] ?: false,
            defaultMicrophoneAllow = prefs[Keys.DEFAULT_MIC_ALLOW] ?: false,
            defaultNotificationsAllow = prefs[Keys.DEFAULT_NOTIF_ALLOW] ?: false,
            downloadNotifications = prefs[Keys.DOWNLOAD_NOTIFICATIONS] ?: true,
            downloadFolderUri = prefs[Keys.DOWNLOAD_FOLDER_URI] ?: "",
            askDownloadLocation = prefs[Keys.ASK_DOWNLOAD_LOCATION] ?: false,
            autoOpenDownloads = prefs[Keys.AUTO_OPEN_DOWNLOADS] ?: false,
            userAgentPreset = UserAgentPreset.fromId(prefs[Keys.USER_AGENT_PRESET] ?: UserAgentPreset.MOBILE.id),
            customUserAgent = prefs[Keys.CUSTOM_USER_AGENT] ?: "",
            pageTextZoom = prefs[Keys.PAGE_TEXT_ZOOM] ?: 100,
            activeTabId = prefs[Keys.ACTIVE_TAB_ID] ?: "",
            translationSourceLang = prefs[Keys.TRANSLATION_SOURCE_LANG] ?: "auto",
            translationTargetLang = prefs[Keys.TRANSLATION_LANG] ?: "ru",
            autoTranslateEnabled = prefs[Keys.AUTO_TRANSLATE_ENABLED] ?: false,
            webThemeMode = prefs[Keys.WEB_THEME_MODE]?.let { WebThemeMode.fromId(it) }
                ?: if (prefs[Keys.FORCE_DARK_WEB_PAGES] == true) WebThemeMode.DARK else WebThemeMode.MATCH_APP,
            passwordSavingEnabled = prefs[Keys.PASSWORD_SAVING_ENABLED] ?: true,
            passwordAutofillEnabled = prefs[Keys.PASSWORD_AUTOFILL_ENABLED] ?: true,
            backgroundMediaPlayback = prefs[Keys.BACKGROUND_MEDIA_PLAYBACK] ?: true
        )
    }

    suspend fun updateThemeMode(mode: ThemeMode) = edit { it[Keys.THEME_MODE] = mode.id }
    suspend fun updateAccentPreset(preset: AccentPreset) = edit { it[Keys.ACCENT_PRESET] = preset.id }
    suspend fun updateDynamicColor(enabled: Boolean) = edit { it[Keys.DYNAMIC_COLOR] = enabled }
    suspend fun updateUiScalePreset(preset: UiScalePreset) = edit { it[Keys.UI_SCALE_PRESET] = preset.id }
    suspend fun updateSearchEngine(engine: SearchEngine) = edit { it[Keys.SEARCH_ENGINE] = engine.id }
    suspend fun updateCustomSearch(name: String, urlTemplate: String) = edit {
        it[Keys.SEARCH_ENGINE] = SearchEngine.CUSTOM.id
        it[Keys.CUSTOM_SEARCH_NAME] = name.trim()
        it[Keys.CUSTOM_SEARCH_URL] = urlTemplate.trim()
    }
    suspend fun updateSearchSuggestions(enabled: Boolean) = edit { it[Keys.SEARCH_SUGGESTIONS] = enabled }
    suspend fun updateWallpaper(preset: WallpaperPreset, customPath: String? = null) = edit {
        it[Keys.WALLPAPER_PRESET] = preset.id
        if (customPath != null) it[Keys.CUSTOM_WALLPAPER_PATH] = customPath
    }
    suspend fun updateHomeLayoutStyle(style: HomeLayoutStyle) = edit { it[Keys.HOME_LAYOUT_STYLE] = style.id }
    suspend fun updateShowClockWidget(show: Boolean) = edit { it[Keys.SHOW_CLOCK_WIDGET] = show }
    suspend fun updateShowQuickLinksWidget(show: Boolean) = edit { it[Keys.SHOW_QUICK_LINKS_WIDGET] = show }
    suspend fun updateShowRecentSitesWidget(show: Boolean) = edit { it[Keys.SHOW_RECENT_SITES_WIDGET] = show }
    suspend fun updateStartPageColumns(columns: Int) = edit { it[Keys.START_PAGE_COLUMNS] = columns.coerceIn(3, 5) }
    suspend fun updateStartPageTransparency(alpha: Float) = edit { it[Keys.START_PAGE_TRANSPARENCY] = alpha.coerceIn(0.45f, 1.0f) }
    suspend fun updateHideBottomBarOnScroll(hide: Boolean) = edit { it[Keys.HIDE_BOTTOM_BAR_ON_SCROLL] = hide }
    suspend fun updateShowNexaIsland(show: Boolean) = edit { it[Keys.SHOW_NEXA_ISLAND] = show }
    suspend fun updateRestoreTabsOnLaunch(restore: Boolean) = edit { it[Keys.RESTORE_TABS_ON_LAUNCH] = restore }
    suspend fun updateShowTabGridPreviews(show: Boolean) = edit { it[Keys.SHOW_TAB_GRID_PREVIEWS] = show }
    suspend fun updateSaveHistory(save: Boolean) = edit { it[Keys.SAVE_HISTORY] = save }
    suspend fun updateBlockPopups(block: Boolean) = edit { it[Keys.BLOCK_POPUPS] = block }
    suspend fun updateEnableJavaScript(enable: Boolean) = edit { it[Keys.ENABLE_JAVASCRIPT] = enable }
    suspend fun updateAcceptThirdPartyCookies(accept: Boolean) = edit { it[Keys.ACCEPT_THIRD_PARTY_COOKIES] = accept }
    suspend fun updateAllowAutoplay(allow: Boolean) = edit { it[Keys.ALLOW_AUTOPLAY] = allow }
    suspend fun updateAdBlockEnabled(enabled: Boolean) = edit { it[Keys.AD_BLOCK_ENABLED] = enabled }
    suspend fun updateTrackerProtectionEnabled(enabled: Boolean) = edit { it[Keys.TRACKER_PROTECTION_ENABLED] = enabled }
    suspend fun incrementAdBlockCount(delta: Long) = edit {
        val prev = it[Keys.AD_BLOCK_COUNT] ?: 0L
        it[Keys.AD_BLOCK_COUNT] = prev + delta
    }
    suspend fun resetAdBlockCount() = edit { it[Keys.AD_BLOCK_COUNT] = 0L }
    suspend fun updateAdBlockLastUpdated(timestamp: Long) = edit { it[Keys.AD_BLOCK_UPDATED] = timestamp }
    suspend fun updatePhishingProtection(enabled: Boolean) = edit { it[Keys.PHISHING_PROTECTION] = enabled }
    suspend fun updateHttpsUpgrade(enabled: Boolean) = edit { it[Keys.HTTPS_UPGRADE] = enabled }
    suspend fun updateDoNotTrack(enabled: Boolean) = edit { it[Keys.DO_NOT_TRACK] = enabled }
    suspend fun updateAllowExternalIntents(allow: Boolean) = edit { it[Keys.ALLOW_EXTERNAL_INTENTS] = allow }
    suspend fun updateDefaultGeolocation(allow: Boolean) = edit { it[Keys.DEFAULT_GEO_ALLOW] = allow }
    suspend fun updateDefaultCamera(allow: Boolean) = edit { it[Keys.DEFAULT_CAMERA_ALLOW] = allow }
    suspend fun updateDefaultMicrophone(allow: Boolean) = edit { it[Keys.DEFAULT_MIC_ALLOW] = allow }
    suspend fun updateDefaultNotifications(allow: Boolean) = edit { it[Keys.DEFAULT_NOTIF_ALLOW] = allow }
    suspend fun updateDownloadNotifications(enabled: Boolean) = edit { it[Keys.DOWNLOAD_NOTIFICATIONS] = enabled }
    suspend fun updateDownloadFolderUri(uri: String) = edit { it[Keys.DOWNLOAD_FOLDER_URI] = uri }
    suspend fun updateAskDownloadLocation(ask: Boolean) = edit { it[Keys.ASK_DOWNLOAD_LOCATION] = ask }
    suspend fun updateAutoOpenDownloads(enabled: Boolean) = edit { it[Keys.AUTO_OPEN_DOWNLOADS] = enabled }
    suspend fun updateUserAgent(preset: UserAgentPreset, customUa: String? = null) = edit {
        it[Keys.USER_AGENT_PRESET] = preset.id
        if (customUa != null) it[Keys.CUSTOM_USER_AGENT] = customUa
    }
    suspend fun updatePageTextZoom(zoom: Int) = edit { it[Keys.PAGE_TEXT_ZOOM] = zoom.coerceIn(50, 200) }
    suspend fun updateActiveTabId(tabId: String) = edit { it[Keys.ACTIVE_TAB_ID] = tabId }
    suspend fun updateTranslationSourceLang(langCode: String) = edit { it[Keys.TRANSLATION_SOURCE_LANG] = langCode }
    suspend fun updateTranslationTargetLang(langCode: String) = edit { it[Keys.TRANSLATION_LANG] = langCode }
    suspend fun updateAutoTranslateEnabled(enabled: Boolean) = edit { it[Keys.AUTO_TRANSLATE_ENABLED] = enabled }
    suspend fun updateWebThemeMode(mode: WebThemeMode) = edit { it[Keys.WEB_THEME_MODE] = mode.id }
    suspend fun updatePasswordSavingEnabled(enabled: Boolean) = edit { it[Keys.PASSWORD_SAVING_ENABLED] = enabled }
    suspend fun updatePasswordAutofillEnabled(enabled: Boolean) = edit { it[Keys.PASSWORD_AUTOFILL_ENABLED] = enabled }
    suspend fun updateBackgroundMediaPlayback(enabled: Boolean) = edit { it[Keys.BACKGROUND_MEDIA_PLAYBACK] = enabled }

    private suspend inline fun edit(crossinline block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }
}
