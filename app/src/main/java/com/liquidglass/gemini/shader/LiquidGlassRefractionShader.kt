package com.liquidglass.gemini.shader

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import com.example.R
import com.liquidglass.gemini.model.OverlayGeometryConfig
import com.liquidglass.gemini.system.RenderPerfProfile
import kotlinx.coroutines.delay

/**
 * Exact AGSL uniform names declared in `res/raw/liquid_glass_refraction.agsl`.
 */
object LiquidGlassRefractionUniforms {
    const val CONTENT = "content"
    const val RESOLUTION = "resolution"
    const val LENS_CENTER = "lensCenter"
    const val LENS_HALF_SIZE = "lensHalfSize"
    const val CORNER_RADIUS = "cornerRadius"

    const val REFRACTION_INDEX = "refractionIndex"
    const val REFRACTION_INDICES_RGB = "refractionIndicesRgb"
    const val DISPERSION_INTENSITY = "dispersionIntensity"
    const val REFRACTION_INTENSITY = "refractionIntensity"
    const val EDGE_REFRACTION_THICKNESS = "edgeRefractionThickness"

    const val WAVE_FREQUENCY = "waveFrequency"
    const val WAVE_SPEED = "waveSpeed"
    const val WAVE_AMPLITUDE = "waveAmplitude"
    const val WAVE_VISIBILITY = "waveVisibility"
    const val TIME = "time"
    const val VOICE_ENERGY = "voiceEnergy"

    const val FROST_BLUR_INTENSITY = "frostBlurIntensity"
    const val GAUSSIAN_SCATTER = "gaussianScatter"
    const val SPECULAR_INTENSITY = "specularIntensity"
    const val ENV_TILT = "envTilt"
    const val PARALLAX_DEPTH = "parallaxDepth"
    const val RIPPLE_0 = "ripple0"
    const val RIPPLE_1 = "ripple1"
    const val LENS_TINT = "lensTint"
    const val LENS_OPACITY = "lensOpacity"

    const val MIN_IOR = 1.00f
    const val MAX_IOR = 2.40f
    const val MAX_CHANNEL_IOR = 2.65f
    const val MIN_DISPERSION = 0.00f
    const val MAX_DISPERSION = 3.00f
    const val MIN_REFRACTION_INTENSITY = 0.00f
    const val MAX_REFRACTION_INTENSITY = 2.50f
    const val MIN_THICKNESS_PX = 4.0f
    const val MAX_THICKNESS_PX = 96.0f
    const val MIN_WAVE_FREQUENCY = 0.00f
    const val MAX_WAVE_FREQUENCY = 0.25f
    const val MIN_WAVE_SPEED = 0.00f
    const val MAX_WAVE_SPEED = 8.00f
    const val MIN_WAVE_AMPLITUDE = 0.00f
    const val MAX_WAVE_AMPLITUDE = 0.25f

    val ALL_UNIFORMS: List<String> = listOf(
        CONTENT,
        RESOLUTION,
        LENS_CENTER,
        LENS_HALF_SIZE,
        CORNER_RADIUS,
        REFRACTION_INDEX,
        REFRACTION_INDICES_RGB,
        DISPERSION_INTENSITY,
        REFRACTION_INTENSITY,
        EDGE_REFRACTION_THICKNESS,
        WAVE_FREQUENCY,
        WAVE_SPEED,
        WAVE_AMPLITUDE,
        WAVE_VISIBILITY,
        TIME,
        VOICE_ENERGY,
        FROST_BLUR_INTENSITY,
        GAUSSIAN_SCATTER,
        SPECULAR_INTENSITY,
        ENV_TILT,
        PARALLAX_DEPTH,
        RIPPLE_0,
        RIPPLE_1,
        LENS_TINT,
        LENS_OPACITY
    )
}

/**
 * Configurable optical refraction indices and liquid wave frequency parameters
 * for `res/raw/liquid_glass_refraction.agsl`.
 */
