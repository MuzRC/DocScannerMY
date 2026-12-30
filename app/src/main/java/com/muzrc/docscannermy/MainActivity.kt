package com.muzrc.docscannermy

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muzrc.docscannermy.data.CaptureMode
import com.muzrc.docscannermy.engine.ScanLauncherHelper
import com.muzrc.docscannermy.ui.CameraScreen
import com.muzrc.docscannermy.ui.HistoryScreen
import com.muzrc.docscannermy.ui.ScanResultScreen
import com.muzrc.docscannermy.ui.SettingsScreen
import com.muzrc.docscannermy.ui.UpdaterCard
import com.muzrc.docscannermy.ui.theme.DocScannerTheme
import com.muzrc.docscannermy.updater.RemoteUpdateInfo
import com.muzrc.docscannermy.updater.UpdateNotificationHelper
import com.muzrc.docscannermy.viewmodel.AppDestination
import com.muzrc.docscannermy.viewmodel.DocScannerViewModel
import com.muzrc.docscannermy.viewmodel.UiEvent
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: DocScannerViewModel by viewModels()
    private val pendingQuickScan = mutableStateOf(false)
    private val pendingSharedUris = mutableStateOf<List<Uri>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val settings by viewModel.settingsFlow.collectAsStateWithLifecycle()
            val historyItems by viewModel.historyFlow.collectAsStateWithLifecycle()
            val downloadState by viewModel.updateDownloadStateFlow.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()

            var pendingDownloadInfo by remember { mutableStateOf<RemoteUpdateInfo?>(null) }

            var hasCameraPermission by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                )
            }

            val cameraPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                hasCameraPermission = granted
                if (!granted) {
                    Toast.makeText(
                        this,
                        "Kebenaran kamera diperlukan untuk mod kamera harian.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { _ ->
                val queued = pendingDownloadInfo
                pendingDownloadInfo = null
                if (queued != null) {
                    viewModel.startUpdateDownload(queued)
                }
            }

            val documentScannerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                viewModel.setLaunchingScanner(false)
                val uris = ScanLauncherHelper.extractScannedImageUris(result.resultCode, result.data)
                if (uris.isNotEmpty()) {
                    viewModel.loadUrisIntoEditor(
                        uris = uris,
                        titlePrefix = "Text Scanner",
                        runOcrImmediately = true
                    )
                }
            }

            val galleryPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
            ) { uris ->
                if (uris.isNotEmpty()) {
                    viewModel.loadUrisIntoEditor(
                        uris = uris,
                        titlePrefix = "Import Galeri",
                        runOcrImmediately = true
                    )
                }
            }

            fun launchTextScannerUpgrade() {
                scope.launch {
                    viewModel.setLaunchingScanner(true)
                    val res = ScanLauncherHelper.prepareScanIntentSender(
                        activity = this@MainActivity,
                        pageLimit = settings.scannerPageLimit,
                        allowGalleryInsideScanner = true
                    )
                    res.onSuccess { intentSender ->
                        documentScannerLauncher.launch(
                            IntentSenderRequest.Builder(intentSender).build()
                        )
                    }.onFailure { err ->
                        viewModel.setLaunchingScanner(false)
                        Toast.makeText(
                            this@MainActivity,
                            err.message ?: "Gagal membuka Text Scanner.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }

            fun startUpdateDownloadWithPermissionCheck(info: RemoteUpdateInfo) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !UpdateNotificationHelper.hasPostNotificationPermission(this@MainActivity)
                ) {
                    pendingDownloadInfo = info
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.startUpdateDownload(info)
                }
            }

            LaunchedEffect(Unit) {
                if (!hasCameraPermission) {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            }

            LaunchedEffect(pendingQuickScan.value) {
                if (pendingQuickScan.value) {
                    pendingQuickScan.value = false
                    viewModel.selectCaptureMode(CaptureMode.TEXT_SCANNER)
                    launchTextScannerUpgrade()
                }
            }

            LaunchedEffect(pendingSharedUris.value) {
                val incomingUris = pendingSharedUris.value
                if (incomingUris.isNotEmpty()) {
                    pendingSharedUris.value = emptyList()
                    viewModel.loadUrisIntoEditor(
                        uris = incomingUris,
                        titlePrefix = "Kongsi Masuk",
                        runOcrImmediately = true
                    )
                }
            }

            LaunchedEffect(Unit) {
                viewModel.events.collect { event ->
                    when (event) {
                        is UiEvent.ShowMessage -> {
                            Toast.makeText(this@MainActivity, event.text, Toast.LENGTH_SHORT).show()
                        }
                        is UiEvent.CopyText -> {
                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("DocScannerMY", event.text))
                            Toast.makeText(this@MainActivity, event.toastMessage, Toast.LENGTH_SHORT).show()
                        }
                        is UiEvent.ShareFile -> {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = event.mimeType
                                putExtra(Intent.EXTRA_STREAM, event.uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            startActivity(Intent.createChooser(shareIntent, event.chooserTitle))
                        }
                        is UiEvent.SharePlainText -> {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, event.subject)
                                putExtra(Intent.EXTRA_TEXT, event.text)
                            }
                            startActivity(Intent.createChooser(shareIntent, "Kongsi Teks"))
                        }
                        is UiEvent.LaunchActivityIntent -> {
                            runCatching {
                                startActivity(event.intent)
                            }.onFailure {
                                Toast.makeText(
                                    this@MainActivity,
                                    event.fallbackMessage,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                }
            }

            BackHandler(enabled = uiState.destination != AppDestination.CAMERA) {
                viewModel.onBackPressed()
            }

            DocScannerTheme(themeMode = settings.themeMode) {
                when (uiState.destination) {
                    AppDestination.CAMERA -> {
                        CameraScreen(
                            uiState = uiState,
                            settings = settings,
                            hasCameraPermission = hasCameraPermission,
                            historyCount = historyItems.size,
                            onRequestCameraPermission = {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            onSelectMode = { viewModel.selectCaptureMode(it) },
                            onCycleFlash = { viewModel.cycleFlashMode() },
                            onToggleGrid = { viewModel.setShowCameraGrid(!settings.showCameraGrid) },
                            onToggleAiCamera = { viewModel.toggleAiCamera() },
                            onToggleSoftwareBokeh = { viewModel.toggleAiSoftwareBokeh() },
                            onToggleSoftwareNightStack = { viewModel.toggleAiSoftwareNightStack() },
                            onCycleExtensionMode = { viewModel.cycleSupportedExtensionMode() },
                            onExtensionResolved = { active, rearSupported, frontSupported ->
                                viewModel.onCameraExtensionResolved(active, rearSupported, frontSupported)
                            },
                            onLiveSceneDetected = { viewModel.onLiveSceneDetected(it) },
                            onOpenQr = { viewModel.openDetectedQr(it) },
                            onCopyQr = { viewModel.copyDetectedQr(it) },
                            onToggleFacing = { viewModel.toggleCameraFacing() },
                            onZoomChanged = { viewModel.setZoomRatio(it) },
                            onPhotoCaptured = { viewModel.onRegularPhotoCaptured(it) },
                            onNightBurstCaptured = { viewModel.onNightBurstCaptured(it) },
                            onLaunchTextScanner = { launchTextScannerUpgrade() },
                            onImportFromGallery = {
                                galleryPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onOpenLastPhotoOcr = { viewModel.openLastCapturedForOcr() },
                            onOpenHistory = { viewModel.navigateTo(AppDestination.HISTORY) },
                            onOpenSettings = { viewModel.navigateTo(AppDestination.SETTINGS) }
                        )
                    }

                    AppDestination.RESULT -> {
                        ScanResultScreen(
                            editor = uiState.editor,
                            settings = settings,
                            onBack = { viewModel.navigateTo(AppDestination.CAMERA) },
                            onSelectPage = { viewModel.selectEditorPage(it) },
                            onSelectFilter = { viewModel.applyFilterInEditor(it) },
                            onToggleRemoveShadow = { viewModel.toggleEditorRemoveShadow() },
                            onTogglePortraitEffect = { effect -> viewModel.toggleEditorPortraitEffect(effect) },
                            onRotatePage = { viewModel.rotateCurrentPageInEditor() },
                            onSaveToGallery = { viewModel.saveEditorToGalleryAndHistory() },
                            onExportPdf = { share -> viewModel.exportEditorToPdf(shareAfter = share) },
                            onShareImage = { viewModel.shareCurrentEditorImage() },
                            onRunOcr = { mode -> viewModel.runOcrOnEditor(forceMode = mode) },
                            onRunOfflineTranslate = { target -> viewModel.runOfflineTranslate(target) },
                            onRunSmartAiAction = { action -> viewModel.runSmartAiAction(action) },
                            onApplyAiActionResult = { viewModel.applyAiActionResultToEditor() },
                            onClearAiActionResult = { viewModel.clearAiActionResult() },
                            onUpdateOcrText = { viewModel.updateEditorOcrText(it) },
                            onCopyText = { viewModel.copyText(it) },
                            onShareText = { viewModel.shareText(it) },
                            onOpenSettingsForByok = { viewModel.navigateTo(AppDestination.SETTINGS) },
                            onScanAgain = { launchTextScannerUpgrade() }
                        )
                    }

                    AppDestination.HISTORY -> {
                        HistoryScreen(
                            historyItems = historyItems,
                            storageBytes = uiState.historyStorageBytes,
                            onBack = { viewModel.navigateTo(AppDestination.CAMERA) },
                            onOpenItem = { viewModel.openHistoryItem(it) },
                            onCopyText = { viewModel.copyText(it) },
                            onDeleteItem = { viewModel.deleteHistorySession(it) },
                            onClearAll = { viewModel.clearAllHistory() }
                        )
                    }

                    AppDestination.SETTINGS -> {
                        SettingsScreen(
                            settings = settings,
                            supportedExtensions = uiState.supportedExtensionModes,
                            supportedFrontExtensions = uiState.supportedFrontExtensionModes,
                            isTestingByokKey = uiState.isTestingByokKey,
                            byokTestStatus = uiState.byokTestStatus,
                            byokTestIsSuccess = uiState.byokTestIsSuccess,
                            errorLogSnapshot = uiState.errorLogSnapshot,
                            onBack = { viewModel.navigateTo(AppDestination.CAMERA) },
                            onSaveByokKey = { viewModel.saveByokApiKey(it) },
                            onTestByokKey = { viewModel.testByokApiKey(it) },
                            onClearByokKey = { viewModel.clearByokApiKey() },
                            onToggleTextOcr = { viewModel.setTextOcrEnabled(it) },
                            onToggleAutoRunOcr = { viewModel.setAutoRunOcrAfterScan(it) },
                            onSelectOcrEngine = { viewModel.setOcrEngineMode(it) },
                            onToggleAiCamera = { viewModel.setAiCameraEnabled(it) },
                            onToggleAiPhotoEnhance = { viewModel.setAiPhotoEnhanceEnabled(it) },
                            onToggleAiQrScan = { viewModel.setAiQrScanEnabled(it) },
                            onToggleAiFaceAutoFocus = { viewModel.setAiFaceAutoFocusEnabled(it) },
                            onToggleAiSmileShutter = { viewModel.setAiSmileShutterEnabled(it) },
                            onToggleAiQualityGuard = { viewModel.setAiQualityGuardEnabled(it) },
                            onToggleAiSoftwareBokeh = { viewModel.setAiSoftwareBokehEnabled(it) },
                            onToggleAiSoftwareNightStack = { viewModel.setAiSoftwareNightStackEnabled(it) },
                            onToggleAiObjectTracking = { viewModel.setAiObjectTrackingEnabled(it) },
                            onToggleAutoRemoveDocShadow = { viewModel.setAutoRemoveDocShadow(it) },
                            onSelectExtensionMode = { viewModel.setPreferredExtensionMode(it) },
                            onSelectFrontExtensionMode = { viewModel.setPreferredFrontExtensionMode(it) },
                            onSelectDefaultMode = { viewModel.setDefaultCaptureMode(it) },
                            onSelectDefaultFilter = { viewModel.setDefaultFilterMode(it) },
                            onSelectQuality = { viewModel.setCompressQuality(it) },
                            onSelectPageLimit = { viewModel.setScannerPageLimit(it) },
                            onToggleAutoSaveGallery = { viewModel.setAutoSaveToGallery(it) },
                            onToggleAutoCopyText = { viewModel.setAutoCopyExtractedText(it) },
                            onToggleCameraGrid = { viewModel.setShowCameraGrid(it) },
                            onSelectTheme = { viewModel.setThemeMode(it) },
                            onExportErrorLog = { viewModel.exportAndShareErrorLog() },
                            onClearErrorLog = { viewModel.clearErrorLogs() },
                            updaterSection = {
                                UpdaterCard(
                                    isChecking = uiState.isCheckingUpdate,
                                    checkResult = uiState.updateCheckResult,
                                    downloadState = downloadState,
                                    cachedApk = uiState.cachedApk,
                                    onCheckUpdate = { viewModel.checkForUpdateManually() },
                                    onStartDownload = { info -> startUpdateDownloadWithPermissionCheck(info) },
                                    onCancelDownload = { viewModel.cancelUpdateDownload() },
                                    onInstallApkPath = { path -> viewModel.installApkFromPath(path) }
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(incoming: Intent?) {
        if (incoming == null) return
        when (incoming.action) {
            ACTION_QUICK_TEXT_SCAN -> {
                pendingQuickScan.value = true
            }
            Intent.ACTION_SEND -> {
                val uris = extractSingleSharedUri(incoming)
                if (uris.isNotEmpty()) {
                    pendingSharedUris.value = uris
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = extractMultipleSharedUris(incoming)
                if (uris.isNotEmpty()) {
                    pendingSharedUris.value = uris
                }
            }
        }
    }

    private fun extractSingleSharedUri(intent: Intent): List<Uri> {
        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (streamUri != null) return listOf(streamUri)

        val clip = intent.clipData ?: return emptyList()
        if (clip.itemCount > 0) {
            clip.getItemAt(0)?.uri?.let { return listOf(it) }
        }
        return emptyList()
    }

    private fun extractMultipleSharedUris(intent: Intent): List<Uri> {
        val extraList: List<Uri>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
        }
        if (!extraList.isNullOrEmpty()) {
            return extraList.take(20)
        }

        val clip = intent.clipData ?: return emptyList()
        val collected = mutableListOf<Uri>()
        for (i in 0 until clip.itemCount.coerceAtMost(20)) {
            clip.getItemAt(i)?.uri?.let { collected.add(it) }
        }
        return collected
    }

    companion object {
        const val ACTION_QUICK_TEXT_SCAN = "com.muzrc.docscannermy.ACTION_QUICK_TEXT_SCAN"
    }
}
