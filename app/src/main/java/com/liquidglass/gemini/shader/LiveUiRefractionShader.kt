package com.liquidglass.gemini.shader

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.IntSize
import com.liquidglass.gemini.system.RenderPerfProfile
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Lens shape preset for the interactive Android 13+ AGSL Live-UI Optical Refraction Lens.
 */
enum class LiveLensShape(
    val widthDp: Float,
    val heightDp: Float,
    val cornerRadiusDp: Float
) {
    DROPLET(widthDp = 168f, heightDp = 128f, cornerRadiusDp = 64f),
    PILL(widthDp = 264f, heightDp = 104f, cornerRadiusDp = 52f),
    WIDE_CARD(widthDp = 316f, heightDp = 176f, cornerRadiusDp = 40f)
}

/**
 * Pixel-space geometry of a liquid-glass refractive lens region inside a live Compose container.
 */
data class LiveLensBoundsPx(
    val centerX: Float,
    val centerY: Float,
    val halfWidth: Float,
    val halfHeight: Float,
    val cornerRadius: Float
) {
    val isValid: Boolean
        get() = halfWidth > 2f && halfHeight > 2f

    companion object {
        val Empty = LiveLensBoundsPx(0f, 0f, 0f, 0f, 0f)
    }
}

/**
 * Optical parameters controlling the Android 13+ AGSL [RenderEffect] refraction shader
 * over live underlying Jetpack Compose UI content.
 */
data class LiveUiRefractionParams(
    val refractionIndex: Float = 1.48f,
    val dispersionIntensity: Float = 1.25f,
    val frostBlurIntensity: Float = 0.24f,
    val gaussianScatter: Float = 4.5f,
    val specularIntensity: Float = 1.15f,
    val refractionIntensity: Float = 1.20f,
    val parallaxDepth: Float = 1.00f,
    val morphEnergy: Float = 0f,
    val voiceEnergy: Float = 0f,
    val lensOpacity: Float = 1.0f,
    val ambientTint: Color = Color(0xFF8AB4F8)
)

/**
 * Pure-Kotlin optical math and geometry utilities mirroring [LiveUiRefractionShader.LIVE_UI_REFRACTION_AGSL].
 * Kept Android-free so JVM unit tests can deterministically validate SDF geometry, lens clamping,
 * Snell's Law refraction displacement, Cauchy dispersion spread, and gyro parallax shifts.
 */
object LiveUiRefractionMath {

    const val MIN_IOR = 1.00f
    const val MAX_IOR = 2.20f
    const val MIN_DISPERSION = 0.00f
    const val MAX_DISPERSION = 3.00f
    const val MIN_REFRACTION_INTENSITY = 0.00f
    const val MAX_REFRACTION_INTENSITY = 2.50f
    const val MIN_PARALLAX_DEPTH = 0.00f
    const val MAX_PARALLAX_DEPTH = 2.00f

    /**
     * Exact Kotlin mirror of the AGSL rounded-box signed distance field (`sdRoundBox`).
     * Negative values are inside the lens, 0 lies on the glass perimeter, positive values are outside.
     */
    fun sdRoundBox(
        px: Float,
        py: Float,
        halfWidth: Float,
        halfHeight: Float,
        cornerRadius: Float
    ): Float {
        val clampedR = cornerRadius.coerceIn(0f, min(halfWidth, halfHeight).coerceAtLeast(0f))
        val qx = abs(px) - halfWidth + clampedR
        val qy = abs(py) - halfHeight + clampedR
        val outX = max(qx, 0f)
        val outY = max(qy, 0f)
        val outsideDist = sqrt(outX * outX + outY * outY)
        val insideDist = min(max(qx, qy), 0f)
        return outsideDist + insideDist - clampedR
    }

