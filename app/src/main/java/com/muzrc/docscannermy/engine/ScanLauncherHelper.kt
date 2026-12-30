package com.muzrc.docscannermy.engine

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.mlkit.vision.documentscanner.GmsDocumentScanner
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.muzrc.docscannermy.data.AppErrorLogger
import kotlinx.coroutines.tasks.await

/**
 * Enjin Text Scanner Upgrade berasaskan Google ML Kit Document Scanner (cara kerja Snap30):
 * - 100% luar talian selepas modul Google Play Services tersedia
 * - Auto-kesan 4 bucu kertas/teks, meluruskan perspektif, membuang bayang & kesan kotoran
 * - Menyokong imbasan 1 hingga 20 muka surat serta import gambar terus dari galeri
 */
object ScanLauncherHelper {

    fun createScannerClient(
        pageLimit: Int = 5,
        allowGalleryInsideScanner: Boolean = true
    ): GmsDocumentScanner {
        val safeLimit = pageLimit.coerceIn(1, 20)
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(allowGalleryInsideScanner)
            .setPageLimit(safeLimit)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        return GmsDocumentScanning.getClient(options)
    }

    fun isPlayServicesAvailable(context: Context): Boolean {
        val status = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
        return status == ConnectionResult.SUCCESS
    }

    suspend fun prepareScanIntentSender(
        activity: Activity,
        pageLimit: Int = 5,
        allowGalleryInsideScanner: Boolean = true
    ): Result<IntentSender> {
        if (!isPlayServicesAvailable(activity)) {
            val msg = "Google Play Services tidak tersedia pada peranti ini. Gunakan kamera biasa atau import galeri."
            AppErrorLogger.logError("SCAN", msg)
            return Result.failure(IllegalStateException(msg))
        }
        return runCatching {
            val client = createScannerClient(
                pageLimit = pageLimit,
                allowGalleryInsideScanner = allowGalleryInsideScanner
            )
            client.getStartScanIntent(activity).await()
        }.recoverCatching { err ->
            val msg = err.localizedMessage.orEmpty()
            val friendly = when {
                msg.contains("UNSUPPORTED", ignoreCase = true) ->
                    "Peranti ini tidak menyokong ML Kit Document Scanner (memerlukan RAM minimum 1.7 GB)."
                else ->
                    "Gagal membuka Text Scanner: ${msg.ifBlank { "Sila cuba lagi." }}"
            }
            AppErrorLogger.logError("SCAN", friendly, err)
            throw IllegalStateException(friendly, err)
        }
    }

    fun extractScannedImageUris(resultCode: Int, data: Intent?): List<Uri> {
        if (resultCode != Activity.RESULT_OK || data == null) return emptyList()
        val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(data) ?: return emptyList()
        return scanResult.pages?.map { it.imageUri }.orEmpty()
    }

    fun extractFirstScannedImageUri(resultCode: Int, data: Intent?): Uri? =
        extractScannedImageUris(resultCode, data).firstOrNull()
}
