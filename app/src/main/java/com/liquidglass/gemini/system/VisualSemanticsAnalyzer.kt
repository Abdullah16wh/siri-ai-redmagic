package com.liquidglass.gemini.system

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlin.math.abs

enum class ScreenCaptureMode(val displayName: String) {
    CONTINUOUS_LIVE("Live Sync"),
    ON_DEMAND("On-Demand")
}

@Immutable
data class VisualRegionSemantic(
    val region: String,
    val label: String,
    val activityScore: Float
)

@Immutable
data class VisualSemanticsReport(
    val widthPx: Int,
    val heightPx: Int,
    val aspectOrientation: String,
    val themePolarity: String,
    val layoutArchetype: String,
    val averageLuminance: Float,
    val visualComplexity: Float,
    val visualDelta: Float,
    val dominantPrimaryHex: String,
    val dominantAccentHex: String,
    val regionSemantics: List<VisualRegionSemantic>,
    val capturedAtMs: Long = System.currentTimeMillis()
)

/**
 * Pure Kotlin visual-semantics extraction and perceptual change detection for MediaProjection frames.
 * Analyses downsampled luma grids to classify UI polarity, structural bands (top bar, content feed,
 * media canvas, bottom composer/nav), and visual state transitions without heavy native dependencies.
 */
object VisualSemanticsAnalyzer {

    const val GRID_SIZE = 16
    const val DEFAULT_CHANGE_THRESHOLD = 0.045f

    /**
     * Analyzes a raw RGBA/ARGB [Bitmap] from MediaProjection and returns a compact
     * [VisualSemanticsReport] plus the 16×16 normalized luma signature for frame diffing.
     */
    fun analyzeBitmap(
        bitmap: Bitmap,
        previousLumaGrid: FloatArray? = null,
        capturedAtMs: Long = System.currentTimeMillis()
    ): Pair<VisualSemanticsReport, FloatArray> {
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)
        val grid = FloatArray(GRID_SIZE * GRID_SIZE)

        for (gy in 0 until GRID_SIZE) {
            val py = (((gy + 0.5f) / GRID_SIZE) * h).toInt().coerceIn(0, h - 1)
            for (gx in 0 until GRID_SIZE) {
                val px = (((gx + 0.5f) / GRID_SIZE) * w).toInt().coerceIn(0, w - 1)
                val pixel = bitmap.getPixel(px, py)
                val r = Color.red(pixel) / 255f
                val g = Color.green(pixel) / 255f
                val b = Color.blue(pixel) / 255f
                grid[gy * GRID_SIZE + gx] = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
            }
        }

