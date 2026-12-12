package com.liquidglass.gemini

import androidx.compose.ui.geometry.Offset
import com.liquidglass.gemini.shader.ActiveRippleUniform
import com.liquidglass.gemini.shader.BackdropRippleShader
import com.liquidglass.gemini.shader.LiquidGlassShader
import com.liquidglass.gemini.shader.OpticalTouchRipple
import com.liquidglass.gemini.shader.TouchRippleController
import com.liquidglass.gemini.shader.TouchRippleMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchRippleTest {

    @Test
    fun evaluateRipple_computesEasedExpansionDecayAndExpiry() {
        val start = 1_000_000_000L
        val durationNanos = (TouchRippleMath.RIPPLE_DURATION_SEC * 1_000_000_000f).toLong()
        val ripple = OpticalTouchRipple(
            originX = 320f,
            originY = 480f,
            startTimeNanos = start,
            strength = 1.0f
        )

        val before = TouchRippleMath.evaluateRipple(ripple, start - 1_000L)
        assertEquals(ActiveRippleUniform.INACTIVE, before)

        val atStart = TouchRippleMath.evaluateRipple(ripple, start)
        assertEquals(320f, atStart.x, 0.01f)
        assertEquals(480f, atStart.y, 0.01f)
        assertEquals(0f, atStart.progress, 0.001f)
        assertEquals(1.0f, atStart.strength, 0.001f)

        val mid = TouchRippleMath.evaluateRipple(
            ripple = ripple,
            nowNanos = start + durationNanos / 2L,
            originOffsetX = 40f,
            originOffsetY = 80f
        )
        assertEquals(280f, mid.x, 0.01f)
        assertEquals(400f, mid.y, 0.01f)
        assertTrue(mid.progress > 0.5f && mid.progress < 1.0f)
        assertTrue(mid.strength > 0f && mid.strength < 1.0f)

        val expired = TouchRippleMath.evaluateRipple(ripple, start + durationNanos + 1_000L)
        assertEquals(ActiveRippleUniform.INACTIVE, expired)
    }

    @Test
    fun touchRippleController_rotatesTwoSlotsAndTracksActivity() {
        val controller = TouchRippleController()
        val t0 = 5_000_000_000L
        assertFalse(controller.hasActiveRipples(t0))

        controller.trigger(100f, 200f, strength = 1.0f, nowNanos = t0)
        assertEquals(1, controller.rippleEpoch)
        assertTrue(controller.hasActiveRipples(t0 + 10_000_000L))

        val t1 = t0 + 50_000_000L
        controller.trigger(300f, 400f, strength = 1.2f, nowNanos = t1)
        assertEquals(2, controller.rippleEpoch)

        val (first, second) = controller.sampleSlots(
            nowNanos = t1 + 10_000_000L,
            originOffset = Offset(10f, 20f)
        )
        assertEquals(90f, first.x, 0.01f)
        assertEquals(180f, first.y, 0.01f)
        assertEquals(290f, second.x, 0.01f)
        assertEquals(380f, second.y, 0.01f)
        assertTrue(first.strength > 0f)
        assertTrue(second.strength > 0f)

        // Third trigger overwrites slot0 cleanly while keeping slot1 active
        val t2 = t1 + 20_000_000L
        controller.trigger(500f, 600f, strength = 1.0f, nowNanos = t2)
        val (replacedFirst, keptSecond) = controller.sampleSlots(nowNanos = t2 + 1_000_000L)
        assertEquals(500f, replacedFirst.x, 0.01f)
        assertEquals(300f, keptSecond.x, 0.01f)

        val afterAllExpired = t2 + 2_000_000_000L
        assertFalse(controller.hasActiveRipples(afterAllExpired))
    }

    @Test
    fun agslShaders_declareTouchRippleUniformsAndDistortionFunctions() {
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("uniform float4 ripple0;"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("uniform float4 ripple1;"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("evalTouchRipple("))

        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("uniform float4 ripple0;"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("uniform float4 ripple1;"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("evalPhotoTouchRipple("))

        assertTrue(BackdropRippleShader.BACKDROP_RIPPLE_AGSL.contains("uniform float4 ripple0;"))
        assertTrue(BackdropRippleShader.BACKDROP_RIPPLE_AGSL.contains("uniform float4 ripple1;"))
        assertTrue(BackdropRippleShader.BACKDROP_RIPPLE_AGSL.contains("evalBackdropRipple("))
    }
}
