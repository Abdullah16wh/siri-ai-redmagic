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
        assertTrue("Full shader must declare causticPosition uniform", full.contains("uniform float causticPosition;"))
        assertTrue("Lightweight shader must declare causticPosition uniform", lite.contains("uniform float causticPosition;"))
        assertTrue("Full shader must declare topMaskOpacity uniform", full.contains("uniform float topMaskOpacity;"))
        assertTrue("Lightweight shader must declare topMaskOpacity uniform", lite.contains("uniform float topMaskOpacity;"))
        assertTrue("Full shader must declare lowerScrimDarkness uniform", full.contains("uniform float lowerScrimDarkness;"))
        assertTrue("Lightweight shader must declare lowerScrimDarkness uniform", lite.contains("uniform float lowerScrimDarkness;"))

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

    @Test
    fun `AGSL shaders contain zero Mali-G78 NaN-prone pow calls on zero or negative bases`() {
        val sources = listOf(
            "AGSL_SOURCE" to LiquidGlassShader.AGSL_SOURCE,
            "AGSL_LIGHTWEIGHT_SOURCE" to LiquidGlassShader.AGSL_LIGHTWEIGHT_SOURCE
        )
        val unsafeZeroPowRegex = Regex("""pow\(\s*max\([^)]*,\s*0\.0\s*\)""")
        for ((name, src) in sources) {
            assertFalse("$name must not call pow(max(..., 0.0), ...)", unsafeZeroPowRegex.containsMatchIn(src))
            assertFalse("$name must not call pow(max(c, float3(0.0))", src.contains("pow(max(c, float3(0.0))"))
            assertFalse("$name must not call pow(clamp(c, float3(0.0)", src.contains("pow(clamp(c, float3(0.0)"))
            assertFalse("$name must not call pow((insideDepth", src.contains("pow((insideDepth"))
        }
    }

    @Test
    fun `AGSL shaders define pill-crowned composite SDF uniforms and smooth-union droplet silhouette`() {
        val full = LiquidGlassShader.AGSL_SOURCE
        val lite = LiquidGlassShader.AGSL_LIGHTWEIGHT_SOURCE
        val requiredUniforms = listOf(
            "uniform float uDensity;",
            "uniform float uPillWidth;",
            "uniform float uPillHeight;",
            "uniform float uCircleRadius;",
            "uniform float uCircleCenterY;",
            "uniform float uSmoothBlendK;",
            "uniform float uCausticStrength;"
        )
        for (uniform in requiredUniforms) {
            assertTrue("Full shader must declare $uniform", full.contains(uniform))
            assertTrue("Lightweight shader must declare $uniform", lite.contains(uniform))
        }
        assertTrue("Full shader must define smin smooth-union", full.contains("float smin("))
        assertTrue("Lightweight shader must define sminFast smooth-union", lite.contains("float sminFast("))
        assertTrue("Full shader must define sdCircle", full.contains("float sdCircle("))
        assertTrue("Lightweight shader must define sdCircleFast", lite.contains("float sdCircleFast("))
        assertTrue("Full shader must evaluate composite pill-orb SDF", full.contains("evalPillOrbSdfDp"))
        assertTrue("Lightweight shader must evaluate composite pill-orb SDF", lite.contains("evalPillOrbSdfDpFast"))
    }

    @Test
    fun `FullPageAssistantFormatter parses headings bold italic and inline code cleanly`() {
        val segments = com.liquidglass.gemini.ui.FullPageAssistantFormatter.parseRichSegments(
            "Use **LiquidGlass** with *AGSL* and `RuntimeShader`"
        )
        assertTrue(segments.any { it.text == "LiquidGlass" && it.isBold })
        assertTrue(segments.any { it.text == "AGSL" && it.isItalic })
        assertTrue(segments.any { it.text == "RuntimeShader" && it.isCode })
    }

    @Test
    fun `AGSL shaders define luminous Siri waves and lower droplet lens pocket without duplicate declarations`() {
        val sources = listOf(
            "AGSL_SOURCE" to LiquidGlassShader.AGSL_SOURCE,
            "AGSL_LIGHTWEIGHT_SOURCE" to LiquidGlassShader.AGSL_LIGHTWEIGHT_SOURCE
        )
        for ((name, src) in sources) {
            assertTrue("$name must render equator siriRainbowWave", src.contains("siriRainbowWave"))
            assertTrue("$name must render curved lower crystal pocketLip", src.contains("pocketLip"))
            assertFalse("$name must not contain placeholder identifiers", src.contains("placeholder"))
            val horizonCount = Regex("""float\s+horizonCurve\s*=""").findAll(src).count()
            assertEquals("$name must declare horizonCurve exactly once", 1, horizonCount)
        }
    }
}

