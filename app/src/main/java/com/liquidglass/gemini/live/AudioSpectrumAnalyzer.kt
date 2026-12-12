package com.liquidglass.gemini.live

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Zero-allocation real-time 256-point Radix-2 Cooley-Tukey FFT Spectrum Analyzer for 16-bit PCM audio.
 *
 * Computes:
 *  - Calibrated RMS amplitude (`0f..1f`)
 *  - 16 logarithmically spaced voice frequency bands (`~85 Hz` .. `~7500 Hz`) normalized to `0f..1f`
 *    with logarithmic dB compression so speech fundamentals, vowel formants, and consonants remain crisp.
 */
class AudioSpectrumAnalyzer {

    private val re = DoubleArray(FFT_SIZE)
    private val im = DoubleArray(FFT_SIZE)
    private val magnitudes = DoubleArray(FFT_SIZE / 2)

    private val hannWindow = DoubleArray(FFT_SIZE) { n ->
        0.5 * (1.0 - cos(2.0 * PI * n / (FFT_SIZE - 1)))
    }

    private val bitReversedIndices = IntArray(FFT_SIZE).apply {
        var bits = 0
        var n = FFT_SIZE
        while (n > 1) {
            bits++
            n = n shr 1
        }
        for (i in 0 until FFT_SIZE) {
            var rev = 0
            var v = i
            for (b in 0 until bits) {
                rev = (rev shl 1) or (v and 1)
                v = v shr 1
            }
            this[i] = rev
        }
    }

    private val cosTable = DoubleArray(FFT_SIZE / 2) { k -> cos(-2.0 * PI * k / FFT_SIZE) }
    private val sinTable = DoubleArray(FFT_SIZE / 2) { k -> sin(-2.0 * PI * k / FFT_SIZE) }

    data class FrameAnalysis(
        val rmsLevel: Float,
        val bands: List<Float>
    )

    /**
     * Analyzes little-endian PCM16 audio bytes and extracts calibrated RMS + 16 frequency bands.
     */
    fun analyzePcm16(
        bytes: ByteArray,
        length: Int,
        sampleRate: Int,
        amplification: Float = 1f
    ): FrameAnalysis {
        if (length < 4) return FrameAnalysis(0f, EMPTY_SPECTRUM)

        val totalSamples = length / 2
        var sumSq = 0.0
        var i = 0
        while (i + 1 < length) {
            val s = ((bytes[i + 1].toInt() shl 8) or (bytes[i].toInt() and 0xFF)).toShort().toDouble() / 32768.0
            sumSq += s * s
            i += 2
        }
        val rms = (sqrt(sumSq / totalSamples.coerceAtLeast(1)).toFloat() * 4.2f * amplification).coerceIn(0f, 1f)

        // Take the most recent window (or stride cleanly if chunk >> FFT_SIZE)
        val stride = if (totalSamples >= FFT_SIZE * 2) 2 else 1
        val neededSamples = FFT_SIZE * stride
        val startSample = (totalSamples - neededSamples).coerceAtLeast(0)

        for (n in 0 until FFT_SIZE) {
            val sampleIdx = startSample + n * stride
            val sampleVal = if (sampleIdx < totalSamples) {
                val byteIdx = sampleIdx * 2
                (((bytes[byteIdx + 1].toInt() shl 8) or (bytes[byteIdx].toInt() and 0xFF)).toShort().toDouble()) / 32768.0
            } else {
                0.0
            }
            val revIdx = bitReversedIndices[n]
            re[revIdx] = sampleVal * hannWindow[n]
            im[revIdx] = 0.0
        }

        // In-place Radix-2 Cooley-Tukey FFT
        var size = 2
        while (size <= FFT_SIZE) {
            val halfSize = size shr 1
            val tableStep = FFT_SIZE / size
            var start = 0
            while (start < FFT_SIZE) {
                var k = 0
                for (j in start until start + halfSize) {
                    val twiddleIdx = k * tableStep
                    val wr = cosTable[twiddleIdx]
                    val wi = sinTable[twiddleIdx]
                    val match = j + halfSize
                    val tRe = wr * re[match] - wi * im[match]
                    val tIm = wr * im[match] + wi * re[match]
                    re[match] = re[j] - tRe
                    im[match] = im[j] - tIm
                    re[j] += tRe
                    im[j] += tIm
                    k++
                }
                start += size
            }
            size = size shl 1
        }

        val halfN = FFT_SIZE / 2
        for (k in 1 until halfN) {
            magnitudes[k] = sqrt(re[k] * re[k] + im[k] * im[k]) / (FFT_SIZE * 0.25)
        }

        val effectiveRate = (sampleRate / stride.toDouble()).coerceAtLeast(4000.0)
        val minFreq = 85.0
        val maxFreq = (effectiveRate * 0.45).coerceAtMost(7500.0)
        val logRatio = maxFreq / minFreq
        val nyquistRatio = FFT_SIZE / effectiveRate

        val bands = FloatArray(BAND_COUNT)
        for (b in 0 until BAND_COUNT) {
            val fLow = minFreq * Math.pow(logRatio, b.toDouble() / BAND_COUNT)
            val fHigh = minFreq * Math.pow(logRatio, (b + 1).toDouble() / BAND_COUNT)
            val kLow = (fLow * nyquistRatio).toInt().coerceIn(1, halfN - 1)
            val kHigh = (fHigh * nyquistRatio).toInt().coerceIn(kLow, halfN - 1)

            var peak = 0.0
            var sum = 0.0
            for (k in kLow..kHigh) {
                val m = magnitudes[k]
                if (m > peak) peak = m
                sum += m
            }
            val avg = sum / (kHigh - kLow + 1)
            val energy = (peak * 0.65 + avg * 0.35) * amplification

            // Subtle upper-frequency tilt compensation so speech sibilants and formants match vocal bass
            val tilt = 1.0 + (b.toDouble() / (BAND_COUNT - 1)) * 0.85
            val compressed = ln(1.0 + energy * tilt * 24.0) / ln(1.0 + 18.0)
            bands[b] = ((compressed - 0.04) / 0.96).toFloat().coerceIn(0f, 1f)
        }

        return FrameAnalysis(
            rmsLevel = rms,
            bands = bands.toList()
        )
    }

