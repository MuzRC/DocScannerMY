package com.muzrc.docscannermy.engine

import android.graphics.Bitmap
import com.muzrc.docscannermy.data.AppErrorLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Enjin Mod Malam Multi-Bingkai Perisian (Software Multi-Frame Night Stack — 100% luar talian):
 * Menggabungkan 3 bingkai tangkapan pantas berturut-turut untuk mengurangkan bintik hingar (ISO noise)
 * dan mencerahkan bayang gelap walaupun perkakasan telefon tidak membuka mod Malam (Night Extension).
 * - Penjajaran kasar + halus (coarse-to-fine patch alignment) bagi mengimbangi sedikit gegaran tangan.
 * - Penolakan bayang hantu (anti-ghosting) jika ada objek bergerak di antara bingkai.
 * - Keluk cahaya malam (Night Shadow Lift LUT) yang melindungi lampu terang daripada silau.
 */
object SoftwareNightStacker {

    suspend fun stackBurstToJpeg(
        burstFiles: List<File>,
        jpegQuality: Int = 94,
        maxDimensionPx: Int = 2400
    ): Result<ByteArray?> = withContext(Dispatchers.Default) {
        if (burstFiles.isEmpty()) return@withContext Result.success(null)

        runCatching {
            val frames = mutableListOf<Bitmap>()
            try {
                for (file in burstFiles) {
                    val bmp = ImageCompressor.decodeNormalizedFile(file, maxDimensionPx = maxDimensionPx)
                    if (bmp != null) frames.add(bmp)
                }
                if (frames.isEmpty()) return@runCatching null

                val ref = frames.first()
                val stacked: Bitmap = if (frames.size >= 2) {
                    stackAlignedFrames(frames)
                } else {
                    applyNightToneCurve(ref)
                }

                try {
                    val baos = ByteArrayOutputStream()
                    stacked.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(82, 97), baos)
                    baos.toByteArray()
                } finally {
                    if (stacked !== ref) stacked.recycle()
                }
            } finally {
                frames.forEach { runCatching { it.recycle() } }
            }
        }.onFailure { err ->
            AppErrorLogger.logWarn("SW_NIGHT", "Gagal menggabungkan bingkai Mod Malam Perisian.", err)
        }
    }

    private fun stackAlignedFrames(frames: List<Bitmap>): Bitmap {
        val ref = frames[0]
        val w = ref.width
        val h = ref.height
        val usable = frames.filter { it.width == w && it.height == h }
        if (usable.size < 2) return applyNightToneCurve(ref)

        // Cari anjakan (dx, dy) terbaik bagi setiap bingkai berbanding bingkai rujukan 0
        val refPatch = extractLumaPatch(ref, patchW = 96, patchH = 72)
        val shifts = usable.mapIndexed { idx, frame ->
            if (idx == 0) {
                0 to 0
            } else {
                val framePatch = extractLumaPatch(frame, patchW = 96, patchH = 72)
                val (sDx, sDy) = findBestShift(refPatch, framePatch, 96, 72)
                val fullDx = (sDx.toFloat() * w / 96f).roundToInt().coerceIn(-36, 36)
                val fullDy = (sDy.toFloat() * h / 72f).roundToInt().coerceIn(-36, 36)
                fullDx to fullDy
            }
        }

        val nightLut = buildNightLiftLut()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val refRow = IntArray(w)
        val otherRows = Array(usable.size - 1) { IntArray(w) }
        val outRow = IntArray(w)

        for (y in 0 until h) {
            ref.getPixels(refRow, 0, w, 0, y, w, 1)
            for (k in 1 until usable.size) {
                val sy = (y + shifts[k].second).coerceIn(0, h - 1)
                usable[k].getPixels(otherRows[k - 1], 0, w, 0, sy, w, 1)
            }

            for (x in 0 until w) {
                val p0 = refRow[x]
                val r0 = (p0 ushr 16) and 0xFF
                val g0 = (p0 ushr 8) and 0xFF
                val b0 = p0 and 0xFF
                val luma0 = (r0 + (g0 shl 1) + b0) shr 2

                var sumR = r0 * 2
                var sumG = g0 * 2
                var sumB = b0 * 2
                var weight = 2

                for (k in 1 until usable.size) {
                    val sx = (x + shifts[k].first).coerceIn(0, w - 1)
                    val pk = otherRows[k - 1][sx]
                    val rk = (pk ushr 16) and 0xFF
                    val gk = (pk ushr 8) and 0xFF
                    val bk = pk and 0xFF
                    val lumak = (rk + (gk shl 1) + bk) shr 2

                    // Tolak piksel bergerak (anti-ghosting) jika perbezaan kecerahan terlalu tinggi
                    val diff = abs(lumak - luma0)
                    if (diff <= 34) {
                        sumR += rk * 2
                        sumG += gk * 2
                        sumB += bk * 2
                        weight += 2
                    } else if (diff <= 56) {
                        sumR += rk
                        sumG += gk
                        sumB += bk
                        weight += 1
                    }
                }

                val avgR = (sumR / weight).coerceIn(0, 255)
                val avgG = (sumG / weight).coerceIn(0, 255)
                val avgB = (sumB / weight).coerceIn(0, 255)

                val nR = nightLut[avgR]
                val nG = nightLut[avgG]
                val nB = nightLut[avgB]
                outRow[x] = (0xFF shl 24) or (nR shl 16) or (nG shl 8) or nB
            }
            out.setPixels(outRow, 0, w, 0, y, w, 1)
        }
        return out
    }

    private fun applyNightToneCurve(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val lut = buildNightLiftLut()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rowBuf = IntArray(w)
        for (y in 0 until h) {
            source.getPixels(rowBuf, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                val p = rowBuf[x]
                val nR = lut[(p ushr 16) and 0xFF]
                val nG = lut[(p ushr 8) and 0xFF]
                val nB = lut[p and 0xFF]
                rowBuf[x] = (0xFF shl 24) or (nR shl 16) or (nG shl 8) or nB
            }
            out.setPixels(rowBuf, 0, w, 0, y, w, 1)
        }
        return out
    }

    private fun buildNightLiftLut(): IntArray {
        return IntArray(256) { v ->
            val t = v / 255f
            val inv = 1f - t
            // Angkat bayang gelap kuat (+36% pada tona gelap) sambil lindungi lampu terang (inv^2)
            val lifted = (t + 0.36f * inv * inv * t * 2.85f).coerceIn(0f, 1f)
            (lifted * 255f).roundToInt().coerceIn(0, 255)
        }
    }

    private fun extractLumaPatch(bitmap: Bitmap, patchW: Int, patchH: Int): IntArray {
        val small = Bitmap.createScaledBitmap(bitmap, patchW, patchH, true)
        val px = IntArray(patchW * patchH)
        small.getPixels(px, 0, patchW, 0, 0, patchW, patchH)
        if (small !== bitmap) small.recycle()
        return IntArray(px.size) { i ->
            val p = px[i]
            (((p ushr 16) and 0xFF) + (((p ushr 8) and 0xFF) shl 1) + (p and 0xFF)) shr 2
        }
    }

    private fun findBestShift(ref: IntArray, target: IntArray, w: Int, h: Int): Pair<Int, Int> {
        val maxShift = 4
        var bestDx = 0
        var bestDy = 0
        var bestScore = Long.MAX_VALUE

        for (dy in -maxShift..maxShift) {
            for (dx in -maxShift..maxShift) {
                var sad = 0L
                for (y in maxShift until h - maxShift step 2) {
                    val rowRef = y * w
                    val rowTgt = (y + dy) * w
                    for (x in maxShift until w - maxShift step 2) {
                        sad += abs(ref[rowRef + x] - target[rowTgt + x + dx])
                    }
                }
                if (sad < bestScore) {
                    bestScore = sad
                    bestDx = dx
                    bestDy = dy
                }
            }
        }
        return bestDx to bestDy
    }
}
