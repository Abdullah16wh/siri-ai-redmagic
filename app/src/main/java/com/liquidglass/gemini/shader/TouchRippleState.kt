package com.liquidglass.gemini.shader

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.pow

data class OpticalTouchRipple(
    val originX: Float,
    val originY: Float,
    val startTimeNanos: Long,
    val strength: Float = 1.0f
)

data class ActiveRippleUniform(
    val x: Float,
    val y: Float,
    val progress: Float,
    val strength: Float
) {
    companion object {
        val INACTIVE = ActiveRippleUniform(0f, 0f, 0f, 0f)
    }
}

object TouchRippleMath {
    const val RIPPLE_DURATION_SEC: Float = 0.72f

    fun evaluateRipple(
        ripple: OpticalTouchRipple?,
        nowNanos: Long,
        originOffsetX: Float = 0f,
        originOffsetY: Float = 0f
    ): ActiveRippleUniform {
        if (ripple == null) return ActiveRippleUniform.INACTIVE
        val elapsedSec = (nowNanos - ripple.startTimeNanos) / 1_000_000_000f
        if (elapsedSec < 0f || elapsedSec >= RIPPLE_DURATION_SEC) {
            return ActiveRippleUniform.INACTIVE
        }
        val t = (elapsedSec / RIPPLE_DURATION_SEC).coerceIn(0f, 1f)
        val easedProgress = 1f - (1f - t).pow(2.35f)
        val decayedStrength = (ripple.strength.coerceIn(0f, 1.5f) * (1f - t).pow(1.25f))
            .coerceIn(0f, 1.5f)
        return ActiveRippleUniform(
            x = ripple.originX - originOffsetX,
            y = ripple.originY - originOffsetY,
            progress = easedProgress,
            strength = decayedStrength
        )
    }
}

/**
 * Circular two-slot touch ripple state tracker for interactive AGSL optical refraction waves.
 * Uses monotonic [System.nanoTime] so ripples synchronize across parent stages and child overlays.
 */
@Stable
class TouchRippleController {
    private var slot0: OpticalTouchRipple? = null
    private var slot1: OpticalTouchRipple? = null
    private var nextSlot = 0

    var rippleEpoch by mutableIntStateOf(0)
        private set

    fun trigger(
        x: Float,
        y: Float,
        strength: Float = 1.0f,
        nowNanos: Long = System.nanoTime()
    ) {
        val ripple = OpticalTouchRipple(
            originX = x,
            originY = y,
            startTimeNanos = nowNanos,
            strength = strength.coerceIn(0.2f, 1.5f)
        )
        if (nextSlot == 0) {
            slot0 = ripple
            nextSlot = 1
        } else {
            slot1 = ripple
            nextSlot = 0
        }
        rippleEpoch++
    }

    fun hasActiveRipples(nowNanos: Long = System.nanoTime()): Boolean {
        val durationNanos = (TouchRippleMath.RIPPLE_DURATION_SEC * 1_000_000_000f).toLong()
        val s0Active = slot0?.let { nowNanos - it.startTimeNanos in 0L until durationNanos } == true
        val s1Active = slot1?.let { nowNanos - it.startTimeNanos in 0L until durationNanos } == true
        return s0Active || s1Active
    }

    fun sampleSlots(
        nowNanos: Long = System.nanoTime(),
        originOffset: Offset = Offset.Zero
    ): Pair<ActiveRippleUniform, ActiveRippleUniform> {
        val u0 = TouchRippleMath.evaluateRipple(slot0, nowNanos, originOffset.x, originOffset.y)
        val u1 = TouchRippleMath.evaluateRipple(slot1, nowNanos, originOffset.x, originOffset.y)
        return u0 to u1
    }
}
