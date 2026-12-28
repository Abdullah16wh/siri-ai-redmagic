package com.liquidglass.gemini.system

import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.Immutable
import com.liquidglass.gemini.model.OverlayMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

enum class OverlayServiceHealth(val label: String) {
    STOPPED("Stopped"),
    RUNNING("Running"),
    CRASHED("Crashed")
}

@Immutable
data class OrbWindowSpec(
    val orbWidthDp: Float,
    val orbHeightDp: Float,
    val orbCrownHeightDp: Float,
    val glowPaddingDp: Float,
    val windowWidthDp: Float,
    val windowHeightDp: Float,
    val windowWidthPx: Int,
    val windowHeightPx: Int,
    val safeInsetTopPx: Int,
    val orbTopOffsetDp: Float,
    val xOffsetPx: Int,
    val yOffsetPx: Int
) {
    /** Alias preserved for callers reading nominal orb diameter. */
    val orbDiameterDp: Float get() = orbWidthDp
}

@Immutable
data class OverlayDiagnosticsSnapshot(
    val serviceHealth: OverlayServiceHealth = OverlayServiceHealth.STOPPED,
    val currentUiState: OverlayMode = OverlayMode.COMPACT_DROPLET,
    val windowWidthPx: Int = 0,
    val windowHeightPx: Int = 0,
    val windowWidthDp: Float = 0f,
    val windowHeightDp: Float = 0f,
    val windowX: Int = 0,
    val windowY: Int = 0,
    val detectedCutoutRect: String = "Not detected",
    val gravityLabel: String = "TOP | CENTER_H",
    val rootAlpha: Float = 1f,
    val windowFlags: Int = 0,
    val decodedFlags: String = "NONE",
    val backdropBackend: String = "Safe Glass Fallback",
    val shaderStatus: String = "AGSL Pending",
    val isShaderFallbackActive: Boolean = false,
    val isMicActive: Boolean = false,
    val micDetail: String = "Idle",
    val lastException: String = "None",
    val eventLog: List<String> = emptyList()
) {
    fun formatForClipboard(): String {
        val sb = StringBuilder()
        sb.appendLine("=== LiquidGlassGemini Overlay Diagnostics ===")
        sb.appendLine("Service: ${serviceHealth.label}")
        sb.appendLine("UI State: ${currentUiState.name}")
        sb.appendLine(
            String.format(
                Locale.US,
                "Window Size: %dx%d px (%.1fx%.1f dp)",
                windowWidthPx,
                windowHeightPx,
                windowWidthDp,
                windowHeightDp
            )
        )
        sb.appendLine("Cutout Rect: $detectedCutoutRect")
        sb.appendLine("Gravity / Offset: $gravityLabel @ x=$windowX, y=$windowY")
        sb.appendLine(String.format(Locale.US, "Root Alpha: %.2f", rootAlpha))
        sb.appendLine("Window Flags: $decodedFlags (0x${windowFlags.toString(16)})")
        sb.appendLine("Backdrop Backend: $backdropBackend")
        sb.appendLine("Shader Status: $shaderStatus")
        sb.appendLine("Microphone: ${if (isMicActive) "Listening ($micDetail)" else "Idle ($micDetail)"}")
        sb.appendLine("Last Exception: $lastException")
        if (eventLog.isNotEmpty()) {
            sb.appendLine("--- Recent Events ---")
            eventLog.forEach { sb.appendLine(it) }
        }
        return sb.toString()
    }
}

/**
 * Centralized live telemetry & recovery diagnostics store shared across
 * [com.liquidglass.gemini.service.LiquidGlassOverlayService],
 * [com.liquidglass.gemini.shader.LiquidGlassShader],
 * [com.liquidglass.gemini.live.BidirectionalAudioPipeline], and MainActivity's
 * Health & Recovery Dashboard.
 */
object OverlayDiagnostics {
    const val MIN_ORB_DIAMETER_DP = 80f
    const val DEFAULT_ORB_DIAMETER_DP = 112f
    const val MAX_ORB_DIAMETER_DP = 140f
    const val MIN_ORB_CROWN_HEIGHT_DP = 0f
    const val DEFAULT_ORB_CROWN_HEIGHT_DP = 6f
    const val MAX_ORB_CROWN_HEIGHT_DP = 24f
    const val ORB_OUTER_GLOW_PADDING_DP = 22f
    const val ORB_TOP_HALO_DP = 4f
    const val ORB_BOTTOM_HALO_DP = 34f
    const val FALLBACK_CUTOUT_TOP_INSET_DP = 36f
    const val MIN_ORB_TOP_OFFSET_DP = -24f
    const val DEFAULT_ORB_TOP_OFFSET_DP = 0f
    const val MAX_ORB_TOP_OFFSET_DP = 48f
    const val MIN_ORB_OFFSET_X_DP = -24f
    const val MAX_ORB_OFFSET_X_DP = 24f
    private const val MAX_LOG_ENTRIES = 36