data class LiquidGlassRefractionConfig(
    val refractionIndex: Float = 1.48f,
    val iorRed: Float = 1.45f,
    val iorGreen: Float = 1.48f,
    val iorBlue: Float = 1.53f,
    val dispersionIntensity: Float = 1.00f,
    val refractionIntensity: Float = 1.15f,
    val edgeRefractionThicknessPx: Float = 32f,
    val waveFrequency: Float = 0.042f,
    val waveSpeed: Float = 1.65f,
    val waveAmplitude: Float = 0.032f,
    val waveVisibility: Float = 1.00f,
    val voiceEnergy: Float = 0.00f,
    val frostBlurIntensity: Float = 0.22f,
    val gaussianScatter: Float = 4.0f,
    val specularIntensity: Float = 1.05f,
    val parallaxDepth: Float = 1.00f,
    val lensTint: Color = Color(0xFFD8ECFF),
    val lensOpacity: Float = 1.00f
) {
    fun clamped(): LiquidGlassRefractionConfig = copy(
        refractionIndex = refractionIndex.coerceIn(
            LiquidGlassRefractionUniforms.MIN_IOR,
            LiquidGlassRefractionUniforms.MAX_IOR
        ),
        iorRed = iorRed.coerceIn(
            LiquidGlassRefractionUniforms.MIN_IOR,
            LiquidGlassRefractionUniforms.MAX_CHANNEL_IOR
        ),
        iorGreen = iorGreen.coerceIn(
            LiquidGlassRefractionUniforms.MIN_IOR,
            LiquidGlassRefractionUniforms.MAX_CHANNEL_IOR
        ),
        iorBlue = iorBlue.coerceIn(
            LiquidGlassRefractionUniforms.MIN_IOR,
            LiquidGlassRefractionUniforms.MAX_CHANNEL_IOR
        ),
        dispersionIntensity = dispersionIntensity.coerceIn(
            LiquidGlassRefractionUniforms.MIN_DISPERSION,
            LiquidGlassRefractionUniforms.MAX_DISPERSION
        ),
        refractionIntensity = refractionIntensity.coerceIn(
            LiquidGlassRefractionUniforms.MIN_REFRACTION_INTENSITY,
            LiquidGlassRefractionUniforms.MAX_REFRACTION_INTENSITY
        ),
        edgeRefractionThicknessPx = edgeRefractionThicknessPx.coerceIn(
            LiquidGlassRefractionUniforms.MIN_THICKNESS_PX,
            LiquidGlassRefractionUniforms.MAX_THICKNESS_PX
        ),
        waveFrequency = waveFrequency.coerceIn(
            LiquidGlassRefractionUniforms.MIN_WAVE_FREQUENCY,
            LiquidGlassRefractionUniforms.MAX_WAVE_FREQUENCY
        ),
        waveSpeed = waveSpeed.coerceIn(
            LiquidGlassRefractionUniforms.MIN_WAVE_SPEED,
            LiquidGlassRefractionUniforms.MAX_WAVE_SPEED
        ),
        waveAmplitude = waveAmplitude.coerceIn(
            LiquidGlassRefractionUniforms.MIN_WAVE_AMPLITUDE,
            LiquidGlassRefractionUniforms.MAX_WAVE_AMPLITUDE
        ),
        waveVisibility = waveVisibility.coerceIn(0f, 1f),
        voiceEnergy = voiceEnergy.coerceIn(0f, 1f),
        frostBlurIntensity = frostBlurIntensity.coerceIn(0f, 1f),
        gaussianScatter = gaussianScatter.coerceIn(0f, 16f),
        specularIntensity = specularIntensity.coerceIn(0f, 2f),
        parallaxDepth = parallaxDepth.coerceIn(0f, 2f),
        lensOpacity = lensOpacity.coerceIn(0f, 1f)
    )

    companion object {
        /**
         * Derives physically consistent per-channel (R/G/B) indices of refraction from a base
         * Fraunhofer d-line refractive index [refractionIndex] and [dispersionIntensity] using
         * Cauchy's equation at 656 nm, 532 nm, and 450 nm.
         */
        fun fromCauchy(
            refractionIndex: Float = 1.48f,
            dispersionIntensity: Float = 1.0f,
            refractionIntensity: Float = 1.15f,
            edgeRefractionThicknessPx: Float = 32f,
            waveFrequency: Float = 0.042f,
            waveSpeed: Float = 1.65f,
            waveAmplitude: Float = 0.032f,
            waveVisibility: Float = 1.0f,
            voiceEnergy: Float = 0.0f,
            frostBlurIntensity: Float = 0.22f,
            gaussianScatter: Float = 4.0f,
            specularIntensity: Float = 1.05f,
            parallaxDepth: Float = 1.0f,
            lensTint: Color = Color(0xFFD8ECFF),
            lensOpacity: Float = 1.0f
        ): LiquidGlassRefractionConfig {
            val baseN = refractionIndex.coerceIn(
                LiquidGlassRefractionUniforms.MIN_IOR,
                LiquidGlassRefractionUniforms.MAX_IOR
            )
            val disp = dispersionIntensity.coerceIn(
                LiquidGlassRefractionUniforms.MIN_DISPERSION,
                LiquidGlassRefractionUniforms.MAX_DISPERSION
            )
            val nR = CauchyDispersionOptics.evaluateCauchyIor(baseN, disp, 0.656f)
            val nG = CauchyDispersionOptics.evaluateCauchyIor(baseN, disp, 0.532f)
            val nB = CauchyDispersionOptics.evaluateCauchyIor(baseN, disp, 0.450f)
            return LiquidGlassRefractionConfig(
                refractionIndex = baseN,
                iorRed = nR,
                iorGreen = nG,
                iorBlue = nB,
                dispersionIntensity = disp,
                refractionIntensity = refractionIntensity,
                edgeRefractionThicknessPx = edgeRefractionThicknessPx,
                waveFrequency = waveFrequency,
                waveSpeed = waveSpeed,
                waveAmplitude = waveAmplitude,
                waveVisibility = waveVisibility,
                voiceEnergy = voiceEnergy,
                frostBlurIntensity = frostBlurIntensity,
                gaussianScatter = gaussianScatter,
                specularIntensity = specularIntensity,
                parallaxDepth = parallaxDepth,
                lensTint = lensTint,
                lensOpacity = lensOpacity
            ).clamped()
        }

        val StandardGlass = fromCauchy(refractionIndex = 1.48f, dispersionIntensity = 1.0f)
        val CrystalPrism = fromCauchy(
            refractionIndex = 1.62f,
            dispersionIntensity = 1.85f,
            edgeRefractionThicknessPx = 42f,
            specularIntensity = 1.30f
        )
        val RippleWater = fromCauchy(
            refractionIndex = 1.333f,
            dispersionIntensity = 0.75f,
            waveFrequency = 0.068f,
            waveSpeed = 2.4f,
            waveAmplitude = 0.055f,
            frostBlurIntensity = 0.10f
        )
        val TypedQuiet = fromCauchy(
            refractionIndex = 1.48f,
            dispersionIntensity = 0.60f,
            waveVisibility = 0.0f,
            waveAmplitude = 0.0f,
            voiceEnergy = 0.0f
        )
    }
}

