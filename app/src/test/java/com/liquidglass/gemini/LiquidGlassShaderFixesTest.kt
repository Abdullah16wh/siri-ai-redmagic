package com.liquidglass.gemini

import com.liquidglass.gemini.shader.BackdropBlurProcessor
import com.liquidglass.gemini.shader.LiquidGlassShader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassShaderFixesTest {

    @Test
    fun `both full and lightweight AGSL shaders declare orbFactor and gate rainbow caustic emission`() {
        val full = LiquidGlassShader.AGSL_SOURCE
        val lite = LiquidGlassShader.AGSL_LIGHTWEIGHT_SOURCE

        assertTrue("Full shader must declare orbFactor uniform", full.contains("uniform float orbFactor;"))
        assertTrue("Lightweight shader must declare orbFactor uniform", lite.contains("uniform float orbFactor;"))

        assertTrue("Full shader must gate rainbow wave by orbWeightSq", full.contains("orbWeightSq"))
        assertTrue("Lightweight shader must gate rainbow wave by orbWeightSq", lite.contains("orbWeightSq"))

        assertTrue("Full shader must clamp backdrop UV safely", full.contains("clamp(coord, float2(1.0), safeMax)"))
        assertTrue("Lightweight shader must clamp backdrop UV safely", lite.contains("clamp(fragCoord + shiftG, float2(1.0), resMax)"))

        assertTrue("Full shader must use linear-space tone helpers", full.contains("toLinearSrgb"))
        assertTrue("Lightweight shader must use linear-space tone helpers", lite.contains("toLinearFast"))

        assertFalse("Lightweight Mali-G78 shader must remain loop-free", lite.contains("for ("))
    }

    @Test
    fun `BackdropBlurProcessor downscales 1080x2340 S21 FE screen cleanly to ~0_25x`() {
        val (w, h) = BackdropBlurProcessor.computeDownscaledDimensions(1080, 2340)
        assertEquals(270, w)
        assertEquals(585, h)

        val (invalidW, invalidH) = BackdropBlurProcessor.computeDownscaledDimensions(0, -10)
        assertEquals(1, invalidW)
        assertEquals(1, invalidH)
    }
}
