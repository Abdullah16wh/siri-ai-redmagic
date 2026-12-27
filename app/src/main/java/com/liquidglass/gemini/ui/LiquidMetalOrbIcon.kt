package com.liquidglass.gemini.ui

import android.graphics.RuntimeShader
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liquidglass.gemini.system.RenderPerfProfile
import kotlinx.coroutines.delay
import kotlin.math.exp

/**
 * 4K Hyper-Detailed Volumetric Oval Siri / Gemini AI Orb AGSL Shader.
 *
 * Clean, precision-sculpted oval glass capsule (zero bumpy/weird silhouette distortion):
 *  - True smooth ellipsoid SDF (`sdOval`) with resolution-aware subpixel anti-aliasing.
 *  - Curved 3D glass lens normal, chromatic Fresnel prism rim, dual studio meniscus softbox arcs,
 *    drifting internal starlight caustics, and OLED sub-pixel micro-dithering (zero banding).
 *  - **Real-Time 16-Band Audio-Reactive Frequency Spectrum** (`spec0..spec3`) rendered inside the
 *    sapphire cavity during Gemini Live voice sessions (mirrored crystal capsule bars + peak
 *    waveform contour) harmoniously blended behind 4 band-reactive Siri silk ribbons.
 */
private const val LIQUID_METAL_ORB_AGSL = """
    uniform float2 resolution;
    uniform float time;
    uniform float audioLevel;
    uniform float activeGlow;
    uniform float stateMode;
    uniform float spectrumMix;
    uniform float4 spec0;
    uniform float4 spec1;
    uniform float4 spec2;
    uniform float4 spec3;
    uniform float3 ambientPrimary;
    uniform float3 ambientAccent;

    // Exact signed distance to a clean, precision oval (smooth ellipse)
    float sdOval(float2 p, float2 radii) {
        float2 q = p / max(radii, float2(0.001));
        float lenQ = length(q);
        return (lenQ - 1.0) * min(radii.x, radii.y);
    }

    // Blue-noise style screen-space dither to eliminate 8-bit OLED banding
    float oledDither(float2 fragCoord) {
        float n = fract(52.9829189 * fract(dot(fragCoord, float2(0.06711056, 0.00583715))));
        return (n - 0.5) / 255.0;
    }

    // Static-branch lookup for 16 real-time FFT spectrum bands (zero array indexing issues)
    float bandVal(int i) {
        if (i < 4) {
            if (i <= 0) return spec0.x;
            if (i == 1) return spec0.y;
            if (i == 2) return spec0.z;
            return spec0.w;
        } else if (i < 8) {
            if (i == 4) return spec1.x;
            if (i == 5) return spec1.y;
            if (i == 6) return spec1.z;
            return spec1.w;
        } else if (i < 12) {
            if (i == 8) return spec2.x;
            if (i == 9) return spec2.y;
            if (i == 10) return spec2.z;
            return spec2.w;
        } else {
            if (i == 12) return spec3.x;
            if (i == 13) return spec3.y;
            if (i == 14) return spec3.z;
            return spec3.w;
        }
    }

    // Evaluates one distinct, sharply separated multi-harmonic Siri silk wave inside the oval
    float3 evalSeparateWave(
        float2 sp,
        float t,
        float ampScale,
        float freq,
        float speed,
        float phaseShift,
        float yOffset,
        float3 waveColor,
        float thickness
    ) {
        float env = clamp(1.0 - sp.x * sp.x, 0.0, 1.0);
        float envTap = env * env * env;

        float primary = sin(sp.x * freq + t * speed + phaseShift) * (0.25 * ampScale * envTap);
        float secondary = cos(sp.x * (freq * 1.72) - t * (speed * 0.78) + phaseShift * 1.35) * (0.095 * ampScale * envTap);
        float tertiary = sin(sp.x * (freq * 2.55) + t * (speed * 1.24) - phaseShift * 0.6) * (0.032 * ampScale * envTap);
        float waveY = yOffset + primary + secondary + tertiary;

        float distToCurve = abs(sp.y - waveY);
        float pulse = 0.86 + 0.14 * sin(sp.x * 3.1 - t * speed * 1.15 + phaseShift);

        // Razor-sharp inner white-hot filament + tight luminous silk skirt (keeps all 4 ribbons separated!)
        float filament = exp(-distToCurve / max(thickness * 0.25, 0.0028)) * env;
        float coreBody = exp(-distToCurve / max(thickness * 0.58, 0.0055)) * env;
        float silkSkirt = exp(-distToCurve / max(thickness * 1.28, 0.0110)) * env * 0.34;

        float3 spineColor = mix(waveColor, float3(1.0, 0.995, 1.0), 0.72) * filament * 1.18;
        float3 ribbonColor = waveColor * (coreBody * 0.62 + silkSkirt);
        return (ribbonColor + spineColor) * pulse;
    }

    float3 prismSweep(float t) {
        float3 c1 = float3(0.20, 0.92, 1.00);
        float3 c2 = float3(0.56, 0.34, 1.00);
        float3 c3 = float3(1.00, 0.32, 0.70);
        float3 c4 = float3(1.00, 0.74, 0.40);
        float f = fract(t) * 4.0;
        float3 col = mix(c1, c2, clamp(f, 0.0, 1.0));
        col = mix(col, c3, clamp(f - 1.0, 0.0, 1.0));
        col = mix(col, c4, clamp(f - 2.0, 0.0, 1.0));
        col = mix(col, c1, clamp(f - 3.0, 0.0, 1.0));
        return col;
    }

    half4 main(float2 fragCoord) {
        float minDim = max(min(resolution.x, resolution.y) * 0.5, 1.0);
        float pixelAa = clamp(1.65 / minDim, 0.003, 0.032);
        float2 p = (fragCoord - 0.5 * resolution) / minDim;

        // Clean horizontal oval proportions inside the padded canvas (fits halo cleanly without clipping)
        float aspect = resolution.x / max(resolution.y, 1.0);
        float2 ovalRadii = float2(aspect * 0.80, 0.78);
        float dist = sdOval(p, ovalRadii);

        float angle = atan(p.y / max(ovalRadii.y, 0.01), p.x / max(ovalRadii.x, 0.01));
        float energy = clamp(0.36 + audioLevel * 0.95 + activeGlow * 0.25, 0.0, 1.48);
        float ambWave = 0.5 + 0.5 * sin(time * 0.55 + angle * 0.8);
        float3 orbAmbient = mix(ambientPrimary, ambientAccent, ambWave);

        // --- EXTERIOR: SOFT INTEGRATED ATMOSPHERIC CONTACT HALO (BANDING-FREE) ---
        if (dist > pixelAa * 0.6) {
            float haloFalloff = exp(-dist * 7.2) * smoothstep(0.28, 0.0, dist);
            float haloStrength = haloFalloff * (0.36 + 0.36 * activeGlow + 0.44 * audioLevel);
            float3 haloCol = mix(prismSweep(angle * 0.15915 + time * 0.12), orbAmbient, 0.40);
            float outAlpha = clamp(haloStrength, 0.0, 0.88);
            float3 outRgb = clamp(haloCol * haloStrength + float3(oledDither(fragCoord) * outAlpha), 0.0, outAlpha);
            return half4(half3(outRgb), half(outAlpha));
        }

        // --- 3D ELLIPSOID GLASS NORMAL ---
        float2 sp = p / ovalRadii; // normalized -1..1 inside the oval
        float r2 = clamp(dot(sp, sp), 0.0, 0.999);
        float z = sqrt(max(1.0 - r2, 0.0001));
        float3 baseNormal = normalize(float3(sp.x, sp.y * 1.15, z));
        float3 viewDir = float3(0.0, 0.0, 1.0);

        // Curved optical glass magnification & micro lens warp for interior waves
        float lensMag = 1.0 + (1.0 - z) * 0.24;
        float2 innerSp = sp * lensMag;

        // Luminous Sapphire-Crystal Glass Interior blended with ambient lighting (never pitch-black)
        float coreDepth = smoothstep(0.0, 0.95, z);
        float3 coreDeep = mix(float3(0.088, 0.128, 0.245), mix(ambientPrimary, ambientAccent, 0.42) * 0.34, 0.38);
        float3 obsidianBg = mix(float3(0.048, 0.062, 0.115) + ambientPrimary * 0.055, coreDeep, coreDepth * 0.84);

        // Dual subtle concentric optical refraction rings + drifting micro-caustic glints
        float spLen = length(sp);
        float innerRing1 = exp(-abs(spLen - 0.80) * 18.0) * 0.24;
        float innerRing2 = exp(-abs(spLen - 0.56) * 22.0) * 0.14;
        obsidianBg += mix(float3(0.32, 0.78, 1.00), ambientAccent, 0.35) * innerRing1 +
                      mix(float3(0.68, 0.52, 1.00), ambientPrimary, 0.32) * innerRing2;

        float glintA = exp(-dot(sp - float2(sin(time * 0.7) * 0.34, cos(time * 0.55) * 0.22),
                                sp - float2(sin(time * 0.7) * 0.34, cos(time * 0.55) * 0.22)) * 36.0);
        float glintB = exp(-dot(sp - float2(cos(time * 0.62) * 0.42, sin(time * 0.81) * 0.26),
                                sp - float2(cos(time * 0.62) * 0.42, sin(time * 0.81) * 0.26)) * 46.0);
        obsidianBg += float3(0.38, 0.90, 1.0) * glintA * (0.14 + 0.16 * activeGlow);
        obsidianBg += float3(1.0, 0.56, 0.86) * glintB * (0.12 + 0.16 * audioLevel);

        // --- REAL-TIME 16-BAND AUDIO FREQUENCY SPECTRUM INSIDE THE OVAL CHAMBER ---
        float bassE    = dot(spec0, float4(0.25));
        float lowMidE  = dot(spec1, float4(0.25));
        float highMidE = dot(spec2, float4(0.25));
        float trebleE  = dot(spec3, float4(0.25));

        float3 spectrumLayer = float3(0.0);
        if (spectrumMix > 0.004) {
            float spanHalfW = 0.80;
            float uSpec = clamp((sp.x + spanHalfW) / (spanHalfW * 2.0), 0.0, 1.0);
            float fIdx = uSpec * 15.0;
            float fIdxL = clamp(floor(fIdx), 0.0, 15.0);
            float fIdxR = min(fIdxL + 1.0, 15.0);
            int idxL = int(fIdxL);
            int idxR = int(fIdxR);
            float smoothSpec = mix(bandVal(idxL), bandVal(idxR), fract(fIdx));

            int barIdx = int(clamp(floor(fIdx + 0.5), 0.0, 15.0));
            float barCenterX = -spanHalfW + float(barIdx) * ((spanHalfW * 2.0) / 15.0);
            float barVal = clamp(bandVal(barIdx), 0.0, 1.0);

            // Taper height inside the oval silhouette so spectrum bars never collide with the chrome bezel
            float chamberTaper = sqrt(max(1.0 - barCenterX * barCenterX * 1.12, 0.08));
            float maxBarHalfH = 0.54 * chamberTaper;
            float barHalfH = mix(0.055, maxBarHalfH, clamp(barVal * 0.90 + audioLevel * 0.12, 0.0, 1.0));
            float barHalfW = 0.022;
            float segHalfH = max(barHalfH - barHalfW, 0.002);

            float2 bDiff = float2(sp.x - barCenterX, sp.y - clamp(sp.y, -segHalfH, segHalfH));
            float barDist = length(bDiff) - barHalfW;

            float barAa = max(pixelAa * 0.9, 0.004);
            float barBody = 1.0 - smoothstep(-barAa, barAa, barDist);
            float barInnerCore = 1.0 - smoothstep(-barAa * 0.8, barAa * 0.8, barDist + barHalfW * 0.44);
            float barHalo = exp(-max(barDist, 0.0) / 0.036) * smoothstep(0.14, 0.0, max(barDist, 0.0));

            float3 barTint = prismSweep(0.02 + (float(barIdx) / 15.0) * 0.72 + time * 0.04);
            float barIntensity = 0.36 + 0.88 * barVal;

            float chamberMask = smoothstep(0.93, 0.75, spLen) * smoothstep(0.86, 0.77, abs(sp.x));
            float3 crystalBar = (barTint * (barBody * 0.78 + barHalo * (0.24 + barVal * 0.38)) +
                                 mix(barTint, float3(1.0), 0.78) * barInnerCore * 0.58) * barIntensity;

            spectrumLayer = crystalBar * chamberMask * spectrumMix;
        }

        // --- 4 SEPARATE, CRISP MULTI-HARMONIC FREQUENCY-REACTIVE SIRI WAVE RIBBONS ---
        float thinkingWeight = clamp(1.0 - abs(stateMode - 2.0), 0.0, 1.0);
        float speakingWeight = clamp(stateMode - 2.0, 0.0, 1.0);
        float listeningWeight = clamp(1.0 - abs(stateMode - 1.0), 0.0, 1.0);
        float idleWeight = clamp(1.0 - stateMode, 0.0, 1.0);

        float t = time * (0.72 * idleWeight + 1.18 * listeningWeight + 1.75 * thinkingWeight + 1.48 * speakingWeight + audioLevel * 1.15);
        float amp = 0.24 * idleWeight + (0.56 + audioLevel * 0.68) * (listeningWeight + speakingWeight) + 0.42 * thinkingWeight + activeGlow * 0.14;
        float thick = 0.032 + audioLevel * 0.015 + speakingWeight * 0.006;

        float3 waveCyan    = evalSeparateWave(innerSp, t, amp * (1.02 + bassE * 0.55),    3.15,  1.62, 0.00, -0.125, float3(0.16, 0.94, 1.00), thick);
        float3 waveViolet  = evalSeparateWave(innerSp, t, amp * (0.94 + lowMidE * 0.55),  3.75, -1.42, 1.55, -0.042, float3(0.58, 0.36, 1.00), thick * 0.95);
        float3 waveMagenta = evalSeparateWave(innerSp, t, amp * (1.00 + highMidE * 0.55), 4.25,  1.92, 3.15,  0.042, float3(1.00, 0.32, 0.68), thick * 0.95);
        float3 waveAmber   = evalSeparateWave(innerSp, t, amp * (0.88 + trebleE * 0.55),  2.75, -1.24, 4.65,  0.125, float3(1.00, 0.74, 0.38), thick * 0.90);

        // Swirling prism orbit ring highlighted during Thinking / Processing state
        float orbitAngle = angle - time * 2.85;
        float orbitGlow = pow(max(0.5 + 0.5 * cos(orbitAngle), 0.0), 3.2);
        float orbitBand = exp(-abs(spLen - 0.68) * 18.0) * orbitGlow;
        float3 thinkingRing = prismSweep(angle * 0.15915 - time * 0.32) * orbitBand * thinkingWeight * 1.15;

        // Layer separately with crisp optical contrast so waves & spectrum read cleanly together
        float3 wavesCombined = waveCyan * 0.94 + waveViolet * 0.92 + waveMagenta * 0.92 + waveAmber * 0.88;
        float3 orbColor = obsidianBg + spectrumLayer + thinkingRing + wavesCombined * clamp(0.72 + energy * 0.38, 0.0, 1.38);

        // --- LIQUID GLASS CURVED CHROME SPECULAR & CHROMATIC FRESNEL RIM ---
        float fresnel = pow(max(1.0 - max(dot(baseNormal, viewDir), 0.0), 0.0001), 2.55);
        float3 rimPrism = float3(
            prismSweep(angle * 0.15915 + time * 0.14 - 0.025).r,
            prismSweep(angle * 0.15915 + time * 0.14).g,
            prismSweep(angle * 0.15915 + time * 0.14 + 0.025).b
        );
        rimPrism = mix(rimPrism, orbAmbient, 0.28);
        orbColor = mix(orbColor, mix(float3(0.90, 0.96, 1.0), rimPrism, 0.56), fresnel * 0.86);

        // Dual curved meniscus studio reflections (upper softbox arc + lower warm counter-arc)
        float topArcDist = abs(sp.y + 0.56 - 0.18 * sp.x * sp.x);
        float topSheen = exp(-topArcDist * 15.0) * smoothstep(0.92, 0.16, abs(sp.x)) * smoothstep(-0.14, -0.86, sp.y);
        orbColor += float3(0.98, 0.99, 1.0) * topSheen * 0.82;

        float botArcDist = abs(sp.y - 0.64 + 0.15 * sp.x * sp.x);
        float botSheen = exp(-botArcDist * 17.0) * smoothstep(0.88, 0.22, abs(sp.x)) * smoothstep(0.20, 0.88, sp.y);
        orbColor += mix(float3(0.84, 0.93, 1.0), rimPrism, 0.48) * botSheen * 0.50;

        // Crisp key specular pinpoint + fill reflection
        float3 keyLight = normalize(float3(-0.42, -0.58, 0.69));
        float3 fillLight = normalize(float3(0.54, 0.48, 0.69));
        float3 halfVec1 = normalize(keyLight + viewDir);
        float3 halfVec2 = normalize(fillLight + viewDir);
        float specKey = pow(max(dot(baseNormal, halfVec1), 0.0), 64.0);
        float specFill = pow(max(dot(baseNormal, halfVec2), 0.0), 24.0);

        orbColor += float3(1.0, 0.99, 0.98) * specKey * 1.24;
        orbColor += rimPrism * specFill * 0.54;

        // Razor-sharp outer specular glass outline defining the precision oval glass edge all around
        float outerStroke = smoothstep(-pixelAa * 3.0, -pixelAa * 0.15, dist) * 0.84;
        orbColor += mix(float3(0.98, 0.99, 1.0), rimPrism, 0.36) * outerStroke;
        orbColor += float3(oledDither(fragCoord));

        // 4K subpixel-crisp anti-aliased oval boundary (premultiplied alpha)
        float edgeAlpha = 1.0 - smoothstep(-pixelAa * 1.4, pixelAa * 0.6, dist);
        return half4(half3(clamp(orbColor, 0.0, 1.0) * edgeAlpha), half(edgeAlpha));
    }
"""

