package com.muzrc.docscannermy.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.muzrc.docscannermy.data.AppErrorLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt

enum class PortraitBackgroundEffect {
    BOKEH_BLUR,
    WHITE_BACKGROUND
}

/**
 * Enjin Potret Bokeh AI & Buang Latar Belakang Perisian (100% luar talian):
 * Menggunakan ML Kit Selfie Segmentation untuk mengasingkan subjek manusia daripada latar belakang.
 * - BOKEH_BLUR: Mengaburkan latar belakang secara licin (berfungsi pada SEMUA telefon depan & belakang
 *   walaupun perkakasan tidak membuka CameraX Extension Bokeh).
 * - WHITE_BACKGROUND: Menukar latar belakang kepada putih bersih (sesuai untuk gambar pasport / profil / dokumen).
 */
object AiPortraitBokehEngine {

    suspend fun processFileToJpeg(
        sourceFile: File,
        effect: PortraitBackgroundEffect,
        jpegQuality: Int = 94,
        maxDimensionPx: Int = 2600
    ): Result<ByteArray?> = withContext(Dispatchers.Default) {
        runCatching {
            val decoded = ImageCompressor.decodeNormalizedFile(sourceFile, maxDimensionPx = maxDimensionPx)
                ?: return@runCatching null
            try {
                val processed = applyEffectToBitmap(decoded, effect)
                    ?: return@runCatching null
                try {
                    val baos = ByteArrayOutputStream()
                    processed.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(80, 97), baos)
                    baos.toByteArray()
                } finally {
                    if (processed !== decoded) processed.recycle()
                }
            } finally {
                decoded.recycle()
            }
        }.onFailure { err ->
            AppErrorLogger.logWarn("AI_BOKEH", "Gagal memproses kesan potret AI ($effect).", err)
        }
    }

    /**
     * Mengembalikan Bitmap baharu jika subjek manusia jelas dikesan (>= 3% luas imej),
     * atau null jika tiada subjek dikesan supaya foto asal tidak terjejas.
     */
    suspend fun applyEffectToBitmap(
        source: Bitmap,
        effect: PortraitBackgroundEffect,
        blurRadius: Int = 14
    ): Bitmap? = withContext(Dispatchers.Default) {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        val segmenter = Segmentation.getClient(options)

        try {
            val inputImage = InputImage.fromBitmap(source, 0)
            val mask: SegmentationMask = segmenter.process(inputImage).await()

            val maskW = mask.width
            val maskH = mask.height
            if (maskW <= 0 || maskH <= 0) return@withContext null

            val buffer = mask.buffer
            buffer.rewind()
            val totalMaskPixels = maskW * maskH
            val alphaMask = FloatArray(totalMaskPixels)
            var foregroundHits = 0

            for (i in 0 until totalMaskPixels) {
                val conf = buffer.float.coerceIn(0f, 1f)
                alphaMask[i] = conf
                if (conf >= 0.55f) foregroundHits++
            }

            // Pastikan subjek manusia benar-benar wujud dalam bingkai (elak kabur palsu pada objek kosong)
            val fgRatio = foregroundHits.toFloat() / totalMaskPixels.toFloat()
            if (fgRatio < 0.03f || fgRatio > 0.985f) {
                return@withContext null
            }

            val blurredBg: Bitmap? = if (effect == PortraitBackgroundEffect.BOKEH_BLUR) {
                createFastBlurredBackground(source, radius = blurRadius)
            } else {
                null
            }

            try {
                compositeWithSoftMask(
                    foreground = source,
                    background = blurredBg,
                    mask = alphaMask,
                    maskW = maskW,
                    maskH = maskH,
                    solidBgColor = Color.WHITE
                )
            } finally {
                blurredBg?.recycle()
            }
        } catch (e: Exception) {
            AppErrorLogger.logWarn("AI_BOKEH", "Segmentasi subjek gagal.", e)
            null
        } finally {
            runCatching { segmenter.close() }
        }
    }

    private fun compositeWithSoftMask(
        foreground: Bitmap,
        background: Bitmap?,
        mask: FloatArray,
        maskW: Int,
        maskH: Int,
        solidBgColor: Int
    ): Bitmap {
        val w = foreground.width
        val h = foreground.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

        val fgRow = IntArray(w)
        val bgRow = if (background != null) IntArray(w) else null
        val outRow = IntArray(w)

        val bgSolidR = (solidBgColor ushr 16) and 0xFF
        val bgSolidG = (solidBgColor ushr 8) and 0xFF
        val bgSolidB = solidBgColor and 0xFF

        val scaleX = maskW.toFloat() / w.toFloat()
        val scaleY = maskH.toFloat() / h.toFloat()

        for (y in 0 until h) {
            foreground.getPixels(fgRow, 0, w, 0, y, w, 1)
            if (background != null && bgRow != null) {
                background.getPixels(bgRow, 0, w, 0, y, w, 1)
            }
            val my = (y * scaleY).toInt().coerceIn(0, maskH - 1)
            val maskRowOffset = my * maskW

            for (x in 0 until w) {
                val mx = (x * scaleX).toInt().coerceIn(0, maskW - 1)
                val rawConf = mask[maskRowOffset + mx]

                // Lengkungan feather lembut antara 0.25..0.78 supaya tepi rambut kelihatan semula jadi
                val alpha = smoothStep(0.25f, 0.78f, rawConf)
                val invAlpha = 1f - alpha

                val fg = fgRow[x]
                val fgR = (fg ushr 16) and 0xFF
                val fgG = (fg ushr 8) and 0xFF
                val fgB = fg and 0xFF

                val bgR: Int
                val bgG: Int
                val bgB: Int
                if (bgRow != null) {
                    val bg = bgRow[x]
                    bgR = (bg ushr 16) and 0xFF
                    bgG = (bg ushr 8) and 0xFF
                    bgB = bg and 0xFF
                } else {
                    bgR = bgSolidR
                    bgG = bgSolidG
                    bgB = bgSolidB
                }

                val r = (fgR * alpha + bgR * invAlpha).roundToInt().coerceIn(0, 255)
                val g = (fgG * alpha + bgG * invAlpha).roundToInt().coerceIn(0, 255)
                val b = (fgB * alpha + bgB * invAlpha).roundToInt().coerceIn(0, 255)
                outRow[x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            out.setPixels(outRow, 0, w, 0, y, w, 1)
        }
        return out
    }

    /**
     * Menghasilkan latar kabur bokeh yang pantas dan licin dengan mengecilkan imej ke ~1/4,
     * melakukan 2 laluan separable box-blur, lalu membesarkan semula secara dwilinear.
     */
    private fun createFastBlurredBackground(source: Bitmap, radius: Int): Bitmap {
        val smallW = (source.width / 4).coerceIn(96, 560)
        val smallH = (source.height / 4).coerceIn(96, 560)
        val downscaled = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val pixels = IntArray(smallW * smallH)
        val temp = IntArray(smallW * smallH)
        downscaled.getPixels(pixels, 0, smallW, 0, 0, smallW, smallH)

        val effectiveR = (radius / 2).coerceIn(3, 14)
        repeat(2) {
            boxBlurHorizontal(pixels, temp, smallW, smallH, effectiveR)
            boxBlurVertical(temp, pixels, smallW, smallH, effectiveR)
        }

        val blurredSmall = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888)
        blurredSmall.setPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        if (downscaled !== source) downscaled.recycle()

        val upscaled = Bitmap.createScaledBitmap(blurredSmall, source.width, source.height, true)
        blurredSmall.recycle()
        return upscaled
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val window = r * 2 + 1
        for (y in 0 until h) {
            val rowOff = y * w
            var sumR = 0
            var sumG = 0
            var sumB = 0
            for (k in -r..r) {
                val p = src[rowOff + k.coerceIn(0, w - 1)]
                sumR += (p ushr 16) and 0xFF
                sumG += (p ushr 8) and 0xFF
                sumB += p and 0xFF
            }
            for (x in 0 until w) {
                dst[rowOff + x] = (0xFF shl 24) or ((sumR / window) shl 16) or ((sumG / window) shl 8) or (sumB / window)
                val outP = src[rowOff + (x - r).coerceIn(0, w - 1)]
                val inP = src[rowOff + (x + r + 1).coerceIn(0, w - 1)]
                sumR += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
                sumG += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
                sumB += (inP and 0xFF) - (outP and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val window = r * 2 + 1
        for (x in 0 until w) {
            var sumR = 0
            var sumG = 0
            var sumB = 0
            for (k in -r..r) {
                val p = src[k.coerceIn(0, h - 1) * w + x]
                sumR += (p ushr 16) and 0xFF
                sumG += (p ushr 8) and 0xFF
                sumB += p and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((sumR / window) shl 16) or ((sumG / window) shl 8) or (sumB / window)
                val outP = src[(y - r).coerceIn(0, h - 1) * w + x]
                val inP = src[(y + r + 1).coerceIn(0, h - 1) * w + x]
                sumR += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
                sumG += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
                sumB += (inP and 0xFF) - (outP and 0xFF)
            }
        }
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
