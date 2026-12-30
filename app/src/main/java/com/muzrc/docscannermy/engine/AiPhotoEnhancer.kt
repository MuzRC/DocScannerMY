package com.muzrc.docscannermy.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import com.muzrc.docscannermy.data.AiSceneType
import com.muzrc.docscannermy.data.AppErrorLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Enjin Penambahbaik Foto Pintar (100% luar talian & jimat RAM):
 * 1. Imbangan Putih Automatik (Auto White Balance teredam) + Angkat Bayang Gelap (Adaptive Shadow Lift)
 *    dengan perlindungan kawasan terang (Highlight Protection) menerusi jadual LUT baris demi baris.
 * 2. Profil warna mengikut adegan AI (Makanan, Landskap, Malam, Dokumen, Swafoto kamera depan).
 * 3. Penajaman tepi khusus zum >= 1.45x (thresholded unsharp mask baris demi baris, 4096 px & JPEG 95%).
 */
object AiPhotoEnhancer {

    const val ZOOM_SHARPEN_THRESHOLD = 1.45f

    suspend fun enhanceCapturedPhotoIfNeeded(
        sourceFile: File,
        scene: AiSceneType,
        zoomRatio: Float = 1f,
        applySceneColor: Boolean = true,
        applySmartToneAndAwb: Boolean = true,
        isFrontCamera: Boolean = false,
        jpegQuality: Int = 92
    ): Result<ByteArray?> = withContext(Dispatchers.Default) {
        val needsFrontSelfieEnhance = isFrontCamera && applySceneColor &&
            (scene == AiSceneType.POTRET || scene == AiSceneType.MALAM)
        val needsRearSceneColor = !isFrontCamera && applySceneColor &&
            scene != AiSceneType.UMUM && scene != AiSceneType.POTRET
        val needsZoomSharpen = !isFrontCamera && zoomRatio >= ZOOM_SHARPEN_THRESHOLD
        val allowSmartTone = applySceneColor && applySmartToneAndAwb

        if (!needsFrontSelfieEnhance && !needsRearSceneColor && !needsZoomSharpen && !allowSmartTone) {
            return@withContext Result.success(null)
        }

        runCatching {
            val maxDim = if (needsZoomSharpen) 4096 else 3200
            val effectiveQuality = if (needsZoomSharpen) maxOf(jpegQuality, 95) else jpegQuality

            val decoded = ImageCompressor.decodeNormalizedFile(sourceFile, maxDimensionPx = maxDim)
                ?: return@runCatching null

            var working: Bitmap = decoded
            var modified = false
            try {
                // Langkah 1: Auto White Balance & Adaptive Shadow Lift (hanya jika gambar benar-benar memerlukannya)
                if (allowSmartTone) {
                    val toneAdjusted = applySmartAwbAndShadowLiftIfNeeded(
                        source = working,
                        isFrontCamera = isFrontCamera
                    )
                    if (toneAdjusted !== working) {
                        if (working !== decoded) working.recycle()
                        working = toneAdjusted
                        modified = true
                    }
                }

                // Langkah 2: Profil warna mengikut adegan AI
                if (needsFrontSelfieEnhance) {
                    val selfieEnhanced = applyFrontSelfieProfile(
                        source = working,
                        isLowLight = scene == AiSceneType.MALAM
                    )
                    if (selfieEnhanced !== working) {
                        if (working !== decoded) working.recycle()
                        working = selfieEnhanced
                        modified = true
                    }
                } else if (needsRearSceneColor) {
                    val colored = applySceneColorProfile(working, scene)
                    if (colored !== working) {
                        if (working !== decoded) working.recycle()
                        working = colored
                        modified = true
                    }
                }

                // Langkah 3: Penajaman tepi khusus zum HD
                if (needsZoomSharpen) {
                    val strength = when {
                        zoomRatio >= 4.0f -> 0.30f
                        zoomRatio >= 2.2f -> 0.24f
                        else -> 0.17f
                    }
                    val sharpened = applyZoomEdgeSharpen(working, strength = strength, noiseThreshold = 7)
                    if (sharpened !== working) {
                        if (working !== decoded) working.recycle()
                        working = sharpened
                        modified = true
                    }
                }

                if (!modified) {
                    return@runCatching null
                }

                val baos = ByteArrayOutputStream()
                working.compress(Bitmap.CompressFormat.JPEG, effectiveQuality.coerceIn(78, 97), baos)
                baos.toByteArray()
            } finally {
                if (working !== decoded) working.recycle()
                decoded.recycle()
            }
        }.onFailure { err ->
            AppErrorLogger.logWarn(
                "AI_ENHANCE",
                "Gagal memproses foto AI/Zum ($scene, ${zoomRatio}x); simpan foto asal.",
                err
            )
        }
    }

