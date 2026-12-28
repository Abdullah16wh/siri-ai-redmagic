package com.liquidglass.gemini.live

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import androidx.core.content.ContextCompat
import com.liquidglass.gemini.model.OverlayRuntimeBus
import com.liquidglass.gemini.system.OverlayDiagnostics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Snapshot of active full-duplex audio stream state and hardware DSP flags.
 */
data class AudioStreamMetrics(
    val isCaptureRunning: Boolean = false,
    val isPlaybackRunning: Boolean = false,
    val isMuted: Boolean = false,
    val aecEnabled: Boolean = false,
    val noiseSuppressorEnabled: Boolean = false,
    val agcEnabled: Boolean = false,
    val uplinkChunksSent: Long = 0L,
    val downlinkChunksPlayed: Long = 0L
)

/**
 * Pure-Kotlin helpers for PCM16 audio chunk sizing and WebSocket backpressure guarding.
 */
object BidirectionalAudioMath {
    const val MIC_SAMPLE_RATE_HZ = 16_000
    const val PLAYBACK_SAMPLE_RATE_HZ = 24_000
    const val PCM16_BYTES_PER_SAMPLE = 2
    const val DEFAULT_CAPTURE_CHUNK_MS = 40
    const val MAX_WEBSOCKET_QUEUE_BYTES = 256 * 1024L

    /**
     * Computes exact even PCM16 byte count for [durationMs] at [sampleRateHz] and [channels].
     */
    fun pcm16BytesForDurationMs(
        sampleRateHz: Int,
        durationMs: Int,
        channels: Int = 1
    ): Int {
        val safeRate = sampleRateHz.coerceAtLeast(8_000)
        val safeMs = durationMs.coerceIn(10, 250)
        val safeChannels = channels.coerceIn(1, 2)
        val samples = (safeRate * safeMs) / 1000
        return (samples * safeChannels * PCM16_BYTES_PER_SAMPLE).coerceAtLeast(320)
    }

    /**
     * Returns true when WebSocket egress queue is healthy enough to enqueue another PCM frame.
     */
    fun shouldSendUplinkChunk(
        queuedBytes: Long,
        maxQueueBytes: Long = MAX_WEBSOCKET_QUEUE_BYTES
    ): Boolean = queuedBytes < maxQueueBytes
}

/**
 * Full-duplex Android audio streaming pipeline for Gemini Live voice sessions:
 * - Requests transient voice-communication [AudioFocusRequest] and sets
 *   [AudioManager.MODE_IN_COMMUNICATION] so hardware acoustic echo cancellation engages cleanly.
 * - Captures 16kHz mono PCM16 microphone audio in low-latency 40ms frames (1280 bytes) with
 *   hardware [AcousticEchoCanceler], [NoiseSuppressor], and [AutomaticGainControl].
 * - Streams 24kHz stereo PCM16 model audio to a low-latency [AudioTrack] through
 *   [VoiceAudioDspProcessor], with instant barge-in flushing and end-of-turn drain notification.
 */
