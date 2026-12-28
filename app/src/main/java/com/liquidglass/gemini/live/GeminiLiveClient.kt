package com.liquidglass.gemini.live

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import com.liquidglass.gemini.model.OverlayRuntimeBus
import com.liquidglass.gemini.model.RichWidgetData
import com.liquidglass.gemini.model.VoiceCustomizationConfig
import com.liquidglass.gemini.model.VoicePresets
import com.liquidglass.gemini.model.VoiceSessionState
import com.liquidglass.gemini.photos.MatchedPhotoVisual
import com.liquidglass.gemini.system.OverlayDiagnostics
import com.liquidglass.gemini.tools.PersonalContextTools
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bi-directional OkHttp WebSocket client for the Gemini Live API (`BidiGenerateContent` v1beta).
 *
 * Delegates hardware audio I/O to [BidirectionalAudioPipeline]:
 * - Full-duplex 16kHz mono PCM16 microphone streaming (40ms frames) with AudioFocus,
 *   `MODE_IN_COMMUNICATION`, hardware AEC/NS/AGC, and WebSocket queue backpressure guarding.
 * - Low-latency 24kHz stereo PCM16 response playback with instant barge-in flushing and
 *   end-of-turn AudioTrack drain synchronization.
 * - Live input & output audio transcription (`inputAudioTranscription` & `outputAudioTranscription`).
 * - Screen JPEG context streaming (`realtimeInput.video`) and tool execution responses.
 */
