package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.TabUnselected
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ui.components.NexaLogoMark
import com.example.ui.model.BrowserTab
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabSwitcherScreen(
    tabs: List<BrowserTab>,
    activeTabId: String,
    showPreviews: Boolean,
    hasClosedTabs: Boolean,
    onBack: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onMoveTab: (from: Int, to: Int) -> Unit,
    onAssignTabGroup: (tabId: String, groupName: String?) -> Unit,
    onNewTab: (isPrivate: Boolean) -> Unit,
    onRestoreClosedTab: () -> Unit,
    onCloseAllTabs: (privateOnly: Boolean) -> Unit,
    onExitIncognito: () -> Unit,
    onSwitchMode: (toPrivate: Boolean) -> Unit,
    onDuplicateTab: (String) -> Unit = {},
    onCloseOtherTabs: (String) -> Unit = {}
) {
    var showPrivateOnly by remember {
        mutableStateOf(tabs.firstOrNull { it.id == activeTabId }?.isPrivate == true)
    }
    var selectedGroup by remember { mutableStateOf<String?>(null) }
    var editingGroupForTab by remember { mutableStateOf<BrowserTab?>(null) }
    var showCloseAllConfirm by remember { mutableStateOf(false) }

    val privateCount = remember(tabs) { tabs.count { it.isPrivate } }
    val normalCount = remember(tabs) { tabs.count { !it.isPrivate } }
    val modeTabs = remember(tabs, showPrivateOnly) {
        tabs.filter { it.isPrivate == showPrivateOnly }
    }
    val groupNames = remember(modeTabs) {
        modeTabs.mapNotNull { it.groupName?.takeIf { g -> g.isNotBlank() } }.distinct()
    }
    val displayed = remember(modeTabs, selectedGroup) {
        if (selectedGroup == null || showPrivateOnly) modeTabs
        else modeTabs.filter { it.groupName == selectedGroup }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (showPrivateOnly) "Инкогнито ($privateCount)" else "Вкладки ($normalCount)",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (hasClosedTabs && !showPrivateOnly) {
                        IconButton(onClick = onRestoreClosedTab) {
                            Icon(Icons.Rounded.Restore, contentDescription = "Восстановить вкладку")
                        }
                    }
                    if (showPrivateOnly && privateCount > 0) {
                        TextButton(
                            onClick = onExitIncognito,
                            modifier = Modifier.testTag("tabs_exit_incognito")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Выйти")
                        }
                    } else if (!showPrivateOnly && normalCount > 0) {
                        IconButton(
                            onClick = { showCloseAllConfirm = true },
                            modifier = Modifier.testTag("tabs_close_all_button")
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Закрыть все")
                        }
                    }
                },
                modifier = Modifier.statusBarsPadding()
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onNewTab(showPrivateOnly) },
                icon = {
                    Icon(
                        if (showPrivateOnly) Icons.Rounded.VisibilityOff else Icons.Rounded.Add,
                        contentDescription = null
                    )
                },
                text = { Text(if (showPrivateOnly) "Приватная" else "Новая вкладка") },
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("new_tab_fab")
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                FilterChip(
                    selected = !showPrivateOnly,
                    onClick = {
                        showPrivateOnly = false
                        selectedGroup = null
                    },
                    label = { Text("Обычные ($normalCount)") },
                    modifier = Modifier.testTag("normal_tabs_filter")
                )
                FilterChip(
                    selected = showPrivateOnly,
                    onClick = {
                        showPrivateOnly = true
                        selectedGroup = null
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Инкогнито ($privateCount)") },
                    modifier = Modifier.testTag("private_tabs_filter")
                )
            }

            if (!showPrivateOnly && groupNames.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        FilterChip(
                            selected = selectedGroup == null,
                            onClick = { selectedGroup = null },
                            label = { Text("Все группы") }
                        )
                    }
                    items(groupNames) { group ->
                        FilterChip(
                            selected = selectedGroup == group,
                            onClick = { selectedGroup = if (selectedGroup == group) null else group },
                            leadingIcon = {
                                Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            label = { Text(group) }
                        )
                    }
                }
            }

            if (privateCount > 0 && showPrivateOnly) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Закрытие всех приватных вкладок очищает cookies и возвращает в обычный режим.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onExitIncognito,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.secondary
                            )
                        ) {
                            Text("Закрыть все", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            if (displayed.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (showPrivateOnly) Icons.Rounded.VisibilityOff else Icons.Rounded.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (showPrivateOnly) "Нет приватных вкладок" else "Нет открытых вкладок",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TextButton(onClick = { onNewTab(showPrivateOnly) }) {
                                Text("Создать вкладку")
                            }
                            if (showPrivateOnly) {
                                TextButton(onClick = { onSwitchMode(false) }) {
                                    Text("Вернуться в обычный")
                                }
                            }
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(displayed, key = { _, item -> item.id }) { _, tab ->
                        val globalIndex = tabs.indexOfFirst { it.id == tab.id }
                        TabPreviewCard(
                            tab = tab,
                            isActive = tab.id == activeTabId,
                            showPreview = showPreviews,
                            canMovePrev = globalIndex > 0,
                            canMoveNext = globalIndex in 0 until tabs.lastIndex,
                            canCloseOthers = modeTabs.size > 1,
                            onSelect = { onSelectTab(tab.id) },
                            onClose = { onCloseTab(tab.id) },
                            onDuplicate = { onDuplicateTab(tab.id) },
                            onCloseOthers = { onCloseOtherTabs(tab.id) },
                            onMovePrev = { onMoveTab(globalIndex, globalIndex - 1) },
                            onMoveNext = { onMoveTab(globalIndex, globalIndex + 1) },
                            onEditGroup = { if (!tab.isPrivate) editingGroupForTab = tab }
                        )
                    }
                }
            }
        }
    }

    if (showCloseAllConfirm) {
        AlertDialog(
            onDismissRequest = { showCloseAllConfirm = false },
            title = { Text("Закрыть все вкладки?") },
            text = { Text("Все открытые обычные вкладки ($normalCount) будут закрыты и заменены одной пустой вкладкой.") },
            confirmButton = {
                Button(
                    onClick = {
                        showCloseAllConfirm = false
                        onCloseAllTabs(false)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_close_all_tabs_btn")
                ) {
                    Text("Закрыть все")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCloseAllConfirm = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    editingGroupForTab?.let { targetTab ->
        TabGroupDialog(
            initialGroup = targetTab.groupName.orEmpty(),
            existingGroups = groupNames,
            onDismiss = { editingGroupForTab = null },
            onSave = { nextGroup ->
                onAssignTabGroup(targetTab.id, nextGroup.trim().ifBlank { null })
                editingGroupForTab = null
            }
        )
    }
}

@Composable
private fun TabPreviewCard(
    tab: BrowserTab,
    isActive: Boolean,
    showPreview: Boolean,
    canMovePrev: Boolean,
    canMoveNext: Boolean,
    canCloseOthers: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    onDuplicate: () -> Unit,
    onCloseOthers: () -> Unit,
    onMovePrev: () -> Unit,
    onMoveNext: () -> Unit,
    onEditGroup: () -> Unit
) {
    var showCardMenu by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (isActive) 8.dp else 2.dp,
        border = BorderStroke(
            width = if (isActive) 2.5.dp else 1.dp,
            color = if (isActive) {
                if (tab.isPrivate) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onSelect)
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                if (tab.isHomePage) {
                    NexaLogoMark(size = 18.dp, animated = false)
                } else {
                    SiteFaviconBadge(url = tab.url, size = 18.dp)
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = tab.title.ifBlank { Uri.parse(tab.url).host ?: "Новая вкладка" },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    IconButton(
                        onClick = { showCardMenu = true },
                        modifier = Modifier
                            .size(26.dp)
                            .testTag("tab_card_menu_${tab.id}")
                    ) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "Действия с вкладкой",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showCardMenu,
                        onDismissRequest = { showCardMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Дублировать вкладку") },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showCardMenu = false
                                onDuplicate()
                            }
                        )
                        if (canCloseOthers) {
                            DropdownMenuItem(
                                text = { Text("Закрыть остальные") },
                                leadingIcon = { Icon(Icons.Rounded.TabUnselected, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showCardMenu = false
                                    onCloseOthers()
                                }
                            )
                        }
                        if (!tab.isPrivate) {
                            DropdownMenuItem(
                                text = { Text("Группа") },
                                leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showCardMenu = false
                                    onEditGroup()
                                }
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Закрыть вкладку",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.88f)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                            )
                        )
                    )
            ) {
                val thumbFile = tab.thumbnailPath?.let { File(it) }
                if (showPreview && !tab.isPrivate && !tab.isHomePage && thumbFile != null && thumbFile.exists()) {
                    AsyncImage(
                        model = thumbFile,
                        contentDescription = tab.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (tab.isPrivate) {
                            Icon(
                                Icons.Rounded.VisibilityOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(36.dp)
                            )
                        } else {
                            NexaLogoMark(size = 44.dp, animated = false)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (tab.isHomePage) "Стартовая" else (Uri.parse(tab.url).host ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }

                if (!tab.isPrivate && !tab.groupName.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onEditGroup)
                    ) {
                        Text(
                            text = tab.groupName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                IconButton(
                    onClick = onMovePrev,
                    enabled = canMovePrev,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Переместить назад",
                        modifier = Modifier.size(15.dp)
                    )
                }
                if (isActive) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                        Text(
                            "Активна",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                } else if (!tab.isPrivate) {
                    IconButton(onClick = onEditGroup, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Rounded.Folder,
                            contentDescription = "Группа вкладки",
                            tint = if (tab.groupName != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onMoveNext,
                    enabled = canMoveNext,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Переместить вперёд",
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TabGroupDialog(
    initialGroup: String,
    existingGroups: List<String>,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var groupText by remember { mutableStateOf(initialGroup) }
    val presets = (listOf("Работа", "Учёба", "Покупки", "Чтение") + existingGroups).distinct()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Группа вкладки") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = groupText,
                    onValueChange = { groupText = it },
                    label = { Text("Название группы") },
                    placeholder = { Text("Например: Работа") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(presets) { preset ->
                        FilterChip(
                            selected = groupText == preset,
                            onClick = { groupText = preset },
                            label = { Text(preset) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(groupText) }) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            Row {
                if (initialGroup.isNotBlank()) {
                    TextButton(onClick = { onSave("") }) { Text("Убрать") }
                }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        }
    )
}
