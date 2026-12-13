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
 * Pure geometry specification for masking Google Gemini Intelligence's lower sheet bar
 * and colorful glowing left/right screen borders.
 */
data class GeminiMaskGeometry(
    val sideStripWidthPx: Float,
    val sideFeatherPx: Float,
    val lowerMaskTopPx: Float,
    val lowerFeatherPx: Float
)

/**
 * Computes exact pixel geometry for the feathered left/right edge masks and lower Gemini sheet mask.
 * Guarantees our top Liquid Glass overlay (top ~38% of screen) is never obscured while completely
 * covering Google's lower Gemini Intelligence bar and glowing side rails.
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

    // Cover ~44dp of solid + feathered side glow on left and right edges (clamped to <= 16% width)
    val maxSideW = safeW * 0.16f
    val sideStripW = (46f * safeDensity).coerceIn(28f * safeDensity, maxSideW)
    val sideFeather = (18f * safeDensity).coerceAtMost(sideStripW * 0.45f)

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
        lowerFeatherPx = lowerFeather
    )
}

/**
 * Hardware-accelerated, zero-touch Accessibility overlay view layered directly *above* Google
 * Gemini Intelligence and *below* our top Liquid Glass overlay.
 *
 * Paints exact 1:1 cropped pixels from the pre-Gemini screen snapshot (with smooth feathered
 * edges) over Google's colorful glowing left/right screen borders and lower Gemini Intelligence
 * bar so only the user's underlying screen and our Liquid Glass overlay remain visible.
 */
class GeminiEdgeMaskView(context: Context) : View(context) {

    private var backdropBitmap: Bitmap? = null
    private var detectedLowerTopPx: Int = -1

    private var cachedWidth: Int = 0
    private var cachedHeight: Int = 0
    private var cachedBitmapRef: Bitmap? = null
    private var cachedLowerTopPx: Int = -1
    private var geometry: GeminiMaskGeometry? = null

    private val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bottomPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shaderMatrix = Matrix()

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    fun updateMaskState(
        cleanBackdrop: Bitmap?,
        lowerSheetTopPx: Int
    ) {
        val validBitmap = cleanBackdrop?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
        val bitmapChanged = validBitmap !== backdropBitmap
        val boundsChanged = lowerSheetTopPx != detectedLowerTopPx
        backdropBitmap = validBitmap
        detectedLowerTopPx = lowerSheetTopPx
        if (bitmapChanged || boundsChanged) {
            rebuildShadersIfNeeded(force = true)
            invalidate()
        }
    }

    fun clearBackdrop() {
        backdropBitmap = null
        cachedBitmapRef = null
        leftPaint.shader = null
        rightPaint.shader = null
        bottomPaint.shader = null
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
            detectedLowerTopPx == cachedLowerTopPx
        ) {
            return
        }

        cachedWidth = w
        cachedHeight = h
        cachedBitmapRef = bmp
        cachedLowerTopPx = detectedLowerTopPx

        val geom = computeGeminiMaskGeometry(
            screenWidthPx = w,
            screenHeightPx = h,
            density = resources.displayMetrics.density,
            detectedLowerTopPx = detectedLowerTopPx
        )
        geometry = geom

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

                leftPaint.shader = ComposeShader(bmpShader, leftAlphaMask, PorterDuff.Mode.DST_IN)
                rightPaint.shader = ComposeShader(bmpShader, rightAlphaMask, PorterDuff.Mode.DST_IN)
                bottomPaint.shader = ComposeShader(bmpShader, bottomAlphaMask, PorterDuff.Mode.DST_IN)
            }.isSuccess
            if (!composed) {
                applyFallbackScrimShaders(w, h, geom, solidLeftStop, rightStart, solidRightStop, bottomFeatherStop)
            }
        } else {
            applyFallbackScrimShaders(w, h, geom, solidLeftStop, rightStart, solidRightStop, bottomFeatherStop)
        }
    }

    private fun applyFallbackScrimShaders(
        w: Int,
        h: Int,
        geom: GeminiMaskGeometry,
        solidLeftStop: Float,
        rightStart: Float,
        solidRightStop: Float,
        bottomFeatherStop: Float
    ) {
        val scrim = Color.argb(242, 11, 13, 18)
        val scrimClear = Color.argb(0, 11, 13, 18)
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

            // Guard against recycled external bitmap
            val bmp = backdropBitmap
            if (bmp != null && bmp.isRecycled) {
                backdropBitmap = null
                rebuildShadersIfNeeded(force = true)
            } else if (geometry == null) {
                rebuildShadersIfNeeded(force = true)
            }

            val geom = geometry ?: return
            val sideW = geom.sideStripWidthPx.roundToInt().toFloat()
            val lowerTop = geom.lowerMaskTopPx

            // 1. Erase Google Gemini's left & right glowing color edges above the bottom sheet
            canvas.drawRect(0f, 0f, sideW, (lowerTop + geom.lowerFeatherPx).coerceAtMost(h), leftPaint)
            canvas.drawRect((w - sideW).coerceAtLeast(0f), 0f, w, (lowerTop + geom.lowerFeatherPx).coerceAtMost(h), rightPaint)

            // 2. Erase Google Gemini's lower Intelligence sheet / Ask bar across the full width
            canvas.drawRect(0f, lowerTop, w, h, bottomPaint)
        }
    }
}