/**
 * VSYNC-locked 144Hz 4K Hyper-Detailed Oval Siri / Gemini AI Glass Orb with embedded
 * Real-Time 16-Band Audio-Reactive Frequency Spectrum.
 *
 * Reads phase and smoothed spectrum arrays strictly inside `Canvas` DrawScope (zero Compose
 * recompositions per frame).
 */
@Composable
fun LiquidMetalOrbIcon(
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    audioLevel: Float = 0f,
    spectrumBands: List<Float> = emptyList(),
    isActive: Boolean = false,
    showSpectrum: Boolean = isActive,
    animateClock: Boolean = true,
    stateMode: Float = if (isActive) 1f else 0f,
    ambientPrimary: Color = Color(0xFFD8AF82),
    ambientAccent: Color = Color(0xFF3CE4FF),
    contentDescriptionText: String = "Detailed oval liquid glass Siri Gemini orb",
    testTagName: String = "liquid_metal_orb",
    onClick: (() -> Unit)? = null
) {
    val targetBands = remember { FloatArray(16) }
    val smoothBands = remember { FloatArray(16) }

    SideEffect {
        for (i in 0 until 16) {
            targetBands[i] = spectrumBands.getOrElse(i) { 0f }.coerceIn(0f, 1f)
        }
    }

    var phase by remember { mutableFloatStateOf(0f) }
    val isOrbAnimating = isActive || showSpectrum || audioLevel > 0.04f
    val isOrbShaderActive = showSpectrum || audioLevel > 0.04f
    LaunchedEffect(animateClock, isOrbAnimating, isOrbShaderActive) {
        val shouldRun = animateClock && (!RenderPerfProfile.isEmulator || isOrbShaderActive)
        if (!shouldRun) return@LaunchedEffect
        var startNanos = 0L
        var prevNanos = 0L
        var lastAdvanceNanos = 0L
        while (true) {
            val delayMs = RenderPerfProfile.frameDelayMillis(isOrbAnimating)
            if (delayMs > 0L) delay(delayMs)
            withFrameNanos { frameNanos ->
                if (startNanos == 0L) {
                    startNanos = frameNanos
                    prevNanos = frameNanos
                }
                if (RenderPerfProfile.shouldAdvanceFrame(lastAdvanceNanos, frameNanos, isOrbAnimating)) {
                    val dt = ((frameNanos - prevNanos) / 1_000_000_000f).coerceIn(0.001f, 0.08f)
                    prevNanos = frameNanos
                    lastAdvanceNanos = frameNanos
                    phase = ((frameNanos - startNanos) / 1_000_000_000f) * 1.65f

                    val attackK = 1f - exp(-dt * 28f)
                    val decayK = 1f - exp(-dt * 11f)
                    for (i in 0 until 16) {
                        val target = targetBands[i]
                        val current = smoothBands[i]
                        val k = if (target > current) attackK else decayK
                        smoothBands[i] = current + (target - current) * k
                    }
                }
            }
        }
    }

    val smoothedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 340f),
        label = "orb_audio"
    )

    val spectrumMix by animateFloatAsState(
        targetValue = if (showSpectrum) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "orb_spectrum_mix"
    )

    val smoothAmbPrimary by animateColorAsState(
        targetValue = ambientPrimary,
        animationSpec = spring(stiffness = 180f),
        label = "orb_ambient_primary"
    )
    val smoothAmbAccent by animateColorAsState(
        targetValue = ambientAccent,
        animationSpec = spring(stiffness = 180f),
        label = "orb_ambient_accent"
    )

    val smoothStateMode by animateFloatAsState(
        targetValue = stateMode.coerceIn(0f, 3f),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 240f),
        label = "orb_state_mode"
    )

    val shader = remember { runCatching { RuntimeShader(LIQUID_METAL_ORB_AGSL) }.getOrNull() }
    val brush = remember(shader) { shader?.let { ShaderBrush(it) } }

    val ovalWidth = size * 1.42f
    val ovalHeight = size

    val baseModifier = modifier
        .size(width = ovalWidth, height = ovalHeight)
        .testTag(testTagName)
        .semantics { contentDescription = contentDescriptionText }
        .let { m ->
            if (onClick != null) {
                m.clip(RoundedCornerShape(50)).clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true),
                    role = Role.Button,
                    onClick = onClick
                )
            } else {
                m
            }
        }

    Canvas(modifier = baseModifier) {
        if (shader != null && brush != null) {
            runCatching {
                shader.setFloatUniform(
                    "resolution",
                    this.size.width.coerceAtLeast(1f),
                    this.size.height.coerceAtLeast(1f)
                )
                shader.setFloatUniform("time", phase)
                shader.setFloatUniform("audioLevel", smoothedAudio)
                shader.setFloatUniform("activeGlow", if (isActive) 1f else 0.38f)
                shader.setFloatUniform("stateMode", smoothStateMode)
                shader.setFloatUniform("spectrumMix", spectrumMix)
                shader.setFloatUniform("spec0", smoothBands[0], smoothBands[1], smoothBands[2], smoothBands[3])
                shader.setFloatUniform("spec1", smoothBands[4], smoothBands[5], smoothBands[6], smoothBands[7])
                shader.setFloatUniform("spec2", smoothBands[8], smoothBands[9], smoothBands[10], smoothBands[11])
                shader.setFloatUniform("spec3", smoothBands[12], smoothBands[13], smoothBands[14], smoothBands[15])
                shader.setFloatUniform("ambientPrimary", smoothAmbPrimary.red, smoothAmbPrimary.green, smoothAmbPrimary.blue)
                shader.setFloatUniform("ambientAccent", smoothAmbAccent.red, smoothAmbAccent.green, smoothAmbAccent.blue)
                drawRect(brush = brush)
            }
        } else {
            val coreBrush = androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(
                    smoothAmbAccent.copy(alpha = 0.36f + smoothedAudio * 0.28f),
                    smoothAmbPrimary.copy(alpha = 0.22f),
                    Color(0xFF0A0D16)
                )
            )
            drawOval(brush = coreBrush)
            val rimBrush = androidx.compose.ui.graphics.Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.72f),
                    smoothAmbAccent.copy(alpha = 0.45f),
                    smoothAmbPrimary.copy(alpha = 0.35f),
                    Color.White.copy(alpha = 0.54f)
                )
            )
            drawOval(
                brush = rimBrush,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6f * density)
            )
        }
    }
}