    /**
     * Clamps a draggable lens center so the entire glass body stays inside the host container
     * with a clean margin.
     */
    fun clampLensCenter(
        desiredX: Float,
        desiredY: Float,
        halfWidth: Float,
        halfHeight: Float,
        containerWidth: Float,
        containerHeight: Float,
        marginPx: Float = 12f
    ): Pair<Float, Float> {
        val safeW = containerWidth.coerceAtLeast(1f)
        val safeH = containerHeight.coerceAtLeast(1f)
        val minX = (halfWidth + marginPx).coerceAtMost(safeW * 0.5f)
        val maxX = (safeW - halfWidth - marginPx).coerceAtLeast(safeW * 0.5f)
        val minY = (halfHeight + marginPx).coerceAtMost(safeH * 0.5f)
        val maxY = (safeH - halfHeight - marginPx).coerceAtLeast(safeH * 0.5f)
        return desiredX.coerceIn(minX, maxX) to desiredY.coerceIn(minY, maxY)
    }

    /**
     * Computes deterministic optical refraction displacement magnitude (in px) along the surface normal
     * at a given normalized dome radial fraction [edgeProximity] (0 = flat center, 1 = curved rim).
     */
    fun computeSnellLensOffsetPx(
        edgeProximity: Float,
        refractionIndex: Float,
        refractionIntensity: Float,
        thicknessPx: Float = 32f
    ): Float {
        val edge = edgeProximity.coerceIn(0f, 1f)
        val clampedIor = refractionIndex.coerceIn(MIN_IOR, MAX_IOR)
        val clampedMult = refractionIntensity.coerceIn(MIN_REFRACTION_INTENSITY, MAX_REFRACTION_INTENSITY)
        val normalXY = (0.12f + 0.84f * edge * edge).coerceIn(0f, 0.96f)
        return CauchyDispersionOptics.snellDisplacementMagnitude(
            normalXYLen = normalXY,
            ior = clampedIor,
            thicknessPx = thicknessPx
        ) * clampedMult
    }

    /**
     * Computes the wavelength-separated lateral displacement delta between red (656 nm) and
     * blue (450 nm) channels under Cauchy dispersion at the glass bevel.
     */
    fun computeChromaticSplitPx(
        edgeProximity: Float,
        refractionIndex: Float,
        dispersionIntensity: Float,
        refractionIntensity: Float,
        thicknessPx: Float = 32f
    ): Float {
        val edge = edgeProximity.coerceIn(0f, 1f)
        val nR = CauchyDispersionOptics.evaluateCauchyIor(refractionIndex, dispersionIntensity, 0.656f)
        val nB = CauchyDispersionOptics.evaluateCauchyIor(refractionIndex, dispersionIntensity, 0.450f)
        val offR = computeSnellLensOffsetPx(edge, nR, refractionIntensity, thicknessPx)
        val offB = computeSnellLensOffsetPx(edge, nB, refractionIntensity, thicknessPx)
        return abs(offB - offR)
    }

    /**
     * Computes gyroscope-driven parallax sample shift (in px) for the refracted UI layer beneath the glass.
     */
    fun computeParallaxShiftPx(
        tiltX: Float,
        tiltY: Float,
        parallaxDepth: Float,
        refractionIntensity: Float,
        maxShiftPx: Float = 26f
    ): Pair<Float, Float> {
        val depth = parallaxDepth.coerceIn(MIN_PARALLAX_DEPTH, MAX_PARALLAX_DEPTH)
        val mult = refractionIntensity.coerceIn(MIN_REFRACTION_INTENSITY, MAX_REFRACTION_INTENSITY)
        val scale = maxShiftPx * depth * (0.45f + 0.55f * mult)
        return (tiltX.coerceIn(-1f, 1f) * scale) to (tiltY.coerceIn(-1f, 1f) * scale)
    }
}

/**
 * Android 13+ (API 33+) AGSL [RuntimeShader] + [RenderEffect] engine that applies real-time
 * optical refraction, Cauchy chromatic spectral dispersion, 3D meniscus liquid-glass distortion,
 * frosted Gaussian scatter, gyroscope depth parallax, interactive touch ripples, and Schlick
 * Fresnel rim lighting directly over **live underlying Jetpack Compose UI content**.
 *
 * Uses `RenderEffect.createRuntimeShaderEffect(runtimeShader, "content")` so any scrolling
 * Compose cards, text, icons, buttons, or animated backdrops underneath are distorted at
 * native GPU frame rates with zero bitmap copies.
 */