    private val _snapshot = MutableStateFlow(OverlayDiagnosticsSnapshot())
    val snapshot: StateFlow<OverlayDiagnosticsSnapshot> = _snapshot.asStateFlow()

    /**
     * Pure dp-to-px math using explicit density (used in unit tests and non-Context call sites).
     */
    fun dpToPx(dp: Float, density: Float): Int {
        val safeDensity = density.coerceAtLeast(1f)
        return (dp * safeDensity).roundToInt()
    }

    /**
     * Converts dp to px using Android's [TypedValue.applyDimension] so One UI / display-zoom
     * scaling never collapses or mis-sizes the Orb window.
     */
    fun dpToPx(dp: Float, displayMetrics: DisplayMetrics): Int {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, displayMetrics)
            .roundToInt()
    }

    /**
     * Computes camera-covering settled Orb window geometry for S21 FE / One UI 8.0:
     * - Visible Orb defaults to 112dp width x 118dp height (88x36dp pill crown smoothly fused via
     *   smin into a 112dp bulging clear glass sphere), tunable 80..140dp.
     * - Window buffer defaults to 156dp x 156dp (22dp horizontal glow padding, 4dp top + 34dp bottom
     *   caustic halo buffer) so Fresnel rims and downward glow never clip.
     * - Anchored right at physical screen top (`y = orbTopOffsetPx - topHaloPx`, default 0dp) with
     *   `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` + `FLAG_LAYOUT_IN_SCREEN` + `FLAG_LAYOUT_NO_LIMITS`
     *   so the dark obsidian top dome seamlessly covers the physical punch-hole camera lens.
     */
    fun computeOrbWindowSpec(
        orbSizeDp: Float = DEFAULT_ORB_DIAMETER_DP,
        orbCrownHeightDp: Float = DEFAULT_ORB_CROWN_HEIGHT_DP,
        offsetXdp: Float = 0f,
        orbTopOffsetDp: Float = DEFAULT_ORB_TOP_OFFSET_DP,
        safeInsetTopPx: Int = 0,
        density: Float = 3.0f,
        displayMetrics: DisplayMetrics? = null
    ): OrbWindowSpec {
        val toPx: (Float) -> Int = { dp ->
            if (displayMetrics != null) dpToPx(dp, displayMetrics) else dpToPx(dp, density)
        }
        val clampedOrbDp = orbSizeDp.coerceIn(MIN_ORB_DIAMETER_DP, MAX_ORB_DIAMETER_DP)
        val clampedCrownDp = orbCrownHeightDp.coerceIn(MIN_ORB_CROWN_HEIGHT_DP, MAX_ORB_CROWN_HEIGHT_DP)
        val orbHeightDp = clampedOrbDp + clampedCrownDp
        val glowPadDp = ORB_OUTER_GLOW_PADDING_DP
        val windowWidthDp = clampedOrbDp + glowPadDp * 2f
        val windowHeightDp = orbHeightDp + ORB_TOP_HALO_DP + ORB_BOTTOM_HALO_DP
        val windowWidthPx = toPx(windowWidthDp).coerceAtLeast(toPx(MIN_ORB_DIAMETER_DP + glowPadDp * 2f))
        val windowHeightPx = toPx(windowHeightDp).coerceAtLeast(toPx(MIN_ORB_DIAMETER_DP + ORB_TOP_HALO_DP + ORB_BOTTOM_HALO_DP))
        val clampedTopOffsetDp = orbTopOffsetDp.coerceIn(MIN_ORB_TOP_OFFSET_DP, MAX_ORB_TOP_OFFSET_DP)
        val fallbackTopPx = toPx(FALLBACK_CUTOUT_TOP_INSET_DP)
        val effectiveSafeTopPx = max(safeInsetTopPx.coerceAtLeast(0), fallbackTopPx)
        // Shift window up by ORB_TOP_HALO_DP so at orbTopOffsetDp = 0dp the Orb's dark crown sits flush at y = 0px
        val yOffsetPx = toPx(clampedTopOffsetDp - ORB_TOP_HALO_DP)
        val xOffsetPx = toPx(offsetXdp.coerceIn(MIN_ORB_OFFSET_X_DP, MAX_ORB_OFFSET_X_DP))

        return OrbWindowSpec(
            orbWidthDp = clampedOrbDp,
            orbHeightDp = orbHeightDp,
            orbCrownHeightDp = clampedCrownDp,
            glowPaddingDp = glowPadDp,
            windowWidthDp = windowWidthDp,
            windowHeightDp = windowHeightDp,
            windowWidthPx = windowWidthPx,
            windowHeightPx = windowHeightPx,
            safeInsetTopPx = effectiveSafeTopPx,
            orbTopOffsetDp = clampedTopOffsetDp,
            xOffsetPx = xOffsetPx,
            yOffsetPx = yOffsetPx
        )
    }

    fun decodeWindowFlags(flags: Int): String {
        val names = buildList {
            if ((flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0) add("NOT_FOCUSABLE")
            if ((flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL) != 0) add("NOT_TOUCH_MODAL")
            if ((flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) != 0) add("NOT_TOUCHABLE")
            if ((flags and WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH) != 0) add("WATCH_OUTSIDE")
            if ((flags and WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN) != 0) add("LAYOUT_IN_SCREEN")
            if ((flags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS) != 0) add("NO_LIMITS")
            if ((flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0) add("BLUR_BEHIND")
            if ((flags and WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED) != 0) add("HW_ACCEL")
            if ((flags and WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM) != 0) add("ALT_FOCUSABLE_IM")
        }
        return if (names.isEmpty()) "NONE" else names.joinToString(" | ")
    }

    fun decodeGravity(gravity: Int): String {
        val parts = buildList {
            if ((gravity and Gravity.TOP) == Gravity.TOP) add("TOP")
            if ((gravity and Gravity.BOTTOM) == Gravity.BOTTOM) add("BOTTOM")
            if ((gravity and Gravity.CENTER_HORIZONTAL) == Gravity.CENTER_HORIZONTAL) add("CENTER_H")
            if ((gravity and Gravity.START) == Gravity.START) add("START")
            if ((gravity and Gravity.END) == Gravity.END) add("END")
        }
        return if (parts.isEmpty()) "0x${gravity.toString(16)}" else parts.joinToString(" | ")
    }

    fun recordServiceHealth(health: OverlayServiceHealth, note: String? = null) {
        _snapshot.update { current ->
            current.copy(
                serviceHealth = health,
                eventLog = appendLog(current.eventLog, "Service -> ${health.label}${note?.let { " ($it)" }.orEmpty()}")
            )
        }
    }

    fun recordDetectedCutoutRect(rectDescription: String) {
        _snapshot.update { current ->
            if (current.detectedCutoutRect == rectDescription) current
            else current.copy(detectedCutoutRect = rectDescription)
        }
    }

    fun recordWindowState(
        mode: OverlayMode,
        widthPx: Int,
        heightPx: Int,
        density: Float,
        x: Int,
        y: Int,
        gravity: Int,
        flags: Int,
        rootAlpha: Float
    ) {
        val safeDensity = density.coerceAtLeast(1f)
        val widthDp = if (widthPx > 0) widthPx / safeDensity else widthPx.toFloat()
        val heightDp = if (heightPx > 0) heightPx / safeDensity else heightPx.toFloat()
        _snapshot.update { current ->
            current.copy(
                currentUiState = mode,
                windowWidthPx = widthPx,
                windowHeightPx = heightPx,
                windowWidthDp = widthDp,
                windowHeightDp = heightDp,
                windowX = x,
                windowY = y,
                gravityLabel = decodeGravity(gravity),
                rootAlpha = rootAlpha,
                windowFlags = flags,
                decodedFlags = decodeWindowFlags(flags)
            )
        }
    }

    fun recordRootAlpha(alpha: Float) {
        _snapshot.update { it.copy(rootAlpha = alpha) }
    }

    fun recordBackdropBackend(backendLabel: String) {
        _snapshot.update { current ->
            if (current.backdropBackend == backendLabel) {
                current
            } else {
                current.copy(
                    backdropBackend = backendLabel,
                    eventLog = appendLog(current.eventLog, "Backdrop -> $backendLabel")
                )
            }
        }
    }

    fun recordShaderStatus(status: String, isFallback: Boolean) {
        _snapshot.update { current ->
            if (current.shaderStatus == status && current.isShaderFallbackActive == isFallback) {
                current
            } else {
                current.copy(
                    shaderStatus = status,
                    isShaderFallbackActive = isFallback,
                    eventLog = appendLog(current.eventLog, "Shader -> $status")
                )
            }
        }
    }

    fun recordMicStatus(active: Boolean, detail: String) {
        _snapshot.update { current ->
            if (current.isMicActive == active && current.micDetail == detail) {
                current
            } else {
                current.copy(
                    isMicActive = active,
                    micDetail = detail,
                    eventLog = appendLog(
                        current.eventLog,
                        "Mic -> ${if (active) "LISTENING" else "IDLE"} ($detail)"
                    )
                )
            }
        }
    }

    fun recordException(source: String, throwable: Throwable) {
        val summary = "$source: ${throwable.javaClass.simpleName}: ${throwable.message ?: "unknown"}"
        _snapshot.update { current ->
            current.copy(
                lastException = summary,
                eventLog = appendLog(current.eventLog, "ERR $summary")
            )
        }
    }

    fun recordEvent(message: String) {
        _snapshot.update { current ->
            current.copy(eventLog = appendLog(current.eventLog, message))
        }
    }

    fun clearLastException() {
        _snapshot.update { current ->
            current.copy(
                lastException = "None",
                eventLog = appendLog(current.eventLog, "Diagnostics cleared / Force Reset")
            )
        }
    }

    private fun appendLog(existing: List<String>, message: String): List<String> {
        val stamp = runCatching {
            SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        }.getOrDefault("--:--:--")
        val next = existing + "[$stamp] $message"
        return if (next.size > MAX_LOG_ENTRIES) next.takeLast(MAX_LOG_ENTRIES) else next
    }
}
