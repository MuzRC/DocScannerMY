package com.muzrc.docscannermy.engine

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabel
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.objects.DetectedObject
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.muzrc.docscannermy.data.AiQualityAlert
import com.muzrc.docscannermy.data.AiSceneType
import com.muzrc.docscannermy.data.AppErrorLogger
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

data class DetectedFaceBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val centerX: Float,
    val centerY: Float,
    val isSmiling: Boolean,
    val eyesClosed: Boolean
)

data class DetectedQrInfo(
    val rawValue: String,
    val displayTitle: String,
    val subtitle: String,
    val actionUri: String? = null,
    val copyText: String = rawValue,
    val isWifi: Boolean = false
)

data class DetectedObjectBox(
    val trackingId: Int?,
    val label: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val centerX: Float,
    val centerY: Float
)

data class AiLiveSceneResult(
    val scene: AiSceneType = AiSceneType.UMUM,
    val confidence: Float = 0f,
    val hasStrongDocumentText: Boolean = false,
    val detectedLineCount: Int = 0,
    val previewTextSnippet: String = "",
    val averageLuma: Int = 128,
    val rawTopLabel: String = "",
    val faceCount: Int = 0,
    val primaryFace: DetectedFaceBox? = null,
    val anyEyesClosed: Boolean = false,
    val smileTriggerReady: Boolean = false,
    val primaryObject: DetectedObjectBox? = null,
    val detectedQr: DetectedQrInfo? = null,
    val qualityAlert: AiQualityAlert = AiQualityAlert.NONE,
    val sharpnessScore: Int = 100,
    val highlightClipRatio: Float = 0f
)

private data class FrameLightMetrics(
    val avgLuma: Int = 128,
    val sharpnessScore: Int = 100,
    val highlightClipRatio: Float = 0f
)

/**
 * Enjin AI Kamera Pintar Langsung (100% luar talian):
 * 1. Pengesan Wajah Sebenar (ML Kit Face Detection): Auto-fokus muka, kesan mata tertutup & senyum (Smile Shutter).
 *    Adegan Potret HANYA tercetus apabila wajah sebenar dikesan (menghapuskan pepijat kerusi -> Potret).
 * 2. Pengimbas QR & Kod Bar Langsung (ML Kit Barcode Scanning): Pautan, Wi-Fi, Telefon, E-mel, Kod Produk.
 * 3. Pengelasan Adegan Padanan Perkataan Penuh (Whole-Word): Dokumen, Makanan, Landskap, Cahaya Malap.
 * 4. Pengawal Kualiti & Cahaya Aktif: Kesan bingkai kabur/bergegar, cahaya terlalu silau, dan gelap.
 */
