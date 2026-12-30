package com.muzrc.docscannermy.engine

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabel
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.muzrc.docscannermy.data.AiSceneType
import com.muzrc.docscannermy.data.AppErrorLogger
import java.util.concurrent.atomic.AtomicBoolean

data class AiLiveSceneResult(
    val scene: AiSceneType = AiSceneType.UMUM,
    val confidence: Float = 0f,
    val hasStrongDocumentText: Boolean = false,
    val detectedLineCount: Int = 0,
    val previewTextSnippet: String = "",
    val averageLuma: Int = 128,
    val rawTopLabel: String = ""
)

/**
 * Penganalisis AI Langsung untuk CameraX ImageAnalysis (100% luar talian):
 * - Kamera Belakang: auto-kesan teks/dokumen, Makanan, Landskap, Potret & Cahaya Malap
 * - Kamera Depan (Swafoto): langkau OCR teks (jimat bateri & elak pop-up palsu), fokus pada Potret & Cahaya Malap
 * - Dihadkan setiap ~700 ms dengan penstabilan bingkai supaya telefon tidak panas atau boros bateri
 */
class AiSceneAnalyzer(
    private val minIntervalMs: Long = 700L,
    private val isAnalysisEnabled: () -> Boolean,
    private val isFrontCamera: () -> Boolean = { false },
    private val onResult: (AiLiveSceneResult) -> Unit
) : ImageAnalysis.Analyzer {

    private val isBusy = AtomicBoolean(false)
    private val isClosed = AtomicBoolean(false)

    @Volatile
    private var lastAnalyzedAtMs: Long = 0L

    private var candidateScene: AiSceneType = AiSceneType.UMUM
    private var candidateStreak: Int = 0
    private var stableScene: AiSceneType = AiSceneType.UMUM
    private var lastFacingWasFront: Boolean? = null

    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val imageLabeler by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.55f)
                .build()
        )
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
            candidateScene = AiSceneType.UMUM
            candidateStreak = 0
            stableScene = AiSceneType.UMUM
        }
        lastFacingWasFront = frontNow

        lastAnalyzedAtMs = now
        val avgLuma = estimateAverageLuma(imageProxy)
        val inputImage = try {
            InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        } catch (e: Exception) {
            AppErrorLogger.logWarn("AI_SCENE", "Gagal membina InputImage daripada bingkai kamera.", e)
            isBusy.set(false)
            imageProxy.close()
            return
        }

        if (frontNow) {
            imageLabeler.process(inputImage)
                .addOnCompleteListener { labelTask ->
                    try {
                        if (!isClosed.get() && isAnalysisEnabled()) {
                            val labels: List<ImageLabel> = if (labelTask.isSuccessful) {
                                labelTask.result.orEmpty()
                            } else {
                                emptyList()
                            }
                            val evaluated = evaluateFrontFrame(
                                labels = labels,
                                avgLuma = avgLuma
                            )
                            onResult(evaluated)
                        }
                    } catch (e: Exception) {
                        AppErrorLogger.logWarn("AI_SCENE", "Ralat menilai hasil AI Scene kamera depan.", e)
                    } finally {
                        isBusy.set(false)
                        imageProxy.close()
                    }
                }
            return
        }

        val textTask = textRecognizer.process(inputImage)
        val labelTask = imageLabeler.process(inputImage)

        Tasks.whenAllComplete(textTask, labelTask)
            .addOnCompleteListener {
                try {
                    if (!isClosed.get() && isAnalysisEnabled()) {
                        val visionText: Text? = if (textTask.isSuccessful) textTask.result else null
                        val labels: List<ImageLabel> = if (labelTask.isSuccessful) {
                            labelTask.result.orEmpty()
                        } else {
                            emptyList()
                        }
                        val evaluated = evaluateRearFrame(
                            visionText = visionText,
                            labels = labels,
                            avgLuma = avgLuma
                        )
                        onResult(evaluated)
                    }
                } catch (e: Exception) {
                    AppErrorLogger.logWarn("AI_SCENE", "Ralat menilai hasil AI Scene.", e)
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
        }
    }

    private fun evaluateFrontFrame(
        labels: List<ImageLabel>,
        avgLuma: Int
    ): AiLiveSceneResult {
        val topLabel = labels.maxByOrNull { it.confidence }
        val rawTopLabelText = topLabel?.text.orEmpty()

        val portraitHit = labels
            .sortedByDescending { it.confidence }
            .firstOrNull { label ->
                val lower = label.text.lowercase()
                PORTRAIT_KEYWORDS.any { lower.contains(it) }
            }

        val rawDetectedScene: Pair<AiSceneType, Float> = when {
            avgLuma < FRONT_LOW_LIGHT_LUMA_THRESHOLD -> AiSceneType.MALAM to 0.88f
            portraitHit != null -> AiSceneType.POTRET to portraitHit.confidence
            else -> AiSceneType.UMUM to (topLabel?.confidence ?: 0f)
        }

        val stabilized = stabilizeScene(
            detected = rawDetectedScene.first,
            immediateOverride = false
        )

        return AiLiveSceneResult(
            scene = stabilized,
            confidence = rawDetectedScene.second,
            hasStrongDocumentText = false,
            detectedLineCount = 0,
            previewTextSnippet = "",
            averageLuma = avgLuma,
            rawTopLabel = rawTopLabelText
        )
    }

    private fun evaluateRearFrame(
        visionText: Text?,
        labels: List<ImageLabel>,
        avgLuma: Int
    ): AiLiveSceneResult {
        val lines = visionText?.textBlocks
            ?.flatMap { it.lines }
            ?.map { it.text.trim() }
            ?.filter { it.length >= 2 }
            .orEmpty()

        val totalChars = lines.sumOf { it.length }
        val snippet = lines.take(2).joinToString(" • ").take(72)
        val strongText = lines.size >= 2 || totalChars >= 14

        val topLabel = labels.maxByOrNull { it.confidence }
        val rawTopLabelText = topLabel?.text.orEmpty()
        val labelClassification = classifyFromLabels(labels)

        val rawDetectedScene: Pair<AiSceneType, Float> = when {
            strongText -> AiSceneType.DOKUMEN to 0.92f
            avgLuma < LOW_LIGHT_LUMA_THRESHOLD -> AiSceneType.MALAM to 0.85f
            labelClassification != null -> labelClassification
            else -> AiSceneType.UMUM to (topLabel?.confidence ?: 0f)
        }

        val stabilized = stabilizeScene(
            detected = rawDetectedScene.first,
            immediateOverride = strongText
        )

        return AiLiveSceneResult(
            scene = stabilized,
            confidence = rawDetectedScene.second,
            hasStrongDocumentText = strongText,
            detectedLineCount = lines.size,
            previewTextSnippet = snippet,
            averageLuma = avgLuma,
            rawTopLabel = rawTopLabelText
        )
    }

    private fun stabilizeScene(
        detected: AiSceneType,
        immediateOverride: Boolean
    ): AiSceneType {
        if (immediateOverride && detected == AiSceneType.DOKUMEN) {
            candidateScene = AiSceneType.DOKUMEN
            candidateStreak = 2
            stableScene = AiSceneType.DOKUMEN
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

    private fun classifyFromLabels(labels: List<ImageLabel>): Pair<AiSceneType, Float>? {
        for (label in labels.sortedByDescending { it.confidence }) {
            val text = label.text.lowercase()
            val conf = label.confidence
            when {
                DOCUMENT_KEYWORDS.any { text.contains(it) } -> return AiSceneType.DOKUMEN to conf
                FOOD_KEYWORDS.any { text.contains(it) } -> return AiSceneType.MAKANAN to conf
                LANDSCAPE_KEYWORDS.any { text.contains(it) } -> return AiSceneType.LANDSKAP to conf
                PORTRAIT_KEYWORDS.any { text.contains(it) } -> return AiSceneType.POTRET to conf
                NIGHT_KEYWORDS.any { text.contains(it) } -> return AiSceneType.MALAM to conf
            }
        }
        return null
    }

    private fun estimateAverageLuma(imageProxy: ImageProxy): Int {
        return runCatching {
            val plane = imageProxy.planes.firstOrNull() ?: return 128
            val buffer = plane.buffer.duplicate()
            buffer.rewind()
            val remaining = buffer.remaining()
            if (remaining <= 0) return 128

            val step = (remaining / 1024).coerceAtLeast(16)
            var sum = 0L
            var count = 0L
            var idx = 0
            while (idx < remaining) {
                sum += (buffer.get(idx).toInt() and 0xFF)
                count++
                idx += step
            }
            if (count == 0L) 128 else (sum / count).toInt().coerceIn(0, 255)
        }.getOrDefault(128)
    }

    companion object {
        private const val LOW_LIGHT_LUMA_THRESHOLD = 46
        private const val FRONT_LOW_LIGHT_LUMA_THRESHOLD = 54

        private val DOCUMENT_KEYWORDS = listOf(
            "paper", "document", "receipt", "book", "newspaper", "letter", "poster", "text", "handwriting", "notebook"
        )
        private val FOOD_KEYWORDS = listOf(
            "food", "dish", "meal", "cuisine", "fruit", "vegetable", "dessert", "drink", "coffee", "cake", "noodle", "rice", "bread"
        )
        private val LANDSCAPE_KEYWORDS = listOf(
            "sky", "cloud", "mountain", "tree", "plant", "flower", "forest", "beach", "sea", "river", "nature", "landscape", "sunset", "garden"
        )
        private val PORTRAIT_KEYWORDS = listOf(
            "person", "face", "selfie", "smile", "portrait", "eyelash", "hair", "beard", "human"
        )
        private val NIGHT_KEYWORDS = listOf(
            "night", "dark", "neon", "fireworks", "moon"
        )
    }
}
