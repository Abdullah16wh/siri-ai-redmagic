package com.liquidglass.gemini

import com.liquidglass.gemini.live.BidirectionalAudioMath
import com.liquidglass.gemini.live.GeminiLiveProtocol
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BidirectionalAudioPipelineTest {

    @Test
    fun pcm16BytesForDurationMs_computesExact40ms16kHzMonoFrame() {
        val bytes = BidirectionalAudioMath.pcm16BytesForDurationMs(
            sampleRateHz = 16_000,
            durationMs = 40,
            channels = 1
        )
        // 16000 samples/sec * 0.04s * 2 bytes/sample = 1280 bytes
        assertEquals(1280, bytes)
    }

    @Test
    fun pcm16BytesForDurationMs_computesStereo24kHzAndClampsInputs() {
        val stereo50ms = BidirectionalAudioMath.pcm16BytesForDurationMs(
            sampleRateHz = 24_000,
            durationMs = 50,
            channels = 2
        )
        // 24000 * 0.05 * 2 channels * 2 bytes = 4800 bytes
        assertEquals(4800, stereo50ms)

        val clampedSmall = BidirectionalAudioMath.pcm16BytesForDurationMs(
            sampleRateHz = 1_000,
            durationMs = 1,
            channels = 0
        )
        assertTrue(clampedSmall >= 320)
    }

    @Test
    fun shouldSendUplinkChunk_guardsAgainstWebSocketBackpressure() {
        assertTrue(BidirectionalAudioMath.shouldSendUplinkChunk(queuedBytes = 0L))
        assertTrue(BidirectionalAudioMath.shouldSendUplinkChunk(queuedBytes = 64 * 1024L))
        assertFalse(
            BidirectionalAudioMath.shouldSendUplinkChunk(
                queuedBytes = BidirectionalAudioMath.MAX_WEBSOCKET_QUEUE_BYTES
            )
        )
        assertFalse(
            BidirectionalAudioMath.shouldSendUplinkChunk(
                queuedBytes = BidirectionalAudioMath.MAX_WEBSOCKET_QUEUE_BYTES + 1024L
            )
        )
    }

    @Test
    fun buildSetupPayload_includesAudioModalityVoiceAndDualTranscription() {
        val payload = GeminiLiveProtocol.buildSetupPayload(
            modelName = GeminiLiveProtocol.LIVE_MODEL_CANDIDATES.first(),
            voiceName = "Zephyr",
            systemInstructionText = "Be concise.",
            toolDeclarations = JSONArray()
        )

        val setup = payload.getJSONObject("setup")
        assertEquals("models/gemini-2.5-flash-native-audio-preview-12-2025", setup.getString("model"))
        assertTrue(setup.has("inputAudioTranscription"))
        assertTrue(setup.has("outputAudioTranscription"))

        val genCfg = setup.getJSONObject("generationConfig")
        assertEquals("AUDIO", genCfg.getJSONArray("responseModalities").getString(0))
        val voiceName = genCfg
            .getJSONObject("speechConfig")
            .getJSONObject("voiceConfig")
            .getJSONObject("prebuiltVoiceConfig")
            .getString("voiceName")
        assertEquals("Zephyr", voiceName)
    }

    @Test
    fun buildRealtimeAudioAndStreamEndPayloads_matchV1BetaWireSchema() {
        val audioPayload = GeminiLiveProtocol.buildRealtimeAudioPayload(
            base64Pcm = "AAAA",
            sampleRateHz = 16_000
        )
        val audio = audioPayload.getJSONObject("realtimeInput").getJSONObject("audio")
        assertEquals("audio/pcm;rate=16000", audio.getString("mimeType"))
        assertEquals("AAAA", audio.getString("data"))

        val endPayload = GeminiLiveProtocol.buildAudioStreamEndPayload()
        assertTrue(endPayload.getJSONObject("realtimeInput").getBoolean("audioStreamEnd"))

        val videoPayload = GeminiLiveProtocol.buildRealtimeVideoFramePayload("JPGDATA")
        val video = videoPayload.getJSONObject("realtimeInput").getJSONObject("video")
        assertEquals("image/jpeg", video.getString("mimeType"))
        assertEquals("JPGDATA", video.getString("data"))
    }

    @Test
    fun parseServerMessage_handlesSetupCompleteAndBidirectionalAudioEvents() {
        val setupEvt = GeminiLiveProtocol.parseServerMessage("""{"setupComplete":{}}""")
        assertNotNull(setupEvt)
        assertTrue(setupEvt!!.isSetupComplete)

        val malformed = GeminiLiveProtocol.parseServerMessage("not-valid-json")
        assertNull(malformed)

        val serverJson = JSONObject().put(
            "serverContent",
            JSONObject()
                .put("interrupted", true)
                .put("turnComplete", true)
                .put("inputTranscription", JSONObject().put("text", "What is on my screen?"))
                .put("outputTranscription", JSONObject().put("text", "You have Messages open."))
                .put(
                    "modelTurn",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(
                            JSONObject().put(
                                "inlineData",
                                JSONObject()
                                    .put("mimeType", "audio/pcm;rate=24000")
                                    .put("data", "AQIDBA==")
                            )
                        )
                    )
                )
        ).toString()

        val parsed = GeminiLiveProtocol.parseServerMessage(serverJson)
        assertNotNull(parsed)
        assertTrue(parsed!!.interrupted)
        assertTrue(parsed.turnComplete)
        assertEquals("What is on my screen?", parsed.inputTranscriptDelta)
        assertEquals("You have Messages open.", parsed.outputTranscriptDelta)
        assertEquals(listOf("AQIDBA=="), parsed.pcm24kAudioBase64Chunks)
    }
}
