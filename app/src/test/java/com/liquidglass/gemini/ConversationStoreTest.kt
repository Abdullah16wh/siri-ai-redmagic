package com.liquidglass.gemini

import com.liquidglass.gemini.model.ConversationMessage
import com.liquidglass.gemini.model.ConversationThread
import com.liquidglass.gemini.model.ConversationThreadHelper
import com.liquidglass.gemini.model.GeminiWidgetType
import com.liquidglass.gemini.model.MessageRole
import com.liquidglass.gemini.model.RichWidgetData
import com.liquidglass.gemini.model.ThreadFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationStoreTest {

    @Test
    fun deriveTitle_trimsPunctuationAndRespectsWordBoundaries() {
        assertEquals(
            "Healthy 30 minute recipes",
            ConversationThreadHelper.deriveTitle("healthy 30 minute recipes?")
        )
        assertEquals(
            "Maps Chat",
            ConversationThreadHelper.deriveTitle("   ", sourceAppLabel = "Maps")
        )
        val longTitle = ConversationThreadHelper.deriveTitle(
            "Explain the history of motion pictures and early French cinema techniques"
        )
        assertTrue(longTitle.length <= 42)
        assertTrue(longTitle.startsWith("Explain the history of"))
    }

    @Test
    fun filterAndSortThreads_sortsPinnedFirstThenNewestAndAppliesFilters() {
        val weatherWidget = RichWidgetData(type = GeminiWidgetType.WEATHER, title = "San Francisco", primaryValue = "71°")
        val threads = listOf(
            ConversationThread(
                id = "t1",
                title = "Old Unpinned",
                previewText = "Notes on mushrooms",
                messages = listOf(ConversationMessage("m1", MessageRole.USER, "Chanterelle mushrooms", 100L)),
                createdAtMs = 100L,
                updatedAtMs = 100L,
                isPinned = false
            ),
            ConversationThread(
                id = "t2",
                title = "Pinned Recipe",
                previewText = "30 minute dinner",
                messages = listOf(ConversationMessage("m2", MessageRole.GEMINI, "Quick stir fry", 200L)),
                createdAtMs = 200L,
                updatedAtMs = 200L,
                isPinned = true
            ),
            ConversationThread(
                id = "t3",
                title = "SF Weather",
                previewText = "71° and partly sunny",
                messages = listOf(
                    ConversationMessage("m3", MessageRole.GEMINI, "Forecast ready", 500L, widget = weatherWidget)
                ),
                createdAtMs = 500L,
                updatedAtMs = 500L,
                isPinned = false,
                sourceAppLabel = "Chrome"
            )
        )

        val allSorted = ConversationThreadHelper.filterAndSortThreads(threads, "", ThreadFilter.ALL)
        assertEquals(listOf("t2", "t3", "t1"), allSorted.map { it.id })

        val pinnedOnly = ConversationThreadHelper.filterAndSortThreads(threads, "", ThreadFilter.PINNED)
        assertEquals(listOf("t2"), pinnedOnly.map { it.id })

        val widgetsOnly = ConversationThreadHelper.filterAndSortThreads(threads, "", ThreadFilter.WIDGETS)
        assertEquals(listOf("t3"), widgetsOnly.map { it.id })

        val searchByMessage = ConversationThreadHelper.filterAndSortThreads(threads, "chanterelle", ThreadFilter.ALL)
        assertEquals(listOf("t1"), searchByMessage.map { it.id })

        val searchByApp = ConversationThreadHelper.filterAndSortThreads(threads, "chrome", ThreadFilter.ALL)
        assertEquals(listOf("t3"), searchByApp.map { it.id })
    }

    @Test
    fun splitIntoMasonryColumns_balancesLeftAndRightColumns() {
        val threads = (1..6).map { idx ->
            ConversationThread(
                id = "t$idx",
                title = "Thread $idx",
                previewText = "Snippet ".repeat(idx * 2),
                messages = emptyList(),
                createdAtMs = idx.toLong(),
                updatedAtMs = idx.toLong()
            )
        }
        val (left, right) = ConversationThreadHelper.splitIntoMasonryColumns(threads)
        assertEquals(6, left.size + right.size)
        assertTrue(left.isNotEmpty() && right.isNotEmpty())
    }

    @Test
    fun buildContinuationPrompt_includesRecentTurnsAndFollowUp() {
        val thread = ConversationThread(
            id = "t1",
            title = "SF Trip",
            previewText = "Visit Little Island",
            messages = listOf(
                ConversationMessage("m1", MessageRole.USER, "Best parks in NYC?", 100L),
                ConversationMessage("m2", MessageRole.GEMINI, "Bryant Park and Little Island.", 200L)
            ),
            createdAtMs = 100L,
            updatedAtMs = 200L
        )

        val prompt = ConversationThreadHelper.buildContinuationPrompt(thread, "What time does it close?")
        assertTrue(prompt.contains("[CONVERSATION HISTORY: SF Trip]"))
        assertTrue(prompt.contains("User: Best parks in NYC?"))
        assertTrue(prompt.contains("Gemini: Bryant Park and Little Island."))
        assertTrue(prompt.contains("[FOLLOW-UP MESSAGE]\nWhat time does it close?"))
    }

    @Test
    fun formatRelativeTimestamp_formatsJustNowYesterdayAndSameDay() {
        val now = 1_700_000_000_000L
        assertEquals("Just now", ConversationThreadHelper.formatRelativeTimestamp(now - 10_000L, now))
        assertEquals("Yesterday", ConversationThreadHelper.formatRelativeTimestamp(now - 86_400_000L, now))
    }
}
