package com.pixo.companion.capture

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.pixo.companion.overlay.OverlayForegroundService

/**
 * Quick Settings tile allowing one-tap toggle of the Pixo floating button overlay.
 */
class PixoTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.state = if (OverlayForegroundService.isRunning.value) {
            Tile.STATE_ACTIVE
        } else {
            Tile.STATE_INACTIVE
        }
        qsTile?.updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
                startActivityAndCollapse(pi)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
            return
        }

        if (OverlayForegroundService.isRunning.value) {
            OverlayForegroundService.stop(this)
            qsTile?.state = Tile.STATE_INACTIVE
        } else {
            OverlayForegroundService.start(this)
            qsTile?.state = Tile.STATE_ACTIVE
        }
        qsTile?.updateTile()
    }
}
