package com.liquidglass.gemini

import com.liquidglass.gemini.model.HapticPatternStyle
import com.liquidglass.gemini.model.VoiceSessionState
import com.liquidglass.gemini.system.OrbHapticEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbHapticEngineTest {

    private val energeticSpectrum = List(16) { idx ->
        when (idx) {
            in 0..3 -> 0.85f
            in 4..7 -> 0.72f
            in 8..11 -> 0.78f
            else -> 0.55f
        }
    }

    @Test
    fun offPattern_alwaysReturnsNull() {
        val pulse = OrbHapticEngine.computeOrbHapticPulse(
            pattern = HapticPatternStyle.OFF,
            voiceState = VoiceSessionState.SPEAKING,
            audioLevel = 0.9f,
            prevEnergy = 0.2f,
            spectrumBands = energeticSpectrum,
            wavePhaseRad = 1.0f,
            intensity = 1.0f
        )
        assertNull(pulse)
    }

    @Test
    fun quietListeningNoiseFloor_returnsNull() {
        val quietBands = List(16) { 0.01f }
        val pulse = OrbHapticEngine.computeOrbHapticPulse(
            pattern = HapticPatternStyle.ORB_HARMONIC,
            voiceState = VoiceSessionState.LISTENING,
            audioLevel = 0.02f,
            prevEnergy = 0.02f,
            spectrumBands = quietBands,
            wavePhaseRad = 1.1f,
            intensity = 0.8f
        )
        assertNull(pulse)
    }

    @Test
    fun orbHarmonic_generatesThreeStageWaveformAndTracksWaveCrests() {
        val samples = (0..120).mapNotNull { step ->
            OrbHapticEngine.computeOrbHapticPulse(
                pattern = HapticPatternStyle.ORB_HARMONIC,
                voiceState = VoiceSessionState.SPEAKING,
                audioLevel = 0.56f,
                prevEnergy = 0.56f,
                spectrumBands = energeticSpectrum,
                wavePhaseRad = step * 0.05f,
                intensity = 0.85f
            )
        }
        assertTrue(samples.isNotEmpty())
        val minCrest = samples.minBy { it.waveCrestAlignment }
        val maxCrest = samples.maxBy { it.waveCrestAlignment }
        assertArrayEquals(longArrayOf(12L, 14L, 16L), maxCrest.timingsMs)
        assertTrue(maxCrest.waveCrestAlignment > minCrest.waveCrestAlignment)
        assertTrue(maxCrest.peakAmplitude >= minCrest.peakAmplitude)
        assertTrue(maxCrest.amplitudes.all { it in 18..255 })
    }

    @Test
    fun liquidPulse_gatesTroughsAndSwellsOnCrests() {
        val lowSpectrum = List(16) { 0.12f }
        val crestSamples = (0..125).mapNotNull { step ->
            OrbHapticEngine.computeOrbHapticPulse(
                pattern = HapticPatternStyle.LIQUID_PULSE,
                voiceState = VoiceSessionState.SPEAKING,
                audioLevel = 0.45f,
                prevEnergy = 0.45f,
                spectrumBands = lowSpectrum,
                wavePhaseRad = step * 0.05f,
                intensity = 0.80f
            )
        }
        assertTrue(crestSamples.isNotEmpty())
        // Some low-crest phases should be gated out when there is no transient
        assertTrue(crestSamples.size < 126)
        assertTrue(crestSamples.all { it.timingsMs.contentEquals(longArrayOf(18L, 26L, 20L)) })
        assertTrue(crestSamples.all { it.amplitudes[1] >= it.amplitudes[0] && it.amplitudes[1] >= it.amplitudes[2] })
    }

    @Test
    fun crystalCadence_triggersSharpTransientTick() {
        val quietSteady = OrbHapticEngine.computeOrbHapticPulse(
            pattern = HapticPatternStyle.CRYSTAL_CADENCE,
            voiceState = VoiceSessionState.SPEAKING,
            audioLevel = 0.14f,
            prevEnergy = 0.14f,
            spectrumBands = List(16) { 0.10f },
            wavePhaseRad = 0.8f,
            intensity = 0.8f
        )
        assertNull(quietSteady)

        val transientBurst = OrbHapticEngine.computeOrbHapticPulse(
            pattern = HapticPatternStyle.CRYSTAL_CADENCE,
            voiceState = VoiceSessionState.SPEAKING,
            audioLevel = 0.55f,
            prevEnergy = 0.15f,
            spectrumBands = energeticSpectrum,
            wavePhaseRad = 0.8f,
            intensity = 0.8f
        )
        assertNotNull(transientBurst)
        assertArrayEquals(longArrayOf(11L), transientBurst!!.timingsMs)
        assertTrue(transientBurst.useDualTickPrimitives)
        assertTrue(transientBurst.peakAmplitude in 36..255)
    }

    @Test
    fun intensityScaling_scalesPeakAmplitudeMonotonically() {
        val lowIntensity = OrbHapticEngine.computeOrbHapticPulse(
            pattern = HapticPatternStyle.ORB_HARMONIC,
            voiceState = VoiceSessionState.SPEAKING,
            audioLevel = 0.72f,
            prevEnergy = 0.30f,
            spectrumBands = energeticSpectrum,
            wavePhaseRad = 1.0f,
            intensity = 0.20f
        )!!
        val highIntensity = OrbHapticEngine.computeOrbHapticPulse(
            pattern = HapticPatternStyle.ORB_HARMONIC,
            voiceState = VoiceSessionState.SPEAKING,
            audioLevel = 0.72f,
            prevEnergy = 0.30f,
            spectrumBands = energeticSpectrum,
            wavePhaseRad = 1.0f,
            intensity = 1.00f
        )!!
        assertTrue(highIntensity.peakAmplitude > lowIntensity.peakAmplitude)
        assertTrue(lowIntensity.amplitudes.all { it in 18..255 })
        assertTrue(highIntensity.amplitudes.all { it in 18..255 })
    }
}
