package com.liquidglass.gemini

import android.view.WindowManager
import com.liquidglass.gemini.live.BidirectionalAudioPipeline
import com.liquidglass.gemini.model.OverlayMode
import com.liquidglass.gemini.model.OverlayRuntimeBus
import com.liquidglass.gemini.model.VoiceSessionState
import com.liquidglass.gemini.system.OverlayDiagnostics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayRecoveryDiagnosticsTest {

    @Test
    fun `computeOrbWindowSpec enforces S21 FE 100dp window and below-cutout placement`() {
        // Samsung Galaxy S21 FE 5G: density ~3.0 (407-411dp width), punch-hole safeInsetTop ~108px (36dp)
        val spec = OverlayDiagnostics.computeOrbWindowSpec(
            orbSizeDp = 60f,
            offsetXdp = 0f,
            offsetBelowCutoutDp = 8f,
            safeInsetTopPx = 0, // force fallback 36dp
            density = 3.0f
        )

        assertEquals(60f, spec.orbDiameterDp, 0.01f)
        assertEquals(20f, spec.glowPaddingDp, 0.01f)
        assertEquals(100f, spec.windowWidthDp, 0.01f)
        assertEquals(100f, spec.windowHeightDp, 0.01f)
        assertEquals(300, spec.windowWidthPx)
        assertEquals(300, spec.windowHeightPx)
        // Fallback 36dp (108px) + 8dp below cutout (24px) = 132px strictly below camera cutout
        assertEquals(108, spec.safeInsetTopPx)
        assertEquals(132, spec.yOffsetPx)
        assertEquals(0, spec.xOffsetPx)
    }

    @Test
    fun `computeOrbWindowSpec clamps tiny or huge orb diameters to 52-64dp fail-safe range`() {
        val tinySpec = OverlayDiagnostics.computeOrbWindowSpec(
            orbSizeDp = 8f,
            offsetBelowCutoutDp = -20f,
            safeInsetTopPx = 120,
            density = 3.0f
        )
        assertEquals(52f, tinySpec.orbDiameterDp, 0.01f)
        assertEquals(92f, tinySpec.windowWidthDp, 0.01f)
        assertEquals(276, tinySpec.windowWidthPx)
        assertTrue(tinySpec.yOffsetPx > 120)

        val hugeSpec = OverlayDiagnostics.computeOrbWindowSpec(
            orbSizeDp = 140f,
            safeInsetTopPx = 100,
            density = 3.0f
        )
        assertEquals(64f, hugeSpec.orbDiameterDp, 0.01f)
        assertEquals(104f, hugeSpec.windowWidthDp, 0.01f)
    }

    @Test
    fun `decodeWindowFlags prints readable flag names without FLAG_NOT_TOUCHABLE`() {
        val safeOrbFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        val decoded = OverlayDiagnostics.decodeWindowFlags(safeOrbFlags)

        assertTrue(decoded.contains("NOT_FOCUSABLE"))
        assertTrue(decoded.contains("NOT_TOUCH_MODAL"))
        assertTrue(decoded.contains("HW_ACCEL"))
        assertFalse(decoded.contains("NOT_TOUCHABLE"))
    }

    @Test
    fun `OverlayRuntimeBus forceResetOrb restores safe defaults and bumps epoch`() {
        val epochBefore = OverlayRuntimeBus.forceResetEpoch.value
        OverlayRuntimeBus.update {
            it.copy(
                mode = OverlayMode.ASK_BAR,
                voiceState = VoiceSessionState.LISTENING,
                isSuppressedByForegroundGemini = true,
                geometry = it.geometry.copy(offsetX = 48f, orbSizeDp = 52f, offsetBelowCutoutDp = 40f)
            )
        }

        OverlayRuntimeBus.requestForceResetOrb()
        val after = OverlayRuntimeBus.state.value

        assertEquals(epochBefore + 1L, OverlayRuntimeBus.forceResetEpoch.value)
        assertEquals(OverlayMode.COMPACT_DROPLET, after.mode)
        assertEquals(VoiceSessionState.IDLE, after.voiceState)
        assertFalse(after.isSuppressedByForegroundGemini)
        assertEquals(0f, after.geometry.offsetX, 0.01f)
        assertEquals(60f, after.geometry.orbSizeDp, 0.01f)
        assertEquals(8f, after.geometry.offsetBelowCutoutDp, 0.01f)
    }

    @Test
    fun `OverlayDiagnostics records and clears exceptions and formats clipboard log`() {
        OverlayDiagnostics.recordException("TestSource", IllegalStateException("Synthetic fault"))
        val snapWithErr = OverlayDiagnostics.snapshot.value
        assertTrue(snapWithErr.lastException.contains("Synthetic fault"))
        assertTrue(snapWithErr.formatForClipboard().contains("Synthetic fault"))

        OverlayDiagnostics.clearLastException()
        assertEquals("None", OverlayDiagnostics.snapshot.value.lastException)
    }

    @Test
    fun `BidirectionalAudioPipeline enforces 12-second silence auto-release timeout`() {
        assertEquals(12_000L, BidirectionalAudioPipeline.SILENCE_TIMEOUT_MS)
    }
}
