package com.liquidglass.gemini

import com.liquidglass.gemini.live.AudioSpectrumAnalyzer
import com.liquidglass.gemini.live.VoiceInputController
import com.liquidglass.gemini.model.DemoWidgets
import com.liquidglass.gemini.model.OverlayMode
import com.liquidglass.gemini.model.OverlayResponseRouter
import com.liquidglass.gemini.ui.FullPageAssistantFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayRouterAndVoiceTest {

    @Test
    fun goldenGateDemoParsesBoldInternationalOrangeSpan() {
        val segments = FullPageAssistantFormatter.parseBoldSegments(DemoWidgets.all[0].first)
        val boldParts = segments.filter { it.isBold }.map { it.text }
        assertEquals(listOf("International Orange"), boldParts)
    }

    @Test
    fun routerDirectsShortFactAndWidgetToCardAndStructuredListToHalfAndReaderToFull() {
        assertEquals(
            OverlayMode.EXPANDED_CARD,
            OverlayResponseRouter.resolveTargetOverlayMode(
                currentMode = OverlayMode.ASK_BAR,
                prompt = "What color is the Golden Gate Bridge?",
                responseText = DemoWidgets.all[0].first,
                hasRichWidget = false,
                hasReaderArticle = false
            )
        )
        assertEquals(
            OverlayMode.EXPANDED_CARD,
            OverlayResponseRouter.resolveTargetOverlayMode(
                currentMode = OverlayMode.ASK_BAR,
                prompt = "What was the Chargers score?",
                responseText = DemoWidgets.all[1].first,
                hasRichWidget = true,
                hasReaderArticle = false
            )
        )
        assertEquals(
            OverlayMode.HALF_SHEET,
            OverlayResponseRouter.resolveTargetOverlayMode(
                currentMode = OverlayMode.ASK_BAR,
                prompt = "Parks to visit in New York",
                responseText = DemoWidgets.all[3].first,
                hasRichWidget = false,
                hasReaderArticle = false
            )
        )
        assertEquals(
            OverlayMode.FULL_PAGE,
            OverlayResponseRouter.resolveTargetOverlayMode(
                currentMode = OverlayMode.ASK_BAR,
                prompt = "Tell me about Bosque de Chapultepec",
                responseText = DemoWidgets.chapultepecReader.leadParagraph,
                hasRichWidget = false,
                hasReaderArticle = true
            )
        )
    }

    @Test
    fun chapultepecReaderArticleContainsValidSourceChipsAndFollowUp() {
        val article = DemoWidgets.chapultepecReader
        assertEquals("Bosque de Chapultepec", article.title)
        assertTrue(article.bulletFacts.size >= 3)
        assertTrue(article.sourceChips.isNotEmpty())
        assertTrue(article.sourceChips.first().label.contains("wikipedia.org", ignoreCase = true))
        assertTrue(article.sourceChips.first().url.startsWith("https://"))
        assertTrue(article.followUpBubble.contains("archeological", ignoreCase = true))
    }

    @Test
    fun voiceInputRmsNormalizationAndSpectrumSynthesisStayBounded() {
        assertEquals(0f, VoiceInputController.normalizeRmsDb(-5f), 0.0001f)
        assertEquals(0f, VoiceInputController.normalizeRmsDb(Float.NaN), 0.0001f)
        assertEquals(1f, VoiceInputController.normalizeRmsDb(15f), 0.0001f)
        val mid = VoiceInputController.normalizeRmsDb(4f)
        assertTrue(mid in 0.45f..0.55f)

        val bands = VoiceInputController.synthesizeVoiceSpectrum(level = 0.8f, phaseRad = 1.2f)
        assertEquals(AudioSpectrumAnalyzer.BAND_COUNT, bands.size)
        assertTrue(bands.all { it in 0f..1f })
        assertTrue(bands.max() > 0.3f)
    }
}
