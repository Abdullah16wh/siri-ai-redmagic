package com.liquidglass.gemini

import com.liquidglass.gemini.model.DemoWidgets
import com.liquidglass.gemini.ui.GlassTextBlock
import com.liquidglass.gemini.ui.computeExpandedCardHeightDp
import com.liquidglass.gemini.ui.parseGlassResponseBlocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassCardFormattingTest {

    @Test
    fun parseGlassResponseBlocks_parsesHedgehogBulletsAndParagraphs() {
        val text = DemoWidgets.all[2].first
        val blocks = parseGlassResponseBlocks(text)

        assertEquals(6, blocks.size)
        assertTrue(blocks[0] is GlassTextBlock.Paragraph)
        assertTrue(blocks[1] is GlassTextBlock.Paragraph)
        assertEquals(GlassTextBlock.Bullet("Nico"), blocks[2])
        assertEquals(GlassTextBlock.Bullet("Chico"), blocks[3])
        assertEquals(GlassTextBlock.Bullet("Pico"), blocks[4])
        assertTrue(blocks[5] is GlassTextBlock.Paragraph)
    }

    @Test
    fun parseGlassResponseBlocks_parsesNumberedLeadInsForMapsPlan() {
        val text = DemoWidgets.all[3].first
        val blocks = parseGlassResponseBlocks(text)

        assertEquals(3, blocks.size)
        assertTrue(blocks[0] is GlassTextBlock.Paragraph)
        val item1 = blocks[1] as GlassTextBlock.Numbered
        assertEquals("1", item1.number)
        assertEquals("Bryant Park:", item1.leadIn)
        assertTrue(item1.body.startsWith("Start your day in Midtown Manhattan"))

        val item2 = blocks[2] as GlassTextBlock.Numbered
        assertEquals("2", item2.number)
        assertEquals("Little Island:", item2.leadIn)
        assertTrue(item2.body.startsWith("Head southwest to the Meatpacking District"))
    }

    @Test
    fun computeExpandedCardHeightDp_scalesCompactWidgetAndLongCardsAppropriately() {
        val shortGoldenGate = DemoWidgets.all[0]
        val chargersWithWidget = DemoWidgets.all[1]
        val longMapsPlan = DemoWidgets.all[3]

        val shortH = computeExpandedCardHeightDp(shortGoldenGate.first, shortGoldenGate.second != null)
        val widgetH = computeExpandedCardHeightDp(chargersWithWidget.first, chargersWithWidget.second != null)
        val longH = computeExpandedCardHeightDp(longMapsPlan.first, longMapsPlan.second != null)

        assertEquals(188, shortH)
        assertTrue("Expected Chargers+widget height in 258..310dp, was $widgetH", widgetH in 258..310)
        assertTrue("Expected NYC Parks itinerary height > 300dp, was $longH", longH > 300)
    }
}