class BidirectionalAudioPipeline(
    private val context: Context,
    private val onUplinkPcmChunk: (ByteArray, Int) -> Unit,
    private val onAudioStreamPaused: () -> Unit,
    private val onAudioFrame: (Float, List<Float>) -> Unit,
    private val onPlaybackTurnDrained: () -> Unit,
    private val onCaptureError: (String) -> Unit,
    private val onMetricsChanged: (AudioStreamMetrics) -> Unit = {},
    private val onSilenceTimeout: () -> Unit = {}
) {
    private sealed class PlaybackPacket {
        data class AudioChunk(val pcm24kMono: ByteArray) : PlaybackPacket()
        data object EndOfTurn : PlaybackPacket()
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val micSpectrumAnalyzer = AudioSpectrumAnalyzer()
    private val playbackSpectrumAnalyzer = AudioSpectrumAnalyzer()
    private val outputDspProcessor = VoiceAudioDspProcessor(BidirectionalAudioMath.PLAYBACK_SAMPLE_RATE_HZ)

    private var audioRecordJob: Job? = null
    private var audioPlayJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var gainControl: AutomaticGainControl? = null
    private var audioTrack: AudioTrack? = null
    private var playbackChannel: Channel<PlaybackPacket>? = null
    private var focusRequest: AudioFocusRequest? = null
    private var previousAudioMode: Int? = null

    private val isActive = AtomicBoolean(false)
    private val isMuted = AtomicBoolean(false)
    private val isFocusPaused = AtomicBoolean(false)
    private val isPlaybackDraining = AtomicBoolean(false)
    private val uplinkCount = AtomicLong(0L)
    private val downlinkCount = AtomicLong(0L)

    @Volatile
    private var lastPlaybackFrameMs: Long = 0L
    @Volatile
    private var aecActive: Boolean = false
    @Volatile
    private var nsActive: Boolean = false
    @Volatile
    private var agcActive: Boolean = false

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                isFocusPaused.set(true)
                onAudioStreamPaused()
                runCatching { audioTrack?.pause() }
                emitMetrics()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                isFocusPaused.set(false)
                runCatching { audioTrack?.play() }
                emitMetrics()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                runCatching { audioTrack?.setVolume(0.35f) }
            }
        }
    }

    fun isMuted(): Boolean = isMuted.get()

    fun setMuted(muted: Boolean) {
        val changed = isMuted.getAndSet(muted) != muted
        if (changed && muted) {
            onAudioStreamPaused()
        }
        emitMetrics()
    }

    fun start(
        scope: CoroutineScope,
        enableMicrophone: Boolean = true,
        enablePlayback: Boolean = true
    ) {
        stop()
        isActive.set(true)
        isMuted.set(false)
        isFocusPaused.set(false)
        isPlaybackDraining.set(false)
        uplinkCount.set(0L)
        downlinkCount.set(0L)
        lastPlaybackFrameMs = 0L

        acquireVoiceAudioFocus()

        if (enablePlayback) {
            playbackChannel = Channel(capacity = Channel.UNLIMITED)
            startPlaybackLoop(scope)
        }
        if (enableMicrophone &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startCaptureLoop(scope)
        }
        emitMetrics()
    }

    fun enqueuePlaybackPcm(pcm24kMono: ByteArray) {
        if (!isActive.get() || pcm24kMono.isEmpty()) return
        isPlaybackDraining.set(true)
        playbackChannel?.trySend(PlaybackPacket.AudioChunk(pcm24kMono))
    }

    fun enqueueTurnEnd() {
        if (!isActive.get()) return
        val ch = playbackChannel
        if (ch == null) {
            isPlaybackDraining.set(false)
            onPlaybackTurnDrained()
            return
        }
        ch.trySend(PlaybackPacket.EndOfTurn)
    }

    fun flushPlayback() {
        try {
            while (playbackChannel?.tryReceive()?.isSuccess == true) {
                // Drain queued audio chunks immediately on barge-in interruption
            }
            outputDspProcessor.reset()
            isPlaybackDraining.set(false)
            lastPlaybackFrameMs = 0L
            audioTrack?.pause()
            audioTrack?.flush()
            if (isActive.get() && !isFocusPaused.get()) {
                audioTrack?.play()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error flushing AudioTrack playback", e)
        }
    }

    fun stop() {
        isActive.set(false)
        isPlaybackDraining.set(false)
        audioRecordJob?.cancel()
        audioRecordJob = null
        audioPlayJob?.cancel()
        audioPlayJob = null
        playbackChannel?.close()
        playbackChannel = null
        outputDspProcessor.reset()
        lastPlaybackFrameMs = 0L

        releaseAudioEffects()
        releaseAudioHardware()
        releaseVoiceAudioFocus()
        OverlayDiagnostics.recordMicStatus(active = false, detail = "Stopped")

        aecActive = false
        nsActive = false
        agcActive = false
        emitMetrics()
    }

    private fun acquireVoiceAudioFocus() {
        val manager = audioManager ?: return
        try {
            if (previousAudioMode == null) {
                previousAudioMode = manager.mode
            }
            manager.mode = AudioManager.MODE_IN_COMMUNICATION

            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()

            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(attrs)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
            focusRequest = request
            manager.requestAudioFocus(request)
        } catch (e: Exception) {
            Log.w(TAG, "Audio focus setup warning", e)
        }
    }

    private fun releaseVoiceAudioFocus() {
        val manager = audioManager ?: return
        try {
            focusRequest?.let { manager.abandonAudioFocusRequest(it) }
            focusRequest = null
            previousAudioMode?.let { prev ->
                manager.mode = prev
            }
            previousAudioMode = null
        } catch (e: Exception) {
            Log.w(TAG, "Audio focus release warning", e)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startCaptureLoop(scope: CoroutineScope) {
        audioRecordJob?.cancel()
        audioRecordJob = scope.launch(Dispatchers.IO) {
            val sampleRate = BidirectionalAudioMath.MIC_SAMPLE_RATE_HZ
            val chunkBytes = BidirectionalAudioMath.pcm16BytesForDurationMs(
                sampleRateHz = sampleRate,
                durationMs = BidirectionalAudioMath.DEFAULT_CAPTURE_CHUNK_MS,
                channels = 1
            )
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(chunkBytes * 2)

            val recorder = try {
                AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .build()
            } catch (e: Exception) {
                Log.e(TAG, "AudioRecord creation failed", e)
                onCaptureError("Unable to open 16kHz voice microphone.")
                return@launch
            }

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                onCaptureError("Unable to initialize 16kHz microphone.")
                return@launch
            }

            audioRecord = recorder
            attachHardwareAudioEffects(recorder.audioSessionId)
            emitMetrics()

            val pcmBuffer = ByteArray(chunkBytes)
            var lastSpeechDetectedMs = System.currentTimeMillis()
            try {
                recorder.startRecording()
                OverlayDiagnostics.recordMicStatus(active = true, detail = "AudioRecord 16kHz")
                while (isActive && this@BidirectionalAudioPipeline.isActive.get()) {
                    val read = recorder.read(pcmBuffer, 0, pcmBuffer.size, AudioRecord.READ_BLOCKING)
                    if (read <= 0) continue

                    val mutedNow = isMuted.get() || isFocusPaused.get()
                    if (mutedNow) {
                        lastSpeechDetectedMs = System.currentTimeMillis()
                        val playbackRecentlyActive = (System.currentTimeMillis() - lastPlaybackFrameMs) < 260L
                        if (!playbackRecentlyActive) {
                            onAudioFrame(0f, AudioSpectrumAnalyzer.EMPTY_SPECTRUM)
                        }
                        continue
                    }

                    val analysis = micSpectrumAnalyzer.analyzePcm16(pcmBuffer, read, sampleRate)
                    val nowMs = System.currentTimeMillis()
                    val playbackRecentlyActive = (nowMs - lastPlaybackFrameMs) < 240L
                    if (playbackRecentlyActive || analysis.rmsLevel >= SILENCE_RMS_THRESHOLD) {
                        lastSpeechDetectedMs = nowMs
                    } else if ((nowMs - lastSpeechDetectedMs) >= SILENCE_TIMEOUT_MS) {
                        Log.i(TAG, "12s silence timeout reached — releasing AudioRecord automatically")
                        OverlayDiagnostics.recordEvent("Mic auto-stopped after 12s silence")
                        onAudioStreamPaused()
                        onSilenceTimeout()
                        break
                    }

                    if (!playbackRecentlyActive || analysis.rmsLevel > BARGE_IN_UI_THRESHOLD) {
                        onAudioFrame(analysis.rmsLevel, analysis.bands)
                    }

                    val sent = uplinkCount.incrementAndGet()
                    onUplinkPcmChunk(pcmBuffer, read)
                    if (sent == 1L || sent % 25L == 0L) {
                        emitMetrics()
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "AudioRecord capture loop ended", e)
            } finally {
                runCatching {
                    recorder.stop()
                    recorder.release()
                }
                if (audioRecord === recorder) {
                    audioRecord = null
                }
                OverlayDiagnostics.recordMicStatus(active = false, detail = "Released")
                emitMetrics()
            }
        }
    }

    private fun startPlaybackLoop(scope: CoroutineScope) {
        audioPlayJob?.cancel()
        audioPlayJob = scope.launch(Dispatchers.IO) {
            val sampleRate = BidirectionalAudioMath.PLAYBACK_SAMPLE_RATE_HZ
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(9600)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .build()
            } catch (e: Exception) {
                Log.e(TAG, "AudioTrack creation failed", e)
                return@launch
            }

            audioTrack = track
            track.setVolume(1.0f)
            track.play()
            emitMetrics()

            val channel = playbackChannel ?: return@launch
            try {
                for (packet in channel) {
                    if (!isActive || !this@BidirectionalAudioPipeline.isActive.get()) break
                    val liveVoice = OverlayRuntimeBus.state.value.voiceConfig
                    when (packet) {
                        is PlaybackPacket.AudioChunk -> {
                            val stereoBytes = outputDspProcessor.processPcm16ToStereo(
                                input = packet.pcm24kMono,
                                length = packet.pcm24kMono.size,
                                playbackSpeed = liveVoice.playbackSpeed,
                                pitchSemitones = liveVoice.pitchSemitones,
                                resonanceFreqHz = liveVoice.resonanceFreqHz,
                                spatialSurround3d = liveVoice.spatialSurround3d,
                                eqBandGainsDb = liveVoice.eqBandGainsDb
                            )
                            val stereoValidBytes = outputDspProcessor.lastStereoValidBytes
                            if (stereoBytes.isNotEmpty() && stereoValidBytes > 0) {
                                val nowMs = System.currentTimeMillis()
                                if ((nowMs - lastPlaybackFrameMs) >= AUDIO_UI_THROTTLE_MS) {
                                    val analysis = playbackSpectrumAnalyzer.analyzePcm16(
                                        bytes = outputDspProcessor.latestMonoBuffer(),
                                        length = outputDspProcessor.lastMonoValidBytes,
                                        sampleRate = sampleRate,
                                        amplification = 1.25f
                                    )
                                    lastPlaybackFrameMs = nowMs
                                    onAudioFrame(analysis.rmsLevel, analysis.bands)
                                }
                                track.write(stereoBytes, 0, stereoValidBytes, AudioTrack.WRITE_BLOCKING)
                                val played = downlinkCount.incrementAndGet()
                                if (played == 1L || played % 20L == 0L) {
                                    emitMetrics()
                                }
                            }
                        }

                        PlaybackPacket.EndOfTurn -> {
                            val trailing = outputDspProcessor.flushTrailingToStereo(
                                pitchSemitones = liveVoice.pitchSemitones,
                                resonanceFreqHz = liveVoice.resonanceFreqHz,
                                spatialSurround3d = liveVoice.spatialSurround3d,
                                eqBandGainsDb = liveVoice.eqBandGainsDb
                            )
                            val trailingValid = outputDspProcessor.lastStereoValidBytes
                            if (trailing.isNotEmpty() && trailingValid > 0) {
                                track.write(trailing, 0, trailingValid, AudioTrack.WRITE_BLOCKING)
                            }
                            isPlaybackDraining.set(false)
                            lastPlaybackFrameMs = 0L
                            onPlaybackTurnDrained()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "AudioTrack playback loop ended", e)
            }
        }
    }

    private fun attachHardwareAudioEffects(audioSessionId: Int) {
        if (AcousticEchoCanceler.isAvailable()) {
            echoCanceler = runCatching {
                AcousticEchoCanceler.create(audioSessionId)?.apply { enabled = true }
            }.getOrNull()
            aecActive = echoCanceler?.enabled == true
        }
        if (NoiseSuppressor.isAvailable()) {
            noiseSuppressor = runCatching {
                NoiseSuppressor.create(audioSessionId)?.apply { enabled = true }
            }.getOrNull()
            nsActive = noiseSuppressor?.enabled == true
        }
        if (AutomaticGainControl.isAvailable()) {
            gainControl = runCatching {
                AutomaticGainControl.create(audioSessionId)?.apply { enabled = true }
            }.getOrNull()
            agcActive = gainControl?.enabled == true
        }
    }

    private fun releaseAudioEffects() {
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
        runCatching { gainControl?.release() }
        gainControl = null
    }

    private fun releaseAudioHardware() {
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null

        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }

    private fun emitMetrics() {
        onMetricsChanged(
            AudioStreamMetrics(
                isCaptureRunning = audioRecord != null && isActive.get(),
                isPlaybackRunning = audioTrack != null && isActive.get(),
                isMuted = isMuted.get(),
                aecEnabled = aecActive,
                noiseSuppressorEnabled = nsActive,
                agcEnabled = agcActive,
                uplinkChunksSent = uplinkCount.get(),
                downlinkChunksPlayed = downlinkCount.get()
            )
        )
    }

    companion object {
        private const val TAG = "BidiAudioPipeline"
        private const val AUDIO_UI_THROTTLE_MS = 28L
        private const val BARGE_IN_UI_THRESHOLD = 0.34f
        const val SILENCE_TIMEOUT_MS = 12_000L
        private const val SILENCE_RMS_THRESHOLD = 0.035f
    }
}
