package com.liquidglass.gemini.live

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Base64
import androidx.core.content.ContextCompat
import com.liquidglass.gemini.model.VoiceCustomizationConfig
import com.liquidglass.gemini.model.VoiceSessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Unified interface for real-time bidirectional Gemini Live voice sessions.
 */
interface GeminiLiveVoiceSession {
    fun isActive(): Boolean
    fun isMuted(): Boolean
    fun isPlaceholderMode(): Boolean

    fun startSession(
        apiKey: String,
        initialScreenJpeg: ByteArray? = null,
        initialScreenContext: String? = null,
        initialTextPrompt: String? = null,
        voiceConfig: VoiceCustomizationConfig = VoiceCustomizationConfig()
    )

    fun sendTextTurn(
        apiKey: String,
        prompt: String,
        screenJpeg: ByteArray? = null,
        screenContext: String? = null
    )

    fun sendScreenSnapshot(jpegBytes: ByteArray)
    fun sendScreenContext(contextSummary: String)
    fun setMuted(muted: Boolean)
    fun interruptPlayback()
    fun stopSession()
}

/**
 * Parsed server events from Gemini Live `BidiGenerateContent` WebSocket frames.
 */
data class ParsedLiveServerEvent(
    val isSetupComplete: Boolean = false,
    val toolCallJson: JSONObject? = null,
    val interrupted: Boolean = false,
    val inputTranscriptDelta: String = "",
    val outputTranscriptDelta: String = "",
    val modelTextDelta: String = "",
    val pcm24kAudioBase64Chunks: List<String> = emptyList(),
    val turnComplete: Boolean = false
)

/**
 * Pure-Kotlin JSON wire protocol builder and parser for Gemini Live `BidiGenerateContent` v1beta.
 */
object GeminiLiveProtocol {

    val LIVE_MODEL_CANDIDATES: List<String> = listOf(
        "models/gemini-2.5-flash-native-audio-preview-12-2025",
        "models/gemini-2.5-flash-native-audio-preview-09-2025"
    )

    fun buildSetupPayload(
        modelName: String,
        voiceName: String,
        systemInstructionText: String,
        toolDeclarations: JSONArray
    ): JSONObject {
        val systemInstruction = JSONObject().put(
            "parts",
            JSONArray().put(JSONObject().put("text", systemInstructionText))
        )

        val speechConfig = JSONObject().put(
            "voiceConfig",
            JSONObject().put(
                "prebuiltVoiceConfig",
                JSONObject().put("voiceName", voiceName)
            )
        )

        val generationConfig = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put("speechConfig", speechConfig)

        val toolsArray = JSONArray().put(
            JSONObject().put("functionDeclarations", toolDeclarations)
        )

        val setupBody = JSONObject()
            .put("model", modelName)
            .put("generationConfig", generationConfig)
            .put("systemInstruction", systemInstruction)
            .put("tools", toolsArray)
            .put("inputAudioTranscription", JSONObject())
            .put("outputAudioTranscription", JSONObject())

        return JSONObject().put("setup", setupBody)
    }

    fun buildRealtimeAudioPayload(
        base64Pcm: String,
        sampleRateHz: Int = BidirectionalAudioMath.MIC_SAMPLE_RATE_HZ
    ): JSONObject {
        val audioBlob = JSONObject()
            .put("mimeType", "audio/pcm;rate=$sampleRateHz")
            .put("data", base64Pcm)
        return JSONObject().put(
            "realtimeInput",
            JSONObject().put("audio", audioBlob)
        )
    }

    fun buildAudioStreamEndPayload(): JSONObject {
        return JSONObject().put(
            "realtimeInput",
            JSONObject().put("audioStreamEnd", true)
        )
    }

    fun buildRealtimeVideoFramePayload(base64Jpeg: String): JSONObject {
        val videoBlob = JSONObject()
            .put("mimeType", "image/jpeg")
            .put("data", base64Jpeg)
        return JSONObject().put(
            "realtimeInput",
            JSONObject().put("video", videoBlob)
        )
    }

    fun buildClientTextTurnPayload(prompt: String, turnComplete: Boolean = true): JSONObject {
        val turn = JSONObject()
            .put("role", "user")
            .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
        return JSONObject().put(
            "clientContent",
            JSONObject()
                .put("turns", JSONArray().put(turn))
                .put("turnComplete", turnComplete)
        )
    }