    companion object {
        const val BAND_COUNT = 16
        private const val FFT_SIZE = 256
        val EMPTY_SPECTRUM: List<Float> = List(BAND_COUNT) { 0f }

        /**
         * Synthesizes a multi-formant vocal PCM16 chunk and analyzes it via the real FFT pipeline
         * for the interactive Preview Mode simulator.
         */
        fun buildSimulatedVoicePcm(
            phaseSec: Float,
            sampleRate: Int = 16000,
            sampleCount: Int = 512
        ): ByteArray {
            val bytes = ByteArray(sampleCount * 2)
            // Sweeping vocal fundamental + 3 speech formants modulated dynamically by syllables
            val syllableEnv = (0.45 + 0.35 * sin(phaseSec * 4.8) + 0.20 * cos(phaseSec * 11.3)).coerceIn(0.15, 1.0)
            val f0 = 135.0 + 38.0 * sin(phaseSec * 2.3)
            val f1 = 520.0 + 190.0 * sin(phaseSec * 3.7)
            val f2 = 1650.0 + 520.0 * cos(phaseSec * 2.9)
            val f3 = 3100.0 + 780.0 * sin(phaseSec * 5.1)

            for (n in 0 until sampleCount) {
                val t = phaseSec.toDouble() + n.toDouble() / sampleRate
                val sample = syllableEnv * (
                    0.34 * sin(2.0 * PI * f0 * t) +
                        0.28 * sin(2.0 * PI * f1 * t) +
                        0.22 * sin(2.0 * PI * f2 * t) +
                        0.16 * sin(2.0 * PI * f3 * t)
                    )
                val pcmVal = (sample * 14000.0).toInt().coerceIn(-32767, 32767)
                bytes[n * 2] = (pcmVal and 0xFF).toByte()
                bytes[n * 2 + 1] = ((pcmVal shr 8) and 0xFF).toByte()
            }
            return bytes
        }

        /**
         * Applies asymmetric fast-attack / silky-decay 144Hz smoothing across the 16 FFT bands
         * in-place with zero allocations.
         */
        fun smoothSpectrumStep(
            current: FloatArray,
            target: List<Float>,
            dtSeconds: Float
        ) {
            val dt = dtSeconds.coerceIn(0.001f, 0.05f)
            val attackK = (1.0 - kotlin.math.exp((-dt * 28f).toDouble())).toFloat()
            val decayK = (1.0 - kotlin.math.exp((-dt * 11f).toDouble())).toFloat()
            val count = minOf(current.size, BAND_COUNT)
            for (i in 0 until count) {
                val tVal = target.getOrElse(i) { 0f }.coerceIn(0f, 1f)
                val cVal = current[i]
                val k = if (tVal > cVal) attackK else decayK
                current[i] = (cVal + (tVal - cVal) * k).coerceIn(0f, 1f)
            }
        }

        fun computeSpectralEnergy(bands: List<Float>): Float {
            if (bands.isEmpty()) return 0f
            var sum = 0f
            val count = minOf(bands.size, BAND_COUNT)
            for (i in 0 until count) {
                sum += bands[i].coerceIn(0f, 1f)
            }
            return (sum / count.coerceAtLeast(1)).coerceIn(0f, 1f)
        }
    }
}