object LiveUiRefractionShader {

    const val CONTENT_UNIFORM: String = "content"

    const val LIVE_UI_REFRACTION_AGSL: String = """
        uniform shader content;
        uniform float2 resolution;
        uniform float2 lensCenter;
        uniform float2 lensHalfSize;
        uniform float cornerRadius;
        uniform float refractionIndex;
        uniform float dispersionIntensity;
        uniform float frostBlurIntensity;
        uniform float gaussianScatter;
        uniform float specularIntensity;
        uniform float refractionIntensity;
        uniform float parallaxDepth;
        uniform float2 envTilt;
        uniform float time;
        uniform float morphEnergy;
        uniform float voiceEnergy;
        uniform float4 ripple0;
        uniform float4 ripple1;
        uniform float3 lensTint;
        uniform float lensOpacity;

        float sdRoundBox(float2 p, float2 b, float r) {
            float cr = clamp(r, 0.0, min(b.x, b.y));
            float2 q = abs(p) - b + float2(cr);
            return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - cr;
        }

        float2 gradRoundBox(float2 p, float2 b, float r) {
            float e = 1.5;
            float dx = sdRoundBox(p + float2(e, 0.0), b, r) - sdRoundBox(p - float2(e, 0.0), b, r);
            float dy = sdRoundBox(p + float2(0.0, e), b, r) - sdRoundBox(p - float2(0.0, e), b, r);
            float2 g = float2(dx, dy);
            float len = length(g);
            return len > 0.0001 ? g / len : float2(0.0, -1.0);
        }

        float2 evalRippleDisplacement(float2 coord, float4 rip, float strength) {
            if (rip.z <= 0.001 || rip.w <= 0.001) {
                return float2(0.0);
            }
            float2 d = coord - rip.xy;
            float dist = length(d);
            float progress = rip.z;
            float amp = rip.w;
            float waveRadius = progress * 360.0;
            float ringDist = dist - waveRadius;
            float envelope = exp(-(ringDist * ringDist) / 1500.0) * amp;
            float wave = sin(ringDist * 0.145 - progress * 11.0) * envelope;
            float2 dir = dist > 0.5 ? (d / dist) : float2(0.0, 1.0);
            return dir * wave * 18.0 * strength;
        }

        half4 sampleClamped(float2 coord) {
            float2 safeMax = max(resolution - float2(1.0), float2(1.0));
            float2 clamped = clamp(coord, float2(0.5), safeMax);
            return content.eval(clamped);
        }

        // Smooth golden-angle circular Gaussian micro-scatter for frosted glass depth
        half3 sampleFrosted(float2 coord, float blurRadiusPx) {
            if (blurRadiusPx < 0.35) {
                return sampleClamped(coord).rgb;
            }
            half3 acc = sampleClamped(coord).rgb * half(0.24);
            float r1 = blurRadiusPx * 0.55;
            float r2 = blurRadiusPx;
            acc += sampleClamped(coord + float2( r1,  0.0)).rgb * half(0.11);
            acc += sampleClamped(coord + float2(-r1,  0.0)).rgb * half(0.11);
            acc += sampleClamped(coord + float2( 0.0,  r1)).rgb * half(0.11);
            acc += sampleClamped(coord + float2( 0.0, -r1)).rgb * half(0.11);
            acc += sampleClamped(coord + float2( r2 * 0.707,  r2 * 0.707)).rgb * half(0.08);
            acc += sampleClamped(coord + float2(-r2 * 0.707,  r2 * 0.707)).rgb * half(0.08);
            acc += sampleClamped(coord + float2( r2 * 0.707, -r2 * 0.707)).rgb * half(0.08);
            acc += sampleClamped(coord + float2(-r2 * 0.707, -r2 * 0.707)).rgb * half(0.08);
            return acc;
        }

        float evalCauchyIor(float nD, float disp, float lambdaUm) {
            float invD2 = 2.89660;
            float iorScale = 0.65 + 0.35 * (max(nD - 1.0, 0.08) / 0.46);
            float B = 0.0165 * disp * iorScale;
            float invL2 = 1.0 / (lambdaUm * lambdaUm);
            return clamp(nD + B * (invL2 - invD2), 1.0, 2.65);
        }

        float2 snellShift(float3 normal, float ior, float thicknessPx) {
            float eta = 1.0 / max(ior, 1.0);
            float3 refracted = refract(float3(0.0, 0.0, -1.0), normal, eta);
            float denom = max(-refracted.z, 0.22);
            return (refracted.xy / denom) * thicknessPx;
        }

        float schlickFresnel(float ndv, float ior) {
            float r0 = (ior - 1.0) / (ior + 1.0);
            float f0 = r0 * r0;
            float c = clamp(1.0 - ndv, 0.0, 1.0);
            float c5 = c * c * c * c * c;
            return f0 + (1.0 - f0) * c5;
        }

        half4 main(float2 fragCoord) {
            float safeRefractionMult = clamp(refractionIntensity, 0.0, 2.5);
            float2 globalRipple =
                evalRippleDisplacement(fragCoord, ripple0, 0.55 + 0.45 * safeRefractionMult) +
                evalRippleDisplacement(fragCoord, ripple1, 0.55 + 0.45 * safeRefractionMult);

            // Fast path when no lens region is active: apply touch ripples only
            if (lensHalfSize.x < 2.0 || lensHalfSize.y < 2.0 || lensOpacity <= 0.005) {
                return sampleClamped(fragCoord + globalRipple);
            }

            float2 localP = fragCoord - lensCenter;
            float sdf = sdRoundBox(localP, lensHalfSize, cornerRadius);

            // Soft exterior ambient occlusion drop shadow + focused caustic light pool
            float outerReach = 34.0;
            if (sdf > outerReach) {
                return sampleClamped(fragCoord + globalRipple);
            }

            half4 baseOutside = sampleClamped(fragCoord + globalRipple);
            if (sdf > 0.0) {
                float shadowT = exp(-sdf * 0.115) * lensOpacity;
                float2 lightDir = normalize(float2(-0.35 + envTilt.x * 0.45, -0.78 + envTilt.y * 0.35));
                float2 gradOut = gradRoundBox(localP, lensHalfSize, cornerRadius);
                float causticAlign = clamp(dot(gradOut, -lightDir), 0.0, 1.0);
                float causticHalo = exp(-sdf * 0.16) * (0.20 + 0.55 * causticAlign) * specularIntensity * lensOpacity;

                half3 shaded = baseOutside.rgb * half(1.0 - shadowT * 0.34);
                shaded += half3(lensTint) * half(causticHalo * 0.14);
                shaded += half3(0.95, 0.98, 1.0) * half(causticHalo * 0.07);
                return half4(clamp(shaded, half3(0.0), half3(1.0)), baseOutside.a);
            }

            // Inside the liquid-glass lens SDF (sdf <= 0.0)
            float depthPx = -sdf;
            float minAxis = max(min(lensHalfSize.x, lensHalfSize.y), 12.0);
            float rimWidth = clamp(minAxis * 0.42, 16.0, 48.0);
            float edgeRatio = clamp(1.0 - depthPx / rimWidth, 0.0, 1.0);

            // Curved convex meniscus slope: gentle optical dome in center, steep prism bend at rim
            float meniscusSlope = pow(edgeRatio, 1.65);
            float2 outNormal2D = gradRoundBox(localP, lensHalfSize, cornerRadius);

            // Subtle living viscous fluid micro-undulation modulated by time, morph, and voice energy
            float wavePhase = time * 1.65;
            float fluidAmp = (0.018 + morphEnergy * 0.095 + voiceEnergy * 0.065) * (0.35 + 0.65 * edgeRatio);
            float2 fluidPerturb = float2(
                sin(localP.y * 0.042 + wavePhase) * cos(localP.x * 0.028 - wavePhase * 0.7),
                cos(localP.x * 0.042 - wavePhase * 0.9) * sin(localP.y * 0.028 + wavePhase * 0.6)
            ) * fluidAmp;

            // Gentle spherical magnification curvature across the central glass body
            float2 normLocal = localP / max(lensHalfSize, float2(1.0));
            float2 domeGrad = normLocal * 0.24;

            float2 tiltClamped = clamp(envTilt, float2(-1.0), float2(1.0));
            float2 normalXY = outNormal2D * (0.16 + 0.78 * meniscusSlope) + domeGrad + fluidPerturb;
            float nxyLen = length(normalXY);
            if (nxyLen > 0.94) {
                normalXY = (normalXY / nxyLen) * 0.94;
            }
            float normalZ = sqrt(max(1.0 - dot(normalXY, normalXY), 0.04));
            float3 surfNormal = normalize(float3(normalXY, normalZ));

            // Physical Snell refraction + gyroscope depth parallax + subtle center magnifying pull
            float thicknessPx = (24.0 + 22.0 * edgeRatio) * safeRefractionMult;
            float2 parallaxShift = tiltClamped * (24.0 * clamp(parallaxDepth, 0.0, 2.0)) * (0.45 + 0.55 * safeRefractionMult);
            float2 centerMagPull = -localP * (0.055 * (1.0 - edgeRatio * 0.65) * safeRefractionMult);

            float baseIor = clamp(refractionIndex, 1.0, 2.2);
            float disp = clamp(dispersionIntensity, 0.0, 3.0);
            float nRed = evalCauchyIor(baseIor, disp, 0.656);
            float nGreen = evalCauchyIor(baseIor, disp, 0.532);
            float nBlue = evalCauchyIor(baseIor, disp, 0.450);

            float2 shiftR = snellShift(surfNormal, nRed, thicknessPx) + centerMagPull + parallaxShift + globalRipple * 1.45;
            float2 shiftG = snellShift(surfNormal, nGreen, thicknessPx) + centerMagPull + parallaxShift + globalRipple * 1.45;
            float2 shiftB = snellShift(surfNormal, nBlue, thicknessPx) + centerMagPull + parallaxShift + globalRipple * 1.45;

            // Amplify visible prism rainbow fringe near the curved rim meniscus
            float2 spectralAxis = outNormal2D * (disp * (2.6 + 6.4 * meniscusSlope) * safeRefractionMult);
            float2 coordR = fragCoord + shiftR - spectralAxis * 0.52;
            float2 coordG = fragCoord + shiftG;
            float2 coordB = fragCoord + shiftB + spectralAxis * 0.58;

            float frostRadius = clamp(frostBlurIntensity, 0.0, 1.0) * clamp(gaussianScatter, 0.0, 18.0) * (0.45 + 0.55 * (1.0 - meniscusSlope * 0.35));

            half3 colR = sampleFrosted(coordR, frostRadius);
            half3 colG = sampleFrosted(coordG, frostRadius);
            half3 colB = sampleFrosted(coordB, frostRadius);

            half3 refractedRgb = half3(colR.r, colG.g, colB.b);

            // Subtle crystal clarity & contrast lift inside the glass slab
            float ndv = clamp(surfNormal.z, 0.02, 1.0);
            float fresnel = schlickFresnel(ndv, baseIor);

            // Dynamic top-left specular key highlight + opposing rim bounce driven by gyroscope tilt
            float3 keyLightDir = normalize(float3(-0.42 + tiltClamped.x * 0.52, -0.78 + tiltClamped.y * 0.42, 0.68));
            float3 rimLightDir = normalize(float3(0.46 - tiltClamped.x * 0.40, 0.72 - tiltClamped.y * 0.35, 0.52));
            float3 viewDir = float3(0.0, 0.0, 1.0);
            float3 halfVecKey = normalize(keyLightDir + viewDir);
            float3 halfVecRim = normalize(rimLightDir + viewDir);

            float specKey = pow(max(dot(surfNormal, halfVecKey), 0.0), 42.0);
            float specRim = pow(max(dot(surfNormal, halfVecRim), 0.0), 26.0);

            float rimBand = exp(-depthPx * 0.24);
            float crispBevel = exp(-abs(depthPx - 1.5) * 0.85);
            float innerMeniscus = exp(-abs(depthPx - 5.2) * 0.32) * 0.45;
            float specScale = clamp(specularIntensity, 0.0, 2.0);

            // Iridescent prismatic edge glint along curved glass bevel
            float prismAngle = atan(outNormal2D.y, outNormal2D.x) + tiltClamped.x * 1.4 - tiltClamped.y * 1.1;
            half3 prismGlint = half3(
                half(0.55 + 0.45 * sin(prismAngle * 2.0 + 0.2)),
                half(0.55 + 0.45 * sin(prismAngle * 2.0 + 2.3)),
                half(0.55 + 0.45 * sin(prismAngle * 2.0 + 4.4))
            );

            // Subtle frosted liquid-glass body veil + ambient tint wash
            half frostVeil = half(clamp(frostBlurIntensity, 0.0, 1.0) * 0.14);
            half3 glassBody = mix(refractedRgb, refractedRgb * half(0.88) + half3(0.94, 0.97, 1.0) * half(0.16), frostVeil);
            glassBody = mix(glassBody, half3(lensTint), half(0.045 + fresnel * 0.08));

            // Add physical Fresnel sheen, crisp specular rim, and prismatic bevel glow
            glassBody += half3(1.0, 0.99, 0.98) * half((specKey * 0.72 + specRim * 0.28) * (0.28 + 0.72 * edgeRatio) * specScale);
            glassBody += half3(0.96, 0.98, 1.0) * half((crispBevel * 0.48 + innerMeniscus * 0.22) * (0.45 + 0.55 * fresnel) * specScale);
            glassBody += prismGlint * half(rimBand * (0.06 + 0.13 * disp * 0.45) * specScale);

            // Anti-aliased 1.5px transition across the outer lens edge
            float edgeAA = clamp(-sdf / 1.5, 0.0, 1.0) * clamp(lensOpacity, 0.0, 1.0);
            half3 finalRgb = mix(baseOutside.rgb, clamp(glassBody, half3(0.0), half3(1.0)), half(edgeAA));
            return half4(finalRgb, baseOutside.a);
        }
    """

