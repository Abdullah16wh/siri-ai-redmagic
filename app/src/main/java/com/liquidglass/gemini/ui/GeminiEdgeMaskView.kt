package com.liquidglass.gemini.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Shader
import android.view.View
import kotlin.math.roundToInt

/**
 * Determines how [GeminiEdgeMaskView] replaces Google Gemini / Google Intelligence visuals:
 * - [PERIMETER_AND_LOWER_SHEET]: Erases Google's glowing top, left, and right screen borders plus
 *   its lower Ask Gemini bar / sheet using 1:1 feathered pixels from the pre-Gemini screen snapshot.
 * - [FULL_SCREEN_REPLACEMENT]: Covers 100% of Google's full-screen Gemini Live UI & animations
 *   with the clean pre-Gemini screen snapshot so ONLY our Liquid Glass overlay UI and animations
 *   appear over the user's app.
 */
enum class GeminiMaskCoverageMode {
    PERIMETER_AND_LOWER_SHEET,
    FULL_SCREEN_REPLACEMENT
}

/**
 * Pure geometry specification for masking Google Gemini Intelligence's lower sheet bar
 * and all four glowing screen borders (top, left, right, bottom).
 */
data class GeminiMaskGeometry(
    val sideStripWidthPx: Float,
    val sideFeatherPx: Float,
    val lowerMaskTopPx: Float,
    val lowerFeatherPx: Float,
    val topStripHeightPx: Float = 0f,
    val topFeatherPx: Float = 0f
)

/**
 * Computes exact pixel geometry for the feathered top/left/right edge masks and lower Gemini sheet
 * mask. Guarantees our top Liquid Glass overlay (top ~42% center zone) is never obscured while
 * completely erasing Google's glowing screen perimeter and lower Gemini Intelligence bar/sheet.
 */
fun computeGeminiMaskGeometry(
    screenWidthPx: Int,
    screenHeightPx: Int,
    density: Float,
    detectedLowerTopPx: Int = -1
): GeminiMaskGeometry {
    val safeW = screenWidthPx.coerceAtLeast(1)
    val safeH = screenHeightPx.coerceAtLeast(1)
    val safeDensity = density.coerceAtLeast(1f)

    // Cover ~46dp of solid + feathered side glow on left and right edges (clamped to <= 16% width)
    val maxSideW = safeW * 0.16f
    val sideStripW = (46f * safeDensity).coerceIn(28f * safeDensity, maxSideW)
    val sideFeather = (18f * safeDensity).coerceAtMost(sideStripW * 0.45f)

    // Cover Google's glowing top edge aura (~52dp, clamped to <= 8% screen height)
    val maxTopH = safeH * 0.08f
    val topStripH = (52f * safeDensity).coerceIn(24f * safeDensity, maxTopH)
    val topFeather = (18f * safeDensity).coerceAtMost(topStripH * 0.48f)

    // Default lower Gemini sheet covers the bottom ~38% of screen; if Accessibility reports a
    // taller bottom sheet, expand upward (with 28dp top margin for Google's top sheet glow) while
    // keeping the top 42% of the screen completely clear for our Liquid Glass overlay.
    val defaultLowerTop = safeH * 0.62f
    val minAllowedTop = safeH * 0.42f
    val maxAllowedTop = safeH * 0.70f
    val rawLowerTop = if (detectedLowerTopPx in 1 until safeH) {
        minOf(defaultLowerTop, detectedLowerTopPx.toFloat() - 28f * safeDensity)
    } else {
        defaultLowerTop
    }
    val lowerTop = rawLowerTop.coerceIn(minAllowedTop, maxAllowedTop)
    val lowerFeather = (24f * safeDensity).coerceAtMost((safeH - lowerTop) * 0.25f).coerceAtLeast(1f)

    return GeminiMaskGeometry(
        sideStripWidthPx = sideStripW,
        sideFeatherPx = sideFeather,
        lowerMaskTopPx = lowerTop,
        lowerFeatherPx = lowerFeather,
        topStripHeightPx = topStripH,
        topFeatherPx = topFeather
    )
}

/**
 * Hardware-accelerated, zero-touch Accessibility overlay view layered directly *above* Google
 * Gemini Intelligence / Google Gemini Live and *below* our interactive Liquid Glass overlay.
 *
 * Paints exact 1:1 pixels from the pre-Gemini screen snapshot over Google's native UI, lower Ask
 * bar, 4-edge glowing border animations, and full-screen Gemini Live animations so Google's live
 * engine runs completely underneath while ONLY the user's underlying screen and our Liquid Glass
 * Gemini UI & animations remain visible.
 */