    /**
     * Menganalisis keseimbangan warna (AWB) dan kecerahan bayang gelap pada sampel imej.
     * Jika terdapat tona warna melencong (contohnya lampu kalimantang hijau/kuning) atau bayang gelap,
     * terapkan pembetulan semula jadi melalui LUT 256-entri baris demi baris sambil melindungi kawasan terang.
     */
    fun applySmartAwbAndShadowLiftIfNeeded(
        source: Bitmap,
        isFrontCamera: Boolean = false
    ): Bitmap {
        val w = source.width
        val h = source.height
        if (w < 32 || h < 32) return source

        val stepX = (w / 64).coerceAtLeast(2)
        val stepY = (h / 48).coerceAtLeast(2)
        val sampleRow = IntArray(w)

        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var sumLuma = 0L
        var darkCount = 0L
        var brightCount = 0L
        var totalSamples = 0L

        var y = 0
        while (y < h) {
            source.getPixels(sampleRow, 0, w, 0, y, w, 1)
            var x = 0
            while (x < w) {
                val p = sampleRow[x]
                val r = (p ushr 16) and 0xFF
                val g = (p ushr 8) and 0xFF
                val b = p and 0xFF
                val luma = (r + (g shl 1) + b) shr 2

                // Abaikan piksel terlalu tepu/hitam pekat daripada statistik AWB
                if (luma in 24..235) {
                    sumR += r
                    sumG += g
                    sumB += b
                }
                sumLuma += luma
                if (luma < 64) darkCount++
                if (luma > 220) brightCount++
                totalSamples++
                x += stepX
            }
            y += stepY
        }

        if (totalSamples < 64L) return source

        val meanLuma = sumLuma.toFloat() / totalSamples.toFloat()
        val darkRatio = darkCount.toFloat() / totalSamples.toFloat()
        val brightRatio = brightCount.toFloat() / totalSamples.toFloat()

        // Imbangan putih teredam (dampened gray-world) supaya warna kekal semula jadi
        val avgR = sumR.toFloat().coerceAtLeast(1f)
        val avgG = sumG.toFloat().coerceAtLeast(1f)
        val avgB = sumB.toFloat().coerceAtLeast(1f)
        val avgGray = (avgR + avgG + avgB) / 3f

        val awbBlend = if (isFrontCamera) 0.24f else 0.36f
        val gainR = (1f + ((avgGray / avgR) - 1f) * awbBlend).coerceIn(0.92f, 1.10f)
        val gainG = (1f + ((avgGray / avgG) - 1f) * awbBlend).coerceIn(0.92f, 1.08f)
        val gainB = (1f + ((avgGray / avgB) - 1f) * awbBlend).coerceIn(0.92f, 1.12f)

        val awbDeviation = max(abs(gainR - 1f), max(abs(gainG - 1f), abs(gainB - 1f)))
        val needsAwb = awbDeviation >= 0.025f

        // Angkat bayang gelap secara adaptif tanpa membakar langit/lampu terang
        val shadowLiftStrength = when {
            meanLuma < 110f || darkRatio > 0.38f -> {
                val base = ((118f - meanLuma) / 145f).coerceIn(0.08f, if (isFrontCamera) 0.24f else 0.34f)
                if (brightRatio > 0.20f) base * 0.72f else base
            }
            else -> 0f
        }
        val needsShadowLift = shadowLiftStrength >= 0.06f

        if (!needsAwb && !needsShadowLift) {
            return source
        }

        val effGainR = if (needsAwb) gainR else 1f
        val effGainG = if (needsAwb) gainG else 1f
        val effGainB = if (needsAwb) gainB else 1f

        val lutR = buildChannelLut(effGainR, shadowLiftStrength)
        val lutG = buildChannelLut(effGainG, shadowLiftStrength)
        val lutB = buildChannelLut(effGainB, shadowLiftStrength)

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rowBuf = IntArray(w)
        for (row in 0 until h) {
            source.getPixels(rowBuf, 0, w, 0, row, w, 1)
            for (x in 0 until w) {
                val p = rowBuf[x]
                val nR = lutR[(p ushr 16) and 0xFF]
                val nG = lutG[(p ushr 8) and 0xFF]
                val nB = lutB[p and 0xFF]
                rowBuf[x] = (p and 0xFF000000.toInt()) or (nR shl 16) or (nG shl 8) or nB
            }
            out.setPixels(rowBuf, 0, w, 0, row, w, 1)
        }
        return out
    }

