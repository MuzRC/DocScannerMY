package com.muzrc.docscannermy.updater

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.muzrc.docscannermy.R
import com.muzrc.docscannermy.data.FormatUtils

/**
 * Mengurus saluran dan notifikasi sistem kemas kini manual DocScannerMY:
 * 1. Progres muat turun latar belakang (senyap, berterusan walaupun skrin dimatikan)
 * 2. Kemas kini sedia dipasang / ralat muat turun
 */
object UpdateNotificationHelper {

    const val CHANNEL_UPDATE_PROGRESS = "docscannermy_update_progress"
    const val CHANNEL_UPDATE_READY = "docscannermy_update_ready"

    const val NOTIF_ID_UPDATE_PROGRESS = 3001
    const val NOTIF_ID_UPDATE_READY = 3002

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val progressChannel = NotificationChannel(
            CHANNEL_UPDATE_PROGRESS,
            "Muat Turun Kemaskini",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Menunjukkan kemajuan muat turun APK kemaskini DocScannerMY walaupun skrin padam."
            setSound(null, null)
            enableVibration(false)
        }

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val soundAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val readyChannel = NotificationChannel(
            CHANNEL_UPDATE_READY,
            "Kemaskini Sedia Dipasang",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Makluman sebaik APK kemaskini DocScannerMY selesai dimuat turun dan disahkan."
            setSound(soundUri, soundAttrs)
        }

        nm.createNotificationChannel(progressChannel)
        nm.createNotificationChannel(readyChannel)
    }

    fun hasPostNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildUpdateProgressNotification(
        context: Context,
        versionName: String,
        downloadedBytes: Long,
        totalBytes: Long,
        indeterminate: Boolean
    ): Notification {
        ensureChannels(context)

        val progressText = if (totalBytes > 0L) {
            val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
            "${FormatUtils.formatFileSize(downloadedBytes)} / ${FormatUtils.formatFileSize(totalBytes)} ($pct%)"
        } else {
            "Memuat turun: ${FormatUtils.formatFileSize(downloadedBytes)}"
        }

        val pctInt = if (totalBytes > 0L) {
            ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }

        val cancelIntent = Intent(context, UpdateDownloadService::class.java).apply {
            action = UpdateDownloadService.ACTION_CANCEL
        }
        val cancelPi = PendingIntent.getService(
            context,
            3101,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_UPDATE_PROGRESS)
            .setSmallIcon(R.drawable.ic_notif_scanner)
            .setContentTitle("Muat turun DocScannerMY v$versionName")
            .setContentText(progressText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, pctInt, indeterminate)
            .addAction(R.drawable.ic_notif_scanner, "Batal", cancelPi)
            .build()
    }

    fun showUpdateReadyNotification(
        context: Context,
        versionName: String,
        apkSizeBytes: Long,
        installIntent: Intent
    ) {
        if (!hasPostNotificationPermission(context)) return
        ensureChannels(context)

        val pi = PendingIntent.getActivity(
            context,
            3102,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val sizeLabel = FormatUtils.formatFileSize(apkSizeBytes)
        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATE_READY)
            .setSmallIcon(R.drawable.ic_notif_scanner)
            .setContentTitle("DocScannerMY v$versionName sedia dipasang")
            .setContentText("Muat turun selesai & disahkan ($sizeLabel). Ketik untuk terus pasang.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .addAction(R.drawable.ic_notif_scanner, "Pasang Sekarang", pi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID_UPDATE_READY, notification)
    }

    fun showUpdateFailedNotification(context: Context, errorMessage: String) {
        if (!hasPostNotificationPermission(context)) return
        ensureChannels(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATE_READY)
            .setSmallIcon(R.drawable.ic_notif_scanner)
            .setContentTitle("Muat turun kemaskini gagal")
            .setContentText(errorMessage)
            .setStyle(NotificationCompat.BigTextStyle().bigText(errorMessage))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID_UPDATE_READY, notification)
    }
}
