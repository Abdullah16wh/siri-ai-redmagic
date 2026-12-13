package com.liquidglass.gemini

import com.liquidglass.gemini.model.DemoWidgets
import com.liquidglass.gemini.model.OverlayMode
import com.liquidglass.gemini.model.OverlayUiState
import com.liquidglass.gemini.ui.FullPageAssistantFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FullPageAssistantTest {

    @Test
    fun parseBoldSegments_extractsInlineBoldTokensCleanly() {
        val segments = FullPageAssistantFormatter.parseBoldSegments(
            DemoWidgets.MARIA_DESSERT_RESPONSE
        )
        assertTrue(segments.any { it.isBold && it.text == "coconut cookies" })
        assertEquals(3, segments.size)
        assertFalse(segments[0].isBold)
        assertTrue(segments[1].isBold)
        assertFalse(segments[2].isBold)

        val calatheaSegments = FullPageAssistantFormatter.parseBoldSegments(
            DemoWidgets.AGA_CALATHEA_RESPONSE
        )
        assertTrue(calatheaSegments.any { it.isBold && it.text == "Calathea" })
    }

    @Test
    fun parseBoldSegments_handlesUnclosedMarkersAndEmptyText() {
        assertTrue(FullPageAssistantFormatter.parseBoldSegments("").isEmpty())

        val unclosed = FullPageAssistantFormatter.parseBoldSegments("Try **coconut cookies")
        assertEquals(2, unclosed.size)
        assertFalse(unclosed[0].isBold)
        assertEquals("**coconut cookies", unclosed[1].text)
        assertFalse(unclosed[1].isBold)
    }

    @Test
    fun pullDownAndSwipeUpThresholds_behaveAtBoundaries() {
        assertFalse(
            FullPageAssistantFormatter.shouldExpandOnPullDown(
                FullPageAssistantFormatter.PULL_DOWN_EXPAND_THRESHOLD_PX - 1f
            )
        )
        assertTrue(
            FullPageAssistantFormatter.shouldExpandOnPullDown(
                FullPageAssistantFormatter.PULL_DOWN_EXPAND_THRESHOLD_PX
            )
        )
        assertFalse(
            FullPageAssistantFormatter.shouldCollapseOnSwipeUp(
                FullPageAssistantFormatter.SWIPE_UP_COLLAPSE_THRESHOLD_PX + 1f
            )
        )
        assertTrue(
            FullPageAssistantFormatter.shouldCollapseOnSwipeUp(
                FullPageAssistantFormatter.SWIPE_UP_COLLAPSE_THRESHOLD_PX
            )
        )
    }

    @Test
    fun resolvePullDownTarget_transitionsThroughHalfSheetAndFullPage() {
        assertNull(
            FullPageAssistantFormatter.resolvePullDownTarget(
                OverlayMode.COMPACT_DROPLET,
                FullPageAssistantFormatter.PULL_DOWN_HALF_THRESHOLD_PX - 1f
            )
        )
        assertEquals(
            OverlayMode.HALF_SHEET,
            FullPageAssistantFormatter.resolvePullDownTarget(
                OverlayMode.COMPACT_DROPLET,
                FullPageAssistantFormatter.PULL_DOWN_HALF_THRESHOLD_PX
            )
        )
        assertEquals(
            OverlayMode.HALF_SHEET,
            FullPageAssistantFormatter.resolvePullDownTarget(
                OverlayMode.EXPANDED_CARD,
                FullPageAssistantFormatter.PULL_DOWN_FULL_THRESHOLD_PX - 1f
            )
        )
        assertEquals(
            OverlayMode.FULL_PAGE,
            FullPageAssistantFormatter.resolvePullDownTarget(
                OverlayMode.EXPANDED_CARD,
                FullPageAssistantFormatter.PULL_DOWN_FULL_THRESHOLD_PX
            )
        )
        assertEquals(
            OverlayMode.FULL_PAGE,
            FullPageAssistantFormatter.resolvePullDownTarget(
                OverlayMode.HALF_SHEET,
                FullPageAssistantFormatter.PULL_DOWN_HALF_THRESHOLD_PX
            )
        )
        assertNull(
            FullPageAssistantFormatter.resolvePullDownTarget(
                OverlayMode.FULL_PAGE,
                200f
            )
        )
    }

    @Test
    fun showcasesAndModes_preserveDemoWidgetOrderAndCitations() {
        assertEquals(14, DemoWidgets.all.size)
        assertEquals("LAC", DemoWidgets.all[1].second?.leftCode)
        assertEquals("Maria", DemoWidgets.mariaDessertCitation.senderName)
        assertEquals("5/12/26", DemoWidgets.mariaDessertCitation.dateLabel)
        assertEquals("Aga", DemoWidgets.agaCalatheaCitation.senderName)
        assertEquals("9:14 AM", DemoWidgets.agaCalatheaCitation.dateLabel)

        val halfState = OverlayUiState(
            mode = OverlayMode.HALF_SHEET,
            transcriptText = DemoWidgets.AGA_CALATHEA_RESPONSE,
            messageCitation = DemoWidgets.agaCalatheaCitation
        )
        assertEquals(OverlayMode.HALF_SHEET, halfState.mode)
        assertEquals("A", halfState.messageCitation?.avatarInitials)

        val fullState = OverlayUiState(
            mode = OverlayMode.FULL_PAGE,
            lastUserPrompt = DemoWidgets.MARIA_DESSERT_PROMPT,
            transcriptText = DemoWidgets.MARIA_DESSERT_RESPONSE,
            followUpPrompt = DemoWidgets.MARIA_DESSERT_FOLLOW_UP,
            messageCitation = DemoWidgets.mariaDessertCitation
        )
        assertEquals(OverlayMode.FULL_PAGE, fullState.mode)
        assertEquals("M", fullState.messageCitation?.avatarInitials)
    }

    @Test
    fun resolvePullDownPhysicsTarget_restsAtHalfOnGentlePullAndExpandsOnFling() {
        // Too tiny of a nudge should stay collapsed
        assertNull(
            FullPageAssistantFormatter.resolvePullDownPhysicsTarget(
                currentMode = OverlayMode.COMPACT_DROPLET,
                accumulatedDyPx = 18f,
                velocityYPxPerSec = 150f,
                containerHeightPx = 2200f
            )
        )

        // First gentle or moderate pull rests intuitively at 50% HALF_SHEET
        assertEquals(
            OverlayMode.HALF_SHEET,
            FullPageAssistantFormatter.resolvePullDownPhysicsTarget(
                currentMode = OverlayMode.ASK_BAR,
                accumulatedDyPx = 160f,
                velocityYPxPerSec = 320f,
                containerHeightPx = 2200f
            )
        )

        // Short quick flick at moderate velocity still lands at 50% HALF_SHEET
        assertEquals(
            OverlayMode.HALF_SHEET,
            FullPageAssistantFormatter.resolvePullDownPhysicsTarget(
                currentMode = OverlayMode.COMPACT_DROPLET,
                accumulatedDyPx = 30f,
                velocityYPxPerSec = FullPageAssistantFormatter.FLING_TO_HALF_VELOCITY_PX,
                containerHeightPx = 2200f
            )
        )

        // Smooth fast downward fling expands straight to 100% FULL_PAGE
        assertEquals(
            OverlayMode.FULL_PAGE,
            FullPageAssistantFormatter.resolvePullDownPhysicsTarget(
                currentMode = OverlayMode.COMPACT_DROPLET,
                accumulatedDyPx = 64f,
                velocityYPxPerSec = FullPageAssistantFormatter.FLING_TO_FULL_VELOCITY_PX,
                containerHeightPx = 2200f
            )
        )

        // Deep pull beyond 34% screen height expands straight to 100% FULL_PAGE
        assertEquals(
            OverlayMode.FULL_PAGE,
            FullPageAssistantFormatter.resolvePullDownPhysicsTarget(
                currentMode = OverlayMode.EXPANDED_CARD,
                accumulatedDyPx = 400f,
                velocityYPxPerSec = 120f,
                containerHeightPx = 2200f
            )
        )
    }

    @Test
    fun resolveSheetReleaseAction_handlesSpringProjectionHalfAndFull() {
        // Small jitter around 50% springs cleanly back to REST_AT_HALF
        assertEquals(
            FullPageAssistantFormatter.SheetReleaseAction.REST_AT_HALF,
            FullPageAssistantFormatter.resolveSheetReleaseAction(
                isHalfSheet = true,
                currentFraction = 0.52f,
                dragDyPx = 16f,
                velocityYPxPerSec = 120f,
                containerHeightPx = 2200f
            )
        )

        // Smooth downward fling from half-sheet projects and expands to EXPAND_TO_FULL
        assertEquals(
            FullPageAssistantFormatter.SheetReleaseAction.EXPAND_TO_FULL,
            FullPageAssistantFormatter.resolveSheetReleaseAction(
                isHalfSheet = true,
                currentFraction = 0.54f,
                dragDyPx = 24f,
                velocityYPxPerSec = FullPageAssistantFormatter.FLING_HALF_TO_FULL_VELOCITY_PX,
                containerHeightPx = 2200f
            )
        )

        // Upward fling from half-sheet collapses cleanly
        assertEquals(
            FullPageAssistantFormatter.SheetReleaseAction.COLLAPSE,
            FullPageAssistantFormatter.resolveSheetReleaseAction(
                isHalfSheet = true,
                currentFraction = 0.45f,
                dragDyPx = -24f,
                velocityYPxPerSec = FullPageAssistantFormatter.FLING_COLLAPSE_VELOCITY_PX,
                containerHeightPx = 2200f
            )
        )

        // Upward swipe from full screen collapses back toward half-sheet
        assertEquals(
            FullPageAssistantFormatter.SheetReleaseAction.COLLAPSE,
            FullPageAssistantFormatter.resolveSheetReleaseAction(
                isHalfSheet = false,
                currentFraction = 0.85f,
                dragDyPx = -40f,
                velocityYPxPerSec = FullPageAssistantFormatter.FLING_COLLAPSE_VELOCITY_PX,
                containerHeightPx = 2200f
            )
        )
    }
}
