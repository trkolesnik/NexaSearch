package com.example.vpn

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.screens.formatBytes
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NexaDangerRed
import com.example.ui.theme.NexaSecureGreen
import com.example.ui.theme.NexaWarningAmber
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VpnScreen(
    state: VpnUiState,
    onBack: () -> Unit,
    onConnectToggle: () -> Unit,
    onSelectServer: (String) -> Unit,
    onSelectFastestServer: () -> Unit = {},
    onMeasurePings: () -> Unit,
    onRefreshIp: () -> Unit,
    onAutoReconnectChange: (Boolean) -> Unit,
    onMtuChange: (Int) -> Unit = {},
    onIpv4OnlyChange: (Boolean) -> Unit = {},
    onUsePublicDnsChange: (Boolean) -> Unit = {},
    onImportUri: (Uri) -> Unit,
    onImportRawText: (name: String, rawConf: String) -> Unit,
    onDeleteServer: (String) -> Unit
) {
    var showPasteDialog by remember { mutableStateOf(false) }
    var showStabilitySettings by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableLongStateOf(0L) }

    val activeServer = remember(state.servers, state.activeServerId) {
        state.servers.firstOrNull { it.id == state.activeServerId } ?: state.servers.firstOrNull()
    }

    LaunchedEffect(Unit) {
        onRefreshIp()
    }

    LaunchedEffect(state.status, state.connectedSinceMs) {
        if (state.status == VpnStatus.CONNECTED && state.connectedSinceMs > 0L) {
            while (true) {
                elapsedSec = ((System.currentTimeMillis() - state.connectedSinceMs) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        } else {
            elapsedSec = 0L
        }
    }

    val confFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportUri(uri)
        }
    }

    val statusColor by animateColorAsState(
        targetValue = when {
            state.status == VpnStatus.CONNECTED && state.isHandshakeEstablished -> NexaSecureGreen
            state.status == VpnStatus.CONNECTED && state.isVerifyingHandshake -> NexaWarningAmber
            state.status == VpnStatus.CONNECTED && !state.isHandshakeEstablished -> NexaWarningAmber
            state.status == VpnStatus.CONNECTING -> NexaWarningAmber
            state.status == VpnStatus.ERROR -> NexaDangerRed
            else -> MaterialTheme.colorScheme.primary
        },
        label = "vpn_status_color"
    )

    val statusTitle = when {
        state.status == VpnStatus.CONNECTED && state.isHandshakeEstablished -> "Подключён"
        state.status == VpnStatus.CONNECTED && state.isVerifyingHandshake -> "Проверка связи…"
        state.status == VpnStatus.CONNECTED && !state.isHandshakeEstablished -> "Нет ответа сервера"
        else -> state.status.labelRu
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Nexa VPN") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("vpn_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onMeasurePings,
                        modifier = Modifier.testTag("vpn_ping_all_button")
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = "Измерить пинг серверов")
                    }
                    IconButton(
                        onClick = { confFilePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("vpn_import_file_top_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = "Импорт .conf")
                    }
                },
                modifier = Modifier.statusBarsPadding()
            )
        }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .testTag("vpn_list")
        ) {
            // Hero Status & Connect Card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    border = BorderStroke(1.2.dp, statusColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vpn_status_card")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(18.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = statusColor.copy(alpha = 0.16f),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (state.status == VpnStatus.CONNECTING ||
                                    (state.status == VpnStatus.CONNECTED && state.isVerifyingHandshake)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(30.dp),
                                        strokeWidth = 3.dp,
                                        color = statusColor
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (state.status == VpnStatus.CONNECTED && state.isHandshakeEstablished) {
                                            Icons.Rounded.Lock
                                        } else {
                                            Icons.Rounded.Shield
                                        },
                                        contentDescription = null,
                                        tint = statusColor,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = statusTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                        if (activeServer != null) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (activeServer.isBuiltIn) {
                                    "${activeServer.flagEmoji} ${activeServer.countryRu}"
                                } else {
                                    "${activeServer.flagEmoji} ${activeServer.serverCode}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = state.statusDetailRu ?: activeServer.obfuscationSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        state.errorMessage?.let { err ->
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = NexaDangerRed.copy(alpha = 0.12f),
                                border = BorderStroke(0.8.dp, NexaDangerRed.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NexaDangerRed,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onConnectToggle,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.status == VpnStatus.CONNECTED) NexaDangerRed else MaterialTheme.colorScheme.primary
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("vpn_connect_button")
                        ) {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when (state.status) {
                                    VpnStatus.CONNECTED -> "Отключить VPN"
                                    VpnStatus.CONNECTING -> "Отмена…"
                                    else -> "Подключить VPN"
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            StatChip(
                                title = "Время",
                                value = formatDuration(elapsedSec),
                                modifier = Modifier.weight(1f)
                            )
                            StatChip(
                                title = "Получено",
                                value = formatBytes(state.rxBytes),
                                modifier = Modifier.weight(1f)
                            )
                            StatChip(
                                title = "Отправлено",
                                value = formatBytes(state.txBytes),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !state.isCheckingIp) { onRefreshIp() }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when {
                                            state.isCheckingIp -> "Проверяем внешний IP…"
                                            !state.externalIp.isNullOrBlank() -> state.externalIp
                                            else -> "Нажмите для проверки IP"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontFamily = JetBrainsMono
                                    )
                                    state.externalCountry?.let { loc ->
                                        Text(
                                            text = loc,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onRefreshIp,
                                    enabled = !state.isCheckingIp,
                                    modifier = Modifier.testTag("vpn_check_ip_button")
                                ) {
                                    if (state.isCheckingIp) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Проверить IP")
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Автопереподключение при сбое",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = state.autoReconnect,
                                onCheckedChange = onAutoReconnectChange,
                                modifier = Modifier.testTag("vpn_autoreconnect_switch")
                            )
                        }
                    }
                }
            }

            // Collapsible Stability Settings Card
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showStabilitySettings = !showStabilitySettings }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("vpn_stability_toggle")
                        ) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Стабильность соединения",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "MTU ${state.mtu} · ${if (state.ipv4Only) "только IPv4" else "IPv4 + IPv6"} · ${if (state.usePublicDns) "DNS 1.1.1.1" else "DNS сервера"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (showStabilitySettings) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (showStabilitySettings) "Свернуть" else "Развернуть"
                            )
                        }

                        if (showStabilitySettings) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                            ) {
                                Text(
                                    text = "Размер пакета MTU (1280 рекомендуется для мобильной сети)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    VpnUiState.SUPPORTED_MTU_OPTIONS.forEach { option ->
                                        FilterChip(
                                            selected = state.mtu == option,
                                            onClick = { onMtuChange(option) },
                                            label = { Text(if (option == 1280) "1280 · авто" else "$option") },
                                            modifier = Modifier.testTag("vpn_mtu_$option")
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Только IPv4", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "Убирает зависания сайтов в сетях без IPv6",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = state.ipv4Only,
                                        onCheckedChange = onIpv4OnlyChange,
                                        modifier = Modifier.testTag("vpn_ipv4_only_switch")
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Резервный DNS (1.1.1.1)", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "Помогает, если страницы не открываются при активном VPN",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = state.usePublicDns,
                                        onCheckedChange = onUsePublicDnsChange,
                                        modifier = Modifier.testTag("vpn_public_dns_switch")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Actions Bar: Auto best server + Measure Pings + Import .conf
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onSelectFastestServer,
                        enabled = !state.isPickingBestServer,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vpn_best_server_button")
                    ) {
                        if (state.isPickingBestServer) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("Авто", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onMeasurePings,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Пинг", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { showPasteDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vpn_paste_conf_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Импорт", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            item {
                Text(
                    text = "Серверы (${state.servers.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(state.servers, key = { it.id }) { server ->
                val isSelected = server.id == state.activeServerId
                val cardBg = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                val cardFg = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    tonalElevation = if (isSelected) 4.dp else 1.dp,
                    border = if (isSelected) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                    else BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSelectServer(server.id) }
                        .testTag("vpn_server_${server.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = server.flagEmoji,
                            fontSize = 24.sp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (server.isBuiltIn) server.countryRu else server.serverCode,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cardFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!server.isBuiltIn) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = "Импорт",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = server.obfuscationSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) cardFg.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (server.isPinging) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else if (server.pingMs != null) {
                            val pingColor = when {
                                server.pingMs < 110 -> NexaSecureGreen
                                server.pingMs < 240 -> NexaWarningAmber
                                else -> NexaDangerRed
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = pingColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "${server.pingMs} мс",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMono,
                                    color = pingColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        } else if (server.pingFailed) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = NexaDangerRed.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = "недоступен",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NexaDangerRed,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (!server.isBuiltIn) {
                            IconButton(
                                onClick = { onDeleteServer(server.id) }
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Удалить сервер",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else if (isSelected) {
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Выбран",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        var name by remember { mutableStateOf("") }
        var rawText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Добавить конфигурацию VPN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Название (необязательно)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = rawText,
                        onValueChange = { rawText = it },
                        label = { Text("Текст конфигурации .conf") },
                        placeholder = { Text("[Interface]\nPrivateKey = ...\n[Peer]\nEndpoint = ...") },
                        minLines = 5,
                        maxLines = 8,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vpn_paste_conf_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = rawText.isNotBlank(),
                    onClick = {
                        onImportRawText(name, rawText)
                        showPasteDialog = false
                    }
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Добавить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun StatChip(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

private fun formatDuration(totalSec: Long): String {
    if (totalSec <= 0L) return "00:00"
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0L) "%02d:%02d:%02d".format(hours, mins, secs) else "%02d:%02d".format(mins, secs)
}
