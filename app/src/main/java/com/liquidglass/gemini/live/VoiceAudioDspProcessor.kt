package com.liquidglass.gemini.live

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time, low-allocation PCM16 DSP processor for Gemini Live audio output (`24kHz`).
 *
 * Pipeline stages:
 *  1. WSOLA (Waveform-Similarity Overlap-Add) pitch-preserving playback rate modifier
 *     (`0.50x .. 2.00x`) with zero-latency bypass at `1.0x` and clean end-of-turn tail flushing.
 *  2. Phase-continuous dual-tap overlap-add pitch shifting (`-6.0 .. +6.0` semitones).
 *  3. Parametric vocal formant peaking EQ (`280 Hz .. 3600 Hz`) with smooth soft-knee limiting
 *     for real-time resonance frequency sculpting without clipping.
 *  4. Optional 3D Spatial Surround synthesis (binaural Haas ITD delay, dual Schroeder allpass
 *     phase decorrelators, cross-fed acoustic chamber reflections, and mid-preserving pinna air
 *     shelf) outputting interleaved `24kHz` stereo PCM16 with click-free mix crossfading.
 */
class VoiceAudioDspProcessor(
    private val sampleRate: Int = 24000
) {
    // Stage 1: WSOLA playback-rate FIFO and overlap-add state
    private var wsolaBuf = FloatArray(INITIAL_WSOLA_CAP)
    private var wsolaCount = 0
    private var wsolaNominalCursor = 0f
    private var wsolaNextRefIdx = 0
    private var wsolaHasInitialized = false
    private val wsolaOverlapTail = FloatArray(WSOLA_HOP)
    private val wsolaFadeIn = FloatArray(WSOLA_HOP) { i ->
        (0.5 * (1.0 - cos(PI * i / WSOLA_HOP))).toFloat()
    }
    private var wsolaOutSamples = FloatArray(INITIAL_WSOLA_CAP)

    // Stage 2: Pitch shifter circular buffer
    private val ringBuffer = FloatArray(BUFFER_SIZE)
    private var writeIdx = 0
    private var phasor = 0f

    // Stage 3: Resonance & 5-band Graphic Equalizer filter state (Direct Form II Transposed)
    private var z1 = 0.0
    private var z2 = 0.0
    private var lastResonanceHz = -1f
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0

    private val eqZ1 = DoubleArray(EQ_BAND_COUNT)
    private val eqZ2 = DoubleArray(EQ_BAND_COUNT)
    private val eqLastGainDb = FloatArray(EQ_BAND_COUNT) { Float.NaN }
    private val eqActiveBand = BooleanArray(EQ_BAND_COUNT)
    private val eqB0 = DoubleArray(EQ_BAND_COUNT) { 1.0 }
    private val eqB1 = DoubleArray(EQ_BAND_COUNT)
    private val eqB2 = DoubleArray(EQ_BAND_COUNT)
    private val eqA1 = DoubleArray(EQ_BAND_COUNT)
    private val eqA2 = DoubleArray(EQ_BAND_COUNT)

    // Stage 4: Spatial 3D surround state (delay line, cross-channel reflections, allpass decorrelators)
    private val spatialDelay = FloatArray(SPATIAL_DELAY_SIZE)
    private var spatialWriteIdx = 0
    private var spatialMix = 0f
    private var spatialPhase = 0.0
    private var lowBandState = 0f
    private var lpReflectL = 0f
    private var lpReflectR = 0f

    private val apDelayL1 = FloatArray(AP_L1_LEN)
    private var apIdxL1 = 0
    private val apDelayL2 = FloatArray(AP_L2_LEN)
    private var apIdxL2 = 0
    private val apDelayR1 = FloatArray(AP_R1_LEN)
    private var apIdxR1 = 0
    private val apDelayR2 = FloatArray(AP_R2_LEN)
    private var apIdxR2 = 0

    // High-shelf pinna warmth/air accumulator
    private var airStateL = 0f
    private var airStateR = 0f

    // Pre-allocated working scratch buffers grown only when larger chunks arrive
    private var monoOutputBytes = ByteArray(4800)
    private var stereoOutputBytes = ByteArray(9600)

    var lastMonoValidBytes: Int = 0
        private set

    var lastStereoValidBytes: Int = 0
        private set

    fun latestMonoBuffer(): ByteArray = monoOutputBytes

    /**
     * Processes mono PCM16 input bytes through Playback Speed (WSOLA) + Pitch + Resonance +
     * optional 3D Spatial Surround.
     *
     * Returns [stereoOutputBytes] containing [lastStereoValidBytes] bytes of interleaved 2-channel
     * Stereo PCM16, and populates [latestMonoBuffer] with [lastMonoValidBytes] bytes for FFT analysis.
     */
    fun processPcm16ToStereo(
        input: ByteArray,
        length: Int,
        playbackSpeed: Float,
        pitchSemitones: Float,
        resonanceFreqHz: Float,
        spatialSurround3d: Boolean,
        eqBandGainsDb: List<Float> = emptyList()
    ): ByteArray {
        val validInputBytes = length and 1.inv()
        if (validInputBytes < 2) {
            lastMonoValidBytes = 0
            lastStereoValidBytes = 0
            return EMPTY_BYTES
        }

        val inputSampleCount = validInputBytes / 2
        val clampedSpeed = playbackSpeed.coerceIn(0.50f, 2.00f)
        val rateModifierActive = abs(clampedSpeed - 1.0f) >= 0.02f

        val processedSampleCount: Int = if (!rateModifierActive && !wsolaHasInitialized && wsolaCount == 0) {
            // Exact 1.0x zero-latency bypass: decode directly into wsolaOutSamples
            ensureWsolaOutCapacity(inputSampleCount)
            for (n in 0 until inputSampleCount) {
                val lo = input[n * 2].toInt() and 0xFF
                val hi = input[n * 2 + 1].toInt()
                wsolaOutSamples[n] = ((hi shl 8) or lo).toShort().toFloat() / 32768f
            }
            inputSampleCount
        } else {
            appendPcmToWsolaFifo(input, inputSampleCount)
            runWsolaStep(speed = if (rateModifierActive) clampedSpeed else 1.0f)
        }

        return processMonoFloatSamplesToStereo(
            sampleCount = processedSampleCount,
            pitchSemitones = pitchSemitones,
            resonanceFreqHz = resonanceFreqHz,
            spatialSurround3d = spatialSurround3d,
            eqBandGainsDb = eqBandGainsDb
        )
    }

    /**
     * Drains any buffered WSOLA lookahead audio at the end of a Gemini Live speaking turn so
     * final syllables are never clipped regardless of speed setting.
     */
    fun flushTrailingToStereo(
        pitchSemitones: Float,
        resonanceFreqHz: Float,
        spatialSurround3d: Boolean,
        eqBandGainsDb: List<Float> = emptyList()
    ): ByteArray {
        if (!wsolaHasInitialized || wsolaCount <= 0) {
            lastMonoValidBytes = 0
            lastStereoValidBytes = 0
            return EMPTY_BYTES
        }

        val cursorStart = wsolaNominalCursor.toInt().coerceIn(0, wsolaCount)
        val tailRemaining = (wsolaCount - cursorStart).coerceAtLeast(0)
        val emitCount = maxOf(WSOLA_HOP, tailRemaining)
        ensureWsolaOutCapacity(emitCount)

        for (i in 0 until WSOLA_HOP) {
            val s = if (cursorStart + i < wsolaCount) wsolaBuf[cursorStart + i] else 0f
            val fadeIn = wsolaFadeIn[i]
            wsolaOutSamples[i] = wsolaOverlapTail[i] * (1.0f - fadeIn) + s * fadeIn
        }
        for (i in WSOLA_HOP until emitCount) {
            wsolaOutSamples[i] = if (cursorStart + i < wsolaCount) wsolaBuf[cursorStart + i] else 0f
        }

        resetWsolaState()

        return processMonoFloatSamplesToStereo(
            sampleCount = emitCount,
            pitchSemitones = pitchSemitones,
            resonanceFreqHz = resonanceFreqHz,
            spatialSurround3d = spatialSurround3d,
            eqBandGainsDb = eqBandGainsDb
        )
    }

    private fun appendPcmToWsolaFifo(input: ByteArray, sampleCount: Int) {
        ensureWsolaFifoCapacity(wsolaCount + sampleCount)
        for (n in 0 until sampleCount) {
            val lo = input[n * 2].toInt() and 0xFF
            val hi = input[n * 2 + 1].toInt()
            wsolaBuf[wsolaCount + n] = ((hi shl 8) or lo).toShort().toFloat() / 32768f
        }
        wsolaCount += sampleCount
    }

    private fun runWsolaStep(speed: Float): Int {
        var outCount = 0

        if (!wsolaHasInitialized) {
            if (wsolaCount < WSOLA_HOP) return 0
            for (i in 0 until WSOLA_HOP) {
                wsolaOverlapTail[i] = wsolaBuf[i]
            }
            wsolaNextRefIdx = WSOLA_HOP
            wsolaNominalCursor = WSOLA_HOP * speed
            wsolaHasInitialized = true
        }

        while (true) {
            val center = wsolaNominalCursor.toInt()
            val minCand = (center - WSOLA_SEARCH).coerceAtLeast(0)
            val maxCand = center + WSOLA_SEARCH
            val neededEnd = maxCand + WSOLA_WINDOW
            val neededRefEnd = wsolaNextRefIdx + WSOLA_HOP

            if (neededEnd > wsolaCount || neededRefEnd > wsolaCount) {
                break
            }

            val bestStart = findBestWsolaCandidate(
                refStart = wsolaNextRefIdx,
                minCand = minCand,
                maxCand = maxCand
            )

            ensureWsolaOutCapacity(outCount + WSOLA_HOP)
            for (i in 0 until WSOLA_HOP) {
                val fadeIn = wsolaFadeIn[i]
                val blended = wsolaOverlapTail[i] * (1.0f - fadeIn) + wsolaBuf[bestStart + i] * fadeIn
                wsolaOutSamples[outCount + i] = blended
                wsolaOverlapTail[i] = wsolaBuf[bestStart + WSOLA_HOP + i]
            }
            outCount += WSOLA_HOP

            wsolaNextRefIdx = bestStart + WSOLA_HOP
            wsolaNominalCursor += WSOLA_HOP * speed

            // When returning smoothly to 1.0x and the remaining lag is near zero, switch cleanly back to bypass
            if (abs(speed - 1.0f) < 0.02f && wsolaCount - wsolaNextRefIdx < WSOLA_HOP * 2) {
                compactWsolaFifo()
                break
            }
        }

        compactWsolaFifo()
        return outCount
    }

    private fun findBestWsolaCandidate(
        refStart: Int,
        minCand: Int,
        maxCand: Int
    ): Int {
        var refEnergy = 0f
        var i = 0
        while (i < WSOLA_HOP) {
            val r = wsolaBuf[refStart + i]
            refEnergy += r * r
            i += WSOLA_CORR_STRIDE
        }
        val nominalMid = (minCand + maxCand) / 2
        if (refEnergy < 1e-6f) {
            return nominalMid.coerceIn(minCand, maxCand)
        }

        var bestPos = nominalMid.coerceIn(minCand, maxCand)
        var bestScore = -Float.MAX_VALUE

        var cand = minCand
        while (cand <= maxCand) {
            var cross = 0f
            var candEnergy = 0f
            var k = 0
            while (k < WSOLA_HOP) {
                val r = wsolaBuf[refStart + k]
                val c = wsolaBuf[cand + k]
                cross += r * c
                candEnergy += c * c
                k += WSOLA_CORR_STRIDE
            }
            val denom = sqrt((refEnergy * candEnergy).toDouble()).toFloat()
            val normCorr = if (denom > 1e-6f) cross / denom else 0f
            // Small proximity tie-breaker prevents unnecessary drift during stationary tones
            val dist = (cand - nominalMid).toFloat() / WSOLA_SEARCH
            val score = normCorr - dist * dist * 0.015f
            if (score > bestScore) {
                bestScore = score
                bestPos = cand
            }
            cand += WSOLA_CAND_STEP
        }

        return bestPos
    }

    private fun compactWsolaFifo() {
        val safeStart = minOf(
            (wsolaNominalCursor.toInt() - WSOLA_SEARCH).coerceAtLeast(0),
            wsolaNextRefIdx.coerceAtLeast(0)
        )
        if (safeStart >= 1024) {
            val remaining = (wsolaCount - safeStart).coerceAtLeast(0)
            if (remaining > 0) {
                System.arraycopy(wsolaBuf, safeStart, wsolaBuf, 0, remaining)
            }
            wsolaCount = remaining
            wsolaNominalCursor = (wsolaNominalCursor - safeStart).coerceAtLeast(0f)
            wsolaNextRefIdx = (wsolaNextRefIdx - safeStart).coerceAtLeast(0)
        }
    }

    private fun resetWsolaState() {
        wsolaCount = 0
        wsolaNominalCursor = 0f
        wsolaNextRefIdx = 0
        wsolaHasInitialized = false
        wsolaOverlapTail.fill(0f)
    }

    private fun ensureWsolaFifoCapacity(needed: Int) {
        if (wsolaBuf.size < needed) {
            wsolaBuf = wsolaBuf.copyOf(maxOf(needed, wsolaBuf.size * 2))
        }
    }

    private fun ensureWsolaOutCapacity(needed: Int) {
        if (wsolaOutSamples.size < needed) {
            wsolaOutSamples = FloatArray(maxOf(needed, wsolaOutSamples.size * 2))
        }
    }

    private fun processMonoFloatSamplesToStereo(
        sampleCount: Int,
        pitchSemitones: Float,
        resonanceFreqHz: Float,
        spatialSurround3d: Boolean,
        eqBandGainsDb: List<Float>
    ): ByteArray {
        if (sampleCount <= 0) {
            lastMonoValidBytes = 0
            lastStereoValidBytes = 0
            return EMPTY_BYTES
        }

        val neededMonoBytes = sampleCount * 2
        val neededStereoBytes = sampleCount * 4
        if (monoOutputBytes.size < neededMonoBytes) {
            monoOutputBytes = ByteArray(neededMonoBytes)
        }
        if (stereoOutputBytes.size < neededStereoBytes) {
            stereoOutputBytes = ByteArray(neededStereoBytes)
        }
        lastMonoValidBytes = neededMonoBytes
        lastStereoValidBytes = neededStereoBytes

        val clampedPitchSt = pitchSemitones.coerceIn(-6.0f, 6.0f)
        val pitchActive = abs(clampedPitchSt) >= 0.05f
        val pitchRatio = if (pitchActive) {
            2.0.pow(clampedPitchSt / 12.0).toFloat()
        } else {
            1.0f
        }
        val phasorInc = (1.0f - pitchRatio) / HALF_WINDOW_F

        val clampedResHz = resonanceFreqHz.coerceIn(280f, 3600f)
        updatePeakingFilterIfNeeded(clampedResHz)
        updateGraphicEqIfNeeded(eqBandGainsDb)

        val targetSpatial = if (spatialSurround3d) 1.0f else 0.0f
        val spatialMixStep = 1.0f / (sampleRate * 0.045f).coerceAtLeast(1f)
        val lowPassAlpha = 0.065f // ~250Hz sub-bass anchor remains centered
        val reflectDamping = 0.34f
        val airAlpha = 0.42f
        val orbitInc = (2.0 * PI * 0.14) / sampleRate.toDouble()

        for (n in 0 until sampleCount) {
            val sampleIn = wsolaOutSamples[n]

            // Stage 2: Circular pitch buffer
            ringBuffer[writeIdx] = sampleIn
            val pitched = if (pitchActive) {
                val p1 = phasor
                val p2 = (phasor + 0.5f).let { if (it >= 1f) it - 1f else it }

                val s1 = readInterpolated(writeIdx, p1 * HALF_WINDOW_F)
                val s2 = readInterpolated(writeIdx, p2 * HALF_WINDOW_F)

                val win = sin(PI * p1).toFloat()
                val w1 = win * win
                val w2 = 1.0f - w1

                var nextPhasor = phasor + phasorInc
                if (nextPhasor >= 1.0f) nextPhasor -= 1.0f
                if (nextPhasor < 0.0f) nextPhasor += 1.0f
                phasor = nextPhasor

                s1 * w1 + s2 * w2
            } else {
                sampleIn
            }
            writeIdx = (writeIdx + 1) and BUFFER_MASK

            // Stage 3a: Resonant Vocal Formant Peaking EQ (Direct Form II Transposed)
            val x = pitched.toDouble()
            var y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y

            // Stage 3b: Cascaded 5-Band Graphic Equalizer (120Hz .. 6500Hz)
            for (band in 0 until EQ_BAND_COUNT) {
                if (!eqActiveBand[band]) continue
                val bx = y
                val by = eqB0[band] * bx + eqZ1[band]
                eqZ1[band] = eqB1[band] * bx - eqA1[band] * by + eqZ2[band]
                eqZ2[band] = eqB2[band] * bx - eqA2[band] * by
                y = by
            }

            val monoShaped = softLimit(y.toFloat())
            val monoInt = (monoShaped * 32767f).toInt().coerceIn(-32768, 32767)
            monoOutputBytes[n * 2] = (monoInt and 0xFF).toByte()
            monoOutputBytes[n * 2 + 1] = ((monoInt shr 8) and 0xFF).toByte()

            // Stage 4: Click-free mix crossfade into 3D Spatial Surround stage
            if (spatialMix < targetSpatial) {
                spatialMix = (spatialMix + spatialMixStep).coerceAtMost(1.0f)
            } else if (spatialMix > targetSpatial) {
                spatialMix = (spatialMix - spatialMixStep).coerceAtLeast(0.0f)
            }

            spatialDelay[spatialWriteIdx] = monoShaped

            var outL = monoShaped
            var outR = monoShaped

            if (spatialMix > 0.001f) {
                lowBandState += lowPassAlpha * (monoShaped - lowBandState)
                val highBand = monoShaped - lowBandState

                spatialPhase += orbitInc
                if (spatialPhase >= 2.0 * PI) spatialPhase -= 2.0 * PI
                val orbit = sin(spatialPhase).toFloat()

                val itdShift = orbit * 5.0f
                val tapLeftDirect = readSpatialDelayed(10.0f + itdShift)
                val tapRightDirect = readSpatialDelayed(16.0f - itdShift)

                val erL1 = readSpatialDelayed(178f)
                val erL2 = readSpatialDelayed(347f)
                val erL3 = readSpatialDelayed(563f)

                val erR1 = readSpatialDelayed(211f)
                val erR2 = readSpatialDelayed(409f)
                val erR3 = readSpatialDelayed(631f)

                val rawReflectL = (erL1 * 0.48f - erL2 * 0.34f + erL3 * 0.22f)
                val rawReflectR = (-erR1 * 0.46f + erR2 * 0.36f - erR3 * 0.24f)

                lpReflectL += reflectDamping * (rawReflectL - lpReflectL)
                lpReflectR += reflectDamping * (rawReflectR - lpReflectR)

                val decorL = stepAllpass(
                    stepAllpass(highBand * 0.56f + lpReflectL * 0.62f, apDelayL1, apIdxL1, 0.52f).also {
                        apIdxL1 = (apIdxL1 + 1) % AP_L1_LEN
                    },
                    apDelayL2,
                    apIdxL2,
                    0.46f
                ).also {
                    apIdxL2 = (apIdxL2 + 1) % AP_L2_LEN
                }

                val decorR = stepAllpass(
                    stepAllpass(-highBand * 0.56f + lpReflectR * 0.62f, apDelayR1, apIdxR1, 0.52f).also {
                        apIdxR1 = (apIdxR1 + 1) % AP_R1_LEN
                    },
                    apDelayR2,
                    apIdxR2,
                    0.46f
                ).also {
                    apIdxR2 = (apIdxR2 + 1) % AP_R2_LEN
                }

                airStateL += airAlpha * (decorL - airStateL)
                airStateR += airAlpha * (decorR - airStateR)
                val airL = (decorL - airStateL) * 0.28f
                val airR = (decorR - airStateR) * 0.28f

                val centerAnchor = lowBandState + highBand * 0.72f
                val spatialL = softLimit(centerAnchor + tapLeftDirect * 0.22f + decorL * 0.42f + airL)
                val spatialR = softLimit(centerAnchor + tapRightDirect * 0.22f + decorR * 0.42f + airR)

                val wet = spatialMix
                val dry = 1.0f - wet
                outL = dry * monoShaped + wet * spatialL
                outR = dry * monoShaped + wet * spatialR
            }

            spatialWriteIdx = (spatialWriteIdx + 1) and SPATIAL_DELAY_MASK

            val lInt = (outL * 32767f).toInt().coerceIn(-32768, 32767)
            val rInt = (outR * 32767f).toInt().coerceIn(-32768, 32767)
            val baseOut = n * 4
            stereoOutputBytes[baseOut] = (lInt and 0xFF).toByte()
            stereoOutputBytes[baseOut + 1] = ((lInt shr 8) and 0xFF).toByte()
            stereoOutputBytes[baseOut + 2] = (rInt and 0xFF).toByte()
            stereoOutputBytes[baseOut + 3] = ((rInt shr 8) and 0xFF).toByte()
        }

        return stereoOutputBytes
    }

    fun reset() {
        resetWsolaState()
        ringBuffer.fill(0f)
        writeIdx = 0
        phasor = 0f
        z1 = 0.0
        z2 = 0.0
        eqZ1.fill(0.0)
        eqZ2.fill(0.0)
        spatialDelay.fill(0f)
        spatialWriteIdx = 0
        spatialPhase = 0.0
        lowBandState = 0f
        lpReflectL = 0f
        lpReflectR = 0f
        apDelayL1.fill(0f)
        apDelayL2.fill(0f)
        apDelayR1.fill(0f)
        apDelayR2.fill(0f)
        apIdxL1 = 0
        apIdxL2 = 0
        apIdxR1 = 0
        apIdxR2 = 0
        airStateL = 0f
        airStateR = 0f
        lastMonoValidBytes = 0
        lastStereoValidBytes = 0
    }

    private fun readInterpolated(currentWriteIdx: Int, delaySamples: Float): Float {
        val intDelay = delaySamples.toInt()
        val frac = delaySamples - intDelay
        val idx0 = (currentWriteIdx - intDelay) and BUFFER_MASK
        val idx1 = (idx0 - 1) and BUFFER_MASK
        val a = ringBuffer[idx0]
        val b = ringBuffer[idx1]
        return a + frac * (b - a)
    }

    private fun readSpatialDelayed(delaySamples: Float): Float {
        val clamped = delaySamples.coerceIn(1f, (SPATIAL_DELAY_SIZE - 4).toFloat())
        val intDelay = clamped.toInt()
        val frac = clamped - intDelay
        val idx0 = (spatialWriteIdx - intDelay) and SPATIAL_DELAY_MASK
        val idx1 = (idx0 - 1) and SPATIAL_DELAY_MASK
        val a = spatialDelay[idx0]
        val b = spatialDelay[idx1]
        return a + frac * (b - a)
    }

    private fun stepAllpass(input: Float, buffer: FloatArray, idx: Int, gain: Float): Float {
        val bufOut = buffer[idx]
        val output = -input * gain + bufOut
        buffer[idx] = input + bufOut * gain
        return output
    }

    private fun updatePeakingFilterIfNeeded(freqHz: Float) {
        if (abs(freqHz - lastResonanceHz) < 1.0f) return
        lastResonanceHz = freqHz

        // RBJ Audio EQ Cookbook Peaking EQ (+8.5 dB vocal formant emphasis, Q = 2.6)
        val aGain = 10.0.pow(8.5 / 40.0)
        val omega = 2.0 * PI * freqHz / sampleRate.toDouble()
        val sinW = sin(omega)
        val cosW = cos(omega)
        val alpha = sinW / (2.0 * 2.6)

        val normB0 = 1.0 + alpha * aGain
        val normB1 = -2.0 * cosW
        val normB2 = 1.0 - alpha * aGain
        val normA0 = 1.0 + alpha / aGain
        val normA1 = -2.0 * cosW
        val normA2 = 1.0 - alpha / aGain

        b0 = normB0 / normA0
        b1 = normB1 / normA0
        b2 = normB2 / normA0
        a1 = normA1 / normA0
        a2 = normA2 / normA0
    }

    private fun updateGraphicEqIfNeeded(bandGainsDb: List<Float>) {
        for (band in 0 until EQ_BAND_COUNT) {
            val targetDb = (bandGainsDb.getOrNull(band) ?: 0f).coerceIn(-8.0f, 8.0f)
            val prevDb = eqLastGainDb[band]
            if (!prevDb.isNaN() && abs(targetDb - prevDb) < 0.05f) continue
            eqLastGainDb[band] = targetDb

            if (abs(targetDb) < 0.05f) {
                eqActiveBand[band] = false
                eqB0[band] = 1.0
                eqB1[band] = 0.0
                eqB2[band] = 0.0
                eqA1[band] = 0.0
                eqA2[band] = 0.0
                eqZ1[band] = 0.0
                eqZ2[band] = 0.0
                continue
            }

            eqActiveBand[band] = true
            val freqHz = EQ_BAND_FREQS[band].toDouble()
            val aGain = 10.0.pow(targetDb / 40.0)
            val omega = 2.0 * PI * freqHz / sampleRate.toDouble()
            val sinW = sin(omega)
            val cosW = cos(omega)

            val normB0: Double
            val normB1: Double
            val normB2: Double
            val normA0: Double
            val normA1: Double
            val normA2: Double

            when (band) {
                0 -> {
                    // Band 0: Low-Shelf EQ at 120 Hz (S = 0.85)
                    val sqrtA = sqrt(aGain)
                    val alpha = (sinW / 2.0) * sqrt((aGain + 1.0 / aGain) * (1.0 / 0.85 - 1.0) + 2.0)
                    val twoSqrtAAlpha = 2.0 * sqrtA * alpha
                    normB0 = aGain * ((aGain + 1.0) - (aGain - 1.0) * cosW + twoSqrtAAlpha)
                    normB1 = 2.0 * aGain * ((aGain - 1.0) - (aGain + 1.0) * cosW)
                    normB2 = aGain * ((aGain + 1.0) - (aGain - 1.0) * cosW - twoSqrtAAlpha)
                    normA0 = (aGain + 1.0) + (aGain - 1.0) * cosW + twoSqrtAAlpha
                    normA1 = -2.0 * ((aGain - 1.0) + (aGain + 1.0) * cosW)
                    normA2 = (aGain + 1.0) + (aGain - 1.0) * cosW - twoSqrtAAlpha
                }
                EQ_BAND_COUNT - 1 -> {
                    // Band 4: High-Shelf EQ at 6500 Hz (S = 0.85)
                    val sqrtA = sqrt(aGain)
                    val alpha = (sinW / 2.0) * sqrt((aGain + 1.0 / aGain) * (1.0 / 0.85 - 1.0) + 2.0)
                    val twoSqrtAAlpha = 2.0 * sqrtA * alpha
                    normB0 = aGain * ((aGain + 1.0) + (aGain - 1.0) * cosW + twoSqrtAAlpha)
                    normB1 = -2.0 * aGain * ((aGain - 1.0) + (aGain + 1.0) * cosW)
                    normB2 = aGain * ((aGain + 1.0) + (aGain - 1.0) * cosW - twoSqrtAAlpha)
                    normA0 = (aGain + 1.0) - (aGain - 1.0) * cosW + twoSqrtAAlpha
                    normA1 = 2.0 * ((aGain - 1.0) - (aGain + 1.0) * cosW)
                    normA2 = (aGain + 1.0) - (aGain - 1.0) * cosW - twoSqrtAAlpha
                }
                else -> {
                    // Mid Bands (380 Hz, 1000 Hz, 2800 Hz): RBJ Peaking EQ (Q = 1.2)
                    val alpha = sinW / (2.0 * 1.2)
                    normB0 = 1.0 + alpha * aGain
                    normB1 = -2.0 * cosW
                    normB2 = 1.0 - alpha * aGain
                    normA0 = 1.0 + alpha / aGain
                    normA1 = -2.0 * cosW
                    normA2 = 1.0 - alpha / aGain
                }
            }

            eqB0[band] = normB0 / normA0
            eqB1[band] = normB1 / normA0
            eqB2[band] = normB2 / normA0
            eqA1[band] = normA1 / normA0
            eqA2[band] = normA2 / normA0
        }
    }

    private fun softLimit(x: Float): Float {
        val ax = abs(x)
        return if (ax <= 0.85f) {
            x
        } else {
            // Smooth asymptotic compression above -1.4 dBFS
            val excess = ax - 0.85f
            val sign = if (x >= 0f) 1f else -1f
            sign * (0.85f + 0.15f * (excess / (0.15f + excess)))
        }
    }

    companion object {
        private const val INITIAL_WSOLA_CAP = 8192
        private const val WSOLA_HOP = 384            // 16ms at 24kHz (50% COLA overlap)
        private const val WSOLA_WINDOW = WSOLA_HOP * 2
        private const val WSOLA_SEARCH = 192         // ±8ms waveform similarity search window
        private const val WSOLA_CORR_STRIDE = 4
        private const val WSOLA_CAND_STEP = 2

        private const val EQ_BAND_COUNT = 5
        private val EQ_BAND_FREQS = intArrayOf(120, 380, 1000, 2800, 6500)

        private const val BUFFER_SIZE = 2048
        private const val BUFFER_MASK = BUFFER_SIZE - 1
        private const val HALF_WINDOW_F = 1024.0f

        private const val SPATIAL_DELAY_SIZE = 1024
        private const val SPATIAL_DELAY_MASK = SPATIAL_DELAY_SIZE - 1

        // Mutually prime Schroeder allpass buffer lengths (~3..11ms at 24kHz)
        private const val AP_L1_LEN = 89
        private const val AP_L2_LEN = 197
        private const val AP_R1_LEN = 113
        private const val AP_R2_LEN = 241

        private val EMPTY_BYTES = ByteArray(0)
    }
}
