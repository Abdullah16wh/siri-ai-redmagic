package com.liquidglass.gemini.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.liquidglass.gemini.model.OverlayRuntimeBus

/**
 * Quick Settings Tile that lets the user summon or dismiss the Liquid Glass Gemini Intelligence
 * overlay from anywhere on the device with a single tap.
 */
class LiquidGlassTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileVisualState()
    }

    override fun onClick() {
        super.onClick()
        val state = OverlayRuntimeBus.state.value
        if (state.isServiceActive && (state.isOverlaySummoned || state.isGeminiIntelligenceActive)) {
            OverlayRuntimeBus.dismissOverlay()
            syncTileVisualState()
            return
        }

        val triggerIntent = Intent(this, GeminiAssistTriggerActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                4409,
                triggerIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(triggerIntent)
        }
        syncTileVisualState()
    }

    private fun syncTileVisualState() {
        val tile = qsTile ?: return
        val state = OverlayRuntimeBus.state.value
        tile.state = when {
            !state.isServiceActive -> Tile.STATE_INACTIVE
            state.isOverlaySummoned || state.isGeminiIntelligenceActive -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.subtitle = when {
            !state.isServiceActive -> "Enable Overlay"
            state.isGeminiIntelligenceActive -> "Gemini Active"
            state.isOverlaySummoned -> "Overlay On"
            else -> "Tap to Activate"
        }
        tile.updateTile()
    }
}
