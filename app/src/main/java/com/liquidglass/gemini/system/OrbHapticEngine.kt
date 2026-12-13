package com.liquidglass.gemini.system

import android.content.Context
import com.liquidglass.gemini.model.HapticPatternStyle
import com.liquidglass.gemini.model.OverlayMode
import com.liquidglass.gemini.model.VoiceCustomizationConfig
import com.liquidglass.gemini.model.VoiceSessionState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure-math description of a single tactile haptic pulse synchronized to the Siri oval orb
 * and its 4 multi-harmonic wave ribbons (`cyan` bass, `violet` low-mid, `magenta` high-mid,
 * `amber` treble).
 */
data class HapticPulseSpec(
    val timingsMs: LongArray,
    val amplitudes: IntArray,
    val peakAmplitude: Int,
    val waveCrestAlignment: Float,
    val useDualTickPrimitives: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HapticPulseSpec) return false
        return timingsMs.contentEquals(other.timingsMs) &&
            amplitudes.contentEquals(other.amplitudes) &&
            peakAmplitude == other.peakAmplitude &&
            waveCrestAlignment == other.waveCrestAlignment &&
            useDualTickPrimitives == other.useDualTickPrimitives
    }

    override fun hashCode(): Int {
        var result = timingsMs.contentHashCode()
        result = 31 * result + amplitudes.contentHashCode()
        result = 31 * result + peakAmplitude
        result = 31 * result + waveCrestAlignment.hashCode()
        result = 31 * result + useDualTickPrimitives.hashCode()
        return result
    }
}

/**
 * No-op haptic coordinator (vibration is disabled across the app).
 * Retains pure-math companion helpers for deterministic unit tests.
 */
@Suppress("UNUSED_PARAMETER")
class OrbHapticEngine(context: Context) {

    fun resetTracking() = Unit

    fun cancelAll() = Unit

    fun onVoiceStateTransition(
        nextState: VoiceSessionState,
        config: VoiceCustomizationConfig
    ) = Unit

    fun onOverlayModeChanged(
        mode: OverlayMode,
        config: VoiceCustomizationConfig
    ) = Unit

    fun onOrbWaveFrame(
        voiceState: VoiceSessionState,
        audioLevel: Float,
        spectrumBands: List<Float>,
        wavePhaseRad: Float,
        config: VoiceCustomizationConfig,
        nowMs: Long = 0L
    ) = Unit

    fun previewPattern(pattern: HapticPatternStyle, intensity: Float) = Unit

