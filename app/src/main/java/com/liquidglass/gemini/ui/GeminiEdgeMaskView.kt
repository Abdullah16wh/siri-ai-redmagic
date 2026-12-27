package com.liquidglass.gemini.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.view.View
import kotlin.math.roundToInt

/**
 * Determines how [GeminiEdgeMaskView] replaces Google Gemini / Google Intelligence visuals:
 * - [PERIMETER_AND_LOWER_SHEET]: Erases Google's glowing top, left, and right screen borders plus
 *   its lower Ask Gemini bar / sheet using 1:1 feathered pixels from the pre-Gemini screen snapshot.
 * - [FULL_SCREEN_REPLACEMENT]: Covers 100% of Google's full-screen Gemini Live UI & animations
 *   with the clean pre-Gemini screen snapshot so ONLY our Siri AI Liquid Glass overlay UI and
 *   animations appear over the user's app.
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

    // Surgical thin edge strips (~14dp sides, ~12dp top) erase Google's glowing border
    // without slicing off Google toasts, notifications, or UI text (e.g. "Microphone...")
    val maxSideW = safeW * 0.08f
    val sideStripW = (14f * safeDensity).coerceIn(8f * safeDensity, maxSideW)
    val sideFeather = (6f * safeDensity).coerceAtMost(sideStripW * 0.50f)

    val maxTopH = safeH * 0.04f
    val topStripH = (12f * safeDensity).coerceIn(8f * safeDensity, maxTopH)
    val topFeather = (6f * safeDensity).coerceAtMost(topStripH * 0.50f)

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
 * Gemini Intelligence / Google Gemini Live and *below* our interactive Siri AI Liquid Glass overlay.
 *
 * Uses Adreno/Mali/HyperOS-safe `saveLayer` + `DST_IN` `LinearGradient` alpha feathering over a
 * single plain `BitmapShader` (never `ComposeShader`) so there are zero black-box or driver glitches.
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

    private val dstInMode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)

    private val sourcePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val topMaskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = dstInMode }
    private val leftMaskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = dstInMode }
    private val rightMaskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = dstInMode }
    private val bottomMaskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = dstInMode }

    private val fullScreenVeilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        // Ultra-light optical tint only (never dims the user's underlying wallpaper/app)
        color = Color.argb(12, 10, 14, 24)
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
        sourcePaint.shader = null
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

        val topSpan = geom.topStripHeightPx.coerceAtLeast(1f)
        val solidTopStop = ((topSpan - geom.topFeatherPx) / topSpan).coerceIn(0.25f, 0.88f)
        topMaskPaint.shader = LinearGradient(
            0f, 0f, 0f, topSpan,
            intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
            floatArrayOf(0f, solidTopStop, 1f),
            Shader.TileMode.CLAMP
        )

        val sideSpan = geom.sideStripWidthPx.coerceAtLeast(1f)
        val solidLeftStop = ((sideSpan - geom.sideFeatherPx) / sideSpan).coerceIn(0.25f, 0.88f)
        leftMaskPaint.shader = LinearGradient(
            0f, 0f, sideSpan, 0f,
            intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
            floatArrayOf(0f, solidLeftStop, 1f),
            Shader.TileMode.CLAMP
        )

        val rightStart = (w - sideSpan).coerceAtLeast(0f)
        val solidRightStop = (geom.sideFeatherPx / sideSpan).coerceIn(0.12f, 0.75f)
        rightMaskPaint.shader = LinearGradient(
            rightStart, 0f, w.toFloat(), 0f,
            intArrayOf(Color.TRANSPARENT, Color.WHITE, Color.WHITE),
            floatArrayOf(0f, solidRightStop, 1f),
            Shader.TileMode.CLAMP
        )

        val lowerSpan = (h - geom.lowerMaskTopPx).coerceAtLeast(1f)
        val bottomFeatherStop = (geom.lowerFeatherPx / lowerSpan).coerceIn(0.04f, 0.35f)
        bottomMaskPaint.shader = LinearGradient(
            0f, geom.lowerMaskTopPx, 0f, h.toFloat(),
            intArrayOf(Color.TRANSPARENT, Color.WHITE, Color.WHITE),
            floatArrayOf(0f, bottomFeatherStop, 1f),
            Shader.TileMode.CLAMP
        )

        if (bmp != null) {
            val ok = runCatching {
                val bmpShader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                shaderMatrix.reset()
                shaderMatrix.setScale(
                    w.toFloat() / bmp.width.toFloat(),
                    h.toFloat() / bmp.height.toFloat()
                )
                bmpShader.setLocalMatrix(shaderMatrix)
                sourcePaint.shader = bmpShader
            }.isSuccess
            if (!ok) {
                applyFallbackSourceGradient(h)
            }
        } else {
            applyFallbackSourceGradient(h)
        }
    }

    private fun applyFallbackSourceGradient(h: Int) {
        // Translucent deep sapphire-slate fallback for feathered edges only (never an opaque black wall)
        sourcePaint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(Color.argb(120, 12, 16, 26), Color.argb(148, 16, 22, 34)),
            floatArrayOf(0f, 1f),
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
            val hasValidBackdrop = bmp != null && !bmp.isRecycled && bmp.width > 0 && bmp.height > 0
            if (bmp != null && bmp.isRecycled) {
                backdropBitmap = null
                rebuildShadersIfNeeded(force = true)
            } else if (geometry == null || sourcePaint.shader == null) {
                rebuildShadersIfNeeded(force = true)
            }

            if (coverageMode == GeminiMaskCoverageMode.FULL_SCREEN_REPLACEMENT) {
                if (hasValidBackdrop) {
                    canvas.drawRect(0f, 0f, w, h, sourcePaint)
                    canvas.drawRect(0f, 0f, w, h, fullScreenVeilPaint)
                    return
                }
                // Without a clean pre-Gemini snapshot, never paint an opaque black rectangle across
                // the full screen; gracefully fall through to lightweight feathered perimeter masking.
            }

            val geom = geometry ?: return
            val sideW = geom.sideStripWidthPx.roundToInt().toFloat()
            val topH = geom.topStripHeightPx.roundToInt().toFloat()
            val lowerTop = geom.lowerMaskTopPx
            val sideBottom = (lowerTop + geom.lowerFeatherPx).coerceAtMost(h)

            // Draw each feathered region via an isolated GPU-safe saveLayer + DST_IN alpha mask
            if (topH > 0f) {
                val save = canvas.saveLayer(0f, 0f, w, topH, null)
                canvas.drawRect(0f, 0f, w, topH, sourcePaint)
                canvas.drawRect(0f, 0f, w, topH, topMaskPaint)
                canvas.restoreToCount(save)
            }

            if (sideW > 0f && sideBottom > 0f) {
                val saveL = canvas.saveLayer(0f, 0f, sideW, sideBottom, null)
                canvas.drawRect(0f, 0f, sideW, sideBottom, sourcePaint)
                canvas.drawRect(0f, 0f, sideW, sideBottom, leftMaskPaint)
                canvas.restoreToCount(saveL)

                val rightLeft = (w - sideW).coerceAtLeast(0f)
                val saveR = canvas.saveLayer(rightLeft, 0f, w, sideBottom, null)
                canvas.drawRect(rightLeft, 0f, w, sideBottom, sourcePaint)
                canvas.drawRect(rightLeft, 0f, w, sideBottom, rightMaskPaint)
                canvas.restoreToCount(saveR)
            }

            if (lowerTop < h) {
                val saveB = canvas.saveLayer(0f, lowerTop, w, h, null)
                canvas.drawRect(0f, lowerTop, w, h, sourcePaint)
                canvas.drawRect(0f, lowerTop, w, h, bottomMaskPaint)
                canvas.restoreToCount(saveB)
            }
        }
    }
}
