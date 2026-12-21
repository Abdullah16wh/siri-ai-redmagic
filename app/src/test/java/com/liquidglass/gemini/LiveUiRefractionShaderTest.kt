package com.liquidglass.gemini

import com.liquidglass.gemini.shader.LiveLensShape
import com.liquidglass.gemini.shader.LiveUiRefractionMath
import com.liquidglass.gemini.shader.LiveUiRefractionShader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LiveUiRefractionShaderTest {

    @Test
    fun agslShaderSource_declaresAndroid13RenderEffectContentShaderAndOptics() {
        val src = LiveUiRefractionShader.LIVE_UI_REFRACTION_AGSL

        assertTrue(src.contains("uniform shader ${LiveUiRefractionShader.CONTENT_UNIFORM};"))
        assertTrue(src.contains("content.eval("))
        assertTrue(src.contains("half4 main(float2 fragCoord)"))
        assertTrue(src.contains("refract(float3(0.0, 0.0, -1.0)"))
        assertTrue(src.contains("evalCauchyIor("))
        assertTrue(src.contains("schlickFresnel("))
        assertTrue(src.contains("sampleFrosted("))
        assertTrue(src.contains("evalRippleDisplacement("))

        // Must strictly use AGSL (no legacy OpenGL ES GLSL tokens)
        assertFalse(src.contains("sampler2D"))
        assertFalse(src.contains("gl_FragCoord"))
        assertFalse(src.contains("texture2D"))
    }

    @Test
    fun agslShaderSource_everyDeclaredUniformIsReferencedInBody() {
        val src = LiveUiRefractionShader.LIVE_UI_REFRACTION_AGSL
        val uniformRegex = Regex("""uniform\s+\w+\s+(\w+)\s*;""")
        val declaredUniforms = uniformRegex.findAll(src).map { it.groupValues[1] }.toList()

        assertTrue("Expected at least 15 AGSL uniforms", declaredUniforms.size >= 15)
        for (uniformName in declaredUniforms) {
            val occurrences = Regex("""\b$uniformName\b""").findAll(src).count()
            assertTrue(
                "Uniform '$uniformName' must be used in AGSL code beyond its declaration",
                occurrences >= 2
            )
        }
    }

    @Test
    fun lightweightAgslShaderSource_declaresMatchingUniformsAndOpticsWithoutLoops() {
        val fullSrc = LiveUiRefractionShader.LIVE_UI_REFRACTION_AGSL
        val lightSrc = LiveUiRefractionShader.LIVE_UI_REFRACTION_LIGHTWEIGHT_AGSL
        val uniformRegex = Regex("""uniform\s+\w+\s+(\w+)\s*;""")

        val fullUniforms = uniformRegex.findAll(fullSrc).map { it.groupValues[1] }.toList()
        val lightUniforms = uniformRegex.findAll(lightSrc).map { it.groupValues[1] }.toList()

        assertEquals(
            "Lightweight live-UI shader must match full shader uniform signature",
            fullUniforms.toSet(),
            lightUniforms.toSet()
        )
        for (uniformName in lightUniforms) {
            val occurrences = Regex("""\b$uniformName\b""").findAll(lightSrc).count()
            assertTrue(
                "Uniform '$uniformName' must be used in lightweight AGSL code beyond its declaration",
                occurrences >= 2
            )
        }

        assertTrue(lightSrc.contains("uniform shader ${LiveUiRefractionShader.CONTENT_UNIFORM};"))
        assertTrue(lightSrc.contains("content.eval("))
        assertTrue(lightSrc.contains("half4 main(float2 fragCoord)"))
        assertTrue(lightSrc.contains("refract(float3(0.0, 0.0, -1.0)"))
        assertTrue(lightSrc.contains("evalCauchyIorFast("))
        assertTrue(lightSrc.contains("schlickFresnelFast("))
        assertTrue(lightSrc.contains("sampleFrostedFast("))
        assertTrue(lightSrc.contains("evalRippleFast("))

        assertFalse("Lightweight shader must not contain heavy for-loops", lightSrc.contains("for ("))
        assertFalse(lightSrc.contains("sampler2D"))
        assertFalse(lightSrc.contains("gl_FragCoord"))
        assertFalse(lightSrc.contains("texture2D"))
    }

    @Test
    fun sdRoundBox_matchesExpectedSignedDistances() {
        val halfW = 100f
        val halfH = 60f
        val r = 24f

        // Center is strictly inside
        assertTrue(LiveUiRefractionMath.sdRoundBox(0f, 0f, halfW, halfH, r) < 0f)
        // Midpoint of right edge lies on boundary (sdf == 0)
        assertEquals(0f, LiveUiRefractionMath.sdRoundBox(halfW, 0f, halfW, halfH, r), 0.001f)
        // Midpoint of bottom edge lies on boundary (sdf == 0)
        assertEquals(0f, LiveUiRefractionMath.sdRoundBox(0f, halfH, halfW, halfH, r), 0.001f)
        // Sharp corner (halfW, halfH) is strictly outside a rounded box with r > 0
        assertTrue(LiveUiRefractionMath.sdRoundBox(halfW, halfH, halfW, halfH, r) > 0f)
        // Far exterior point is positive
        assertEquals(50f, LiveUiRefractionMath.sdRoundBox(halfW + 50f, 0f, halfW, halfH, r), 0.01f)
    }

    @Test
    fun clampLensCenter_keepsLensWithinContainerMargins() {
        val (clampedLeft, clampedTop) = LiveUiRefractionMath.clampLensCenter(
            desiredX = -200f,
            desiredY = -100f,
            halfWidth = 100f,
            halfHeight = 50f,
            containerWidth = 1080f,
            containerHeight = 2400f,
            marginPx = 12f
        )
        assertEquals(112f, clampedLeft, 0.01f)
        assertEquals(62f, clampedTop, 0.01f)

        val (clampedRight, clampedBottom) = LiveUiRefractionMath.clampLensCenter(
            desiredX = 2000f,
            desiredY = 3000f,
            halfWidth = 100f,
            halfHeight = 50f,
            containerWidth = 1080f,
            containerHeight = 2400f,
            marginPx = 12f
        )
        assertEquals(968f, clampedRight, 0.01f)
        assertEquals(2338f, clampedBottom, 0.01f)
    }

    @Test
    fun snellRefractionAndCauchyDispersion_behaveMonotonically() {
        val lowIor = LiveUiRefractionMath.computeSnellLensOffsetPx(
            edgeProximity = 0.85f,
            refractionIndex = 1.25f,
            refractionIntensity = 1.0f
        )
        val highIor = LiveUiRefractionMath.computeSnellLensOffsetPx(
            edgeProximity = 0.85f,
            refractionIndex = 1.85f,
            refractionIntensity = 1.0f
        )
        assertTrue("Higher IOR should increase optical bend", highIor > lowIor)

        val zeroMult = LiveUiRefractionMath.computeSnellLensOffsetPx(
            edgeProximity = 0.85f,
            refractionIndex = 1.55f,
            refractionIntensity = 0f
        )
        assertEquals(0f, zeroMult, 0.0001f)

        val noDisp = LiveUiRefractionMath.computeChromaticSplitPx(
            edgeProximity = 0.90f,
            refractionIndex = 1.52f,
            dispersionIntensity = 0.0f,
            refractionIntensity = 1.2f
        )
        val highDisp = LiveUiRefractionMath.computeChromaticSplitPx(
            edgeProximity = 0.90f,
            refractionIndex = 1.52f,
            dispersionIntensity = 2.0f,
            refractionIntensity = 1.2f
        )
        assertEquals(0f, noDisp, 0.0001f)
        assertTrue("Positive dispersion must split red and blue wavelengths", highDisp > 0.25f)
    }

    @Test
    fun gyroscopeParallaxShift_tracksTiltDirectionAndDepth() {
        val (zeroX, zeroY) = LiveUiRefractionMath.computeParallaxShiftPx(
            tiltX = 0.6f,
            tiltY = -0.4f,
            parallaxDepth = 0f,
            refractionIntensity = 1.2f
        )
        assertEquals(0f, zeroX, 0.0001f)
        assertEquals(0f, zeroY, 0.0001f)

        val (dx, dy) = LiveUiRefractionMath.computeParallaxShiftPx(
            tiltX = 0.75f,
            tiltY = -0.50f,
            parallaxDepth = 1.25f,
            refractionIntensity = 1.2f
        )
        assertTrue(dx > 0f)
        assertTrue(dy < 0f)
        assertTrue(abs(dx) > abs(dy))
    }

    @Test
    fun lensShapePresets_haveValidPositiveDimensions() {
        for (shape in LiveLensShape.entries) {
            assertTrue(shape.widthDp > 0f)
            assertTrue(shape.heightDp > 0f)
            assertTrue(shape.cornerRadiusDp > 0f)
        }
    }
}
