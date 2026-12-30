package com.muzrc.docscannermy.updater

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.muzrc.docscannermy.BuildConfig
import com.muzrc.docscannermy.data.AppErrorLogger
import com.muzrc.docscannermy.data.FormatUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext

/**
 * Foreground Service muat turun kemas kini DocScannerMY:
 * - Berjalan terus-menerus walaupun skrin dimatikan (PARTIAL_WAKE_LOCK + WifiLock + dataSync)
 * - Pengesahan saiz & SHA-256 sebelum pemasangan
 * - Lancar pemasang APK secara automatik & tidak menyekat (bebas install freeze) melalui FileProvider
 */
class UpdateDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppErrorLogger.init(applicationContext)

        if (intent?.action == ACTION_CANCEL) {
            downloadJob?.cancel()
            isRunning.set(false)
            UpdateProgressBus.reset()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val apkUrl = intent?.getStringExtra(EXTRA_APK_URL).orEmpty()
        val versionName = intent?.getStringExtra(EXTRA_VERSION_NAME).orEmpty().ifBlank { "Baharu" }
        val fileName = intent?.getStringExtra(EXTRA_FILE_NAME).orEmpty()
            .ifBlank { "DocScannerMY-v$versionName-signed.apk" }
        val expectedSize = intent?.getLongExtra(EXTRA_EXPECTED_SIZE, -1L) ?: -1L
        val expectedSha256 = intent?.getStringExtra(EXTRA_EXPECTED_SHA256).orEmpty().trim().lowercase()

        if (apkUrl.isBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!isRunning.compareAndSet(false, true)) {
            return START_NOT_STICKY
        }

        val initialNotification = UpdateNotificationHelper.buildUpdateProgressNotification(
            context = this,
            versionName = versionName,
            downloadedBytes = 0L,
            totalBytes = expectedSize,
            indeterminate = expectedSize <= 0L
        )

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            UpdateNotificationHelper.NOTIF_ID_UPDATE_PROGRESS,
            initialNotification,
            fgsType
        )

        downloadJob = serviceScope.launch {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "DocScannerMY:UpdateDownloadWakeLock"
            ).apply {
                setReferenceCounted(false)
                acquire(15 * 60 * 1000L)
            }

            val wifiLock = runCatching {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wm.createWifiLock(lockMode, "DocScannerMY:UpdateWifiLock").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.getOrNull()

            try {
                performCleanDownloadAndInstall(
                    apkUrl = apkUrl,
                    versionName = versionName,
                    fileName = fileName,
                    expectedSizeBytes = expectedSize,
                    expectedSha256 = expectedSha256
                )
            } catch (_: CancellationException) {
                UpdateProgressBus.reset()
            } catch (e: Exception) {
                val msg = e.localizedMessage?.ifBlank { null }
                    ?: "Muat turun terganggu. Sila cuba lagi."
                AppErrorLogger.logError("UPDATER", "Muat turun APK v$versionName gagal: $msg", e)
                UpdateProgressBus.update(UpdateDownloadState.Failed(msg))
                UpdateNotificationHelper.showUpdateFailedNotification(applicationContext, msg)
            } finally {
                if (wakeLock.isHeld) {
                    runCatching { wakeLock.release() }
                }
                if (wifiLock?.isHeld == true) {
                    runCatching { wifiLock.release() }
                }
                isRunning.set(false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        downloadJob?.cancel()
        serviceScope.cancel()
        isRunning.set(false)
        super.onDestroy()
    }

    private suspend fun performCleanDownloadAndInstall(
        apkUrl: String,
        versionName: String,
        fileName: String,
        expectedSizeBytes: Long,
        expectedSha256: String
    ) {
        val updatesDir = File(cacheDir, "updates").apply { mkdirs() }
        updatesDir.listFiles()?.forEach { old -> runCatching { old.delete() } }

        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val tempFile = File(updatesDir, "$safeName.download")
        val finalFile = File(updatesDir, safeName)

        UpdateProgressBus.update(
            UpdateDownloadState.Downloading(
                versionName = versionName,
                downloadedBytes = 0L,
                totalBytes = expectedSizeBytes.coerceAtLeast(0L)
            )
        )

        val conn = openConnectionFollowingRedirects(apkUrl)
        try {
            val contentLength = conn.contentLengthLong
            val totalBytes = when {
                expectedSizeBytes > 0L -> expectedSizeBytes
                contentLength > 0L -> contentLength
                else -> -1L
            }

            if (expectedSizeBytes > 0L && contentLength > 0L && contentLength != expectedSizeBytes) {
                throw IllegalStateException(
                    "Saiz fail pelayan (${FormatUtils.formatFileSize(contentLength)}) tidak sepadan " +
                        "dengan saiz rasmi GitHub (${FormatUtils.formatFileSize(expectedSizeBytes)})."
                )
            }

            var downloaded = 0L
            var lastUiNotifyAt = 0L
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            conn.inputStream.use { input ->
                FileOutputStream(tempFile, false).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastUiNotifyAt >= 350L || (totalBytes > 0L && downloaded >= totalBytes)) {
                            lastUiNotifyAt = now
                            UpdateProgressBus.update(
                                UpdateDownloadState.Downloading(
                                    versionName = versionName,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes.coerceAtLeast(0L)
                                )
                            )
                            val notif = UpdateNotificationHelper.buildUpdateProgressNotification(
                                context = applicationContext,
                                versionName = versionName,
                                downloadedBytes = downloaded,
                                totalBytes = totalBytes,
                                indeterminate = totalBytes <= 0L
                            )
                            nm.notify(UpdateNotificationHelper.NOTIF_ID_UPDATE_PROGRESS, notif)
                        }
                    }
                    output.flush()
                    output.fd.sync()
                }
            }

            UpdateProgressBus.update(UpdateDownloadState.Verifying(versionName))

            val actualSize = tempFile.length()
            if (actualSize <= 0L) {
                tempFile.delete()
                throw IllegalStateException("Fail APK yang dimuat turun kosong.")
            }

            if (expectedSizeBytes > 0L && actualSize != expectedSizeBytes) {
                tempFile.delete()
                throw IllegalStateException(
                    "Pengesahan saiz gagal: diterima ${FormatUtils.formatFileSize(actualSize)}, " +
                        "sepatutnya ${FormatUtils.formatFileSize(expectedSizeBytes)}."
                )
            }

            if (expectedSha256.isNotBlank()) {
                val actualSha = computeSha256(tempFile)
                if (!actualSha.equals(expectedSha256, ignoreCase = true)) {
                    tempFile.delete()
                    throw IllegalStateException("Pengesahan integriti SHA-256 APK gagal. Muat turun dibatalkan.")
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            UpdateProgressBus.update(
                UpdateDownloadState.ReadyToInstall(
                    versionName = versionName,
                    apkPath = finalFile.absolutePath,
                    apkSizeBytes = finalFile.length()
                )
            )

            val installIntent = createInstallApkIntent(applicationContext, finalFile)
            UpdateNotificationHelper.showUpdateReadyNotification(
                context = applicationContext,
                versionName = versionName,
                apkSizeBytes = finalFile.length(),
                installIntent = installIntent
            )

            if (packageManager.canRequestPackageInstalls()) {
                runCatching {
                    startActivity(installIntent)
                }.onFailure { err ->
                    AppErrorLogger.logWarn(
                        "UPDATER",
                        "Auto-lancar pemasang APK disekat latar belakang; pengguna boleh ketik notifikasi Pasang Sekarang.",
                        err
                    )
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun openConnectionFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        var hops = 0
        while (hops < 6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("User-Agent", "DocScannerMY-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Pautan muat turun ubah hala tidak sah.")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                hops++
                continue
            }
            if (code !in 200..299) {
                conn.disconnect()
                throw IllegalStateException("Pelayan memulangkan ralat HTTP $code.")
            }
            return conn
        }
        throw IllegalStateException("Terlalu banyak ubah hala semasa memuat turun APK.")
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val read = fis.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private val isRunning = AtomicBoolean(false)

        const val ACTION_START = "com.muzrc.docscannermy.updater.ACTION_START"
        const val ACTION_CANCEL = "com.muzrc.docscannermy.updater.ACTION_CANCEL"
        private const val EXTRA_APK_URL = "extra_apk_url"
        private const val EXTRA_VERSION_NAME = "extra_version_name"
        private const val EXTRA_FILE_NAME = "extra_file_name"
        private const val EXTRA_EXPECTED_SIZE = "extra_expected_size"
        private const val EXTRA_EXPECTED_SHA256 = "extra_expected_sha256"

        fun startDownload(context: Context, info: RemoteUpdateInfo) {
            val intent = Intent(context, UpdateDownloadService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_APK_URL, info.apkUrl)
                putExtra(EXTRA_VERSION_NAME, info.versionName)
                putExtra(EXTRA_FILE_NAME, info.fileName)
                putExtra(EXTRA_EXPECTED_SIZE, info.expectedSizeBytes)
                putExtra(EXTRA_EXPECTED_SHA256, info.expectedSha256)
            }
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }

        fun cancelDownload(context: Context) {
            val intent = Intent(context, UpdateDownloadService::class.java).apply {
                action = ACTION_CANCEL
            }
            context.applicationContext.startService(intent)
        }

        fun createInstallApkIntent(context: Context, apkFile: File): Intent {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            return Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        fun createUnknownSourcesSettingsIntent(context: Context): Intent {
            return Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }
}