    /**
     * Stateful GPU controller wrapping Android 13+ [RuntimeShader] for live UI [RenderEffect] refraction.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    class Controller {
        val runtimeShader: RuntimeShader? = if (RenderPerfProfile.useLightweightShaderPath) {
            null
        } else {
            runCatching { RuntimeShader(LIVE_UI_REFRACTION_AGSL) }.getOrNull()
        }

        fun buildRenderEffect(
            containerWidthPx: Float,
            containerHeightPx: Float,
            lensBounds: LiveLensBoundsPx,
            params: LiveUiRefractionParams,
            envTilt: Offset,
            timeSeconds: Float,
            ripple0: ActiveRippleUniform = ActiveRippleUniform.INACTIVE,
            ripple1: ActiveRippleUniform = ActiveRippleUniform.INACTIVE
        ): androidx.compose.ui.graphics.RenderEffect? {
            val shader = runtimeShader ?: return null
            if (containerWidthPx < 2f || containerHeightPx < 2f) return null

            return runCatching {
                shader.setFloatUniform("resolution", containerWidthPx, containerHeightPx)
                shader.setFloatUniform("lensCenter", lensBounds.centerX, lensBounds.centerY)
                shader.setFloatUniform("lensHalfSize", lensBounds.halfWidth, lensBounds.halfHeight)
                shader.setFloatUniform("cornerRadius", lensBounds.cornerRadius.coerceAtLeast(0f))
                shader.setFloatUniform(
                    "refractionIndex",
                    params.refractionIndex.coerceIn(LiveUiRefractionMath.MIN_IOR, LiveUiRefractionMath.MAX_IOR)
                )
                shader.setFloatUniform(
                    "dispersionIntensity",
                    params.dispersionIntensity.coerceIn(LiveUiRefractionMath.MIN_DISPERSION, LiveUiRefractionMath.MAX_DISPERSION)
                )
                shader.setFloatUniform(
                    "frostBlurIntensity",
                    params.frostBlurIntensity.coerceIn(0f, 1f)
                )
                shader.setFloatUniform(
                    "gaussianScatter",
                    params.gaussianScatter.coerceIn(0f, 18f)
                )
                shader.setFloatUniform(
                    "specularIntensity",
                    params.specularIntensity.coerceIn(0f, 2f)
                )
                shader.setFloatUniform(
                    "refractionIntensity",
                    params.refractionIntensity.coerceIn(
                        LiveUiRefractionMath.MIN_REFRACTION_INTENSITY,
                        LiveUiRefractionMath.MAX_REFRACTION_INTENSITY
                    )
                )
                shader.setFloatUniform(
                    "parallaxDepth",
                    params.parallaxDepth.coerceIn(
                        LiveUiRefractionMath.MIN_PARALLAX_DEPTH,
                        LiveUiRefractionMath.MAX_PARALLAX_DEPTH
                    )
                )
                shader.setFloatUniform(
                    "envTilt",
                    envTilt.x.coerceIn(-1f, 1f),
                    envTilt.y.coerceIn(-1f, 1f)
                )
                shader.setFloatUniform("time", timeSeconds)
                shader.setFloatUniform("morphEnergy", params.morphEnergy.coerceIn(0f, 1f))
                shader.setFloatUniform("voiceEnergy", params.voiceEnergy.coerceIn(0f, 1f))
                shader.setFloatUniform("ripple0", ripple0.x, ripple0.y, ripple0.progress, ripple0.strength)
                shader.setFloatUniform("ripple1", ripple1.x, ripple1.y, ripple1.progress, ripple1.strength)
                shader.setFloatUniform(
                    "lensTint",
                    params.ambientTint.red,
                    params.ambientTint.green,
                    params.ambientTint.blue
                )
                shader.setFloatUniform("lensOpacity", params.lensOpacity.coerceIn(0f, 1f))

                RenderEffect.createRuntimeShaderEffect(shader, CONTENT_UNIFORM)
                    .asComposeRenderEffect()
            }.getOrNull()
        }
    }
}

/**
 * Applies the Android 13+ AGSL [RuntimeShader] + [RenderEffect] real-time optical refraction
 * and liquid-glass distortion directly to any live Jetpack Compose UI subtree.
 *
 * Updates the GPU uniform buffer inside `Modifier.graphicsLayer` so animated wave motion,
 * gyroscope tilt parallax, lens drags, and touch ripples run smoothly with zero per-frame
 * Compose recompositions of the underlying UI content.
 */
fun Modifier.liveUiLiquidGlassRefraction(
    enabled: Boolean,
    lensBoundsProvider: () -> LiveLensBoundsPx,
    paramsProvider: () -> LiveUiRefractionParams,
    envTiltProvider: () -> Offset = { Offset.Zero },
    rippleController: TouchRippleController? = null,
    animateWaves: Boolean = true
): Modifier = composed {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return@composed this
    }

    val controller = remember {
        runCatching { LiveUiRefractionShader.Controller() }.getOrNull()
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
            val params = paramsProvider()
            val tilt = envTiltProvider()
            val nowNanos = rippleTickNanos.let { if (it != 0L) it else System.nanoTime() }
            val (r0, r1) = rippleController?.sampleSlots(nowNanos)
                ?: (ActiveRippleUniform.INACTIVE to ActiveRippleUniform.INACTIVE)

            val hasActiveLens = bounds.isValid && params.lensOpacity > 0.005f
            val hasActiveRipple = r0.strength > 0.001f || r1.strength > 0.001f

            renderEffect = if (hasActiveLens || hasActiveRipple) {
                controller.buildRenderEffect(
                    containerWidthPx = w,
                    containerHeightPx = h,
                    lensBounds = bounds,
                    params = params,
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