class AiSceneAnalyzer(
    private val minIntervalMs: Long = 550L,
    private val isAnalysisEnabled: () -> Boolean,
    private val isFrontCamera: () -> Boolean = { false },
    private val isQrScanEnabled: () -> Boolean = { true },
    private val isQualityGuardEnabled: () -> Boolean = { true },
    private val isObjectTrackingEnabled: () -> Boolean = { true },
    private val onResult: (AiLiveSceneResult) -> Unit
) : ImageAnalysis.Analyzer {

    private val isBusy = AtomicBoolean(false)
    private val isClosed = AtomicBoolean(false)

    @Volatile
    private var lastAnalyzedAtMs: Long = 0L

    private var candidateScene: AiSceneType = AiSceneType.UMUM
    private var candidateStreak: Int = 0
    private var stableScene: AiSceneType = AiSceneType.UMUM

    private var candidateAlert: AiQualityAlert = AiQualityAlert.NONE
    private var alertStreak: Int = 0
    private var stableAlert: AiQualityAlert = AiQualityAlert.NONE

    private var smileStreak: Int = 0
    private var lastFacingWasFront: Boolean? = null

    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val imageLabeler by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.62f)
                .build()
        )
    }

    private val faceDetector by lazy {
        val opts = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.12f)
            .build()
        FaceDetection.getClient(opts)
    }

    private val barcodeScanner by lazy {
        val opts = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(opts)
    }

    private val objectDetector by lazy {
        val opts = ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableClassification()
            .build()
        ObjectDetection.getClient(opts)
    }

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (isClosed.get() || !isAnalysisEnabled()) {
            imageProxy.close()
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastAnalyzedAtMs < minIntervalMs || !isBusy.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            isBusy.set(false)
            imageProxy.close()
            return
        }

        val frontNow = isFrontCamera()
        if (lastFacingWasFront != null && lastFacingWasFront != frontNow) {
            resetStabilizers()
        }
        lastFacingWasFront = frontNow

        lastAnalyzedAtMs = now
        val rotation = imageProxy.imageInfo.rotationDegrees
        val rotatedW = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
        val rotatedH = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height
        val metrics = computeFrameLightMetrics(imageProxy)

        val inputImage = try {
            InputImage.fromMediaImage(mediaImage, rotation)
        } catch (e: Exception) {
            AppErrorLogger.logWarn("AI_SCENE", "Gagal membina InputImage daripada bingkai kamera.", e)
            isBusy.set(false)
            imageProxy.close()
            return
        }

        val faceTask: Task<List<Face>> = faceDetector.process(inputImage)
        val labelTask: Task<List<ImageLabel>> = imageLabeler.process(inputImage)
        val textTask: Task<Text>? = if (!frontNow) textRecognizer.process(inputImage) else null
        val qrTask: Task<List<Barcode>>? = if (!frontNow && isQrScanEnabled()) {
            barcodeScanner.process(inputImage)
        } else {
            null
        }
        val objectTask: Task<List<DetectedObject>>? = if (!frontNow && isObjectTrackingEnabled()) {
            objectDetector.process(inputImage)
        } else {
            null
        }

        val allTasks = buildList<Task<*>> {
            add(faceTask)
            add(labelTask)
            if (textTask != null) add(textTask)
            if (qrTask != null) add(qrTask)
            if (objectTask != null) add(objectTask)
        }

        Tasks.whenAllComplete(allTasks)
            .addOnCompleteListener {
                try {
                    if (!isClosed.get() && isAnalysisEnabled()) {
                        val faces = if (faceTask.isSuccessful) faceTask.result.orEmpty() else emptyList()
                        val labels = if (labelTask.isSuccessful) labelTask.result.orEmpty() else emptyList()
                        val visionText = if (textTask != null && textTask.isSuccessful) textTask.result else null
                        val barcodes = if (qrTask != null && qrTask.isSuccessful) qrTask.result.orEmpty() else emptyList()
                        val objects = if (objectTask != null && objectTask.isSuccessful) objectTask.result.orEmpty() else emptyList()

                        val evaluated = evaluateFrame(
                            isFront = frontNow,
                            rotatedWidth = rotatedW.coerceAtLeast(1),
                            rotatedHeight = rotatedH.coerceAtLeast(1),
                            faces = faces,
                            labels = labels,
                            visionText = visionText,
                            barcodes = barcodes,
                            objects = objects,
                            metrics = metrics
                        )
                        onResult(evaluated)
                    }
                } catch (e: Exception) {
                    AppErrorLogger.logWarn("AI_SCENE", "Ralat menilai hasil AI Kamera.", e)
                } finally {
                    isBusy.set(false)
                    imageProxy.close()
                }
            }
    }

    fun close() {
        if (isClosed.compareAndSet(false, true)) {
            runCatching { textRecognizer.close() }
            runCatching { imageLabeler.close() }
            runCatching { faceDetector.close() }
            runCatching { barcodeScanner.close() }
            runCatching { objectDetector.close() }
        }
    }

    private fun resetStabilizers() {
        candidateScene = AiSceneType.UMUM
        candidateStreak = 0
        stableScene = AiSceneType.UMUM
        candidateAlert = AiQualityAlert.NONE
        alertStreak = 0
        stableAlert = AiQualityAlert.NONE
        smileStreak = 0
    }

    private fun evaluateFrame(
        isFront: Boolean,
        rotatedWidth: Int,
        rotatedHeight: Int,
        faces: List<Face>,
        labels: List<ImageLabel>,
        visionText: Text?,
        barcodes: List<Barcode>,
        objects: List<DetectedObject>,
        metrics: FrameLightMetrics
    ): AiLiveSceneResult {
        val faceInfo = extractFaceInfo(faces, rotatedWidth, rotatedHeight, isFront)
        val qrInfo = if (!isFront) extractPrimaryQr(barcodes) else null
        val primaryObject = if (!isFront && faceInfo.count == 0) {
            extractPrimaryObject(objects, rotatedWidth, rotatedHeight)
        } else {
            null
        }

        val lines = visionText?.textBlocks
            ?.flatMap { it.lines }
            ?.map { it.text.trim() }
            ?.filter { it.length >= 2 }
            .orEmpty()
        val totalChars = lines.sumOf { it.length }
        val snippet = lines.take(2).joinToString(" • ").take(72)
        val strongText = !isFront && (lines.size >= 2 || totalChars >= 14)

        val topLabel = labels.maxByOrNull { it.confidence }
        val rawTopLabelText = topLabel?.text.orEmpty()
        val labelClassification = if (!isFront) classifyFromLabelsWholeWord(labels) else null

        val lowLightThreshold = if (isFront) FRONT_LOW_LIGHT_LUMA_THRESHOLD else LOW_LIGHT_LUMA_THRESHOLD

        // Keutamaan adegan tepat:
        // 1. Wajah sebenar (Face Detection) -> POTRET (tiada lagi salah kesan perabot)
        // 2. Dokumen / Teks kuat pada kamera belakang -> DOKUMEN
        // 3. Cahaya malap -> MALAM
        // 4. Label perkataan penuh (Makanan, Landskap, Dokumen, Malam)
        val rawDetectedScene: Pair<AiSceneType, Float> = when {
            faceInfo.count > 0 && metrics.avgLuma < lowLightThreshold && isFront ->
                AiSceneType.MALAM to 0.90f
            faceInfo.count > 0 ->
                AiSceneType.POTRET to 0.95f
            strongText ->
                AiSceneType.DOKUMEN to 0.92f
            metrics.avgLuma < lowLightThreshold ->
                AiSceneType.MALAM to 0.86f
            labelClassification != null ->
                labelClassification
            else ->
                AiSceneType.UMUM to (topLabel?.confidence ?: 0f)
        }

        val immediate = faceInfo.count > 0 || strongText
        val stabilizedScene = stabilizeScene(rawDetectedScene.first, immediateOverride = immediate)

        val qualityAlert = if (isQualityGuardEnabled()) {
            val rawAlert = when {
                metrics.highlightClipRatio >= HIGHLIGHT_GLARE_THRESHOLD -> AiQualityAlert.SILAU
                metrics.avgLuma < VERY_DARK_LUMA_THRESHOLD -> AiQualityAlert.GELAP
                metrics.avgLuma >= 42 && metrics.sharpnessScore < BLUR_SHARPNESS_THRESHOLD -> AiQualityAlert.KABUR
                else -> AiQualityAlert.NONE
            }
            stabilizeAlert(rawAlert)
        } else {
            AiQualityAlert.NONE
        }

        return AiLiveSceneResult(
            scene = stabilizedScene,
            confidence = rawDetectedScene.second,
            hasStrongDocumentText = strongText,
            detectedLineCount = lines.size,
            previewTextSnippet = snippet,
            averageLuma = metrics.avgLuma,
            rawTopLabel = rawTopLabelText,
            faceCount = faceInfo.count,
            primaryFace = faceInfo.primary,
            anyEyesClosed = faceInfo.anyEyesClosed,
            smileTriggerReady = faceInfo.smileTriggerReady,
            primaryObject = primaryObject,
            detectedQr = qrInfo,
            qualityAlert = qualityAlert,
            sharpnessScore = metrics.sharpnessScore,
            highlightClipRatio = metrics.highlightClipRatio
        )
    }

    private data class FaceAnalysisSummary(
        val count: Int,
        val primary: DetectedFaceBox?,
        val anyEyesClosed: Boolean,
        val smileTriggerReady: Boolean
    )

    private fun extractFaceInfo(
        faces: List<Face>,
        imgW: Int,
        imgH: Int,
        mirrorX: Boolean
    ): FaceAnalysisSummary {
        if (faces.isEmpty()) {
            smileStreak = 0
            return FaceAnalysisSummary(0, null, false, false)
        }

        val sorted = faces.sortedByDescending { it.boundingBox.width() * it.boundingBox.height() }
        val main = sorted.first()
        val box = main.boundingBox

        val rawLeft = (box.left.toFloat() / imgW.toFloat()).coerceIn(0f, 1f)
        val rawRight = (box.right.toFloat() / imgW.toFloat()).coerceIn(0f, 1f)
        val top = (box.top.toFloat() / imgH.toFloat()).coerceIn(0f, 1f)
        val bottom = (box.bottom.toFloat() / imgH.toFloat()).coerceIn(0f, 1f)

        val left = if (mirrorX) (1f - rawRight).coerceIn(0f, 1f) else rawLeft
        val right = if (mirrorX) (1f - rawLeft).coerceIn(0f, 1f) else rawRight
        val centerX = ((left + right) / 2f).coerceIn(0.05f, 0.95f)
        val centerY = ((top + bottom) / 2f).coerceIn(0.05f, 0.95f)

        val mainSmiling = (main.smilingProbability ?: 0f) >= SMILE_PROBABILITY_THRESHOLD
        val anyClosed = sorted.any { face ->
            val lOpen = face.leftEyeOpenProbability
            val rOpen = face.rightEyeOpenProbability
            lOpen != null && rOpen != null && lOpen < EYE_CLOSED_THRESHOLD && rOpen < EYE_CLOSED_THRESHOLD
        }
        val mainEyesClosed = run {
            val lOpen = main.leftEyeOpenProbability
            val rOpen = main.rightEyeOpenProbability
            lOpen != null && rOpen != null && lOpen < EYE_CLOSED_THRESHOLD && rOpen < EYE_CLOSED_THRESHOLD
        }

        if (mainSmiling && !mainEyesClosed) {
            smileStreak++
        } else {
            smileStreak = 0
        }

        return FaceAnalysisSummary(
            count = faces.size,
            primary = DetectedFaceBox(
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                centerX = centerX,
                centerY = centerY,
                isSmiling = mainSmiling,
                eyesClosed = mainEyesClosed
            ),
            anyEyesClosed = anyClosed,
            smileTriggerReady = smileStreak >= 2
        )
    }

    private fun extractPrimaryObject(
        objects: List<DetectedObject>,
        imgW: Int,
        imgH: Int
    ): DetectedObjectBox? {
        if (objects.isEmpty()) return null
        val imgArea = (imgW.toFloat() * imgH.toFloat()).coerceAtLeast(1f)
        val candidate = objects
            .filter { obj ->
                val areaRatio = (obj.boundingBox.width().toFloat() * obj.boundingBox.height().toFloat()) / imgArea
                areaRatio in 0.04f..0.72f
            }
            .maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
            ?: return null

        val box = candidate.boundingBox
        val left = (box.left.toFloat() / imgW.toFloat()).coerceIn(0f, 1f)
        val top = (box.top.toFloat() / imgH.toFloat()).coerceIn(0f, 1f)
        val right = (box.right.toFloat() / imgW.toFloat()).coerceIn(0f, 1f)
        val bottom = (box.bottom.toFloat() / imgH.toFloat()).coerceIn(0f, 1f)

        val rawLabel = candidate.labels.maxByOrNull { it.confidence }?.text.orEmpty()
        val bmLabel = when (rawLabel.lowercase()) {
            "fashion good" -> "Barangan"
            "food" -> "Makanan"
            "home good" -> "Objek"
            "place" -> "Lokasi"
            "plant" -> "Tumbuhan"
            else -> if (rawLabel.isBlank()) "Objek" else rawLabel
        }

        return DetectedObjectBox(
            trackingId = candidate.trackingId,
            label = bmLabel,
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            centerX = ((left + right) / 2f).coerceIn(0.05f, 0.95f),
            centerY = ((top + bottom) / 2f).coerceIn(0.05f, 0.95f)
        )
    }

    private fun extractPrimaryQr(barcodes: List<Barcode>): DetectedQrInfo? {
        val code = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() || !it.displayValue.isNullOrBlank() }
            ?: return null
        val raw = code.rawValue?.trim().orEmpty().ifBlank { code.displayValue?.trim().orEmpty() }
        if (raw.isBlank()) return null

        return when (code.valueType) {
            Barcode.TYPE_URL -> {
                val url = code.url?.url?.trim().orEmpty().ifBlank { raw }
                DetectedQrInfo(
                    rawValue = raw,
                    displayTitle = "QR Pautan",
                    subtitle = url.take(64),
                    actionUri = url,
                    copyText = url
                )
            }
            Barcode.TYPE_WIFI -> {
                val ssid = code.wifi?.ssid?.trim().orEmpty().ifBlank { "Wi-Fi" }
                val pwd = code.wifi?.password?.trim().orEmpty()
                DetectedQrInfo(
                    rawValue = raw,
                    displayTitle = "QR Wi-Fi • $ssid",
                    subtitle = if (pwd.isNotEmpty()) "Kata laluan sedia disalin" else "Rangkaian terbuka",
                    actionUri = null,
                    copyText = if (pwd.isNotEmpty()) pwd else ssid,
                    isWifi = true
                )
            }
            Barcode.TYPE_PHONE -> {
                val num = code.phone?.number?.trim().orEmpty().ifBlank { raw }
                DetectedQrInfo(
                    rawValue = raw,
                    displayTitle = "QR Telefon",
                    subtitle = num,
                    actionUri = "tel:$num",
                    copyText = num
                )
            }
            Barcode.TYPE_EMAIL -> {
                val addr = code.email?.address?.trim().orEmpty().ifBlank { raw }
                DetectedQrInfo(
                    rawValue = raw,
                    displayTitle = "QR E-mel",
                    subtitle = addr,
                    actionUri = "mailto:$addr",
                    copyText = addr
                )
            }
            Barcode.TYPE_PRODUCT, Barcode.TYPE_ISBN -> {
                DetectedQrInfo(
                    rawValue = raw,
                    displayTitle = "Kod Bar Produk",
                    subtitle = raw.take(48),
                    actionUri = null,
                    copyText = raw
                )
            }
            else -> {
                val looksLikeUrl = raw.startsWith("http://", ignoreCase = true) ||
                    raw.startsWith("https://", ignoreCase = true)
                DetectedQrInfo(
                    rawValue = raw,
                    displayTitle = if (looksLikeUrl) "QR Pautan" else "Kod QR / Teks",
                    subtitle = raw.take(64),
                    actionUri = if (looksLikeUrl) raw else null,
                    copyText = raw
                )
            }
        }
    }

    private fun stabilizeScene(
        detected: AiSceneType,
        immediateOverride: Boolean
    ): AiSceneType {
        if (immediateOverride && (detected == AiSceneType.DOKUMEN || detected == AiSceneType.POTRET)) {
            candidateScene = detected
            candidateStreak = 2
            stableScene = detected
            return stableScene
        }

        if (detected == candidateScene) {
            candidateStreak++
        } else {
            candidateScene = detected
            candidateStreak = 1
        }

        if (candidateStreak >= 2) {
            stableScene = candidateScene
        }
        return stableScene
    }

    private fun stabilizeAlert(detected: AiQualityAlert): AiQualityAlert {
        if (detected == AiQualityAlert.NONE) {
            candidateAlert = AiQualityAlert.NONE
            alertStreak = 0
            stableAlert = AiQualityAlert.NONE
            return AiQualityAlert.NONE
        }
        if (detected == candidateAlert) {
            alertStreak++
        } else {
            candidateAlert = detected
            alertStreak = 1
        }
        if (alertStreak >= 2) {
            stableAlert = candidateAlert
        }
        return stableAlert
    }

    /**
     * Padanan perkataan penuh (whole-word) bagi mengelakkan pepijat padanan separa seperti
     * "chair" -> "hair", "textile" -> "text", "seat" -> "sea", atau "surface" -> "face".
     * Adegan Potret TIDAK lagi diteka di sini kerana diuruskan sepenuhnya oleh ML Kit Face Detection.
     */
    private fun classifyFromLabelsWholeWord(labels: List<ImageLabel>): Pair<AiSceneType, Float>? {
        for (label in labels.sortedByDescending { it.confidence }) {
            val phrase = label.text.lowercase().trim()
            val words = phrase.split(NON_ALPHA_REGEX).filter { it.isNotEmpty() }.toSet()
            val conf = label.confidence

            when {
                phrase in DOCUMENT_EXACT_PHRASES || words.any { it in DOCUMENT_EXACT_WORDS } ->
                    return AiSceneType.DOKUMEN to conf
                phrase in FOOD_EXACT_PHRASES || words.any { it in FOOD_EXACT_WORDS } ->
                    return AiSceneType.MAKANAN to conf
                phrase in LANDSCAPE_EXACT_PHRASES || words.any { it in LANDSCAPE_EXACT_WORDS } ->
                    return AiSceneType.LANDSKAP to conf
                words.any { it in NIGHT_EXACT_WORDS } ->
                    return AiSceneType.MALAM to conf
            }
        }
        return null
    }

    /**
     * Mengira kecerahan purata (luma), nisbah silau (highlight clipping), dan skor ketajaman
     * (gradien tepi tengah bingkai) secara pantas tanpa peruntukan tatasusunan besar.
     */
    private fun computeFrameLightMetrics(imageProxy: ImageProxy): FrameLightMetrics {
        return runCatching {
            val plane = imageProxy.planes.firstOrNull() ?: return FrameLightMetrics()
            val buffer = plane.buffer.duplicate()
            val limit = buffer.limit()
            val width = imageProxy.width
            val height = imageProxy.height
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride.coerceAtLeast(1)

            if (width < 16 || height < 16 || limit <= 0) return FrameLightMetrics()

            val stepX = (width / 32).coerceAtLeast(4)
            val stepY = (height / 24).coerceAtLeast(4)

            val startX = (width * 0.15f).toInt().coerceAtLeast(stepX)
            val endX = (width * 0.85f).toInt().coerceAtMost(width - stepX - 1)
            val startY = (height * 0.15f).toInt().coerceAtLeast(stepY)
            val endY = (height * 0.85f).toInt().coerceAtMost(height - stepY - 1)

            var lumaSum = 0L
            var glareCount = 0L
            var gradSum = 0L
            var samples = 0L

            var y = startY
            while (y < endY) {
                val rowBase = y * rowStride
                val prevRowBase = (y - 2).coerceAtLeast(0) * rowStride
                val nextRowBase = (y + 2).coerceAtMost(height - 1) * rowStride

                var x = startX
                while (x < endX) {
                    val idx = rowBase + x * pixelStride
                    val leftIdx = rowBase + (x - 2).coerceAtLeast(0) * pixelStride
                    val rightIdx = rowBase + (x + 2).coerceAtMost(width - 1) * pixelStride
                    val upIdx = prevRowBase + x * pixelStride
                    val downIdx = nextRowBase + x * pixelStride

                    if (idx in 0 until limit &&
                        leftIdx in 0 until limit &&
                        rightIdx in 0 until limit &&
                        upIdx in 0 until limit &&
                        downIdx in 0 until limit
                    ) {
                        val c = buffer.get(idx).toInt() and 0xFF
                        val l = buffer.get(leftIdx).toInt() and 0xFF
                        val r = buffer.get(rightIdx).toInt() and 0xFF
                        val u = buffer.get(upIdx).toInt() and 0xFF
                        val d = buffer.get(downIdx).toInt() and 0xFF

                        lumaSum += c
                        if (c >= 246) glareCount++

                        val gx = abs(r - l)
                        val gy = abs(d - u)
                        gradSum += (gx + gy)
                        samples++
                    }
                    x += stepX
                }
                y += stepY
            }

            if (samples == 0L) {
                FrameLightMetrics()
            } else {
                val avgLuma = (lumaSum / samples).toInt().coerceIn(0, 255)
                val sharpness = (gradSum / samples).toInt().coerceIn(0, 255)
                val glareRatio = glareCount.toFloat() / samples.toFloat()
                FrameLightMetrics(
                    avgLuma = avgLuma,
                    sharpnessScore = sharpness,
                    highlightClipRatio = glareRatio
                )
            }
        }.getOrDefault(FrameLightMetrics())
    }

    companion object {
        private val NON_ALPHA_REGEX = Regex("[^a-z]+")

        private const val LOW_LIGHT_LUMA_THRESHOLD = 46
        private const val FRONT_LOW_LIGHT_LUMA_THRESHOLD = 54
        private const val VERY_DARK_LUMA_THRESHOLD = 36
        private const val HIGHLIGHT_GLARE_THRESHOLD = 0.28f
        private const val BLUR_SHARPNESS_THRESHOLD = 11
        private const val SMILE_PROBABILITY_THRESHOLD = 0.78f
        private const val EYE_CLOSED_THRESHOLD = 0.25f

        private val DOCUMENT_EXACT_WORDS = setOf(
            "paper", "document", "receipt", "book", "newspaper", "letter",
            "notebook", "handwriting", "invoice", "poster", "flyer", "magazine", "page"
        )
        private val DOCUMENT_EXACT_PHRASES = setOf(
            "paper product", "printed matter", "handwritten text"
        )

        private val FOOD_EXACT_WORDS = setOf(
            "food", "dish", "meal", "cuisine", "fruit", "vegetable", "dessert",
            "drink", "coffee", "cake", "noodle", "rice", "bread", "snack",
            "pasta", "pizza", "burger", "soup", "salad", "beverage", "tea"
        )
        private val FOOD_EXACT_PHRASES = setOf(
            "fast food", "baked goods", "junk food", "comfort food", "street food"
        )

        private val LANDSCAPE_EXACT_WORDS = setOf(
            "sky", "cloud", "mountain", "tree", "plant", "flower", "forest",
            "beach", "ocean", "sea", "lake", "river", "nature", "landscape",
            "sunset", "sunrise", "garden", "waterfall", "hill", "valley", "meadow"
        )
        private val LANDSCAPE_EXACT_PHRASES = setOf(
            "natural landscape", "body of water"
        )

        private val NIGHT_EXACT_WORDS = setOf(
            "night", "nighttime", "neon", "fireworks", "moon", "starry"
        )
    }
}
