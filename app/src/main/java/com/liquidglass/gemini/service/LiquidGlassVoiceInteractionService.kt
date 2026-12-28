package com.liquidglass.gemini.service

import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.util.Log
import com.liquidglass.gemini.model.OverlayMode
import com.liquidglass.gemini.model.OverlayRuntimeBus
import com.liquidglass.gemini.shader.BackdropBlurProcessor
import com.liquidglass.gemini.system.AmbientWallpaperTracker
import com.liquidglass.gemini.system.RenderPerfProfile
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * System Digital Assistant entry point (`Settings -> Default apps -> Digital assistant app`).
 *
 * When set as the default assistant on Samsung One UI / Android 13-16, long-pressing the side key,
 * swiping from a bottom corner, or triggering the assistant hotkey invokes this service and routes
 * screen structure + screenshot directly into [OverlayRuntimeBus] so our Liquid Glass overlay
 * renders above the active app without launching Google's native assistant sheet.
 */
class LiquidGlassVoiceInteractionService : VoiceInteractionService() {

    override fun onReady() {
        super.onReady()
        Log.d(TAG, "LiquidGlassVoiceInteractionService ready as system Digital Assistant")
    }

    override fun onShutdown() {
        super.onShutdown()
        Log.d(TAG, "LiquidGlassVoiceInteractionService shutdown")
    }

    companion object {
        private const val TAG = "LiquidGlassAssistSvc"
    }
}

/**
 * Factory service required by Android's VoiceInteraction framework to instantiate
 * [LiquidGlassVoiceInteractionSession] on each assistant invocation.
 */
class LiquidGlassVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return LiquidGlassVoiceInteractionSession(this)
    }
}

/**
 * Lightweight assistant session that:
 * 1. Immediately summons the Liquid Glass overlay in [OverlayMode.ASK_BAR] (or [OverlayMode.COMPACT_DROPLET]).
 * 2. Captures active app screen text via [onHandleAssist] without extra permissions.
 * 3. Captures a single downscaled screenshot via [onHandleScreenshot] for crisp Mali-G78 optical
 *    refraction without prompting for MediaProjection every time.
 * 4. Finishes its empty system window cleanly so the Accessibility / Overlay window stays responsive
 *    with full touch pass-through.
 */
class LiquidGlassVoiceInteractionSession(
    context: Context
) : VoiceInteractionSession(context) {

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        val requestedVoice = (showFlags and SHOW_WITH_ASSIST) != 0 &&
            args?.getBoolean(EXTRA_START_VOICE, false) == true
        val targetMode = if (requestedVoice) OverlayMode.COMPACT_DROPLET else OverlayMode.ASK_BAR
        OverlayRuntimeBus.summonOverlay(
            initialMode = targetMode,
            badge = if (requestedVoice) "Listening…" else "Search or Ask"
        )
    }

    override fun onHandleAssist(state: AssistState) {
        super.onHandleAssist(state)
        val structure = state.assistStructure
        val content = state.assistContent
        val extracted = extractAssistSummary(structure, content)
        if (extracted.second.isNotBlank()) {
            OverlayRuntimeBus.updateScreenContext(
                appLabel = extracted.first,
                summary = extracted.second
            )
        }
    }

    override fun onHandleScreenshot(screenshot: Bitmap?) {
        super.onHandleScreenshot(screenshot)
        if (screenshot == null || screenshot.isRecycled) {
            hide()
            return
        }
        val scaled = BackdropBlurProcessor.prepareGlassBackdrop(
            source = screenshot,
            maxDim = RenderPerfProfile.maxScreenshotDimensionPx.coerceAtMost(600)
        )
        val palette = runCatching { AmbientWallpaperTracker.extractFromBitmap(scaled) }.getOrNull()
        OverlayRuntimeBus.update { current ->
            current.copy(
                backdropBitmap = scaled,
                lastCaptureTimestamp = System.currentTimeMillis(),
                ambientPrimaryArgb = palette?.primaryArgb ?: current.ambientPrimaryArgb,
                ambientAccentArgb = palette?.accentArgb ?: current.ambientAccentArgb
            )
        }
        // Hand control straight back to our Liquid Glass overlay window so touches pass through cleanly
        hide()
    }

    private fun downscaleForMaliBackdrop(source: Bitmap): Bitmap {
        val maxDim = RenderPerfProfile.maxScreenshotDimensionPx.coerceAtMost(720)
        val longest = max(source.width, source.height).coerceAtLeast(1)
        val scale = minOf(0.5f, maxDim.toFloat() / longest.toFloat())
        val targetW = (source.width * scale).roundToInt().coerceAtLeast(180)
        val targetH = (source.height * scale).roundToInt().coerceAtLeast(320)
        return runCatching {
            val copy = source.copy(Bitmap.Config.ARGB_8888, false) ?: source
            val resized = Bitmap.createScaledBitmap(copy, targetW, targetH, true)
            if (copy !== source && copy !== resized) {
                copy.recycle()
            }
            resized
        }.getOrDefault(source)
    }

    private fun extractAssistSummary(
        structure: AssistStructure?,
        content: AssistContent?
    ): Pair<String, String> {
        val pkg = structure?.activityComponent?.packageName.orEmpty()
        val appLabel = pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        val collected = ArrayList<String>(24)
        content?.webUri?.toString()?.takeIf { it.isNotBlank() }?.let { uri ->
            collected.add("URL: $uri")
        }
        if (structure != null) {
            val windowCount = structure.windowNodeCount.coerceAtMost(3)
            for (i in 0 until windowCount) {
                val root = structure.getWindowNodeAt(i).rootViewNode ?: continue
                collectNodeText(root, collected, maxItems = 24, depth = 0)
            }
        }
        val summary = collected.distinct().joinToString(" · ").take(700)
        return appLabel to summary
    }

    private fun collectNodeText(
        node: AssistStructure.ViewNode,
        out: MutableList<String>,
        maxItems: Int,
        depth: Int
    ) {
        if (out.size >= maxItems || depth > 12) return
        val text = node.text?.toString()?.trim().orEmpty()
        if (text.length in 2..140) {
            out.add(text)
        } else {
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            if (desc.length in 2..120) {
                out.add(desc)
            }
        }
        val count = node.childCount
        for (i in 0 until count) {
            if (out.size >= maxItems) break
            collectNodeText(node.getChildAt(i), out, maxItems, depth + 1)
        }
    }

    companion object {
        const val EXTRA_START_VOICE = "com.liquidglass.gemini.extra.START_VOICE"
    }
}