        val palette = AmbientWallpaperTracker.extractFromBitmap(bitmap)
        val report = analyzeLumaGrid(
            lumaGrid = grid,
            widthPx = w,
            heightPx = h,
            dominantPrimaryArgb = palette.primaryArgb,
            dominantAccentArgb = palette.accentArgb,
            previousLumaGrid = previousLumaGrid,
            capturedAtMs = capturedAtMs
        )
        return report to grid
    }

    /**
     * Pure JVM-testable semantic classifier operating on a normalized 16×16 luma grid.
     */
    fun analyzeLumaGrid(
        lumaGrid: FloatArray,
        widthPx: Int,
        heightPx: Int,
        dominantPrimaryArgb: Int = AmbientTintPalette.DEFAULT_PRIMARY_ARGB,
        dominantAccentArgb: Int = AmbientTintPalette.DEFAULT_ACCENT_ARGB,
        previousLumaGrid: FloatArray? = null,
        capturedAtMs: Long = System.currentTimeMillis()
    ): VisualSemanticsReport {
        val expectedSize = GRID_SIZE * GRID_SIZE
        val safeGrid = if (lumaGrid.size >= expectedSize) lumaGrid else FloatArray(expectedSize)

        var totalLuma = 0f
        var edgeSum = 0f
        var edgeCount = 0

        for (y in 0 until GRID_SIZE) {
            for (x in 0 until GRID_SIZE) {
                val v = safeGrid[y * GRID_SIZE + x].coerceIn(0f, 1f)
                totalLuma += v
                if (x + 1 < GRID_SIZE) {
                    edgeSum += abs(v - safeGrid[y * GRID_SIZE + (x + 1)])
                    edgeCount++
                }
                if (y + 1 < GRID_SIZE) {
                    edgeSum += abs(v - safeGrid[(y + 1) * GRID_SIZE + x])
                    edgeCount++
                }
            }
        }

        val avgLuma = (totalLuma / expectedSize).coerceIn(0f, 1f)
        val complexity = if (edgeCount > 0) (edgeSum / edgeCount * 3.2f).coerceIn(0f, 1f) else 0f
        val delta = computeVisualDelta(previousLumaGrid, safeGrid)

        val topMetrics = measureBand(safeGrid, 0, 3)
        val midMetrics = measureBand(safeGrid, 3, 13)
        val bottomMetrics = measureBand(safeGrid, 13, GRID_SIZE)

        val themePolarity = when {
            avgLuma < 0.28f -> "Dark UI"
            avgLuma > 0.68f -> "Light UI"
            else -> "Mixed / Rich Media"
        }

        val layoutArchetype = classifyLayoutArchetype(
            topEdge = topMetrics.edgeDensity,
            midEdge = midMetrics.edgeDensity,
            bottomEdge = bottomMetrics.edgeDensity,
            midVariance = midMetrics.variance,
            avgLuma = avgLuma
        )

        val regions = listOf(
            VisualRegionSemantic(
                region = "top_bar",
                label = when {
                    topMetrics.edgeDensity > 0.24f -> "Toolbar / Search Header"
                    abs(topMetrics.meanLuma - midMetrics.meanLuma) > 0.14f -> "Distinct App Header"
                    else -> "Immersive Top Canvas"
                },
                activityScore = topMetrics.edgeDensity
            ),
            VisualRegionSemantic(
                region = "primary_content",
                label = when {
                    midMetrics.edgeDensity > 0.34f -> "Dense Text / Interactive Cards"
                    midMetrics.variance > 0.045f -> "Visual Media / Split Panels"
                    else -> "Minimal Focused Surface"
                },
                activityScore = midMetrics.edgeDensity
            ),
            VisualRegionSemantic(
                region = "bottom_bar",
                label = when {
                    bottomMetrics.edgeDensity > 0.24f -> "Navigation / Input Composer"
                    abs(bottomMetrics.meanLuma - midMetrics.meanLuma) > 0.14f -> "Docked Bottom Sheet / Bar"
                    else -> "Full-Bleed Footer"
                },
                activityScore = bottomMetrics.edgeDensity
            )
        )

        val orientation = when {
            widthPx > heightPx -> "Landscape"
            heightPx > widthPx -> "Portrait"
            else -> "Square"
        }

        return VisualSemanticsReport(
            widthPx = widthPx.coerceAtLeast(1),
            heightPx = heightPx.coerceAtLeast(1),
            aspectOrientation = orientation,
            themePolarity = themePolarity,
            layoutArchetype = layoutArchetype,
            averageLuminance = avgLuma,
            visualComplexity = complexity,
            visualDelta = delta,
            dominantPrimaryHex = formatHexRgb(dominantPrimaryArgb),
            dominantAccentHex = formatHexRgb(dominantAccentArgb),
            regionSemantics = regions,
            capturedAtMs = capturedAtMs
        )
    }

    fun computeVisualDelta(previous: FloatArray?, current: FloatArray): Float {
        if (previous == null || previous.size != current.size || current.isEmpty()) return 1f
        var diff = 0f
        for (i in current.indices) {
            diff += abs(current[i] - previous[i])
        }
        return (diff / current.size).coerceIn(0f, 1f)
    }

    fun shouldPublishFrame(
        visualDelta: Float,
        elapsedSinceLastPublishMs: Long,
        force: Boolean,
        minIntervalMs: Long = 1400L,
        changeThreshold: Float = DEFAULT_CHANGE_THRESHOLD
    ): Boolean {
        if (force) return true
        if (elapsedSinceLastPublishMs < minIntervalMs) return false
        return visualDelta >= changeThreshold
    }

    fun formatVisualSemanticsPrompt(
        report: VisualSemanticsReport,
        captureMode: ScreenCaptureMode
    ): String {
        return buildString {
            append("[LIVE MEDIAPROJECTION VISUAL SEMANTICS]\n")
            append("Source: Android MediaProjection VirtualDisplay (${captureMode.displayName})\n")
            append("Viewport: ${report.widthPx}x${report.heightPx} (${report.aspectOrientation})\n")
            append("Visual Theme: ${report.themePolarity} (avg luma ${(report.averageLuminance * 100f).toInt()}%)\n")
            append("Layout Archetype: ${report.layoutArchetype} (visual complexity ${(report.visualComplexity * 100f).toInt()}%)\n")
            append("Dominant Palette: primary ${report.dominantPrimaryHex}, accent ${report.dominantAccentHex}\n")
            if (report.regionSemantics.isNotEmpty()) {
                append("Visual Regions:\n")
                report.regionSemantics.forEach { reg ->
                    append("- ${reg.region}: ${reg.label} (detail ${(reg.activityScore * 100f).toInt()}%)\n")
                }
            }
        }.trim()
    }

    fun mergeAccessibilityAndVisualContext(
        accessibilitySummary: String?,
        visualReport: VisualSemanticsReport?,
        captureMode: ScreenCaptureMode = ScreenCaptureMode.CONTINUOUS_LIVE
    ): String {
        val accClean = accessibilitySummary?.trim().orEmpty()
        val visClean = visualReport?.let { formatVisualSemanticsPrompt(it, captureMode) }.orEmpty()
        return listOf(accClean, visClean)
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")
    }

    private data class BandMetrics(
        val meanLuma: Float,
        val variance: Float,
        val edgeDensity: Float
    )

    private fun measureBand(grid: FloatArray, startRow: Int, endRow: Int): BandMetrics {
        val safeStart = startRow.coerceIn(0, GRID_SIZE - 1)
        val safeEnd = endRow.coerceIn(safeStart + 1, GRID_SIZE)
        var sum = 0f
        var count = 0
        var edgeSum = 0f
        var edgeCount = 0

        for (y in safeStart until safeEnd) {
            for (x in 0 until GRID_SIZE) {
                val v = grid[y * GRID_SIZE + x].coerceIn(0f, 1f)
                sum += v
                count++
                if (x + 1 < GRID_SIZE) {
                    edgeSum += abs(v - grid[y * GRID_SIZE + (x + 1)])
                    edgeCount++
                }
                if (y + 1 < safeEnd) {
                    edgeSum += abs(v - grid[(y + 1) * GRID_SIZE + x])
                    edgeCount++
                }
            }
        }

        val mean = if (count > 0) sum / count else 0f
        var varSum = 0f
        for (y in safeStart until safeEnd) {
            for (x in 0 until GRID_SIZE) {
                val d = grid[y * GRID_SIZE + x].coerceIn(0f, 1f) - mean
                varSum += d * d
            }
        }
        val variance = if (count > 0) varSum / count else 0f
        val edgeDensity = if (edgeCount > 0) (edgeSum / edgeCount * 3.0f).coerceIn(0f, 1f) else 0f
        return BandMetrics(meanLuma = mean, variance = variance, edgeDensity = edgeDensity)
    }

    private fun classifyLayoutArchetype(
        topEdge: Float,
        midEdge: Float,
        bottomEdge: Float,
        midVariance: Float,
        avgLuma: Float
    ): String {
        return when {
            midEdge > 0.38f && topEdge > 0.22f && bottomEdge > 0.22f ->
                "Structured Feed / Chat & Controls"
            midEdge > 0.34f ->
                "Text / List / Card Interface"
            midVariance > 0.055f && topEdge < 0.24f ->
                "Full-Screen Media / Photo / Video"
            avgLuma < 0.16f && midEdge < 0.16f ->
                "Ambient Dark Canvas / Lockscreen"
            else ->
                "App Workspace"
        }
    }

    private fun formatHexRgb(argb: Int): String {
        val rgb = argb and 0x00FFFFFF
        return String.format(Locale.US, "#%06X", rgb)
    }
}
