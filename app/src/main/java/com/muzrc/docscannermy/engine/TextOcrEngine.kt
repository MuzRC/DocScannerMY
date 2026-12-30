package com.muzrc.docscannermy.engine

import android.graphics.Bitmap
import android.util.Base64
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.muzrc.docscannermy.data.AppErrorLogger
import com.muzrc.docscannermy.data.ImageFilterMode
import com.muzrc.docscannermy.data.AiTextAction
import com.muzrc.docscannermy.data.OcrEngineMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max
import kotlin.math.roundToInt

enum class OcrSource(val badgeLabel: String) {
    ML_KIT_OFFLINE("Luar Talian (ML Kit)"),
    AI_GEMINI_BYOK("AI Gemini (BYOK)")
}

data class OcrResultData(
    val text: String,
    val blockCount: Int,
    val lineCount: Int,
    val source: OcrSource,
    val engineLabel: String,
    val elapsedMs: Long
)

sealed interface OcrOutcome {
    data class Success(val data: OcrResultData) : OcrOutcome
    data class Empty(val engineLabel: String, val hint: String) : OcrOutcome
    data class Failure(val userMessage: String) : OcrOutcome
}

sealed interface ByokKeyTestResult {
    data class Ok(val modelUsed: String) : ByokKeyTestResult
    data class Error(val message: String) : ByokKeyTestResult
}

sealed interface AiActionOutcome {
    data class Success(
        val action: AiTextAction,
        val resultText: String,
        val modelUsed: String,
        val elapsedMs: Long
    ) : AiActionOutcome

    data class Failure(val userMessage: String) : AiActionOutcome
}

/**
 * Enjin OCR Hibrid DocScannerMY:
 * 1. ML Kit Text Recognition luar talian dengan laluan naik taraf kontras automatik (sensitif untuk teks kecil/pudar)
 * 2. AI Gemini BYOK (Bring Your Own Key) secara langsung melalui HttpURLConnection (0 KB SDK tambahan,
 *    tiada hardcode kunci, header x-goog-api-key) untuk tulisan tangan, jadual, atau cetakan halus.
 */
object TextOcrEngine {