    fun parseServerMessage(rawJson: String): ParsedLiveServerEvent? {
        val root = try {
            JSONObject(rawJson)
        } catch (_: Exception) {
            return null
        }

        if (root.has("setupComplete")) {
            return ParsedLiveServerEvent(isSetupComplete = true)
        }

        root.optJSONObject("toolCall")?.let { toolCall ->
            return ParsedLiveServerEvent(toolCallJson = toolCall)
        }

        val content = root.optJSONObject("serverContent") ?: return ParsedLiveServerEvent()
        val interrupted = content.optBoolean("interrupted", false)
        val turnComplete = content.optBoolean("turnComplete", false)
        val inputTranscript = content.optJSONObject("inputTranscription")?.optString("text", "").orEmpty()
        val outputTranscript = content.optJSONObject("outputTranscription")?.optString("text", "").orEmpty()

        val textBuilder = StringBuilder()
        val audioChunks = ArrayList<String>()
        content.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val text = part.optString("text", "")
                if (text.isNotEmpty()) {
                    textBuilder.append(text)
                }
                val inlineData = part.optJSONObject("inlineData")
                if (inlineData != null) {
                    val mime = inlineData.optString("mimeType", "")
                    val data = inlineData.optString("data", "")
                    if (mime.startsWith("audio/pcm") && data.isNotEmpty()) {
                        audioChunks.add(data)
                    }
                }
            }
        }

        return ParsedLiveServerEvent(
            interrupted = interrupted,
            inputTranscriptDelta = inputTranscript,
            outputTranscriptDelta = outputTranscript,
            modelTextDelta = textBuilder.toString(),
            pcm24kAudioBase64Chunks = audioChunks,
            turnComplete = turnComplete
        )
    }

    fun encodePcmBase64(buffer: ByteArray, length: Int): String =
        Base64.encodeToString(buffer, 0, length, Base64.NO_WRAP)
}

/**
 * Local microphone placeholder session used when Firebase AI Logic is not enabled and no
 * user-supplied Gemini API key is configured. Captures live 16kHz microphone audio via
 * [BidirectionalAudioPipeline] so real-time voice metering and mute controls work on-device,
 * while surfacing clearly labeled sample guidance explaining how to enable cloud Gemini Live.
 */
class LocalMicPlaceholderLiveSession(
    private val context: Context,
    private val onStateChanged: (VoiceSessionState, String?) -> Unit,
    private val onUserTranscriptDelta: (String) -> Unit,
    private val onTranscriptDelta: (String, Boolean) -> Unit,
    private val onAudioFrame: (Float, List<Float>) -> Unit,
    private val onMuteStateChanged: (Boolean) -> Unit = {},
    private val onMetricsChanged: (AudioStreamMetrics) -> Unit = {}
) : GeminiLiveVoiceSession {

    private val running = AtomicBoolean(false)
    private var scope: CoroutineScope? = null

    private val audioPipeline = BidirectionalAudioPipeline(
        context = context,
        onUplinkPcmChunk = { _, _ -> /* Local preview capture only until cloud AI is connected */ },
        onAudioStreamPaused = { /* No remote VAD to flush in local mode */ },
        onAudioFrame = onAudioFrame,
        onPlaybackTurnDrained = { },
        onCaptureError = { err ->
            onStateChanged(VoiceSessionState.ERROR, err)
        },
        onMetricsChanged = onMetricsChanged
    )

    override fun isActive(): Boolean = running.get()

    override fun isMuted(): Boolean = audioPipeline.isMuted()

    override fun isPlaceholderMode(): Boolean = true

    override fun startSession(
        apiKey: String,
        initialScreenJpeg: ByteArray?,
        initialScreenContext: String?,
        initialTextPrompt: String?,
        voiceConfig: VoiceCustomizationConfig
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            onStateChanged(VoiceSessionState.ERROR, "Microphone permission required for Live Voice.")
            return
        }

        stopSessionInternal(notifyIdle = false)
        running.set(true)
        val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = sessionScope
        onMuteStateChanged(false)
        onStateChanged(VoiceSessionState.LISTENING, "Local Mic · Firebase Required")

        audioPipeline.start(
            scope = sessionScope,
            enableMicrophone = true,
            enablePlayback = false
        )

        sessionScope.launch {
            delay(350L)
            if (!running.get()) return@launch
            onUserTranscriptDelta("Live 16kHz microphone active (sample preview)")
            onTranscriptDelta(PLACEHOLDER_NOTICE_RESPONSE, true)
        }
    }

    override fun sendTextTurn(
        apiKey: String,
        prompt: String,
        screenJpeg: ByteArray?,
        screenContext: String?
    ) {
        if (!running.get()) return
        onUserTranscriptDelta(prompt.trim())
        onTranscriptDelta(
            "[Sample Preview] Received \"$prompt\". Enable Firebase AI Logic (or enter a Gemini API key in Engine) for live cloud voice replies.",
            true
        )
    }

    override fun sendScreenSnapshot(jpegBytes: ByteArray) = Unit

    override fun sendScreenContext(contextSummary: String) = Unit

    override fun setMuted(muted: Boolean) {
        if (!running.get()) return
        audioPipeline.setMuted(muted)
        onMuteStateChanged(muted)
        onStateChanged(
            VoiceSessionState.LISTENING,
            if (muted) "Mic Muted · Local Preview" else "Local Mic · Firebase Required"
        )
    }

    override fun interruptPlayback() {
        audioPipeline.flushPlayback()
    }

    override fun stopSession() {
        stopSessionInternal(notifyIdle = true)
    }

    private fun stopSessionInternal(notifyIdle: Boolean) {
        running.set(false)
        audioPipeline.stop()
        scope?.cancel()
        scope = null
        onMuteStateChanged(false)
        if (notifyIdle) {
            onAudioFrame(0f, AudioSpectrumAnalyzer.EMPTY_SPECTRUM)
            onStateChanged(VoiceSessionState.IDLE, null)
        }
    }

    companion object {
        const val PLACEHOLDER_NOTICE_RESPONSE =
            "[Sample Preview] Live 16kHz microphone capture is active. Cloud Gemini Live voice responses require Firebase AI Logic or a Gemini API key in Engine setup."
    }
}
