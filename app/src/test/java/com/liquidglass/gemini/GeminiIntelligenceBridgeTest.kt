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

    @Test
    fun detectsLowerGeminiSheetTopAndComputesSafeMaskGeometry() {
        val screenH = 2400
        val screenW = 1080
        val detectedTop = GeminiIntelligenceAnalyzer.computeLowerSheetTopPx(
            screenHeightPx = screenH,
            windowTopPx = 0,
            windowBottomPx = screenH,
            lowerNodeTopsPx = listOf(1680, 1820, 2100)
        )
        assertEquals(1680, detectedTop)

        // Mask covers the lower sheet + side rails without invading the top 42% Liquid Glass zone
        val geom = com.liquidglass.gemini.ui.computeGeminiMaskGeometry(
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            density = 3.0f,
            detectedLowerTopPx = detectedTop
        )
        assertTrue(geom.sideStripWidthPx in 24f..66f)
        assertTrue(geom.topStripHeightPx in 24f..(screenH * 0.05f))
        assertTrue(geom.topFeatherPx >= 12f)
        assertTrue(geom.lowerMaskTopPx <= 1680f)
        assertTrue(geom.lowerMaskTopPx >= screenH * 0.42f)

        // Even if Gemini reports a very high node, the mask never covers our top Liquid Glass overlay
        val clampedGeom = com.liquidglass.gemini.ui.computeGeminiMaskGeometry(
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            density = 3.0f,
            detectedLowerTopPx = 200
        )
        assertEquals(screenH * 0.42f, clampedGeom.lowerMaskTopPx, 0.5f)
    }

    @Test
    fun detectsFullScreenGoogleGeminiLiveSessionAndFiltersLiveChrome() {
        val snap = GeminiIntelligenceAnalyzer.analyzeGeminiNodes(
            packageName = GeminiIntelligenceAnalyzer.GOOGLE_APP_PACKAGE,
            windowClassName = "com.google.android.apps.search.assistant.surfaces.voice.robin.live.LiveActivity",
            windowTitle = "Gemini Live",
            isOverlaySheet = false,
            nodes = listOf(
                RawNodeText(text = "Live", isClickable = false),
                RawNodeText(text = "Share screen with Live", isClickable = true),
                RawNodeText(text = "", contentDescription = "Hold", isClickable = true),
                RawNodeText(text = "", contentDescription = "End Live", isClickable = true),
                RawNodeText(text = "Sure, I can walk you through that step by step right now.")
            )
        )

        assertTrue(snap.isGeminiActive)
        assertTrue(snap.isGeminiLiveSession)
        assertFalse(snap.isOverlaySheet)
        assertFalse(snap.isLivePaused)
        assertTrue(snap.hasPauseLiveButton)
        assertTrue(snap.hasEndLiveButton)
        assertEquals(VoiceSessionState.LISTENING, snap.voiceState)
        assertEquals(
            "Sure, I can walk you through that step by step right now.",
            snap.latestResponseText
        )
    }

    @Test
    fun detectsPausedGoogleGeminiLiveSession() {
        val snap = GeminiIntelligenceAnalyzer.analyzeGeminiNodes(
            packageName = GeminiIntelligenceAnalyzer.GOOGLE_APP_PACKAGE,
            windowClassName = "com.google.android.apps.search.assistant.surfaces.voice.robin.live.LiveActivity",
            windowTitle = "Gemini Live",
            isOverlaySheet = false,
            nodes = listOf(
                RawNodeText(text = "On hold"),
                RawNodeText(text = "", contentDescription = "Resume Live", isClickable = true),
                RawNodeText(text = "", contentDescription = "End", isClickable = true)
            )
        )

        assertTrue(snap.isGeminiActive)
        assertTrue(snap.isGeminiLiveSession)
        assertTrue(snap.isLivePaused)
        assertEquals(VoiceSessionState.IDLE, snap.voiceState)
    }

    @Test
    fun capturesShortFastAnswersImmediatelyAndFiltersActionChrome() {
        val snap = GeminiIntelligenceAnalyzer.analyzeGeminiNodes(
            packageName = GeminiIntelligenceAnalyzer.GOOGLE_APP_PACKAGE,
            windowClassName = "com.google.android.apps.search.assistant.surfaces.voice.robin.RobinSheet",
            windowTitle = "Gemini",
            isOverlaySheet = true,
            nodes = listOf(
                RawNodeText(text = "Ask Gemini", isEditable = true, className = "android.widget.EditText"),
                RawNodeText(text = "Stop", isClickable = false),
                RawNodeText(text = "Retry", isClickable = false),
                RawNodeText(text = "72°F"),
                RawNodeText(text = "•••")
            )
        )

        assertTrue(snap.isGeminiActive)
        assertEquals("72°F", snap.latestResponseText)
    }
}
