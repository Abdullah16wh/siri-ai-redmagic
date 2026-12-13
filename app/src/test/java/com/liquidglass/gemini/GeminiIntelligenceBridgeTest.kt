package com.liquidglass.gemini

import com.liquidglass.gemini.model.VoiceSessionState
import com.liquidglass.gemini.system.GeminiIntelligenceAnalyzer
import com.liquidglass.gemini.system.GeminiIntelligenceAnalyzer.RawNodeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiIntelligenceBridgeTest {

    @Test
    fun detectsStandaloneGeminiApp() {
        assertTrue(
            GeminiIntelligenceAnalyzer.isGeminiWindowCandidate(
                packageName = GeminiIntelligenceAnalyzer.GEMINI_APP_PACKAGE,
                className = "android.widget.FrameLayout"
            )
        )
    }

    @Test
    fun detectsGoogleAppRobinGeminiOverlayAndIgnoresRegularDiscoverFeed() {
        assertTrue(
            GeminiIntelligenceAnalyzer.isGeminiWindowCandidate(
                packageName = GeminiIntelligenceAnalyzer.GOOGLE_APP_PACKAGE,
                className = "com.google.android.apps.search.assistant.surfaces.voice.robin.RobinOverlay"
            )
        )
        assertTrue(
            GeminiIntelligenceAnalyzer.isGeminiWindowCandidate(
                packageName = GeminiIntelligenceAnalyzer.GOOGLE_APP_PACKAGE,
                className = "android.widget.FrameLayout",
                visibleHints = listOf("Ask Gemini", "Share screen with Live")
            )
        )
        assertFalse(
            GeminiIntelligenceAnalyzer.isGeminiWindowCandidate(
                packageName = GeminiIntelligenceAnalyzer.GOOGLE_APP_PACKAGE,
                className = "com.google.android.apps.gsa.discover.DiscoverFeedActivity",
                visibleHints = listOf("Weather", "Top stories", "Sports")
            )
        )
        assertFalse(
            GeminiIntelligenceAnalyzer.isGeminiWindowCandidate(
                packageName = "com.android.chrome",
                className = "org.chromium.chrome.browser.ChromeTabbedActivity",
                visibleHints = listOf("Ask Gemini")
            )
        )
    }

    @Test
    fun extractsLiveListeningStateAndResponseTextWithoutBoilerplate() {
        val nodes = listOf(
            RawNodeText(text = "Gemini", isClickable = true),
            RawNodeText(text = "Ask Gemini", isEditable = true, className = "android.widget.EditText"),
            RawNodeText(text = "Listening…"),
            RawNodeText(
                text = "The Golden Gate Bridge is painted International Orange to stand out in dense coastal fog."
            ),
            RawNodeText(text = "Gemini can make mistakes, so double-check it."),
            RawNodeText(text = "", contentDescription = "Use microphone", isClickable = true)
        )

        val snap = GeminiIntelligenceAnalyzer.analyzeGeminiNodes(
            packageName = GeminiIntelligenceAnalyzer.GOOGLE_APP_PACKAGE,
            windowClassName = "com.google.android.apps.search.assistant.surfaces.voice.robin.RobinSheet",
            windowTitle = "Gemini",
            isOverlaySheet = true,
            nodes = nodes,
            lastKnownPrompt = "What color is the Golden Gate Bridge?"
        )

        assertTrue(snap.isGeminiActive)
        assertTrue(snap.isOverlaySheet)
        assertTrue(snap.hasEditableInput)
        assertTrue(snap.hasMicButton)
        assertEquals(VoiceSessionState.LISTENING, snap.voiceState)
        assertEquals(
            "The Golden Gate Bridge is painted International Orange to stand out in dense coastal fog.",
            snap.latestResponseText
        )
    }

    @Test
    fun detectsThinkingStateWhenGeneratingAnswer() {
        val snap = GeminiIntelligenceAnalyzer.analyzeGeminiNodes(
            packageName = GeminiIntelligenceAnalyzer.GEMINI_APP_PACKAGE,
            windowClassName = "android.widget.FrameLayout",
            windowTitle = "Gemini",
            isOverlaySheet = false,
            nodes = listOf(
                RawNodeText(text = "Thinking"),
                RawNodeText(text = "", contentDescription = "Stop response", isClickable = true)
            )
        )

        assertTrue(snap.isGeminiActive)
        assertEquals(VoiceSessionState.THINKING, snap.voiceState)
    }
}
