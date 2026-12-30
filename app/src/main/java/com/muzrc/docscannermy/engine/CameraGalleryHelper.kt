package com.muzrc.docscannermy.engine

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.muzrc.docscannermy.data.AppErrorLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume

enum class CameraFlashMode(val label: String) {
    AUTO("Auto"),
    ON("Aktif"),
    OFF("Mati"),
    TORCH("Lampu Suluh");

    fun next(): CameraFlashMode = when (this) {
        AUTO -> ON
        ON -> OFF
        OFF -> TORCH
        TORCH -> AUTO
    }

    fun toImageCaptureFlashMode(): Int = when (this) {
        AUTO -> ImageCapture.FLASH_MODE_AUTO
        ON -> ImageCapture.FLASH_MODE_ON
        OFF, TORCH -> ImageCapture.FLASH_MODE_OFF
    }
}

data class SavedGalleryPhoto(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long
)

/**
 * Enjin tangkapan CameraX & pengurusan simpanan Galeri / Downloads (DCIM/DocScannerMY).
 */
object CameraGalleryHelper {

    private const val GALLERY_FOLDER = "DocScannerMY"
    private val fileStampFmt = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS", Locale.ENGLISH)

    fun buildFileName(prefix: String, ext: String): String {
        val stamp = LocalDateTime.now().format(fileStampFmt)
        return "${prefix}_${stamp}.$ext"
    }

    suspend fun capturePhotoToTempFile(
        context: Context,
        imageCapture: ImageCapture
    ): Result<File> = suspendCancellableCoroutine { continuation ->
        val dir = File(context.cacheDir, "camera_tmp").apply { mkdirs() }
        val outputFile = File(dir, buildFileName("CAM", "jpg"))
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()
        val executor = ContextCompat.getMainExecutor(context)

        imageCapture.takePicture(
            outputOptions,
            executor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    if (continuation.isActive) {
                        if (outputFile.exists() && outputFile.length() > 0L) {
                            continuation.resume(Result.success(outputFile))
                        } else {
                            val err = IllegalStateException("Fail gambar kosong selepas tangkapan kamera.")
                            AppErrorLogger.logError("CAMERA", err.message.orEmpty(), err)
                            continuation.resume(Result.failure(err))
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    runCatching { outputFile.delete() }
                    AppErrorLogger.logError("CAMERA", "Gagal mengambil gambar melalui CameraX.", exception)
                    if (continuation.isActive) {
                        continuation.resume(Result.failure(exception))
                    }
                }
            }
        )
    }

    suspend fun saveJpegToGallery(
        context: Context,
        jpegBytes: ByteArray,
        filePrefix: String = "IMG"
    ): Result<SavedGalleryPhoto> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = buildFileName(filePrefix, "jpg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DCIM}/$GALLERY_FOLDER"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }

                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Gagal mencipta rekod MediaStore untuk Galeri.")

                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(jpegBytes)
                        out.flush()
                    } ?: throw IllegalStateException("Tidak dapat membuka aliran tulis Galeri.")

                    val finishValues = ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    }
                    resolver.update(uri, finishValues, null, null)
                    SavedGalleryPhoto(uri = uri, displayName = displayName, sizeBytes = jpegBytes.size.toLong())
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
            } else {
                @Suppress("DEPRECATION")
                val dcimDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
                val targetDir = File(dcimDir, GALLERY_FOLDER).apply { mkdirs() }
                val targetFile = File(targetDir, displayName)
                FileOutputStream(targetFile, false).use { out ->
                    out.write(jpegBytes)
                    out.flush()
                }
                MediaScannerConnection.scanFile(
                    context.applicationContext,
                    arrayOf(targetFile.absolutePath),
                    arrayOf("image/jpeg"),
                    null
                )
                SavedGalleryPhoto(
                    uri = Uri.fromFile(targetFile),
                    displayName = displayName,
                    sizeBytes = targetFile.length()
                )
            }
        }.onFailure { err ->
            AppErrorLogger.logError("GALLERY_SAVE", "Gagal menyimpan gambar ke Galeri.", err)
        }
    }

    suspend fun saveFileToGallery(
        context: Context,
        sourceFile: File,
        filePrefix: String = "IMG"
    ): Result<SavedGalleryPhoto> = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            return@withContext Result.failure(IllegalArgumentException("Fail sumber gambar tiada."))
        }
        val bytes = runCatching { sourceFile.readBytes() }.getOrElse { err ->
            AppErrorLogger.logError("GALLERY_SAVE", "Gagal membaca fail sumber gambar.", err)
            return@withContext Result.failure(err)
        }
        saveJpegToGallery(context = context, jpegBytes = bytes, filePrefix = filePrefix)
    }

    suspend fun savePdfToDownloads(
        context: Context,
        pdfFile: File,
        displayName: String = buildFileName("DOC", "pdf")
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            require(pdfFile.exists() && pdfFile.length() > 0L) { "Fail PDF kosong atau tidak ditemui." }
            val safeName = if (displayName.endsWith(".pdf", ignoreCase = true)) {
                displayName
            } else {
                "$displayName.pdf"
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOWNLOADS}/$GALLERY_FOLDER"
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }

                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Gagal mencipta rekod PDF dalam Downloads.")

                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(pdfFile).use { input ->
                            input.copyTo(out, bufferSize = 32 * 1024)
                            out.flush()
                        }
                    } ?: throw IllegalStateException("Tidak dapat menulis fail PDF ke Downloads.")

                    val finishValues = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    resolver.update(uri, finishValues, null, null)
                    uri
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
            } else {
                @Suppress("DEPRECATION")
                val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val targetDir = File(dlDir, GALLERY_FOLDER).apply { mkdirs() }
                val targetFile = File(targetDir, safeName)
                FileInputStream(pdfFile).use { input ->
                    FileOutputStream(targetFile, false).use { out ->
                        input.copyTo(out, bufferSize = 32 * 1024)
                        out.flush()
                    }
                }
                MediaScannerConnection.scanFile(
                    context.applicationContext,
                    arrayOf(targetFile.absolutePath),
                    arrayOf("application/pdf"),
                    null
                )
                createShareableFileUri(context, targetFile)
            }
        }.onFailure { err ->
            AppErrorLogger.logError("PDF_SAVE", "Gagal menyimpan PDF ke folder Downloads.", err)
        }
    }

    suspend fun queryLatestGalleryPhotoUri(context: Context): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val projection = arrayOf(MediaStore.Images.Media._ID)
            val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
            val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            } else {
                null
            }
            val selectionArgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                arrayOf("%$GALLERY_FOLDER%")
            } else {
                null
            }

            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                    val id = cursor.getLong(idCol)
                    return@runCatching ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                }
            }
            null
        }.getOrNull()
    }

    fun createShareableFileUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }
}
