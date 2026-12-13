package com.liquidglass.gemini.system

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import kotlin.math.max
import kotlin.math.min

data class AmbientTintPalette(
    val primaryArgb: Int = DEFAULT_PRIMARY_ARGB,
    val accentArgb: Int = DEFAULT_ACCENT_ARGB
) {
    companion object {
        const val DEFAULT_PRIMARY_ARGB: Int = 0xFFD8AF82.toInt() // Warm Titanium Champagne
        const val DEFAULT_ACCENT_ARGB: Int = 0xFF3CE4FF.toInt()  // Optical Prism Cyan
    }
}

/**
 * Listens in real time to Android's system [WallpaperManager.OnColorsChangedListener] (Android 13+
 * zero-permission ambient color extraction) and extracts balanced ambient primary/accent tints
 * from captured backdrop bitmaps for 144Hz AGSL shader adaptation.
 */
class AmbientWallpaperTracker(
    context: Context,
    private val onPaletteChanged: (AmbientTintPalette) -> Unit
) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val wallpaperManager: WallpaperManager? = try {
        WallpaperManager.getInstance(appContext)
    } catch (_: Exception) {
        null
    }

    private val colorsListener = WallpaperManager.OnColorsChangedListener { colors, which ->
        if ((which and WallpaperManager.FLAG_SYSTEM) != 0 || (which and WallpaperManager.FLAG_LOCK) != 0) {
            latestSystemPalette = fromWallpaperColors(colors)
            onPaletteChanged(latestSystemPalette)
        }
    }

    @Volatile
    var latestSystemPalette: AmbientTintPalette = AmbientTintPalette()
        private set

    private var isStarted = false

    fun start() {
        if (isStarted) return
        isStarted = true
        val initialColors = try {
            wallpaperManager?.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                ?: wallpaperManager?.getWallpaperColors(WallpaperManager.FLAG_LOCK)
        } catch (_: Exception) {
            null
        }
        latestSystemPalette = fromWallpaperColors(initialColors)
        onPaletteChanged(latestSystemPalette)

        try {
            wallpaperManager?.addOnColorsChangedListener(colorsListener, handler)
        } catch (_: Exception) {
        }
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false
        try {
            wallpaperManager?.removeOnColorsChangedListener(colorsListener)
        } catch (_: Exception) {
        }
    }

    companion object {
        private val SAMPLE_X = floatArrayOf(
            0.20f, 0.50f, 0.80f,
            0.15f, 0.50f, 0.85f,
            0.22f, 0.50f, 0.78f,
            0.30f, 0.50f, 0.70f
        )
        private val SAMPLE_Y = floatArrayOf(
            0.08f, 0.06f, 0.08f,
            0.18f, 0.18f, 0.18f,
            0.28f, 0.28f, 0.28f,
            0.42f, 0.42f, 0.42f
        )

        fun fromWallpaperColors(colors: WallpaperColors?): AmbientTintPalette {
            if (colors == null) return AmbientTintPalette()
            val primary = enhanceChroma(colors.primaryColor.toArgb(), fallback = AmbientTintPalette.DEFAULT_PRIMARY_ARGB)
            val secondaryInt = (colors.secondaryColor ?: colors.tertiaryColor)?.toArgb()
                ?: shiftHueAccent(primary)
            val accent = enhanceChroma(secondaryInt, fallback = AmbientTintPalette.DEFAULT_ACCENT_ARGB, minSat = 0.42f)
            return AmbientTintPalette(primaryArgb = primary, accentArgb = accent)
        }

        /**
         * Fast 12-point ambient sampling around the top glass droplet/card footprint on a captured
         * screen or wallpaper bitmap (< 0.05 ms).
         */
        fun extractFromBitmap(bitmap: Bitmap?): AmbientTintPalette {
            if (bitmap == null || bitmap.isRecycled || bitmap.width < 4 || bitmap.height < 4) {
                return AmbientTintPalette()
            }
            if (bitmap.config == Bitmap.Config.HARDWARE) {
                return AmbientTintPalette()
            }
            return runCatching {
                val w = bitmap.width
                val h = bitmap.height

                var rSum = 0f
                var gSum = 0f
                var bSum = 0f
                var bestVividColor = AmbientTintPalette.DEFAULT_ACCENT_ARGB
                var bestVividScore = -1f

                for (i in SAMPLE_X.indices) {
                    val px = (w * SAMPLE_X[i]).toInt().coerceIn(0, w - 1)
                    val py = (h * SAMPLE_Y[i]).toInt().coerceIn(0, h - 1)
                    val argb = bitmap.getPixel(px, py)
                    val r = Color.red(argb) / 255f
                    val g = Color.green(argb) / 255f
                    val b = Color.blue(argb) / 255f
                    rSum += r
                    gSum += g
                    bSum += b

                    val cMax = max(r, max(g, b))
                    val cMin = min(r, min(g, b))
                    val chroma = cMax - cMin
                    val vividScore = chroma * (0.4f + 0.6f * cMax)
                    if (vividScore > bestVividScore) {
                        bestVividScore = vividScore
                        bestVividColor = argb
                    }
                }

                val count = SAMPLE_X.size.toFloat()
                val avgArgb = Color.rgb(
                    ((rSum / count) * 255f).toInt().coerceIn(0, 255),
                    ((gSum / count) * 255f).toInt().coerceIn(0, 255),
                    ((bSum / count) * 255f).toInt().coerceIn(0, 255)
                )
                val primary = enhanceChroma(avgArgb, fallback = AmbientTintPalette.DEFAULT_PRIMARY_ARGB, minSat = 0.22f)
                val accent = if (bestVividScore > 0.10f) {
                    enhanceChroma(bestVividColor, fallback = AmbientTintPalette.DEFAULT_ACCENT_ARGB, minSat = 0.48f)
                } else {
                    shiftHueAccent(primary)
                }
                AmbientTintPalette(primaryArgb = primary, accentArgb = accent)
            }.getOrDefault(AmbientTintPalette())
        }

        private fun enhanceChroma(argb: Int, fallback: Int, minSat: Float = 0.28f): Int {
            val hsv = FloatArray(3)
            Color.colorToHSV(argb, hsv)
            if (hsv[2] < 0.08f) return fallback
            hsv[1] = max(hsv[1], minSat).coerceIn(0f, 0.92f)
            hsv[2] = hsv[2].coerceIn(0.46f, 0.96f)
            return Color.HSVToColor(hsv)
        }

        private fun shiftHueAccent(primaryArgb: Int): Int {
            val hsv = FloatArray(3)
            Color.colorToHSV(primaryArgb, hsv)
            hsv[0] = (hsv[0] + 150f) % 360f
            hsv[1] = max(hsv[1], 0.56f).coerceIn(0f, 0.94f)
            hsv[2] = hsv[2].coerceIn(0.64f, 0.98f)
            return Color.HSVToColor(hsv)
        }
    }
}
