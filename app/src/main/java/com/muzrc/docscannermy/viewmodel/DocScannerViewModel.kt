package com.muzrc.docscannermy.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.muzrc.docscannermy.DocScannerApp
import com.muzrc.docscannermy.data.AiSceneType
import com.muzrc.docscannermy.data.AiTextAction
import com.muzrc.docscannermy.data.AppErrorLogger
import com.muzrc.docscannermy.data.AppSettings
import com.muzrc.docscannermy.data.AppThemeMode
import com.muzrc.docscannermy.data.CameraExtensionOption
import com.muzrc.docscannermy.data.CaptureMode
import com.muzrc.docscannermy.data.CompressQuality
import com.muzrc.docscannermy.data.ErrorLogSnapshot
import com.muzrc.docscannermy.data.ImageFilterMode
import com.muzrc.docscannermy.data.OcrEngineMode
import com.muzrc.docscannermy.data.OfflineTranslateTarget
import com.muzrc.docscannermy.data.ScanSessionItem
import com.muzrc.docscannermy.engine.AiActionOutcome
import com.muzrc.docscannermy.engine.AiLiveSceneResult
import com.muzrc.docscannermy.engine.AiPhotoEnhancer
import com.muzrc.docscannermy.engine.AiPortraitBokehEngine
import com.muzrc.docscannermy.engine.DetectedQrInfo
import com.muzrc.docscannermy.engine.DocumentShadowRemover
import com.muzrc.docscannermy.engine.OfflineTranslateOutcome
import com.muzrc.docscannermy.engine.OfflineTranslatorEngine
import com.muzrc.docscannermy.engine.PortraitBackgroundEffect
import com.muzrc.docscannermy.engine.SoftwareNightStacker
import com.muzrc.docscannermy.engine.ByokKeyTestResult
import com.muzrc.docscannermy.engine.CameraFlashMode
import com.muzrc.docscannermy.engine.CameraGalleryHelper
import com.muzrc.docscannermy.engine.ImageCompressor
import com.muzrc.docscannermy.engine.OcrOutcome
import com.muzrc.docscannermy.engine.TextOcrEngine
import com.muzrc.docscannermy.updater.CachedApkInfo
import com.muzrc.docscannermy.updater.RemoteUpdateInfo
import com.muzrc.docscannermy.updater.UpdateCheckResult
import com.muzrc.docscannermy.updater.UpdateChecker
import com.muzrc.docscannermy.updater.UpdateDownloadService
import com.muzrc.docscannermy.updater.UpdateDownloadState
import com.muzrc.docscannermy.updater.UpdateProgressBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AppDestination {
    CAMERA,
    RESULT,
    HISTORY,
    SETTINGS
}

data class ActiveScanEditorState(
    val title: String = "Imbasan Baharu",
    val sourceBitmaps: List<Bitmap> = emptyList(),
    val previewBitmaps: List<Bitmap> = emptyList(),
    val jpegPages: List<ByteArray> = emptyList(),
    val rotationPerPage: List<Int> = emptyList(),
    val currentPageIndex: Int = 0,
    val selectedFilter: ImageFilterMode = ImageFilterMode.ASAL,
    val removeShadowEnabled: Boolean = false,
    val portraitEffect: PortraitBackgroundEffect? = null,
    val isProcessingImage: Boolean = false,
    val isRunningOcr: Boolean = false,
    val isExporting: Boolean = false,
    val ocrText: String = "",
    val ocrEngineLabel: String = "",
    val ocrMetaSummary: String = "",
    val ocrHintOrError: String? = null,
    val isRunningAiAction: Boolean = false,
    val aiActionLabel: String = "",
    val aiActionResultText: String = "",
    val aiActionError: String? = null,
    val isSavedToGallery: Boolean = false,
    val savedSessionId: String? = null
) {
    val pageCount: Int get() = previewBitmaps.size
    val currentPreviewBitmap: Bitmap? get() = previewBitmaps.getOrNull(currentPageIndex)
    val currentPageSizeBytes: Long get() = jpegPages.getOrNull(currentPageIndex)?.size?.toLong() ?: 0L
}

data class CameraUiState(
    val destination: AppDestination = AppDestination.CAMERA,
    val activeMode: CaptureMode = CaptureMode.CAMERA,
    val flashMode: CameraFlashMode = CameraFlashMode.AUTO,
    val useFrontCamera: Boolean = false,
    val zoomRatio: Float = 1f,
    val isCapturing: Boolean = false,
    val isLaunchingScanner: Boolean = false,
    val liveScene: AiLiveSceneResult = AiLiveSceneResult(),
    val activeExtensionMode: CameraExtensionOption = CameraExtensionOption.NORMAL,
    val supportedExtensionModes: List<CameraExtensionOption> = listOf(CameraExtensionOption.NORMAL),
    val supportedFrontExtensionModes: List<CameraExtensionOption> = listOf(CameraExtensionOption.NORMAL),
    val lastCapturedUri: Uri? = null,
    val lastCapturedBitmap: Bitmap? = null,
    val editor: ActiveScanEditorState = ActiveScanEditorState(),
    val isTestingByokKey: Boolean = false,
    val byokTestStatus: String? = null,
    val byokTestIsSuccess: Boolean = false,
    val errorLogSnapshot: ErrorLogSnapshot = ErrorLogSnapshot(emptyList(), "", 0, 0L),
    val historyStorageBytes: Long = 0L,
    val isCheckingUpdate: Boolean = false,
    val updateCheckResult: UpdateCheckResult? = null,
    val cachedApk: CachedApkInfo? = null
)

sealed interface UiEvent {
    data class ShowMessage(val text: String) : UiEvent
    data class CopyText(val text: String, val toastMessage: String = "Teks disalin ke papan keratan.") : UiEvent
    data class ShareFile(val uri: Uri, val mimeType: String, val chooserTitle: String) : UiEvent
    data class SharePlainText(val text: String, val subject: String) : UiEvent
    data class LaunchActivityIntent(val intent: Intent, val fallbackMessage: String) : UiEvent
}

class DocScannerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DocScannerApp
    private val settingsStore = app.settingsStore
    private val historyStore = app.scanHistoryStore

    val settingsFlow: StateFlow<AppSettings> = settingsStore.settingsFlow
    val historyFlow: StateFlow<List<ScanSessionItem>> = historyStore.historyFlow
    val updateDownloadStateFlow: StateFlow<UpdateDownloadState> = UpdateProgressBus.state

    private val _uiState = MutableStateFlow(
        CameraUiState(activeMode = settingsStore.current.defaultCaptureMode)
    )
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private val titleDateFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ENGLISH)

    init {
        viewModelScope.launch {
            historyStore.reload()
            refreshLatestGalleryThumbnail()
            refreshDiagnostics()
        }
    }

    fun navigateTo(destination: AppDestination) {
        _uiState.update { it.copy(destination = destination) }
        if (destination == AppDestination.SETTINGS) {
            refreshDiagnostics()
        } else if (destination == AppDestination.HISTORY) {
            viewModelScope.launch {
                historyStore.reload()
                val storage = withContext(Dispatchers.IO) { historyStore.getTotalStorageBytes() }
                _uiState.update { it.copy(historyStorageBytes = storage) }
            }
        }
    }

    fun onBackPressed(): Boolean {
        val current = _uiState.value.destination
        return if (current != AppDestination.CAMERA) {
            _uiState.update { it.copy(destination = AppDestination.CAMERA) }
            true
        } else {
            false
        }
    }

    fun selectCaptureMode(mode: CaptureMode) {
        _uiState.update { it.copy(activeMode = mode) }
    }

    fun cycleFlashMode() {
        _uiState.update { it.copy(flashMode = it.flashMode.next()) }
    }

    fun toggleCameraFacing() {
        _uiState.update {
            val nextFront = !it.useFrontCamera
            it.copy(
                useFrontCamera = nextFront,
                flashMode = if (nextFront) CameraFlashMode.OFF else it.flashMode,
                zoomRatio = 1f,
                liveScene = AiLiveSceneResult()
            )
        }
    }

    fun setZoomRatio(zoom: Float) {
        _uiState.update { it.copy(zoomRatio = zoom.coerceIn(1f, 8f)) }
    }

    fun setCapturing(capturing: Boolean) {
        _uiState.update { it.copy(isCapturing = capturing) }
    }

    fun setLaunchingScanner(launching: Boolean) {
        _uiState.update { it.copy(isLaunchingScanner = launching) }
    }

    fun onLiveSceneDetected(result: AiLiveSceneResult) {
        _uiState.update { it.copy(liveScene = result) }
    }

    fun clearLiveScene() {
        _uiState.update { it.copy(liveScene = AiLiveSceneResult()) }
    }

    fun onCameraExtensionResolved(
        active: CameraExtensionOption,
        rearSupported: List<CameraExtensionOption>,
        frontSupported: List<CameraExtensionOption>
    ) {
        _uiState.update {
            it.copy(
                activeExtensionMode = active,
                supportedExtensionModes = rearSupported.ifEmpty { listOf(CameraExtensionOption.NORMAL) },
                supportedFrontExtensionModes = frontSupported.ifEmpty { listOf(CameraExtensionOption.NORMAL) }
            )
        }
    }

    fun cycleSupportedExtensionMode() {
        val isFront = _uiState.value.useFrontCamera
        val supported = if (isFront) {
            _uiState.value.supportedFrontExtensionModes
        } else {
            _uiState.value.supportedExtensionModes
        }
        if (supported.size <= 1) return
        val currentIdx = supported.indexOf(_uiState.value.activeExtensionMode).coerceAtLeast(0)
        val next = supported[(currentIdx + 1) % supported.size]
        if (isFront) {
            settingsStore.setPreferredFrontExtensionMode(next)
        } else {
            settingsStore.setPreferredExtensionMode(next)
        }
        viewModelScope.launch {
            val camLabel = if (isFront) "Kamera depan" else "Kamera belakang"
            _events.emit(UiEvent.ShowMessage("$camLabel: ${next.label}"))
        }
    }

    fun refreshLatestGalleryThumbnail() {
        viewModelScope.launch {
            val latestUri = CameraGalleryHelper.queryLatestGalleryPhotoUri(app)
            val thumb = if (latestUri != null) {
                withContext(Dispatchers.IO) {
                    ImageCompressor.decodeNormalizedBitmap(app, latestUri, maxDimensionPx = 280)
                }
            } else {
                null
            }
            _uiState.update {
                it.copy(
                    lastCapturedUri = latestUri,
                    lastCapturedBitmap = thumb
                )
            }
        }
    }

    /**
     * Dipanggil selepas tangkapan Kamera Biasa (CameraX).
     * Jika AI Kamera & Penambahbaik Warna Foto AI aktif, profil warna adegan AI diterapkan secara automatik.
     */
    fun onRegularPhotoCaptured(tempFile: File) {
        val settings = settingsStore.current
        if (!settings.autoSaveToGallery) {
            loadUrisIntoEditor(
                uris = listOf(Uri.fromFile(tempFile)),
                titlePrefix = "Foto Kamera",
                runOcrImmediately = false
            )
            return
        }

        val isFront = _uiState.value.useFrontCamera
        val detectedScene = if (settings.aiCameraEnabled) {
            _uiState.value.liveScene.scene
        } else {
            AiSceneType.UMUM
        }
        val capturedZoom = if (isFront) 1f else _uiState.value.zoomRatio

        viewModelScope.launch {
            _uiState.update { it.copy(isCapturing = true) }
            try {
                val bokehBytes = if (settings.aiCameraEnabled && settings.aiSoftwareBokehEnabled) {
                    AiPortraitBokehEngine.processFileToJpeg(
                        sourceFile = tempFile,
                        effect = PortraitBackgroundEffect.BOKEH_BLUR,
                        jpegQuality = 94
                    ).getOrNull()
                } else {
                    null
                }

                val applySceneColor = settings.aiCameraEnabled && settings.aiPhotoEnhanceEnabled
                val isZoomedSharpen = !isFront && capturedZoom >= AiPhotoEnhancer.ZOOM_SHARPEN_THRESHOLD
                val enhancedBytes = when {
                    bokehBytes != null -> bokehBytes
                    applySceneColor || isZoomedSharpen -> {
                        AiPhotoEnhancer.enhanceCapturedPhotoIfNeeded(
                            sourceFile = tempFile,
                            scene = detectedScene,
                            zoomRatio = capturedZoom,
                            applySceneColor = applySceneColor,
                            applySmartToneAndAwb = settings.aiQualityGuardEnabled,
                            isFrontCamera = isFront,
                            jpegQuality = if (isZoomedSharpen) 95 else 92
                        ).getOrNull()
                    }
                    else -> null
                }

                val saveRes = if (enhancedBytes != null) {
                    CameraGalleryHelper.saveJpegToGallery(
                        context = app,
                        jpegBytes = enhancedBytes,
                        filePrefix = when {
                            bokehBytes != null -> "BOKEH_AI"
                            isFront -> "SELFIE_AI"
                            isZoomedSharpen -> "CAM_HD"
                            else -> "CAM_AI"
                        }
                    )
                } else {
                    CameraGalleryHelper.saveFileToGallery(
                        context = app,
                        sourceFile = tempFile,
                        filePrefix = if (isFront) "SELFIE" else "CAM"
                    )
                }

                saveRes.onSuccess { saved ->
                    val thumb = withContext(Dispatchers.IO) {
                        ImageCompressor.decodeNormalizedBitmap(app, saved.uri, maxDimensionPx = 280)
                            ?: ImageCompressor.decodeNormalizedFile(tempFile, maxDimensionPx = 280)
                    }
                    _uiState.update {
                        it.copy(
                            lastCapturedUri = saved.uri,
                            lastCapturedBitmap = thumb
                        )
                    }
                    val zoomLabel = String.format(Locale.ENGLISH, "%.1fx", capturedZoom)
                    val toastText = when {
                        bokehBytes != null ->
                            "Foto Potret Bokeh AI disimpan ke Galeri"
                        enhancedBytes != null && isFront ->
                            "Swafoto AI (${detectedScene.label}) disimpan ke Galeri"
                        enhancedBytes != null && isZoomedSharpen && applySceneColor && detectedScene != AiSceneType.UMUM ->
                            "Foto Zum $zoomLabel • AI (${detectedScene.label}) disimpan ke Galeri"
                        enhancedBytes != null && isZoomedSharpen ->
                            "Foto Zum $zoomLabel (Penajaman HD) disimpan ke Galeri"
                        enhancedBytes != null && detectedScene != AiSceneType.UMUM ->
                            "Foto AI (${detectedScene.label}) disimpan ke Galeri"
                        enhancedBytes != null ->
                            "Foto AI (Auto Cahaya & Warna) disimpan ke Galeri"
                        else ->
                            "Foto disimpan ke Galeri (DCIM/DocScannerMY)"
                    }
                    _events.emit(UiEvent.ShowMessage(toastText))
                }.onFailure { err ->
                    _events.emit(UiEvent.ShowMessage("Gagal simpan foto: ${err.localizedMessage ?: "Ralat storan"}"))
                }
            } finally {
                withContext(Dispatchers.IO) { runCatching { tempFile.delete() } }
                _uiState.update { it.copy(isCapturing = false) }
            }
        }
    }

    /**
     * Mod Malam Multi-Bingkai Perisian (3-frame burst stacking):
     * Menggabungkan 3 tangkapan pantas berturut-turut untuk mengurangkan hingar & mencerahkan gambar gelap.
     */
    fun onNightBurstCaptured(tempFiles: List<File>) {
        if (tempFiles.isEmpty()) return
        val settings = settingsStore.current
        viewModelScope.launch {
            _uiState.update { it.copy(isCapturing = true) }
            try {
                val stackedBytes = SoftwareNightStacker.stackBurstToJpeg(
                    burstFiles = tempFiles,
                    jpegQuality = 94,
                    maxDimensionPx = 2400
                ).getOrNull()

                if (!settings.autoSaveToGallery && stackedBytes != null) {
                    val outTmp = File(app.cacheDir, "night_preview_${System.currentTimeMillis()}.jpg")
                    withContext(Dispatchers.IO) {
                        FileOutputStream(outTmp, false).use { it.write(stackedBytes) }
                    }
                    loadUrisIntoEditor(
                        uris = listOf(Uri.fromFile(outTmp)),
                        titlePrefix = "Mod Malam 3x",
                        runOcrImmediately = false
                    )
                    return@launch
                }

                val saveRes = if (stackedBytes != null) {
                    CameraGalleryHelper.saveJpegToGallery(
                        context = app,
                        jpegBytes = stackedBytes,
                        filePrefix = "NIGHT_AI"
                    )
                } else {
                    CameraGalleryHelper.saveFileToGallery(
                        context = app,
                        sourceFile = tempFiles.first(),
                        filePrefix = "NIGHT"
                    )
                }

                saveRes.onSuccess { saved ->
                    val thumb = withContext(Dispatchers.IO) {
                        ImageCompressor.decodeNormalizedBitmap(app, saved.uri, maxDimensionPx = 280)
                    }
                    _uiState.update {
                        it.copy(
                            lastCapturedUri = saved.uri,
                            lastCapturedBitmap = thumb
                        )
                    }
                    _events.emit(
                        UiEvent.ShowMessage(
                            if (stackedBytes != null) {
                                "Foto Mod Malam 3x AI (${tempFiles.size} bingkai) disimpan ke Galeri"
                            } else {
                                "Foto malam disimpan ke Galeri"
                            }
                        )
                    )
                }.onFailure { err ->
                    _events.emit(UiEvent.ShowMessage("Gagal simpan foto malam: ${err.localizedMessage ?: "Ralat storan"}"))
                }
            } finally {
                withContext(Dispatchers.IO) {
                    tempFiles.forEach { runCatching { it.delete() } }
                }
                _uiState.update { it.copy(isCapturing = false) }
            }
        }
    }

    fun openLastCapturedForOcr() {
        val uri = _uiState.value.lastCapturedUri
        if (uri == null) {
            viewModelScope.launch {
                _events.emit(UiEvent.ShowMessage("Belum ada foto terbaharu. Tangkap gambar atau pilih dari Galeri."))
            }
            return
        }
        loadUrisIntoEditor(
            uris = listOf(uri),
            titlePrefix = "Foto Kamera",
            runOcrImmediately = true
        )
    }

    fun loadUrisIntoEditor(
        uris: List<Uri>,
        titlePrefix: String = "Imbasan Teks",
        runOcrImmediately: Boolean = true
    ) {
        if (uris.isEmpty()) return
        val settings = settingsStore.current
        val stamp = LocalDateTime.now().format(titleDateFmt)
        val initialRemoveShadow = settings.autoRemoveDocShadow &&
            titlePrefix != "Foto Kamera" &&
            titlePrefix != "Mod Malam 3x"

        _uiState.update {
            it.copy(
                destination = AppDestination.RESULT,
                editor = ActiveScanEditorState(
                    title = "$titlePrefix • $stamp",
                    selectedFilter = settings.defaultFilterMode,
                    removeShadowEnabled = initialRemoveShadow,
                    portraitEffect = null,
                    isProcessingImage = true
                )
            )
        }

        viewModelScope.launch {
            val decodedBitmaps = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    ImageCompressor.decodeNormalizedBitmap(
                        context = app,
                        uri = uri,
                        maxDimensionPx = settings.compressQuality.maxDimensionPx
                    )
                }
            }

            if (decodedBitmaps.isEmpty()) {
                _uiState.update {
                    it.copy(
                        destination = AppDestination.CAMERA,
                        editor = ActiveScanEditorState()
                    )
                }
                _events.emit(UiEvent.ShowMessage("Gagal membaca imej yang dipilih. Cuba imbas semula."))
                return@launch
            }

            val rotations = List(decodedBitmaps.size) { 0 }
            val processed = processPages(
                sources = decodedBitmaps,
                rotations = rotations,
                filterMode = settings.defaultFilterMode,
                quality = settings.compressQuality,
                removeShadow = initialRemoveShadow,
                portraitEffect = null
            )

            _uiState.update {
                it.copy(
                    editor = it.editor.copy(
                        sourceBitmaps = decodedBitmaps,
                        previewBitmaps = processed.first,
                        jpegPages = processed.second,
                        rotationPerPage = rotations,
                        currentPageIndex = 0,
                        isProcessingImage = false
                    )
                )
            }

            if (runOcrImmediately && settings.textOcrEnabled && settings.autoRunOcrAfterScan) {
                runOcrOnEditor(forceMode = null)
            }
        }
    }

    fun openHistoryItem(item: ScanSessionItem) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    destination = AppDestination.RESULT,
                    editor = ActiveScanEditorState(
                        title = item.title,
                        selectedFilter = item.filterUsed,
                        ocrText = item.extractedText,
                        ocrEngineLabel = if (item.extractedText.isNotBlank()) "Disimpan dalam Sejarah" else "",
                        isProcessingImage = true,
                        isSavedToGallery = !item.savedGalleryUri.isNullOrBlank(),
                        savedSessionId = item.id
                    )
                )
            }

            val loadedBitmaps = withContext(Dispatchers.IO) {
                item.imagePaths.mapNotNull { path ->
                    ImageCompressor.decodeNormalizedFile(File(path), maxDimensionPx = 2200)
                }
            }

            if (loadedBitmaps.isEmpty()) {
                _uiState.update { it.copy(destination = AppDestination.HISTORY) }
                _events.emit(UiEvent.ShowMessage("Fail gambar sejarah ini tidak lagi ditemui."))
                return@launch
            }

            val rawBytes = withContext(Dispatchers.IO) {
                item.imagePaths.mapNotNull { path ->
                    val f = File(path)
                    if (f.exists()) runCatching { f.readBytes() }.getOrNull() else null
                }
            }

            _uiState.update {
                it.copy(
                    editor = it.editor.copy(
                        sourceBitmaps = loadedBitmaps,
                        previewBitmaps = loadedBitmaps,
                        jpegPages = rawBytes,
                        rotationPerPage = List(loadedBitmaps.size) { 0 },
                        currentPageIndex = 0,
                        isProcessingImage = false
                    )
                )
            }
        }
    }

    fun selectEditorPage(index: Int) {
        _uiState.update { state ->
            val maxIndex = (state.editor.pageCount - 1).coerceAtLeast(0)
            state.copy(editor = state.editor.copy(currentPageIndex = index.coerceIn(0, maxIndex)))
        }
    }

    fun updateEditorTitle(newTitle: String) {
        _uiState.update { it.copy(editor = it.editor.copy(title = newTitle)) }
    }

    fun updateEditorOcrText(newText: String) {
        _uiState.update { it.copy(editor = it.editor.copy(ocrText = newText)) }
        val sessionId = _uiState.value.editor.savedSessionId
        if (!sessionId.isNullOrBlank()) {
            viewModelScope.launch {
                historyStore.updateSessionText(sessionId, newText)
            }
        }
    }

    fun applyFilterInEditor(filterMode: ImageFilterMode) {
        val current = _uiState.value.editor
        if (current.sourceBitmaps.isEmpty() || current.isProcessingImage) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(editor = it.editor.copy(selectedFilter = filterMode, isProcessingImage = true))
            }
            val processed = processPages(
                sources = current.sourceBitmaps,
                rotations = current.rotationPerPage,
                filterMode = filterMode,
                quality = settingsStore.current.compressQuality,
                removeShadow = current.removeShadowEnabled,
                portraitEffect = current.portraitEffect
            )
            _uiState.update {
                it.copy(
                    editor = it.editor.copy(
                        previewBitmaps = processed.first,
                        jpegPages = processed.second,
                        isProcessingImage = false
                    )
                )
            }
        }
    }

    fun toggleEditorRemoveShadow() {
        val current = _uiState.value.editor
        if (current.sourceBitmaps.isEmpty() || current.isProcessingImage) return
        val nextShadow = !current.removeShadowEnabled

        viewModelScope.launch {
            _uiState.update {
                it.copy(editor = it.editor.copy(removeShadowEnabled = nextShadow, isProcessingImage = true))
            }
            val processed = processPages(
                sources = current.sourceBitmaps,
                rotations = current.rotationPerPage,
                filterMode = current.selectedFilter,
                quality = settingsStore.current.compressQuality,
                removeShadow = nextShadow,
                portraitEffect = current.portraitEffect
            )
            _uiState.update {
                it.copy(
                    editor = it.editor.copy(
                        previewBitmaps = processed.first,
                        jpegPages = processed.second,
                        isProcessingImage = false
                    )
                )
            }
            _events.emit(
                UiEvent.ShowMessage(
                    if (nextShadow) "Bayang dokumen dibersihkan (Anti-Shadow)." else "Kesan buang bayang dimatikan."
                )
            )
        }
    }

    fun toggleEditorPortraitEffect(effect: PortraitBackgroundEffect) {
        val current = _uiState.value.editor
        if (current.sourceBitmaps.isEmpty() || current.isProcessingImage) return
        val nextEffect = if (current.portraitEffect == effect) null else effect

        viewModelScope.launch {
            _uiState.update {
                it.copy(editor = it.editor.copy(portraitEffect = nextEffect, isProcessingImage = true))
            }
            val processed = processPages(
                sources = current.sourceBitmaps,
                rotations = current.rotationPerPage,
                filterMode = current.selectedFilter,
                quality = settingsStore.current.compressQuality,
                removeShadow = current.removeShadowEnabled,
                portraitEffect = nextEffect
            )
            val appliedEffect = if (nextEffect != null && !processed.third) null else nextEffect
            _uiState.update {
                it.copy(
                    editor = it.editor.copy(
                        portraitEffect = appliedEffect,
                        previewBitmaps = processed.first,
                        jpegPages = processed.second,
                        isProcessingImage = false
                    )
                )
            }
            val msg = when {
                nextEffect == null -> "Kesan latar belakang dikembalikan asal."
                !processed.third -> "Tiada subjek manusia dikesan pada gambar ini."
                nextEffect == PortraitBackgroundEffect.BOKEH_BLUR -> "Kesan Potret Bokeh AI diterapkan."
                else -> "Latar belakang ditukar kepada putih bersih."
            }
            _events.emit(UiEvent.ShowMessage(msg))
        }
    }

    fun rotateCurrentPageInEditor() {
        val current = _uiState.value.editor
        if (current.sourceBitmaps.isEmpty() || current.isProcessingImage) return
        val pageIdx = current.currentPageIndex
        if (pageIdx !in current.rotationPerPage.indices) return

        val updatedRotations = current.rotationPerPage.toMutableList()
        updatedRotations[pageIdx] = (updatedRotations[pageIdx] + 90) % 360

        viewModelScope.launch {
            _uiState.update {
                it.copy(editor = it.editor.copy(rotationPerPage = updatedRotations, isProcessingImage = true))
            }
            val processed = processPages(
                sources = current.sourceBitmaps,
                rotations = updatedRotations,
                filterMode = current.selectedFilter,
                quality = settingsStore.current.compressQuality,
                removeShadow = current.removeShadowEnabled,
                portraitEffect = current.portraitEffect
            )
            _uiState.update {
                it.copy(
                    editor = it.editor.copy(
                        previewBitmaps = processed.first,
                        jpegPages = processed.second,
                        isProcessingImage = false
                    )
                )
            }
        }
    }

    fun runOcrOnEditor(forceMode: OcrEngineMode? = null) {
        val editor = _uiState.value.editor
        val targetBitmap = editor.currentPreviewBitmap ?: return
        val settings = settingsStore.current

        if (!settings.textOcrEnabled) {
            viewModelScope.launch {
                _events.emit(
                    UiEvent.ShowMessage("Fungsi Baca Teks (OCR) dimatikan. Aktifkan dalam Tetapan.")
                )
            }
            return
        }

        if (forceMode == OcrEngineMode.AI_BYOK_UTAMA && !settings.hasByokApiKey) {
            viewModelScope.launch {
                _events.emit(
                    UiEvent.ShowMessage("Masukkan kunci API Google AI Studio (BYOK) dalam Tetapan dahulu.")
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    editor = it.editor.copy(
                        isRunningOcr = true,
                        ocrHintOrError = null
                    )
                )
            }

            val outcome = when (forceMode) {
                OcrEngineMode.OFFLINE_MLKIT ->
                    TextOcrEngine.recognizeOfflineMlKit(targetBitmap, enhanceForSmallText = true)
                OcrEngineMode.AI_BYOK_UTAMA ->
                    TextOcrEngine.recognizeWithGeminiByok(targetBitmap, settings.geminiApiKey)
                else ->
                    TextOcrEngine.recognizeAuto(
                        sourceBitmap = targetBitmap,
                        mode = settings.ocrEngineMode,
                        apiKey = settings.geminiApiKey
                    )
            }

            when (outcome) {
                is OcrOutcome.Success -> {
                    val data = outcome.data
                    _uiState.update {
                        it.copy(
                            editor = it.editor.copy(
                                isRunningOcr = false,
                                ocrText = data.text,
                                ocrEngineLabel = data.engineLabel,
                                ocrMetaSummary = "${data.lineCount} baris • ${data.elapsedMs} ms",
                                ocrHintOrError = null
                            )
                        )
                    }
                    val sessionId = _uiState.value.editor.savedSessionId
                    if (!sessionId.isNullOrBlank()) {
                        historyStore.updateSessionText(sessionId, data.text)
                    }
                    if (settings.autoCopyExtractedText && data.text.isNotBlank()) {
                        _events.emit(
                            UiEvent.CopyText(
                                text = data.text,
                                toastMessage = "Teks dikesan & disalin secara automatik."
                            )
                        )
                    }
                }
                is OcrOutcome.Empty -> {
                    _uiState.update {
                        it.copy(
                            editor = it.editor.copy(
                                isRunningOcr = false,
                                ocrEngineLabel = outcome.engineLabel,
                                ocrMetaSummary = "0 baris",
                                ocrHintOrError = outcome.hint
                            )
                        )
                    }
                }
                is OcrOutcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            editor = it.editor.copy(
                                isRunningOcr = false,
                                ocrHintOrError = outcome.userMessage
                            )
                        )
                    }
                }
            }
        }
    }

    /**
     * Menjalankan tindakan AI Pintar BYOK (Terjemah BM/EN, Ringkas, Susun Resit/Jadual).
     */
    fun runSmartAiAction(action: AiTextAction) {
        val editor = _uiState.value.editor
        val settings = settingsStore.current
        if (!settings.hasByokApiKey) {
            viewModelScope.launch {
                _events.emit(
                    UiEvent.ShowMessage("Tetapkan kunci API Google AI Studio (BYOK) dalam Tetapan untuk guna ${action.shortLabel}.")
                )
            }
            return
        }
        if (editor.isRunningAiAction) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    editor = it.editor.copy(
                        isRunningAiAction = true,
                        aiActionError = null
                    )
                )
            }

            when (
                val outcome = TextOcrEngine.runSmartTextAction(
                    inputText = editor.ocrText,
                    action = action,
                    apiKey = settings.geminiApiKey,
                    optionalImage = editor.currentPreviewBitmap
                )
            ) {
                is AiActionOutcome.Success -> {
                    _uiState.update {
                        it.copy(
                            editor = it.editor.copy(
                                isRunningAiAction = false,
                                aiActionLabel = "${action.label} • ${outcome.modelUsed} (${outcome.elapsedMs} ms)",
                                aiActionResultText = outcome.resultText,
                                aiActionError = null
                            )
                        )
                    }
                }
                is AiActionOutcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            editor = it.editor.copy(
                                isRunningAiAction = false,
                                aiActionError = outcome.userMessage
                            )
                        )
                    }
                }
            }
        }
    }

    /**
     * Terjemahan Dokumen 100% Luar Talian (ML Kit On-Device Translate + Language ID) tanpa kunci API BYOK.
     */
    fun runOfflineTranslate(target: OfflineTranslateTarget) {
        val editor = _uiState.value.editor
        if (editor.isRunningAiAction) return
        if (editor.ocrText.isBlank()) {
            viewModelScope.launch {
                _events.emit(UiEvent.ShowMessage("Tiada teks OCR untuk diterjemahkan secara offline."))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    editor = it.editor.copy(
                        isRunningAiAction = true,
                        aiActionError = null
                    )
                )
            }

            when (val outcome = OfflineTranslatorEngine.translateOffline(editor.ocrText, target)) {
                is OfflineTranslateOutcome.Success -> {
                    _uiState.update {
                        it.copy(
                            editor = it.editor.copy(
                                isRunningAiAction = false,
                                aiActionLabel = "Terjemah Offline (${outcome.sourceLangLabel} -> ${outcome.targetLangLabel}) • ${outcome.elapsedMs} ms",
                                aiActionResultText = outcome.translatedText,
                                aiActionError = null
                            )
                        )
                    }
                }
                is OfflineTranslateOutcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            editor = it.editor.copy(
                                isRunningAiAction = false,
                                aiActionError = outcome.userMessage
                            )
                        )
                    }
                }
            }
        }
    }

    fun applyAiActionResultToEditor() {
        val resultText = _uiState.value.editor.aiActionResultText.trim()
        if (resultText.isBlank()) return
        updateEditorOcrText(resultText)
        clearAiActionResult()
        viewModelScope.launch {
            _events.emit(UiEvent.ShowMessage("Hasil AI digantikan ke ruangan teks utama."))
        }
    }

    fun clearAiActionResult() {
        _uiState.update {
            it.copy(
                editor = it.editor.copy(
                    aiActionLabel = "",
                    aiActionResultText = "",
                    aiActionError = null
                )
            )
        }
    }

    fun saveEditorToGalleryAndHistory() {
        val editor = _uiState.value.editor
        if (editor.jpegPages.isEmpty() || editor.isExporting) return

        viewModelScope.launch {
            _uiState.update { it.copy(editor = it.editor.copy(isExporting = true)) }
            try {
                var firstGalleryUri: Uri? = null
                var savedCount = 0
                for (bytes in editor.jpegPages) {
                    val res = CameraGalleryHelper.saveJpegToGallery(
                        context = app,
                        jpegBytes = bytes,
                        filePrefix = "SCAN"
                    )
                    res.onSuccess { photo ->
                        if (firstGalleryUri == null) firstGalleryUri = photo.uri
                        savedCount++
                    }
                }

                val sessionRes = if (editor.savedSessionId == null) {
                    historyStore.saveSession(
                        title = editor.title,
                        jpegPages = editor.jpegPages,
                        extractedText = editor.ocrText,
                        filterUsed = editor.selectedFilter,
                        savedGalleryUri = firstGalleryUri?.toString()
                    )
                } else {
                    historyStore.updateSessionText(editor.savedSessionId, editor.ocrText)
                    null
                }

                val newSessionId = sessionRes?.getOrNull()?.id ?: editor.savedSessionId
                _uiState.update {
                    it.copy(
                        editor = it.editor.copy(
                            isSavedToGallery = savedCount > 0,
                            savedSessionId = newSessionId
                        )
                    )
                }

                if (savedCount > 0) {
                    refreshLatestGalleryThumbnail()
                    _events.emit(
                        UiEvent.ShowMessage("$savedCount halaman disimpan ke Galeri & Sejarah.")
                    )
                } else {
                    _events.emit(UiEvent.ShowMessage("Gagal menyimpan gambar ke Galeri."))
                }
            } finally {
                _uiState.update { it.copy(editor = it.editor.copy(isExporting = false)) }
            }
        }
    }

    fun exportEditorToPdf(shareAfter: Boolean) {
        val editor = _uiState.value.editor
        if (editor.jpegPages.isEmpty() || editor.isExporting) return

        viewModelScope.launch {
            _uiState.update { it.copy(editor = it.editor.copy(isExporting = true)) }
            try {
                val tempFiles = withContext(Dispatchers.IO) {
                    val tmpDir = File(app.cacheDir, "pdf_pages_tmp").apply { mkdirs() }
                    editor.jpegPages.mapIndexed { idx, bytes ->
                        val f = File(tmpDir, "p_${System.currentTimeMillis()}_$idx.jpg")
                        FileOutputStream(f, false).use { it.write(bytes) }
                        f
                    }
                }

                val fileName = CameraGalleryHelper.buildFileName("DocScannerMY", "pdf")
                val exportFile = historyStore.createExportFile(fileName)
                val pdfRes = withContext(Dispatchers.IO) {
                    ImageCompressor.buildPdfFromImageFiles(
                        imageFiles = tempFiles,
                        outputFile = exportFile,
                        documentTitle = editor.title
                    )
                }

                withContext(Dispatchers.IO) {
                    tempFiles.forEach { runCatching { it.delete() } }
                }

                pdfRes.onSuccess { pdfFile ->
                    CameraGalleryHelper.savePdfToDownloads(
                        context = app,
                        pdfFile = pdfFile,
                        displayName = fileName
                    )
                    if (shareAfter) {
                        val shareUri = CameraGalleryHelper.createShareableFileUri(app, pdfFile)
                        _events.emit(
                            UiEvent.ShareFile(
                                uri = shareUri,
                                mimeType = "application/pdf",
                                chooserTitle = "Kongsi Dokumen PDF"
                            )
                        )
                    } else {
                        _events.emit(
                            UiEvent.ShowMessage("PDF disimpan ke Downloads/DocScannerMY/$fileName")
                        )
                    }
                }.onFailure { err ->
                    _events.emit(
                        UiEvent.ShowMessage("Gagal menjana PDF: ${err.localizedMessage ?: "Ralat sistem"}")
                    )
                }
            } finally {
                _uiState.update { it.copy(editor = it.editor.copy(isExporting = false)) }
            }
        }
    }

    fun shareCurrentEditorImage() {
        val editor = _uiState.value.editor
        val bytes = editor.jpegPages.getOrNull(editor.currentPageIndex) ?: return
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                val out = historyStore.createExportFile(CameraGalleryHelper.buildFileName("SHARE", "jpg"))
                FileOutputStream(out, false).use { it.write(bytes) }
                out
            }
            val uri = CameraGalleryHelper.createShareableFileUri(app, file)
            _events.emit(
                UiEvent.ShareFile(
                    uri = uri,
                    mimeType = "image/jpeg",
                    chooserTitle = "Kongsi Gambar Imbasan"
                )
            )
        }
    }

    fun copyText(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            _events.emit(UiEvent.CopyText(text))
        }
    }

    fun shareText(text: String, subject: String = "Teks Imbasan DocScannerMY") {
        if (text.isBlank()) return
        viewModelScope.launch {
            _events.emit(UiEvent.SharePlainText(text, subject))
        }
    }

    fun deleteHistorySession(sessionId: String) {
        viewModelScope.launch {
            historyStore.deleteSession(sessionId)
            val storage = withContext(Dispatchers.IO) { historyStore.getTotalStorageBytes() }
            _uiState.update { it.copy(historyStorageBytes = storage) }
            _events.emit(UiEvent.ShowMessage("Rekod imbasan dipadam."))
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            historyStore.clearAllHistory()
            _uiState.update { it.copy(historyStorageBytes = 0L) }
            _events.emit(UiEvent.ShowMessage("Semua sejarah imbasan telah dikosongkan."))
        }
    }

    // --- Tetapan, AI Kamera & BYOK ---

    fun setThemeMode(mode: AppThemeMode) = settingsStore.setThemeMode(mode)
    fun setDefaultCaptureMode(mode: CaptureMode) = settingsStore.setDefaultCaptureMode(mode)
    fun setDefaultFilterMode(mode: ImageFilterMode) = settingsStore.setDefaultFilterMode(mode)
    fun setCompressQuality(quality: CompressQuality) = settingsStore.setCompressQuality(quality)
    fun setTextOcrEnabled(enabled: Boolean) {
        settingsStore.setTextOcrEnabled(enabled)
        viewModelScope.launch {
            _events.emit(
                UiEvent.ShowMessage(
                    if (enabled) "Fungsi Baca Teks (OCR) diaktifkan." else "Fungsi Baca Teks (OCR) dimatikan."
                )
            )
        }
    }
    fun setAutoRunOcrAfterScan(enabled: Boolean) = settingsStore.setAutoRunOcrAfterScan(enabled)
    fun setOcrEngineMode(mode: OcrEngineMode) = settingsStore.setOcrEngineMode(mode)
    fun setAutoSaveToGallery(enabled: Boolean) = settingsStore.setAutoSaveToGallery(enabled)
    fun setAutoCopyExtractedText(enabled: Boolean) = settingsStore.setAutoCopyExtractedText(enabled)
    fun setShowCameraGrid(enabled: Boolean) = settingsStore.setShowCameraGrid(enabled)
    fun setScannerPageLimit(limit: Int) = settingsStore.setScannerPageLimit(limit)
    fun setAiPhotoEnhanceEnabled(enabled: Boolean) = settingsStore.setAiPhotoEnhanceEnabled(enabled)
    fun setAiQrScanEnabled(enabled: Boolean) = settingsStore.setAiQrScanEnabled(enabled)
    fun setAiFaceAutoFocusEnabled(enabled: Boolean) = settingsStore.setAiFaceAutoFocusEnabled(enabled)
    fun setAiSmileShutterEnabled(enabled: Boolean) = settingsStore.setAiSmileShutterEnabled(enabled)
    fun setAiQualityGuardEnabled(enabled: Boolean) = settingsStore.setAiQualityGuardEnabled(enabled)
    fun setAiSoftwareBokehEnabled(enabled: Boolean) = settingsStore.setAiSoftwareBokehEnabled(enabled)
    fun setAiSoftwareNightStackEnabled(enabled: Boolean) = settingsStore.setAiSoftwareNightStackEnabled(enabled)
    fun setAiObjectTrackingEnabled(enabled: Boolean) = settingsStore.setAiObjectTrackingEnabled(enabled)
    fun setAutoRemoveDocShadow(enabled: Boolean) = settingsStore.setAutoRemoveDocShadow(enabled)

    fun toggleAiSoftwareBokeh() {
        val next = !settingsStore.current.aiSoftwareBokehEnabled
        settingsStore.setAiSoftwareBokehEnabled(next)
        if (next && settingsStore.current.aiSoftwareNightStackEnabled) {
            settingsStore.setAiSoftwareNightStackEnabled(false)
        }
        viewModelScope.launch {
            _events.emit(
                UiEvent.ShowMessage(
                    if (next) "Potret Bokeh AI Perisian diaktifkan (semua kamera)." else "Potret Bokeh AI Perisian dimatikan."
                )
            )
        }
    }

    fun toggleAiSoftwareNightStack() {
        val next = !settingsStore.current.aiSoftwareNightStackEnabled
        settingsStore.setAiSoftwareNightStackEnabled(next)
        if (next && settingsStore.current.aiSoftwareBokehEnabled) {
            settingsStore.setAiSoftwareBokehEnabled(false)
        }
        viewModelScope.launch {
            _events.emit(
                UiEvent.ShowMessage(
                    if (next) "Mod Malam 3x Multi-Bingkai diaktifkan — pegang stabil semasa tangkap." else "Mod Malam 3x dimatikan."
                )
            )
        }
    }

    fun openDetectedQr(qr: DetectedQrInfo) {
        val target = qr.actionUri?.trim().orEmpty()
        if (target.isBlank()) {
            copyDetectedQr(qr)
            return
        }
        viewModelScope.launch {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            _events.emit(
                UiEvent.LaunchActivityIntent(
                    intent = viewIntent,
                    fallbackMessage = "Tiada aplikasi dapat membuka pautan QR ini."
                )
            )
        }
    }

    fun copyDetectedQr(qr: DetectedQrInfo) {
        val text = qr.copyText.trim()
        if (text.isBlank()) return
        viewModelScope.launch {
            val msg = if (qr.isWifi) {
                "Kata laluan / SSID Wi-Fi disalin ke papan keratan."
            } else {
                "Kandungan QR disalin ke papan keratan."
            }
            _events.emit(UiEvent.CopyText(text = text, toastMessage = msg))
        }
    }
    fun setPreferredExtensionMode(option: CameraExtensionOption) = settingsStore.setPreferredExtensionMode(option)
    fun setPreferredFrontExtensionMode(option: CameraExtensionOption) = settingsStore.setPreferredFrontExtensionMode(option)

    fun setAiCameraEnabled(enabled: Boolean) {
        settingsStore.setAiCameraEnabled(enabled)
        if (!enabled) {
            clearLiveScene()
        }
    }

    fun toggleAiCamera() {
        val next = !settingsStore.current.aiCameraEnabled
        setAiCameraEnabled(next)
        viewModelScope.launch {
            _events.emit(
                UiEvent.ShowMessage(if (next) "AI Kamera diaktifkan." else "AI Kamera dimatikan.")
            )
        }
    }

    fun saveByokApiKey(key: String) {
        settingsStore.setGeminiApiKey(key)
        _uiState.update { it.copy(byokTestStatus = null) }
        viewModelScope.launch {
            val msg = if (key.trim().isEmpty()) {
                "Kunci API BYOK telah dikosongkan."
            } else {
                "Kunci API BYOK disimpan secara setempat dalam telefon."
            }
            _events.emit(UiEvent.ShowMessage(msg))
        }
    }

    fun clearByokApiKey() {
        settingsStore.clearGeminiApiKey()
        _uiState.update { it.copy(byokTestStatus = null, byokTestIsSuccess = false) }
        viewModelScope.launch {
            _events.emit(UiEvent.ShowMessage("Kunci API BYOK telah dipadam."))
        }
    }

    fun testByokApiKey(keyInput: String) {
        val key = keyInput.trim()
        if (key.isEmpty()) {
            _uiState.update {
                it.copy(
                    byokTestStatus = "Masukkan kunci API Google AI Studio dahulu.",
                    byokTestIsSuccess = false
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isTestingByokKey = true, byokTestStatus = "Menguji sambungan AI...") }
            when (val res = TextOcrEngine.testByokApiKey(key)) {
                is ByokKeyTestResult.Ok -> {
                    settingsStore.setGeminiApiKey(key)
                    _uiState.update {
                        it.copy(
                            isTestingByokKey = false,
                            byokTestStatus = "Berjaya disambung (${res.modelUsed}). Kunci telah disimpan.",
                            byokTestIsSuccess = true
                        )
                    }
                }
                is ByokKeyTestResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isTestingByokKey = false,
                            byokTestStatus = res.message,
                            byokTestIsSuccess = false
                        )
                    }
                }
            }
        }
    }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            val snapshot = withContext(Dispatchers.IO) { AppErrorLogger.readSnapshot() }
            val storage = withContext(Dispatchers.IO) { historyStore.getTotalStorageBytes() }
            val cached = withContext(Dispatchers.IO) { UpdateChecker.findCachedDownloadedApk(app) }
            _uiState.update {
                it.copy(
                    errorLogSnapshot = snapshot,
                    historyStorageBytes = storage,
                    cachedApk = cached
                )
            }
        }
    }

    // --- Sistem Kemas Kini Manual (In-App Updater) ---

    fun checkForUpdateManually() {
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true) }
            val result = UpdateChecker.checkForUpdate()
            val cached = withContext(Dispatchers.IO) { UpdateChecker.findCachedDownloadedApk(app) }
            _uiState.update {
                it.copy(
                    isCheckingUpdate = false,
                    updateCheckResult = result,
                    cachedApk = cached
                )
            }
        }
    }

    fun startUpdateDownload(info: RemoteUpdateInfo) {
        UpdateDownloadService.startDownload(app, info)
        viewModelScope.launch {
            _events.emit(
                UiEvent.ShowMessage("Memuat turun v${info.versionName} di latar belakang (terus jalan walaupun skrin padam).")
            )
        }
    }

    fun cancelUpdateDownload() {
        UpdateDownloadService.cancelDownload(app)
        viewModelScope.launch {
            _events.emit(UiEvent.ShowMessage("Muat turun kemas kini dibatalkan."))
        }
    }

    fun installApkFromPath(apkPath: String) {
        viewModelScope.launch {
            val file = File(apkPath)
            if (!file.exists() || file.length() == 0L) {
                refreshDiagnostics()
                _events.emit(UiEvent.ShowMessage("Fail APK tidak lagi ditemui. Sila muat turun semula."))
                return@launch
            }
            if (!app.packageManager.canRequestPackageInstalls()) {
                _events.emit(
                    UiEvent.ShowMessage("Benarkan 'Pasang aplikasi tidak dikenali' untuk DocScannerMY, kemudian tekan Pasang sekali lagi.")
                )
                _events.emit(
                    UiEvent.LaunchActivityIntent(
                        intent = UpdateDownloadService.createUnknownSourcesSettingsIntent(app),
                        fallbackMessage = "Sila buka Tetapan telefon dan benarkan pemasangan aplikasi."
                    )
                )
                return@launch
            }
            val installIntent = UpdateDownloadService.createInstallApkIntent(app, file)
            _events.emit(
                UiEvent.LaunchActivityIntent(
                    intent = installIntent,
                    fallbackMessage = "Tidak dapat melancarkan pemasang APK pada peranti ini."
                )
            )
        }
    }

    fun clearErrorLogs() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { AppErrorLogger.clearLogs() }
            refreshDiagnostics()
            _events.emit(UiEvent.ShowMessage("Log ralat telah dikosongkan."))
        }
    }

    fun exportAndShareErrorLog() {
        viewModelScope.launch {
            val logFile = withContext(Dispatchers.IO) {
                val target = historyStore.createExportFile(
                    CameraGalleryHelper.buildFileName("DocScannerMY_ErrorLog", "txt")
                )
                AppErrorLogger.exportToReadableTextFile(target)
            }
            val uri = CameraGalleryHelper.createShareableFileUri(app, logFile)
            _events.emit(
                UiEvent.ShareFile(
                    uri = uri,
                    mimeType = "text/plain",
                    chooserTitle = "Kongsi Log Ralat DocScannerMY"
                )
            )
        }
    }

    private suspend fun processPages(
        sources: List<Bitmap>,
        rotations: List<Int>,
        filterMode: ImageFilterMode,
        quality: CompressQuality,
        removeShadow: Boolean = false,
        portraitEffect: PortraitBackgroundEffect? = null
    ): Triple<List<Bitmap>, List<ByteArray>, Boolean> = withContext(Dispatchers.Default) {
        val previews = mutableListOf<Bitmap>()
        val bytesList = mutableListOf<ByteArray>()
        var anyPortraitApplied = false

        sources.forEachIndexed { idx, src ->
            val rotDeg = rotations.getOrElse(idx) { 0 }
            var working = if (rotDeg != 0) ImageCompressor.rotateBitmap(src, rotDeg) else src

            if (removeShadow) {
                val cleaned = DocumentShadowRemover.removeShadows(working)
                if (cleaned !== working) {
                    if (working !== src) working.recycle()
                    working = cleaned
                }
            }

            if (portraitEffect != null) {
                val segmented = AiPortraitBokehEngine.applyEffectToBitmap(working, portraitEffect)
                if (segmented != null) {
                    anyPortraitApplied = true
                    if (working !== src) working.recycle()
                    working = segmented
                }
            }

            val compressed = ImageCompressor.prepareCompressedPreview(
                sourceBitmap = working,
                quality = quality,
                filterMode = filterMode
            )
            if (working !== src && working !== compressed.previewBitmap) {
                working.recycle()
            }
            previews.add(compressed.previewBitmap)
            bytesList.add(compressed.jpegBytes)
        }
        Triple(previews, bytesList, anyPortraitApplied)
    }
}
