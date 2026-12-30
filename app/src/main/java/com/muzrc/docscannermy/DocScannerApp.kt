package com.muzrc.docscannermy

import android.app.Application
import com.muzrc.docscannermy.data.AppErrorLogger
import com.muzrc.docscannermy.data.SettingsStore
import java.io.File

class DocScannerApp : Application() {

    lateinit var settingsStore: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()

        AppErrorLogger.init(this)
        settingsStore = SettingsStore(this)

        runCatching {
            val tempExports = File(cacheDir, "exports")
            if (tempExports.exists()) {
                tempExports.listFiles()?.forEach { file ->
                    if (System.currentTimeMillis() - file.lastModified() > 24L * 60L * 60L * 1000L) {
                        file.delete()
                    }
                }
            }
        }.onFailure { err ->
            AppErrorLogger.logWarn("APP_INIT", "Gagal membersihkan cache eksport sementara.", err)
        }
    }
}
