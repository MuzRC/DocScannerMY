package com.muzrc.docscannermy

import android.app.Application
import com.muzrc.docscannermy.data.AppErrorLogger
import com.muzrc.docscannermy.data.ScanHistoryStore
import com.muzrc.docscannermy.data.SettingsStore
import com.muzrc.docscannermy.updater.UpdateNotificationHelper
import java.io.File

class DocScannerApp : Application() {

    lateinit var settingsStore: SettingsStore
        private set

    lateinit var scanHistoryStore: ScanHistoryStore
        private set

    override fun onCreate() {
        super.onCreate()

        AppErrorLogger.init(this)
        settingsStore = SettingsStore(this)
        scanHistoryStore = ScanHistoryStore(this)

        runCatching {
            UpdateNotificationHelper.ensureChannels(this)
        }.onFailure { err ->
            AppErrorLogger.logWarn("APP_INIT", "Gagal mencipta saluran notifikasi kemas kini.", err)
        }

        runCatching {
            val now = System.currentTimeMillis()
            val maxAgeMs = 24L * 60L * 60L * 1000L
            listOf("exports", "camera_tmp", "decode_tmp").forEach { folderName ->
                val dir = File(cacheDir, folderName)
                if (dir.exists()) {
                    dir.listFiles()?.forEach { file ->
                        if (now - file.lastModified() > maxAgeMs) {
                            file.delete()
                        }
                    }
                }
            }
        }.onFailure { err ->
            AppErrorLogger.logWarn("APP_INIT", "Gagal membersihkan cache sementara.", err)
        }
    }
}
