package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.db.HistoryEntity
import com.example.data.db.QuickLinkEntity
import com.example.data.prefs.BrowserSettings
import com.example.data.prefs.HomeLayoutStyle
import com.example.data.prefs.SearchEngine
import com.example.data.prefs.WallpaperPreset
import com.example.ui.components.NexaLogoMark
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.resolveIsDarkTheme
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val quickLinkColorPalette: List<Pair<Long, String>> = listOf(
    0L to "Авто",
    0xFF4F46E5L to "Индиго",
    0xFF2563EBL to "Синий",
    0xFF0D9488L to "Изумруд",
    0xFFE11D48L to "Рубин",
    0xFFD97706L to "Янтарь",
    0xFF7C3AEDL to "Фиолет"
)

@OptIn(
    ExperimentalLayoutApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    ExperimentalMaterial3Api::class
)
@Composable
fun StartPageScreen(
    isPrivate: Boolean,
    settings: BrowserSettings,
    quickLinks: List<QuickLinkEntity>,
    recentHistory: List<HistoryEntity>,
    onSearchClick: () -> Unit,
    onVoiceSearchClick: () -> Unit,
    onQrScanClick: () -> Unit,
    onExitIncognito: () -> Unit,
    onSwitchToNormalMode: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onAddQuickLink: (title: String, url: String, isPinned: Boolean, customColor: Long) -> Unit,
    onUpdateQuickLink: (QuickLinkEntity) -> Unit,
    onTogglePinQuickLink: (QuickLinkEntity) -> Unit,
    onDeleteQuickLink: (Long) -> Unit,
    onMoveQuickLink: (from: Int, to: Int) -> Unit,
    onSelectWallpaperPreset: (WallpaperPreset) -> Unit,
    onCustomWallpaperSelected: (Uri) -> Unit,
    onLayoutStyleChange: (HomeLayoutStyle) -> Unit,
    onColumnsChange: (Int) -> Unit,
    onTransparencyChange: (Float) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAccentPresetChange: (AccentPreset) -> Unit,
    onToggleClockWidget: (Boolean) -> Unit,
    onToggleQuickLinksWidget: (Boolean) -> Unit,
    onToggleRecentWidget: (Boolean) -> Unit,
    onDeleteRecentUrl: (String) -> Unit = {},
    onClearRecentHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    var isEditMode by remember { mutableStateOf(false) }
    var showAddOrEditDialog by remember { mutableStateOf<QuickLinkEntity?>(null) }
    var showAddNewDialog by remember { mutableStateOf(false) }
    var showCustomizeSheet by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onCustomWallpaperSelected(uri)
    }

    val isCompact = settings.homeLayoutStyle == HomeLayoutStyle.COMPACT
    val elementAlpha = settings.startPageTransparency.coerceIn(0.45f, 1.0f)
    val isDarkTheme = resolveIsDarkTheme(themeMode = settings.themeMode, isIncognito = isPrivate)
    val isLightMinimal = !isPrivate && !isDarkTheme && settings.wallpaperPreset == WallpaperPreset.MINIMAL
    val backdropContentColor = if (isLightMinimal) MaterialTheme.colorScheme.onBackground else Color.White
    val sortedQuickLinks = remember(quickLinks) {
        quickLinks.sortedWith(
            compareByDescending<QuickLinkEntity> { it.isPinned }.thenBy { it.position }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Wallpaper Background Layer
        if (isPrivate) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF150E26), Color(0xFF1E1436), Color(0xFF0E091A))
                        )
                    )
            )
        } else {
            when (settings.wallpaperPreset) {
                WallpaperPreset.AURORA -> Image(
                    painter = painterResource(id = R.drawable.img_wallpaper_aurora_1796833539317),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                WallpaperPreset.COSMOS -> Image(
                    painter = painterResource(id = R.drawable.img_wallpaper_cosmos_1796833540329),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                WallpaperPreset.CUSTOM -> {
                    val file = File(settings.customWallpaperPath)
                    if (file.exists()) {
                        AsyncImage(
                            model = file,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        MinimalGradientBackdrop(isDarkTheme = isDarkTheme)
                    }
                }
                WallpaperPreset.MINIMAL -> MinimalGradientBackdrop(isDarkTheme = isDarkTheme)
            }
            if (!isLightMinimal) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                if (isDarkTheme) {
                                    listOf(
                                        Color(0xFF0A0C1B).copy(alpha = 0.25f),
                                        Color(0xFF0A0C1B).copy(alpha = 0.56f)
                                    )
                                } else {
                                    listOf(
                                        Color(0xFF0A0C1B).copy(alpha = 0.10f),
                                        Color(0xFF0A0C1B).copy(alpha = 0.26f)
                                    )
                                }
                            )
                        )
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp)
                .widthIn(max = 620.dp)
        ) {
            // Top Brand Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                NexaLogoMark(size = 28.dp, animated = false)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isPrivate) "NexaSearch Инкогнито" else "NexaSearch",
                    style = MaterialTheme.typography.titleMedium,
                    color = backdropContentColor,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.weight(1f))
                if (isEditMode) {
                    TextButton(onClick = { isEditMode = false }) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = backdropContentColor)
                        Spacer(Modifier.width(4.dp))
                        Text("Готово", color = backdropContentColor)
                    }
                }
                if (!isPrivate) {
                    IconButton(
                        onClick = { showCustomizeSheet = true },
                        modifier = Modifier.testTag("customize_home_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Настроить стартовую страницу",
                            tint = backdropContentColor
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFC084FC).copy(alpha = 0.24f),
                        border = BorderStroke(1.dp, Color(0xFFC084FC).copy(alpha = 0.55f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onExitIncognito)
                            .testTag("start_top_exit_incognito")
                    ) {
                        Text(
                            text = "Выйти",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Dedicated Private Mode Banner with Clear Exit & Mode Switch
            if (isPrivate) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF281C45).copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, Color(0xFFC084FC).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.VisibilityOff,
                                contentDescription = null,
                                tint = Color(0xFFC084FC),
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Приватный режим активен",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "История и сессионные cookies очищаются после закрытия. Обычные вкладки остаются на месте.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFD8B4FE)
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = onExitIncognito,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("start_exit_incognito")
                            ) {
                                Text("Выйти из инкогнито")
                            }
                            OutlinedButton(
                                onClick = onSwitchToNormalMode,
                                border = BorderStroke(1.dp, Color(0xFFC084FC).copy(alpha = 0.6f))
                            ) {
                                Text("К обычным", color = Color.White)
                            }
                        }
                    }
                }
            }

            if (settings.showClockWidget) {
                Spacer(Modifier.height(if (isCompact) 10.dp else 22.dp))
                val timeStr = remember(nowMillis) {
                    SimpleDateFormat("HH:mm", Locale.forLanguageTag("ru")).format(Date(nowMillis))
                }
                val dateStr = remember(nowMillis) {
                    SimpleDateFormat("EEEE, d MMMM", Locale.forLanguageTag("ru")).format(Date(nowMillis))
                        .replaceFirstChar { it.uppercase() }
                }
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.displayLarge,
                    color = backdropContentColor,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.bodyLarge,
                    color = backdropContentColor.copy(alpha = 0.85f)
                )
            }

            Spacer(Modifier.height(if (isCompact) 14.dp else 22.dp))

            // Prominent Start Page Search Bar
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = elementAlpha),
                tonalElevation = 8.dp,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .clickable(onClick = onSearchClick)
                    .testTag("start_search_pill")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 14.dp, end = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Поиск",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    val searchEngineTitle = if (settings.searchEngine == SearchEngine.CUSTOM) {
                        settings.customSearchName.ifBlank { settings.searchEngine.labelRu }
                    } else {
                        settings.searchEngine.labelRu
                    }
                    Text(
                        text = "Поиск в $searchEngineTitle",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onVoiceSearchClick) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Голосовой поиск")
                    }
                    IconButton(onClick = onQrScanClick) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = "QR-сканер")
                    }
                }
            }

            // Quick Links Grid (Pinned + Drag-and-Drop Reorderable + Configurable Columns)
            if (settings.showQuickLinksWidget) {
                Spacer(Modifier.height(if (isCompact) 16.dp else 24.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Быстрые ссылки",
                        style = MaterialTheme.typography.titleMedium,
                        color = backdropContentColor,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { isEditMode = !isEditMode }) {
                        Text(
                            text = if (isEditMode) "Готово" else "Настроить",
                            color = backdropContentColor.copy(alpha = 0.9f)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))

                val columns = settings.startPageColumns.coerceIn(3, 5)
                val density = LocalDensity.current

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val spacingDp = 10.dp
                    val itemWidthDp = (maxWidth - spacingDp * (columns - 1)) / columns
                    val cellStepPx = with(density) { (itemWidthDp + spacingDp).toPx() }

                    FlowRow(
                        maxItemsInEachRow = columns,
                        horizontalArrangement = Arrangement.spacedBy(spacingDp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        sortedQuickLinks.forEachIndexed { sortedIndex, link ->
                            val origIndex = quickLinks.indexOfFirst { it.id == link.id }
                            QuickLinkTile(
                                link = link,
                                tileWidth = itemWidthDp,
                                surfaceAlpha = elementAlpha,
                                labelColor = backdropContentColor,
                                isEditMode = isEditMode,
                                canMoveLeft = sortedIndex > 0,
                                canMoveRight = sortedIndex < sortedQuickLinks.lastIndex,
                                cellStepPx = cellStepPx,
                                onClick = {
                                    if (isEditMode) showAddOrEditDialog = link else onOpenUrl(link.url)
                                },
                                onLongClick = { isEditMode = true },
                                onDelete = { onDeleteQuickLink(link.id) },
                                onTogglePin = { onTogglePinQuickLink(link) },
                                onMoveLeft = {
                                    if (sortedIndex > 0) {
                                        val prevOrig = quickLinks.indexOfFirst { it.id == sortedQuickLinks[sortedIndex - 1].id }
                                        if (origIndex != -1 && prevOrig != -1) onMoveQuickLink(origIndex, prevOrig)
                                    }
                                },
                                onMoveRight = {
                                    if (sortedIndex < sortedQuickLinks.lastIndex) {
                                        val nextOrig = quickLinks.indexOfFirst { it.id == sortedQuickLinks[sortedIndex + 1].id }
                                        if (origIndex != -1 && nextOrig != -1) onMoveQuickLink(origIndex, nextOrig)
                                    }
                                }
                            )
                        }

                        val addTileBg = if (isLightMinimal) {
                            MaterialTheme.colorScheme.surface.copy(alpha = elementAlpha)
                        } else {
                            Color.White.copy(alpha = (elementAlpha * 0.22f).coerceIn(0.12f, 0.35f))
                        }
                        val addTileBorder = if (isLightMinimal) {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        } else {
                            Color.White.copy(alpha = 0.28f)
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(itemWidthDp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { showAddNewDialog = true }
                                .padding(vertical = 4.dp)
                                .testTag("add_quick_link_button")
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = addTileBg,
                                border = BorderStroke(1.dp, addTileBorder),
                                modifier = Modifier.size(54.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Добавить сайт",
                                        tint = backdropContentColor
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Добавить",
                                style = MaterialTheme.typography.labelMedium,
                                color = backdropContentColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Recent Visited Sites Widget
            if (settings.showRecentSitesWidget && recentHistory.isNotEmpty() && !isPrivate) {
                Spacer(Modifier.height(22.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = backdropContentColor.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Недавно посещённые",
                        style = MaterialTheme.typography.titleMedium,
                        color = backdropContentColor,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onClearRecentHistory,
                        modifier = Modifier.testTag("recent_clear_all_btn")
                    ) {
                        Text(
                            text = "Очистить",
                            color = backdropContentColor.copy(alpha = 0.9f)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(end = 8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(recentHistory, key = { it.id }) { item ->
                        val host = Uri.parse(item.url).host?.removePrefix("www.") ?: item.url
                        val visitTime = remember(item.visitedAt) {
                            SimpleDateFormat("HH:mm", Locale.forLanguageTag("ru")).format(Date(item.visitedAt))
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = elementAlpha),
                            modifier = Modifier
                                .width(194.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onOpenUrl(item.url) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
                            ) {
                                SiteFaviconBadge(url = item.url, size = 28.dp)
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title.ifBlank { host },
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "$host · $visitTime",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteRecentUrl(item.url) },
                                    modifier = Modifier
                                        .size(28.dp)
                                        .testTag("recent_delete_item_${item.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Удалить из недавних",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(92.dp))
        }
    }

    if (showAddNewDialog) {
        QuickLinkEditDialog(
            initialTitle = "",
            initialUrl = "",
            initialPinned = true,
            initialColor = 0L,
            dialogTitle = "Добавить сайт",
            onDismiss = { showAddNewDialog = false },
            onSave = { title, url, pinned, colorVal ->
                onAddQuickLink(title, url, pinned, colorVal)
                showAddNewDialog = false
            }
        )
    }

    showAddOrEditDialog?.let { editing ->
        QuickLinkEditDialog(
            initialTitle = editing.title,
            initialUrl = editing.url,
            initialPinned = editing.isPinned,
            initialColor = editing.customIconColor,
            dialogTitle = "Редактировать ярлык",
            onDismiss = { showAddOrEditDialog = null },
            onSave = { title, url, pinned, colorVal ->
                val normalized = if (url.startsWith("http")) url else "https://$url"
                onUpdateQuickLink(
                    editing.copy(
                        title = title.ifBlank { normalized },
                        url = normalized,
                        isPinned = pinned,
                        customIconColor = colorVal
                    )
                )
                showAddOrEditDialog = null
            }
        )
    }

    if (showCustomizeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCustomizeSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Настройка главного экрана", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))

                Text("Обои", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WallpaperPreset.entries.filter { it != WallpaperPreset.CUSTOM }.forEach { preset ->
                        FilterChip(
                            selected = settings.wallpaperPreset == preset,
                            onClick = { onSelectWallpaperPreset(preset) },
                            label = { Text(preset.labelRu) }
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Выбрать фото")
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Тема и акцент", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.labelRu) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AccentPreset.entries.forEach { preset ->
                        val selected = settings.accentPreset == preset && !settings.dynamicColor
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
                                .clickable { onAccentPresetChange(preset) }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text("Сетка быстрых ссылок", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3, 4, 5).forEach { cols ->
                        FilterChip(
                            selected = settings.startPageColumns == cols,
                            onClick = { onColumnsChange(cols) },
                            label = { Text("$cols в ряд") }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Прозрачность элементов",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${(settings.startPageTransparency * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = JetBrainsMono
                    )
                }
                Slider(
                    value = settings.startPageTransparency,
                    onValueChange = onTransparencyChange,
                    valueRange = 0.45f..1.0f,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))
                Text("Стиль главного экрана", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HomeLayoutStyle.entries.forEach { style ->
                        FilterChip(
                            selected = settings.homeLayoutStyle == style,
                            onClick = { onLayoutStyleChange(style) },
                            label = { Text(style.labelRu) }
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Виджеты", style = MaterialTheme.typography.titleMedium)
                WidgetSwitchRow("Часы и дата", settings.showClockWidget, onToggleClockWidget)
                WidgetSwitchRow("Быстрые ссылки", settings.showQuickLinksWidget, onToggleQuickLinksWidget)
                WidgetSwitchRow("Недавно посещённые", settings.showRecentSitesWidget, onToggleRecentWidget)
            }
        }
    }
}

@Composable
private fun MinimalGradientBackdrop(isDarkTheme: Boolean) {
    val colors = if (isDarkTheme) {
        listOf(
            Color(0xFF0E1016),
            Color(0xFF171C2B),
            Color(0xFF10131C)
        )
    } else {
        listOf(
            Color(0xFFEEF2FF),
            Color(0xFFF5F3FF),
            Color(0xFFF8FAFC)
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors))
    )
}

@Composable
private fun WidgetSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun QuickLinkTile(
    link: QuickLinkEntity,
    tileWidth: Dp,
    surfaceAlpha: Float,
    labelColor: Color,
    isEditMode: Boolean,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    cellStepPx: Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDelete: () -> Unit,
    onTogglePin: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit
) {
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(tileWidth)
            .zIndex(if (isDragging) 10f else 0f)
            .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .pointerInput(link.id, canMoveLeft, canMoveRight, cellStepPx) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { isDragging = true },
                    onDragEnd = {
                        isDragging = false
                        dragOffsetX = 0f
                    },
                    onDragCancel = {
                        isDragging = false
                        dragOffsetX = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragOffsetX += dragAmount.x
                        val threshold = (cellStepPx * 0.58f).coerceAtLeast(42f)
                        if (dragOffsetX > threshold && canMoveRight) {
                            onMoveRight()
                            dragOffsetX = 0f
                        } else if (dragOffsetX < -threshold && canMoveLeft) {
                            onMoveLeft()
                            dragOffsetX = 0f
                        }
                    }
                )
            }
            .padding(vertical = 4.dp)
    ) {
        Box {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha),
                tonalElevation = if (isDragging) 10.dp else 4.dp,
                border = if (link.isPinned && isEditMode) {
                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                } else null,
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    SiteFaviconBadge(
                        url = link.url,
                        size = 32.dp,
                        customIconColor = link.customIconColor
                    )
                }
            }
            if (isEditMode) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .size(20.dp)
                        .align(Alignment.TopEnd)
                        .clickable(onClick = onDelete)
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Удалить",
                        tint = Color.White,
                        modifier = Modifier.padding(3.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (link.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .align(Alignment.TopStart)
                        .clickable(onClick = onTogglePin)
                ) {
                    Icon(
                        Icons.Rounded.PushPin,
                        contentDescription = if (link.isPinned) "Открепить" else "Закрепить",
                        tint = if (link.isPinned) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(3.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = link.title,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (isEditMode) {
            Row(
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(top = 2.dp)
            ) {
                if (canMoveLeft) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Переместить влево",
                        tint = labelColor,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(onClick = onMoveLeft)
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (canMoveRight) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Переместить вправо",
                        tint = labelColor,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(onClick = onMoveRight)
                    )
                }
            }
        }
    }
}

@Composable
fun SiteFaviconBadge(
    url: String,
    size: Dp = 28.dp,
    customIconColor: Long = 0L
) {
    val host = remember(url) { Uri.parse(url).host.orEmpty() }
    val faviconUrl = remember(host) {
        if (host.isNotBlank()) "https://www.google.com/s2/favicons?domain=$host&sz=64" else ""
    }
    val fallbackBg = if (customIconColor != 0L) {
        Color(customIconColor)
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val fallbackFg = if (customIconColor != 0L) Color.White else MaterialTheme.colorScheme.primary

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
    ) {
        if (faviconUrl.isNotBlank() && customIconColor == 0L) {
            SubcomposeAsyncImage(
                model = faviconUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(fallbackBg)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = fallbackFg,
                            modifier = Modifier.size(size * 0.56f)
                        )
                    }
                },
                error = {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(fallbackBg)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = fallbackFg,
                            modifier = Modifier.size(size * 0.56f)
                        )
                    }
                },
                success = { successState ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = 0.94f))
                    ) {
                        androidx.compose.foundation.Image(
                            painter = successState.painter,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(2.dp)
                                .clip(CircleShape)
                        )
                    }
                }
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(fallbackBg)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = fallbackFg,
                    modifier = Modifier.size(size * 0.56f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickLinkEditDialog(
    initialTitle: String,
    initialUrl: String,
    initialPinned: Boolean,
    initialColor: Long,
    dialogTitle: String,
    onDismiss: () -> Unit,
    onSave: (title: String, url: String, isPinned: Boolean, color: Long) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var url by remember { mutableStateOf(initialUrl) }
    var isPinned by remember { mutableStateOf(initialPinned) }
    var selectedColor by remember { mutableStateOf(initialColor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Адрес (URL)") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Закрепить сверху", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = isPinned, onCheckedChange = { isPinned = it })
                }
                Text("Иконка и цвет", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    quickLinkColorPalette.forEach { (colorVal, label) ->
                        val isSelected = selectedColor == colorVal
                        Surface(
                            shape = CircleShape,
                            color = if (colorVal == 0L) MaterialTheme.colorScheme.surfaceVariant else Color(colorVal),
                            border = BorderStroke(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable { selectedColor = colorVal }
                        ) {
                            if (colorVal == 0L) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("А", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            } else if (isSelected) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Check, contentDescription = label, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (url.isNotBlank()) onSave(title, url, isPinned, selectedColor) },
                enabled = url.isNotBlank()
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
