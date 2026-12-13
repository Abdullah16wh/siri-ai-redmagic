package com.liquidglass.gemini.system

import android.os.Build

/**
 * Adaptive frame pacing and GPU budget helper so real 120Hz+ hardware runs at full display
 * refresh while virtual/streaming emulators (often software-GL/SwiftShader or CPU-bound)
 * skip idle shader/sensor loops and maintain fluid 60 FPS scrolling and spring gestures.
 */
object RenderPerfProfile {

    val isEmulator: Boolean by lazy {
        val fp = Build.FINGERPRINT.lowercase()
        val model = Build.MODEL.lowercase()
        val mfg = Build.MANUFACTURER.lowercase()
        val hw = Build.HARDWARE.lowercase()
        val product = Build.PRODUCT.lowercase()
        val brand = Build.BRAND.lowercase()
        val device = Build.DEVICE.lowercase()

        fp.startsWith("generic") ||
            fp.startsWith("unknown") ||
            fp.contains("emulator") ||
            model.contains("google_sdk") ||
            model.contains("emulator") ||
            model.contains("android sdk built for") ||
            mfg.contains("genymotion") ||
            hw.contains("goldfish") ||
            hw.contains("ranchu") ||
            hw.contains("cutf") ||
            product.contains("sdk") ||
            product.contains("emulator") ||
            product.contains("vbox") ||
            (brand.startsWith("generic") && device.startsWith("generic"))
    }

    val maxRefPhotoDimensionPx: Int
        get() = if (isEmulator) 640 else 1080

    fun shouldRunContinuousClock(isActivelyAnimating: Boolean): Boolean =
        if (isEmulator) isActivelyAnimating else true

    fun frameDelayMillis(isActivelyAnimating: Boolean): Long = when {
        isEmulator && isActivelyAnimating -> 28L
        isEmulator -> 80L
        isActivelyAnimating -> 0L
        else -> 32L
    }

    fun minFrameIntervalNanos(isActivelyAnimating: Boolean): Long = when {
        isEmulator && isActivelyAnimating -> 28_000_000L
        isEmulator -> 80_000_000L
        isActivelyAnimating -> 0L
        else -> 32_000_000L
    }

    fun shouldAdvanceFrame(
        lastAdvanceNanos: Long,
        frameNanos: Long,
        isActivelyAnimating: Boolean
    ): Boolean {
        val minInterval = minFrameIntervalNanos(isActivelyAnimating)
        if (minInterval <= 0L || lastAdvanceNanos == 0L) return true
        return (frameNanos - lastAdvanceNanos) >= minInterval
    }
}
