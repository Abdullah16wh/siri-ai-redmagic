package com.liquidglass.gemini.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import com.example.R
import com.liquidglass.gemini.model.OverlayMode
import com.liquidglass.gemini.model.OverlayRuntimeBus

/**
 * Transparent zero-flicker launcher trampoline that summons LiquidGlassGemini directly into
 * [OverlayMode.ASK_BAR] over the user's current screen and immediately finishes itself.
 *
 * Users can pin this as a dedicated "Ask LiquidGlass" Home Screen / Edge Panel shortcut on
 * Samsung One UI 8.0 instead of tapping Google's standalone Gemini app icon (which always
 * launches `com.google.android.apps.bard` on non-root Android).
 */
class LaunchOverlayActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val state = OverlayRuntimeBus.state.value
        if (!state.isServiceActive) {
            val settingsIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { startActivity(settingsIntent) }
        } else {
            OverlayRuntimeBus.update { current ->
                current.copy(
                    isHostAppForeground = false,
                    isSuppressedByForegroundGemini = false,
                    mode = OverlayMode.ASK_BAR,
                    isOverlaySummoned = true,
                    statusBadge = "Search or Ask"
                )
            }
        }

        finish()
        disableTransitions()
    }

    private fun disableTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        const val ACTION_SUMMON_ASK_BAR = "com.liquidglass.gemini.action.SUMMON_ASK_BAR"
        private const val SHORTCUT_ID = "ask_liquidglass_direct"

        fun createLaunchIntent(context: Context): Intent =
            Intent(context, LaunchOverlayActivity::class.java).apply {
                action = ACTION_SUMMON_ASK_BAR
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }

        fun requestPinHomeShortcut(context: Context): Boolean {
            val manager = context.getSystemService(ShortcutManager::class.java) ?: return false
            if (!manager.isRequestPinShortcutSupported) return false
            val shortcut = ShortcutInfo.Builder(context, SHORTCUT_ID)
                .setShortLabel(context.getString(R.string.ask_liquidglass_shortcut_label))
                .setLongLabel(context.getString(R.string.ask_liquidglass_shortcut_label))
                .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(createLaunchIntent(context))
                .build()
            return runCatching {
                manager.requestPinShortcut(shortcut, null)
            }.getOrDefault(false)
        }
    }
}
