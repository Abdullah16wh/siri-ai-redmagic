package com.liquidglass.gemini.system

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
 * Companion utilities for detecting the Google Gemini package and pinning shortcuts.
 *
 * IMPORTANT: LiquidGlassGemini is a **visual-only Liquid Glass overlay** for Google Gemini
 * Intelligence. It NEVER hijacks or replaces Google's assistant engine and NEVER opens the
 * full-screen Google App (`com.google.android.googlequicksearchbox`) or web browser.
 */
object GoogleIntelligenceLauncher {

    const val GEMINI_PACKAGE = "com.google.android.apps.bard"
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
     * Intentionally a no-op: LiquidGlassGemini only skins the visual appearance of Google Gemini
     * Intelligence when the user invokes Gemini natively, and must NEVER launch the Google App.
     */
    fun launchGeminiIntelligenceOverlay(@Suppress("UNUSED_PARAMETER") context: Context): Boolean = false

    /**
     * Intentionally a no-op: never opens Google App or voice search externally.
     */
    fun launchVoiceAssistant(@Suppress("UNUSED_PARAMETER") context: Context): Boolean = false

    /**
     * Intentionally a no-op: never redirects queries to Google App or a web browser.
     */
    fun launchQuery(
        @Suppress("UNUSED_PARAMETER") context: Context,
        @Suppress("UNUSED_PARAMETER") query: String
    ): Boolean = false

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
 * Adaptive display refresh & cutout helper hardened for Xiaomi HyperOS 1, Snapdragon 888,
 * and MediaTek Dimensity 1200 devices so overlay surfaces never crash or flicker.
 */
object DisplayRefreshHelper {

    fun resolveDefaultDisplay(context: Context): Display? {
        return try {
            context.getSystemService(DisplayManager::class.java)
                ?.getDisplay(Display.DEFAULT_DISPLAY)
        } catch (_: Throwable) {
            null
        } ?: try {
            context.display
        } catch (_: Throwable) {
            null
        }
    }

    fun findHighestRefreshModeId(display: Display?): Int {
        if (display == null) return 0
        return try {
            val currentMode = display.mode ?: return 0
            val modes = display.supportedModes ?: return 0
            val bestMode = modes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: modes.maxByOrNull { it.refreshRate }
            bestMode?.modeId ?: 0
        } catch (_: Throwable) {
            0
        }
    }

    fun getMaxRefreshRateHz(display: Display?): Int {
        if (display == null) return 60
        return try {
            display.supportedModes?.maxOfOrNull { it.refreshRate }?.toInt()?.coerceIn(60, 240) ?: 60
        } catch (_: Throwable) {
            60
        }
    }

    fun applyUltraSmoothWindowParams(window: Window, display: Display?) {
        runCatching {
            val lp = window.attributes ?: return
            var changed = false

            if (RenderPerfProfile.allowPreferredDisplayModeOverride) {
                val bestModeId = findHighestRefreshModeId(display)
                val currentModeId = runCatching { display?.mode?.modeId ?: 0 }.getOrDefault(0)
                if (bestModeId != 0 && bestModeId != currentModeId && lp.preferredDisplayModeId != bestModeId) {
                    lp.preferredDisplayModeId = bestModeId
                    changed = true
                }
            }

            val targetCutoutMode = if (RenderPerfProfile.isHyperOs1 || RenderPerfProfile.isLegacyFlagshipSoc) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            if (lp.layoutInDisplayCutoutMode != targetCutoutMode) {
                lp.layoutInDisplayCutoutMode = targetCutoutMode
                changed = true
            }
            if (changed) {
                window.attributes = lp
            }
        }
    }

    fun applyUltraSmoothOverlayParams(params: WindowManager.LayoutParams, @Suppress("UNUSED_PARAMETER") display: Display?) {
        runCatching {
            params.layoutInDisplayCutoutMode =
                if (RenderPerfProfile.isHyperOs1 || RenderPerfProfile.isLegacyFlagshipSoc) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
        }
    }
}
