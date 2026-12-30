package com.muzrc.docscannermy.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Portrait
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.muzrc.docscannermy.data.AiTextAction
import com.muzrc.docscannermy.data.AppSettings
import com.muzrc.docscannermy.data.FormatUtils
import com.muzrc.docscannermy.data.ImageFilterMode
import com.muzrc.docscannermy.data.OcrEngineMode
import com.muzrc.docscannermy.data.OfflineTranslateTarget
import com.muzrc.docscannermy.engine.PortraitBackgroundEffect
import com.muzrc.docscannermy.ui.theme.DocScannerColors
import com.muzrc.docscannermy.viewmodel.ActiveScanEditorState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanResultScreen(
    editor: ActiveScanEditorState,
    settings: AppSettings,
    onBack: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onSelectFilter: (ImageFilterMode) -> Unit,
    onToggleRemoveShadow: () -> Unit,
    onTogglePortraitEffect: (PortraitBackgroundEffect) -> Unit,
    onRotatePage: () -> Unit,
    onSaveToGallery: () -> Unit,
    onExportPdf: (Boolean) -> Unit,
    onShareImage: () -> Unit,
    onRunOcr: (OcrEngineMode?) -> Unit,
    onRunOfflineTranslate: (OfflineTranslateTarget) -> Unit,
    onRunSmartAiAction: (AiTextAction) -> Unit,
    onApplyAiActionResult: () -> Unit,
    onClearAiActionResult: () -> Unit,
    onUpdateOcrText: (String) -> Unit,
    onCopyText: (String) -> Unit,
    onShareText: (String) -> Unit,
    onOpenSettingsForByok: () -> Unit,
    onScanAgain: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Hasil Text Scanner",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (editor.pageCount > 0) {
                            Text(
                                text = "Halaman ${editor.currentPageIndex + 1}/${editor.pageCount} • ${FormatUtils.formatFileSize(editor.currentPageSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    IconButton(onClick = onScanAgain) {
                        Icon(Icons.Rounded.DocumentScanner, contentDescription = "Imbas Lagi")
                    }
                    IconButton(onClick = onShareImage, enabled = editor.pageCount > 0) {
                        Icon(Icons.Rounded.Share, contentDescription = "Kongsi Gambar")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Pratonton Imej Dokumen + Kawalan Halaman & Putar
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    var previewScale by remember(editor.currentPageIndex, editor.selectedFilter) {
                        mutableFloatStateOf(1f)
                    }
                    var previewOffset by remember(editor.currentPageIndex, editor.selectedFilter) {
                        mutableStateOf(Offset.Zero)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black)
                            .pointerInput(editor.currentPageIndex, editor.selectedFilter) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (previewScale > 1.05f) {
                                            previewScale = 1f
                                            previewOffset = Offset.Zero
                                        } else {
                                            previewScale = 2.5f
                                        }
                                    }
                                )
                            }
                            .pointerInput(editor.currentPageIndex, editor.selectedFilter) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    do {
                                        val event = awaitPointerEvent()
                                        val pointerCount = event.changes.count { it.pressed }
                                        if (pointerCount >= 2 || previewScale > 1.05f) {
                                            val zoomChange = event.calculateZoom()
                                            val panChange = event.calculatePan()
                                            val nextScale = (previewScale * zoomChange).coerceIn(1f, 5f)
                                            if (nextScale <= 1.02f) {
                                                previewScale = 1f
                                                previewOffset = Offset.Zero
                                            } else {
                                                previewScale = nextScale
                                                val maxPanX = (size.width * (nextScale - 1f)) / 2f
                                                val maxPanY = (size.height * (nextScale - 1f)) / 2f
                                                previewOffset = Offset(
                                                    x = (previewOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                                    y = (previewOffset.y + panChange.y).coerceIn(-maxPanY, maxPanY)
                                                )
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = editor.currentPreviewBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Pratonton Imbasan",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = previewScale
                                        scaleY = previewScale
                                        translationX = previewOffset.x
                                        translationY = previewOffset.y
                                    }
                            )
                        }

                        if (previewScale > 1.05f) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Black.copy(alpha = 0.68f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .clickable {
                                        previewScale = 1f
                                        previewOffset = Offset.Zero
                                    }
                            ) {
                                Text(
                                    text = "${String.format(Locale.ENGLISH, "%.1fx", previewScale)} • Reset",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF2DD4BF),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        if (editor.isProcessingImage) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .clickable(enabled = !editor.isProcessingImage) { onRotatePage() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RotateRight,
                                    contentDescription = "Putar",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Putar",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }

                        if (editor.pageCount > 1) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color.Black.copy(alpha = 0.68f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onSelectPage(editor.currentPageIndex - 1) },
                                    enabled = editor.currentPageIndex > 0,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Sebelumnya", tint = Color.White)
                                }
                                Text(
                                    text = "${editor.currentPageIndex + 1} / ${editor.pageCount}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                                IconButton(
                                    onClick = { onSelectPage(editor.currentPageIndex + 1) },
                                    enabled = editor.currentPageIndex < editor.pageCount - 1,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Seterusnya", tint = Color.White)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ImageFilterMode.entries.forEach { mode ->
                            FilterChip(
                                selected = editor.selectedFilter == mode,
                                onClick = { onSelectFilter(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = editor.removeShadowEnabled,
                            onClick = onToggleRemoveShadow,
                            enabled = !editor.isProcessingImage && editor.pageCount > 0,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.AutoFixHigh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Buang Bayang") }
                        )
                        FilterChip(
                            selected = editor.portraitEffect == PortraitBackgroundEffect.BOKEH_BLUR,
                            onClick = { onTogglePortraitEffect(PortraitBackgroundEffect.BOKEH_BLUR) },
                            enabled = !editor.isProcessingImage && editor.pageCount > 0,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.BlurOn,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Bokeh AI") }
                        )
                        FilterChip(
                            selected = editor.portraitEffect == PortraitBackgroundEffect.WHITE_BACKGROUND,
                            onClick = { onTogglePortraitEffect(PortraitBackgroundEffect.WHITE_BACKGROUND) },
                            enabled = !editor.isProcessingImage && editor.pageCount > 0,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Portrait,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Latar Putih") }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onSaveToGallery,
                            enabled = !editor.isExporting && editor.pageCount > 0,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (editor.isSavedToGallery) Icons.Rounded.CheckCircle else Icons.Rounded.Save,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (editor.isSavedToGallery) "Disimpan" else "Simpan Galeri")
                        }

                        FilledTonalButton(
                            onClick = { onExportPdf(false) },
                            enabled = !editor.isExporting && editor.pageCount > 0,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureAsPdf,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Simpan PDF")
                        }
                    }

                    if (editor.pageCount > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { onExportPdf(true) },
                            enabled = !editor.isExporting,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Jana & Kongsi PDF (${editor.pageCount} halaman)")
                        }
                    }
                }
            }

            // 2. Kad Pengecaman Teks (OCR) & Tindakan AI Pintar (dipaparkan jika diaktifkan di Tetapan)
            val showOcrSection = settings.textOcrEnabled || editor.ocrText.isNotBlank()
            if (showOcrSection) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Teks Dikesan (OCR)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (editor.ocrEngineLabel.isNotBlank()) {
                                Text(
                                    text = listOf(editor.ocrEngineLabel, editor.ocrMetaSummary)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (editor.isRunningOcr) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onRunOcr(OcrEngineMode.OFFLINE_MLKIT) },
                            enabled = !editor.isRunningOcr && editor.currentPreviewBitmap != null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("OCR Offline", maxLines = 1)
                        }

                        FilledTonalButton(
                            onClick = {
                                if (settings.hasByokApiKey) {
                                    onRunOcr(OcrEngineMode.AI_BYOK_UTAMA)
                                } else {
                                    onOpenSettingsForByok()
                                }
                            },
                            enabled = !editor.isRunningOcr && editor.currentPreviewBitmap != null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(if (settings.hasByokApiKey) "AI BYOK" else "Set BYOK", maxLines = 1)
                        }
                    }

                    editor.ocrHintOrError?.let { hint ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = DocScannerColors.AmberWarn.copy(alpha = 0.16f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = editor.ocrText,
                        onValueChange = onUpdateOcrText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 150.dp, max = 320.dp),
                        placeholder = {
                            Text("Teks hasil imbasan akan dipaparkan di sini. Anda boleh sunting terus sebelum menyalin.")
                        },
                        textStyle = MaterialTheme.typography.bodyMedium
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onCopyText(editor.ocrText) },
                            enabled = editor.ocrText.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Salin Teks")
                        }
                        OutlinedButton(
                            onClick = { onShareText(editor.ocrText) },
                            enabled = editor.ocrText.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kongsi Teks")
                        }
                    }
                }
            }

            // 3. Kad Tindakan AI Pintar (BYOK): Terjemah BM/EN, Ringkas & Susun Resit/Jadual
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Terjemah Offline & Tindakan AI",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (editor.isRunningAiAction) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else if (!settings.hasByokApiKey) {
                            TextButton(onClick = onOpenSettingsForByok) {
                                Text("Set Kunci")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OfflineTranslateTarget.entries.forEach { target ->
                            AssistChip(
                                onClick = { onRunOfflineTranslate(target) },
                                enabled = !editor.isRunningAiAction && editor.ocrText.isNotBlank(),
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Translate,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(target.shortLabel) }
                            )
                        }
                        AiTextAction.entries.forEach { action ->
                            AssistChip(
                                onClick = {
                                    if (settings.hasByokApiKey) {
                                        onRunSmartAiAction(action)
                                    } else {
                                        onOpenSettingsForByok()
                                    }
                                },
                                enabled = !editor.isRunningAiAction && (editor.ocrText.isNotBlank() || editor.currentPreviewBitmap != null),
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (action) {
                                            AiTextAction.TERJEMAH_BM, AiTextAction.TERJEMAH_EN -> Icons.Rounded.Translate
                                            AiTextAction.RINGKAS -> Icons.Rounded.Summarize
                                            AiTextAction.SUSUN_RESIT -> Icons.Rounded.ReceiptLong
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(action.shortLabel) }
                            )
                        }
                    }

                    editor.aiActionError?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = DocScannerColors.AmberWarn.copy(alpha = 0.16f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (editor.aiActionResultText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = editor.aiActionLabel.ifBlank { "Hasil AI" },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = onClearAiActionResult,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Tutup",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = editor.aiActionResultText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = { onCopyText(editor.aiActionResultText) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Salin", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = onApplyAiActionResult,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Ganti Teks", maxLines = 1)
                                    }
                                    IconButton(onClick = { onShareText(editor.aiActionResultText) }) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Kongsi Hasil AI")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Fungsi Baca Teks (OCR) Dimatikan",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Aktifkan dalam Tetapan jika mahu ekstrak atau salin teks daripada dokumen.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onOpenSettingsForByok) {
                            Text("Tetapan")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
