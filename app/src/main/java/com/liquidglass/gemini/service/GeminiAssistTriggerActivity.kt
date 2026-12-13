package com.liquidglass.gemini.service

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.example.MainActivity
import com.liquidglass.gemini.model.OverlayMode
import com.liquidglass.gemini.model.OverlayRuntimeBus

/**
 * Transparent Quick Settings toggle entry point that summons the Liquid Glass visual overlay
 * without flashing MainActivity and without ever launching the Google App or replacing Google's
 * native Gemini Intelligence engine.
 */
class GeminiAssistTriggerActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val serviceActive = OverlayRuntimeBus.state.value.isServiceActive
        if (!serviceActive) {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
            )
            finish()
            return
        }

        OverlayRuntimeBus.summonOverlay(
            initialMode = OverlayMode.COMPACT_DROPLET,
            badge = "Liquid Glass"
        )

        finish()
    }
}
