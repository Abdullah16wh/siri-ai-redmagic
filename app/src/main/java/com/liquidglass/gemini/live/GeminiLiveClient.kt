package com.liquidglass.gemini.live

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import com.liquidglass.gemini.model.OverlayRuntimeBus
import com.liquidglass.gemini.model.RichWidgetData
import com.liquidglass.gemini.model.VoiceCustomizationConfig
import com.liquidglass.gemini.model.VoicePresets
import com.liquidglass.gemini.model.VoiceSessionState
import com.liquidglass.gemini.photos.MatchedPhotoVisual
import com.liquidglass.gemini.tools.PersonalContextTools
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bi-directional OkHttp WebSocket client for the Gemini Live API (`BidiGenerateContent`).
 *
 * - Captures 16kHz mono PCM16 microphone audio via [AudioRecord] using
 *   [MediaRecorder.AudioSource.VOICE_COMMUNICATION] + hardware echo cancellation.
 * - Streams 24kHz PCM16 response audio through stereo [AudioTrack] with real-time pitch,
 *   resonance, and binaural spatial 3D surround DSP.
 * - Streams compressed JPEG screen snapshots for screen-aware answers.
 * - Executes tool calls (`search_user_photos`, `render_rich_widget`) and returns function responses.
 */
class GeminiLiveClient(
    private val context: Context,
    private val onStateChanged: (VoiceSessionState, String?) -> Unit,
    private val onTranscriptDelta: (String, Boolean) -> Unit,
    private val onAudioFrame: (Float, List<Float>) -> Unit,
    private val onRichWidget: (RichWidgetData) -> Unit
) {

    private val okHttpClient = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val queuedMatchedVisuals = ConcurrentLinkedQueue<MatchedPhotoVisual>()

    private val tools = PersonalContextTools(
        context = context,
        onRenderRichWidget = onRichWidget,
        apiKeyProvider = { activeApiKey },
        liveScreenJpegProvider = { latestScreenJpeg },
        liveScreenContextProvider = {
            latestScreenContext ?: OverlayRuntimeBus.state.value.screenContextSummary.takeIf { it.isNotBlank() }
        },
        onMatchedVisuals = { visuals ->
            queuedMatchedVisuals.addAll(visuals)
        }
    )
    private val micSpectrumAnalyzer = AudioSpectrumAnalyzer()
    private val playbackSpectrumAnalyzer = AudioSpectrumAnalyzer()
    private val outputDspProcessor = VoiceAudioDspProcessor(PLAYBACK_SAMPLE_RATE)

    private var scope: CoroutineScope? = null
    private var webSocket: WebSocket? = null
    private var audioRecordJob: Job? = null
    private var audioPlayJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var audioTrack: AudioTrack? = null
    private var playbackChannel: Channel<ByteArray>? = null

    private val isRunning = AtomicBoolean(false)
    private val isSetupComplete = AtomicBoolean(false)
    @Volatile
    private var lastPlaybackFrameMs = 0L
    @Volatile
    private var latestScreenJpeg: ByteArray? = null
    @Volatile
    private var latestScreenContext: String? = null
    private var pendingScreenJpeg: ByteArray? = null
    private var pendingScreenContext: String? = null
    private var pendingTextPrompt: String? = null
    private var activeApiKey: String = ""
    private var activeVoiceConfig: VoiceCustomizationConfig = VoiceCustomizationConfig()
    private var activeModelIndex: Int = 0

    fun isActive(): Boolean = isRunning.get()

    fun startSession(
        apiKey: String,
        initialScreenJpeg: ByteArray? = null,
        initialScreenContext: String? = null,
        initialTextPrompt: String? = null,
        voiceConfig: VoiceCustomizationConfig = VoiceCustomizationConfig()
    ) {
        if (apiKey.isBlank()) {
            onStateChanged(VoiceSessionState.ERROR, "Enter your Gemini API key in LiquidGlassGemini first.")
            return
        }
        if (initialTextPrompt == null && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            onStateChanged(VoiceSessionState.ERROR, "Microphone permission required for Gemini Live voice.")
            return
        }

        stopSessionInternal(notifyIdle = false)
        isRunning.set(true)
        isSetupComplete.set(false)
        activeApiKey = apiKey.trim()
        activeVoiceConfig = voiceConfig
        activeModelIndex = 0
        latestScreenJpeg = initialScreenJpeg
        pendingScreenJpeg = initialScreenJpeg
        val cleanCtx = initialScreenContext?.trim()?.takeIf { it.isNotEmpty() }
        latestScreenContext = cleanCtx
        pendingScreenContext = cleanCtx
        pendingTextPrompt = initialTextPrompt
        queuedMatchedVisuals.clear()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        playbackChannel = Channel(capacity = Channel.UNLIMITED)

        onStateChanged(VoiceSessionState.CONNECTING, "Connecting to Gemini Live…")
        openWebSocketForCurrentModel()
    }

    private fun openWebSocketForCurrentModel() {
        val wsUrl = "$BIDI_ENDPOINT?key=$activeApiKey"
        val request = Request.Builder().url(wsUrl).build()

        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                Log.d(TAG, "Gemini Live WebSocket opened (${LIVE_MODELS[activeModelIndex]})")
                sendSetupMessage(ws, LIVE_MODELS[activeModelIndex])
            }

            override fun onMessage(ws: WebSocket, text: String) {
                handleServerMessage(ws, text)
            }

            override fun onMessage(ws: WebSocket, bytes: okio.ByteString) {
                handleServerMessage(ws, bytes.utf8())
            }

            override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "Gemini Live closing: $code $reason")
                ws.close(1000, null)
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "Gemini Live closed: $code $reason")
                if (isRunning.get() && !isSetupComplete.get() && activeModelIndex + 1 < LIVE_MODELS.size) {
                    activeModelIndex++
                    Log.w(TAG, "Retrying Gemini Live with fallback model ${LIVE_MODELS[activeModelIndex]}")
                    openWebSocketForCurrentModel()
                    return
                }
                if (isRunning.get()) {
                    val closeDetail = reason.takeIf { it.isNotBlank() && code != 1000 }
                    stopSession()
                    if (closeDetail != null) {
                        onStateChanged(VoiceSessionState.ERROR, "Gemini Live ($code): $closeDetail")
                    }
                }
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                val errMsg = response?.message?.takeIf { it.isNotBlank() }
                    ?: t.localizedMessage
                    ?: "WebSocket connection failed"
                Log.e(TAG, "Gemini Live failure: $errMsg", t)
                isRunning.set(false)
                isSetupComplete.set(false)
                webSocket = null
                cleanupAudio()
                scope?.cancel()
                scope = null
                lastPlaybackFrameMs = 0L
                onAudioFrame(0f, AudioSpectrumAnalyzer.EMPTY_SPECTRUM)
                onStateChanged(VoiceSessionState.ERROR, "Live error: $errMsg")
            }
        })
    }

    fun sendTextTurn(
        apiKey: String,
        prompt: String,
        screenJpeg: ByteArray? = null,
        screenContext: String? = null
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) return
        if (!isRunning.get()) {
            startSession(
                apiKey = apiKey,
                initialScreenJpeg = screenJpeg,
                initialScreenContext = screenContext,
                initialTextPrompt = cleanPrompt,
                voiceConfig = OverlayRuntimeBus.state.value.voiceConfig
            )
            return
        }
        screenJpeg?.let { sendScreenSnapshot(it) }
        val composedPrompt = GeminiRestClient.buildScreenAwarePrompt(cleanPrompt, screenContext)
        sendClientTextContent(composedPrompt)
    }

    private fun sendClientTextContent(prompt: String) {
        val turn = JSONObject()
            .put("role", "user")
            .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
        val payload = JSONObject().put(
            "clientContent",
            JSONObject()
                .put("turns", JSONArray().put(turn))
                .put("turnComplete", true)
        )
        webSocket?.send(payload.toString())
        onStateChanged(VoiceSessionState.THINKING, "Asking Gemini…")
    }

    fun sendScreenSnapshot(jpegBytes: ByteArray) {
        latestScreenJpeg = jpegBytes
        if (!isRunning.get()) return
        if (!isSetupComplete.get()) {
            pendingScreenJpeg = jpegBytes
            return
        }
        val base64Jpeg = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val payload = JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "mediaChunks",
                JSONArray().put(
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", base64Jpeg)
                )
            )
        )
        webSocket?.send(payload.toString())
    }

    fun sendScreenContext(contextSummary: String) {
        val clean = contextSummary.trim()
        if (clean.isEmpty()) return
        latestScreenContext = clean
        if (!isRunning.get()) return
        if (!isSetupComplete.get()) {
            pendingScreenContext = clean
            return
        }
        val turn = JSONObject()
            .put("role", "user")
            .put("parts", JSONArray().put(JSONObject().put("text", clean)))
        val payload = JSONObject().put(
            "clientContent",
            JSONObject()
                .put("turns", JSONArray().put(turn))
                .put("turnComplete", false)
        )
        webSocket?.send(payload.toString())
    }

    fun stopSession() {
        stopSessionInternal(notifyIdle = true)
    }

    private fun stopSessionInternal(notifyIdle: Boolean) {
        isRunning.set(false)
        isSetupComplete.set(false)
        latestScreenJpeg = null
        latestScreenContext = null
        pendingScreenJpeg = null
        pendingScreenContext = null
        pendingTextPrompt = null
        queuedMatchedVisuals.clear()
        try {
            webSocket?.close(1000, "User stopped session")
        } catch (_: Exception) {
        }
        webSocket = null
        cleanupAudio()
        scope?.cancel()
        scope = null
        lastPlaybackFrameMs = 0L
        if (notifyIdle) {
            onAudioFrame(0f, AudioSpectrumAnalyzer.EMPTY_SPECTRUM)
            onStateChanged(VoiceSessionState.IDLE, null)
        }
    }

    private fun sendSetupMessage(ws: WebSocket, modelName: String) {
        val voicePreset = VoicePresets.byIndex(activeVoiceConfig.voiceIndex)
        val paceDesc = when {
            activeVoiceConfig.pace < 0.88f -> "measured and unhurried"
            activeVoiceConfig.pace > 1.15f -> "brisk and energetic"
            else -> "natural balanced"
        }
        val expressDesc = when {
            activeVoiceConfig.expressivity < 0.30f -> "calm, steady, and concise"
            activeVoiceConfig.expressivity > 0.70f -> "warm, expressive, and lively"
            else -> "friendly and conversational"
        }
        val baseInstruction = "You are Gemini inside a sleek translucent Android Liquid Glass overlay. Speak in a ${activeVoiceConfig.accent.displayName} accent with a $paceDesc pace and $expressDesc tone. Keep answers crisp (1-3 sentences). Use any attached screenshot, visible screen UI hierarchy/metadata, and personal photo embedding matches to ground answers directly in what is open on screen. You have full access to: cross_reference_screen_with_photos, search_user_photos, get_calendar_events, get_live_weather, manage_timer, control_media, get_device_status, open_maps_or_link, calculate_or_convert, and render_rich_widget (supporting SPORTS, WEATHER, FLIGHT, CALENDAR, TIMER, MEDIA, STOCK, NAVIGATION, PHOTO_RECALL, SMART_HOME, TRANSLATION, ACTION_RESULT)."
        val initialContext = pendingScreenContext
        val fullInstruction = if (!initialContext.isNullOrBlank()) {
            "$baseInstruction\n\n$initialContext"
        } else {
            baseInstruction
        }
        val systemInstruction = JSONObject().put(
            "parts",
            JSONArray().put(
                JSONObject().put(
                    "text",
                    fullInstruction
                )
            )
        )

        val speechConfig = JSONObject().put(
            "voiceConfig",
            JSONObject().put(
                "prebuiltVoiceConfig",
                JSONObject().put("voiceName", voicePreset.geminiVoiceName)
            )
        )

        val generationConfig = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put("speechConfig", speechConfig)

        val toolsArray = JSONArray().put(
            JSONObject().put("functionDeclarations", PersonalContextTools.buildToolDeclarationsJson())
        )

        val setupBody = JSONObject()
            .put("model", modelName)
            .put("generationConfig", generationConfig)
            .put("systemInstruction", systemInstruction)
            .put("tools", toolsArray)

        ws.send(JSONObject().put("setup", setupBody).toString())
    }

    private fun handleServerMessage(ws: WebSocket, rawJson: String) {
        val root = try {
            JSONObject(rawJson)
        } catch (e: Exception) {
            Log.w(TAG, "Malformed JSON from Gemini Live", e)
            return
        }

        if (root.has("setupComplete")) {
            isSetupComplete.set(true)
            pendingScreenJpeg?.let {
                sendScreenSnapshot(it)
                pendingScreenJpeg = null
            }
            pendingScreenContext = null
            startAudioPlaybackLoop()
            val queuedPrompt = pendingTextPrompt
            pendingTextPrompt = null
            if (!queuedPrompt.isNullOrBlank()) {
                sendClientTextContent(queuedPrompt)
            } else {
                onStateChanged(VoiceSessionState.LISTENING, "Listening…")
            }
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED
            ) {
                startMicrophoneStreamingLoop()
            }
            return
        }

        root.optJSONObject("toolCall")?.let { toolCall ->
            handleToolCalls(ws, toolCall)
            return
        }

        root.optJSONObject("serverContent")?.let { content ->
            if (content.optBoolean("interrupted", false)) {
                flushPlaybackAudio()
                onStateChanged(VoiceSessionState.LISTENING, "Listening…")
            }

            content.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let { delta ->
                onTranscriptDelta(delta, false)
            }

            content.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val text = part.optString("text", "")
                    if (text.isNotEmpty()) {
                        onTranscriptDelta(text, false)
                    }
                    val inlineData = part.optJSONObject("inlineData")
                    if (inlineData != null) {
                        val mime = inlineData.optString("mimeType", "")
                        val data = inlineData.optString("data", "")
                        if (mime.startsWith("audio/pcm") && data.isNotEmpty()) {
                            onStateChanged(VoiceSessionState.SPEAKING, "Speaking")
                            val pcmBytes = Base64.decode(data, Base64.DEFAULT)
                            playbackChannel?.trySend(pcmBytes)
                        }
                    }
                }
            }

            if (content.optBoolean("turnComplete", false)) {
                playbackChannel?.trySend(TURN_END_FLUSH_SENTINEL)
                onTranscriptDelta("", true)
                if (isRunning.get()) {
                    onStateChanged(VoiceSessionState.LISTENING, "Listening…")
                }
            }
        }
    }

    private fun handleToolCalls(ws: WebSocket, toolCall: JSONObject) {
        val calls = toolCall.optJSONArray("functionCalls") ?: return
        onStateChanged(VoiceSessionState.THINKING, "Running context tool…")
        scope?.launch {
            val responses = JSONArray()
            for (i in 0 until calls.length()) {
                val call = calls.optJSONObject(i) ?: continue
                val id = call.optString("id", "")
                val name = call.optString("name", "")
                val args = call.optJSONObject("args") ?: JSONObject()
                val result = tools.executeTool(name, args)
                responses.put(
                    JSONObject()
                        .put("id", id)
                        .put("name", name)
                        .put("response", result)
                )
            }
            // Stream any matched gallery photo thumbnails before sending toolResponse so Gemini
            // Live can visually cross-reference them alongside the live screen frame.
            var sentVisualCount = 0
            while (sentVisualCount < 2) {
                val visual = queuedMatchedVisuals.poll() ?: break
                val b64 = Base64.encodeToString(visual.jpegBytes, Base64.NO_WRAP)
                val imgFrame = JSONObject().put(
                    "realtimeInput",
                    JSONObject().put(
                        "mediaChunks",
                        JSONArray().put(
                            JSONObject()
                                .put("mimeType", "image/jpeg")
                                .put("data", b64)
                        )
                    )
                )
                ws.send(imgFrame.toString())
                val noteTurn = JSONObject()
                    .put("role", "user")
                    .put(
                        "parts",
                        JSONArray().put(
                            JSONObject().put(
                                "text",
                                "[MATCHED PERSONAL GALLERY PHOTO ATTACHED ABOVE: \"${visual.displayName}\" (${(visual.score * 100f).toInt()}% match)]"
                            )
                        )
                    )
                ws.send(
                    JSONObject().put(
                        "clientContent",
                        JSONObject()
                            .put("turns", JSONArray().put(noteTurn))
                            .put("turnComplete", false)
                    ).toString()
                )
                sentVisualCount++
            }
            queuedMatchedVisuals.clear()

            val toolResponseFrame = JSONObject().put(
                "toolResponse",
                JSONObject().put("functionResponses", responses)
            )
            ws.send(toolResponseFrame.toString())
        }
    }

    @SuppressLint("MissingPermission")
    private fun startMicrophoneStreamingLoop() {
        audioRecordJob?.cancel()
        audioRecordJob = scope?.launch(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(
                MIC_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(3200)

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                MIC_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                onStateChanged(VoiceSessionState.ERROR, "Unable to initialize 16kHz microphone.")
                recorder.release()
                return@launch
            }

            audioRecord = recorder
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(recorder.audioSessionId)?.apply {
                    enabled = true
                }
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(recorder.audioSessionId)?.apply {
                    enabled = true
                }
            }

            // 100ms chunks at 16kHz 16-bit mono = 3200 bytes
            val pcmBuffer = ByteArray(3200)
            try {
                recorder.startRecording()
                while (isActive && isRunning.get()) {
                    val read = recorder.read(pcmBuffer, 0, pcmBuffer.size)
                    if (read > 0) {
                        val analysis = micSpectrumAnalyzer.analyzePcm16(pcmBuffer, read, MIC_SAMPLE_RATE)
                        val playbackRecentlyActive = (System.currentTimeMillis() - lastPlaybackFrameMs) < 240L
                        if (!playbackRecentlyActive || analysis.rmsLevel > 0.36f) {
                            onAudioFrame(analysis.rmsLevel, analysis.bands)
                        }
                        val b64 = Base64.encodeToString(pcmBuffer, 0, read, Base64.NO_WRAP)
                        val frame = JSONObject().put(
                            "realtimeInput",
                            JSONObject().put(
                                "mediaChunks",
                                JSONArray().put(
                                    JSONObject()
                                        .put("mimeType", "audio/pcm;rate=$MIC_SAMPLE_RATE")
                                        .put("data", b64)
                                )
                            )
                        )
                        webSocket?.send(frame.toString())
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "AudioRecord streaming loop ended", e)
            }
        }
    }

    private fun startAudioPlaybackLoop() {
        audioPlayJob?.cancel()
        audioPlayJob = scope?.launch(Dispatchers.IO) {
            val minBuf = AudioTrack.getMinBufferSize(
                PLAYBACK_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(9600)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(PLAYBACK_SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioTrack = track
            track.play()

            val channel = playbackChannel ?: return@launch
            try {
                for (pcmBytes in channel) {
                    if (!isActive || !isRunning.get()) break
                    val liveVoice = OverlayRuntimeBus.state.value.voiceConfig
                    val stereoBytes = if (pcmBytes.isEmpty()) {
                        outputDspProcessor.flushTrailingToStereo(
                            pitchSemitones = liveVoice.pitchSemitones,
                            resonanceFreqHz = liveVoice.resonanceFreqHz,
                            spatialSurround3d = liveVoice.spatialSurround3d,
                            eqBandGainsDb = liveVoice.eqBandGainsDb
                        )
                    } else {
                        outputDspProcessor.processPcm16ToStereo(
                            input = pcmBytes,
                            length = pcmBytes.size,
                            playbackSpeed = liveVoice.playbackSpeed,
                            pitchSemitones = liveVoice.pitchSemitones,
                            resonanceFreqHz = liveVoice.resonanceFreqHz,
                            spatialSurround3d = liveVoice.spatialSurround3d,
                            eqBandGainsDb = liveVoice.eqBandGainsDb
                        )
                    }
                    val stereoValidBytes = outputDspProcessor.lastStereoValidBytes
                    if (stereoBytes.isNotEmpty() && stereoValidBytes > 0) {
                        val nowMs = System.currentTimeMillis()
                        if (pcmBytes.isEmpty() || (nowMs - lastPlaybackFrameMs) >= AUDIO_UI_THROTTLE_MS) {
                            val analysis = playbackSpectrumAnalyzer.analyzePcm16(
                                bytes = outputDspProcessor.latestMonoBuffer(),
                                length = outputDspProcessor.lastMonoValidBytes,
                                sampleRate = PLAYBACK_SAMPLE_RATE,
                                amplification = 1.25f
                            )
                            lastPlaybackFrameMs = nowMs
                            onAudioFrame(analysis.rmsLevel, analysis.bands)
                        }
                        track.write(stereoBytes, 0, stereoValidBytes)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "AudioTrack playback loop ended", e)
            }
        }
    }

    private fun flushPlaybackAudio() {
        try {
            while (playbackChannel?.tryReceive()?.isSuccess == true) {
                // Drain queued chunks on barge-in interruption
            }
            outputDspProcessor.reset()
            lastPlaybackFrameMs = 0L
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.play()
        } catch (_: Exception) {
        }
    }

    private fun cleanupAudio() {
        audioRecordJob?.cancel()
        audioRecordJob = null
        audioPlayJob?.cancel()
        audioPlayJob = null
        playbackChannel?.close()
        playbackChannel = null
        outputDspProcessor.reset()

        try {
            echoCanceler?.release()
        } catch (_: Exception) {
        }
        echoCanceler = null

        try {
            noiseSuppressor?.release()
        } catch (_: Exception) {
        }
        noiseSuppressor = null

        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null

        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null
    }

    companion object {
        private const val TAG = "GeminiLiveClient"
        private const val MIC_SAMPLE_RATE = 16000
        private const val PLAYBACK_SAMPLE_RATE = 24000
        private const val AUDIO_UI_THROTTLE_MS = 28L
        private val TURN_END_FLUSH_SENTINEL = ByteArray(0)
        private const val BIDI_ENDPOINT =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        private val LIVE_MODELS = listOf(
            "models/gemini-2.5-flash-native-audio-preview-09-2025",
            "models/gemini-2.0-flash-exp"
        )
    }
}