/**
 * Loader and Android 13+ [RenderEffect] controller for `res/raw/liquid_glass_refraction.agsl`.
 */
object LiquidGlassRefractionShader {

    @Volatile
    private var cachedSource: String? = null

    fun loadSource(context: Context): String {
        cachedSource?.let { return it }
        return synchronized(this) {
            cachedSource ?: context.resources
                .openRawResource(R.raw.liquid_glass_refraction)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
                .also { cachedSource = it }
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    class Controller(
        context: Context,
        fallbackSource: String? = LiveUiRefractionShader.LIVE_UI_REFRACTION_LIGHTWEIGHT_AGSL
    ) {
        val runtimeShader: RuntimeShader? =
            runCatching { RuntimeShader(loadSource(context)) }.getOrNull()
                ?: fallbackSource?.let { runCatching { RuntimeShader(it) }.getOrNull() }

        val usesRawAgslFile: Boolean =
            runCatching { loadSource(context).isNotBlank() }.getOrDefault(false) && runtimeShader != null

        fun buildRenderEffect(
            containerWidthPx: Float,
            containerHeightPx: Float,
            lensBounds: LiveLensBoundsPx,
            config: LiquidGlassRefractionConfig,
            envTilt: Offset = Offset.Zero,
            timeSeconds: Float = 0f,
            ripple0: ActiveRippleUniform = ActiveRippleUniform.INACTIVE,
            ripple1: ActiveRippleUniform = ActiveRippleUniform.INACTIVE
        ): androidx.compose.ui.graphics.RenderEffect? {
            val shader = runtimeShader ?: return null
            if (containerWidthPx < 2f || containerHeightPx < 2f) return null
            val safe = config.clamped()

            return runCatching {
                shader.setFloatUniform(LiquidGlassRefractionUniforms.RESOLUTION, containerWidthPx, containerHeightPx)
                shader.setFloatUniform(LiquidGlassRefractionUniforms.LENS_CENTER, lensBounds.centerX, lensBounds.centerY)
                shader.setFloatUniform(LiquidGlassRefractionUniforms.LENS_HALF_SIZE, lensBounds.halfWidth, lensBounds.halfHeight)
                shader.setFloatUniform(LiquidGlassRefractionUniforms.CORNER_RADIUS, lensBounds.cornerRadius.coerceAtLeast(0f))

                shader.setFloatUniform(LiquidGlassRefractionUniforms.REFRACTION_INDEX, safe.refractionIndex)
                shader.setFloatUniform(
                    LiquidGlassRefractionUniforms.REFRACTION_INDICES_RGB,
                    safe.iorRed,
                    safe.iorGreen,
                    safe.iorBlue
                )
                shader.setFloatUniform(LiquidGlassRefractionUniforms.DISPERSION_INTENSITY, safe.dispersionIntensity)
                shader.setFloatUniform(LiquidGlassRefractionUniforms.REFRACTION_INTENSITY, safe.refractionIntensity)
                shader.setFloatUniform(LiquidGlassRefractionUniforms.EDGE_REFRACTION_THICKNESS, safe.edgeRefractionThicknessPx)

                shader.setFloatUniform(LiquidGlassRefractionUniforms.WAVE_FREQUENCY, safe.waveFrequency)
                shader.setFloatUniform(LiquidGlassRefractionUniforms.WAVE_SPEED, safe.waveSpeed)
                shader.setFloatUniform(LiquidGlassRefractionUniforms.WAVE_AMPLITUDE, safe.waveAmplitude)
                shader.setFloatUniform(LiquidGlassRefractionUniforms.WAVE_VISIBILITY, safe.waveVisibility)
                shader.setFloatUniform(LiquidGlassRefractionUniforms.TIME, timeSeconds)
                shader.setFloatUniform(LiquidGlassRefractionUniforms.VOICE_ENERGY, safe.voiceEnergy)

                shader.setFloatUniform(LiquidGlassRefractionUniforms.FROST_BLUR_INTENSITY, safe.frostBlurIntensity)
                shader.setFloatUniform(LiquidGlassRefractionUniforms.GAUSSIAN_SCATTER, safe.gaussianScatter)
                shader.setFloatUniform(LiquidGlassRefractionUniforms.SPECULAR_INTENSITY, safe.specularIntensity)
                shader.setFloatUniform(
                    LiquidGlassRefractionUniforms.ENV_TILT,
                    envTilt.x.coerceIn(-1f, 1f),
                    envTilt.y.coerceIn(-1f, 1f)
                )
                shader.setFloatUniform(LiquidGlassRefractionUniforms.PARALLAX_DEPTH, safe.parallaxDepth)
                shader.setFloatUniform(LiquidGlassRefractionUniforms.RIPPLE_0, ripple0.x, ripple0.y, ripple0.progress, ripple0.strength)
                shader.setFloatUniform(LiquidGlassRefractionUniforms.RIPPLE_1, ripple1.x, ripple1.y, ripple1.progress, ripple1.strength)
                shader.setFloatUniform(
                    LiquidGlassRefractionUniforms.LENS_TINT,
                    safe.lensTint.red,
                    safe.lensTint.green,
                    safe.lensTint.blue
                )
                shader.setFloatUniform(LiquidGlassRefractionUniforms.LENS_OPACITY, safe.lensOpacity)

                RenderEffect.createRuntimeShaderEffect(shader, LiquidGlassRefractionUniforms.CONTENT)
                    .asComposeRenderEffect()
            }.getOrNull()
        }
    }
}

/**
 * Bridges persisted [OverlayGeometryConfig] into a [LiquidGlassRefractionConfig] with physically
 * derived RGB Cauchy indices of refraction and configurable wave frequency parameters.
 */
fun OverlayGeometryConfig.toRefractionConfig(
    waveVisibility: Float = 1.0f,
    voiceEnergy: Float = 0.0f,
    edgeRefractionThicknessPx: Float = 32f,
    lensTint: Color = Color(0xFFD8ECFF),
    lensOpacity: Float = 1.0f
): LiquidGlassRefractionConfig = LiquidGlassRefractionConfig.fromCauchy(
    refractionIndex = refractionIndex,
    dispersionIntensity = dispersionIntensity,
    refractionIntensity = refractionIntensity,
    edgeRefractionThicknessPx = edgeRefractionThicknessPx,
    waveFrequency = waveFrequency,
    waveSpeed = waveSpeed,
    waveAmplitude = waveAmplitude,
    waveVisibility = waveVisibility,
    voiceEnergy = (voiceEnergy * audioRefractionMultiplier).coerceIn(0f, 1f),
    frostBlurIntensity = frostBlurIntensity,
    gaussianScatter = gaussianScatter,
    specularIntensity = specularIntensity,
    parallaxDepth = parallaxDepth,
    lensTint = lensTint,
    lensOpacity = lensOpacity
)

/**
 * Compose [Modifier] applying `res/raw/liquid_glass_refraction.agsl` over a live UI subtree
 * via Android 13+ [RenderEffect.createRuntimeShaderEffect].
 */
fun Modifier.liquidGlassRefractionEffect(
    enabled: Boolean = true,
    lensBoundsProvider: () -> LiveLensBoundsPx,
    configProvider: () -> LiquidGlassRefractionConfig,
    envTiltProvider: () -> Offset = { Offset.Zero },
    rippleController: TouchRippleController? = null,
    animateWaves: Boolean = true
): Modifier = composed {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return@composed this
    }

    val context = LocalContext.current
    val controller = remember(context) {
        runCatching { LiquidGlassRefractionShader.Controller(context) }.getOrNull()
    } ?: return@composed this

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var shaderTime by remember { mutableFloatStateOf(0f) }
    var rippleTickNanos by remember { mutableLongStateOf(0L) }

    LaunchedEffect(enabled, animateWaves) {
        if (!enabled || !animateWaves) return@LaunchedEffect
        var startNanos = 0L
        var lastAdvanceNanos = 0L
        while (true) {
            val delayMs = RenderPerfProfile.frameDelayMillis(isActivelyAnimating = true)
            if (delayMs > 0L) delay(delayMs)
            withFrameNanos { frameNanos ->
                if (startNanos == 0L) startNanos = frameNanos
                if (RenderPerfProfile.shouldAdvanceFrame(lastAdvanceNanos, frameNanos, isActivelyAnimating = true)) {
                    lastAdvanceNanos = frameNanos
                    shaderTime = (frameNanos - startNanos) / 1_000_000_000f
                }
            }
        }
    }

    LaunchedEffect(enabled, rippleController, rippleController?.rippleEpoch) {
        val rc = rippleController ?: return@LaunchedEffect
        var now = System.nanoTime()
        if (!rc.hasActiveRipples(now)) return@LaunchedEffect
        rippleTickNanos = now
        while (rc.hasActiveRipples(now)) {
            val delayMs = RenderPerfProfile.frameDelayMillis(isActivelyAnimating = true)
            if (delayMs > 0L) delay(delayMs)
            withFrameNanos {
                now = System.nanoTime()
                rippleTickNanos = now
            }
        }
    }

    this
        .onSizeChanged { containerSize = it }
        .graphicsLayer {
            val w = if (size.width > 1f) size.width else containerSize.width.toFloat()
            val h = if (size.height > 1f) size.height else containerSize.height.toFloat()
            val bounds = lensBoundsProvider()
            val config = configProvider()
            val tilt = envTiltProvider()
            val nowNanos = rippleTickNanos.let { if (it != 0L) it else System.nanoTime() }
            val (r0, r1) = rippleController?.sampleSlots(nowNanos)
                ?: (ActiveRippleUniform.INACTIVE to ActiveRippleUniform.INACTIVE)

            val hasActiveLens = bounds.isValid && config.lensOpacity > 0.005f
            val hasActiveRipple = r0.strength > 0.001f || r1.strength > 0.001f

            renderEffect = if (hasActiveLens || hasActiveRipple) {
                controller.buildRenderEffect(
                    containerWidthPx = w,
                    containerHeightPx = h,
                    lensBounds = bounds,
                    config = config,
                    envTilt = tilt,
                    timeSeconds = shaderTime,
                    ripple0 = r0,
                    ripple1 = r1
                )
            } else {
                null
            }
        }
}
