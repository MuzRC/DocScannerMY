package com.muzrc.docscannermy.tile

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.muzrc.docscannermy.MainActivity
import com.muzrc.docscannermy.data.AppErrorLogger

/**
 * Quick Settings Tile (Panel Atas Android):
 * Membolehkan pengguna melancarkan Text Scanner Upgrade dengan satu ketik dari mana-mana aplikasi
 * (termasuk semasa berada dalam WhatsApp), kemudian terus berkongsi gambar, PDF, atau teks.
 */
class QuickTextScanTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = "Imbas Teks"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = "DocScannerMY"
            }
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = MainActivity.ACTION_QUICK_TEXT_SCAN
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }

        unlockAndRun {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pendingIntent = PendingIntent.getActivity(
                        this,
                        REQ_CODE_TILE_LAUNCH,
                        launchIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    startActivityAndCollapse(pendingIntent)
                } else {
                    @Suppress("DEPRECATION")
                    startActivityAndCollapse(launchIntent)
                }
            }.onFailure { err ->
                AppErrorLogger.logError("QS_TILE", "Gagal membuka Text Scanner daripada Quick Settings Tile.", err)
            }
        }
    }

    companion object {
        private const val REQ_CODE_TILE_LAUNCH = 4101
    }
}
