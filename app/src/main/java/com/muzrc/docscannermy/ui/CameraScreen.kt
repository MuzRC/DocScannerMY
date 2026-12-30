package com.muzrc.docscannermy.ui

import android.view.ViewGroup
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GridOff
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.muzrc.docscannermy.data.AiQualityAlert
import com.muzrc.docscannermy.data.AiSceneType
import com.muzrc.docscannermy.data.AppErrorLogger
import com.muzrc.docscannermy.data.AppSettings
import com.muzrc.docscannermy.data.CameraExtensionOption
import com.muzrc.docscannermy.data.CaptureMode
import com.muzrc.docscannermy.engine.AiLiveSceneResult
import com.muzrc.docscannermy.engine.AiSceneAnalyzer
import com.muzrc.docscannermy.engine.DetectedQrInfo
import com.muzrc.docscannermy.engine.CameraExtensionsHelper
import com.muzrc.docscannermy.engine.CameraFlashMode
import com.muzrc.docscannermy.engine.CameraGalleryHelper
import com.muzrc.docscannermy.viewmodel.CameraUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CameraScreen(
    uiState: CameraUiState,
    settings: AppSettings,
    hasCameraPermission: Boolean,
    historyCount: Int,
    onRequestCameraPermission: () -> Unit,
    onSelectMode: (CaptureMode) -> Unit,
    onCycleFlash: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleAiCamera: () -> Unit,
    onToggleSoftwareBokeh: () -> Unit,
    onToggleSoftwareNightStack: () -> Unit,
    onCycleExtensionMode: () -> Unit,
    onExtensionResolved: (CameraExtensionOption, List<CameraExtensionOption>, List<CameraExtensionOption>) -> Unit,
    onLiveSceneDetected: (AiLiveSceneResult) -> Unit,
    onOpenQr: (DetectedQrInfo) -> Unit,
    onCopyQr: (DetectedQrInfo) -> Unit,
    onToggleFacing: () -> Unit,
    onZoomChanged: (Float) -> Unit,
    onPhotoCaptured: (File) -> Unit,
    onNightBurstCaptured: (List<File>) -> Unit,
    onLaunchTextScanner: () -> Unit,
    onImportFromGallery: () -> Unit,
    onOpenLastPhotoOcr: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var shutterFlashVisible by remember { mutableStateOf(false) }
    var isShutterBusy by remember { mutableStateOf(false) }

    // Julat zum & pendedahan cahaya (EV) sebenar perkakasan kamera
    var hardwareMinZoom by remember { mutableFloatStateOf(1f) }
    var hardwareMaxZoom by remember { mutableFloatStateOf(8f) }
    var showExposureControls by remember { mutableStateOf(false) }
    var exposureSupported by remember { mutableStateOf(false) }
    var exposureMinIndex by remember { mutableIntStateOf(-4) }
    var exposureMaxIndex by remember { mutableIntStateOf(4) }
    var exposureIndex by remember { mutableIntStateOf(0) }
    var manualEvOverride by remember { mutableStateOf(false) }
    var lastAutoEvAtMs by remember { mutableLongStateOf(0L) }

    // Penjejak Auto-Fokus Wajah, Smile Shutter & QR
    var lastFaceAfAtMs by remember { mutableLongStateOf(0L) }
    var lastFaceAfX by remember { mutableFloatStateOf(-1f) }
    var lastFaceAfY by remember { mutableFloatStateOf(-1f) }
    var lastSmileCaptureAtMs by remember { mutableLongStateOf(0L) }
    var dismissedQrRaw by remember { mutableStateOf<String?>(null) }
    var nightBurstProgressText by remember { mutableStateOf<String?>(null) }
    var lastObjAfAtMs by remember { mutableLongStateOf(0L) }
    var lastObjAfId by remember { mutableStateOf<Int?>(null) }

    val latestAiEnabled by rememberUpdatedState(settings.aiCameraEnabled)
    val latestQrEnabled by rememberUpdatedState(settings.aiQrScanEnabled)
    val latestQualityGuardEnabled by rememberUpdatedState(settings.aiQualityGuardEnabled)
    val latestObjectTrackingEnabled by rememberUpdatedState(settings.aiObjectTrackingEnabled)
    val latestUseFront by rememberUpdatedState(uiState.useFrontCamera)
    val latestMode by rememberUpdatedState(uiState.activeMode)
    val latestIsCapturing by rememberUpdatedState(uiState.isCapturing || isShutterBusy)
    val latestZoomRatio by rememberUpdatedState(uiState.zoomRatio)
    val latestOnSceneDetected by rememberUpdatedState(onLiveSceneDetected)
    val latestOnExtensionResolved by rememberUpdatedState(onExtensionResolved)

    // Kemas kini mod flash / lampu suluh apabila berubah
    LaunchedEffect(boundCamera, imageCapture, uiState.flashMode, uiState.useFrontCamera) {
        val cam = boundCamera
        val cap = imageCapture
        if (cap != null) {
            cap.flashMode = uiState.flashMode.toImageCaptureFlashMode()
        }
        if (cam != null && cam.cameraInfo.hasFlashUnit()) {
            val enableTorch = !uiState.useFrontCamera && uiState.flashMode == CameraFlashMode.TORCH
            cam.cameraControl.enableTorch(enableTorch)
        }
    }

    // Kemas kini julat perkakasan (Zum & EV) apabila kamera diikat
    LaunchedEffect(boundCamera) {
        val cam = boundCamera ?: return@LaunchedEffect
        val zs = cam.cameraInfo.zoomState.value
        hardwareMinZoom = zs?.minZoomRatio ?: 1f
        hardwareMaxZoom = (zs?.maxZoomRatio ?: 8f).coerceAtLeast(1f)

        val exp = cam.cameraInfo.exposureState
        exposureSupported = exp.isExposureCompensationSupported &&
            exp.exposureCompensationRange.upper > exp.exposureCompensationRange.lower
        if (exposureSupported) {
            exposureMinIndex = exp.exposureCompensationRange.lower
            exposureMaxIndex = exp.exposureCompensationRange.upper
            exposureIndex = 0
            manualEvOverride = false
            cam.cameraControl.setExposureCompensationIndex(0)
        } else {
            showExposureControls = false
        }
    }

    // Auto-Fokus tepat pada wajah apabila wajah dikesan (dengan jeda supaya fokus kekal lancar)
    LaunchedEffect(
        boundCamera,
        previewViewRef,
        settings.aiCameraEnabled,
        settings.aiFaceAutoFocusEnabled,
        uiState.liveScene.primaryFace,
        uiState.activeMode
    ) {
        if (!settings.aiCameraEnabled || !settings.aiFaceAutoFocusEnabled || uiState.activeMode != CaptureMode.CAMERA) {
            return@LaunchedEffect
        }
        val face = uiState.liveScene.primaryFace ?: return@LaunchedEffect
        val cam = boundCamera ?: return@LaunchedEffect
        val pv = previewViewRef ?: return@LaunchedEffect
        if (pv.width <= 0 || pv.height <= 0 || uiState.isCapturing || isShutterBusy) return@LaunchedEffect

        val now = System.currentTimeMillis()
        val movedFar = lastFaceAfX < 0f ||
            abs(face.centerX - lastFaceAfX) > 0.12f ||
            abs(face.centerY - lastFaceAfY) > 0.12f

        if (movedFar || now - lastFaceAfAtMs >= 2000L) {
            lastFaceAfAtMs = now
            lastFaceAfX = face.centerX
            lastFaceAfY = face.centerY
            runCatching {
                val pt = pv.meteringPointFactory.createPoint(
                    face.centerX * pv.width,
                    face.centerY * pv.height
                )
                val afAction = FocusMeteringAction.Builder(
                    pt,
                    FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                )
                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                    .build()
                cam.cameraControl.startFocusAndMetering(afAction)
            }
        }
    }

    // Auto-Fokus Objek Bergerak (apabila tiada wajah dalam bingkai)
    LaunchedEffect(
        boundCamera,
        previewViewRef,
        settings.aiCameraEnabled,
        settings.aiObjectTrackingEnabled,
        uiState.liveScene.primaryFace,
        uiState.liveScene.primaryObject,
        uiState.activeMode
    ) {
        if (!settings.aiCameraEnabled ||
            !settings.aiObjectTrackingEnabled ||
            uiState.useFrontCamera ||
            uiState.activeMode != CaptureMode.CAMERA ||
            uiState.liveScene.primaryFace != null
        ) {
            return@LaunchedEffect
        }
        val obj = uiState.liveScene.primaryObject ?: return@LaunchedEffect
        val cam = boundCamera ?: return@LaunchedEffect
        val pv = previewViewRef ?: return@LaunchedEffect
        if (pv.width <= 0 || pv.height <= 0 || uiState.isCapturing || isShutterBusy) return@LaunchedEffect

        val now = System.currentTimeMillis()
        val changedTrack = obj.trackingId != null && obj.trackingId != lastObjAfId
        if (changedTrack || now - lastObjAfAtMs >= 2400L) {
            lastObjAfAtMs = now
            lastObjAfId = obj.trackingId
            runCatching {
                val pt = pv.meteringPointFactory.createPoint(
                    obj.centerX * pv.width,
                    obj.centerY * pv.height
                )
                val afAction = FocusMeteringAction.Builder(
                    pt,
                    FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                )
                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                    .build()
                cam.cameraControl.startFocusAndMetering(afAction)
            }
        }
    }

    // Auto-Laras Cahaya (AI Auto-EV Assist) jika suasana terlalu gelap atau terlalu silau
    LaunchedEffect(
        boundCamera,
        exposureSupported,
        manualEvOverride,
        settings.aiCameraEnabled,
        settings.aiQualityGuardEnabled,
        uiState.liveScene.averageLuma,
        uiState.liveScene.highlightClipRatio
    ) {
        if (!exposureSupported || manualEvOverride || !settings.aiCameraEnabled || !settings.aiQualityGuardEnabled) {
            return@LaunchedEffect
        }
        val cam = boundCamera ?: return@LaunchedEffect
        val now = System.currentTimeMillis()
        if (now - lastAutoEvAtMs < 1600L) return@LaunchedEffect

        val luma = uiState.liveScene.averageLuma
        val glare = uiState.liveScene.highlightClipRatio
        val targetEv = when {
            glare >= 0.34f -> (-1).coerceIn(exposureMinIndex, exposureMaxIndex)
            luma < 38 -> 2.coerceIn(exposureMinIndex, exposureMaxIndex)
            luma < 50 -> 1.coerceIn(exposureMinIndex, exposureMaxIndex)
            luma in 72..205 && glare < 0.18f -> 0
            else -> exposureIndex
        }
        if (targetEv != exposureIndex) {
            lastAutoEvAtMs = now
            exposureIndex = targetEv
            runCatching { cam.cameraControl.setExposureCompensationIndex(targetEv) }
        }
    }

    // Auto-Tangkap Bila Senyum (Smile Shutter) apabila diaktifkan di Tetapan
    LaunchedEffect(
        settings.aiCameraEnabled,
        settings.aiSmileShutterEnabled,
        uiState.liveScene.smileTriggerReady,
        uiState.activeMode,
        hasCameraPermission
    ) {
        if (!settings.aiCameraEnabled ||
            !settings.aiSmileShutterEnabled ||
            !hasCameraPermission ||
            uiState.activeMode != CaptureMode.CAMERA ||
            !uiState.liveScene.smileTriggerReady ||
            uiState.isCapturing ||
            isShutterBusy
        ) {
            return@LaunchedEffect
        }
        val now = System.currentTimeMillis()
        if (now - lastSmileCaptureAtMs < 3500L) return@LaunchedEffect
        val cap = imageCapture ?: return@LaunchedEffect

        lastSmileCaptureAtMs = now
        isShutterBusy = true
        try {
            shutterFlashVisible = true
            delay(80)
            shutterFlashVisible = false
            CameraGalleryHelper.capturePhotoToTempFile(context, cap)
                .onSuccess { file -> onPhotoCaptured(file) }
        } finally {
            isShutterBusy = false
        }
    }

    // Kemas kini zum kamera & jalankan auto-fokus semula selepas zum stabil (elak gambar kabur)
    LaunchedEffect(boundCamera, uiState.zoomRatio) {
        val cam = boundCamera ?: return@LaunchedEffect
        val clampedZoom = uiState.zoomRatio.coerceIn(hardwareMinZoom, hardwareMaxZoom)
        cam.cameraControl.setZoomRatio(clampedZoom)

        if (clampedZoom > 1.15f) {
            delay(280)
            val pv = previewViewRef ?: return@LaunchedEffect
            if (pv.width > 0 && pv.height > 0) {
                runCatching {
                    val centerPoint = pv.meteringPointFactory.createPoint(
                        pv.width / 2f,
                        pv.height / 2f
                    )
                    val refocus = FocusMeteringAction.Builder(
                        centerPoint,
                        FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                    )
                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                        .build()
                    cam.cameraControl.startFocusAndMetering(refocus)
                }
            }
        }
    }

    // Sembunyikan gelang fokus selepas 1.1 saat
    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            delay(1100)
            focusTapOffset = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (hasCameraPermission) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(boundCamera, previewViewRef) {
                        detectTapGestures { offset ->
                            val pv = previewViewRef ?: return@detectTapGestures
                            val cam = boundCamera ?: return@detectTapGestures
                            focusTapOffset = offset
                            val factory = pv.meteringPointFactory
                            val point = factory.createPoint(offset.x, offset.y)
                            val action = FocusMeteringAction.Builder(
                                point,
                                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                            )
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            cam.cameraControl.startFocusAndMetering(action)
                        }
                    }
                    .pointerInput(boundCamera, uiState.zoomRatio, hardwareMaxZoom) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            if (zoomChange != 1f) {
                                val next = (uiState.zoomRatio * zoomChange).coerceIn(1f, hardwareMaxZoom.coerceAtMost(8f))
                                onZoomChanged(next)
                            }
                        }
                    },
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        previewViewRef = this
                    }
                }
            )

            // Ikat CameraX (Kualiti Maksimum + Resolusi Tertinggi + JPEG 95%) + Extensions (Depan & Belakang) + AiSceneAnalyzer
            DisposableEffect(
                lifecycleOwner,
                previewViewRef,
                uiState.useFrontCamera,
                settings.preferredExtensionMode,
                settings.preferredFrontExtensionMode,
                settings.aiCameraEnabled
            ) {
                val pv = previewViewRef
                var cameraProvider: ProcessCameraProvider? = null
                val analysisExecutor = Executors.newSingleThreadExecutor()
                val analyzer = AiSceneAnalyzer(
                    minIntervalMs = 550L,
                    isAnalysisEnabled = {
                        // Aktif untuk kamera depan & belakang; henti seketika semasa shutter atau zum tinggi (>= 3x)
                        latestAiEnabled &&
                            latestMode == CaptureMode.CAMERA &&
                            !latestIsCapturing &&
                            latestZoomRatio < 3.0f
                    },
                    isFrontCamera = { latestUseFront },
                    isQrScanEnabled = { latestQrEnabled },
                    isQualityGuardEnabled = { latestQualityGuardEnabled },
                    isObjectTrackingEnabled = { latestObjectTrackingEnabled },
                    onResult = { sceneResult ->
                        ContextCompat.getMainExecutor(context).execute {
                            latestOnSceneDetected(sceneResult)
                        }
                    }
                )
                var disposed = false

                if (pv != null) {
                    val future = ProcessCameraProvider.getInstance(context)
                    future.addListener({
                        if (disposed) return@addListener
                        scope.launch {
                            runCatching {
                                val provider = future.get()
                                if (disposed) return@runCatching
                                cameraProvider = provider

                                val isFront = uiState.useFrontCamera
                                val baseSelector = if (isFront) {
                                    CameraSelector.DEFAULT_FRONT_CAMERA
                                } else {
                                    CameraSelector.DEFAULT_BACK_CAMERA
                                }

                                val extManager = CameraExtensionsHelper.getExtensionsManager(context, provider)
                                if (disposed) return@runCatching

                                val rearSupported = CameraExtensionsHelper.querySupportedModes(
                                    extensionsManager = extManager,
                                    baseSelector = CameraSelector.DEFAULT_BACK_CAMERA,
                                    isFrontCamera = false
                                )
                                val frontSupported = CameraExtensionsHelper.querySupportedModes(
                                    extensionsManager = extManager,
                                    baseSelector = CameraSelector.DEFAULT_FRONT_CAMERA,
                                    isFrontCamera = true
                                )

                                val desiredExt = if (isFront) {
                                    settings.preferredFrontExtensionMode
                                } else {
                                    settings.preferredExtensionMode
                                }
                                val resolved = CameraExtensionsHelper.resolveCameraSelector(
                                    extensionsManager = extManager,
                                    baseSelector = baseSelector,
                                    desiredMode = desiredExt,
                                    isFrontCamera = isFront
                                )
                                latestOnExtensionResolved(resolved.activeMode, rearSupported, frontSupported)

                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = pv.surfaceProvider
                                }

                                val highestResSelector = ResolutionSelector.Builder()
                                    .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                                    .build()

                                val capture = ImageCapture.Builder()
                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                    .setJpegQuality(95)
                                    .setResolutionSelector(highestResSelector)
                                    .setFlashMode(uiState.flashMode.toImageCaptureFlashMode())
                                    .build()

                                val imageAnalysis = if (settings.aiCameraEnabled) {
                                    ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()
                                        .apply { setAnalyzer(analysisExecutor, analyzer) }
                                } else {
                                    null
                                }

                                provider.unbindAll()
                                val cam = if (imageAnalysis != null) {
                                    runCatching {
                                        provider.bindToLifecycle(
                                            lifecycleOwner,
                                            resolved.cameraSelector,
                                            preview,
                                            capture,
                                            imageAnalysis
                                        )
                                    }.recoverCatching { extErr ->
                                        AppErrorLogger.logWarn(
                                            "CAMERA_BIND",
                                            "Mod ${resolved.activeMode} tidak serasi dengan ImageAnalysis; guna sambungan perkakasan tanpa analisis atau kamera normal.",
                                            extErr
                                        )
                                        provider.unbindAll()
                                        if (resolved.activeMode != CameraExtensionOption.NORMAL) {
                                            provider.bindToLifecycle(
                                                lifecycleOwner,
                                                resolved.cameraSelector,
                                                preview,
                                                capture
                                            )
                                        } else {
                                            provider.bindToLifecycle(
                                                lifecycleOwner,
                                                baseSelector,
                                                preview,
                                                capture
                                            )
                                        }
                                    }.recoverCatching { fallbackErr ->
                                        AppErrorLogger.logWarn(
                                            "CAMERA_BIND",
                                            "Gagal mengikat mod ${resolved.activeMode}; kembali ke kamera normal.",
                                            fallbackErr
                                        )
                                        provider.unbindAll()
                                        latestOnExtensionResolved(
                                            CameraExtensionOption.NORMAL,
                                            rearSupported,
                                            frontSupported
                                        )
                                        provider.bindToLifecycle(
                                            lifecycleOwner,
                                            baseSelector,
                                            preview,
                                            capture
                                        )
                                    }.getOrThrow()
                                } else {
                                    runCatching {
                                        provider.bindToLifecycle(
                                            lifecycleOwner,
                                            resolved.cameraSelector,
                                            preview,
                                            capture
                                        )
                                    }.recoverCatching {
                                        provider.unbindAll()
                                        latestOnExtensionResolved(
                                            CameraExtensionOption.NORMAL,
                                            rearSupported,
                                            frontSupported
                                        )
                                        provider.bindToLifecycle(
                                            lifecycleOwner,
                                            baseSelector,
                                            preview,
                                            capture
                                        )
                                    }.getOrThrow()
                                }

                                boundCamera = cam
                                imageCapture = capture
                            }.onFailure { err ->
                                AppErrorLogger.logError("CAMERA_BIND", "Gagal memulakan pratonton CameraX.", err)
                            }
                        }
                    }, ContextCompat.getMainExecutor(context))
                }

                onDispose {
                    disposed = true
                    analyzer.close()
                    runCatching { analysisExecutor.shutdown() }
                    runCatching { cameraProvider?.unbindAll() }
                }
            }

            // Garisan Grid Kamera (Rule of Thirds)
            if (settings.showCameraGrid) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeColor = Color.White.copy(alpha = 0.22f)
                    val thirdW = size.width / 3f
                    val thirdH = size.height / 3f
                    drawLine(strokeColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth = 1.5f)
                    drawLine(strokeColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), strokeWidth = 1.5f)
                    drawLine(strokeColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth = 1.5f)
                    drawLine(strokeColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), strokeWidth = 1.5f)
                }
            }

            // Bingkai Penjejak Wajah Pintar (hanya muncul apabila wajah sebenar dikesan)
            val trackedFace = uiState.liveScene.primaryFace
            if (settings.aiCameraEnabled &&
                settings.aiFaceAutoFocusEnabled &&
                uiState.activeMode == CaptureMode.CAMERA &&
                trackedFace != null
            ) {
                val boxColor = when {
                    trackedFace.eyesClosed -> Color(0xFFFBBF24)
                    settings.aiSmileShutterEnabled && trackedFace.isSmiling -> Color(0xFF34D399)
                    else -> Color(0xFF2DD4BF)
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val leftPx = trackedFace.left * size.width
                    val topPx = trackedFace.top * size.height
                    val boxW = ((trackedFace.right - trackedFace.left) * size.width).coerceAtLeast(48.dp.toPx())
                    val boxH = ((trackedFace.bottom - trackedFace.top) * size.height).coerceAtLeast(48.dp.toPx())
                    drawRoundRect(
                        color = boxColor.copy(alpha = 0.85f),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }

            // Bingkai Penjejak Objek Bergerak (muncul apabila tiada wajah dalam bingkai)
            val trackedObj = uiState.liveScene.primaryObject
            if (settings.aiCameraEnabled &&
                settings.aiObjectTrackingEnabled &&
                !uiState.useFrontCamera &&
                uiState.activeMode == CaptureMode.CAMERA &&
                trackedFace == null &&
                trackedObj != null
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val leftPx = trackedObj.left * size.width
                    val topPx = trackedObj.top * size.height
                    val boxW = ((trackedObj.right - trackedObj.left) * size.width).coerceAtLeast(48.dp.toPx())
                    val boxH = ((trackedObj.bottom - trackedObj.top) * size.height).coerceAtLeast(48.dp.toPx())
                    drawRoundRect(
                        color = Color(0xFF38BDF8).copy(alpha = 0.78f),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                        style = Stroke(width = 1.8.dp.toPx())
                    )
                }
            }

            // Gelang petunjuk Tap-to-Focus
            focusTapOffset?.let { tap ->
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = Color(0xFF2DD4BF),
                        radius = 36.dp.toPx(),
                        center = tap,
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                }
            }

            // Kesan kilat lembut apabila gambar ditangkap
            AnimatedVisibility(
                visible = shutterFlashVisible,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.55f))
                )
            }
        } else {
            CameraPermissionPlaceholder(
                onRequestCameraPermission = onRequestCameraPermission,
                onLaunchTextScanner = onLaunchTextScanner,
                onImportFromGallery = onImportFromGallery
            )
        }

        // Bar kawalan atas (Flash, AI, Cahaya EV, Grid, Sejarah, Tetapan)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!uiState.useFrontCamera && hasCameraPermission) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.Black.copy(alpha = 0.45f),
                            modifier = Modifier.clickable { onCycleFlash() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = when (uiState.flashMode) {
                                        CameraFlashMode.AUTO -> Icons.Rounded.FlashAuto
                                        CameraFlashMode.ON -> Icons.Rounded.FlashOn
                                        CameraFlashMode.OFF -> Icons.Rounded.FlashOff
                                        CameraFlashMode.TORCH -> Icons.Rounded.FlashlightOn
                                    },
                                    contentDescription = "Flash",
                                    tint = if (uiState.flashMode == CameraFlashMode.TORCH) {
                                        Color(0xFFFBBF24)
                                    } else {
                                        Color.White
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = uiState.flashMode.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    if (hasCameraPermission) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (settings.aiCameraEnabled) {
                                Color(0xFF0F766E).copy(alpha = 0.88f)
                            } else {
                                Color.Black.copy(alpha = 0.45f)
                            },
                            modifier = Modifier.clickable { onToggleAiCamera() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "AI Kamera",
                                    tint = if (settings.aiCameraEnabled) Color(0xFFCCFBF1) else Color.White.copy(alpha = 0.65f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "AI",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (settings.aiCameraEnabled) Color.White else Color.White.copy(alpha = 0.65f)
                                )
                            }
                        }
                    }

                    if (hasCameraPermission && exposureSupported) {
                        IconButton(
                            onClick = { showExposureControls = !showExposureControls },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(
                                    if (showExposureControls || exposureIndex != 0) {
                                        Color(0xFFD97706).copy(alpha = 0.78f)
                                    } else {
                                        Color.Black.copy(alpha = 0.45f)
                                    }
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Brightness6,
                                contentDescription = "Laras Cahaya EV",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (hasCameraPermission) {
                        IconButton(
                            onClick = onToggleGrid,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = if (settings.showCameraGrid) Icons.Rounded.GridOn else Icons.Rounded.GridOff,
                                contentDescription = "Grid",
                                tint = if (settings.showCameraGrid) Color(0xFF2DD4BF) else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.Black.copy(alpha = 0.45f),
                        modifier = Modifier.clickable { onOpenHistory() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = "Sejarah",
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = if (historyCount > 0) "$historyCount" else "Sejarah",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Tetapan",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // Peluncur Pendedahan Cahaya (EV) untuk mengelakkan silau/gelap semasa zum
            AnimatedVisibility(visible = hasCameraPermission && exposureSupported && showExposureControls) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "EV ${if (exposureIndex > 0) "+$exposureIndex" else "$exposureIndex"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFBBF24)
                        )
                        Slider(
                            value = exposureIndex.toFloat(),
                            onValueChange = { raw ->
                                val idx = raw.roundToInt().coerceIn(exposureMinIndex, exposureMaxIndex)
                                manualEvOverride = true
                                exposureIndex = idx
                                boundCamera?.cameraControl?.setExposureCompensationIndex(idx)
                            },
                            valueRange = exposureMinIndex.toFloat()..exposureMaxIndex.toFloat(),
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFFFBBF24),
                                activeTrackColor = Color(0xFFFBBF24)
                            )
                        )
                        if (exposureIndex != 0) {
                            Text(
                                text = "Reset",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF2DD4BF),
                                modifier = Modifier.clickable {
                                    manualEvOverride = false
                                    exposureIndex = 0
                                    boundCamera?.cameraControl?.setExposureCompensationIndex(0)
                                }
                            )
                        }
                    }
                }
            }

            // Baris kedua atas: Mod Sambungan Perkakasan + Togol Pantas Bokeh AI & Mod Malam 3x (Perisian)
            val activeCameraSupportedExtensions = if (uiState.useFrontCamera) {
                uiState.supportedFrontExtensionModes
            } else {
                uiState.supportedExtensionModes
            }
            if (hasCameraPermission && uiState.activeMode == CaptureMode.CAMERA) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeCameraSupportedExtensions.size > 1) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (uiState.activeExtensionMode != CameraExtensionOption.NORMAL) {
                                Color(0xFF0C4A6E).copy(alpha = 0.85f)
                            } else {
                                Color.Black.copy(alpha = 0.45f)
                            },
                            modifier = Modifier.clickable { onCycleExtensionMode() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = when (uiState.activeExtensionMode) {
                                        CameraExtensionOption.HDR -> Icons.Rounded.HdrOn
                                        CameraExtensionOption.NIGHT -> Icons.Rounded.NightsStay
                                        CameraExtensionOption.BOKEH -> Icons.Rounded.BlurOn
                                        CameraExtensionOption.FACE_RETOUCH -> Icons.Rounded.FaceRetouchingNatural
                                        else -> Icons.Rounded.AutoAwesome
                                    },
                                    contentDescription = "Mod Sambungan Kamera",
                                    tint = Color(0xFFBAE6FD),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (uiState.useFrontCamera) {
                                        "Swafoto: ${uiState.activeExtensionMode.label}"
                                    } else {
                                        "Mod: ${uiState.activeExtensionMode.label}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    // Pil Potret Bokeh AI Perisian (berfungsi pada semua telefon depan & belakang)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (settings.aiSoftwareBokehEnabled) {
                            Color(0xFF6D28D9).copy(alpha = 0.88f)
                        } else {
                            Color.Black.copy(alpha = 0.45f)
                        },
                        modifier = Modifier.clickable { onToggleSoftwareBokeh() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BlurOn,
                                contentDescription = "Bokeh AI",
                                tint = if (settings.aiSoftwareBokehEnabled) Color(0xFFEDE9FE) else Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Bokeh AI",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (settings.aiSoftwareBokehEnabled) FontWeight.Bold else FontWeight.Medium,
                                color = Color.White
                            )
                        }
                    }

                    // Pil Mod Malam Multi-Bingkai 3x Perisian
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (settings.aiSoftwareNightStackEnabled) {
                            Color(0xFF1D4ED8).copy(alpha = 0.88f)
                        } else {
                            Color.Black.copy(alpha = 0.45f)
                        },
                        modifier = Modifier.clickable { onToggleSoftwareNightStack() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NightsStay,
                                contentDescription = "Mod Malam 3x",
                                tint = if (settings.aiSoftwareNightStackEnabled) Color(0xFFDBEAFE) else Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Malam 3x",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (settings.aiSoftwareNightStackEnabled) FontWeight.Bold else FontWeight.Medium,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Kawalan bawah (Lencana AI Scene / Penunjuk Zon Tajam Zum, Zum, Mod & Shutter)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.80f),
                            Color.Black.copy(alpha = 0.94f)
                        )
                    )
                )
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Paparan AI Pintar Langsung: Kad QR/Kod Bar, Amaran Kualiti/Mata Tertutup & Lencana Adegan/Wajah
            if (uiState.activeMode == CaptureMode.CAMERA && hasCameraPermission && settings.aiCameraEnabled && uiState.zoomRatio < 3.0f) {
                val live = uiState.liveScene

                // 1. Kad Terapung Pengimbas QR & Kod Bar Langsung
                val qr = live.detectedQr
                if (!uiState.useFrontCamera && settings.aiQrScanEnabled && qr != null && qr.rawValue != dismissedQrRaw) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF0F172A).copy(alpha = 0.92f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFF38BDF8), RoundedCornerShape(18.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (qr.isWifi) Icons.Rounded.Wifi else Icons.Rounded.QrCodeScanner,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = qr.displayTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = qr.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFBAE6FD),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!qr.actionUri.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF0284C7),
                                    modifier = Modifier.clickable { onOpenQr(qr) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.OpenInNew,
                                            contentDescription = "Buka",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Buka",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { onCopyQr(qr) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Salin QR",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = { dismissedQrRaw = qr.rawValue },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Tutup QR",
                                    tint = Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }

                // 2. Amaran Kualiti Langsung (Mata Tertutup / Kabur / Silau / Gelap)
                val qualityWarningText = when {
                    live.faceCount > 0 && live.anyEyesClosed ->
                        "Mata tertutup dikesan — tunggu seketika"
                    settings.aiQualityGuardEnabled && live.qualityAlert != AiQualityAlert.NONE ->
                        live.qualityAlert.label
                    else -> null
                }
                if (qualityWarningText != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF78350F).copy(alpha = 0.90f),
                        modifier = Modifier.border(
                            1.dp,
                            Color(0xFFFBBF24).copy(alpha = 0.7f),
                            RoundedCornerShape(14.dp)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = Color(0xFFFDE68A),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = qualityWarningText,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFEF3C7),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 3. Lencana Dokumen / Wajah / Adegan AI (Tepat tanpa salah kesan perabot)
                if (!uiState.useFrontCamera && (live.hasStrongDocumentText || live.scene == AiSceneType.DOKUMEN)) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF0F766E).copy(alpha = 0.94f),
                        modifier = Modifier
                            .border(1.dp, Color(0xFF5EEAD4), RoundedCornerShape(22.dp))
                            .clickable { onLaunchTextScanner() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DocumentScanner,
                                contentDescription = null,
                                tint = Color(0xFFCCFBF1),
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = "Dokumen dikesan — Ketik untuk Imbas",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (settings.textOcrEnabled && live.previewTextSnippet.isNotBlank()) {
                                    Text(
                                        text = live.previewTextSnippet,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFCCFBF1),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                } else if (live.scene != AiSceneType.UMUM || live.faceCount > 0 || live.primaryObject != null) {
                    val sceneBadgeText = when {
                        live.faceCount > 0 && settings.aiSmileShutterEnabled -> {
                            val prefix = if (uiState.useFrontCamera) "AI Swafoto" else "AI Potret"
                            "$prefix • ${live.faceCount} Wajah (Senyum Auto)"
                        }
                        live.faceCount > 0 -> {
                            val prefix = if (uiState.useFrontCamera) "AI Swafoto" else "AI Potret"
                            "$prefix • ${live.faceCount} Wajah"
                        }
                        uiState.useFrontCamera -> "AI Swafoto • ${live.scene.label}"
                        live.scene != AiSceneType.UMUM -> "AI • ${live.scene.label}"
                        live.primaryObject != null -> "Fokus Objek • ${live.primaryObject.label}"
                        else -> "AI • ${live.scene.label}"
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier.border(
                            1.dp,
                            Color(0xFF2DD4BF).copy(alpha = 0.65f),
                            RoundedCornerShape(18.dp)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    live.faceCount > 0 && settings.aiSmileShutterEnabled -> Icons.Rounded.SentimentSatisfiedAlt
                                    live.faceCount > 0 || live.scene == AiSceneType.POTRET -> Icons.Rounded.Face
                                    live.scene == AiSceneType.MAKANAN -> Icons.Rounded.Restaurant
                                    live.scene == AiSceneType.LANDSKAP -> Icons.Rounded.Landscape
                                    live.scene == AiSceneType.MALAM -> Icons.Rounded.NightsStay
                                    live.primaryObject != null -> Icons.Rounded.CenterFocusStrong
                                    else -> Icons.Rounded.AutoAwesome
                                },
                                contentDescription = null,
                                tint = Color(0xFF2DD4BF),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = sceneBadgeText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            nightBurstProgressText?.let { progressMsg ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF1E3A8A).copy(alpha = 0.92f),
                    modifier = Modifier.border(1.dp, Color(0xFF93C5FD), RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFFDBEAFE)
                        )
                        Text(
                            text = progressMsg,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            // Penunjuk Zon Tajam Zum & Kawalan Pratetap Zum
            if (uiState.activeMode == CaptureMode.CAMERA && hasCameraPermission) {
                if (uiState.zoomRatio > 1.08f) {
                    val isSharpZone = uiState.zoomRatio <= 2.25f
                    val zoomText = String.format(Locale.ENGLISH, "%.1fx", uiState.zoomRatio)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSharpZone) {
                            Color(0xFF065F46).copy(alpha = 0.85f)
                        } else {
                            Color(0xFF92400E).copy(alpha = 0.88f)
                        }
                    ) {
                        Text(
                            text = if (isSharpZone) {
                                "Zum $zoomText • Zon Tajam (Penajaman HD aktif)"
                            } else {
                                "Zum $zoomText • Zum Digital Tinggi — pegang stabil"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                val zoomPresets = buildList {
                    add(1f to "1x")
                    if (hardwareMaxZoom >= 2f) add(2f to "2x")
                    if (hardwareMaxZoom >= 3f) add(3f to "3x")
                    if (hardwareMaxZoom >= 5f) add(5f to "5x")
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    zoomPresets.forEach { (zoomVal, label) ->
                        val selected = abs(uiState.zoomRatio - zoomVal) < 0.25f
                        Surface(
                            shape = CircleShape,
                            color = if (selected) Color(0xFF2DD4BF) else Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier
                                .size(36.dp)
                                .clickable { onZoomChanged(zoomVal) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color(0xFF042F2E) else Color.White
                                )
                            }
                        }
                    }
                }
            } else if (uiState.activeMode == CaptureMode.TEXT_SCANNER) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF115E59).copy(alpha = 0.82f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFFCCFBF1),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = when {
                                !settings.textOcrEnabled ->
                                    "Text Scanner Upgrade • Auto 4 Bucu & Lurus Dokumen"
                                settings.hasByokApiKey ->
                                    "Text Scanner Upgrade • Auto 4 Bucu + Baca Teks & AI BYOK"
                                else ->
                                    "Text Scanner Upgrade • Auto 4 Bucu + Baca Teks Offline"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFCCFBF1)
                        )
                    }
                }
            }

            // Penukar Mod Pantas: Kamera <-> Text Scanner
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.White.copy(alpha = 0.14f)
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ModePill(
                        label = CaptureMode.CAMERA.label,
                        selected = uiState.activeMode == CaptureMode.CAMERA,
                        onClick = { onSelectMode(CaptureMode.CAMERA) }
                    )
                    ModePill(
                        label = CaptureMode.TEXT_SCANNER.label,
                        selected = uiState.activeMode == CaptureMode.TEXT_SCANNER,
                        onClick = {
                            onSelectMode(CaptureMode.TEXT_SCANNER)
                            onLaunchTextScanner()
                        }
                    )
                }
            }

            // Baris Butang Utama
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .clickable {
                            if (uiState.activeMode == CaptureMode.TEXT_SCANNER || uiState.lastCapturedBitmap == null) {
                                onImportFromGallery()
                            } else {
                                onOpenLastPhotoOcr()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val thumb = uiState.lastCapturedBitmap
                    if (thumb != null && uiState.activeMode == CaptureMode.CAMERA) {
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = "Foto Terakhir",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "Import Galeri",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                if (uiState.activeMode == CaptureMode.CAMERA) {
                    val busy = uiState.isCapturing || isShutterBusy
                    Box(
                        modifier = Modifier
                            .size(78.dp)
                            .clip(CircleShape)
                            .border(4.dp, Color.White, CircleShape)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(if (busy) Color(0xFF94A3B8) else Color.White)
                            .clickable(enabled = !busy && hasCameraPermission) {
                                val cap = imageCapture ?: return@clickable
                                scope.launch {
                                    isShutterBusy = true
                                    try {
                                        if (settings.aiSoftwareNightStackEnabled) {
                                            val burst = mutableListOf<File>()
                                            for (idx in 1..3) {
                                                nightBurstProgressText = "Mod Malam 3x • Merakam $idx/3 (pegang stabil)"
                                                if (idx == 1) {
                                                    shutterFlashVisible = true
                                                    delay(65)
                                                    shutterFlashVisible = false
                                                }
                                                CameraGalleryHelper.capturePhotoToTempFile(context, cap)
                                                    .onSuccess { file -> burst.add(file) }
                                                if (idx < 3) delay(70)
                                            }
                                            nightBurstProgressText = "Menggabungkan ${burst.size} bingkai malam..."
                                            if (burst.isNotEmpty()) {
                                                onNightBurstCaptured(burst)
                                            }
                                        } else {
                                            shutterFlashVisible = true
                                            delay(80)
                                            shutterFlashVisible = false
                                            CameraGalleryHelper.capturePhotoToTempFile(context, cap)
                                                .onSuccess { file -> onPhotoCaptured(file) }
                                        }
                                    } finally {
                                        nightBurstProgressText = null
                                        isShutterBusy = false
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                strokeWidth = 3.dp,
                                color = Color(0xFF0F172A)
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(78.dp)
                            .clip(CircleShape)
                            .border(4.dp, Color(0xFF2DD4BF), CircleShape)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0F766E))
                            .clickable(enabled = !uiState.isLaunchingScanner) {
                                onLaunchTextScanner()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (uiState.isLaunchingScanner) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                strokeWidth = 3.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.DocumentScanner,
                                contentDescription = "Imbas Teks",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                if (uiState.activeMode == CaptureMode.CAMERA) {
                    IconButton(
                        onClick = onToggleFacing,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cameraswitch,
                            contentDescription = "Tukar Kamera",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onImportFromGallery,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "Pilih dari Galeri",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) Color(0xFF2DD4BF) else Color.Transparent,
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color(0xFF042F2E) else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun CameraPermissionPlaceholder(
    onRequestCameraPermission: () -> Unit,
    onLaunchTextScanner: () -> Unit,
    onImportFromGallery: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.CameraAlt,
            contentDescription = null,
            tint = Color(0xFF2DD4BF),
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Kebenaran Kamera Diperlukan",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Benarkan akses kamera untuk menggunakan DocScannerMY sebagai kamera harian AI anda. Anda masih boleh menggunakan Text Scanner atau Import Galeri.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.78f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onRequestCameraPermission,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF2DD4BF),
                contentColor = Color(0xFF042F2E)
            )
        ) {
            Text("Benarkan Kamera", fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onClick = onLaunchTextScanner) {
                Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Text Scanner")
            }
            FilledTonalButton(onClick = onImportFromGallery) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Galeri")
            }
        }
    }
}