    private fun buildChannelLut(gain: Float, shadowLift: Float): IntArray {
        return IntArray(256) { v ->
            val scaled = ((v / 255f) * gain).coerceIn(0f, 1f)
            // Keluk angkat bayang gelap yang mengecil ke 0 pada highlight tinggi (1 - t)^2
            val inv = 1f - scaled
            val lifted = if (shadowLift > 0f) {
                (scaled + shadowLift * inv * inv * scaled * 3.1f).coerceIn(0f, 1f)
            } else {
                scaled
            }
            (lifted * 255f).roundToInt().coerceIn(0, 255)
        }
    }

    /**
     * Penambahbaik swafoto lembut khas kamera depan (mengekalkan tona kulit semula jadi):
     * - Cahaya Malap: angkat kecerahan wajah lembut tanpa mengkelabukan kulit
     * - Potret biasa: serlahkan seri semula jadi dengan kontras & kehangatan minimum
     */
    fun applyFrontSelfieProfile(source: Bitmap, isLowLight: Boolean): Bitmap {
        val sat = ColorMatrix().apply { setSaturation(if (isLowLight) 1.04f else 1.03f) }
        val tone = if (isLowLight) {
            ColorMatrix(
                floatArrayOf(
                    1.06f, 0f, 0f, 0f, 12f,
                    0f, 1.05f, 0f, 0f, 11f,
                    0f, 0f, 1.03f, 0f, 9f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        } else {
            ColorMatrix(
                floatArrayOf(
                    1.03f, 0f, 0f, 0f, 5f,
                    0f, 1.02f, 0f, 0f, 4f,
                    0f, 0f, 1.01f, 0f, 3f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
        sat.postConcat(tone)

        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(sat)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    fun applySceneColorProfile(source: Bitmap, scene: AiSceneType): Bitmap {
        val matrix = buildSceneColorMatrix(scene) ?: return source
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    /**
     * Penajaman tepi ringan baris demi baris (3-row sliding window) untuk mengelakkan penggunaan RAM tinggi.
     * Hanya menajamkan perbezaan tepi melebihi [noiseThreshold] supaya permukaan licin tidak berpasir.
     */
    fun applyZoomEdgeSharpen(
        source: Bitmap,
        strength: Float = 0.22f,
        noiseThreshold: Int = 7
    ): Bitmap {
        val w = source.width
        val h = source.height
        if (w < 3 || h < 3 || strength <= 0.01f) return source

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val prevRow = IntArray(w)
        val currRow = IntArray(w)
        val nextRow = IntArray(w)
        val outRow = IntArray(w)

        source.getPixels(prevRow, 0, w, 0, 0, w, 1)
        out.setPixels(prevRow, 0, w, 0, 0, w, 1)
        source.getPixels(currRow, 0, w, 0, 1, w, 1)

        val fixedScale = (strength * 256f).roundToInt().coerceIn(8, 128)
        val edgeLimit = noiseThreshold * 4

        for (y in 1 until h - 1) {
            source.getPixels(nextRow, 0, w, 0, y + 1, w, 1)

            outRow[0] = currRow[0]
            outRow[w - 1] = currRow[w - 1]

            for (x in 1 until w - 1) {
                val c = currRow[x]
                val u = prevRow[x]
                val d = nextRow[x]
                val l = currRow[x - 1]
                val r = currRow[x + 1]

                val cR = (c ushr 16) and 0xFF
                val cG = (c ushr 8) and 0xFF
                val cB = c and 0xFF

                val lapR = (cR shl 2) - ((u ushr 16) and 0xFF) - ((d ushr 16) and 0xFF) - ((l ushr 16) and 0xFF) - ((r ushr 16) and 0xFF)
                val lapG = (cG shl 2) - ((u ushr 8) and 0xFF) - ((d ushr 8) and 0xFF) - ((l ushr 8) and 0xFF) - ((r ushr 8) and 0xFF)
                val lapB = (cB shl 2) - (u and 0xFF) - (d and 0xFF) - (l and 0xFF) - (r and 0xFF)

                val lumaLap = abs((lapR + (lapG shl 1) + lapB) shr 2)
                if (lumaLap <= edgeLimit) {
                    outRow[x] = c
                } else {
                    val nR = (cR + ((lapR * fixedScale) shr 8)).coerceIn(0, 255)
                    val nG = (cG + ((lapG * fixedScale) shr 8)).coerceIn(0, 255)
                    val nB = (cB + ((lapB * fixedScale) shr 8)).coerceIn(0, 255)
                    outRow[x] = (c and 0xFF000000.toInt()) or (nR shl 16) or (nG shl 8) or nB
                }
            }

            out.setPixels(outRow, 0, w, 0, y, w, 1)
            System.arraycopy(currRow, 0, prevRow, 0, w)
            System.arraycopy(nextRow, 0, currRow, 0, w)
        }

        out.setPixels(currRow, 0, w, 0, h - 1, w, 1)
        return out
    }

    private fun buildSceneColorMatrix(scene: AiSceneType): ColorMatrix? {
        return when (scene) {
            AiSceneType.MAKANAN -> {
                val sat = ColorMatrix().apply { setSaturation(1.15f) }
                val warmContrast = ColorMatrix(
                    floatArrayOf(
                        1.07f, 0f, 0f, 0f, 5f,
                        0f, 1.03f, 0f, 0f, 3f,
                        0f, 0f, 0.96f, 0f, -3f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                sat.postConcat(warmContrast)
                sat
            }
            AiSceneType.LANDSKAP -> {
                val sat = ColorMatrix().apply { setSaturation(1.16f) }
                val vivid = createContrastBrightnessMatrix(contrast = 1.07f, brightness = 4f)
                sat.postConcat(vivid)
                sat
            }
            AiSceneType.MALAM -> {
                val sat = ColorMatrix().apply { setSaturation(1.05f) }
                val lift = createContrastBrightnessMatrix(contrast = 1.08f, brightness = 12f)
                sat.postConcat(lift)
                sat
            }
            AiSceneType.DOKUMEN -> {
                createContrastBrightnessMatrix(contrast = 1.14f, brightness = 8f)
            }
            AiSceneType.UMUM, AiSceneType.POTRET -> null
        }
    }

    private fun createContrastBrightnessMatrix(contrast: Float, brightness: Float): ColorMatrix {
        val translate = (-0.5f * contrast + 0.5f) * 255f + brightness
        return ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }
}
