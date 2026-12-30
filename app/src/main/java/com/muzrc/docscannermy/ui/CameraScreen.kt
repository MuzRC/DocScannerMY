package com.muzrc.docscannermy.ui

import android.view.ViewGroup
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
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
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GridOff
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.muzrc.docscannermy.data.AppErrorLogger
import com.muzrc.docscannermy.data.AppSettings
import com.muzrc.docscannermy.data.CaptureMode
import com.muzrc.docscannermy.engine.CameraFlashMode
import com.muzrc.docscannermy.engine.CameraGalleryHelper
import com.muzrc.docscannermy.viewmodel.CameraUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.TimeUnit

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
    onToggleFacing: () -> Unit,
    onZoomChanged: (Float) -> Unit,
    onPhotoCaptured: (File) -> Unit,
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

    // Kemas kini zum kamera
    LaunchedEffect(boundCamera, uiState.zoomRatio) {
        val cam = boundCamera ?: return@LaunchedEffect
        val zoomState = cam.cameraInfo.zoomState.value
        val maxZoom = zoomState?.maxZoomRatio ?: 8f
        val minZoom = zoomState?.minZoomRatio ?: 1f
        cam.cameraControl.setZoomRatio(uiState.zoomRatio.coerceIn(minZoom, maxZoom))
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
                    .pointerInput(boundCamera, uiState.zoomRatio) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            if (zoomChange != 1f) {
                                onZoomChanged(uiState.zoomRatio * zoomChange)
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

            // Ikat CameraX ke lifecycle apabila kanta atau PreviewView berubah
            DisposableEffect(lifecycleOwner, previewViewRef, uiState.useFrontCamera) {
                val pv = previewViewRef
                var cameraProvider: ProcessCameraProvider? = null
                if (pv != null) {
                    val future = ProcessCameraProvider.getInstance(context)
                    future.addListener({
                        runCatching {
                            val provider = future.get()
                            cameraProvider = provider
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = pv.surfaceProvider
                            }
                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                .setFlashMode(uiState.flashMode.toImageCaptureFlashMode())
                                .build()

                            val selector = if (uiState.useFrontCamera) {
                                CameraSelector.DEFAULT_FRONT_CAMERA
                            } else {
                                CameraSelector.DEFAULT_BACK_CAMERA
                            }

                            provider.unbindAll()
                            val cam = provider.bindToLifecycle(
                                lifecycleOwner,
                                selector,
                                preview,
                                capture
                            )
                            boundCamera = cam
                            imageCapture = capture
                        }.onFailure { err ->
                            AppErrorLogger.logError("CAMERA_BIND", "Gagal memulakan pratonton CameraX.", err)
                        }
                    }, ContextCompat.getMainExecutor(context))
                }

                onDispose {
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

        // Bar kawalan atas (separuh telus)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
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
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    if (hasCameraPermission) {
                        IconButton(
                            onClick = onToggleGrid,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = if (settings.showCameraGrid) Icons.Rounded.GridOn else Icons.Rounded.GridOff,
                                contentDescription = "Grid",
                                tint = if (settings.showCameraGrid) Color(0xFF2DD4BF) else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (historyCount > 0) "$historyCount" else "Sejarah",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Tetapan",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Kawalan bawah (Zum, Mod Kamera / Text Scanner & Butang Tangkap)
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (uiState.activeMode == CaptureMode.CAMERA && hasCameraPermission) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(1f to "1x", 2f to "2x", 3f to "3x").forEach { (zoomVal, label) ->
                        val selected = kotlin.math.abs(uiState.zoomRatio - zoomVal) < 0.25f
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
                            text = if (settings.hasByokApiKey) {
                                "Text Scanner Upgrade • Auto 4 Bucu + OCR & AI BYOK"
                            } else {
                                "Text Scanner Upgrade • Auto 4 Bucu + OCR Luar Talian"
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

            // Baris Butang Utama (Kiri: Pratonton/Galeri | Tengah: Tangkap/Imbas | Kanan: Tukar Kamera/Import)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Kiri: Pratonton gambar terakhir (ketik untuk OCR) atau Import Galeri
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

                // Tengah: Butang Shutter Kamera atau Butang Lancar Text Scanner
                if (uiState.activeMode == CaptureMode.CAMERA) {
                    Box(
                        modifier = Modifier
                            .size(78.dp)
                            .clip(CircleShape)
                            .border(4.dp, Color.White, CircleShape)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(if (uiState.isCapturing) Color(0xFF94A3B8) else Color.White)
                            .clickable(enabled = !uiState.isCapturing && hasCameraPermission) {
                                val cap = imageCapture ?: return@clickable
                                scope.launch {
                                    shutterFlashVisible = true
                                    delay(90)
                                    shutterFlashVisible = false
                                    CameraGalleryHelper.capturePhotoToTempFile(context, cap)
                                        .onSuccess { file -> onPhotoCaptured(file) }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (uiState.isCapturing) {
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

                // Kanan: Tukar Kamera Depan/Belakang (Mod Kamera) atau Import Galeri (Mod Text Scanner)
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
            text = "Benarkan akses kamera untuk menggunakan DocScannerMY sebagai kamera harian anda. Anda masih boleh menggunakan Text Scanner atau Import Galeri.",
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
