package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyRow
import com.example.manager.SearchSuggestion
import com.example.manager.SuggestionSource
import com.example.manager.TranslationLanguage
import com.example.ui.model.AutofillSuggestion
import com.example.ui.model.BrowserTab
import com.example.ui.model.TranslationState
import com.example.ui.screens.SiteFaviconBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NexaDangerRed
import com.example.ui.theme.NexaSecureGreen
import com.example.ui.theme.NexaWarningAmber

@Composable
fun NexaAddressBar(
    tab: BrowserTab,
    isFocused: Boolean,
    suggestions: List<SearchSuggestion>,
    onFocusChange: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onRefreshOrStop: () -> Unit,
    onShowSecurityInfo: () -> Unit,
    onShare: () -> Unit,
    onQrScan: () -> Unit,
    onVoiceSearch: () -> Unit,
    onExitIncognito: () -> Unit,
    onSwitchTab: (Int) -> Unit = {},
    showStatusBarPadding: Boolean = true,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val focusRequester = remember { FocusRequester() }
    var fieldValue by remember(tab.id, tab.url, isFocused) {
        val text = if (isFocused) tab.url else displayUrl(tab)
        mutableStateOf(
            TextFieldValue(
                text = text,
                selection = if (isFocused) TextRange(0, text.length) else TextRange.Zero
            )
        )
    }

    LaunchedEffect(isFocused) {
        if (isFocused) {
            fieldValue = TextFieldValue(
                text = tab.url,
                selection = TextRange(0, tab.url.length)
            )
            runCatching { focusRequester.requestFocus() }
        }
    }

    val smoothProgress by animateFloatAsState(
        targetValue = (tab.progress.coerceIn(0, 100)) / 100f,
        animationSpec = tween(durationMillis = 180),
        label = "address_progress"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .then(if (showStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            shadowElevation = 2.dp,
            border = BorderStroke(
                width = 1.dp,
                color = if (tab.isPrivate) MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (!isFocused) {
                        Modifier.pointerInput(tab.id, isFocused) {
                            var totalDrag = 0f
                            var handled = false
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    totalDrag = 0f
                                    handled = false
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    if (!handled) {
                                        totalDrag += dragAmount
                                        if (totalDrag > 72f) {
                                            handled = true
                                            onSwitchTab(-1)
                                        } else if (totalDrag < -72f) {
                                            handled = true
                                            onSwitchTab(1)
                                        }
                                    }
                                }
                            )
                        }
                    } else Modifier
                )
                .testTag("address_bar")
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = 6.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (!tab.isHomePage && !isFocused) onShowSecurityInfo() else onFocusChange(true)
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("security_icon_button")
                    ) {
                        val icon = when {
                            tab.isPrivate -> Icons.Rounded.VisibilityOff
                            tab.isHomePage -> Icons.Rounded.Search
                            tab.isSecure -> Icons.Rounded.Lock
                            tab.isHttpInsecure -> Icons.Rounded.Warning
                            else -> Icons.Rounded.Public
                        }
                        val tint = when {
                            tab.isPrivate -> MaterialTheme.colorScheme.secondary
                            tab.isSecure -> NexaSecureGreen
                            tab.isHttpInsecure -> NexaWarningAmber
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Icon(icon, contentDescription = "Статус соединения", tint = tint, modifier = Modifier.size(19.dp))
                    }

                    if (isFocused) {
                        BasicTextField(
                            value = fieldValue,
                            onValueChange = { next ->
                                fieldValue = next
                                onQueryChange(next.text)
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = { onSubmit(fieldValue.text) }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                                .testTag("omnibox_input"),
                            decorationBox = { inner ->
                                if (fieldValue.text.isEmpty()) {
                                    Text(
                                        text = "Поиск или адрес сайта",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                inner()
                            }
                        )
                        if (fieldValue.text.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    fieldValue = TextFieldValue("")
                                    onQueryChange("")
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Очистить", modifier = Modifier.size(19.dp))
                            }
                        } else {
                            IconButton(onClick = onVoiceSearch, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.Mic, contentDescription = "Голосовой поиск", modifier = Modifier.size(19.dp))
                            }
                            IconButton(onClick = onQrScan, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.QrCodeScanner, contentDescription = "QR-сканер", modifier = Modifier.size(19.dp))
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clickable { onFocusChange(true) },
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = displayUrl(tab),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (tab.isPrivate) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f),
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(onClick = onExitIncognito)
                                    .testTag("address_exit_incognito")
                            ) {
                                Text(
                                    text = "Выйти",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (!tab.isHomePage) {
                            IconButton(
                                onClick = onShare,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Share,
                                    contentDescription = "Поделиться",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onRefreshOrStop,
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("refresh_stop_button")
                            ) {
                                Icon(
                                    imageVector = if (tab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                    contentDescription = if (tab.isLoading) "Остановить загрузку" else "Обновить страницу",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        } else {
                            IconButton(onClick = onQrScan, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Rounded.QrCodeScanner, contentDescription = "QR-сканер", modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }

                // Single clean WebView loading progress bar
                AnimatedVisibility(visible = tab.isLoading && !tab.isHomePage && !isFocused && tab.progress < 100) {
                    LinearProgressIndicator(
                        progress = { smoothProgress },
                        color = if (tab.isPrivate) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .testTag("address_single_progress")
                    )
                }
            }
        }

        AnimatedVisibility(visible = !isFocused && tab.pageLoadError != null && !tab.isHomePage) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = NexaDangerRed.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, NexaDangerRed.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = NexaDangerRed, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = tab.pageLoadError ?: "Ошибка загрузки",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRefreshOrStop) {
                        Text("Повторить")
                    }
                }
            }
        }

        AnimatedVisibility(visible = isFocused) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (tab.url.isNotBlank()) {
                            QuickPillChip(
                                icon = Icons.Rounded.ContentCopy,
                                label = "Копировать",
                                onClick = { clipboard.setText(AnnotatedString(tab.url)) }
                            )
                        }
                        val clipText = clipboard.getText()?.text
                        if (!clipText.isNullOrBlank()) {
                            QuickPillChip(
                                icon = Icons.Rounded.ContentPaste,
                                label = "Вставить",
                                onClick = { onSubmit(clipText) }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        QuickPillChip(
                            icon = Icons.Rounded.Close,
                            label = "Отмена",
                            onClick = { onFocusChange(false) }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    LazyColumn(
                        modifier = Modifier.height((suggestions.size.coerceIn(1, 6) * 52).dp)
                    ) {
                        items(suggestions) { item ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSubmit(item.url ?: item.text) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                val icon = when (item.source) {
                                    SuggestionSource.DIRECT_URL -> Icons.Rounded.Public
                                    SuggestionSource.HISTORY -> Icons.Rounded.History
                                    SuggestionSource.BOOKMARK -> Icons.Rounded.Bookmark
                                    SuggestionSource.QUERY_HISTORY -> Icons.Rounded.History
                                    SuggestionSource.WEB_SUGGESTION -> Icons.Rounded.Search
                                }
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!item.url.isNullOrBlank() && item.url != item.text) {
                                        Text(
                                            text = item.url,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        val fill = item.url ?: item.text
                                        fieldValue = TextFieldValue(fill, TextRange(fill.length))
                                        onQueryChange(fill)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.NorthWest,
                                        contentDescription = "Подставить",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NexaKeyboardOmniboxOverlay(
    tab: BrowserTab,
    suggestions: List<SearchSuggestion>,
    onDismiss: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onQrScan: () -> Unit,
    onVoiceSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    var fieldValue by remember(tab.id, tab.url) {
        val initial = tab.url
        mutableStateOf(
            TextFieldValue(
                text = initial,
                selection = TextRange(0, initial.length)
            )
        )
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("omnibox_keyboard_overlay")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
        Column(
            verticalArrangement = Arrangement.Bottom,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .pointerInput(Unit) { detectTapGestures {} }
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 8.dp,
                border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    if (suggestions.isNotEmpty()) {
                        LazyColumn(
                            reverseLayout = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                        ) {
                            items(suggestions) { item ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSubmit(item.url ?: item.text) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    val icon = when (item.source) {
                                        SuggestionSource.DIRECT_URL -> Icons.Rounded.Public
                                        SuggestionSource.HISTORY -> Icons.Rounded.History
                                        SuggestionSource.BOOKMARK -> Icons.Rounded.Bookmark
                                        SuggestionSource.QUERY_HISTORY -> Icons.Rounded.History
                                        SuggestionSource.WEB_SUGGESTION -> Icons.Rounded.Search
                                    }
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!item.url.isNullOrBlank() && item.url != item.text) {
                                            Text(
                                                text = item.url,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            val fill = item.url ?: item.text
                                            fieldValue = TextFieldValue(fill, TextRange(fill.length))
                                            onQueryChange(fill)
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.NorthWest,
                                            contentDescription = "Подставить",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (tab.url.isNotBlank()) {
                            QuickPillChip(
                                icon = Icons.Rounded.ContentCopy,
                                label = "Копировать",
                                onClick = { clipboard.setText(AnnotatedString(tab.url)) }
                            )
                        }
                        val clipText = clipboard.getText()?.text
                        if (!clipText.isNullOrBlank()) {
                            QuickPillChip(
                                icon = Icons.Rounded.ContentPaste,
                                label = "Вставить",
                                onClick = { onSubmit(clipText) }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        QuickPillChip(
                            icon = Icons.Rounded.Close,
                            label = "Отмена",
                            onClick = onDismiss
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 10.dp,
                border = BorderStroke(
                    width = 1.2.dp,
                    color = if (tab.isPrivate) MaterialTheme.colorScheme.secondary.copy(alpha = 0.75f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("omnibox_docked_bar")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 8.dp)
                ) {
                    Icon(
                        imageVector = if (tab.isPrivate) Icons.Rounded.VisibilityOff else Icons.Rounded.Search,
                        contentDescription = null,
                        tint = if (tab.isPrivate) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(start = 4.dp, end = 8.dp)
                            .size(20.dp)
                    )

                    BasicTextField(
                        value = fieldValue,
                        onValueChange = { next ->
                            fieldValue = next
                            onQueryChange(next.text)
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(
                            onGo = { onSubmit(fieldValue.text) }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .testTag("omnibox_input"),
                        decorationBox = { inner ->
                            if (fieldValue.text.isEmpty()) {
                                Text(
                                    text = "Поиск или адрес сайта",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            inner()
                        }
                    )

                    if (fieldValue.text.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                fieldValue = TextFieldValue("")
                                onQueryChange("")
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Очистить", modifier = Modifier.size(19.dp))
                        }
                        IconButton(
                            onClick = { onSubmit(fieldValue.text) },
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("omnibox_go_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Перейти",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        IconButton(onClick = onVoiceSearch, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Mic, contentDescription = "Голосовой поиск", modifier = Modifier.size(19.dp))
                        }
                        IconButton(onClick = onQrScan, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = "QR-сканер", modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TranslationControlBar(
    state: TranslationState,
    onSelectSourceLang: (String) -> Unit,
    onSelectTargetLang: (String) -> Unit,
    onSwapLanguages: () -> Unit,
    onTranslate: () -> Unit,
    onShowOriginal: () -> Unit,
    onClose: () -> Unit
) {
    if (!state.isBarVisible) return
    var srcMenuExpanded by remember { mutableStateOf(false) }
    var tgtMenuExpanded by remember { mutableStateOf(false) }
    val targetLang = remember(state.targetLangCode) {
        TranslationLanguage.fromCode(state.targetLangCode)
    }
    val sourceLabel = remember(state.sourceLangCode, state.detectedSourceLang) {
        if (state.sourceLangCode == "auto" && !state.detectedSourceLang.isNullOrBlank()) {
            "Авто (${TranslationLanguage.labelForSource(state.detectedSourceLang)})"
        } else {
            TranslationLanguage.labelForSource(state.sourceLangCode)
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("translation_control_bar"),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    Icons.Rounded.Translate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))

                // Source language selector ("Перевести с")
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { srcMenuExpanded = true }
                        .testTag("translate_source_lang_btn")
                ) {
                    Text(
                        text = sourceLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                    )
                }

                IconButton(
                    onClick = onSwapLanguages,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("translate_swap_btn")
                ) {
                    Icon(
                        Icons.Rounded.SwapHoriz,
                        contentDescription = "Поменять языки",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Target language selector ("Перевести на")
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { tgtMenuExpanded = true }
                        .testTag("translate_target_lang_btn")
                ) {
                    Text(
                        text = targetLang.labelRu,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                    )
                }

                Spacer(Modifier.weight(1f))

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("translate_close_btn")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть переводчик", modifier = Modifier.size(17.dp))
                }
            }

            Spacer(Modifier.height(6.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.isTranslating) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Переводим страницу…", style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    Button(
                        onClick = onTranslate,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("translate_action_btn")
                    ) {
                        Text("Перевести", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                    }
                    if (state.isTranslated) {
                        OutlinedButton(
                            onClick = onShowOriginal,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("translate_original_btn")
                        ) {
                            Text("Показать оригинал", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            state.errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelSmall,
                    color = NexaDangerRed,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }

    if (srcMenuExpanded) {
        LanguagePickerDialog(
            title = "Язык оригинала",
            includeAutoDetect = true,
            selectedCode = state.sourceLangCode,
            onSelectCode = {
                srcMenuExpanded = false
                onSelectSourceLang(it)
            },
            onDismiss = { srcMenuExpanded = false }
        )
    }

    if (tgtMenuExpanded) {
        LanguagePickerDialog(
            title = "Перевести на язык",
            includeAutoDetect = false,
            selectedCode = state.targetLangCode,
            onSelectCode = {
                tgtMenuExpanded = false
                onSelectTargetLang(it)
            },
            onDismiss = { tgtMenuExpanded = false }
        )
    }
}

@Composable
fun LanguagePickerDialog(
    title: String,
    includeAutoDetect: Boolean,
    selectedCode: String,
    onSelectCode: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredLanguages = remember(searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) TranslationLanguage.entries
        else TranslationLanguage.entries.filter {
            it.labelRu.contains(q, ignoreCase = true) || it.code.contains(q, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("language_picker_dialog"),
        title = { Text(title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Поиск языка…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("language_picker_search_input")
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                ) {
                    if (includeAutoDetect && (searchQuery.isBlank() || "автоопределение".contains(searchQuery.trim(), ignoreCase = true))) {
                        item(key = "auto") {
                            val selected = selectedCode.equals("auto", ignoreCase = true)
                            LanguageOptionRow(
                                label = "Автоопределение",
                                codeLabel = "auto",
                                selected = selected,
                                onClick = { onSelectCode("auto") }
                            )
                        }
                    }
                    items(filteredLanguages, key = { it.code }) { lang ->
                        val selected = selectedCode.equals(lang.code, ignoreCase = true)
                        LanguageOptionRow(
                            label = lang.labelRu,
                            codeLabel = lang.code.uppercase(),
                            selected = selected,
                            onClick = { onSelectCode(lang.code) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

@Composable
private fun LanguageOptionRow(
    label: String,
    codeLabel: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("lang_option_$codeLabel")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = codeLabel,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMono,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Выбрано",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickPillChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(text = label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
        }
    }
}

private fun displayUrl(tab: BrowserTab): String {
    if (tab.isHomePage) return "Поиск или веб-адрес"
    val host = Uri.parse(tab.url).host
    return host?.removePrefix("www.") ?: tab.url
}

@Composable
fun NexaBottomBar(
    visible: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    tabCount: Int,
    isPrivate: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onHome: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenMenu: () -> Unit,
    onSwitchTab: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }),
        exit = slideOutVertically(targetOffsetY = { it }),
        modifier = modifier
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    var totalDrag = 0f
                    var handled = false
                    detectHorizontalDragGestures(
                        onDragStart = {
                            totalDrag = 0f
                            handled = false
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            if (!handled) {
                                totalDrag += dragAmount
                                if (totalDrag > 68f) {
                                    handled = true
                                    onSwitchTab(-1)
                                } else if (totalDrag < -68f) {
                                    handled = true
                                    onSwitchTab(1)
                                }
                            }
                        }
                    )
                }
                .testTag("bottom_bar_surface")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(58.dp)
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BouncyBarIcon(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    description = "Назад",
                    enabled = canGoBack,
                    testTag = "nav_back_button",
                    onClick = onBack
                )
                BouncyBarIcon(
                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                    description = "Вперёд",
                    enabled = canGoForward,
                    testTag = "nav_forward_button",
                    onClick = onForward
                )
                BouncyBarIcon(
                    icon = Icons.Rounded.Home,
                    description = "Домой",
                    enabled = true,
                    testTag = "nav_home_button",
                    onClick = onHome
                )

                NexaTabCounterButton(
                    count = tabCount,
                    isPrivate = isPrivate,
                    onClick = onOpenTabs
                )

                BouncyBarIcon(
                    icon = Icons.Rounded.Menu,
                    description = "Меню",
                    enabled = true,
                    testTag = "nav_menu_button",
                    onClick = onOpenMenu
                )
            }
        }
    }
}

@Composable
fun NexaTabCounterButton(
    count: Int,
    isPrivate: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, spring(), label = "tab_counter_scale")
    val borderColor = if (isPrivate) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
    val textColor = if (isPrivate) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface

    IconButton(
        onClick = onClick,
        interactionSource = interaction,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("nav_tabs_button")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(21.dp)
                .scale(scale)
                .testTag("tab_counter_square_box")
        ) {
            Canvas(modifier = Modifier.size(21.dp)) {
                val strokePx = 1.9.dp.toPx()
                val halfStroke = strokePx / 2f
                val cornerPx = 4.dp.toPx()
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(halfStroke, halfStroke),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = Stroke(width = strokePx)
                )
            }
            AnimatedContent(
                targetState = count,
                transitionSpec = {
                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.78f)) togetherWith
                        (fadeOut(tween(120)) + scaleOut(targetScale = 1.15f))
                },
                label = "tab_count_anim"
            ) { value ->
                val label = if (value > 99) "99+" else value.toString()
                Text(
                    text = label,
                    style = TextStyle(
                        fontFamily = JetBrainsMono,
                        fontSize = when {
                            value > 99 -> 8.sp
                            value >= 10 -> 10.sp
                            else -> 11.sp
                        },
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = textColor,
                        textAlign = TextAlign.Center,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun AutofillSuggestionBar(
    suggestions: List<AutofillSuggestion>,
    onSelect: (Long) -> Unit,
    onOpenPasswords: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (suggestions.isEmpty()) return
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 8.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("autofill_suggestion_bar")
    ) {
        LazyRow(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(suggestions, key = { it.id }) { item ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelect(item.id) }
                        .testTag("autofill_chip_${item.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = item.username.ifBlank { item.host },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            item {
                TextButton(
                    onClick = onOpenPasswords,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Пароли", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun BouncyBarIcon(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.85f else 1f, spring(), label = "icon_scale")

    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f),
            modifier = Modifier
                .size(23.dp)
                .scale(scale)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexaBrowserMenuSheet(
    tab: BrowserTab,
    isBookmarked: Boolean,
    isDesktopUa: Boolean,
    isAdBlockEnabled: Boolean,
    isVpnConnected: Boolean = false,
    vpnServerLabel: String = "",
    sessionBlockedCount: Int,
    pageZoom: Int,
    onDismiss: () -> Unit,
    onNewTab: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onExitIncognito: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenPasswords: () -> Unit,
    onOpenExtensions: () -> Unit = {},
    onOpenVpn: () -> Unit = {},
    onOpenQrScanner: () -> Unit,
    onTranslate: () -> Unit,
    onReaderMode: () -> Unit,
    onFindInPage: () -> Unit,
    onToggleAdBlock: () -> Unit,
    onSaveOffline: () -> Unit,
    onShare: () -> Unit,
    onShareQr: () -> Unit,
    onTakeScreenshot: () -> Unit = {},
    onSavePdf: () -> Unit = {},
    onPrint: () -> Unit = {},
    onPinToHome: () -> Unit = {},
    onOpenAdBlockLog: () -> Unit = {},
    onEnterPip: () -> Unit = {},
    onFullscreen: () -> Unit,
    onToggleDesktopUa: () -> Unit,
    onOpenSiteSettings: () -> Unit,
    onClearSiteData: () -> Unit,
    onZoomChange: (Int) -> Unit,
    onShowSiteInfo: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        scrimColor = BottomSheetDefaults.ScrimColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                NexaLogoMark(size = 28.dp, animated = false)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Меню",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    onDismiss()
                    onOpenSettings()
                }) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Настройки")
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть меню")
                }
            }

            if (tab.isPrivate) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onDismiss()
                            onExitIncognito()
                        }
                        .testTag("menu_exit_incognito")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.VisibilityOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Выйти из режима инкогнито",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Prominent Nexa VPN Quick Access Card (always visible without scrolling)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (isVpnConnected) {
                    NexaSecureGreen.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isVpnConnected) {
                        NexaSecureGreen.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable {
                        onDismiss()
                        onOpenVpn()
                    }
                    .testTag("menu_vpn_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isVpnConnected) {
                            NexaSecureGreen.copy(alpha = 0.22f)
                        } else {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.VpnLock,
                                contentDescription = "Nexa VPN",
                                tint = if (isVpnConnected) NexaSecureGreen else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Nexa VPN",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isVpnConnected && vpnServerLabel.isNotBlank()) {
                                "Подключён · $vpnServerLabel"
                            } else {
                                "Отключён · Нажмите для выбора сервера"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isVpnConnected) NexaSecureGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = if (isVpnConnected) NexaSecureGreen else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Row 1: Новая вкладка, Инкогнито, Расширения
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MenuGridTile(Icons.Rounded.Add, "Новая вкладка", modifier = Modifier.weight(1f)) {
                        onDismiss(); onNewTab()
                    }
                    MenuGridTile(
                        icon = Icons.Rounded.VisibilityOff,
                        label = if (tab.isPrivate) "Выйти" else "Инкогнито",
                        highlighted = tab.isPrivate,
                        modifier = Modifier.weight(1f)
                    ) {
                        onDismiss()
                        if (tab.isPrivate) onExitIncognito() else onNewPrivateTab()
                    }
                    MenuGridTile(
                        icon = Icons.Rounded.Extension,
                        label = "Расширения",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_extensions_tile")
                    ) {
                        onDismiss()
                        onOpenExtensions()
                    }
                }

                // Row 2: Закладки, История, Загрузки
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MenuGridTile(Icons.Rounded.Bookmark, "Закладки", modifier = Modifier.weight(1f)) {
                        onDismiss(); onOpenBookmarks()
                    }
                    MenuGridTile(Icons.Rounded.History, "История", modifier = Modifier.weight(1f)) {
                        onDismiss(); onOpenHistory()
                    }
                    MenuGridTile(Icons.Rounded.Download, "Загрузки", modifier = Modifier.weight(1f)) {
                        onDismiss(); onOpenDownloads()
                    }
                }

                // Row 3: Пароли, VPN, Перевести
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MenuGridTile(Icons.Rounded.Key, "Пароли", modifier = Modifier.weight(1f)) {
                        onDismiss(); onOpenPasswords()
                    }
                    MenuGridTile(
                        icon = Icons.Rounded.VpnLock,
                        label = if (isVpnConnected && vpnServerLabel.isNotBlank()) "VPN: $vpnServerLabel" else "VPN",
                        highlighted = isVpnConnected,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_vpn_tile")
                    ) {
                        onDismiss(); onOpenVpn()
                    }
                    MenuGridTile(Icons.Rounded.Translate, "Перевести", enabled = !tab.isHomePage, modifier = Modifier.weight(1f)) {
                        onDismiss(); onTranslate()
                    }
                }

                // Row 4: Чтение, Найти, В закладки
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MenuGridTile(Icons.AutoMirrored.Rounded.MenuBook, "Чтение", enabled = !tab.isHomePage, modifier = Modifier.weight(1f)) {
                        onDismiss(); onReaderMode()
                    }
                    MenuGridTile(Icons.Rounded.FindInPage, "Найти", enabled = !tab.isHomePage, modifier = Modifier.weight(1f)) {
                        onDismiss(); onFindInPage()
                    }
                    MenuGridTile(
                        icon = if (isBookmarked) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                        label = if (isBookmarked) "В закладках" else "В закладки",
                        enabled = !tab.isHomePage,
                        highlighted = isBookmarked,
                        modifier = Modifier.weight(1f)
                    ) {
                        onDismiss()
                        onToggleBookmark()
                    }
                }

                // Row 5: Скриншот, В PDF, Видео в окне
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MenuGridTile(
                        icon = Icons.Rounded.PhotoCamera,
                        label = "Скриншот",
                        enabled = !tab.isHomePage,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_screenshot_tile")
                    ) {
                        onDismiss(); onTakeScreenshot()
                    }
                    MenuGridTile(
                        icon = Icons.Rounded.PictureAsPdf,
                        label = "В PDF",
                        enabled = !tab.isHomePage,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_save_pdf_tile")
                    ) {
                        onDismiss(); onSavePdf()
                    }
                    MenuGridTile(
                        icon = Icons.Rounded.PictureInPictureAlt,
                        label = "Видео в окне",
                        enabled = !tab.isHomePage,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_pip_tile")
                    ) {
                        onDismiss(); onEnterPip()
                    }
                }

                // Row 6: Поделиться, Версия ПК, Блок рекламы
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MenuGridTile(Icons.Rounded.Share, "Поделиться", enabled = !tab.isHomePage, modifier = Modifier.weight(1f)) {
                        onDismiss(); onShare()
                    }
                    MenuGridTile(
                        icon = Icons.Rounded.DesktopWindows,
                        label = "Версия ПК",
                        enabled = !tab.isHomePage,
                        highlighted = isDesktopUa,
                        modifier = Modifier.weight(1f)
                    ) {
                        onDismiss(); onToggleDesktopUa()
                    }
                    MenuGridTile(
                        icon = Icons.Rounded.Shield,
                        label = if (isAdBlockEnabled) {
                            if (tab.blockedTrackersCount > 0) "Блок: ${tab.blockedTrackersCount}" else "Блок: Вкл"
                        } else "Блок: Выкл",
                        highlighted = isAdBlockEnabled,
                        modifier = Modifier.weight(1f)
                    ) {
                        onToggleAdBlock()
                    }
                }

                // Row 7: Офлайн, QR-код, Весь экран
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MenuGridTile(Icons.Rounded.SaveAlt, "Офлайн", enabled = !tab.isHomePage, modifier = Modifier.weight(1f)) {
                        onDismiss(); onSaveOffline()
                    }
                    MenuGridTile(Icons.Rounded.QrCodeScanner, "QR-код", modifier = Modifier.weight(1f)) {
                        onDismiss(); onOpenQrScanner()
                    }
                    MenuGridTile(Icons.Rounded.Fullscreen, "Весь экран", enabled = !tab.isHomePage, modifier = Modifier.weight(1f)) {
                        onDismiss(); onFullscreen()
                    }
                }

                // Row 8: Очистить кэш, Печать, На экран
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MenuGridTile(
                        icon = Icons.Rounded.CleaningServices,
                        label = "Очистить кэш",
                        enabled = !tab.isHomePage,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_clear_site_tile")
                    ) {
                        onDismiss(); onClearSiteData()
                    }
                    MenuGridTile(
                        icon = Icons.Rounded.Print,
                        label = "Печать",
                        enabled = !tab.isHomePage,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_print_tile")
                    ) {
                        onDismiss(); onPrint()
                    }
                    MenuGridTile(
                        icon = Icons.AutoMirrored.Rounded.AddToHomeScreen,
                        label = "Как приложение",
                        enabled = !tab.isHomePage,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_pin_tile")
                    ) {
                        onDismiss(); onPinToHome()
                    }
                }

                // Row 9: Журнал блокировок
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MenuGridTile(
                        icon = Icons.Rounded.Policy,
                        label = if (sessionBlockedCount > 0) "Лог ($sessionBlockedCount)" else "Журнал",
                        highlighted = sessionBlockedCount > 0,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_adblock_log_tile")
                    ) {
                        onDismiss(); onOpenAdBlockLog()
                    }
                    Spacer(Modifier.weight(2f))
                }
            }

            Spacer(Modifier.height(10.dp))

            // Bottom Zoom Control
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.ZoomIn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Масштаб страницы",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onZoomChange((pageZoom - 10).coerceAtLeast(60)) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Уменьшить масштаб", modifier = Modifier.size(16.dp))
                        }
                        Text(
                            text = "$pageZoom%",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = { onZoomChange((pageZoom + 10).coerceAtMost(180)) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Увеличить масштаб", modifier = Modifier.size(16.dp))
                        }
                    }
                    Slider(
                        value = pageZoom.toFloat(),
                        onValueChange = { onZoomChange(it.toInt()) },
                        valueRange = 60f..180f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Current Site Card (Site Info, QR Share, Site Settings)
            if (!tab.isHomePage) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            onDismiss()
                            onShowSiteInfo()
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        SiteFaviconBadge(url = tab.url, size = 30.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tab.title.ifBlank { "Текущий сайт" },
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = buildString {
                                append(Uri.parse(tab.url).host ?: tab.url)
                                if (sessionBlockedCount > 0) append(" · заблокировано $sessionBlockedCount")
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                onDismiss()
                                onClearSiteData()
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CleaningServices,
                                contentDescription = "Очистить данные сайта",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                onDismiss()
                                onOpenSiteSettings()
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = "Настройки сайта",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                onDismiss()
                                onShareQr()
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.QrCode2,
                                contentDescription = "QR-код страницы",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Icon(
                            imageVector = if (tab.isSecure) Icons.Rounded.Lock else Icons.Rounded.Warning,
                            contentDescription = "О сайте",
                            tint = if (tab.isSecure) NexaSecureGreen else NexaWarningAmber,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuGridTile(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor = when {
        highlighted -> MaterialTheme.colorScheme.primaryContainer
        enabled -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val fgColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.36f)
        highlighted -> if (bgColor.luminance() > 0.45f) Color(0xFF11131A) else Color(0xFFF6F7FB)
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = if (highlighted) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else null,
        modifier = modifier
            .height(68.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fgColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
