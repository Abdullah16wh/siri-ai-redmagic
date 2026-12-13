package com.liquidglass.gemini.system

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.net.Uri
import android.view.Display
import android.view.Window
import android.view.WindowManager
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.R

/**
 * Native bridge to invoke Google Intelligence (Google Gemini / Assistant / Google Search)
 * directly from the Liquid Glass overlay even when no custom API key is configured.
 */
object GoogleIntelligenceLauncher {

    const val GEMINI_PACKAGE = "com.google.android.apps.bard"
    private const val GOOGLE_APP_PACKAGE = "com.google.android.googlequicksearchbox"
    const val EXTRA_START_TAB = "start_tab"
    const val TAB_THREADS = "threads"

    fun isGeminiAppInstalled(context: Context): Boolean {
        val pm = context.packageManager
        if (pm.getLaunchIntentForPackage(GEMINI_PACKAGE) != null) return true
        return try {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(GEMINI_PACKAGE, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openGeminiApp(context: Context): Boolean {
        val launchIntent = context.packageManager
            .getLaunchIntentForPackage(GEMINI_PACKAGE)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (launchIntent != null && tryStart(context, launchIntent)) {
            return true
        }
        return false
    }

    fun openGeminiPlayStore(context: Context): Boolean {
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$GEMINI_PACKAGE")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (tryStart(context, marketIntent)) return true

        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$GEMINI_PACKAGE")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return tryStart(context, webIntent)
    }

    fun isPinShortcutSupported(context: Context): Boolean {
        return try {
            ShortcutManagerCompat.isRequestPinShortcutSupported(context)
        } catch (_: Exception) {
            false
        }
    }

    fun pinThreadsShortcut(context: Context): Boolean {
        return try {
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                return false
            }
            val launchIntent = Intent(Intent.ACTION_VIEW).apply {
                component = ComponentName(context.packageName, "com.example.MainActivity")
                putExtra(EXTRA_START_TAB, TAB_THREADS)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val shortcut = ShortcutInfoCompat.Builder(context, "gemini_glass_threads_hub")
                .setShortLabel(context.getString(R.string.shortcut_threads_short))
                .setLongLabel(context.getString(R.string.shortcut_threads_long))
                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(launchIntent)
                .build()
            ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Activates Google's native Gemini Intelligence overlay (via package-scoped ACTION_ASSIST /
     * ACTION_VOICE_COMMAND first, then the standalone Gemini app) without ever routing back into
     * LiquidGlassGemini's own assist trigger activity.
     */
    fun launchGeminiIntelligenceOverlay(context: Context): Boolean {
        val pm = context.packageManager
        val explicitAssistIntents = listOf(
            Intent(Intent.ACTION_ASSIST).setPackage(GEMINI_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_ASSIST).setPackage(GOOGLE_APP_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_VOICE_COMMAND).setPackage(GEMINI_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_VOICE_COMMAND).setPackage(GOOGLE_APP_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            pm.getLaunchIntentForPackage(GEMINI_PACKAGE)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            pm.getLaunchIntentForPackage(GOOGLE_APP_PACKAGE)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        for (intent in explicitAssistIntents) {
            if (intent != null && intent.resolveActivity(pm) != null && tryStart(context, intent)) {
                return true
            }
        }
        return false
    }

    fun launchVoiceAssistant(context: Context): Boolean {
        if (launchGeminiIntelligenceOverlay(context)) return true
        val fallback = Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val resolved = fallback.resolveActivity(context.packageManager)
        if (resolved != null && resolved.packageName != context.packageName) {
            return tryStart(context, fallback)
        }
        return false
    }

    fun launchQuery(context: Context, query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return launchVoiceAssistant(context)

        // Prefer launching Gemini Intelligence / Gemini app directly instead of plain web search
        if (launchGeminiIntelligenceOverlay(context)) return true

        val searchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, trimmed)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStart(context, searchIntent)) return true

        val browserFallback = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=${Uri.encode(trimmed)}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return tryStart(context, browserFallback)
    }

    private fun tryStart(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * Unlocks maximum native refresh rate (e.g., 144Hz on RedMagic 10 Pro) and wide color gamut
 * for ultra-smooth, banding-free AGSL liquid-glass rendering.
 */
object DisplayRefreshHelper {

    fun resolveDefaultDisplay(context: Context): Display? {
        return try {
            context.getSystemService(DisplayManager::class.java)
                ?.getDisplay(Display.DEFAULT_DISPLAY)
        } catch (_: Exception) {
            null
        } ?: try {
            context.display
        } catch (_: Exception) {
            null
        }
    }

    fun findHighestRefreshModeId(display: Display?): Int {
        if (display == null) return 0
        val currentMode = display.mode
        val bestMode = display.supportedModes
            .filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            .maxByOrNull { it.refreshRate }
            ?: display.supportedModes.maxByOrNull { it.refreshRate }
        return bestMode?.modeId ?: 0
    }

    fun getMaxRefreshRateHz(display: Display?): Int {
        if (display == null) return 60
        return display.supportedModes.maxOfOrNull { it.refreshRate }?.toInt() ?: 60
    }

    fun applyUltraSmoothWindowParams(window: Window, display: Display?) {
        val lp = window.attributes
        val bestModeId = findHighestRefreshModeId(display)
        val currentModeId = display?.mode?.modeId ?: 0
        var changed = false
        if (bestModeId != 0 && bestModeId != currentModeId && lp.preferredDisplayModeId != bestModeId) {
            lp.preferredDisplayModeId = bestModeId
            changed = true
        }
        if (lp.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS) {
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            changed = true
        }
        if (changed) {
            window.attributes = lp
        }
    }

    fun applyUltraSmoothOverlayParams(params: WindowManager.LayoutParams, display: Display?) {
        params.layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }
}
