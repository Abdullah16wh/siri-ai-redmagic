package com.liquidglass.gemini.live

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlin.math.sin

/**
 * Local Android [SpeechRecognizer] voice dictation controller that streams live normalized
 * microphone RMS amplitude (`0..1`) and 16-band spectrum envelopes into the Liquid Glass AGSL
 * rainbow caustic shader while capturing spoken queries.
 */
class VoiceInputController(
    private val context: Context,
    private val onRmsAmplitude: (level: Float, spectrum: List<Float>) -> Unit,
    private val onPartialTranscript: (String) -> Unit,
    private val onFinalTranscript: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onError: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    @Volatile
    private var isListeningActive: Boolean = false
    private var phase: Float = 0f

    fun isListening(): Boolean = isListeningActive

    fun startListening(languageTag: String = "en-US") {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                onError("On-device speech recognition is unavailable on this device.")
                return@post
            }
            stopInternal()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListeningActive = true
                    onListeningChanged(true)
                }

                override fun onBeginningOfSpeech() {
                    isListeningActive = true
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = normalizeRmsDb(rmsdB)
                    phase += 0.34f
                    val bands = synthesizeVoiceSpectrum(normalized, phase)
                    onRmsAmplitude(normalized, bands)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    isListeningActive = false
                    onListeningChanged(false)
                }

                override fun onError(error: Int) {
                    isListeningActive = false
                    onListeningChanged(false)
                    onRmsAmplitude(0f, AudioSpectrumAnalyzer.EMPTY_SPECTRUM)
                    if (error != SpeechRecognizer.ERROR_CLIENT && error != SpeechRecognizer.ERROR_NO_MATCH) {
                        onError("Voice recognition error ($error)")
                    }
                }

                override fun onResults(results: Bundle?) {
                    isListeningActive = false
                    onListeningChanged(false)
                    onRmsAmplitude(0f, AudioSpectrumAnalyzer.EMPTY_SPECTRUM)
                    val match = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (match.isNotBlank()) {
                        onFinalTranscript(match)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        onPartialTranscript(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            runCatching {
                recognizer.startListening(intent)
                isListeningActive = true
                onListeningChanged(true)
            }.onFailure { err ->
                isListeningActive = false
                onListeningChanged(false)
                onError(err.localizedMessage ?: "Failed to start voice input")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            stopInternal()
            onListeningChanged(false)
            onRmsAmplitude(0f, AudioSpectrumAnalyzer.EMPTY_SPECTRUM)
        }
    }

    fun destroy() {
        mainHandler.post {
            stopInternal()
        }
    }

    private fun stopInternal() {
        isListeningActive = false
        speechRecognizer?.let { rec ->
            runCatching { rec.cancel() }
            runCatching { rec.destroy() }
        }
        speechRecognizer = null
    }

    companion object {
        /** Maps Android SpeechRecognizer RMS dB (typically -2..12 dB) into `[0f, 1f]`. */
        fun normalizeRmsDb(rmsdB: Float): Float {
            if (!rmsdB.isFinite()) return 0f
            return ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        }

        /** Synthesizes a smooth 16-band vocal formant spectrum from live RMS amplitude. */
        fun synthesizeVoiceSpectrum(level: Float, phaseRad: Float): List<Float> {
            val clamped = level.coerceIn(0f, 1f)
            return List(AudioSpectrumAnalyzer.BAND_COUNT) { idx ->
                val norm = idx.toFloat() / (AudioSpectrumAnalyzer.BAND_COUNT - 1).coerceAtLeast(1)
                val formantBell = 1f - kotlin.math.abs(norm - 0.42f) * 1.15f
                val wave = 0.65f + 0.35f * sin(phaseRad + idx * 0.58f)
                (clamped * formantBell.coerceIn(0.22f, 1f) * wave).coerceIn(0f, 1f)
            }
        }
    }
}
