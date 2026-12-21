package com.liquidglass.gemini

import androidx.compose.ui.geometry.Offset
import com.liquidglass.gemini.live.AudioSpectrumAnalyzer
import com.liquidglass.gemini.model.OverlayGeometryConfig
import com.liquidglass.gemini.shader.BackdropRippleShader
import com.liquidglass.gemini.shader.CauchyDispersionOptics
import com.liquidglass.gemini.shader.LiquidGlassShader
import com.liquidglass.gemini.system.EnvironmentTiltMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassShaderTest {

    @Test
    fun geometryDefaults_haveValidOpticalFrostSpecularAndEnvBounds() {
        val defaults = OverlayGeometryConfig()
        assertEquals(0.36f, defaults.frostBlurIntensity, 0.001f)
        assertEquals(4.5f, defaults.gaussianScatter, 0.001f)
        assertEquals(1.05f, defaults.specularIntensity, 0.001f)
        assertEquals(0.90f, defaults.envReflectionIntensity, 0.001f)
        assertEquals(1.00f, defaults.parallaxDepth, 0.001f)
        assertEquals(1.00f, defaults.refractionIntensity, 0.001f)
        assertEquals(1.00f, defaults.audioRefractionMultiplier, 0.001f)
        assertEquals(0.042f, defaults.waveFrequency, 0.001f)
        assertEquals(1.65f, defaults.waveSpeed, 0.001f)
        assertEquals(0.032f, defaults.waveAmplitude, 0.001f)
        assertTrue(defaults.frostBlurIntensity in 0.0f..1.0f)
        assertTrue(defaults.gaussianScatter in 0.0f..18.0f)
        assertTrue(defaults.specularIntensity in 0.0f..2.0f)
        assertTrue(defaults.envReflectionIntensity in 0.0f..2.0f)
        assertTrue(defaults.parallaxDepth in 0.0f..2.0f)
        assertTrue(defaults.refractionIntensity in 0.0f..2.5f)
        assertTrue(defaults.audioRefractionMultiplier in 0.0f..2.5f)
        assertTrue(defaults.waveFrequency in 0.0f..0.25f)
        assertTrue(defaults.waveSpeed in 0.0f..8.0f)
        assertTrue(defaults.waveAmplitude in 0.0f..0.25f)
    }

    @Test
    fun agslShaders_declarePhysicalCauchyDispersionAndSpectralChannels() {
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("uniform float frostBlurIntensity;"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("uniform float gaussianScatter;"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("sampleGaussianFrost("))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("uniform float specularIntensity;"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("uniform float envReflectionIntensity;"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("uniform float2 envTilt;"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("uniform float parallaxDepth;"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("uniform float refractionIntensity;"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("uniform float audioRefractionMultiplier;"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("audioRefrEnergy"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("parallaxShift"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("sampleEnvCubemap("))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("reflect(-viewVec, worldN)"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("evalCauchyIor("))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("evalDispersiveOffset("))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("schlickFresnelRgb"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("chromaticRimEdge"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("evalDynamicFresnelRim("))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("dynFresnelRim"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("pow(max(1.0 - ndv, 0.0001), 5.0)"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("uniform float4 spec0;"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("uniform float4 spec3;"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("sampleSpectrumBand("))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("evalAudioParticleField("))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("particleLum"))

        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("uniform float frostBlurIntensity;"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("uniform float gaussianScatter;"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("uniform float specularIntensity;"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("uniform float envReflectionIntensity;"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("uniform float2 envTilt;"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("uniform float parallaxDepth;"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("uniform float refractionIntensity;"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("uniform float audioRefractionMultiplier;"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("audioRefrEnergy"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("parallaxUvShift"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("samplePhotoEnvCubemap("))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("evalPhotoCauchyIor("))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("evalPhotoFresnelRim("))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("photoFresnelRimCol"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("pow(max(1.0 - ndv, 0.0001), 5.0)"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("uniform float4 spec0;"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("samplePhotoSpectrumBand("))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("evalPhotoParticleField("))

        assertTrue(BackdropRippleShader.BACKDROP_RIPPLE_AGSL.contains("evalRippleCauchyIor("))
        assertTrue(BackdropRippleShader.BACKDROP_RIPPLE_AGSL.contains("uniform float refractionIntensity;"))
    }

    @Test
    fun cauchyDispersionOptics_conservesRgbEnergyAndOrdersWavelengthsPhysically() {
        val channels = CauchyDispersionOptics.SEVEN_BAND_SPECTRUM
        assertEquals(7, channels.size)

        val sumR = channels.sumOf { it.weightR.toDouble() }.toFloat()
        val sumG = channels.sumOf { it.weightG.toDouble() }.toFloat()
        val sumB = channels.sumOf { it.weightB.toDouble() }.toFloat()
        assertEquals(1.0f, sumR, 0.001f)
        assertEquals(1.0f, sumG, 0.001f)
        assertEquals(1.0f, sumB, 0.001f)

        val nD = 1.46f
        val indices = channels.map { CauchyDispersionOptics.evaluateCauchyIor(nD, 1.0f, it.wavelengthUm) }
        for (i in 0 until indices.lastIndex) {
            assertTrue(
                "Expected monotonic IOR increase from longer to shorter wavelengths at step $i: $indices",
                indices[i] < indices[i + 1]
            )
        }

        // Verify asymmetric 1/lambda^2 dispersion: violet diverges more from n_d than red does
        val redShift = nD - indices.first()
        val violetShift = indices.last() - nD
        assertTrue("Expected violet Cauchy shift ($violetShift) > red shift ($redShift)", violetShift > redShift * 3.0f)

        // Higher dispersion lowers Abbe number and widens Snell edge separation at glass borders
        val abbeLowDisp = CauchyDispersionOptics.evaluateAbbeNumber(nD, 0.6f)
        val abbeHighDisp = CauchyDispersionOptics.evaluateAbbeNumber(nD, 2.0f)
        assertTrue(abbeHighDisp < abbeLowDisp)

        val edgeDispRed = CauchyDispersionOptics.snellDisplacementMagnitude(0.92f, indices.first(), 36f)
        val edgeDispViolet = CauchyDispersionOptics.snellDisplacementMagnitude(0.92f, indices.last(), 36f)
        assertTrue(
            "Expected stronger violet edge refraction ($edgeDispViolet) than red ($edgeDispRed)",
            edgeDispViolet > edgeDispRed
        )

        val f0Red = CauchyDispersionOptics.schlickF0(indices.first())
        val f0Violet = CauchyDispersionOptics.schlickF0(indices.last())
        assertTrue(f0Violet > f0Red)
    }

    @Test
    fun dynamicFresnelRimOptics_increasesAtGrazingAnglesAndHigherIor() {
        val nGlass = 1.46f
        val nDense = 1.85f

        val fresnelCenter = CauchyDispersionOptics.evalSchlickFresnel(ndv = 0.98f, ior = nGlass)
        val fresnelMid = CauchyDispersionOptics.evalSchlickFresnel(ndv = 0.50f, ior = nGlass)
        val fresnelGrazing = CauchyDispersionOptics.evalSchlickFresnel(ndv = 0.10f, ior = nGlass)

        assertTrue("Expected grazing Fresnel ($fresnelGrazing) > mid ($fresnelMid)", fresnelGrazing > fresnelMid)
        assertTrue("Expected mid Fresnel ($fresnelMid) > center ($fresnelCenter)", fresnelMid > fresnelCenter)
        assertTrue("Expected sharp grazing spike > 0.55, got $fresnelGrazing", fresnelGrazing > 0.55f)

        val fresnelHigherIor = CauchyDispersionOptics.evalSchlickFresnel(ndv = 0.50f, ior = nDense)
        assertTrue("Expected higher IOR to increase Fresnel reflectance", fresnelHigherIor > fresnelMid)

        val depthCenter = CauchyDispersionOptics.evalInternalDepthFresnel(ndv = 0.98f, ior = nGlass)
        val depthGrazing = CauchyDispersionOptics.evalInternalDepthFresnel(ndv = 0.10f, ior = nGlass)
        assertTrue("Expected internal depth reflection at grazing angle ($depthGrazing) > center ($depthCenter)", depthGrazing > depthCenter)

        val rimCenterAngle = CauchyDispersionOptics.evalViewingAngleRimLuminance(ndv = 0.98f, ior = nGlass, depthFromEdgePx = 1.0f)
        val rimGrazingAngle = CauchyDispersionOptics.evalViewingAngleRimLuminance(ndv = 0.10f, ior = nGlass, depthFromEdgePx = 1.0f)
        assertTrue("Expected grazing rim luminance ($rimGrazingAngle) > normal view ($rimCenterAngle)", rimGrazingAngle > rimCenterAngle * 3.0f)

        val rimEdge = CauchyDispersionOptics.evalViewingAngleRimLuminance(ndv = 0.15f, ior = nGlass, depthFromEdgePx = 0.8f)
        val rimDeepInterior = CauchyDispersionOptics.evalViewingAngleRimLuminance(ndv = 0.15f, ior = nGlass, depthFromEdgePx = 30.0f)
        assertTrue("Expected rim luminance near edge ($rimEdge) > deep interior ($rimDeepInterior)", rimEdge > rimDeepInterior * 10.0f)
    }

    @Test
    fun environmentTiltMath_normalizesAndSmoothsGravityAxes() {
        assertEquals(Offset.Zero, EnvironmentTiltMath.normalizeGravity(0f, 0f, 0f))

        val tilted = EnvironmentTiltMath.normalizeGravity(-4.905f, 9.81f, 0f)
        assertEquals(0.5f, tilted.x, 0.02f)
        assertEquals(0.55f, tilted.y, 0.02f)

        val clamped = EnvironmentTiltMath.normalizeGravity(-25f, -20f, 0f)
        assertTrue(clamped.x in -1.0f..1.0f)
        assertTrue(clamped.y in -1.0f..1.0f)

        val smoothed = EnvironmentTiltMath.lowPass(Offset.Zero, Offset(1.0f, -1.0f), alpha = 0.25f)
        assertEquals(0.25f, smoothed.x, 0.001f)
        assertEquals(-0.25f, smoothed.y, 0.001f)

        // Gyroscope deadzone suppresses static drift while real angular velocity integrates smoothly
        val deadzoneHeld = EnvironmentTiltMath.integrateGyroscopeDelta(
            currentTilt = Offset(0.10f, -0.05f),
            gyroXRadPerSec = 0.005f,
            gyroYRadPerSec = -0.005f,
            dtSeconds = 0.016f,
            gravityReference = Offset(0.10f, -0.05f)
        )
        assertEquals(0.10f, deadzoneHeld.x, 0.001f)
        assertEquals(-0.05f, deadzoneHeld.y, 0.001f)

        val rotatedRightAndUp = EnvironmentTiltMath.integrateGyroscopeDelta(
            currentTilt = Offset.Zero,
            gyroXRadPerSec = -2.0f,
            gyroYRadPerSec = 2.0f,
            dtSeconds = 0.05f,
            gravityReference = null
        )
        assertTrue("Expected positive X tilt on right roll, got ${rotatedRightAndUp.x}", rotatedRightAndUp.x > 0.05f)
        assertTrue("Expected positive Y tilt on backward pitch, got ${rotatedRightAndUp.y}", rotatedRightAndUp.y > 0.05f)

        val shiftZeroDepth = EnvironmentTiltMath.computeParallaxOffsetPx(Offset(0.8f, -0.5f), parallaxDepth = 0f, ior = 1.46f)
        assertEquals(Offset.Zero, shiftZeroDepth)

        val shiftGlass = EnvironmentTiltMath.computeParallaxOffsetPx(Offset(0.8f, 0.5f), parallaxDepth = 1.0f, ior = 1.46f)
        val shiftDense = EnvironmentTiltMath.computeParallaxOffsetPx(Offset(0.8f, 0.5f), parallaxDepth = 1.5f, ior = 1.85f)
        assertTrue("Expected parallax X to counter-shift (-X) on +X tilt, got ${shiftGlass.x}", shiftGlass.x < -5f)
        assertTrue("Expected higher depth & IOR to increase parallax magnitude", kotlin.math.abs(shiftDense.x) > kotlin.math.abs(shiftGlass.x))
    }

    @Test
    fun audioSpectrumParticleEnvelope_attacksFastDecaysSmoothlyAndTracksVoiceEnergy() {
        val analyzer = AudioSpectrumAnalyzer()
        val pcm = AudioSpectrumAnalyzer.buildSimulatedVoicePcm(phaseSec = 0.42f)
        val analysis = analyzer.analyzePcm16(pcm, pcm.size, sampleRate = 16000, amplification = 1.15f)
        assertEquals(AudioSpectrumAnalyzer.BAND_COUNT, analysis.bands.size)
        val voiceEnergy = AudioSpectrumAnalyzer.computeSpectralEnergy(analysis.bands)
        assertTrue("Expected simulated voice spectral energy > 0.05, got $voiceEnergy", voiceEnergy > 0.05f)

        val current = FloatArray(AudioSpectrumAnalyzer.BAND_COUNT)
        val target = List(AudioSpectrumAnalyzer.BAND_COUNT) { idx -> if (idx % 2 == 0) 1.0f else 0.4f }
        AudioSpectrumAnalyzer.smoothSpectrumStep(current, target, dtSeconds = 0.016f)
        assertTrue("Expected fast attack > 0.30 on peak band, got ${current[0]}", current[0] > 0.30f)

        val afterAttack = current[0]
        AudioSpectrumAnalyzer.smoothSpectrumStep(current, AudioSpectrumAnalyzer.EMPTY_SPECTRUM, dtSeconds = 0.016f)
        assertTrue("Expected smooth decay (${current[0]}) < afterAttack ($afterAttack) and > 0", current[0] in 0.01f..afterAttack)
    }

    @Test
    fun agslShaderOptimizations_shortCircuitSyntheticBackdropAndCullParticleLoops() {
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("if (hasBackdrop < 0.5)"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("effectiveDisp < 0.025 || frostFactor > 0.92"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("if (distSq >= 0.42)"))
        assertTrue(LiquidGlassShader.PHOTO_WAVE_AGSL.contains("if (photoParticleActivity > 0.015)"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("float3 chromaticRimEdge = float3(1.0);"))
        assertTrue(!LiquidGlassShader.AGSL_SOURCE.contains("siriInnerHalo"))
        assertTrue(LiquidGlassShader.AGSL_SOURCE.contains("uniform float waveVisibility;"))
        assertEquals(188, com.liquidglass.gemini.ui.computeExpandedCardHeightDp("", hasRichWidget = false))
        assertEquals(248, com.liquidglass.gemini.ui.computeExpandedCardHeightDp("", hasRichWidget = true))
    }

    @Test
    fun waveVisibility_reactsWhileTalkingAndHidesCompletelyWhileTyping() {
        assertTrue(
            com.liquidglass.gemini.ui.shouldShowReactiveWaves(
                voiceState = com.liquidglass.gemini.model.VoiceSessionState.LISTENING,
                isInputFocused = false,
                searchQuery = "",
                audioLevel = 0.5f
            )
        )
        assertTrue(
            com.liquidglass.gemini.ui.shouldShowReactiveWaves(
                voiceState = com.liquidglass.gemini.model.VoiceSessionState.SPEAKING,
                isInputFocused = false,
                searchQuery = "",
                audioLevel = 0.3f
            )
        )
        // Focused typing input hides ALL waves even if voiceState was LISTENING
        assertTrue(
            !com.liquidglass.gemini.ui.shouldShowReactiveWaves(
                voiceState = com.liquidglass.gemini.model.VoiceSessionState.LISTENING,
                isInputFocused = true,
                searchQuery = "",
                audioLevel = 0.8f
            )
        )
        assertTrue(
            !com.liquidglass.gemini.ui.shouldShowAmbientGlassWaves(
                isInputFocused = true,
                searchQuery = "",
                voiceState = com.liquidglass.gemini.model.VoiceSessionState.LISTENING
            )
        )
        // Typing text hides ALL waves
        assertTrue(
            !com.liquidglass.gemini.ui.shouldShowAmbientGlassWaves(
                isInputFocused = false,
                searchQuery = "What is the weather?",
                voiceState = com.liquidglass.gemini.model.VoiceSessionState.LISTENING
            )
        )
        // Typed query submitted -> THINKING keeps ALL waves hidden
        assertTrue(
            !com.liquidglass.gemini.ui.shouldShowAmbientGlassWaves(
                isInputFocused = false,
                searchQuery = "",
                voiceState = com.liquidglass.gemini.model.VoiceSessionState.THINKING,
                lastInputWasTyped = true
            )
        )
        assertTrue(
            !com.liquidglass.gemini.ui.shouldShowReactiveWaves(
                voiceState = com.liquidglass.gemini.model.VoiceSessionState.THINKING,
                isInputFocused = false,
                searchQuery = "",
                audioLevel = 0f,
                lastInputWasTyped = false
            )
        )
        // Idle unfocused state keeps ambient prism dome waves, but hides reactive voice ribbon
        assertTrue(
            com.liquidglass.gemini.ui.shouldShowAmbientGlassWaves(
                isInputFocused = false,
                searchQuery = "",
                voiceState = com.liquidglass.gemini.model.VoiceSessionState.IDLE
            )
        )
        assertTrue(
            !com.liquidglass.gemini.ui.shouldShowReactiveWaves(
                voiceState = com.liquidglass.gemini.model.VoiceSessionState.IDLE,
                isInputFocused = false,
                searchQuery = "",
                audioLevel = 0f
            )
        )
    }

    @Test
    fun audioSettingsSpeedMapping_centersNormalSpeedAndClampsRange() {
        assertEquals(0.5f, com.liquidglass.gemini.ui.speedToFraction(1.00f), 0.001f)
        assertEquals(1.00f, com.liquidglass.gemini.ui.fractionToSpeed(0.5f), 0.001f)
        assertEquals(0.50f, com.liquidglass.gemini.ui.fractionToSpeed(0.0f), 0.001f)
        assertEquals(2.00f, com.liquidglass.gemini.ui.fractionToSpeed(1.0f), 0.001f)
    }
}
