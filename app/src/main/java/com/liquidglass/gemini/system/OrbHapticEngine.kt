package com.liquidglass.gemini.system

import android.content.Context
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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
 * Hardware-aware haptic engine that translates Gemini Live voice session states, overlay
 * morph transitions, 16-band FFT spectrum dynamics, and the Siri oval orb wave phase into
 * crisp custom vibration waveforms and Android 13+ primitive compositions.
 */
class OrbHapticEngine(context: Context) {

    private val vibrator: Vibrator? = try {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } catch (_: Exception) {
        null
    }

    private val hasVibrator: Boolean = vibrator?.hasVibrator() == true
    private val hasAmplitudeControl: Boolean = vibrator?.hasAmplitudeControl() == true

    private val supportsLowTick: Boolean
    private val supportsTick: Boolean
    private val supportsQuickRise: Boolean
    private val supportsQuickFall: Boolean
    private val supportsSpin: Boolean

    init {
        val supportFlags = if (hasVibrator && vibrator != null) {
            try {
                vibrator.arePrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    VibrationEffect.Composition.PRIMITIVE_QUICK_FALL,
                    VibrationEffect.Composition.PRIMITIVE_SPIN
                )
            } catch (_: Exception) {
                BooleanArray(5) { false }
            }
        } else {
            BooleanArray(5) { false }
        }
        supportsLowTick = supportFlags.getOrElse(0) { false }
        supportsTick = supportFlags.getOrElse(1) { false }
        supportsQuickRise = supportFlags.getOrElse(2) { false }
        supportsQuickFall = supportFlags.getOrElse(3) { false }
        supportsSpin = supportFlags.getOrElse(4) { false }
    }

    private val touchAttributes = VibrationAttributes.Builder()
        .setUsage(VibrationAttributes.USAGE_TOUCH)
        .build()

    private val mediaSyncAttributes = VibrationAttributes.Builder()
        .setUsage(VibrationAttributes.USAGE_MEDIA)
        .build()

    @Volatile
    private var lastFramePulseMs: Long = 0L

    @Volatile
    private var lastAudioEnergy: Float = 0f

    @Volatile
    private var lastVoiceState: VoiceSessionState = VoiceSessionState.IDLE

    fun resetTracking() {
        lastAudioEnergy = 0f
        lastFramePulseMs = 0L
    }

    fun cancelAll() {
        resetTracking()
        if (!hasVibrator) return
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
    }

    /**
     * Tactile cue synced with Gemini Live state transitions (ignition, listening halo,
     * thinking aurora spin, speaking bloom, idle settle, or attention alert).
     */
    fun onVoiceStateTransition(
        nextState: VoiceSessionState,
        config: VoiceCustomizationConfig
    ) {
        val previous = lastVoiceState
        lastVoiceState = nextState
        if (previous == nextState) return
        if (!isHapticsActive(config) || !hasVibrator) {
            if (nextState == VoiceSessionState.IDLE) resetTracking()
            return
        }

        val scale = config.hapticIntensity.coerceIn(0.15f, 1.0f)
        when (nextState) {
            VoiceSessionState.CONNECTING -> {
                if (supportsQuickRise && supportsLowTick) {
                    val comp = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, (0.58f * scale).coerceIn(0.12f, 1f))
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, (0.68f * scale).coerceIn(0.15f, 1f), 26)
                        .compose()
                    vibrateSafely(comp, touchAttributes)
                } else {
                    vibrateWaveform(
                        timings = longArrayOf(18L, 20L, 28L),
                        amplitudes = scaledAmps(intArrayOf(55, 115, 175), scale),
                        attrs = touchAttributes
                    )
                }
            }
            VoiceSessionState.LISTENING -> {
                if (supportsLowTick && supportsTick) {
                    val comp = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, (0.65f * scale).coerceIn(0.15f, 1f))
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, (0.82f * scale).coerceIn(0.18f, 1f), 42)
                        .compose()
                    vibrateSafely(comp, touchAttributes)
                } else {
                    vibrateWaveform(
                        timings = longArrayOf(16L, 34L, 22L),
                        amplitudes = scaledAmps(intArrayOf(120, 0, 185), scale),
                        attrs = touchAttributes
                    )
                }
            }
            VoiceSessionState.THINKING -> {
                if (supportsSpin) {
                    val comp = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_SPIN, (0.60f * scale).coerceIn(0.15f, 1f))
                        .compose()
                    vibrateSafely(comp, mediaSyncAttributes)
                } else {
                    vibrateWaveform(
                        timings = longArrayOf(20L, 32L, 24L, 32L, 18L),
                        amplitudes = scaledAmps(intArrayOf(85, 0, 140, 0, 95), scale),
                        attrs = mediaSyncAttributes
                    )
                }
            }
            VoiceSessionState.SPEAKING -> {
                if (supportsQuickRise) {
                    val comp = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, (0.64f * scale).coerceIn(0.15f, 1f))
                        .compose()
                    vibrateSafely(comp, mediaSyncAttributes)
                } else {
                    vibrateWaveform(
                        timings = longArrayOf(16L, 18L, 24L),
                        amplitudes = scaledAmps(intArrayOf(80, 150, 105), scale),
                        attrs = mediaSyncAttributes
                    )
                }
            }
            VoiceSessionState.IDLE -> {
                resetTracking()
                if (previous != VoiceSessionState.ERROR) {
                    if (supportsQuickFall) {
                        val comp = VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, (0.48f * scale).coerceIn(0.10f, 1f))
                            .compose()
                        vibrateSafely(comp, touchAttributes)
                    } else {
                        vibrateWaveform(
                            timings = longArrayOf(22L, 18L),
                            amplitudes = scaledAmps(intArrayOf(110, 48), scale),
                            attrs = touchAttributes
                        )
                    }
                }
            }
            VoiceSessionState.ERROR -> {
                resetTracking()
                vibrateWaveform(
                    timings = longArrayOf(20L, 34L, 20L, 34L, 24L),
                    amplitudes = scaledAmps(intArrayOf(175, 0, 175, 0, 115), scale),
                    attrs = touchAttributes
                )
            }
        }
    }

    /**
     * Liquid meniscus snap synced to the 3-stage droplet/ask-bar/card morph.
     */
    fun onOverlayModeChanged(
        mode: OverlayMode,
        config: VoiceCustomizationConfig
    ) {
        if (!isHapticsActive(config) || !hasVibrator) return
        val scale = config.hapticIntensity.coerceIn(0.15f, 1.0f)
        when (mode) {
            OverlayMode.COMPACT_DROPLET -> {
                if (supportsLowTick) {
                    val comp = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, (0.48f * scale).coerceIn(0.12f, 1f))
                        .compose()
                    vibrateSafely(comp, touchAttributes)
                } else {
                    vibrateWaveform(longArrayOf(14L), scaledAmps(intArrayOf(95), scale), touchAttributes)
                }
            }
            OverlayMode.ASK_BAR -> {
                if (supportsQuickRise) {
                    val comp = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, (0.56f * scale).coerceIn(0.14f, 1f))
                        .compose()
                    vibrateSafely(comp, touchAttributes)
                } else {
                    vibrateWaveform(longArrayOf(16L, 20L), scaledAmps(intArrayOf(90, 155), scale), touchAttributes)
                }
            }
            OverlayMode.EXPANDED_CARD -> {
                if (supportsLowTick && supportsTick) {
                    val comp = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, (0.55f * scale).coerceIn(0.14f, 1f))
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, (0.72f * scale).coerceIn(0.16f, 1f), 28)
                        .compose()
                    vibrateSafely(comp, touchAttributes)
                } else {
                    vibrateWaveform(longArrayOf(18L, 26L, 22L), scaledAmps(intArrayOf(105, 0, 170), scale), touchAttributes)
                }
            }
            OverlayMode.HALF_SHEET -> {
                if (supportsQuickRise && supportsLowTick) {
                    val comp = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, (0.52f * scale).coerceIn(0.14f, 1f))
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, (0.64f * scale).coerceIn(0.14f, 1f), 26)
                        .compose()
                    vibrateSafely(comp, touchAttributes)
                } else {
                    vibrateWaveform(longArrayOf(16L, 22L, 22L), scaledAmps(intArrayOf(108, 0, 165), scale), touchAttributes)
                }
            }
            OverlayMode.FULL_PAGE -> {
                if (supportsQuickRise && supportsTick) {
                    val comp = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, (0.62f * scale).coerceIn(0.16f, 1f))
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, (0.78f * scale).coerceIn(0.18f, 1f), 34)
                        .compose()
                    vibrateSafely(comp, touchAttributes)
                } else {
                    vibrateWaveform(longArrayOf(18L, 24L, 26L), scaledAmps(intArrayOf(115, 0, 185), scale), touchAttributes)
                }
            }
        }
    }

    /**
     * Continuous audio-and-wave-phase haptic frame called during live Gemini Live speech,
     * microphone listening, and Siri wave overlay pulses.
     */
    fun onOrbWaveFrame(
        voiceState: VoiceSessionState,
        audioLevel: Float,
        spectrumBands: List<Float>,
        wavePhaseRad: Float,
        config: VoiceCustomizationConfig,
        nowMs: Long = SystemClock.elapsedRealtime()
    ) {
        if (!isHapticsActive(config) || !hasVibrator) return
        val isActiveSession = voiceState == VoiceSessionState.SPEAKING ||
            voiceState == VoiceSessionState.LISTENING ||
            voiceState == VoiceSessionState.THINKING ||
            voiceState == VoiceSessionState.CONNECTING
        if (!isActiveSession) return

        val cooldown = config.hapticPattern.cooldownMs.coerceAtLeast(45L)
        if (nowMs - lastFramePulseMs < cooldown) return

        val prevEnergy = lastAudioEnergy
        val spec = computeOrbHapticPulse(
            pattern = config.hapticPattern,
            voiceState = voiceState,
            audioLevel = audioLevel,
            prevEnergy = prevEnergy,
            spectrumBands = spectrumBands,
            wavePhaseRad = wavePhaseRad,
            intensity = config.hapticIntensity
        )
        lastAudioEnergy = audioLevel.coerceIn(0f, 1f)
        if (spec == null) return

        lastFramePulseMs = nowMs

        if (spec.useDualTickPrimitives && supportsLowTick && supportsTick &&
            config.hapticPattern == HapticPatternStyle.CRYSTAL_CADENCE
        ) {
            val tickAmp = (spec.peakAmplitude / 255f).coerceIn(0.14f, 1f)
            val comp = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, tickAmp)
                .compose()
            vibrateSafely(comp, mediaSyncAttributes)
            return
        }

        if (spec.useDualTickPrimitives && supportsLowTick && supportsTick &&
            config.hapticPattern == HapticPatternStyle.ORB_HARMONIC &&
            spec.waveCrestAlignment > 0.72f
        ) {
            val lowAmp = ((spec.peakAmplitude / 255f) * 0.86f).coerceIn(0.14f, 1f)
            val highAmp = (spec.peakAmplitude / 255f).coerceIn(0.16f, 1f)
            val comp = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, lowAmp)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, highAmp, 22)
                .compose()
            vibrateSafely(comp, mediaSyncAttributes)
            return
        }

        vibrateWaveform(spec.timingsMs, spec.amplitudes, mediaSyncAttributes)
    }

    /**
     * Immediate 220ms sample tactile signature when user picks a haptic pattern or adjusts strength.
     */
    fun previewPattern(pattern: HapticPatternStyle, intensity: Float) {
        if (pattern == HapticPatternStyle.OFF || !hasVibrator) return
        val scale = intensity.coerceIn(0.15f, 1.0f)
        when (pattern) {
            HapticPatternStyle.ORB_HARMONIC -> {
                if (supportsLowTick && supportsTick && supportsQuickRise) {
                    val comp = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, (0.62f * scale).coerceIn(0.15f, 1f))
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, (0.76f * scale).coerceIn(0.18f, 1f), 28)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, (0.85f * scale).coerceIn(0.20f, 1f), 32)
                        .compose()
                    vibrateSafely(comp, touchAttributes)
                } else {
                    vibrateWaveform(
                        longArrayOf(18L, 26L, 26L, 24L, 18L),
                        scaledAmps(intArrayOf(115, 0, 200, 0, 145), scale),
                        touchAttributes
                    )
                }
            }
            HapticPatternStyle.LIQUID_PULSE -> {
                vibrateWaveform(
                    longArrayOf(22L, 26L, 30L, 24L),
                    scaledAmps(intArrayOf(75, 165, 210, 95), scale),
                    touchAttributes
                )
            }
            HapticPatternStyle.CRYSTAL_CADENCE -> {
                if (supportsTick) {
                    val tickScale = (0.78f * scale).coerceIn(0.18f, 1f)
                    val comp = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, tickScale)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, (tickScale * 0.88f).coerceIn(0.15f, 1f), 45)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, (tickScale * 1.05f).coerceIn(0.18f, 1f), 45)
                        .compose()
                    vibrateSafely(comp, touchAttributes)
                } else {
                    vibrateWaveform(
                        longArrayOf(12L, 38L, 12L, 38L, 14L),
                        scaledAmps(intArrayOf(180, 0, 155, 0, 205), scale),
                        touchAttributes
                    )
                }
            }
            HapticPatternStyle.OFF -> Unit
        }
    }

    private fun isHapticsActive(config: VoiceCustomizationConfig): Boolean =
        config.hapticSyncEnabled && config.hapticPattern != HapticPatternStyle.OFF

    private fun vibrateWaveform(
        timings: LongArray,
        amplitudes: IntArray,
        attrs: VibrationAttributes
    ) {
        if (!hasVibrator) return
        val effect = if (hasAmplitudeControl) {
            VibrationEffect.createWaveform(timings, amplitudes, -1)
        } else {
            VibrationEffect.createWaveform(timings, -1)
        }
        vibrateSafely(effect, attrs)
    }

    private fun vibrateSafely(effect: VibrationEffect, attrs: VibrationAttributes) {
        try {
            vibrator?.vibrate(effect, attrs)
        } catch (_: Exception) {
        }
    }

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
