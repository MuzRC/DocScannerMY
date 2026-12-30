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
import kotlin.math.roundToInt

/**
 * Penambahbaik foto automatik berasaskan adegan AI & penajaman khusus zum (100% luar talian):
 * - Makanan: tona hangat & tepu lembut supaya warna hidangan lebih menyerlah
 * - Landskap: warna alam & langit lebih hidup dengan kontras seimbang
 * - Cahaya Malap: angkat kecerahan lembut + kontras terkawal
 * - Dokumen: kejelasan kontras ringan tanpa menjejaskan warna asal
 * - Zum >= 1.5x: kekalkan resolusi tinggi (sehingga 4096 px, JPEG 95%) dan terapkan penajaman tepi
 *   berambang (thresholded unsharp mask) baris demi baris (~75 KB RAM) supaya huruf & butiran kekal tajam
 *   tanpa menaikkan bintik hingar (noise) pada kawasan rata.
 */
object AiPhotoEnhancer {

    const val ZOOM_SHARPEN_THRESHOLD = 1.45f

    suspend fun enhanceCapturedPhotoIfNeeded(
        sourceFile: File,
        scene: AiSceneType,
        zoomRatio: Float = 1f,
        applySceneColor: Boolean = true,
        isFrontCamera: Boolean = false,
        jpegQuality: Int = 92
    ): Result<ByteArray?> = withContext(Dispatchers.Default) {
        val needsFrontSelfieEnhance = isFrontCamera && applySceneColor &&
            (scene == AiSceneType.POTRET || scene == AiSceneType.MALAM)
        val needsRearSceneColor = !isFrontCamera && applySceneColor &&
            scene != AiSceneType.UMUM && scene != AiSceneType.POTRET
        val needsZoomSharpen = !isFrontCamera && zoomRatio >= ZOOM_SHARPEN_THRESHOLD

        if (!needsFrontSelfieEnhance && !needsRearSceneColor && !needsZoomSharpen) {
            return@withContext Result.success(null)
        }

        runCatching {
            val maxDim = if (needsZoomSharpen) 4096 else 3200
            val effectiveQuality = if (needsZoomSharpen) maxOf(jpegQuality, 95) else jpegQuality

            val decoded = ImageCompressor.decodeNormalizedFile(sourceFile, maxDimensionPx = maxDim)
                ?: return@runCatching null

            var working: Bitmap = decoded
            try {
                if (needsFrontSelfieEnhance) {
                    val selfieEnhanced = applyFrontSelfieProfile(
                        source = working,
                        isLowLight = scene == AiSceneType.MALAM
                    )
                    if (selfieEnhanced !== working) {
                        if (working !== decoded) working.recycle()
                        working = selfieEnhanced
                    }
                } else if (needsRearSceneColor) {
                    val colored = applySceneColorProfile(working, scene)
                    if (colored !== working) {
                        if (working !== decoded) working.recycle()
                        working = colored
                    }
                }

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
                    }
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
     * Penambahbaik swafoto lembut khas kamera depan (mengekalkan tona kulit semula jadi):
     * - Cahaya Malap: angkat kecerahan wajah lembut tanpa mengkelabukan kulit
     * - Potret biasa: serlahkan seri semula jadi dengan kontras & kehangatan minimum
     */
    fun applyFrontSelfieProfile(source: Bitmap, isLowLight: Boolean): Bitmap {
        val sat = ColorMatrix().apply { setSaturation(if (isLowLight) 1.04f else 1.03f) }
        val tone = if (isLowLight) {
            ColorMatrix(
                floatArrayOf(
                    1.07f, 0f, 0f, 0f, 16f,
                    0f, 1.06f, 0f, 0f, 15f,
                    0f, 0f, 1.04f, 0f, 12f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        } else {
            ColorMatrix(
                floatArrayOf(
                    1.04f, 0f, 0f, 0f, 6f,
                    0f, 1.03f, 0f, 0f, 5f,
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

                // Luma edge gate supaya kawasan rata/gelap tidak menaikkan hingar digital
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

            // Anjak baris untuk iterasi seterusnya
            System.arraycopy(currRow, 0, prevRow, 0, w)
            System.arraycopy(nextRow, 0, currRow, 0, w)
        }

        // Baris terakhir disalin terus
        out.setPixels(currRow, 0, w, 0, h - 1, w, 1)
        return out
    }

    private fun buildSceneColorMatrix(scene: AiSceneType): ColorMatrix? {
        return when (scene) {
            AiSceneType.MAKANAN -> {
                val sat = ColorMatrix().apply { setSaturation(1.16f) }
                val warmContrast = ColorMatrix(
                    floatArrayOf(
                        1.08f, 0f, 0f, 0f, 6f,
                        0f, 1.04f, 0f, 0f, 3f,
                        0f, 0f, 0.96f, 0f, -4f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                sat.postConcat(warmContrast)
                sat
            }
            AiSceneType.LANDSKAP -> {
                val sat = ColorMatrix().apply { setSaturation(1.18f) }
                val vivid = createContrastBrightnessMatrix(contrast = 1.08f, brightness = 4f)
                sat.postConcat(vivid)
                sat
            }
            AiSceneType.MALAM -> {
                val sat = ColorMatrix().apply { setSaturation(1.06f) }
                val lift = createContrastBrightnessMatrix(contrast = 1.10f, brightness = 18f)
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
