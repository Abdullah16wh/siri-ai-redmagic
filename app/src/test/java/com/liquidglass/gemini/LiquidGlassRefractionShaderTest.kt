package com.liquidglass.gemini

import com.liquidglass.gemini.model.OverlayGeometryConfig
import com.liquidglass.gemini.shader.LiquidGlassRefractionConfig
import com.liquidglass.gemini.shader.LiquidGlassRefractionUniforms
import com.liquidglass.gemini.shader.toRefractionConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LiquidGlassRefractionShaderTest {

    private fun readAgslFile(): String {
        val candidates = listOf(
            File("src/main/res/raw/liquid_glass_refraction.agsl"),
            File("app/src/main/res/raw/liquid_glass_refraction.agsl")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate liquid_glass_refraction.agsl from cwd=${File(".").absolutePath}")
        return file.readText(Charsets.UTF_8)
    }

    @Test
    fun agslFile_declaresConfigurableRefractionIndicesAndWaveFrequencyUniformsWithoutLoops() {
        val src = readAgslFile()
        val uniformRegex = Regex("""uniform\s+\w+\s+(\w+)\s*;""")
        val declaredUniforms = uniformRegex.findAll(src).map { it.groupValues[1] }.toSet()

        assertEquals(
            "AGSL uniform declarations must stay in sync with LiquidGlassRefractionUniforms.ALL_UNIFORMS",
            LiquidGlassRefractionUniforms.ALL_UNIFORMS.toSet(),
            declaredUniforms
        )
        for (uniformName in declaredUniforms) {
            val occurrences = Regex("""\b$uniformName\b""").findAll(src).count()
            assertTrue(
                "Uniform '$uniformName' must be referenced beyond its declaration",
                occurrences >= 2
            )
        }

        assertTrue(src.contains("content.eval("))
        assertTrue(src.contains("half4 main(float2 fragCoord)"))
        assertTrue(src.contains("refract(float3(0.0, 0.0, -1.0)"))
        assertTrue(src.contains("schlickFresnel("))
        assertTrue(src.contains("evalLiquidWaveNormal("))
        assertTrue(src.contains("resolveChannelIors("))

        assertFalse("AGSL shader must remain loop-free for SD888/Dimensity 1200/HyperOS 1", src.contains("for ("))
        assertFalse(src.contains("sampler2D"))
        assertFalse(src.contains("gl_FragCoord"))
        assertFalse(src.contains("texture2D"))
    }

    @Test
    fun configFromCauchy_computesMonotonicRgbRefractionIndices() {
        val zeroDisp = LiquidGlassRefractionConfig.fromCauchy(
            refractionIndex = 1.50f,
            dispersionIntensity = 0f
        )
        assertEquals(1.50f, zeroDisp.iorRed, 0.0001f)
        assertEquals(1.50f, zeroDisp.iorGreen, 0.0001f)
        assertEquals(1.50f, zeroDisp.iorBlue, 0.0001f)

        val prism = LiquidGlassRefractionConfig.fromCauchy(
            refractionIndex = 1.52f,
            dispersionIntensity = 1.6f
        )
        assertTrue("Red IOR must be lower than green IOR", prism.iorRed < prism.iorGreen)
        assertTrue("Green IOR must be lower than blue IOR", prism.iorGreen < prism.iorBlue)
    }

    @Test
    fun configClamped_boundsOutOfRangeRefractionAndWaveParameters() {
        val clamped = LiquidGlassRefractionConfig(
            refractionIndex = 5.0f,
            iorRed = 0.2f,
            iorGreen = 9.0f,
            iorBlue = 4.0f,
            waveFrequency = 2.5f,
            waveSpeed = -3.0f,
            waveAmplitude = 1.0f,
            edgeRefractionThicknessPx = 200f,
            waveVisibility = 1.5f
        ).clamped()

        assertEquals(LiquidGlassRefractionUniforms.MAX_IOR, clamped.refractionIndex, 0.0001f)
        assertEquals(LiquidGlassRefractionUniforms.MIN_IOR, clamped.iorRed, 0.0001f)
        assertEquals(LiquidGlassRefractionUniforms.MAX_CHANNEL_IOR, clamped.iorGreen, 0.0001f)
        assertEquals(LiquidGlassRefractionUniforms.MAX_CHANNEL_IOR, clamped.iorBlue, 0.0001f)
        assertEquals(LiquidGlassRefractionUniforms.MAX_WAVE_FREQUENCY, clamped.waveFrequency, 0.0001f)
        assertEquals(LiquidGlassRefractionUniforms.MIN_WAVE_SPEED, clamped.waveSpeed, 0.0001f)
        assertEquals(LiquidGlassRefractionUniforms.MAX_WAVE_AMPLITUDE, clamped.waveAmplitude, 0.0001f)
        assertEquals(LiquidGlassRefractionUniforms.MAX_THICKNESS_PX, clamped.edgeRefractionThicknessPx, 0.0001f)
        assertEquals(1.0f, clamped.waveVisibility, 0.0001f)
    }

    @Test
    fun typedQuietPreset_disablesWavesCompletely() {
        assertEquals(0f, LiquidGlassRefractionConfig.TypedQuiet.waveVisibility, 0.0001f)
        assertEquals(0f, LiquidGlassRefractionConfig.TypedQuiet.waveAmplitude, 0.0001f)
        assertEquals(0f, LiquidGlassRefractionConfig.TypedQuiet.voiceEnergy, 0.0001f)
    }

    @Test
    fun overlayGeometryConfig_rewiresIntoLiquidGlassRefractionConfig() {
        val geometry = OverlayGeometryConfig(
            refractionIndex = 1.56f,
            dispersionIntensity = 1.40f,
            refractionIntensity = 1.30f,
            audioRefractionMultiplier = 1.50f,
            waveFrequency = 0.085f,
            waveSpeed = 2.80f,
            waveAmplitude = 0.060f
        )

        val config = geometry.toRefractionConfig(
            waveVisibility = 0.0f,
            voiceEnergy = 0.40f
        )
        assertEquals(1.56f, config.refractionIndex, 0.0001f)
        assertEquals(1.40f, config.dispersionIntensity, 0.0001f)
        assertEquals(1.30f, config.refractionIntensity, 0.0001f)
        assertEquals(0.085f, config.waveFrequency, 0.0001f)
        assertEquals(2.80f, config.waveSpeed, 0.0001f)
        assertEquals(0.060f, config.waveAmplitude, 0.0001f)
        assertEquals(0.0f, config.waveVisibility, 0.0001f)
        assertEquals(0.60f, config.voiceEnergy, 0.0001f)
        assertTrue(config.iorRed < config.iorGreen && config.iorGreen < config.iorBlue)
    }
}
