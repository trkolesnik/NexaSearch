package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.data.db.SitePermissionEntity
import com.example.data.prefs.BrowserSettings
import com.example.data.prefs.UserAgentPreset
import com.example.manager.AdBlockStats
import com.example.manager.BlockedCategory
import com.example.manager.BlockedRequestEntry
import com.example.manager.QrContentType
import com.example.manager.QrDecoderHelper
import com.example.ui.model.BrowserTab
import com.example.ui.model.ExternalIntentPrompt
import com.example.ui.model.FindInPageState
import com.example.ui.model.PhishingPrompt
import com.example.ui.model.ReaderArticle
import com.example.ui.model.SitePermissionPrompt
import com.example.ui.model.SslWarningPrompt
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NexaDangerRed
import com.example.ui.theme.NexaSecureGreen
import com.example.ui.theme.NexaWarningAmber
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrScannerScreen(
    onBack: () -> Unit,
    onResult: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    var detectedCodes by remember { mutableStateOf<List<String>>(emptyList()) }
    var galleryError by remember { mutableStateOf<String?>(null) }
    var isDecodingGallery by remember { mutableStateOf(false) }
    var copiedNotice by remember { mutableStateOf(false) }
    var cameraControl by remember { mutableStateOf<Camera?>(null) }
    var isTorchOn by remember { mutableStateOf(false) }
    var hasFrontCamera by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var rebindSignal by remember { mutableIntStateOf(0) }
    val scanPausedFlag = remember { AtomicBoolean(false) }
    scanPausedFlag.set(detectedCodes.isNotEmpty())

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isDecodingGallery = true
            galleryError = null
            scope.launch {
                val results = QrDecoderHelper.decodeFromGalleryUri(context, uri)
                isDecodingGallery = false
                if (results.isNotEmpty()) {
                    detectedCodes = results
                } else {
                    galleryError = "QR-код на выбранной фотографии не найден. Попробуйте другое фото."
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Recover camera cleanly on lifecycle ON_RESUME (e.g. returning from photo picker or settings)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isTorchOn = false
                rebindSignal++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val executor = remember { Executors.newSingleThreadExecutor() }
    val previewViewRef = remember { mutableStateOf<PreviewView?>(null) }

    LaunchedEffect(hasPermission, rebindSignal, useFrontCamera, previewViewRef.value) {
        val previewView = previewViewRef.value ?: return@LaunchedEffect
        if (!hasPermission) return@LaunchedEffect

        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            runCatching {
                val cameraProvider = cameraProviderFuture.get()
                hasFrontCamera = runCatching {
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                }.getOrDefault(false)
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { ia ->
                        ia.setAnalyzer(executor) { imageProxy ->
                            val found = if (!scanPausedFlag.get()) {
                                QrDecoderHelper.decodeFromImageProxy(imageProxy)
                            } else emptyList()
                            imageProxy.close()
                            if (found.isNotEmpty()) {
                                previewView.post {
                                    if (detectedCodes.isEmpty()) {
                                        detectedCodes = found
                                        galleryError = null
                                    }
                                }
                            }
                        }
                    }
                val selector = if (useFrontCamera && hasFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                cameraProvider.unbindAll()
                val boundCamera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    analysis
                )
                cameraControl = boundCamera
                // Center auto-focus on bind
                val centerPoint = previewView.meteringPointFactory.createPoint(
                    previewView.width / 2f,
                    previewView.height / 2f
                )
                val action = FocusMeteringAction.Builder(centerPoint, FocusMeteringAction.FLAG_AF)
                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                    .build()
                boundCamera.cameraControl.startFocusAndMetering(action)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraControl?.cameraControl?.enableTorch(false) }
            executor.shutdown()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("QR-сканер") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (hasPermission && hasFrontCamera) {
                        IconButton(
                            onClick = {
                                if (isTorchOn) {
                                    isTorchOn = false
                                    runCatching { cameraControl?.cameraControl?.enableTorch(false) }
                                }
                                useFrontCamera = !useFrontCamera
                            },
                            modifier = Modifier.testTag("qr_switch_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Cameraswitch,
                                contentDescription = if (useFrontCamera) "Основная камера" else "Фронтальная камера"
                            )
                        }
                    }
                    if (!useFrontCamera && hasPermission && cameraControl?.cameraInfo?.hasFlashUnit() == true) {
                        IconButton(
                            onClick = {
                                val next = !isTorchOn
                                isTorchOn = next
                                cameraControl?.cameraControl?.enableTorch(next)
                            },
                            modifier = Modifier.testTag("qr_torch_button")
                        ) {
                            Icon(
                                imageVector = if (isTorchOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                                contentDescription = if (isTorchOn) "Выключить фонарик" else "Включить фонарик",
                                tint = if (isTorchOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("qr_pick_photo_top_button")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Фото", maxLines = 1, softWrap = false)
                    }
                },
                modifier = Modifier.statusBarsPadding()
            )
        }
    ) { padding ->
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (!hasPermission) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        Icons.Default.QrCodeScanner,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Text("Нужен доступ к камере", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Разрешите камеру для живого сканирования или выберите готовую фотографию с QR-кодом из галереи.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text("Разрешить камеру")
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("qr_pick_photo_button")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Выбрать фотографию")
                    }
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).also { pv ->
                            pv.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            pv.setOnTouchListener { view, event ->
                                if (event.action == MotionEvent.ACTION_UP) {
                                    view.performClick()
                                    val point = pv.meteringPointFactory.createPoint(event.x, event.y)
                                    val action = FocusMeteringAction.Builder(
                                        point,
                                        FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                                    ).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                                    cameraControl?.cameraControl?.startFocusAndMetering(action)
                                }
                                true
                            }
                            previewViewRef.value = pv
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Animated viewfinder scan frame
                if (detectedCodes.isEmpty()) {
                    QrReticleOverlay(
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(236.dp)
                            .align(Alignment.Center)
                    )
                }

                // Bottom controls when scanning
                if (detectedCodes.isEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                    ) {
                        galleryError?.let { err ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = NexaDangerRed.copy(alpha = 0.92f),
                                modifier = Modifier.padding(bottom = 10.dp)
                            ) {
                                Text(
                                    text = err,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Black.copy(alpha = 0.62f)
                        ) {
                            Text(
                                text = "Наведите камеру на QR-код или выберите фото",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("qr_pick_photo_button")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Выбрать фотографию")
                        }
                    }
                }
            }

            if (isDecodingGallery) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    tonalElevation = 8.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(18.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Распознаём QR-код на фото…")
                    }
                }
            }

            // Compact, balanced QR result sheet (no wrapping labels, never auto-opens unknown links)
            if (detectedCodes.isNotEmpty()) {
                val parsedItems = remember(detectedCodes) {
                    detectedCodes.map { QrDecoderHelper.parseQrContent(it) }
                }

                Surface(
                    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 10.dp,
                    shadowElevation = 16.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (parsedItems.size > 1) {
                                    "Найдено QR-кодов: ${parsedItems.size}"
                                } else {
                                    "Найден QR-код"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    detectedCodes = emptyList()
                                    copiedNotice = false
                                    galleryError = null
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Ещё раз", maxLines = 1, softWrap = false)
                            }
                            IconButton(
                                onClick = {
                                    detectedCodes = emptyList()
                                    copiedNotice = false
                                    galleryError = null
                                },
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("qr_result_close_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Закрыть результат")
                            }
                        }

                        if (copiedNotice) {
                            Text(
                                text = "Скопировано в буфер обмена",
                                style = MaterialTheme.typography.labelSmall,
                                color = NexaSecureGreen,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.heightIn(max = 280.dp)
                        ) {
                            items(parsedItems) { parsed ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = parsed.type.labelRu,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                            Text(
                                                text = parsed.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }

                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = if (parsed.openUrl != null) parsed.openUrl else parsed.displayPreview,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        if (parsed.isUnknownSchemeWarning) {
                                            Spacer(Modifier.height(6.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Default.Warning,
                                                    contentDescription = null,
                                                    tint = NexaDangerRed,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(Modifier.width(5.dp))
                                                Text(
                                                    text = "Автозапуск неизвестной схемы заблокирован",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = NexaDangerRed
                                                )
                                            }
                                        }

                                        Spacer(Modifier.height(10.dp))

                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(parsed.raw))
                                                    copiedNotice = true
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("qr_copy_button")
                                            ) {
                                                Icon(
                                                    Icons.Default.ContentCopy,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(Modifier.width(5.dp))
                                                Text(
                                                    text = "Копировать",
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    fontSize = 13.sp
                                                )
                                            }

                                            if (parsed.openUrl != null) {
                                                Button(
                                                    onClick = { onResult(parsed.openUrl) },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("qr_open_button")
                                                ) {
                                                    Icon(
                                                        Icons.AutoMirrored.Filled.OpenInNew,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(Modifier.width(5.dp))
                                                    Text(
                                                        text = "Открыть",
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        fontSize = 13.sp
                                                    )
                                                }
                                            } else if (parsed.type == QrContentType.WIFI) {
                                                Button(
                                                    onClick = {
                                                        runCatching {
                                                            context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                                                        }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(
                                                        Icons.Default.Wifi,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(Modifier.width(5.dp))
                                                    Text(
                                                        text = "Настройки Wi-Fi",
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        fontSize = 12.sp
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
            }
        }
    }
}

@Composable
private fun QrReticleOverlay(
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "qr_scan_line")
    val lineFraction by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "qr_line_pos"
    )

    Canvas(modifier = modifier) {
        val cornerLen = 28.dp.toPx()
        val stroke = 3.5.dp.toPx()
        val w = size.width
        val h = size.height

        // Top-left
        drawLine(Color.White, Offset(0f, 0f), Offset(cornerLen, 0f), stroke, StrokeCap.Round)
        drawLine(Color.White, Offset(0f, 0f), Offset(0f, cornerLen), stroke, StrokeCap.Round)
        // Top-right
        drawLine(Color.White, Offset(w, 0f), Offset(w - cornerLen, 0f), stroke, StrokeCap.Round)
        drawLine(Color.White, Offset(w, 0f), Offset(w, cornerLen), stroke, StrokeCap.Round)
        // Bottom-left
        drawLine(Color.White, Offset(0f, h), Offset(cornerLen, h), stroke, StrokeCap.Round)
        drawLine(Color.White, Offset(0f, h), Offset(0f, h - cornerLen), stroke, StrokeCap.Round)
        // Bottom-right
        drawLine(Color.White, Offset(w, h), Offset(w - cornerLen, h), stroke, StrokeCap.Round)
        drawLine(Color.White, Offset(w, h), Offset(w, h - cornerLen), stroke, StrokeCap.Round)

        // Animated scan line
        val y = h * lineFraction
        drawLine(
            color = accentColor.copy(alpha = 0.85f),
            start = Offset(12.dp.toPx(), y),
            end = Offset(w - 12.dp.toPx(), y),
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun QrShareDialog(
    url: String,
    onDismiss: () -> Unit
) {
    val qrBitmap = remember(url) {
        runCatching {
            val size = 512
            val matrix = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, size, size)
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bmp.setPixel(x, y, if (matrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE)
                }
            }
            bmp.asImageBitmap()
        }.getOrNull()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("QR-код страницы") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (qrBitmap != null) {
                    Image(
                        bitmap = qrBitmap,
                        contentDescription = "QR-код",
                        modifier = Modifier
                            .size(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .padding(8.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = url,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(
    uri: Uri,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var bitmaps by remember(uri) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var errorMsg by remember(uri) { mutableStateOf<String?>(null) }

    DisposableEffect(uri) {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        val rendered = mutableListOf<Bitmap>()
        try {
            pfd = context.contentResolver.openFileDescriptor(uri, "r")
            if (pfd != null) {
                renderer = PdfRenderer(pfd)
                val count = renderer.pageCount.coerceAtMost(40)
                for (i in 0 until count) {
                    renderer.openPage(i).use { page ->
                        val w = (page.width * 2).coerceIn(600, 1440)
                        val h = (page.height.toFloat() / page.width * w).toInt().coerceAtLeast(100)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        rendered.add(bmp)
                    }
                }
                bitmaps = rendered
            } else {
                errorMsg = "Не удалось открыть PDF файл"
            }
        } catch (e: Exception) {
            errorMsg = "Ошибка чтения PDF: ${e.message}"
        }
        onDispose {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
            rendered.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Просмотр PDF") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                modifier = Modifier.statusBarsPadding()
            )
        }
    ) { padding ->
        if (errorMsg != null) {
            EmptyIllustrationState(title = "Ошибка PDF", subtitle = errorMsg!!)
        } else {
            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding()
            ) {
                items(bitmaps.size) { index ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Image(
                            bitmap = bitmaps[index].asImageBitmap(),
                            contentDescription = "Страница ${index + 1}",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

private enum class ReaderPaperTheme(val labelRu: String, val bg: Color, val fg: Color, val muted: Color) {
    LIGHT("Светлая", Color(0xFFFAFAFC), Color(0xFF161822), Color(0xFF5A6075)),
    SEPIA("Сепия", Color(0xFFF6EFDE), Color(0xFF2D2418), Color(0xFF6B5B45)),
    DARK("Тёмная", Color(0xFF121520), Color(0xFFE6E9F4), Color(0xFF9BA3BE))
}

private enum class ReaderFontChoice(val labelRu: String, val family: FontFamily) {
    SANS("Sans", FontFamily.SansSerif),
    SERIF("Serif", FontFamily.Serif),
    MONO("Mono", JetBrainsMono)
}

private enum class ReaderWidthChoice(val labelRu: String, val maxDp: Dp) {
    NARROW("Узкая", 480.dp),
    MEDIUM("Средняя", 620.dp),
    WIDE("Широкая", 780.dp)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReaderModeOverlay(
    article: ReaderArticle,
    onClose: () -> Unit
) {
    var fontSizeSp by remember { mutableIntStateOf(18) }
    var lineHeightExtra by remember { mutableIntStateOf(10) }
    var paperTheme by remember { mutableStateOf(ReaderPaperTheme.DARK) }
    var fontChoice by remember { mutableStateOf(ReaderFontChoice.SANS) }
    var widthChoice by remember { mutableStateOf(ReaderWidthChoice.MEDIUM) }
    var showAppearanceBar by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = paperTheme.bg,
        topBar = {
            TopAppBar(
                title = { Text("Режим чтения", color = paperTheme.fg) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = paperTheme.bg,
                    titleContentColor = paperTheme.fg,
                    navigationIconContentColor = paperTheme.fg,
                    actionIconContentColor = paperTheme.fg
                ),
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Закрыть")
                    }
                },
                actions = {
                    IconButton(onClick = { showAppearanceBar = !showAppearanceBar }) {
                        Icon(Icons.Default.Tune, contentDescription = "Настройки текста")
                    }
                    TextButton(onClick = onClose) {
                        Text("К оригиналу", maxLines = 1, softWrap = false)
                    }
                },
                modifier = Modifier.statusBarsPadding()
            )
        }
    ) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .background(paperTheme.bg)
                .padding(padding)
        ) {
            if (showAppearanceBar) {
                Surface(
                    color = paperTheme.fg.copy(alpha = 0.07f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Размер:", style = MaterialTheme.typography.labelMedium, color = paperTheme.muted)
                            IconButton(
                                onClick = { fontSizeSp = (fontSizeSp - 2).coerceAtLeast(13) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.TextDecrease, contentDescription = "Меньше", tint = paperTheme.fg)
                            }
                            Text("${fontSizeSp}sp", color = paperTheme.fg, fontFamily = JetBrainsMono, fontSize = 13.sp)
                            IconButton(
                                onClick = { fontSizeSp = (fontSizeSp + 2).coerceAtMost(28) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.TextIncrease, contentDescription = "Больше", tint = paperTheme.fg)
                            }
                            Spacer(Modifier.weight(1f))
                            Text("Интервал:", style = MaterialTheme.typography.labelMedium, color = paperTheme.muted)
                            FilterChip(
                                selected = lineHeightExtra == 12,
                                onClick = { lineHeightExtra = if (lineHeightExtra == 12) 8 else 12 },
                                label = { Text(if (lineHeightExtra == 12) "Широкий" else "Обычный") }
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReaderPaperTheme.entries.forEach { t ->
                                FilterChip(
                                    selected = paperTheme == t,
                                    onClick = { paperTheme = t },
                                    label = { Text(t.labelRu) }
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReaderFontChoice.entries.forEach { f ->
                                FilterChip(
                                    selected = fontChoice == f,
                                    onClick = { fontChoice = f },
                                    label = { Text(f.labelRu) }
                                )
                            }
                            ReaderWidthChoice.entries.forEach { w ->
                                FilterChip(
                                    selected = widthChoice == w,
                                    onClick = { widthChoice = w },
                                    label = { Text(w.labelRu) }
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .widthIn(max = widthChoice.maxDp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .navigationBarsPadding()
            ) {
                Text(
                    text = article.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontFamily = fontChoice.family,
                    fontWeight = FontWeight.Bold,
                    color = paperTheme.fg
                )
                Spacer(Modifier.height(6.dp))
                val metaParts = buildList {
                    article.author?.takeIf { it.isNotBlank() }?.let { add(it) }
                    article.publishedDate?.takeIf { it.isNotBlank() }?.let { add(it) }
                    Uri.parse(article.url).host?.removePrefix("www.")?.let { add(it) }
                }.joinToString(" • ")
                Text(
                    text = metaParts.ifBlank { article.url },
                    style = MaterialTheme.typography.labelMedium,
                    color = paperTheme.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (article.images.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    AsyncImage(
                        model = article.images.first(),
                        contentDescription = article.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                }

                Spacer(Modifier.height(18.dp))
                Text(
                    text = article.content,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = fontChoice.family,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp + lineHeightExtra).sp,
                        color = paperTheme.fg
                    )
                )

                if (article.images.size > 1) {
                    Spacer(Modifier.height(18.dp))
                    article.images.drop(1).take(4).forEach { imgUrl ->
                        AsyncImage(
                            model = imgUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .heightIn(max = 200.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SiteSettingsDialog(
    host: String,
    isSecure: Boolean,
    existingPerm: SitePermissionEntity?,
    globalSettings: BrowserSettings,
    onSave: (SitePermissionEntity) -> Unit,
    onClearSiteData: () -> Unit,
    onResetSiteSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val cleanHost = host.lowercase().removePrefix("www.")
    var jsEnabled by remember(cleanHost) {
        mutableStateOf(existingPerm?.javascript ?: globalSettings.enableJavaScript)
    }
    var cookiesAllowed by remember(cleanHost) {
        mutableStateOf(existingPerm?.cookiesAllowed ?: true)
    }
    var popupsBlocked by remember(cleanHost) {
        mutableStateOf(existingPerm?.popupsBlocked ?: globalSettings.blockPopups)
    }
    var autoplayAllowed by remember(cleanHost) {
        mutableStateOf(existingPerm?.autoplayAllowed ?: globalSettings.allowAutoplay)
    }
    var adBlockDisabled by remember(cleanHost) {
        mutableStateOf(existingPerm?.adBlockDisabled ?: false)
    }
    var desktopMode by remember(cleanHost) {
        mutableStateOf(existingPerm?.desktopMode ?: (globalSettings.userAgentPreset == UserAgentPreset.DESKTOP))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Настройки сайта") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = (if (isSecure) NexaSecureGreen else NexaWarningAmber).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, (if (isSecure) NexaSecureGreen else NexaWarningAmber).copy(alpha = 0.35f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (isSecure) Icons.Default.Lock else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (isSecure) NexaSecureGreen else NexaWarningAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = cleanHost.ifBlank { "Текущий сайт" },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                SiteSettingToggleRow("JavaScript", jsEnabled) { jsEnabled = it }
                SiteSettingToggleRow("Cookies сайта", cookiesAllowed) { cookiesAllowed = it }
                SiteSettingToggleRow("Блокировать всплывающие окна", popupsBlocked) { popupsBlocked = it }
                SiteSettingToggleRow("Автовоспроизведение медиа", autoplayAllowed) { autoplayAllowed = it }
                SiteSettingToggleRow("Версия для ПК на этом сайте", desktopMode) { desktopMode = it }
                SiteSettingToggleRow("Отключить блокировку рекламы здесь", adBlockDisabled) { adBlockDisabled = it }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                OutlinedButton(
                    onClick = onClearSiteData,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Очистить данные и cookies сайта", maxLines = 1, softWrap = false)
                }
                if (existingPerm != null) {
                    TextButton(
                        onClick = onResetSiteSettings,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Сбросить настройки по умолчанию", color = NexaDangerRed)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val base = existingPerm ?: SitePermissionEntity(host = cleanHost)
                    onSave(
                        base.copy(
                            host = cleanHost,
                            javascript = jsEnabled,
                            cookiesAllowed = cookiesAllowed,
                            popupsBlocked = popupsBlocked,
                            autoplayAllowed = autoplayAllowed,
                            desktopMode = desktopMode,
                            adBlockDisabled = adBlockDisabled
                        )
                    )
                }
            ) {
                Text("Применить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun SiteSettingToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun FindInPageBar(
    state: FindInPageState,
    onQueryChange: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    if (!state.isVisible) return
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                placeholder = { Text("Найти на странице") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${state.activeMatchIndex}/${state.totalMatches}",
                style = MaterialTheme.typography.labelMedium
            )
            IconButton(onClick = onPrev) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Предыдущее")
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Следующее")
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Закрыть")
            }
        }
    }
}

@Composable
fun ConnectionSecurityDialog(
    tab: BrowserTab,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (tab.isSecure) Icons.Default.Lock else Icons.Default.Warning,
                contentDescription = null,
                tint = if (tab.isSecure) NexaSecureGreen else NexaWarningAmber
            )
        },
        title = {
            Text(if (tab.isSecure) "Защищённое HTTPS-соединение" else "Незащищённое соединение")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (tab.isSecure)
                        "Данные между вашим устройством и сайтом передаются в зашифрованном виде."
                    else
                        "Соединение не зашифровано. Не вводите пароли и платёжные данные на этом сайте.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!tab.sslSubject.isNullOrBlank()) {
                    Text("Кому выдан: ${tab.sslSubject}", style = MaterialTheme.typography.labelSmall)
                }
                if (!tab.sslIssuer.isNullOrBlank()) {
                    Text("Кем выдан: ${tab.sslIssuer}", style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Понятно") }
        }
    )
}

@Composable
fun PhishingWarningDialog(
    prompt: PhishingPrompt,
    onBackToSafety: () -> Unit,
    onProceedAnyway: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onBackToSafety,
        icon = { Icon(Icons.Default.Security, contentDescription = null, tint = NexaDangerRed) },
        title = { Text("Предупреждение безопасности") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(prompt.reason, style = MaterialTheme.typography.bodyMedium)
                Text(prompt.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(
                onClick = onBackToSafety,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Вернуться в безопасность")
            }
        },
        dismissButton = {
            TextButton(onClick = onProceedAnyway) {
                Text("Открыть на свой риск", color = NexaDangerRed)
            }
        }
    )
}

@Composable
fun SslWarningDialog(
    prompt: SslWarningPrompt,
    onResolve: (proceed: Boolean) -> Unit
) {
    AlertDialog(
        onDismissRequest = { onResolve(false) },
        icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = NexaDangerRed) },
        title = { Text("Ошибка SSL-сертификата") },
        text = {
            Text(
                "Сертификат безопасности сайта ${prompt.url} недействителен или не вызывает доверия. Рекомендуется прервать подключение.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(onClick = { onResolve(false) }) {
                Text("Отменить переход")
            }
        },
        dismissButton = {
            TextButton(onClick = { onResolve(true) }) {
                Text("Продолжить (небезопасно)", color = NexaDangerRed)
            }
        }
    )
}

@Composable
fun SitePermissionDialog(
    prompt: SitePermissionPrompt,
    onResolve: (allow: Boolean, rememberChoice: Boolean) -> Unit
) {
    var rememberChoice by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = { onResolve(false, false) },
        title = { Text("Запрос разрешения сайта") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Сайт ${prompt.host} запрашивает доступ: ${prompt.permissionType.labelRu}.")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = rememberChoice, onCheckedChange = { rememberChoice = it })
                    Text("Запомнить выбор для этого сайта", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onResolve(true, rememberChoice) }) { Text("Разрешить") }
        },
        dismissButton = {
            OutlinedButton(onClick = { onResolve(false, rememberChoice) }) { Text("Запретить") }
        }
    )
}

@Composable
fun ExternalIntentDialog(
    prompt: ExternalIntentPrompt,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Открыть во внешнем приложении?") },
        text = {
            Text("Ссылка ${prompt.url} пытается открыть стороннее приложение на устройстве.")
        },
        confirmButton = {
            Button(onClick = onConfirm) { Text("Открыть") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlockedRequestsDialog(
    stats: AdBlockStats,
    blockedLog: List<BlockedRequestEntry>,
    onClearLog: () -> Unit,
    onRefreshFilters: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf<BlockedCategory?>(null) }
    val filteredEntries = remember(blockedLog, selectedCategory) {
        if (selectedCategory == null) blockedLog
        else blockedLog.filter { it.category == selectedCategory }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("blocked_requests_dialog"),
        icon = { Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Журнал блокировок") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Заблокировано в сессии: ${stats.sessionBlockedCount}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Правил в базе: ${stats.totalRuleCount}" +
                                if (stats.lastUpdatedMillis > 0L) " · обновл. ${formatDateTime(stats.lastUpdatedMillis)}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("Все (${blockedLog.size})") }
                    )
                    BlockedCategory.entries.forEach { cat ->
                        val catCount = blockedLog.count { it.category == cat }
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text("${cat.labelRu} ($catCount)") }
                        )
                    }
                }

                if (filteredEntries.isEmpty()) {
                    Text(
                        text = "Заблокированных запросов пока нет. Загрузите сайт с включённой защитой.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                    ) {
                        items(filteredEntries, key = { it.id }) { entry ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (entry.category == BlockedCategory.AD) {
                                                NexaWarningAmber.copy(alpha = 0.2f)
                                            } else {
                                                MaterialTheme.colorScheme.primaryContainer
                                            }
                                        ) {
                                            Text(
                                                text = entry.category.labelRu,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (entry.category == BlockedCategory.AD) {
                                                    NexaWarningAmber
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                },
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = entry.host,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = formatDateTime(entry.timestamp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (entry.pageHost.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "На сайте: ${entry.pageHost}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = onClearLog,
                    enabled = blockedLog.isNotEmpty()
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Очистить")
                }
                TextButton(
                    onClick = onRefreshFilters,
                    enabled = !stats.isUpdating
                ) {
                    Text(if (stats.isUpdating) "Обновление…" else "Обновить")
                }
                Button(onClick = onDismiss) {
                    Text("Закрыть")
                }
            }
        }
    )
}