class GeminiLiveClient(
    private val context: Context,
    private val onStateChanged: (VoiceSessionState, String?) -> Unit,
    private val onTranscriptDelta: (String, Boolean) -> Unit,
    private val onAudioFrame: (Float, List<Float>) -> Unit,
    private val onRichWidget: (RichWidgetData) -> Unit,
    private val onUserTranscriptDelta: (String) -> Unit = {},
    private val onMuteStateChanged: (Boolean) -> Unit = {},
    private val onMetricsChanged: (AudioStreamMetrics) -> Unit = {}
) : GeminiLiveVoiceSession {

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

    private val audioPipeline = BidirectionalAudioPipeline(
        context = context,
        onUplinkPcmChunk = { pcmBuffer, length ->
            sendUplinkPcmChunk(pcmBuffer, length)
        },
        onAudioStreamPaused = {
            sendAudioStreamEnd()
        },
        onAudioFrame = onAudioFrame,
        onPlaybackTurnDrained = {
            if (isRunning.get() && isSetupComplete.get()) {
                val listeningBadge = if (isMuted()) "Mic Muted" else "Listening…"
                onStateChanged(VoiceSessionState.LISTENING, listeningBadge)
            }
        },
        onCaptureError = { errorMsg ->
            OverlayDiagnostics.recordMicStatus(active = false, detail = errorMsg)
            onStateChanged(VoiceSessionState.ERROR, errorMsg)
        },
        onMetricsChanged = onMetricsChanged,
        onSilenceTimeout = {
            stopListeningAndRelease("12s silence timeout")
        }
    )

    private var scope: CoroutineScope? = null
    private var reconnectJob: Job? = null
    private var webSocket: WebSocket? = null

    private val isRunning = AtomicBoolean(false)
    private val isSetupComplete = AtomicBoolean(false)
    private val hasReceivedAudioInTurn = AtomicBoolean(false)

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
    private var reconnectAttempts: Int = 0

    override fun isActive(): Boolean = isRunning.get()

    override fun isMuted(): Boolean = audioPipeline.isMuted()

    override fun isPlaceholderMode(): Boolean = false

    override fun startSession(
        apiKey: String,
        initialScreenJpeg: ByteArray?,
        initialScreenContext: String?,
        initialTextPrompt: String?,
        voiceConfig: VoiceCustomizationConfig
    ) {
        if (apiKey.isBlank()) {
            onStateChanged(VoiceSessionState.ERROR, "Enter your Gemini API key in Engine setup first.")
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
        hasReceivedAudioInTurn.set(false)
        activeApiKey = apiKey.trim()
        activeVoiceConfig = voiceConfig
        activeModelIndex = 0
        reconnectAttempts = 0
        latestScreenJpeg = initialScreenJpeg
        pendingScreenJpeg = initialScreenJpeg
        val cleanCtx = initialScreenContext?.trim()?.takeIf { it.isNotEmpty() }
        latestScreenContext = cleanCtx
        pendingScreenContext = cleanCtx
        pendingTextPrompt = initialTextPrompt
        queuedMatchedVisuals.clear()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        onMuteStateChanged(false)

        onStateChanged(VoiceSessionState.CONNECTING, "Connecting to Gemini Live…")
        openWebSocketForCurrentModel()
    }

    override fun setMuted(muted: Boolean) {
        if (!isRunning.get()) return
        audioPipeline.setMuted(muted)
        onMuteStateChanged(muted)
        if (isSetupComplete.get() && !hasReceivedAudioInTurn.get()) {
            onStateChanged(
                VoiceSessionState.LISTENING,
                if (muted) "Mic Muted" else "Listening…"
            )
        }
    }

    override fun interruptPlayback() {
        if (!isRunning.get()) return
        hasReceivedAudioInTurn.set(false)
        audioPipeline.flushPlayback()
        if (isSetupComplete.get()) {
            onStateChanged(
                VoiceSessionState.LISTENING,
                if (isMuted()) "Mic Muted" else "Listening…"
            )
        }
    }

    private fun openWebSocketForCurrentModel() {
        val modelName = GeminiLiveProtocol.LIVE_MODEL_CANDIDATES[activeModelIndex]
        val wsUrl = "$BIDI_ENDPOINT?key=$activeApiKey"
        val request = Request.Builder().url(wsUrl).build()

        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "Gemini Live WebSocket opened ($modelName)")
                sendSetupMessage(webSocket, modelName)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerMessage(webSocket, text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: okio.ByteString) {
                handleServerMessage(webSocket, bytes.utf8())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "Gemini Live closing: $code $reason")
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket !== this@GeminiLiveClient.webSocket) return
                Log.d(TAG, "Gemini Live closed: $code $reason")
                if (isRunning.get() && !isSetupComplete.get() &&
                    activeModelIndex + 1 < GeminiLiveProtocol.LIVE_MODEL_CANDIDATES.size
                ) {
                    activeModelIndex++
                    Log.w(TAG, "Retrying Gemini Live with fallback model ${GeminiLiveProtocol.LIVE_MODEL_CANDIDATES[activeModelIndex]}")
                    openWebSocketForCurrentModel()
                    return
                }
                if (isRunning.get() && code != 1000 && attemptTransientReconnect("Connection closed ($code)")) {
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

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== this@GeminiLiveClient.webSocket) return
                val errMsg = response?.message?.takeIf { it.isNotBlank() }
                    ?: t.localizedMessage
                    ?: "WebSocket connection failed"
                Log.e(TAG, "Gemini Live failure: $errMsg", t)

                val httpCode = response?.code ?: 0
                val isAuthOrClientError = httpCode in 400..499
                if (isRunning.get() && !isAuthOrClientError && attemptTransientReconnect(errMsg)) {
                    return
                }

                isRunning.set(false)
                isSetupComplete.set(false)
                hasReceivedAudioInTurn.set(false)
                this@GeminiLiveClient.webSocket = null
                audioPipeline.stop()
                scope?.cancel()
                scope = null
                onMuteStateChanged(false)
                onAudioFrame(0f, AudioSpectrumAnalyzer.EMPTY_SPECTRUM)
                onStateChanged(VoiceSessionState.ERROR, "Live error: $errMsg")
            }
        })
    }

    private fun attemptTransientReconnect(reason: String): Boolean {
        if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS || !isRunning.get()) return false
        val sessionScope = scope ?: return false
        reconnectAttempts++
        val backoffMs = 750L * reconnectAttempts
        isSetupComplete.set(false)
        webSocket = null
        Log.w(TAG, "Transient Live drop ($reason). Reconnecting attempt $reconnectAttempts in ${backoffMs}ms")
        onStateChanged(VoiceSessionState.CONNECTING, "Reconnecting ($reconnectAttempts/$MAX_RECONNECT_ATTEMPTS)…")
        reconnectJob?.cancel()
        reconnectJob = sessionScope.launch {
            delay(backoffMs)
            if (isRunning.get()) {
                openWebSocketForCurrentModel()
            }
        }
        return true
    }

    override fun sendTextTurn(
        apiKey: String,
        prompt: String,
        screenJpeg: ByteArray?,
        screenContext: String?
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
        val payload = GeminiLiveProtocol.buildClientTextTurnPayload(prompt, turnComplete = true)
        webSocket?.send(payload.toString())
        onStateChanged(VoiceSessionState.THINKING, "Asking Gemini…")
    }

    override fun sendScreenSnapshot(jpegBytes: ByteArray) {
        latestScreenJpeg = jpegBytes
        if (!isRunning.get()) return
        if (!isSetupComplete.get()) {
            pendingScreenJpeg = jpegBytes
            return
        }
        val base64Jpeg = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val payload = GeminiLiveProtocol.buildRealtimeVideoFramePayload(base64Jpeg)
        webSocket?.send(payload.toString())
    }

    override fun sendScreenContext(contextSummary: String) {
        val clean = contextSummary.trim()
        if (clean.isEmpty()) return
        latestScreenContext = clean
        if (!isRunning.get()) return
        if (!isSetupComplete.get()) {
            pendingScreenContext = clean
            return
        }
        val payload = GeminiLiveProtocol.buildClientTextTurnPayload(clean, turnComplete = false)
        webSocket?.send(payload.toString())
    }

    override fun stopSession() {
        stopListeningAndRelease("stopSession")
    }

    fun stopListeningAndRelease(reason: String) {
        Log.d(TAG, "stopListeningAndRelease($reason)")
        OverlayDiagnostics.recordMicStatus(active = false, detail = reason)
        stopSessionInternal(notifyIdle = true)
    }

    private fun stopSessionInternal(notifyIdle: Boolean) {
        isRunning.set(false)
        isSetupComplete.set(false)
        hasReceivedAudioInTurn.set(false)
        reconnectJob?.cancel()
        reconnectJob = null
        latestScreenJpeg = null
        latestScreenContext = null
        pendingScreenJpeg = null
        pendingScreenContext = null
        pendingTextPrompt = null
        queuedMatchedVisuals.clear()
        runCatching {
            webSocket?.close(1000, "User stopped session")
        }
        webSocket = null
        audioPipeline.stop()
        scope?.cancel()
        scope = null
        onMuteStateChanged(false)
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

        val setupPayload = GeminiLiveProtocol.buildSetupPayload(
            modelName = modelName,
            voiceName = voicePreset.geminiVoiceName,
            systemInstructionText = fullInstruction,
            toolDeclarations = PersonalContextTools.buildToolDeclarationsJson()
        )
        ws.send(setupPayload.toString())
    }

    private fun sendUplinkPcmChunk(pcmBuffer: ByteArray, length: Int) {
        if (!isRunning.get() || !isSetupComplete.get()) return
        val ws = webSocket ?: return
        if (!BidirectionalAudioMath.shouldSendUplinkChunk(ws.queueSize())) {
            Log.w(TAG, "Dropping uplink PCM frame due to WebSocket backpressure (${ws.queueSize()} bytes)")
            return
        }
        val b64 = GeminiLiveProtocol.encodePcmBase64(pcmBuffer, length)
        val payload = GeminiLiveProtocol.buildRealtimeAudioPayload(
            base64Pcm = b64,
            sampleRateHz = BidirectionalAudioMath.MIC_SAMPLE_RATE_HZ
        )
        ws.send(payload.toString())
    }

    private fun sendAudioStreamEnd() {
        if (!isRunning.get() || !isSetupComplete.get()) return
        webSocket?.send(GeminiLiveProtocol.buildAudioStreamEndPayload().toString())
    }

    private fun handleServerMessage(ws: WebSocket, rawJson: String) {
        val parsed = GeminiLiveProtocol.parseServerMessage(rawJson)
        if (parsed == null) {
            Log.w(TAG, "Malformed JSON from Gemini Live")
            return
        }

        if (parsed.isSetupComplete) {
            isSetupComplete.set(true)
            reconnectAttempts = 0
            pendingScreenJpeg?.let {
                sendScreenSnapshot(it)
                pendingScreenJpeg = null
            }
            pendingScreenContext = null

            val sessionScope = scope
            if (sessionScope != null) {
                val hasMicPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                audioPipeline.start(
                    scope = sessionScope,
                    enableMicrophone = hasMicPerm,
                    enablePlayback = true
                )
            }

            val queuedPrompt = pendingTextPrompt
            pendingTextPrompt = null
            if (!queuedPrompt.isNullOrBlank()) {
                sendClientTextContent(queuedPrompt)
            } else {
                onStateChanged(VoiceSessionState.LISTENING, "Listening…")
            }
            return
        }

        parsed.toolCallJson?.let { toolCall ->
            handleToolCalls(ws, toolCall)
            return
        }

        if (parsed.interrupted) {
            hasReceivedAudioInTurn.set(false)
            audioPipeline.flushPlayback()
            onStateChanged(
                VoiceSessionState.LISTENING,
                if (isMuted()) "Mic Muted" else "Listening…"
            )
        }

        if (parsed.inputTranscriptDelta.isNotEmpty()) {
            onUserTranscriptDelta(parsed.inputTranscriptDelta)
        }

        if (parsed.outputTranscriptDelta.isNotEmpty()) {
            onTranscriptDelta(parsed.outputTranscriptDelta, false)
        }

        if (parsed.modelTextDelta.isNotEmpty()) {
            onTranscriptDelta(parsed.modelTextDelta, false)
        }

        if (parsed.pcm24kAudioBase64Chunks.isNotEmpty()) {
            hasReceivedAudioInTurn.set(true)
            onStateChanged(VoiceSessionState.SPEAKING, "Speaking")
            for (b64Chunk in parsed.pcm24kAudioBase64Chunks) {
                val pcmBytes = Base64.decode(b64Chunk, Base64.DEFAULT)
                audioPipeline.enqueuePlaybackPcm(pcmBytes)
            }
        }

        if (parsed.turnComplete) {
            val playedAudioThisTurn = hasReceivedAudioInTurn.getAndSet(false)
            onTranscriptDelta("", true)
            if (playedAudioThisTurn) {
                // Wait for AudioTrack to finish draining trailing turn audio before flipping to Listening
                audioPipeline.enqueueTurnEnd()
            } else if (isRunning.get()) {
                onStateChanged(
                    VoiceSessionState.LISTENING,
                    if (isMuted()) "Mic Muted" else "Listening…"
                )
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
            var sentVisualCount = 0
            while (sentVisualCount < 2) {
                val visual = queuedMatchedVisuals.poll() ?: break
                val b64 = Base64.encodeToString(visual.jpegBytes, Base64.NO_WRAP)
                ws.send(GeminiLiveProtocol.buildRealtimeVideoFramePayload(b64).toString())
                ws.send(
                    GeminiLiveProtocol.buildClientTextTurnPayload(
                        prompt = "[MATCHED PERSONAL GALLERY PHOTO ATTACHED ABOVE: \"${visual.displayName}\" (${(visual.score * 100f).toInt()}% match)]",
                        turnComplete = false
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

    companion object {
        private const val TAG = "GeminiLiveClient"
        private const val MAX_RECONNECT_ATTEMPTS = 2
        private const val BIDI_ENDPOINT =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
    }
}
