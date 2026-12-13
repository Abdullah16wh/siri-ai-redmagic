package com.liquidglass.gemini.system

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs
import kotlin.math.exp

/**
 * Normalizes gravity and fuses high-rate gyroscope angular velocity into smooth `[-1, 1]`
 * 3D parallax & environment tilt offsets centered around comfortable handheld viewing posture.
 */
object EnvironmentTiltMath {
    private const val GRAVITY_EARTH = 9.81f
    private const val REST_PITCH_NORM = 0.45f
    private const val GYRO_NOISE_DEADZONE_RAD_S = 0.015f

    fun normalizeGravity(gx: Float, gy: Float, gz: Float): Offset {
        val normX = (-gx / GRAVITY_EARTH).coerceIn(-1.0f, 1.0f)
        val normY = ((gy / GRAVITY_EARTH) - REST_PITCH_NORM).coerceIn(-1.0f, 1.0f)
        // Dampen jitter when device lies completely flat or face-down
        val magnitudeOk = (gx * gx + gy * gy + gz * gz) > 1.0f
        return if (magnitudeOk) {
            Offset(normX, normY)
        } else {
            Offset.Zero
        }
    }

    fun lowPass(current: Offset, target: Offset, alpha: Float = 0.16f): Offset = Offset(
        x = current.x + (target.x - current.x) * alpha,
        y = current.y + (target.y - current.y) * alpha
    )

    /**
     * Complementary gyroscope + gravity integration for crisp, zero-lag depth parallax
     * without long-term angular drift.
     */
    fun integrateGyroscopeDelta(
        currentTilt: Offset,
        gyroXRadPerSec: Float,
        gyroYRadPerSec: Float,
        dtSeconds: Float,
        gravityReference: Offset? = null,
        sensitivity: Float = 0.72f,
        gravityFusionAlpha: Float = 0.045f
    ): Offset {
        val clampedDt = dtSeconds.coerceIn(0f, 0.05f)
        val wx = if (abs(gyroXRadPerSec) < GYRO_NOISE_DEADZONE_RAD_S) 0f else gyroXRadPerSec
        val wy = if (abs(gyroYRadPerSec) < GYRO_NOISE_DEADZONE_RAD_S) 0f else gyroYRadPerSec

        val deltaX = wy * clampedDt * sensitivity
        val deltaY = -wx * clampedDt * sensitivity
        var nextX = (currentTilt.x + deltaX).coerceIn(-1.0f, 1.0f)
        var nextY = (currentTilt.y + deltaY).coerceIn(-1.0f, 1.0f)

        if (gravityReference != null) {
            val alpha = gravityFusionAlpha.coerceIn(0f, 1f)
            nextX += (gravityReference.x - nextX) * alpha
            nextY += (gravityReference.y - nextY) * alpha
        } else {
            val decay = exp((-clampedDt * 1.4f).toDouble()).toFloat()
            nextX *= decay
            nextY *= decay
        }

        return Offset(
            x = nextX.coerceIn(-1.0f, 1.0f),
            y = nextY.coerceIn(-1.0f, 1.0f)
        )
    }

    /**
     * Computes physical pixel refraction parallax displacement for a tilted glass plane
     * scaled by optical refractive index (IOR) and configured parallax depth.
     */
    fun computeParallaxOffsetPx(
        tilt: Offset,
        parallaxDepth: Float,
        ior: Float,
        maxShiftPx: Float = 24f
    ): Offset {
        val safeTiltX = tilt.x.coerceIn(-1f, 1f)
        val safeTiltY = tilt.y.coerceIn(-1f, 1f)
        val depthScale = parallaxDepth.coerceIn(0f, 2.5f)
        if (depthScale <= 0f) return Offset.Zero
        val bendGain = ((ior.coerceIn(1.0f, 2.4f) - 1.0f) / 0.46f).coerceIn(0f, 2.6f)
        val opticalScale = maxShiftPx * depthScale * (0.65f + 0.35f * bendGain)
        return Offset(
            x = -safeTiltX * opticalScale,
            y = safeTiltY * opticalScale
        )
    }
}

/**
 * Observes real device gyroscope (`TYPE_GYROSCOPE`) fused with gravity/accelerometer orientation
 * (zero runtime permissions required) and exposes a Compose [State] so `Canvas` DrawScopes can
 * sample physical tilt at 144Hz without triggering Composable recomposition.
 */
@Composable
fun rememberEnvironmentTiltState(enabled: Boolean = true): State<Offset> {
    val context = LocalContext.current
    val tiltState = remember { mutableStateOf(Offset.Zero) }

    DisposableEffect(context, enabled) {
        if (!enabled || RenderPerfProfile.isEmulator) {
            tiltState.value = Offset.Zero
            return@DisposableEffect onDispose {}
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val gyroSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val gravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        if (sensorManager == null || (gyroSensor == null && gravitySensor == null)) {
            return@DisposableEffect onDispose {}
        }

        var latestGravityRef: Offset? = null
        var lastGyroTimestampNanos = 0L

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size < 3) return
                when (event.sensor.type) {
                    Sensor.TYPE_GYROSCOPE -> {
                        val prevNs = lastGyroTimestampNanos
                        lastGyroTimestampNanos = event.timestamp
                        if (prevNs == 0L) return
                        val dt = (event.timestamp - prevNs) * 1e-9f
                        val current = tiltState.value
                        val next = EnvironmentTiltMath.integrateGyroscopeDelta(
                            currentTilt = current,
                            gyroXRadPerSec = event.values[0],
                            gyroYRadPerSec = event.values[1],
                            dtSeconds = dt,
                            gravityReference = latestGravityRef
                        )
                        val deadzone = if (RenderPerfProfile.isEmulator) 0.0045f else 0.0012f
                        if (abs(next.x - current.x) > deadzone ||
                            abs(next.y - current.y) > deadzone
                        ) {
                            tiltState.value = next
                        }
                    }
                    Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                        val raw = EnvironmentTiltMath.normalizeGravity(
                            gx = event.values[0],
                            gy = event.values[1],
                            gz = event.values[2]
                        )
                        val prevRef = latestGravityRef
                        val smoothedRef = if (prevRef == null) {
                            raw
                        } else {
                            EnvironmentTiltMath.lowPass(prevRef, raw, alpha = 0.18f)
                        }
                        latestGravityRef = smoothedRef

                        // Fallback directly to gravity/accelerometer when hardware gyroscope is absent
                        if (gyroSensor == null) {
                            val current = tiltState.value
                            val fallbackDeadzone = if (RenderPerfProfile.isEmulator) 0.006f else 0.002f
                            if (abs(smoothedRef.x - current.x) > fallbackDeadzone ||
                                abs(smoothedRef.y - current.y) > fallbackDeadzone
                            ) {
                                tiltState.value = smoothedRef
                            }
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        val samplingDelay = if (RenderPerfProfile.isEmulator) {
            SensorManager.SENSOR_DELAY_UI
        } else {
            SensorManager.SENSOR_DELAY_GAME
        }
        gyroSensor?.let {
            sensorManager.registerListener(listener, it, samplingDelay)
        }
        gravitySensor?.let {
            sensorManager.registerListener(listener, it, samplingDelay)
        }
        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    return tiltState
}

@Composable
fun rememberEnvironmentTilt(enabled: Boolean = true): Offset =
    rememberEnvironmentTiltState(enabled = enabled).value
