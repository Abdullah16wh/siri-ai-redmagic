package com.liquidglass.gemini.service

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.example.MainActivity
import com.liquidglass.gemini.model.AiEngineMode
import com.liquidglass.gemini.model.OverlayMode
import com.liquidglass.gemini.model.OverlayPreferences
import com.liquidglass.gemini.model.OverlayRuntimeBus
import com.liquidglass.gemini.system.GoogleIntelligenceLauncher

/**
 * Transparent no-UI activation entry point for Android `ACTION_ASSIST`, `ACTION_VOICE_COMMAND`,
 * and Quick Settings activation. Summons the Liquid Glass overlay immediately on top of the
 * current screen and launches native Google Gemini Intelligence underneath when in Gemini
 * Intelligence mode — without flashing MainActivity.
 */
class GeminiAssistTriggerActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val serviceActive = OverlayRuntimeBus.state.value.isServiceActive
        if (!serviceActive) {
            // Accessibility overlay isn't enabled yet — open setup screen so user can enable it
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
            )
            finish()
            return
        }

        val prefs = OverlayPreferences(this)
        val engineMode = prefs.getEngineMode()
        val initialMode = if (engineMode == AiEngineMode.GEMINI_INTELLIGENCE) {
            OverlayMode.COMPACT_DROPLET
        } else {
            OverlayMode.ASK_BAR
        }

        OverlayRuntimeBus.summonOverlay(
            initialMode = initialMode,
            badge = if (engineMode == AiEngineMode.GEMINI_INTELLIGENCE) {
                "Gemini Intelligence"
            } else {
                "Liquid Glass Gemini"
            }
        )

        if (engineMode == AiEngineMode.GEMINI_INTELLIGENCE) {
            GoogleIntelligenceLauncher.launchGeminiIntelligenceOverlay(this)
        }

        finish()
    }
}
