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

/**
 * Penambahbaik foto automatik berasaskan adegan AI (100% luar talian & pantas):
 * - Makanan: tona hangat & tepu lembut supaya warna hidangan lebih menyerlah
 * - Landskap: warna alam & langit lebih hidup dengan kontras seimbang
 * - Cahaya Malap: angkat kecerahan lembut + kontras terkawal
 * - Dokumen: kejelasan kontras ringan tanpa menjejaskan warna asal
 * - Umum / Potret: tidak mengubah fail asal supaya kualiti asli kamera kekal terpelihara
 */
object AiPhotoEnhancer {

    suspend fun enhanceCapturedPhotoIfNeeded(
        sourceFile: File,
        scene: AiSceneType,
        jpegQuality: Int = 92
    ): Result<ByteArray?> = withContext(Dispatchers.Default) {
        if (scene == AiSceneType.UMUM || scene == AiSceneType.POTRET) {
            return@withContext Result.success(null)
        }
        runCatching {
            val decoded = ImageCompressor.decodeNormalizedFile(sourceFile, maxDimensionPx = 3200)
                ?: return@runCatching null
            val enhanced = applySceneColorProfile(decoded, scene)
            try {
                val baos = ByteArrayOutputStream()
                enhanced.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(75, 96), baos)
                baos.toByteArray()
            } finally {
                if (enhanced !== decoded) enhanced.recycle()
                decoded.recycle()
            }
        }.onFailure { err ->
            AppErrorLogger.logWarn("AI_ENHANCE", "Gagal guna profil warna AI ($scene); simpan foto asal.", err)
        }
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
