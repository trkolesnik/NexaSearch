package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.SitePermissionEntity
import com.example.data.prefs.BrowserSettings
import com.example.data.prefs.SearchEngine
import com.example.data.prefs.UiScalePreset
import com.example.data.prefs.UserAgentPreset
import com.example.data.prefs.WallpaperPreset
import com.example.manager.TranslationLanguage
import com.example.ui.components.LanguagePickerDialog
import com.example.ui.components.NexaLogoMark
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NexaDangerRed
import com.example.ui.theme.NexaSecureGreen
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.BrowserViewModel

private tailrec fun Context.findSettingsActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findSettingsActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: BrowserSettings,
    sitePermissions: List<SitePermissionEntity>,
    viewModel: BrowserViewModel,
    onBack: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenPasswords: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenVpn: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findSettingsActivity() }
    val adBlockStats by viewModel.adBlockStats.collectAsStateWithLifecycle()
    val blockedRequestsLog by viewModel.blockedRequestsLog.collectAsStateWithLifecycle()
    val savedCredentials by viewModel.savedCredentials.collectAsStateWithLifecycle()
    val extensions by viewModel.extensions.collectAsStateWithLifecycle()
    val vpnState by viewModel.vpnState.collectAsStateWithLifecycle()
    val googleAuthState by viewModel.googleAuthState.collectAsStateWithLifecycle()

    var showClearDataDialog by remember { mutableStateOf(false) }
    var showCustomSearchDialog by remember { mutableStateOf(false) }
    var showAddExceptionDialog by remember { mutableStateOf(false) }
    var showAdBlockLogDialog by remember { mutableStateOf(false) }
    var showTranslateTargetPicker by remember { mutableStateOf(false) }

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
            viewModel.setDownloadFolderUri(uri.toString())
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Настройки") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                modifier = Modifier.statusBarsPadding()
            )
        }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            // 1. Общие
            item {
                SettingsSectionCard(title = "Общие", icon = Icons.Default.Tune) {
                    Text("Поисковая система", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SearchEngine.entries.forEach { engine ->
                            val label = if (engine == SearchEngine.CUSTOM && settings.customSearchName.isNotBlank()) {
                                settings.customSearchName
                            } else {
                                engine.labelRu
                            }
                            FilterChip(
                                selected = settings.searchEngine == engine,
                                onClick = {
                                    if (engine == SearchEngine.CUSTOM) {
                                        showCustomSearchDialog = true
                                    } else {
                                        viewModel.setSearchEngine(engine)
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    SettingsSwitch("Поисковые подсказки при вводе", settings.enableSearchSuggestions) {
                        viewModel.setSearchSuggestions(it)
                    }
                    SettingsSwitch("Восстанавливать вкладки при запуске", settings.restoreTabsOnLaunch) {
                        viewModel.setRestoreTabsOnLaunch(it)
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text("Страницы и мультимедиа", style = MaterialTheme.typography.labelMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Размер текста на сайтах",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${settings.pageTextZoom}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = JetBrainsMono
                        )
                    }
                    Slider(
                        value = settings.pageTextZoom.toFloat(),
                        onValueChange = { viewModel.setPageTextZoom(((it / 10f).toInt() * 10).coerceIn(60, 180)) },
                        valueRange = 60f..180f,
                        steps = 11,
                        modifier = Modifier.fillMaxWidth()
                    )
                    SettingsSwitch(
                        label = "Версия для ПК по умолчанию",
                        checked = settings.userAgentPreset == UserAgentPreset.DESKTOP
                    ) { desktop ->
                        viewModel.setUserAgent(if (desktop) UserAgentPreset.DESKTOP else UserAgentPreset.MOBILE)
                    }
                    SettingsSwitch("Блокировать всплывающие окна", settings.blockPopups) {
                        viewModel.setBlockPopups(it)
                    }
                    SettingsSwitch("Автовоспроизведение видео", settings.allowAutoplay) {
                        viewModel.setAllowAutoplay(it)
                    }
                    SettingsSwitch(
                        label = "Фоновое воспроизведение аудио и видео",
                        checked = settings.backgroundMediaPlayback,
                        modifier = Modifier.testTag("settings_bg_playback_switch")
                    ) {
                        viewModel.setBackgroundMediaPlayback(it)
                    }
                    SettingsSwitch("Автоперевод иностранных сайтов", settings.autoTranslateEnabled) {
                        viewModel.setAutoTranslateEnabled(it)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Язык перевода сайтов", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "Интерфейс браузера: Русский",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { showTranslateTargetPicker = true },
                            modifier = Modifier.testTag("settings_translate_lang_btn")
                        ) {
                            Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(TranslationLanguage.fromCode(settings.translationTargetLang).labelRu)
                        }
                    }
                    SettingsSwitch("Спрашивать перед открытием других приложений", settings.allowExternalAppIntents) {
                        viewModel.setAllowExternalIntents(it)
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text("Загрузки", style = MaterialTheme.typography.labelMedium)
                    SettingsSwitch("Спрашивать папку перед скачиванием", settings.askDownloadLocation) {
                        viewModel.setAskDownloadLocation(it)
                    }
                    SettingsSwitch("Сразу открывать скачанные файлы", settings.autoOpenDownloads) {
                        viewModel.setAutoOpenDownloads(it)
                    }
                    SettingsSwitch("Уведомления о загрузках", settings.downloadNotifications) {
                        viewModel.setDownloadNotifications(it)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(onClick = { folderPicker.launch(null) }, modifier = Modifier.weight(1f)) {
                            Text("Папка сохранения", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(onClick = onOpenDownloads, modifier = Modifier.weight(1f)) {
                            Text("Открыть загрузки", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // 2. Оформление (строго 3 режима: Светлая, Тёмная, Системная)
            item {
                SettingsSectionCard(title = "Оформление", icon = Icons.Default.Palette) {
                    Text("Тема оформления", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM).forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.labelRu) },
                                modifier = Modifier.testTag("theme_mode_chip_${mode.id}")
                            )
                        }
                    }
                    Text(
                        text = "«Системная» автоматически подстраивается под текущую тему Android.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )

                    Spacer(Modifier.height(10.dp))
                    Text("Акцентный цвет", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        AccentPreset.entries.forEach { preset ->
                            val selected = settings.accentPreset == preset && !settings.dynamicColor
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        viewModel.setDynamicColor(false)
                                        viewModel.setAccentPreset(preset)
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(preset.primaryLight)
                                        .border(
                                            width = if (selected) 3.dp else 0.dp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            shape = CircleShape
                                        )
                                )
                            }
                        }
                    }

                    SettingsSwitch("Material You (цвета системы)", settings.dynamicColor) {
                        viewModel.setDynamicColor(it)
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("Размер интерфейса", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UiScalePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = settings.uiScalePreset == preset,
                                onClick = { viewModel.setUiScalePreset(preset) },
                                label = { Text(preset.labelRu) }
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("Фон стартовой страницы", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WallpaperPreset.entries.filter { it != WallpaperPreset.CUSTOM }.forEach { wp ->
                            FilterChip(
                                selected = settings.wallpaperPreset == wp,
                                onClick = { viewModel.setWallpaperPreset(wp) },
                                label = { Text(wp.labelRu) }
                            )
                        }
                    }

                    SettingsSwitch("Скрывать адресную и нижнюю панели при прокрутке", settings.hideBottomBarOnScroll) {
                        viewModel.setHideBottomBarOnScroll(it)
                    }
                    SettingsSwitch("Превью страниц во вкладках", settings.showTabGridPreviews) {
                        viewModel.setShowTabGridPreviews(it)
                    }
                }
            }

            // 3. Конфиденциальность
            item {
                SettingsSectionCard(title = "Конфиденциальность", icon = Icons.Default.Lock) {
                    SettingsSwitch("Сохранять историю посещений", settings.saveHistory) {
                        viewModel.setSaveHistory(it)
                    }
                    SettingsSwitch("Запретить отслеживание (Do Not Track)", settings.doNotTrack) {
                        viewModel.setDoNotTrack(it)
                    }
                    SettingsSwitch("Сторонние файлы cookie", settings.acceptThirdPartyCookies) {
                        viewModel.setAcceptThirdPartyCookies(it)
                    }

                    if (sitePermissions.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        Text("Сайты с индивидуальными правами", style = MaterialTheme.typography.labelMedium)
                        sitePermissions.forEach { sp ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                            ) {
                                Text(sp.host, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.deleteSitePermission(sp.host) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Сбросить права для ${sp.host}")
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { showClearDataDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Очистить историю, кэш и cookie")
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onOpenHistory, modifier = Modifier.weight(1f)) {
                            Text("История")
                        }
                        OutlinedButton(onClick = onOpenBookmarks, modifier = Modifier.weight(1f)) {
                            Text("Закладки")
                        }
                    }
                }
            }

            // 4. Безопасность
            item {
                SettingsSectionCard(title = "Безопасность", icon = Icons.Default.Shield) {
                    SettingsSwitch("Предупреждать об опасных сайтах", settings.phishingProtection) {
                        viewModel.setPhishingProtection(it)
                    }
                    SettingsSwitch("Всегда открывать сайты по HTTPS", settings.httpsUpgrade) {
                        viewModel.setHttpsUpgrade(it)
                    }
                    SettingsSwitch("Предлагать сохранение паролей", settings.passwordSavingEnabled) {
                        viewModel.setPasswordSavingEnabled(it)
                    }
                    SettingsSwitch("Автозаполнение сохранённых паролей", settings.passwordAutofillEnabled) {
                        viewModel.setPasswordAutofillEnabled(it)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Проверка SSL/TLS сертификатов включена. Обновление страниц выполняется только по кнопке «Обновить».",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 5. VPN
            item {
                SettingsSectionCard(title = "VPN", icon = Icons.Default.VpnLock) {
                    Text(
                        text = "Статус: ${vpnState.status.labelRu}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Защищённое подключение и выбор доступных серверов без отображения служебных параметров.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenVpn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_open_vpn_btn")
                    ) {
                        Icon(Icons.Default.VpnLock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Открыть Nexa VPN")
                    }
                }
            }

            // 6. Блокировка рекламы и трекеров
            item {
                val adBlockExceptions = remember(sitePermissions) {
                    sitePermissions.filter { it.adBlockDisabled }
                }
                SettingsSectionCard(title = "Блокировка рекламы и трекеров", icon = Icons.Default.Block) {
                    SettingsSwitch("Блокировка рекламы", settings.adBlockEnabled) {
                        viewModel.setAdBlockEnabled(it)
                    }
                    SettingsSwitch("Защита от трекеров", settings.trackerProtectionEnabled) {
                        viewModel.setTrackerProtectionEnabled(it)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.updateAdBlockFilters() },
                            enabled = !adBlockStats.isUpdating,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (adBlockStats.isUpdating) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Обновить фильтры", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { showAddExceptionDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Исключение", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Правил фильтров: ${adBlockStats.totalRuleCount} · Заблокировано в сессии: ${adBlockStats.sessionBlockedCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { showAdBlockLogDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_adblock_log_btn")
                    ) {
                        Icon(Icons.Default.Policy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Журнал блокировок (${blockedRequestsLog.size})")
                    }

                    if (adBlockExceptions.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        Text("Сайты с отключённой блокировкой", style = MaterialTheme.typography.labelMedium)
                        adBlockExceptions.forEach { sp ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                            ) {
                                Text(sp.host, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.toggleSiteAdBlockException(sp.host) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Включить защиту для ${sp.host}")
                                }
                            }
                        }
                    }
                }
            }

            // 7. Аккаунты (Google Sign-In / Passkeys / 2FA + менеджер паролей)
            item {
                SettingsSectionCard(title = "Аккаунты", icon = Icons.Default.AccountCircle) {
                    val session = googleAuthState.session
                    if (session != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = session.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = session.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Выполнен официальный вход Google (Passkeys и 2FA защищены Google).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NexaSecureGreen
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { viewModel.signOutGoogle(activity) },
                            enabled = !googleAuthState.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_google_sign_out_btn")
                        ) {
                            Text("Выйти из аккаунта Google")
                        }
                    } else {
                        Text(
                            text = "Вход через официальный Android Credential Manager с поддержкой ключей доступа (Passkeys), биометрии и двухфакторной аутентификации Google (2FA).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                if (activity != null) {
                                    viewModel.signInWithGoogle(activity)
                                }
                            },
                            enabled = !googleAuthState.isBusy && activity != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_google_sign_in_btn")
                        ) {
                            if (googleAuthState.isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text("Войти через Google (Passkey / 2FA)")
                        }
                        if (!googleAuthState.isConfigured) {
                            Text(
                                text = "Требуется настроить OAuth Web Client ID (GOOGLE_WEB_CLIENT_ID) в Secrets / .env перед сборкой.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }

                    googleAuthState.statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = NexaSecureGreen,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    googleAuthState.errorMessage?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = NexaDangerRed,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    OutlinedButton(
                        onClick = onOpenPasswords,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_open_passwords_btn")
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Управление паролями (${savedCredentials.size})")
                    }
                }
            }

            // 8. О приложении
            item {
                SettingsSectionCard(title = "О приложении", icon = Icons.Default.Info) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NexaLogoMark(size = 44.dp, animated = false)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("NexaSearch Browser", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Версия 2.4.0 · Быстрый и приватный браузер",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenExtensions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_open_extensions_btn")
                    ) {
                        Icon(Icons.Default.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Управление расширениями (${extensions.size})")
                    }
                }
            }
        }
    }

    if (showClearDataDialog) {
        ClearDataDialog(
            onDismiss = { showClearDataDialog = false },
            onConfirm = { h, q, c, cache, ws, off, pwd ->
                viewModel.clearData(h, q, c, cache, ws, off, pwd)
                showClearDataDialog = false
            }
        )
    }

    if (showCustomSearchDialog) {
        var name by remember { mutableStateOf(settings.customSearchName.ifBlank { "Мой поиск" }) }
        var template by remember {
            mutableStateOf(settings.customSearchUrlTemplate.ifBlank { "https://www.startpage.com/sp/search?query=%s" })
        }
        AlertDialog(
            onDismissRequest = { showCustomSearchDialog = false },
            title = { Text("Своя поисковая система") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Название") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = template,
                        onValueChange = { template = it },
                        label = { Text("URL-шаблон (%s вместо запроса)") },
                        placeholder = { Text("https://example.com/search?q=%s") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = template.isNotBlank(),
                    onClick = {
                        viewModel.setCustomSearch(name, template)
                        showCustomSearchDialog = false
                    }
                ) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomSearchDialog = false }) { Text("Отмена") }
            }
        )
    }

    if (showAddExceptionDialog) {
        var hostText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddExceptionDialog = false },
            title = { Text("Добавить сайт в исключения") },
            text = {
                OutlinedTextField(
                    value = hostText,
                    onValueChange = { hostText = it },
                    label = { Text("Домен сайта (например, habr.com)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = hostText.contains('.'),
                    onClick = {
                        viewModel.addBlockedExceptionHost(hostText)
                        showAddExceptionDialog = false
                    }
                ) { Text("Добавить") }
            },
            dismissButton = {
                TextButton(onClick = { showAddExceptionDialog = false }) { Text("Отмена") }
            }
        )
    }

    if (showAdBlockLogDialog) {
        BlockedRequestsDialog(
            stats = adBlockStats,
            blockedLog = blockedRequestsLog,
            onClearLog = { viewModel.clearBlockedRequestsLog() },
            onRefreshFilters = { viewModel.updateAdBlockFilters() },
            onDismiss = { showAdBlockLogDialog = false }
        )
    }

    if (showTranslateTargetPicker) {
        LanguagePickerDialog(
            title = "Язык перевода по умолчанию",
            includeAutoDetect = false,
            selectedCode = settings.translationTargetLang,
            onSelectCode = { code ->
                viewModel.setTranslationTargetLang(code)
                showTranslateTargetPicker = false
            },
            onDismiss = { showTranslateTargetPicker = false }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitch(
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ClearDataDialog(
    onDismiss: () -> Unit,
    onConfirm: (history: Boolean, queries: Boolean, cookies: Boolean, cache: Boolean, storage: Boolean, offline: Boolean, passwords: Boolean) -> Unit
) {
    var clearHistory by remember { mutableStateOf(true) }
    var clearQueries by remember { mutableStateOf(true) }
    var clearCookies by remember { mutableStateOf(false) }
    var clearCache by remember { mutableStateOf(true) }
    var clearStorage by remember { mutableStateOf(false) }
    var clearOffline by remember { mutableStateOf(false) }
    var clearPasswords by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Очистка данных браузера") },
        text = {
            Column {
                CheckItem("История посещений", clearHistory) { clearHistory = it }
                CheckItem("История поисковых запросов", clearQueries) { clearQueries = it }
                CheckItem("Файлы cookie и сессии", clearCookies) { clearCookies = it }
                CheckItem("Кэш изображений и страниц", clearCache) { clearCache = it }
                CheckItem("Хранилище сайтов", clearStorage) { clearStorage = it }
                CheckItem("Сохранённые офлайн-страницы", clearOffline) { clearOffline = it }
                CheckItem("Сохранённые пароли", clearPasswords) { clearPasswords = it }
            }
        },
        confirmButton = {
            Button(onClick = {
                onConfirm(clearHistory, clearQueries, clearCookies, clearCache, clearStorage, clearOffline, clearPasswords)
            }) {
                Text("Очистить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun CheckItem(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