    private val MODEL_CHAIN = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.1-flash-lite",
        "gemini-3.8-flash",
        "gemini-2.5-flash"
    )

    private const val BASE_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models"

    suspend fun recognizeAuto(
        sourceBitmap: Bitmap,
        mode: OcrEngineMode,
        apiKey: String
    ): OcrOutcome {
        val hasKey = apiKey.trim().length >= 16
        return when (mode) {
            OcrEngineMode.OFFLINE_MLKIT -> {
                recognizeOfflineMlKit(sourceBitmap = sourceBitmap, enhanceForSmallText = true)
            }
            OcrEngineMode.AI_BYOK_UTAMA -> {
                if (!hasKey) {
                    val offlineFallback = recognizeOfflineMlKit(sourceBitmap, enhanceForSmallText = true)
                    if (offlineFallback is OcrOutcome.Success) {
                        offlineFallback
                    } else {
                        OcrOutcome.Failure(
                            "Kunci API BYOK belum dimasukkan dalam Tetapan dan bacaan luar talian tidak menemui teks."
                        )
                    }
                } else {
                    val aiResult = recognizeWithGeminiByok(sourceBitmap, apiKey)
                    if (aiResult is OcrOutcome.Success) {
                        aiResult
                    } else {
                        val offline = recognizeOfflineMlKit(sourceBitmap, enhanceForSmallText = true)
                        if (offline is OcrOutcome.Success) offline else aiResult
                    }
                }
            }
            OcrEngineMode.HIBRID_BYOK -> {
                val offline = recognizeOfflineMlKit(sourceBitmap, enhanceForSmallText = true)
                if (offline is OcrOutcome.Success) {
                    offline
                } else if (hasKey) {
                    val aiUpgrade = recognizeWithGeminiByok(sourceBitmap, apiKey)
                    if (aiUpgrade is OcrOutcome.Success) aiUpgrade else offline
                } else {
                    offline
                }
            }
        }
    }

    suspend fun recognizeOfflineMlKit(
        sourceBitmap: Bitmap,
        enhanceForSmallText: Boolean = true
    ): OcrOutcome = withContext(Dispatchers.Default) {
        val startMs = System.currentTimeMillis()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val firstPass = recognizer.process(InputImage.fromBitmap(sourceBitmap, 0)).await()
            val firstFormatted = formatMlKitText(firstPass)

            var bestText = firstFormatted.first
            var bestBlocks = firstFormatted.second
            var bestLines = firstFormatted.third
            var usedEnhanced = false

            if (enhanceForSmallText && bestText.length < 12) {
                val enhancedBmp = ImageCompressor.applyDocumentFilter(sourceBitmap, ImageFilterMode.JELAS)
                try {
                    val secondPass = recognizer.process(InputImage.fromBitmap(enhancedBmp, 0)).await()
                    val secondFormatted = formatMlKitText(secondPass)
                    if (secondFormatted.first.length > bestText.length) {
                        bestText = secondFormatted.first
                        bestBlocks = secondFormatted.second
                        bestLines = secondFormatted.third
                        usedEnhanced = true
                    }
                } finally {
                    enhancedBmp.recycle()
                }
            }

            val elapsed = System.currentTimeMillis() - startMs
            val label = if (usedEnhanced) "ML Kit Offline (Tajam)" else "ML Kit Offline"

            if (bestText.isBlank()) {
                OcrOutcome.Empty(
                    engineLabel = label,
                    hint = "Tiada teks jelas dikesan. Cuba pencahayaan lebih terang, tukar penapis Teks Tajam, atau guna AI BYOK."
                )
            } else {
                OcrOutcome.Success(
                    OcrResultData(
                        text = bestText,
                        blockCount = bestBlocks,
                        lineCount = bestLines,
                        source = OcrSource.ML_KIT_OFFLINE,
                        engineLabel = label,
                        elapsedMs = elapsed
                    )
                )
            }
        } catch (e: Exception) {
            AppErrorLogger.logError("OCR_MLKIT", "Gagal menjalankan ML Kit Text Recognition.", e)
            OcrOutcome.Failure("Ralat pengimbas teks luar talian: ${e.localizedMessage ?: "Sila cuba lagi."}")
        } finally {
            runCatching { recognizer.close() }
        }
    }

    suspend fun recognizeWithGeminiByok(
        sourceBitmap: Bitmap,
        apiKey: String
    ): OcrOutcome = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.length < 16) {
            return@withContext OcrOutcome.Failure(
                "Kunci API Google AI Studio (BYOK) belum ditetapkan. Masukkan kunci anda dalam Tetapan."
            )
        }

        val startMs = System.currentTimeMillis()
        val base64Jpeg = encodeBitmapForOcrAi(sourceBitmap)
        val prompt = """
            Anda ialah enjin OCR dokumen berketepatan tinggi untuk pengguna Malaysia (Bahasa Melayu & Inggeris).
            Tugas anda:
            1. Ekstrak SEMUA teks yang kelihatan dalam gambar ini dengan tepat (termasuk cetakan halus, resit, nombor siri, jadual, dan tulisan tangan).
            2. Kekalkan susunan perenggan dan baris asal seboleh mungkin.
            3. JANGAN tambah ulasan, pengenalan, penutup, atau tanda markdown.
            4. Jika tiada sebarang teks dalam gambar, pulangkan teks kosong sahaja.
        """.trimIndent()

        val payload = buildGenerateContentPayload(prompt, base64Jpeg)
        var lastErrorMsg = "Gagal menghubungi Google AI Studio."

        for (model in MODEL_CHAIN) {
            when (val httpResult = callGeminiEndpoint(model, cleanKey, payload)) {
                is HttpCallResult.Ok -> {
                    val extracted = parsePlainTextResponse(httpResult.body)
                    val elapsed = System.currentTimeMillis() - startMs
                    if (extracted != null) {
                        if (extracted.isBlank()) {
                            return@withContext OcrOutcome.Empty(
                                engineLabel = "AI BYOK ($model)",
                                hint = "AI tidak menemui teks yang boleh dibaca pada gambar ini."
                            )
                        }
                        val lines = extracted.lines().filter { it.isNotBlank() }
                        val blocks = extracted.split(Regex("\\n\\s*\\n")).filter { it.isNotBlank() }
                        return@withContext OcrOutcome.Success(
                            OcrResultData(
                                text = extracted,
                                blockCount = blocks.size.coerceAtLeast(1),
                                lineCount = lines.size.coerceAtLeast(1),
                                source = OcrSource.AI_GEMINI_BYOK,
                                engineLabel = "AI BYOK ($model)",
                                elapsedMs = elapsed
                            )
                        )
                    } else {
                        lastErrorMsg = "Respons AI tidak dapat dibaca ($model)."
                        AppErrorLogger.logWarn("OCR_AI", "Respons kosong/tidak sah daripada $model.")
                    }
                }
                is HttpCallResult.HttpError -> {
                    val friendly = mapHttpError(httpResult.code, httpResult.errorBody, model)
                    lastErrorMsg = friendly
                    AppErrorLogger.logWarn(
                        "OCR_AI",
                        "Model $model gagal (HTTP ${httpResult.code}): ${httpResult.errorBody.take(220)}"
                    )
                    if (httpResult.code in listOf(401, 403) ||
                        httpResult.errorBody.contains("API_KEY_INVALID", ignoreCase = true)
                    ) {
                        return@withContext OcrOutcome.Failure(friendly)
                    }
                }
                is HttpCallResult.NetworkError -> {
                    lastErrorMsg = "Tiada sambungan internet atau masa tamat semasa menghubungi AI BYOK."
                    AppErrorLogger.logError("OCR_AI", "Ralat rangkaian pada $model.", httpResult.throwable)
                    return@withContext OcrOutcome.Failure(lastErrorMsg)
                }
            }
        }

        OcrOutcome.Failure(lastErrorMsg)
    }

    suspend fun testByokApiKey(apiKey: String): ByokKeyTestResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.length < 16) {
            return@withContext ByokKeyTestResult.Error("Kunci API terlalu pendek atau kosong.")
        }

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", "Reply with OK only."))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.0)
                    put("maxOutputTokens", 8)
                }
            )
        }.toString()

        var lastError = "Gagal menguji kunci API."
        for (model in MODEL_CHAIN) {
            when (val res = callGeminiEndpoint(model, cleanKey, payload)) {
                is HttpCallResult.Ok -> return@withContext ByokKeyTestResult.Ok(model)
                is HttpCallResult.HttpError -> {
                    lastError = mapHttpError(res.code, res.errorBody, model)
                    if (res.code in listOf(401, 403) ||
                        res.errorBody.contains("API_KEY_INVALID", ignoreCase = true)
                    ) {
                        return@withContext ByokKeyTestResult.Error(lastError)
                    }
                }
                is HttpCallResult.NetworkError -> {
                    return@withContext ByokKeyTestResult.Error(
                        "Tiada sambungan internet. Semak rangkaian dan cuba lagi."
                    )
                }
            }
        }
        ByokKeyTestResult.Error(lastError)
    }

    /**
     * Tindakan AI Pintar BYOK untuk teks hasil imbasan / gambar dokumen:
     * - Terjemah BM / EN, Ringkaskan Isi Penting, atau Susun Resit / Jadual
     * - Menggunakan kunci API Google AI Studio milik pengguna sendiri (BYOK)
     */
    suspend fun runSmartTextAction(
        inputText: String,
        action: AiTextAction,
        apiKey: String,
        optionalImage: Bitmap? = null
    ): AiActionOutcome = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.length < 16) {
            return@withContext AiActionOutcome.Failure(
                "Kunci API Google AI Studio (BYOK) belum ditetapkan. Masukkan kunci anda dalam Tetapan dahulu."
            )
        }

        val cleanText = inputText.trim()
        if (cleanText.isBlank() && optionalImage == null) {
            return@withContext AiActionOutcome.Failure(
                "Tiada teks atau gambar untuk diproses oleh AI."
            )
        }

        val startMs = System.currentTimeMillis()
        val instruction = when (action) {
            AiTextAction.TERJEMAH_BM -> """
                Terjemahkan teks dokumen berikut ke dalam Bahasa Melayu Malaysia yang semula jadi, tepat, dan kemas.
                Kekalkan nombor, tarikh, nama khas, dan susunan baris asal. Jangan tambah pengenalan atau ulasan.
            """.trimIndent()

            AiTextAction.TERJEMAH_EN -> """
                Translate the following document text into clear, natural English.
                Preserve numbers, dates, proper nouns, and the original layout. Do not add introductions or commentary.
            """.trimIndent()

            AiTextAction.RINGKAS -> """
                Ringkaskan teks dokumen berikut kepada isi penting sahaja dalam Bahasa Melayu menggunakan bullet point (- ).
                Pastikan tarikh, amaun, nama penting, atau tindakan utama tidak tertinggal. Terus beri senarai tanpa ayat pengenalan.
            """.trimIndent()

            AiTextAction.SUSUN_RESIT -> """
                Susun maklumat resit, invois, atau jadual daripada teks/gambar berikut dalam format kemas Bahasa Melayu:
                - Kedai / Pihak:
                - Tarikh & Masa:
                - No. Rujukan / Resit:
                - Senarai Item & Harga:
                - Jumlah Keseluruhan:
                Jika sesuatu medan tiada, abaikan baris tersebut. Jangan tambah ulasan tambahan.
            """.trimIndent()
        }

        val fullPrompt = if (cleanText.isNotBlank()) {
            "$instruction\n\nTeks dokumen:\n$cleanText"
        } else {
            "$instruction\n\nRujuk gambar dokumen yang dilampirkan."
        }

        val payload = if (optionalImage != null && (cleanText.isBlank() || action == AiTextAction.SUSUN_RESIT)) {
            buildGenerateContentPayload(fullPrompt, encodeBitmapForOcrAi(optionalImage))
        } else {
            buildTextOnlyPayload(fullPrompt)
        }

        var lastErrorMsg = "Gagal menghubungi Google AI Studio."
        for (model in MODEL_CHAIN) {
            when (val httpResult = callGeminiEndpoint(model, cleanKey, payload)) {
                is HttpCallResult.Ok -> {
                    val resultText = parsePlainTextResponse(httpResult.body)
                    val elapsed = System.currentTimeMillis() - startMs
                    if (!resultText.isNullOrBlank()) {
                        return@withContext AiActionOutcome.Success(
                            action = action,
                            resultText = resultText,
                            modelUsed = model,
                            elapsedMs = elapsed
                        )
                    } else {
                        lastErrorMsg = "AI tidak memulangkan hasil yang sah ($model)."
                        AppErrorLogger.logWarn("AI_ACTION", "Respons kosong daripada $model untuk ${action.name}.")
                    }
                }
                is HttpCallResult.HttpError -> {
                    val friendly = mapHttpError(httpResult.code, httpResult.errorBody, model)
                    lastErrorMsg = friendly
                    AppErrorLogger.logWarn(
                        "AI_ACTION",
                        "Model $model gagal untuk ${action.name} (HTTP ${httpResult.code}): ${httpResult.errorBody.take(200)}"
                    )
                    if (httpResult.code in listOf(401, 403) ||
                        httpResult.errorBody.contains("API_KEY_INVALID", ignoreCase = true)
                    ) {
                        return@withContext AiActionOutcome.Failure(friendly)
                    }
                }
                is HttpCallResult.NetworkError -> {
                    lastErrorMsg = "Tiada sambungan internet atau masa tamat semasa menjalankan ${action.shortLabel}."
                    AppErrorLogger.logError("AI_ACTION", "Ralat rangkaian pada $model.", httpResult.throwable)
                    return@withContext AiActionOutcome.Failure(lastErrorMsg)
                }
            }
        }

        AiActionOutcome.Failure(lastErrorMsg)
    }

    private fun buildTextOnlyPayload(prompt: String): String {
        val contentObj = JSONObject().put(
            "parts",
            JSONArray().put(JSONObject().put("text", prompt))
        )
        val genConfig = JSONObject().apply {
            put("temperature", 0.2)
            put("maxOutputTokens", 4096)
        }
        return JSONObject().apply {
            put("contents", JSONArray().put(contentObj))
            put("generationConfig", genConfig)
        }.toString()
    }

    private fun formatMlKitText(visionText: Text): Triple<String, Int, Int> {
        val sortedBlocks = visionText.textBlocks.sortedWith(
            compareBy<Text.TextBlock>(
                { (it.boundingBox?.top ?: 0) / 36 },
                { it.boundingBox?.left ?: 0 }
            )
        )
        var totalLines = 0
        val blockStrings = mutableListOf<String>()

        for (block in sortedBlocks) {
            val sortedLines = block.lines.sortedWith(
                compareBy<Text.Line>(
                    { it.boundingBox?.top ?: 0 },
                    { it.boundingBox?.left ?: 0 }
                )
            )
            val linesText = sortedLines.map { it.text.trim() }.filter { it.isNotEmpty() }
            if (linesText.isNotEmpty()) {
                totalLines += linesText.size
                blockStrings.add(linesText.joinToString("\n"))
            }
        }

        val combined = blockStrings.joinToString("\n\n").trim()
        return Triple(combined, blockStrings.size, totalLines)
    }

    private sealed interface HttpCallResult {
        data class Ok(val body: String) : HttpCallResult
        data class HttpError(val code: Int, val errorBody: String) : HttpCallResult
        data class NetworkError(val throwable: Throwable) : HttpCallResult
    }

    private fun callGeminiEndpoint(
        model: String,
        apiKey: String,
        jsonPayload: String
    ): HttpCallResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$BASE_ENDPOINT/$model:generateContent")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 35_000
                doOutput = true
                useCaches = false
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("x-goog-api-key", apiKey)
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(jsonPayload)
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else {
                ""
            }

            if (code in 200..299) {
                HttpCallResult.Ok(body)
            } else {
                HttpCallResult.HttpError(code, body)
            }
        } catch (e: Exception) {
            HttpCallResult.NetworkError(e)
        } finally {
            conn?.disconnect()
        }
    }

    private fun buildGenerateContentPayload(prompt: String, base64Jpeg: String): String {
        val parts = JSONArray()
            .put(JSONObject().put("text", prompt))
            .put(
                JSONObject().put(
                    "inline_data",
                    JSONObject().apply {
                        put("mime_type", "image/jpeg")
                        put("data", base64Jpeg)
                    }
                )
            )

        val contentObj = JSONObject().put("parts", parts)
        val genConfig = JSONObject().apply {
            put("temperature", 0.0)
            put("maxOutputTokens", 4096)
        }

        return JSONObject().apply {
            put("contents", JSONArray().put(contentObj))
            put("generationConfig", genConfig)
        }.toString()
    }

    private fun encodeBitmapForOcrAi(source: Bitmap): String {
        val maxDim = 1600
        val w = source.width
        val h = source.height
        val longest = max(w, h)
        val scaled = if (longest > maxDim && w > 0 && h > 0) {
            val ratio = maxDim.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(
                source,
                (w * ratio).roundToInt().coerceAtLeast(1),
                (h * ratio).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            source
        }

        val baos = ByteArrayOutputStream()
        try {
            scaled.compress(Bitmap.CompressFormat.JPEG, 84, baos)
        } finally {
            if (scaled !== source) scaled.recycle()
        }
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    private fun parsePlainTextResponse(responseBody: String): String? {
        return runCatching {
            val root = JSONObject(responseBody)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val first = candidates.optJSONObject(0) ?: return null
            val content = first.optJSONObject("content") ?: return null
            val parts = content.optJSONArray("parts") ?: return null

            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val p = parts.optJSONObject(i) ?: continue
                val t = p.optString("text", "")
                if (t.isNotEmpty()) sb.append(t)
            }
            sb.toString()
                .replace(Regex("^```[a-zA-Z]*\\s*"), "")
                .replace(Regex("\\s*```$"), "")
                .trim()
        }.getOrNull()
    }

    private fun mapHttpError(code: Int, errorBody: String, model: String): String {
        return when {
            code == 400 && errorBody.contains("API_KEY_INVALID", ignoreCase = true) ->
                "Kunci API Google AI Studio tidak sah. Sila semak semula dalam Tetapan."
            code == 401 || code == 403 ->
                "Kunci API ditolak (HTTP $code). Pastikan Gemini API diaktifkan pada kunci ini."
            code == 429 ->
                "Kuota percuma harian/minit AI sedang penuh (HTTP 429). Cuba lagi sebentar nanti."
            code == 404 ->
                "Model $model tidak tersedia buat sementara waktu."
            else ->
                "Ralat pelayan AI (HTTP $code)."
        }
    }
}
