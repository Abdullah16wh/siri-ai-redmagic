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
    fun `computeOrbWindowSpec enforces S21 FE 112x118dp camera-covering orb inside 156x156dp window`() {
        // Samsung Galaxy S21 FE 5G: density ~3.0, punch-hole camera sits in top ~36dp (108px)
        val spec = OverlayDiagnostics.computeOrbWindowSpec(
            orbSizeDp = 112f,
            orbCrownHeightDp = 6f,
            offsetXdp = 0f,
            orbTopOffsetDp = 0f,
            safeInsetTopPx = 0, // fallback 36dp
            density = 3.0f
        )

        assertEquals(112f, spec.orbWidthDp, 0.01f)
        assertEquals(118f, spec.orbHeightDp, 0.01f)
        assertEquals(112f, spec.orbDiameterDp, 0.01f)
        assertEquals(22f, spec.glowPaddingDp, 0.01f)
        assertEquals(156f, spec.windowWidthDp, 0.01f)
        assertEquals(156f, spec.windowHeightDp, 0.01f)
        assertEquals(468, spec.windowWidthPx)
        assertEquals(468, spec.windowHeightPx)
        assertEquals(108, spec.safeInsetTopPx)
        // Top halo is 4dp -> yOffsetPx = (0dp - 4dp) * 3.0 = -12px so dark crown starts flush at y = 0px
        assertEquals(-12, spec.yOffsetPx)
        assertEquals(0, spec.xOffsetPx)
    }

    @Test
    fun `computeOrbWindowSpec clamps orb size crown and offsets to safe bounds`() {
        val tinySpec = OverlayDiagnostics.computeOrbWindowSpec(
            orbSizeDp = 12f,
            orbCrownHeightDp = -10f,
            offsetXdp = -80f,
            orbTopOffsetDp = -90f,
            safeInsetTopPx = 120,
            density = 3.0f
        )
        assertEquals(80f, tinySpec.orbWidthDp, 0.01f)
        assertEquals(80f, tinySpec.orbHeightDp, 0.01f)
        assertEquals(124f, tinySpec.windowWidthDp, 0.01f)
        assertEquals(372, tinySpec.windowWidthPx)
        assertEquals(-24f, tinySpec.orbTopOffsetDp, 0.01f)
        assertEquals(-72, tinySpec.xOffsetPx)

        val hugeSpec = OverlayDiagnostics.computeOrbWindowSpec(
            orbSizeDp = 240f,
            orbCrownHeightDp = 50f,
            offsetXdp = 80f,
            orbTopOffsetDp = 120f,
            safeInsetTopPx = 100,
            density = 3.0f
        )
        assertEquals(140f, hugeSpec.orbWidthDp, 0.01f)
        assertEquals(164f, hugeSpec.orbHeightDp, 0.01f)
        assertEquals(184f, hugeSpec.windowWidthDp, 0.01f)
        assertEquals(48f, hugeSpec.orbTopOffsetDp, 0.01f)
        assertEquals(72, hugeSpec.xOffsetPx)
    }

    @Test
    fun `decodeWindowFlags prints NO_LIMITS and BLUR_BEHIND without FLAG_NOT_TOUCHABLE`() {
        val safeOrbFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_BLUR_BEHIND or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        val decoded = OverlayDiagnostics.decodeWindowFlags(safeOrbFlags)

        assertTrue(decoded.contains("NOT_FOCUSABLE"))
        assertTrue(decoded.contains("NOT_TOUCH_MODAL"))
        assertTrue(decoded.contains("IN_SCREEN"))
        assertTrue(decoded.contains("NO_LIMITS"))
        assertTrue(decoded.contains("BLUR_BEHIND"))
        assertTrue(decoded.contains("HW_ACCEL"))
        assertFalse(decoded.contains("NOT_TOUCHABLE"))
    }

    @Test
    fun `OverlayRuntimeBus forceResetOrb restores 112x118dp at y=0 and bumps epoch`() {
        val epochBefore = OverlayRuntimeBus.forceResetEpoch.value
        OverlayRuntimeBus.update {
            it.copy(
                mode = OverlayMode.ASK_BAR,
                voiceState = VoiceSessionState.LISTENING,
                isSuppressedByForegroundGemini = true,
                overlayMasterEnabled = false,
                geometry = it.geometry.copy(
                    offsetX = 24f,
                    orbSizeDp = 84f,
                    orbCrownHeightDp = 18f,
                    orbTopOffsetDp = 32f
                )
            )
        }

        OverlayRuntimeBus.requestForceResetOrb()
        val after = OverlayRuntimeBus.state.value

        assertEquals(epochBefore + 1L, OverlayRuntimeBus.forceResetEpoch.value)
        assertEquals(OverlayMode.COMPACT_DROPLET, after.mode)
        assertEquals(VoiceSessionState.IDLE, after.voiceState)
        assertFalse(after.isSuppressedByForegroundGemini)
        assertTrue(after.overlayMasterEnabled)
        assertEquals(0f, after.geometry.offsetX, 0.01f)
        assertEquals(112f, after.geometry.orbSizeDp, 0.01f)
        assertEquals(6f, after.geometry.orbCrownHeightDp, 0.01f)
        assertEquals(0f, after.geometry.orbTopOffsetDp, 0.01f)
        assertEquals(0.0f, after.geometry.causticPosition, 0.01f)
        assertEquals(0.98f, after.geometry.topMaskOpacity, 0.01f)
    }

    @Test
    fun `OverlayDiagnostics records detected cutout rect and clears exceptions`() {
        OverlayDiagnostics.recordDetectedCutoutRect("L504,T18,R576,B90 (36dp)")
        OverlayDiagnostics.recordException("TestSource", IllegalStateException("Synthetic fault"))
        val snapWithErr = OverlayDiagnostics.snapshot.value
        assertEquals("L504,T18,R576,B90 (36dp)", snapWithErr.detectedCutoutRect)
        assertTrue(snapWithErr.lastException.contains("Synthetic fault"))
        assertTrue(snapWithErr.formatForClipboard().contains("Cutout Rect: L504,T18,R576,B90 (36dp)"))
        assertTrue(snapWithErr.formatForClipboard().contains("Synthetic fault"))

        OverlayDiagnostics.clearLastException()
        assertEquals("None", OverlayDiagnostics.snapshot.value.lastException)
    }

    @Test
    fun `BidirectionalAudioPipeline enforces 12-second silence auto-release timeout`() {
        assertEquals(12_000L, BidirectionalAudioPipeline.SILENCE_TIMEOUT_MS)
    }
}
