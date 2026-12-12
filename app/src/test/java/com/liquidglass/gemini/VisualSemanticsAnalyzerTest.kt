package com.liquidglass.gemini

import com.liquidglass.gemini.system.ScreenCaptureMode
import com.liquidglass.gemini.system.VisualSemanticsAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualSemanticsAnalyzerTest {

    @Test
    fun analyzeLumaGrid_classifiesDarkAndLightThemesCorrectly() {
        val size = VisualSemanticsAnalyzer.GRID_SIZE * VisualSemanticsAnalyzer.GRID_SIZE
        val darkGrid = FloatArray(size) { 0.10f }
        val darkReport = VisualSemanticsAnalyzer.analyzeLumaGrid(
            lumaGrid = darkGrid,
            widthPx = 720,
            heightPx = 1600
        )
        assertEquals("Dark UI", darkReport.themePolarity)
        assertEquals("Portrait", darkReport.aspectOrientation)
        assertEquals("Ambient Dark Canvas / Lockscreen", darkReport.layoutArchetype)

        val lightGrid = FloatArray(size) { 0.88f }
        val lightReport = VisualSemanticsAnalyzer.analyzeLumaGrid(
            lumaGrid = lightGrid,
            widthPx = 1280,
            heightPx = 720
        )
        assertEquals("Light UI", lightReport.themePolarity)
        assertEquals("Landscape", lightReport.aspectOrientation)
    }

    @Test
    fun analyzeLumaGrid_detectsStructuredFeedWithHighContrastBands() {
        val g = VisualSemanticsAnalyzer.GRID_SIZE
        val checkerboard = FloatArray(g * g) { idx ->
            val x = idx % g
            val y = idx / g
            if ((x + y) % 2 == 0) 0.12f else 0.86f
        }

        val report = VisualSemanticsAnalyzer.analyzeLumaGrid(
            lumaGrid = checkerboard,
            widthPx = 720,
            heightPx = 1280,
            dominantPrimaryArgb = 0xFF38BDF8.toInt(),
            dominantAccentArgb = 0xFF5E5CE6.toInt()
        )
        assertEquals("Structured Feed / Chat & Controls", report.layoutArchetype)
        assertEquals("#38BDF8", report.dominantPrimaryHex)
        assertEquals("#5E5CE6", report.dominantAccentHex)
        assertEquals(3, report.regionSemantics.size)
        assertEquals("Toolbar / Search Header", report.regionSemantics[0].label)
        assertEquals("Dense Text / Interactive Cards", report.regionSemantics[1].label)
        assertEquals("Navigation / Input Composer", report.regionSemantics[2].label)
    }

    @Test
    fun computeVisualDelta_andShouldPublishFrame_gateRedundantStaticFrames() {
        val size = VisualSemanticsAnalyzer.GRID_SIZE * VisualSemanticsAnalyzer.GRID_SIZE
        val a = FloatArray(size) { 0.25f }
        val b = FloatArray(size) { 0.26f }
        val c = FloatArray(size) { 0.75f }

        val smallDelta = VisualSemanticsAnalyzer.computeVisualDelta(a, b)
        val largeDelta = VisualSemanticsAnalyzer.computeVisualDelta(a, c)
        assertTrue(smallDelta < VisualSemanticsAnalyzer.DEFAULT_CHANGE_THRESHOLD)
        assertTrue(largeDelta > 0.4f)

        assertFalse(
            VisualSemanticsAnalyzer.shouldPublishFrame(
                visualDelta = smallDelta,
                elapsedSinceLastPublishMs = 3000L,
                force = false
            )
        )
        assertFalse(
            VisualSemanticsAnalyzer.shouldPublishFrame(
                visualDelta = largeDelta,
                elapsedSinceLastPublishMs = 300L,
                force = false
            )
        )
        assertTrue(
            VisualSemanticsAnalyzer.shouldPublishFrame(
                visualDelta = largeDelta,
                elapsedSinceLastPublishMs = 1600L,
                force = false
            )
        )
        assertTrue(
            VisualSemanticsAnalyzer.shouldPublishFrame(
                visualDelta = smallDelta,
                elapsedSinceLastPublishMs = 100L,
                force = true
            )
        )
    }

    @Test
    fun mergeAccessibilityAndVisualContext_fusesBothBlocksCleanly() {
        val size = VisualSemanticsAnalyzer.GRID_SIZE * VisualSemanticsAnalyzer.GRID_SIZE
        val report = VisualSemanticsAnalyzer.analyzeLumaGrid(
            lumaGrid = FloatArray(size) { 0.15f },
            widthPx = 720,
            heightPx = 1280
        )

        val merged = VisualSemanticsAnalyzer.mergeAccessibilityAndVisualContext(
            accessibilitySummary = "[VISIBLE SCREEN UI HIERARCHY & METADATA]\nApp: Chrome",
            visualReport = report,
            captureMode = ScreenCaptureMode.CONTINUOUS_LIVE
        )
        assertTrue(merged.contains("[VISIBLE SCREEN UI HIERARCHY & METADATA]"))
        assertTrue(merged.contains("[LIVE MEDIAPROJECTION VISUAL SEMANTICS]"))
        assertTrue(merged.contains("Viewport: 720x1280 (Portrait)"))
        assertTrue(merged.contains("Live Sync"))
    }
}
