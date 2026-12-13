package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.db.DownloadEntity
import com.example.ui.model.NexaIslandState
import com.example.ui.screens.formatBytes
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NexaSecureGreen
import com.example.ui.theme.NexaWarningAmber

@Composable
fun NexaLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    animated: Boolean = true
) {
    val infiniteTransition = rememberInfiniteTransition(label = "nexa_logo")
    val orbitAngle by if (animated) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(7000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orbit"
        )
    } else {
        remember { mutableStateOf(30f) }
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.34f

        val brush = Brush.linearGradient(
            colors = listOf(primary, secondary, Color(0xFF38BDF8)),
            start = Offset(0f, 0f),
            end = Offset(w, h)
        )

        drawCircle(
            brush = brush,
            radius = r * 1.15f,
            style = Stroke(width = w * 0.055f)
        )

        rotate(degrees = -28f + (if (animated) orbitAngle * 0.12f else 0f), pivot = Offset(cx, cy)) {
            drawOval(
                brush = brush,
                topLeft = Offset(cx - r * 1.38f, cy - r * 0.56f),
                size = androidx.compose.ui.geometry.Size(r * 2.76f, r * 1.12f),
                style = Stroke(width = w * 0.05f, cap = StrokeCap.Round)
            )
        }

        val starPath = Path().apply {
            val outer = r * 0.92f
            val inner = r * 0.24f
            moveTo(cx, cy - outer)
            lineTo(cx + inner, cy - inner)
            lineTo(cx + outer, cy)
            lineTo(cx + inner, cy + inner)
            lineTo(cx, cy + outer)
            lineTo(cx - inner, cy + inner)
            lineTo(cx - outer, cy)
            lineTo(cx - inner, cy - inner)
            close()
        }
        drawPath(path = starPath, brush = brush)
    }
}

@Composable
fun NexaSplashOverlay(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(450))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF0A0C1B),
                            Color(0xFF141836),
                            Color(0xFF0B0D18)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                NexaLogoMark(size = 96.dp, animated = true)
                Spacer(Modifier.height(20.dp))
                Text(
                    text = "NexaSearch",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Быстрый мобильный браузер",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFA5B4FC)
                )
            }
        }
    }
}

@Composable
fun NexaIslandBar(
    state: NexaIslandState,
    onReturnToTab: () -> Unit,
    onOpenDownloadsScreen: () -> Unit,
    onOpenDownloadFile: (DownloadEntity) -> Unit,
    onCancelDownload: (Long) -> Unit,
    onOpenReader: () -> Unit,
    onOpenFindInPage: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = state !is NexaIslandState.Hidden,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(tween(220)) + scaleIn(initialScale = 0.92f),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(tween(180)),
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 6.dp, start = 14.dp, end = 14.dp)
    ) {
        val isDownloadBanner = state is NexaIslandState.Downloading || state is NexaIslandState.DownloadDone
        val corner = if (expanded || isDownloadBanner) 20.dp else 28.dp

        Surface(
            shape = RoundedCornerShape(corner),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            ),
            tonalElevation = 10.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .widthIn(min = 210.dp, max = 380.dp)
                .fillMaxWidth(if (isDownloadBanner) 0.94f else 0.85f)
                .testTag("nexa_island")
                .clip(RoundedCornerShape(corner))
                .clickable {
                    when (state) {
                        is NexaIslandState.ActiveTabReturn -> onReturnToTab()
                        is NexaIslandState.Downloading -> onOpenDownloadsScreen()
                        is NexaIslandState.DownloadDone -> onOpenDownloadsScreen()
                        else -> expanded = !expanded
                    }
                }
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                AnimatedContent(
                    targetState = state,
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(150))
                    },
                    label = "island_content"
                ) { current ->
                    when (current) {
                        is NexaIslandState.LoadingPage -> {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (current.isPrivate) MaterialTheme.colorScheme.secondary
                                                else MaterialTheme.colorScheme.primary
                                            )
                                    )
                                    Text(
                                        text = current.domain,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Text(
                                        text = "${current.progress}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(Modifier.height(5.dp))
                                val prog by animateFloatAsState(
                                    targetValue = current.progress / 100f,
                                    animationSpec = spring(),
                                    label = "island_prog"
                                )
                                LinearProgressIndicator(
                                    progress = { prog },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }

                        is NexaIslandState.Downloading -> {
                            Column(modifier = Modifier.testTag("island_downloading_banner")) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Download,
                                                contentDescription = "Загрузка",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = current.fileName,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sizePart = if (current.totalBytes > 0) {
                                            "${formatBytes(current.downloadedBytes)} / ${formatBytes(current.totalBytes)}"
                                        } else {
                                            formatBytes(current.downloadedBytes)
                                        }
                                        val speedPart = if (current.speedBytesPerSec > 0) {
                                            " • ${formatBytes(current.speedBytesPerSec)}/с"
                                        } else ""
                                        val pctPart = if (current.totalBytes > 0) "${current.progressPercent}% • " else ""
                                        Text(
                                            text = "$pctPart$sizePart$speedPart",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMono,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onCancelDownload(current.downloadId) },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .testTag("island_cancel_download")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Отменить загрузку",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                if (current.totalBytes > 0) {
                                    LinearProgressIndicator(
                                        progress = { (current.progressPercent / 100f).coerceIn(0f, 1f) },
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(CircleShape)
                                    )
                                }
                            }
                        }

                        is NexaIslandState.DownloadDone -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.testTag("island_download_done_banner")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Готово",
                                    tint = NexaSecureGreen,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Загрузка завершена",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NexaSecureGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = current.download.fileName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onOpenDownloadFile(current.download) }
                                        .testTag("island_open_file_button")
                                ) {
                                    Text(
                                        text = "Открыть",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        is NexaIslandState.ActiveTabReturn -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Вернуться",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Вернуться: ${current.domain}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        is NexaIslandState.Notice -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (current.isWarning) Icons.Default.Warning else Icons.Default.Info,
                                    contentDescription = null,
                                    tint = if (current.isWarning) NexaWarningAmber else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = current.message,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Закрыть",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }

                        NexaIslandState.Hidden -> Unit
                    }
                }

                AnimatedVisibility(visible = expanded && state is NexaIslandState.LoadingPage) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        IconButton(onClick = {
                            expanded = false
                            onOpenReader()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = "Режим чтения")
                        }
                        IconButton(onClick = {
                            expanded = false
                            onOpenFindInPage()
                        }) {
                            Icon(Icons.Default.Search, contentDescription = "Поиск по странице")
                        }
                        IconButton(onClick = {
                            expanded = false
                            onShare()
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Поделиться")
                        }
                    }
                }
            }
        }
    }
}