    companion object {
        private fun scaledAmps(base: IntArray, scale: Float): IntArray =
            IntArray(base.size) { i ->
                if (base[i] == 0) 0 else (base[i] * scale).roundToInt().coerceIn(18, 255)
            }

        /**
         * Pure DSP-to-Haptic synthesis function mapping live audio amplitude, 16-band spectrum,
         * and the multi-harmonic Siri orb wave phase into a custom tactile waveform.
         */
        fun computeOrbHapticPulse(
            pattern: HapticPatternStyle,
            voiceState: VoiceSessionState,
            audioLevel: Float,
            prevEnergy: Float,
            spectrumBands: List<Float>,
            wavePhaseRad: Float,
            intensity: Float
        ): HapticPulseSpec? {
            if (pattern == HapticPatternStyle.OFF) return null
            val scale = intensity.coerceIn(0.15f, 1.0f)
            val rms = audioLevel.coerceIn(0f, 1f)

            val bass = averageBandRange(spectrumBands, 0, 3)
            val lowMid = averageBandRange(spectrumBands, 4, 7)
            val highMid = averageBandRange(spectrumBands, 8, 11)
            val treble = averageBandRange(spectrumBands, 12, 15)

            // Match the 4 ribbon frequencies in LiquidMetalOrbIcon (cyan, violet, magenta, amber)
            val cyanWave = abs(sin(wavePhaseRad * 1.62f))
            val violetWave = abs(cos(wavePhaseRad * 1.42f + 1.55f))
            val magentaWave = abs(sin(wavePhaseRad * 1.92f + 3.15f))
            val amberWave = abs(cos(wavePhaseRad * 1.24f + 4.65f))

            val weightedWaveCrest = (
                cyanWave * (0.35f + bass * 0.65f) +
                    violetWave * (0.25f + lowMid * 0.55f) +
                    magentaWave * (0.25f + highMid * 0.55f) +
                    amberWave * (0.15f + treble * 0.45f)
                ) / (1.0f + (bass + lowMid + highMid + treble) * 0.55f).coerceAtLeast(1f)
            val crestAlign = weightedWaveCrest.coerceIn(0f, 1f)

            val transient = (rms - prevEnergy).coerceAtLeast(0f)
            val effectiveEnergy = (rms * 0.62f + bass * 0.24f + highMid * 0.14f).coerceIn(0f, 1f)

            // Quiet listening noise floor shouldn't buzz continuously
            val minGate = when (voiceState) {
                VoiceSessionState.LISTENING -> 0.14f
                VoiceSessionState.CONNECTING, VoiceSessionState.THINKING -> 0.04f
                VoiceSessionState.SPEAKING -> 0.08f
                else -> 1.0f
            }
            if (effectiveEnergy < minGate && transient < 0.05f && voiceState != VoiceSessionState.THINKING) {
                return null
            }

            return when (pattern) {
                HapticPatternStyle.ORB_HARMONIC -> {
                    val modDrive = (effectiveEnergy * (0.65f + 0.48f * crestAlign) + transient * 0.70f)
                        .coerceIn(0f, 1f)
                    val bassAmp = (38f + modDrive * 168f * scale + bass * 42f * scale)
                        .roundToInt().coerceIn(24, 255)
                    val crestAmp = (52f + modDrive * 198f * scale + highMid * 36f * scale)
                        .roundToInt().coerceIn(28, 255)
                    val tailAmp = (28f + modDrive * 112f * scale)
                        .roundToInt().coerceIn(18, 255)
                    HapticPulseSpec(
                        timingsMs = longArrayOf(12L, 14L, 16L),
                        amplitudes = intArrayOf(bassAmp, crestAmp, tailAmp),
                        peakAmplitude = maxOf(bassAmp, crestAmp),
                        waveCrestAlignment = crestAlign,
                        useDualTickPrimitives = transient > 0.08f || crestAlign > 0.72f
                    )
                }
                HapticPatternStyle.LIQUID_PULSE -> {
                    // Wait for wave crest or syllable swell
                    if (crestAlign < 0.42f && transient < 0.07f && voiceState != VoiceSessionState.THINKING) {
                        return null
                    }
                    val swell = (0.32f + effectiveEnergy * 0.68f).coerceIn(0f, 1f)
                    val riseAmp = (42f + swell * 135f * scale).roundToInt().coerceIn(22, 255)
                    val peakAmp = (68f + swell * 182f * scale).roundToInt().coerceIn(32, 255)
                    val decayAmp = (34f + swell * 98f * scale).roundToInt().coerceIn(18, 255)
                    HapticPulseSpec(
                        timingsMs = longArrayOf(18L, 26L, 20L),
                        amplitudes = intArrayOf(riseAmp, peakAmp, decayAmp),
                        peakAmplitude = peakAmp,
                        waveCrestAlignment = crestAlign,
                        useDualTickPrimitives = false
                    )
                }
                HapticPatternStyle.CRYSTAL_CADENCE -> {
                    if (transient < 0.035f && highMid < 0.24f && rms < 0.26f) {
                        return null
                    }
                    val crispAmp = (72f + (effectiveEnergy * 0.65f + transient * 1.15f).coerceIn(0f, 1f) * 180f * scale)
                        .roundToInt().coerceIn(36, 255)
                    HapticPulseSpec(
                        timingsMs = longArrayOf(11L),
                        amplitudes = intArrayOf(crispAmp),
                        peakAmplitude = crispAmp,
                        waveCrestAlignment = crestAlign,
                        useDualTickPrimitives = true
                    )
                }
                HapticPatternStyle.OFF -> null
            }
        }

        private fun averageBandRange(bands: List<Float>, start: Int, end: Int): Float {
            if (bands.isEmpty()) return 0f
            var sum = 0f
            var count = 0
            for (idx in start..end) {
                if (idx in bands.indices) {
                    sum += bands[idx].coerceIn(0f, 1f)
                    count++
                }
            }
            return if (count > 0) sum / count else 0f
        }
    }
}