class GeminiEdgeMaskView(context: Context) : View(context) {

    private var backdropBitmap: Bitmap? = null
    private var detectedLowerTopPx: Int = -1
    private var coverageMode: GeminiMaskCoverageMode = GeminiMaskCoverageMode.PERIMETER_AND_LOWER_SHEET

    private var cachedWidth: Int = 0
    private var cachedHeight: Int = 0
    private var cachedBitmapRef: Bitmap? = null
    private var cachedLowerTopPx: Int = -1
    private var cachedCoverageMode: GeminiMaskCoverageMode = GeminiMaskCoverageMode.PERIMETER_AND_LOWER_SHEET
    private var geometry: GeminiMaskGeometry? = null

    private val topPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bottomPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fullScreenPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fullScreenVeilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(64, 7, 10, 16)
    }
    private val shaderMatrix = Matrix()

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    fun updateMaskState(
        cleanBackdrop: Bitmap?,
        lowerSheetTopPx: Int,
        mode: GeminiMaskCoverageMode = GeminiMaskCoverageMode.PERIMETER_AND_LOWER_SHEET
    ) {
        val validBitmap = cleanBackdrop?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
        val bitmapChanged = validBitmap !== backdropBitmap
        val boundsChanged = lowerSheetTopPx != detectedLowerTopPx
        val modeChanged = mode != coverageMode
        backdropBitmap = validBitmap
        detectedLowerTopPx = lowerSheetTopPx
        coverageMode = mode
        if (bitmapChanged || boundsChanged || modeChanged) {
            rebuildShadersIfNeeded(force = true)
            invalidate()
        }
    }

    fun clearBackdrop() {
        backdropBitmap = null
        cachedBitmapRef = null
        topPaint.shader = null
        leftPaint.shader = null
        rightPaint.shader = null
        bottomPaint.shader = null
        fullScreenPaint.shader = null
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildShadersIfNeeded(force = true)
    }

    private fun rebuildShadersIfNeeded(force: Boolean) {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return

        val bmp = backdropBitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
        if (!force &&
            w == cachedWidth &&
            h == cachedHeight &&
            bmp === cachedBitmapRef &&
            detectedLowerTopPx == cachedLowerTopPx &&
            coverageMode == cachedCoverageMode
        ) {
            return
        }

        cachedWidth = w
        cachedHeight = h
        cachedBitmapRef = bmp
        cachedLowerTopPx = detectedLowerTopPx
        cachedCoverageMode = coverageMode

        val geom = computeGeminiMaskGeometry(
            screenWidthPx = w,
            screenHeightPx = h,
            density = resources.displayMetrics.density,
            detectedLowerTopPx = detectedLowerTopPx
        )
        geometry = geom

        val solidTopStop = ((geom.topStripHeightPx - geom.topFeatherPx) / geom.topStripHeightPx.coerceAtLeast(1f))
            .coerceIn(0.25f, 0.88f)
        val topAlphaMask = LinearGradient(
            0f, 0f, 0f, geom.topStripHeightPx.coerceAtLeast(1f),
            intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
            floatArrayOf(0f, solidTopStop, 1f),
            Shader.TileMode.CLAMP
        )

        val solidLeftStop = ((geom.sideStripWidthPx - geom.sideFeatherPx) / geom.sideStripWidthPx)
            .coerceIn(0.25f, 0.88f)
        val leftAlphaMask = LinearGradient(
            0f, 0f, geom.sideStripWidthPx, 0f,
            intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
            floatArrayOf(0f, solidLeftStop, 1f),
            Shader.TileMode.CLAMP
        )

        val rightStart = (w - geom.sideStripWidthPx).coerceAtLeast(0f)
        val solidRightStop = (geom.sideFeatherPx / geom.sideStripWidthPx)
            .coerceIn(0.12f, 0.75f)
        val rightAlphaMask = LinearGradient(
            rightStart, 0f, w.toFloat(), 0f,
            intArrayOf(Color.TRANSPARENT, Color.WHITE, Color.WHITE),
            floatArrayOf(0f, solidRightStop, 1f),
            Shader.TileMode.CLAMP
        )

        val lowerSpan = (h - geom.lowerMaskTopPx).coerceAtLeast(1f)
        val bottomFeatherStop = (geom.lowerFeatherPx / lowerSpan).coerceIn(0.04f, 0.35f)
        val bottomAlphaMask = LinearGradient(
            0f, geom.lowerMaskTopPx, 0f, h.toFloat(),
            intArrayOf(Color.TRANSPARENT, Color.WHITE, Color.WHITE),
            floatArrayOf(0f, bottomFeatherStop, 1f),
            Shader.TileMode.CLAMP
        )

        if (bmp != null) {
            val composed = runCatching {
                val bmpShader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                shaderMatrix.reset()
                shaderMatrix.setScale(
                    w.toFloat() / bmp.width.toFloat(),
                    h.toFloat() / bmp.height.toFloat()
                )
                bmpShader.setLocalMatrix(shaderMatrix)

                fullScreenPaint.shader = bmpShader
                topPaint.shader = ComposeShader(bmpShader, topAlphaMask, PorterDuff.Mode.DST_IN)
                leftPaint.shader = ComposeShader(bmpShader, leftAlphaMask, PorterDuff.Mode.DST_IN)
                rightPaint.shader = ComposeShader(bmpShader, rightAlphaMask, PorterDuff.Mode.DST_IN)
                bottomPaint.shader = ComposeShader(bmpShader, bottomAlphaMask, PorterDuff.Mode.DST_IN)
            }.isSuccess
            if (!composed) {
                applyFallbackScrimShaders(w, h, geom, solidTopStop, solidLeftStop, rightStart, solidRightStop, bottomFeatherStop)
            }
        } else {
            applyFallbackScrimShaders(w, h, geom, solidTopStop, solidLeftStop, rightStart, solidRightStop, bottomFeatherStop)
        }
    }

    private fun applyFallbackScrimShaders(
        w: Int,
        h: Int,
        geom: GeminiMaskGeometry,
        solidTopStop: Float,
        solidLeftStop: Float,
        rightStart: Float,
        solidRightStop: Float,
        bottomFeatherStop: Float
    ) {
        val scrim = Color.argb(246, 10, 12, 18)
        val scrimClear = Color.argb(0, 10, 12, 18)
        fullScreenPaint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(Color.argb(248, 8, 10, 16), Color.argb(252, 12, 15, 24)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        topPaint.shader = LinearGradient(
            0f, 0f, 0f, geom.topStripHeightPx.coerceAtLeast(1f),
            intArrayOf(scrim, scrim, scrimClear),
            floatArrayOf(0f, solidTopStop, 1f),
            Shader.TileMode.CLAMP
        )
        leftPaint.shader = LinearGradient(
            0f, 0f, geom.sideStripWidthPx, 0f,
            intArrayOf(scrim, scrim, scrimClear),
            floatArrayOf(0f, solidLeftStop, 1f),
            Shader.TileMode.CLAMP
        )
        rightPaint.shader = LinearGradient(
            rightStart, 0f, w.toFloat(), 0f,
            intArrayOf(scrimClear, scrim, scrim),
            floatArrayOf(0f, solidRightStop, 1f),
            Shader.TileMode.CLAMP
        )
        bottomPaint.shader = LinearGradient(
            0f, geom.lowerMaskTopPx, 0f, h.toFloat(),
            intArrayOf(scrimClear, scrim, scrim),
            floatArrayOf(0f, bottomFeatherStop, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        runCatching {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val bmp = backdropBitmap
            if (bmp != null && bmp.isRecycled) {
                backdropBitmap = null
                rebuildShadersIfNeeded(force = true)
            } else if (geometry == null) {
                rebuildShadersIfNeeded(force = true)
            }

            if (coverageMode == GeminiMaskCoverageMode.FULL_SCREEN_REPLACEMENT) {
                // Completely replace Google's full-screen Gemini Live UI & animations with the
                // clean pre-Gemini screen snapshot + subtle atmospheric tint so ONLY our Liquid
                // Glass UI and animations appear.
                canvas.drawRect(0f, 0f, w, h, fullScreenPaint)
                canvas.drawRect(0f, 0f, w, h, fullScreenVeilPaint)
                return
            }

            val geom = geometry ?: return
            val sideW = geom.sideStripWidthPx.roundToInt().toFloat()
            val topH = geom.topStripHeightPx.roundToInt().toFloat()
            val lowerTop = geom.lowerMaskTopPx

            // 1. Erase Google Gemini's top glowing color edge
            if (topH > 0f) {
                canvas.drawRect(0f, 0f, w, topH, topPaint)
            }

            // 2. Erase Google Gemini's left & right glowing color edges above the bottom sheet
            canvas.drawRect(0f, 0f, sideW, (lowerTop + geom.lowerFeatherPx).coerceAtMost(h), leftPaint)
            canvas.drawRect((w - sideW).coerceAtLeast(0f), 0f, w, (lowerTop + geom.lowerFeatherPx).coerceAtMost(h), rightPaint)

            // 3. Erase Google Gemini's lower Intelligence sheet / Ask bar across the full width
            canvas.drawRect(0f, lowerTop, w, h, bottomPaint)
        }
    }
}
