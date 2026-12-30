package com.muzrc.docscannermy.engine

import android.graphics.Bitmap
import com.muzrc.docscannermy.data.AppErrorLogger
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Enjin Buang Bayang Dokumen (Anti-Shadow 100% luar talian & 0 KB pustaka tambahan):
 * Menganggarkan peta pencahayaan latar kertas melalui pengecilan skala + dilasi maksimum
 * (menyingkirkan dakwat teks) + pelicinan latar, kemudian menormalkan setiap baris piksel
 * supaya bayang tangan atau bayang telefon di atas dokumen hilang sambil mengekalkan warna cop & tulisan.
 */
object DocumentShadowRemover {

    fun removeShadows(source: Bitmap, targetPaperLevel: Int = 246): Bitmap {
        val w = source.width
        val h = source.height
        if (w < 32 || h < 32) return source

        return runCatching {
            val mapScale = max(w, h).toFloat() / 96f
            val mapW = (w / mapScale).roundToInt().coerceIn(24, 96)
            val mapH = (h / mapScale).roundToInt().coerceIn(24, 96)

            val small = Bitmap.createScaledBitmap(source, mapW, mapH, true)
            val smallPx = IntArray(mapW * mapH)
            small.getPixels(smallPx, 0, mapW, 0, 0, mapW, mapH)
            if (small !== source) small.recycle()

            val bgR = IntArray(mapW * mapH)
            val bgG = IntArray(mapW * mapH)
            val bgB = IntArray(mapW * mapH)
            for (i in smallPx.indices) {
                val p = smallPx[i]
                bgR[i] = (p ushr 16) and 0xFF
                bgG[i] = (p ushr 8) and 0xFF
                bgB[i] = p and 0xFF
            }

            // 1. Dilasi maksimum (radius 3) memadam garisan dakwat/teks dan mengekalkan kecerahan latar kertas
            val dilR = maxFilter2D(bgR, mapW, mapH, radius = 3)
            val dilG = maxFilter2D(bgG, mapW, mapH, radius = 3)
            val dilB = maxFilter2D(bgB, mapW, mapH, radius = 3)

            // 2. Pelicinan latar 2 laluan supaya peralihan bayang lembut tanpa lingkaran halo
            val smoothR = smoothChannel2D(dilR, mapW, mapH, radius = 3)
            val smoothG = smoothChannel2D(dilG, mapW, mapH, radius = 3)
            val smoothB = smoothChannel2D(dilB, mapW, mapH, radius = 3)

            // 3. Normalisasi pencahayaan baris demi baris (jimat RAM) dengan interpolasi dwilinear
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val rowBuf = IntArray(w)
            val sx = (mapW - 1).toFloat() / (w - 1).coerceAtLeast(1).toFloat()
            val sy = (mapH - 1).toFloat() / (h - 1).coerceAtLeast(1).toFloat()

            for (y in 0 until h) {
                source.getPixels(rowBuf, 0, w, 0, y, w, 1)
                val fy = y * sy
                val y0 = fy.toInt().coerceIn(0, mapH - 1)
                val y1 = (y0 + 1).coerceAtMost(mapH - 1)
                val wy = fy - y0
                val row0 = y0 * mapW
                val row1 = y1 * mapW

                for (x in 0 until w) {
                    val fx = x * sx
                    val x0 = fx.toInt().coerceIn(0, mapW - 1)
                    val x1 = (x0 + 1).coerceAtMost(mapW - 1)
                    val wx = fx - x0

                    val localR = bilerp(smoothR, row0, row1, x0, x1, wx, wy).coerceAtLeast(52f)
                    val localG = bilerp(smoothG, row0, row1, x0, x1, wx, wy).coerceAtLeast(52f)
                    val localB = bilerp(smoothB, row0, row1, x0, x1, wx, wy).coerceAtLeast(52f)

                    val p = rowBuf[x]
                    val r = (p ushr 16) and 0xFF
                    val g = (p ushr 8) and 0xFF
                    val b = p and 0xFF

                    val normR = ((r * targetPaperLevel) / localR).coerceIn(0f, 255f)
                    val normG = ((g * targetPaperLevel) / localG).coerceIn(0f, 255f)
                    val normB = ((b * targetPaperLevel) / localB).coerceIn(0f, 255f)

                    // Campuran 88% ternormal + 12% asal supaya kontras dakwat kekal pekat dan semula jadi
                    val outR = (normR * 0.88f + r * 0.12f).roundToInt().coerceIn(0, 255)
                    val outG = (normG * 0.88f + g * 0.12f).roundToInt().coerceIn(0, 255)
                    val outB = (normB * 0.88f + b * 0.12f).roundToInt().coerceIn(0, 255)

                    rowBuf[x] = (p and 0xFF000000.toInt()) or (outR shl 16) or (outG shl 8) or outB
                }
                out.setPixels(rowBuf, 0, w, 0, y, w, 1)
            }
            out
        }.onFailure { err ->
            AppErrorLogger.logWarn("ANTI_SHADOW", "Gagal memproses buang bayang dokumen.", err)
        }.getOrDefault(source)
    }

    private fun bilerp(
        data: IntArray,
        row0: Int,
        row1: Int,
        x0: Int,
        x1: Int,
        wx: Float,
        wy: Float
    ): Float {
        val top = data[row0 + x0] * (1f - wx) + data[row0 + x1] * wx
        val bot = data[row1 + x0] * (1f - wx) + data[row1 + x1] * wx
        return top * (1f - wy) + bot * wy
    }

    private fun maxFilter2D(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val tmp = IntArray(w * h)
        val dst = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var best = 0
                val xMin = (x - radius).coerceAtLeast(0)
                val xMax = (x + radius).coerceAtMost(w - 1)
                for (k in xMin..xMax) {
                    val v = src[row + k]
                    if (v > best) best = v
                }
                tmp[row + x] = best
            }
        }
        for (x in 0 until w) {
            for (y in 0 until h) {
                var best = 0
                val yMin = (y - radius).coerceAtLeast(0)
                val yMax = (y + radius).coerceAtMost(h - 1)
                for (k in yMin..yMax) {
                    val v = tmp[k * w + x]
                    if (v > best) best = v
                }
                dst[y * w + x] = best
            }
        }
        return dst
    }

    private fun smoothChannel2D(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        var cur = src
        var tmp = IntArray(w * h)
        var dst = IntArray(w * h)
        repeat(2) {
            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) {
                    var sum = 0
                    var cnt = 0
                    val xMin = (x - radius).coerceAtLeast(0)
                    val xMax = (x + radius).coerceAtMost(w - 1)
                    for (k in xMin..xMax) {
                        sum += cur[row + k]
                        cnt++
                    }
                    tmp[row + x] = sum / cnt
                }
            }
            for (x in 0 until w) {
                for (y in 0 until h) {
                    var sum = 0
                    var cnt = 0
                    val yMin = (y - radius).coerceAtLeast(0)
                    val yMax = (y + radius).coerceAtMost(h - 1)
                    for (k in yMin..yMax) {
                        sum += tmp[k * w + x]
                        cnt++
                    }
                    dst[y * w + x] = sum / cnt
                }
            }
            cur = dst
            dst = IntArray(w * h)
        }
        return cur
    }
}
