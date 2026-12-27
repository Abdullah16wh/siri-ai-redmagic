package com.liquidglass.gemini.shader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.example.R
import com.liquidglass.gemini.system.RenderPerfProfile

/**
 * High-Detail Android 13+ AGSL Optical Liquid Glass & Spectral Dispersion Shader.
 *
 * 1. [AGSL_SOURCE] / [Controller]: Drives the actual system-wide AI overlay and interactive stages.
 *    Directly samples the copy-pasted Dynamic Island dome & rainbow prism wave from
 *    `ref_liquid_glass_lockscreen.jpg` (`refPhoto`) for the upper 60% of the droplet while
 *    animating the waves at 144Hz and keeping the lower glass window crystal-clear & refractive.
 * 2. [PHOTO_WAVE_AGSL] / [PhotoWaveController]: Full copy-pasted lockscreen preview showcase
 *    animating the waves directly inside the attached image.
 */
object LiquidGlassShader {

    const val AGSL_SOURCE: String = """
        uniform shader backdrop;
        uniform shader refPhoto;
        uniform float2 resolution;
        uniform float2 refPhotoSize;
        uniform float hasRefPhoto;
        uniform float2 cardCenter;
        uniform float2 cardHalfSize;
        uniform float cornerRadius;
        uniform float stageProgress;  // 0.0 = Droplet, 0.5 = Search/Ask Pill, 1.0 = Expanded Card
        uniform float morphEnergy;    // 0.0..1.0 transient kinetic energy while morphing
        uniform float voiceEnergy;    // 0.0..1.0 active voice/thinking plasma intensity
        uniform float stateMode;      // 0.0=Idle, 1.0=Listening, 2.0=Thinking, 3.0=Speaking
        uniform float time;
        uniform float audioLevel;
        uniform float hasBackdrop;
        uniform float3 ambientPrimary;
        uniform float3 ambientAccent;
        uniform float ambientStrength;
        uniform float waveVisibility;
        uniform float refractionIndex;
        uniform float dispersionIntensity;
        uniform float frostBlurIntensity;
        uniform float gaussianScatter;
        uniform float specularIntensity;
        uniform float envReflectionIntensity;
        uniform float2 envTilt;
        uniform float parallaxDepth;
        uniform float refractionIntensity;
        uniform float audioRefractionMultiplier;
        uniform float4 ripple0;
        uniform float4 ripple1;
        uniform float4 spec0;
        uniform float4 spec1;
        uniform float4 spec2;
        uniform float4 spec3;

        float sdRoundBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
        }

        float oledDither(float2 fragCoord) {
            float n = fract(52.9829189 * fract(dot(fragCoord, float2(0.06711056, 0.00583715))));
            return (n - 0.5) / 255.0;
        }

        float3 sampleBackdrop(float2 coord) {
            if (hasBackdrop > 0.5) {
                float2 safeCoord = clamp(coord, float2(1.0), resolution - float2(1.0));
                return float3(backdrop.eval(safeCoord).rgb);
            }
            float2 uv = coord / max(resolution, float2(1.0));
            return mix(float3(0.18, 0.14, 0.11), float3(0.46, 0.36, 0.28), uv.y);
        }

        float2 snellOffset(float3 surfNormal, float eta, float thicknessPx) {
            float3 viewRay = float3(0.0, 0.0, -1.0);
            float3 refractedRay = refract(viewRay, surfNormal, eta);
            if (dot(refractedRay, refractedRay) < 0.0001) {
                // Grazing total-internal-reflection clamp keeps edge refraction continuous
                return -surfNormal.xy * thicknessPx * 1.15;
            }
            float rz = min(refractedRay.z, -0.20);
            return (refractedRay.xy / (-rz)) * thicknessPx;
        }

        float evalCauchyIor(float nD, float cauchyB, float lambdaUm) {
            float invSqDelta = (1.0 / max(lambdaUm * lambdaUm, 0.05)) - 2.89660;
            return clamp(nD + cauchyB * invSqDelta, 1.00, 2.65);
        }

        float2 evalDispersiveOffset(
            float3 surfNormal,
            float2 sdfNorm,
            float nLambda,
            float baseThickness,
            float edgeRimBand,
            float rimWrapDepth,
            float2 lensMagBase,
            float2 rippleShift,
            float2 parallaxShift,
            float edgePrismBoost,
            float refrScale
        ) {
            float bendLambda = clamp(((nLambda - 1.0) / 0.46) * refrScale, 0.0, 3.5);
            float bendRatio = 0.35 + 0.65 * bendLambda;
            float2 snell = snellOffset(surfNormal, 1.0 / max(nLambda, 1.00), baseThickness * bendRatio);
            float2 rimWrap = -sdfNorm * (edgeRimBand * rimWrapDepth * bendLambda * edgePrismBoost);
            float2 lensMag = lensMagBase * bendLambda;
            return snell + rimWrap + lensMag + rippleShift * (0.65 + 0.45 * bendLambda) +
                parallaxShift * (0.85 + 0.25 * bendLambda);
        }

        float2 evalDynamicFresnelRim(
            float ndv,
            float ior,
            float distPx,
            float glassClarity,
            float bevelAlign
        ) {
            float c = clamp(ndv, 0.001, 1.0);
            float f0 = clamp(pow((ior - 1.0) / (ior + 1.0), 2.0), 0.020, 0.24);
            float schlick = f0 + (1.0 - f0) * pow(max(1.0 - c, 0.0001), 5.0);
            float sinTheta = sqrt(max(1.0 - c * c, 0.0));
            float innerDepthF = smoothstep(0.35, 1.00, sinTheta * (ior / 1.46));

            float d = max(-distPx, 0.0);
            float outerBand = exp(-d / 1.45);
            float innerBand = exp(-abs(d - 2.4) / 5.8) * glassClarity;
            float angleSweep = 0.62 + 0.38 * clamp(bevelAlign, -0.35, 1.0);

            return float2(
                schlick * outerBand * angleSweep,
                innerDepthF * innerBand * angleSweep
            );
        }

        float3 sampleGaussianFrost(float2 coord, float scatterPx, float angleJitter) {
            float r = scatterPx * 0.92;
            float c1 = cos(angleJitter);
            float s1 = sin(angleJitter);

            float3 acc = sampleBackdrop(coord + float2(c1, s1) * r) * 0.25;
            acc += sampleBackdrop(coord - float2(c1, s1) * r) * 0.25;
            acc += sampleBackdrop(coord + float2(-s1, c1) * r) * 0.25;
            acc += sampleBackdrop(coord - float2(-s1, c1) * r) * 0.25;
            return acc;
        }

        float4 evalTouchRipple(float2 fragCoord, float4 rp, float2 res) {
            if (rp.w <= 0.005 || rp.z <= 0.0 || rp.z >= 1.0) {
                return float4(0.0);
            }
            float2 delta = fragCoord - rp.xy;
            float dist = length(delta);
            float2 dir = (dist > 0.5) ? (delta / dist) : float2(0.0, 0.0);
            float maxR = max(max(res.x, res.y) * 0.88, 360.0);
            float waveR = rp.z * maxR;
            float band = max(28.0, min(res.x, res.y) * 0.14);
            float d = (dist - waveR) / band;
            float env = exp(-(d * d) * 1.85) * (1.0 - smoothstep(0.52, 1.0, rp.z)) * rp.w;
            float slope = cos(d * 4.4) * env;
            float ca = abs(sin(d * 4.4)) * env;
            float glint = pow(max(sin(d * 4.4 + 0.55), 0.0), 2.6) * env;
            return float4(dir.x * slope * 28.0, dir.y * slope * 28.0, ca, glint);
        }

        float3 evalMeniscusWave(
            float2 normP,
            float t,
            float amp,
            float freq,
            float speed,
            float phaseOffset,
            float baseY,
            float3 waveColor
        ) {
            float env = smoothstep(0.96, 0.16, abs(normP.x));
            float envCubic = env * env;
            float curveY = baseY +
                sin(normP.x * freq + t * speed + phaseOffset) * (amp * envCubic) +
                cos(normP.x * (freq * 1.65) - t * (speed * 0.78) + phaseOffset * 1.35) * (amp * 0.30 * envCubic);
            float d = abs(normP.y - curveY);
            float core = exp(-d / 0.011) * env;
            float body = exp(-d / 0.022) * env * 0.55;
            float glow = exp(-d / 0.044) * env * 0.32;
            return mix(waveColor, float3(1.0, 0.995, 1.0), 0.64) * core + waveColor * (body + glow);
        }

        float2 hash21(float2 p) {
            float3 p3 = fract(float3(p.xyx) * float3(0.1031, 0.1030, 0.0973));
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.xx + p3.yz) * p3.zy);
        }

        float sampleSpectrumBand(float u, float4 s0, float4 s1, float4 s2, float4 s3) {
            float idx = clamp(u, 0.0, 1.0) * 15.0;
            float4 w0 = max(1.0 - abs(float4(0.0, 1.0, 2.0, 3.0) - idx), 0.0);
            float4 w1 = max(1.0 - abs(float4(4.0, 5.0, 6.0, 7.0) - idx), 0.0);
            float4 w2 = max(1.0 - abs(float4(8.0, 9.0, 10.0, 11.0) - idx), 0.0);
            float4 w3 = max(1.0 - abs(float4(12.0, 13.0, 14.0, 15.0) - idx), 0.0);
            return dot(s0, w0) + dot(s1, w1) + dot(s2, w2) + dot(s3, w3);
        }

        float3 evalFreqSpectralColor(float u, float3 ambPrimary, float3 ambAccent, float ambStr) {
            float3 cLow = float3(1.00, 0.62, 0.22);
            float3 cMidLow = float3(0.26, 0.92, 1.00);
            float3 cMidHigh = float3(0.60, 0.40, 1.00);
            float3 cHigh = float3(1.00, 0.42, 0.78);
            float3 specCol = (u < 0.33)
                ? mix(cLow, cMidLow, u / 0.33)
                : ((u < 0.68) ? mix(cMidLow, cMidHigh, (u - 0.33) / 0.35)
                              : mix(cMidHigh, cHigh, (u - 0.68) / 0.32));
            float3 ambMix = mix(ambPrimary, ambAccent, u);
            return mix(specCol, mix(specCol, ambMix, 0.55), 0.28 * ambStr);
        }

        float4 evalAudioParticleField(
            float2 normP,
            float bandYCenter,
            float bandHalfH,
            float t,
            float activity,
            float4 s0,
            float4 s1,
            float4 s2,
            float4 s3,
            float3 ambPrimary,
            float3 ambAccent,
            float ambStr,
            float dispGain
        ) {
            float xEnv = smoothstep(0.96, 0.64, abs(normP.x));
            float yRel = (normP.y - bandYCenter) / max(bandHalfH, 0.05);
            if (xEnv <= 0.005 || abs(yRel) > 1.35) {
                return float4(0.0);
            }

            float uDir = clamp(normP.x * 0.48 + 0.50, 0.0, 1.0);
            float uSym = clamp(abs(normP.x) * 0.92, 0.0, 1.0);
            float uFreq = mix(uDir, uSym, 0.20);
            float bandAmp = sampleSpectrumBand(uFreq, s0, s1, s2, s3);
            float bandL = sampleSpectrumBand(clamp(uFreq - 0.07, 0.0, 1.0), s0, s1, s2, s3);
            float bandR = sampleSpectrumBand(clamp(uFreq + 0.07, 0.0, 1.0), s0, s1, s2, s3);
            float spectralSlope = bandR - bandL;

            // Frequency-modulated waveform carrier spine + secondary overtone filament
            float carrierFreq = 7.5 + uFreq * 11.0;
            float waveAmp = (0.06 + bandAmp * 0.42 + activity * 0.14) * xEnv;
            float waveY = sin(normP.x * carrierFreq - t * (3.2 + uFreq * 2.8) + spectralSlope * 2.4) * waveAmp +
                cos(normP.x * (carrierFreq * 1.65) + t * 2.4) * (waveAmp * 0.34);
            float dSpine = abs(yRel - waveY);
            float spineCore = exp(-dSpine / 0.048) * xEnv * (0.28 + bandAmp * 0.95);
            float spineHalo = exp(-dSpine / 0.16) * xEnv * (0.14 + bandAmp * 0.42);

            float overtoneY = -waveY * 0.58 + sin(normP.x * 13.0 + t * 4.1) * (0.05 + bandAmp * 0.22) * xEnv;
            float overtoneCore = exp(-abs(yRel - overtoneY) / 0.062) * xEnv * (0.14 + bandAmp * 0.62);

            float3 colWave = evalFreqSpectralColor(uFreq, ambPrimary, ambAccent, ambStr);
            float3 accumCol = mix(colWave, float3(1.0, 0.99, 1.0), 0.58) * spineCore * 0.65 +
                colWave * (spineHalo * 0.44 + overtoneCore * 0.38);

            // 2 depth layers of frequency-reactive orbital particles with early energy & radius culls
            float3 particleCol = float3(0.0);
            float yBandEnv = exp(-(yRel * yRel) * 1.45);
            for (int layer = 0; layer < 2; layer++) {
                float fl = float(layer);
                float cols = 16.0 + fl * 10.0;
                float rows = 2.0 + fl;
                float2 gridUv = float2(normP.x * cols * 0.5 + cols * 0.5, (yRel + 0.85) * 0.55 * rows);
                float2 cellId = floor(gridUv);
                float2 cellLocal = fract(gridUv) - float2(0.5);

                for (int ox = -1; ox <= 1; ox++) {
                    float2 nbId = cellId + float2(float(ox), 0.0);
                    float cellU = clamp((nbId.x + 0.5) / cols, 0.0, 1.0);
                    float cellFreqU = mix(cellU, abs(cellU * 2.0 - 1.0), 0.20);
                    float cellBand = sampleSpectrumBand(cellFreqU, s0, s1, s2, s3);
                    if (cellBand + activity * 0.25 <= 0.02) {
                        continue;
                    }

                    float2 rnd = hash21(nbId + float2(fl * 17.3, fl * 9.1));
                    float oscSpeed = 1.8 + rnd.x * 2.8 + cellFreqU * 2.2;
                    float2 jitter = float2(
                        (rnd.x - 0.5) * 0.56 + sin(t * oscSpeed + rnd.y * 6.283) * 0.16,
                        (rnd.y - 0.5) * 0.52 + cos(t * oscSpeed * 0.85 + rnd.x * 6.283) * (0.14 + cellBand * 0.36)
                    );
                    float2 diff = cellLocal - float2(float(ox), 0.0) - jitter;
                    float distSq = dot(diff, diff);
                    if (distSq >= 0.42) {
                        continue;
                    }

                    float pRadius = 0.078 + cellBand * 0.135 + activity * 0.045;
                    float spark = exp(-distSq / max(pRadius * pRadius, 0.004));
                    float corePin = exp(-distSq / max((pRadius * 0.38) * (pRadius * 0.38), 0.001));
                    float twinkle = 0.58 + 0.42 * sin(t * (3.4 + rnd.y * 4.5) + rnd.x * 12.56);
                    float depthGain = (1.0 - fl * 0.24) * (0.20 + cellBand * 1.15 + activity * 0.25) * twinkle;

                    float3 pTint = evalFreqSpectralColor(cellFreqU, ambPrimary, ambAccent, ambStr);
                    float fringe = clamp((dispGain - 0.25) * 0.18, 0.0, 0.32) * cellBand;
                    float3 pSpectral = pTint + float3(diff.x * fringe, 0.0, -diff.x * fringe);
                    particleCol += (pSpectral * spark * 0.42 + mix(pSpectral, float3(1.0), 0.72) * corePin * 0.58) * depthGain;
                }
            }

            float3 totalRgb = (accumCol + particleCol * yBandEnv) * xEnv * (0.12 + activity * 0.96);
            float lum = clamp(max(totalRgb.r, max(totalRgb.g, totalRgb.b)), 0.0, 1.0);
            return float4(totalRgb, lum);
        }

        float3 sampleEnvCubemap(
            float3 dir,
            float roughness,
            float3 ambPrimary,
            float3 ambAccent,
            float ambStr
        ) {
            float3 d = normalize(dir);
            float3 ad = abs(d);
            float rough = clamp(roughness, 0.02, 0.95);
            float blurW = mix(0.032, 0.40, rough);
            float hdrDamp = 1.0 - rough * 0.52;

            // 6-face major-axis cubemap UV projection (+X, -X, +Y, -Y, +Z, -Z)
            float2 faceUv;
            float faceTag = 0.0; // 0: horizon side, 1: +Y ceiling, -1: -Y floor
            if (ad.y >= ad.x && ad.y >= ad.z) {
                faceUv = d.xz / max(ad.y, 0.0001);
                faceTag = (d.y >= 0.0) ? 1.0 : -1.0;
            } else if (ad.x >= ad.y && ad.x >= ad.z) {
                faceUv = float2(d.z / max(ad.x, 0.0001), d.y / max(ad.x, 0.0001));
                faceTag = 0.0;
            } else {
                faceUv = float2(d.x / max(ad.z, 0.0001), d.y / max(ad.z, 0.0001));
                faceTag = 0.25;
            }

            // Studio skylight -> horizon -> obsidian studio desk gradient
            float elev = clamp(d.y, -1.0, 1.0);
            float skyBlend = smoothstep(-blurW, blurW, elev);
            float3 skyCol = mix(float3(0.24, 0.30, 0.40), ambAccent * 0.58 + float3(0.18, 0.22, 0.28), 0.46 * ambStr);
            float3 floorCol = mix(float3(0.022, 0.026, 0.036), ambPrimary * 0.16, 0.42 * ambStr);
            float3 envCol = mix(floorCol, skyCol, skyBlend);

            // Signature crisp studio horizon reflection band (liquid chrome / glass meniscus)
            float horizonBand = exp(-abs(elev) / mix(0.048, 0.22, rough)) * hdrDamp;
            float3 horizonTint = mix(float3(0.92, 0.96, 1.00), mix(ambPrimary, ambAccent, 0.45), 0.32 * ambStr);
            envCol += horizonTint * horizonBand * 0.68;

            // Dual overhead studio softboxes on +Y cubemap face
            if (faceTag > 0.5) {
                float strip1 = exp(-pow(abs(abs(faceUv.x) - 0.36) / mix(0.10, 0.34, rough), 2.0));
                float stripLen = smoothstep(0.95 + blurW, 0.55 - blurW * 0.4, abs(faceUv.y));
                float centerKey = exp(-dot(faceUv, faceUv) / mix(0.16, 0.65, rough));
                float3 softboxWarm = float3(1.18, 1.13, 1.06) * strip1 * stripLen * hdrDamp;
                float3 zenithGlow = mix(float3(0.76, 0.90, 1.05), ambAccent, 0.30 * ambStr) * centerKey * 0.52 * hdrDamp;
                envCol += softboxWarm + zenithGlow;
            } else if (faceTag < -0.5) {
                // Ground bounce pool on -Y cubemap face
                float floorBounce = exp(-dot(faceUv, faceUv) * 1.4);
                envCol += mix(float3(0.04, 0.05, 0.07), ambPrimary * 0.22, 0.50 * ambStr) * floorBounce;
            } else {
                // Side/Front studio vertical rim light strips on +-X and +-Z faces
                float sideStrip = exp(-pow(abs(abs(faceUv.x) - 0.42) / mix(0.12, 0.36, rough), 2.0));
                float vertMask = smoothstep(-0.22, 0.68, faceUv.y);
                float3 sideTint = mix(float3(0.78, 0.90, 1.00), ambAccent, 0.38 * ambStr);
                envCol += sideTint * sideStrip * vertMask * 0.48 * hdrDamp;
            }

            return clamp(envCol, 0.0, 1.8);
        }

        half4 main(float2 fragCoord) {
            float2 p = fragCoord - cardCenter;
            float r = min(cornerRadius, min(cardHalfSize.x, cardHalfSize.y));
            float voicePulse = clamp(audioLevel, 0.0, 1.0);
            float activeEnergy = clamp(max(voiceEnergy, voicePulse * 1.15), 0.0, 1.0);
            float refrScale = clamp(refractionIntensity, 0.0, 2.5);
            float audioRefrGain = clamp(audioRefractionMultiplier, 0.0, 2.5);
            float audioRefrEnergy = clamp(activeEnergy * audioRefrGain, 0.0, 2.2);
            float morphGlow = clamp(morphEnergy, 0.0, 1.0);

            float rawDist = sdRoundBox(p, cardHalfSize, r);
            float viscousWave = sin(p.x * 0.045 - time * 8.5) * cos(p.y * 0.055 + time * 6.8);
            float dist = rawDist + viscousWave * (morphGlow * 1.1 + audioRefrEnergy * 0.12);

            float dropletWeight = 1.0 - smoothstep(0.05, 0.45, stageProgress);
            float askBarWeight = smoothstep(0.08, 0.46, stageProgress) * (1.0 - smoothstep(0.55, 0.92, stageProgress));
            float expandedWeight = smoothstep(0.55, 0.94, stageProgress);

            // --- REAL-TIME AMBIENT WALLPAPER & BACKDROP COLOR ADAPTATION ---
            // (Backdrop corner palette is pre-sampled on CPU once per frame/capture and blended into livePrimary/liveAccent)
            float3 livePrimary = ambientPrimary;
            float3 liveAccent = ambientAccent;
            float ambStr = clamp(ambientStrength, 0.0, 1.0);
            float tintPhase = 0.5 + 0.5 * sin(time * 0.65 + (p.x / max(cardHalfSize.x, 1.0)) * 1.45);
            float3 dynamicAmbient = mix(livePrimary, liveAccent, tintPhase);

            float2 safeTilt = clamp(envTilt, float2(-1.0), float2(1.0));
            float parallaxScale = clamp(parallaxDepth, 0.0, 2.5);

            float4 rippleDelta = evalTouchRipple(fragCoord, ripple0, resolution) +
                                 evalTouchRipple(fragCoord, ripple1, resolution);
            float2 rippleShift = rippleDelta.xy;
            float rippleCa = clamp(rippleDelta.z, 0.0, 1.5);
            float rippleGlint = clamp(rippleDelta.w, 0.0, 1.2);

            // --- LAYER 2 EXTERIOR: REALISTIC SOFT AMBIENT CONTACT SHADOW + OPTICAL CAUSTIC SPILL ---
            float2 normOut = p / max(cardHalfSize, float2(1.0));
            float shiftedOutX = normOut.x - safeTilt.x * 0.22 * parallaxScale;
            float belowMask = smoothstep(0.05, 0.88, normOut.y - safeTilt.y * 0.06 * parallaxScale) *
                exp(-(shiftedOutX * shiftedOutX) * 1.55);
            if (dist >= 1.0) {
                float causticHalo = exp(-dist * 0.048) * belowMask *
                    (0.32 * dropletWeight + 0.14 * askBarWeight + 0.12 * expandedWeight + 0.22 * activeEnergy + 0.18 * morphGlow);
                float3 causticTint = mix(float3(0.76, 0.90, 1.0), dynamicAmbient, 0.58 * ambStr);
                float3 causticCore = mix(causticTint, float3(1.0, 0.99, 0.97), exp(-dist * 0.11));

                float extRippleGlow = rippleGlint * exp(-dist * 0.032) * 0.30;
                float tightContact = exp(-dist * 0.14) * mix(0.22, 0.30, clamp(stageProgress, 0.0, 1.0));
                float broadAmbient = exp(-dist * 0.044) * mix(0.18, 0.28, clamp(stageProgress, 0.0, 1.0)) * (0.45 + 0.55 * belowMask);
                float shadowAlpha = clamp(tightContact + broadAmbient * (1.0 - belowMask * 0.45), 0.0, 0.46);

                float outAlpha = clamp(causticHalo + shadowAlpha + extRippleGlow, 0.0, 0.78);
                float3 outRgb = min(causticCore * causticHalo + mix(float3(0.86, 0.96, 1.0), dynamicAmbient, 0.45 * ambStr) * extRippleGlow, float3(outAlpha));
                return half4(half3(outRgb), half(outAlpha));
            }

            float eps = 1.0;
            float dx = sdRoundBox(p + float2(eps, 0.0), cardHalfSize, r) -
                       sdRoundBox(p - float2(eps, 0.0), cardHalfSize, r);
            float dy = sdRoundBox(p + float2(0.0, eps), cardHalfSize, r) -
                       sdRoundBox(p - float2(0.0, eps), cardHalfSize, r);
            float2 sdfNormal = float2(dx, dy);
            sdfNormal = sdfNormal / max(length(sdfNormal), 0.0001);

            float2 normP = p / max(cardHalfSize, float2(1.0));
            float safeWaveVis = clamp(waveVisibility, 0.0, 1.0);
            float avgSpecEnergy = dot(spec0 + spec1 + spec2 + spec3, float4(0.0625));
            float fluidDrive = clamp(max(activeEnergy, avgSpecEnergy * 1.45), 0.0, 1.25) * safeWaveVis;

            // 3D Physical Curved Lens Normal with subtle organic fluid distortion when voice is active (zero when typing)
            float rimWidth = mix(cardHalfSize.y * 0.74, 46.0, clamp(stageProgress, 0.0, 1.0));
            float depthFromEdge = clamp(-dist / max(rimWidth, 1.0), 0.0, 1.0);
            float domeProfile = pow(max(1.0 - depthFromEdge, 0.0001), mix(1.42, 2.05, clamp(stageProgress, 0.0, 1.0)));

            float organicFlow = (
                sin(time * 2.1 + normP.x * 2.8 - normP.y * 2.2) * (0.014 + fluidDrive * 0.075) +
                cos(time * 3.4 - normP.x * 3.1 + normP.y * 2.9) * (fluidDrive * 0.052 + morphGlow * 0.095)
            ) * clamp(0.25 + 0.75 * refrScale, 0.0, 2.2) * safeWaveVis;
            float2 tiltXY = sdfNormal * clamp(domeProfile * mix(0.90, 0.76, clamp(stageProgress, 0.0, 1.0)) + organicFlow * (0.35 + 0.65 * domeProfile), 0.0, 0.95);
            tiltXY = clamp(tiltXY + rippleShift * 0.015, float2(-0.95), float2(0.95));
            float tiltZ = sqrt(max(1.0 - dot(tiltXY, tiltXY), 0.05));
            float3 glassNormal = normalize(float3(tiltXY.x, tiltXY.y, tiltZ));

            // Pitch-black Dynamic Island upper dome melting cleanly into crystal-clear optical lower glass lens
            float horizonCurve = -0.04 + 0.15 * (normP.x * normP.x);
            float dropletDark = smoothstep(0.24, -0.22, normP.y - horizonCurve) * 0.95 + 0.04;
            float askBarDark = mix(0.84, 0.24, smoothstep(-0.34, 0.72, normP.y));
            float expandedDark = mix(0.86, 0.34, smoothstep(-0.26, 0.86, normP.y));

            float darkMask = clamp(
                dropletWeight * dropletDark +
                askBarWeight * askBarDark +
                expandedWeight * expandedDark,
                0.0,
                0.98
            );

            // Procedural Siri prism dome + crystal glass lens (no clipped static photo rectangles)
            float photoTopMask = 0.0;

            float nCenter = clamp(refractionIndex, 1.0, 2.4);
            float dispScale = clamp(dispersionIntensity, 0.0, 3.5);
            float effectiveDisp = dispScale + rippleCa * 0.95;
            float3 refracted = float3(0.0);

            if (darkMask < 0.985 && photoTopMask < 0.985 && (hasBackdrop > 0.5 || darkMask < 0.98)) {
                float bendGain = clamp(((nCenter - 1.0) / 0.46) * refrScale, 0.0, 2.2);
                float baseThickness = mix(cardHalfSize.y * 0.32, 19.0, clamp(stageProgress, 0.0, 1.0)) *
                    (1.0 + audioRefrEnergy * 0.14 + morphGlow * 0.10) * refrScale;
                float thicknessMid = baseThickness * (0.35 + 0.65 * bendGain);

                float edgeRimBand = pow(max(1.0 - depthFromEdge, 0.0001), 3.0);
                float rimWrapDepth = mix(22.0, 12.0, clamp(stageProgress, 0.0, 1.0));
                float2 rimWrapMid = -sdfNormal * edgeRimBand * rimWrapDepth * bendGain;

                float lowerWindow = (dropletWeight * 1.25 + askBarWeight * 0.52 + expandedWeight * 0.32) *
                    smoothstep(-0.08, 0.65, normP.y) * smoothstep(0.04, 0.42, depthFromEdge);
                float cornerCurlY = pow(abs(normP.x), 2.4) * 10.5;
                float2 lensMagBase = float2(-normP.x * 6.5, 7.5 * (1.0 - normP.y * 0.48) + cornerCurlY) * lowerWindow;
                float2 lensMagnifyMid = lensMagBase * bendGain;
                float2 parallaxShift = float2(-safeTilt.x, safeTilt.y) *
                    (mix(12.0, 10.0, clamp(stageProgress, 0.0, 1.0)) * parallaxScale *
                     (0.65 + 0.35 * bendGain) * (0.68 + 0.32 * (1.0 - depthFromEdge)));
                float2 baseShiftMid = rimWrapMid + lensMagnifyMid + rippleShift * (0.55 + 0.35 * bendGain) + parallaxShift;

                float2 offMid = snellOffset(glassNormal, 1.0 / max(nCenter, 1.00), thicknessMid);
                if (hasBackdrop < 0.5) {
                    refracted = sampleBackdrop(fragCoord + offMid + baseShiftMid);
                } else {
                    float frostInput = clamp(frostBlurIntensity, 0.0, 1.0);
                    float scatterPx = clamp(gaussianScatter, 0.0, 24.0);
                    float frostGate = smoothstep(0.0, 0.06, frostInput);
                    float dropletFrost = frostInput * 0.85;
                    float askFrost = frostInput * mix(0.90, 0.58, smoothstep(0.10, 0.85, normP.y));
                    float expandedFrost = clamp(frostInput * mix(0.68, 0.24, smoothstep(0.28, 0.95, normP.y)), 0.0, 0.86);
                    float frostFactor = clamp(
                        dropletWeight * dropletFrost + askBarWeight * askFrost + expandedWeight * expandedFrost,
                        0.0, 0.96
                    ) * frostGate;

                    float3 dispFrostSample = float3(0.0);
                    if (effectiveDisp < 0.025 || frostFactor > 0.92) {
                        refracted = sampleBackdrop(fragCoord + offMid + baseShiftMid);
                        dispFrostSample = refracted;
                    } else if (stageProgress > 0.65 && edgeRimBand < 0.08 && rippleCa < 0.02) {
                        // Fast 3-channel Cauchy dispersion inside flat large-card/half-sheet interiors
                        float iorScaling = 0.65 + 0.35 * (max(nCenter - 1.0, 0.08) / 0.46);
                        float cauchyB = 0.0165 * effectiveDisp * iorScaling;
                        float edgePrismBoost = 1.0 + edgeRimBand * 1.45 * (1.0 - max(glassNormal.z, 0.0));
                        float nR = evalCauchyIor(nCenter, cauchyB, 0.656);
                        float nB = evalCauchyIor(nCenter, cauchyB, 0.450);
                        float2 dOffR = evalDispersiveOffset(glassNormal, sdfNormal, nR, baseThickness, edgeRimBand, rimWrapDepth, lensMagBase, rippleShift, parallaxShift, edgePrismBoost, refrScale);
                        float2 dOffB = evalDispersiveOffset(glassNormal, sdfNormal, nB, baseThickness, edgeRimBand, rimWrapDepth, lensMagBase, rippleShift, parallaxShift, edgePrismBoost, refrScale);
                        float3 sR = sampleBackdrop(fragCoord + dOffR);
                        float3 sG = sampleBackdrop(fragCoord + offMid + baseShiftMid);
                        float3 sB = sampleBackdrop(fragCoord + dOffB);
                        refracted = float3(sR.r, sG.g, sB.b);
                        dispFrostSample = (sR + sG + sB) * 0.3333;
                    } else {
                        // Cauchy dispersion: n(lambda) = n_d + B * (1/lambda^2 - 1/lambda_d^2)
                        float iorScaling = 0.65 + 0.35 * (max(nCenter - 1.0, 0.08) / 0.46);
                        float cauchyB = 0.0165 * effectiveDisp * iorScaling;
                        float edgePrismBoost = 1.0 + edgeRimBand * 1.45 * (1.0 - max(glassNormal.z, 0.0));

                        float n0 = evalCauchyIor(nCenter, cauchyB, 0.656);
                        float n1 = evalCauchyIor(nCenter, cauchyB, 0.610);
                        float n2 = evalCauchyIor(nCenter, cauchyB, 0.570);
                        float n3 = evalCauchyIor(nCenter, cauchyB, 0.532);
                        float n4 = evalCauchyIor(nCenter, cauchyB, 0.486);
                        float n5 = evalCauchyIor(nCenter, cauchyB, 0.450);
                        float n6 = evalCauchyIor(nCenter, cauchyB, 0.415);

                        float2 dOff0 = evalDispersiveOffset(glassNormal, sdfNormal, n0, baseThickness, edgeRimBand, rimWrapDepth, lensMagBase, rippleShift, parallaxShift, edgePrismBoost, refrScale);
                        float2 dOff1 = evalDispersiveOffset(glassNormal, sdfNormal, n1, baseThickness, edgeRimBand, rimWrapDepth, lensMagBase, rippleShift, parallaxShift, edgePrismBoost, refrScale);
                        float2 dOff2 = evalDispersiveOffset(glassNormal, sdfNormal, n2, baseThickness, edgeRimBand, rimWrapDepth, lensMagBase, rippleShift, parallaxShift, edgePrismBoost, refrScale);
                        float2 dOff3 = evalDispersiveOffset(glassNormal, sdfNormal, n3, baseThickness, edgeRimBand, rimWrapDepth, lensMagBase, rippleShift, parallaxShift, edgePrismBoost, refrScale);
                        float2 dOff4 = evalDispersiveOffset(glassNormal, sdfNormal, n4, baseThickness, edgeRimBand, rimWrapDepth, lensMagBase, rippleShift, parallaxShift, edgePrismBoost, refrScale);
                        float2 dOff5 = evalDispersiveOffset(glassNormal, sdfNormal, n5, baseThickness, edgeRimBand, rimWrapDepth, lensMagBase, rippleShift, parallaxShift, edgePrismBoost, refrScale);
                        float2 dOff6 = evalDispersiveOffset(glassNormal, sdfNormal, n6, baseThickness, edgeRimBand, rimWrapDepth, lensMagBase, rippleShift, parallaxShift, edgePrismBoost, refrScale);

                        float3 s0 = sampleBackdrop(fragCoord + dOff0);
                        float3 s1 = sampleBackdrop(fragCoord + dOff1);
                        float3 s2 = sampleBackdrop(fragCoord + dOff2);
                        float3 s3 = sampleBackdrop(fragCoord + dOff3);
                        float3 s4 = sampleBackdrop(fragCoord + dOff4);
                        float3 s5 = sampleBackdrop(fragCoord + dOff5);
                        float3 s6 = sampleBackdrop(fragCoord + dOff6);

                        // Energy-conserving CIE-inspired 7-channel RGB reconstruction (each channel sum == 1.0)
                        float red   = s0.r * 0.42 + s1.r * 0.38 + s2.r * 0.16 + s6.r * 0.04;
                        float green = s1.g * 0.14 + s2.g * 0.30 + s3.g * 0.36 + s4.g * 0.16 + s5.g * 0.04;
                        float blue  = s3.b * 0.06 + s4.b * 0.26 + s5.b * 0.40 + s6.b * 0.28;
                        refracted = float3(red, green, blue);
                        dispFrostSample = (s0 + s2 + s3 + s4 + s6) * 0.20;
                    }

                    if (frostFactor > 0.01) {
                        float angleJitter = fract(52.9829189 * fract(dot(fragCoord, float2(0.06711056, 0.00583715)))) * 1.570796;
                        float effectiveSigma = scatterPx * (0.45 + 0.85 * frostInput);
                        float3 gaussianSample = (effectiveSigma > 0.15)
                            ? sampleGaussianFrost(fragCoord + offMid + baseShiftMid, effectiveSigma, angleJitter)
                            : dispFrostSample;
                        float3 milkyScatter = gaussianSample * (1.0 - frostFactor * 0.04) +
                            mix(float3(0.025, 0.028, 0.036), dynamicAmbient * 0.08, 0.25 * ambStr) * frostFactor * (1.0 - darkMask * 0.85);
                        refracted = mix(refracted, milkyScatter, frostFactor);
                    }
                }

                float luma = dot(refracted, float3(0.299, 0.587, 0.114));
                refracted = mix(float3(luma), refracted, 1.18);
            }

            // Rich pitch-black Dynamic Island top canopy melting into crystal-clear refractive glass below
            float3 obsidianBlack = mix(
                float3(0.005, 0.007, 0.011),
                livePrimary * 0.018 + liveAccent * 0.014,
                0.18 * ambStr * (1.0 - dropletWeight * 0.72)
            );
            float3 glassBody = mix(refracted, obsidianBlack, darkMask);

            // Physical 3D curved glass wall depth in the crystal-clear lower lens
            float insideDepthPx = max(-dist, 0.0);
            float lowerCrystalZone = clamp(1.0 - darkMask * 0.92, 0.06, 1.0);
            float innerWallShadow = exp(-pow((insideDepthPx - 3.4) / 3.2, 2.0)) * 0.14 * lowerCrystalZone;
            float innerCausticRing = exp(-pow((insideDepthPx - 8.0) / 5.0, 2.0)) * lowerCrystalZone;
            glassBody *= (1.0 - innerWallShadow);
            glassBody += mix(float3(0.86, 0.94, 1.00), dynamicAmbient, 0.34 * ambStr) * innerCausticRing * 0.10;

            // Subtle glossy specular sheen on the upper pitch-black glass dome
            float2 topLightCoord = float2(normP.x - safeTilt.x * 0.22 * parallaxScale, normP.y + 0.78 - safeTilt.y * 0.12 * parallaxScale);
            float overheadSheen = exp(-(topLightCoord.x * topLightCoord.x * 1.15 + topLightCoord.y * topLightCoord.y * 4.2)) * 0.085;
            glassBody += float3(0.82, 0.88, 0.96) * overheadSheen;

            float glassClarity = clamp(1.0 - darkMask * 0.84, 0.14, 0.98);

            // --- ICONIC CURVED SIRI RAINBOW PRISM WAVE (ORANGE -> GOLD -> PURE WHITE -> CYAN -> COBALT -> VIOLET) ---
            float listenWeight = clamp(1.0 - abs(stateMode - 1.0), 0.0, 1.0);
            float thinkWeight  = clamp(1.0 - abs(stateMode - 2.0), 0.0, 1.0);
            float speakWeight  = clamp(1.0 - abs(stateMode - 3.0), 0.0, 1.0);
            float idleWeight   = clamp(1.0 - stateMode, 0.0, 1.0);

            float prismDispGain = 0.55 + 0.55 * clamp(dispScale, 0.0, 2.2);
            float bevelBand = exp(-insideDepthPx / mix(24.0, 32.0, clamp(stageProgress, 0.0, 1.0)));
            float angleAround = atan(normP.y, normP.x);

            float lowSpec = (spec0.x + spec0.y + spec0.z + spec0.w) * 0.25;
            float midSpec = (spec1.x + spec1.y + spec2.x + spec2.y) * 0.25;
            float highSpec = (spec2.z + spec2.w + spec3.x + spec3.y) * 0.25;

            float waveEnergy = clamp(0.58 + activeEnergy * 1.35 + avgSpecEnergy * 1.10 + morphGlow * 0.65, 0.58, 2.35);
            float2 waveP = normP - safeTilt * float2(0.08, -0.05) * parallaxScale;
            float arcBaseY = (-0.04 + 0.16 * (waveP.x * waveP.x)) * dropletWeight +
                (0.18 + 0.08 * (waveP.x * waveP.x)) * askBarWeight +
                (-0.34 + 0.08 * (waveP.x * waveP.x)) * expandedWeight;
            float dyWave = waveP.y - arcBaseY;
            float xTaper = smoothstep(0.96, 0.16, abs(normP.x));
            float xTaperSoft = xTaper * xTaper;
            float yBandEnv = smoothstep(-0.66, -0.10, dyWave) * (1.0 - smoothstep(0.18, 0.72, dyWave));

            float wSpeed = 1.9 + activeEnergy * 2.1 + listenWeight * 0.6 + speakWeight * 0.8;
            float yOrange = -0.058 + sin(waveP.x * 3.8 - time * wSpeed) * (0.036 * waveEnergy) +
                cos(waveP.x * 6.4 + time * 1.7) * (0.014 * waveEnergy * (0.4 + lowSpec));
            float yGold   = -0.022 + cos(waveP.x * 4.4 + time * (wSpeed * 0.92) + 0.7) * (0.030 * waveEnergy);
            float yWhite  =  0.004 + sin(waveP.x * 3.6 - time * (wSpeed * 1.05) + 1.1) * (0.024 * waveEnergy);
            float yCyan   =  0.046 + cos(waveP.x * 4.2 + time * (wSpeed * 0.96) + 1.8) * (0.038 * waveEnergy) +
                sin(waveP.x * 7.0 - time * 2.1) * (0.014 * waveEnergy * (0.4 + midSpec));
            float yCobalt =  0.092 + sin(waveP.x * 3.4 - time * (wSpeed * 1.10) + 2.5) * (0.040 * waveEnergy);
            float yViolet =  0.128 + cos(waveP.x * 4.8 + time * (wSpeed * 0.88) + 3.2) * (0.036 * waveEnergy * (0.5 + highSpec));

            float gOrange = exp(-abs(dyWave - yOrange) / 0.056) * xTaperSoft;
            float gGold   = exp(-abs(dyWave - yGold)   / 0.046) * xTaperSoft;
            float gWhite  = exp(-abs(dyWave - yWhite)  / 0.032) * xTaperSoft;
            float gCore   = exp(-abs(dyWave - yWhite)  / 0.015) * xTaperSoft;
            float gCyan   = exp(-abs(dyWave - yCyan)   / 0.062) * xTaperSoft;
            float gCobalt = exp(-abs(dyWave - yCobalt) / 0.072) * xTaperSoft;
            float gViolet = exp(-abs(dyWave - yViolet) / 0.078) * xTaperSoft;

            float siriVis = clamp(
                dropletWeight * 1.08 +
                askBarWeight * (0.42 + activeEnergy * 0.68) +
                expandedWeight * (0.34 + activeEnergy * 0.72) +
                morphGlow * 0.35,
                0.0,
                1.25
            ) * safeWaveVis * yBandEnv;

            float waveShimmer = 0.84 + 0.16 * sin(waveP.x * 3.4 - time * 2.4 + activeEnergy * 2.0);
            float3 siriRainbowWave = (
                float3(1.00, 0.36, 0.10) * gOrange * 0.56 +
                float3(1.00, 0.74, 0.24) * gGold   * 0.52 +
                float3(1.00, 0.99, 0.97) * (gWhite * 0.54 + gCore * 0.64) +
                float3(0.18, 0.86, 1.00) * gCyan   * 0.62 +
                float3(0.24, 0.46, 1.00) * gCobalt * 0.52 +
                float3(0.72, 0.30, 1.00) * gViolet * (0.34 + highSpec * 0.42 + listenWeight * 0.22 + speakWeight * 0.20)
            ) * siriVis * waveShimmer * (0.88 + 0.52 * activeEnergy);

            // Complementary state-reactive volumetric edge & lens color glow
            float2 listenCenterA = float2(-0.44 + sin(time * 1.15) * 0.16, -0.06 + cos(time * 0.95) * 0.16);
            float2 listenCenterB = float2( 0.44 + cos(time * 1.05) * 0.16,  0.18 + sin(time * 1.20) * 0.16);
            float listenPoolA = exp(-dot(normP - listenCenterA, normP - listenCenterA) * 2.4) * (0.38 + lowSpec * 1.0 + activeEnergy * 0.55);
            float listenPoolB = exp(-dot(normP - listenCenterB, normP - listenCenterB) * 2.4) * (0.35 + midSpec * 1.0 + highSpec * 0.8 + activeEnergy * 0.50);
            float3 listenGlow = (float3(0.24, 0.86, 1.00) * listenPoolA + float3(0.58, 0.38, 1.00) * listenPoolB) *
                (0.18 + 0.28 * bevelBand) * listenWeight * safeWaveVis;

            float orbitWaveA = pow(max(0.5 + 0.5 * cos(angleAround - time * 2.5), 0.0001), 4.0);
            float orbitWaveB = pow(max(0.5 + 0.5 * cos(angleAround + time * 1.8 + 2.4), 0.0001), 4.5);
            float3 thinkGlow = (
                float3(0.26, 0.86, 1.00) * orbitWaveA +
                float3(1.00, 0.56, 0.26) * orbitWaveB * 0.78
            ) * (0.26 * bevelBand + 0.08) * thinkWeight * safeWaveVis;

            float speakBreath = 0.55 + 0.45 * sin(time * 3.1 + normP.x * 1.4 - normP.y * 1.1);
            float3 speakGlow = mix(float3(1.00, 0.58, 0.24), float3(0.28, 0.88, 1.00), 0.5 + 0.5 * sin(angleAround * 0.8 - time * 1.5)) *
                (bevelBand * speakBreath * 0.28 + 0.10 * activeEnergy) * speakWeight * safeWaveVis;

            float3 volumetricLight = (siriRainbowWave + listenGlow + thinkGlow + speakGlow) * prismDispGain;
            glassBody += volumetricLight;

            float particleActivity = clamp(max(activeEnergy * 0.92, max(avgSpecEnergy * 1.75, voicePulse * 0.90)) * (0.20 + 0.80 * audioRefrGain), 0.0, 1.40);
            float4 particleWave = float4(0.0);
            if (false && (particleActivity > 0.015 || morphGlow > 0.02)) {
                particleWave = evalAudioParticleField(
                    normP,
                    0.50,
                    0.25,
                    time,
                    clamp(particleActivity + morphGlow * 0.35, 0.0, 1.35),
                    spec0,
                    spec1,
                    spec2,
                    spec3,
                    livePrimary,
                    liveAccent,
                    ambStr,
                    prismDispGain
                );
            }
            float particleLum = particleWave.a;

            // --- LAYER 3 SILKY LOWER-MENISCUS FRESNEL RIM & STUDIO CUBEMAP REFLECTIONS ---
            float rimStroke = smoothstep(-2.6, -0.18, dist);

            float3 worldN = normalize(float3(glassNormal.x, -glassNormal.y, glassNormal.z));
            float viewTiltWeight = 0.34 + 0.12 * parallaxScale;
            float3 viewVec = normalize(float3(-normP.x * 0.24 + safeTilt.x * viewTiltWeight, normP.y * 0.18 - safeTilt.y * viewTiltWeight, 1.0));
            float3 reflDir = reflect(-viewVec, worldN);

            float specGain = clamp(specularIntensity, 0.0, 2.5);
            float envGain = clamp(envReflectionIntensity, 0.0, 2.5);
            float envRoughness = clamp(frostBlurIntensity * 0.58 + expandedWeight * 0.10, 0.03, 0.86);

            float3 envDome = sampleEnvCubemap(reflDir, envRoughness, livePrimary, liveAccent, ambStr);
            float3 envBevel = sampleEnvCubemap(reflDir, envRoughness * 0.28, livePrimary, liveAccent, ambStr);

            float ndv = clamp(dot(worldN, viewVec), 0.001, 1.0);
            float edgeCauchyB = 0.0165 * effectiveDisp * (0.65 + 0.35 * (max(nCenter - 1.0, 0.08) / 0.46));
            float nRedEdge = evalCauchyIor(nCenter, edgeCauchyB, 0.656);
            float nBlueEdge = evalCauchyIor(nCenter, edgeCauchyB, 0.450);
            float f0R = clamp(pow((nRedEdge - 1.0) / (nRedEdge + 1.0), 2.0), 0.020, 0.22);
            float f0G = clamp(pow((nCenter - 1.0) / (nCenter + 1.0), 2.0), 0.025, 0.22);
            float f0B = clamp(pow((nBlueEdge - 1.0) / (nBlueEdge + 1.0), 2.0), 0.025, 0.24);
            float schlickPow = pow(max(1.0 - ndv, 0.0001), 5.0);
            float3 f0Rgb = float3(f0R, f0G, f0B);
            float3 schlickFresnelRgb = f0Rgb + (float3(1.0) - f0Rgb) * schlickPow;
            float schlickFresnel = dot(schlickFresnelRgb, float3(0.299, 0.587, 0.114));

            float viewHorizLen = length(viewVec.xy);
            float2 viewHorizDir = (viewHorizLen > 0.001) ? (viewVec.xy / viewHorizLen) : float2(0.0, 0.0);
            float bevelAlign = -dot(normalize(worldN.xy + float2(0.0001)), viewHorizDir) * clamp(viewHorizLen * 2.4, 0.0, 1.0);
            float2 dynFresnelRim = evalDynamicFresnelRim(ndv, nCenter, dist, glassClarity, bevelAlign);

            // Signature Apple Liquid Glass rim: gleaming silver-crystal lower glass meniscus fading smoothly into black top dome
            float lowerGlassRim = smoothstep(-0.24, 0.78, sdfNormal.y);
            float sideMeniscus = abs(sdfNormal.x) * smoothstep(-0.25, 0.45, normP.y) * 0.46;
            float2 keyDir2D = normalize(float2(-0.48 + safeTilt.x * 0.40, -0.88 + safeTilt.y * 0.30));
            float topSoftCatch = pow(max(dot(sdfNormal, keyDir2D), 0.0), 2.8) * 0.22;
            float directionalRimMask = clamp(0.06 + lowerGlassRim * 0.86 + sideMeniscus + topSoftCatch, 0.06, 1.05);

            float bevelMetalMask = smoothstep(-7.2, -0.40, dist) * directionalRimMask;

            float3 lightKeyDir = normalize(float3(-0.44 + sin(time * 0.38) * 0.14 + safeTilt.x * 0.45, 0.72 - safeTilt.y * 0.38, 0.54));
            float3 lightRimDir = normalize(float3(0.56 + cos(time * 0.42) * 0.14 - safeTilt.x * 0.35, -0.44 - safeTilt.y * 0.30, 0.68));
            float3 halfKey = normalize(lightKeyDir + viewVec);
            float3 halfRim = normalize(lightRimDir + viewVec);

            float sharpExp = mix(96.0, 16.0, envRoughness);
            float broadExp = mix(20.0, 5.5, envRoughness);
            float ndhKey = max(dot(worldN, halfKey), 0.0001);
            float ndhRim = max(dot(worldN, halfRim), 0.0001);
            float specKey = pow(ndhKey, sharpExp) * (1.0 - envRoughness * 0.45) * 0.86 + pow(ndhKey, broadExp) * 0.16;
            float specRim = pow(ndhRim, sharpExp * 0.80) * (1.0 - envRoughness * 0.40) * 0.66 + pow(ndhRim, broadExp) * 0.14;

            float3 iridShift = float3(
                0.96 + 0.08 * sin((1.0 - ndv) * 6.0),
                0.97 + 0.06 * sin((1.0 - ndv) * 6.0 + 2.1),
                1.00 + 0.08 * sin((1.0 - ndv) * 6.0 + 4.2)
            );
            float bevelCrystalMask = clamp(0.18 + 0.82 * glassClarity, 0.18, 1.0);
            float3 cubemapGlass = envDome * (schlickFresnelRgb * 0.42 * envGain * glassClarity) * mix(float3(1.0), iridShift, clamp(dispScale * 0.32, 0.0, 0.58));
            float3 cubemapMetal = envBevel * (bevelMetalMask * bevelCrystalMask * (0.34 + 0.56 * schlickFresnelRgb) * envGain);
            float specInteriorWeight = 0.05 + 0.62 * glassClarity;
            float3 specularLight = (
                float3(1.00, 0.985, 0.965) * specKey +
                mix(float3(0.76, 0.92, 1.00), liveAccent, 0.38 * ambStr) * specRim
            ) * (0.18 * specInteriorWeight + 0.68 * schlickFresnel * bevelCrystalMask + 0.76 * bevelMetalMask * bevelCrystalMask) * specGain;

            float3 directionalRimTint = mix(
                float3(0.97, 0.985, 1.00),
                mix(float3(0.86, 0.94, 1.00), dynamicAmbient, 0.36 * ambStr),
                clamp(lowerGlassRim * 0.65, 0.0, 1.0)
            );
            float rimSweepPhase = angleAround - time * (1.5 + activeEnergy * 2.2 + morphGlow * 2.8);
            float bevelTravelGlint = pow(max(0.5 + 0.5 * cos(rimSweepPhase), 0.0001), 6.0) *
                (0.10 + 0.24 * activeEnergy + 0.28 * thinkWeight + 0.30 * morphGlow) * safeWaveVis;
            float outerFresnelBoost = dynFresnelRim.x * directionalRimMask;
            float innerDepthBoost = dynFresnelRim.y * (0.24 + 0.76 * directionalRimMask);
            float rimGain = rimStroke * (directionalRimMask * 0.62 + bevelTravelGlint * 0.52) +
                            (outerFresnelBoost * 0.74 + innerDepthBoost * 0.46) * clamp(0.45 + 0.52 * specGain, 0.45, 1.38);
            float3 chromaticRimEdge = float3(1.0);
            float3 rippleCaustic = float3(0.92, 0.96, 1.0) * (rippleGlint * 0.30);

            float3 litBody = mix(glassBody, glassBody * (0.97 + envDome * 0.24), clamp(envGain * 0.36 * glassClarity, 0.0, 0.42));
            float3 finalColor = litBody + cubemapGlass + cubemapMetal + specularLight + directionalRimTint * chromaticRimEdge * rimGain * 0.78 + rippleCaustic + float3(oledDither(fragCoord));
            finalColor = clamp(finalColor, 0.0, 1.0);

            // Live overlay transparency: pitch-black solid upper dome + crystal-clear lower glass + luminous Siri prism waves
            float volLum = clamp(max(volumetricLight.r, max(volumetricLight.g, volumetricLight.b)) * 1.35, 0.0, 0.95);
            float cubemapLum = clamp((schlickFresnel * 0.55 * envGain * glassClarity) + (specKey + specRim) * 0.42 * specGain * bevelCrystalMask, 0.0, 0.85);
            float bodyAlpha = 1.0;
            if (hasBackdrop < 0.5) {
                float dropletAlpha = mix(0.20, 0.97, darkMask);
                float panelAlpha = mix(0.36, 0.84, darkMask);
                float baseLiveAlpha = mix(panelAlpha, dropletAlpha, dropletWeight);
                float featureVisibility = clamp(baseLiveAlpha + volLum * 0.68 + rimGain * 0.56 + cubemapLum * 0.34 + rippleGlint * 0.22, 0.20, 0.98);
                bodyAlpha = featureVisibility;
            }

            // Seamless subpixel boundary AA blending into exterior shadow/caustic halo (zero seam!)
            float edgeFactor = 1.0 - smoothstep(-1.0, 1.0, dist);
            float bodyOutAlpha = edgeFactor * bodyAlpha;
            if (dist > -1.0) {
                float extDist = max(dist, 0.0);
                float causticHalo = exp(-extDist * 0.048) * belowMask *
                    (0.32 * dropletWeight + 0.14 * askBarWeight + 0.12 * expandedWeight + 0.20 * activeEnergy + 0.16 * morphGlow);
                float3 causticTint = mix(float3(0.76, 0.90, 1.0), dynamicAmbient, 0.58 * ambStr);
                float3 causticCore = mix(causticTint, float3(1.0, 0.99, 0.97), exp(-extDist * 0.11));
                float tightContact = exp(-extDist * 0.14) * mix(0.22, 0.30, clamp(stageProgress, 0.0, 1.0));
                float broadAmbient = exp(-extDist * 0.044) * mix(0.18, 0.28, clamp(stageProgress, 0.0, 1.0)) * (0.45 + 0.55 * belowMask);
                float shadowAlpha = clamp(tightContact + broadAmbient * (1.0 - belowMask * 0.45), 0.0, 0.46);
                float extAlpha = clamp(causticHalo + shadowAlpha, 0.0, 0.78);
                float3 extRgb = min(causticCore * causticHalo, float3(extAlpha));
                float3 blendedRgb = mix(extRgb, finalColor * bodyAlpha, edgeFactor);
                float blendedAlpha = mix(extAlpha, bodyAlpha, edgeFactor);
                return half4(half3(clamp(blendedRgb, 0.0, blendedAlpha)), half(blendedAlpha));
            }
            return half4(half3(finalColor * bodyOutAlpha), half(bodyOutAlpha));
        }
    """

    /**
     * Exact Copy-Pasted Reference Photo Wave Animator AGSL Shader.
     */
    const val PHOTO_WAVE_AGSL: String = """
        uniform shader photo;
        uniform float2 resolution;
        uniform float4 photoRect;
        uniform float time;
        uniform float audioLevel;
        uniform float opacity;
        uniform float3 ambientPrimary;
        uniform float3 ambientAccent;
        uniform float refractionIndex;
        uniform float dispersionIntensity;
        uniform float frostBlurIntensity;
        uniform float gaussianScatter;
        uniform float specularIntensity;
        uniform float envReflectionIntensity;
        uniform float2 envTilt;
        uniform float parallaxDepth;
        uniform float refractionIntensity;
        uniform float audioRefractionMultiplier;
        uniform float4 ripple0;
        uniform float4 ripple1;
        uniform float4 spec0;
        uniform float4 spec1;
        uniform float4 spec2;
        uniform float4 spec3;

        float photoDither(float2 fragCoord) {
            float n = fract(52.9829189 * fract(dot(fragCoord, float2(0.06711056, 0.00583715))));
            return (n - 0.5) / 255.0;
        }

        float3 evalPhoto(float2 uvPoint, float2 rectOrigin, float2 rectSize) {
            float2 px = clamp(rectOrigin + clamp(uvPoint, float2(0.001), float2(0.999)) * rectSize, float2(0.5), resolution - float2(0.5));
            return float3(photo.eval(px).rgb);
        }

        float evalPhotoCauchyIor(float nD, float cauchyB, float lambdaUm) {
            float invSqDelta = (1.0 / max(lambdaUm * lambdaUm, 0.05)) - 2.89660;
            return clamp(nD + cauchyB * invSqDelta, 1.00, 2.65);
        }

        float2 evalPhotoFresnelRim(
            float ndv,
            float ior,
            float dropR,
            float lowerCrystalMask,
            float bevelAlign
        ) {
            float c = clamp(ndv, 0.001, 1.0);
            float f0 = clamp(pow((ior - 1.0) / (ior + 1.0), 2.0), 0.020, 0.24);
            float schlick = f0 + (1.0 - f0) * pow(max(1.0 - c, 0.0001), 5.0);
            float sinTheta = sqrt(max(1.0 - c * c, 0.0));
            float innerDepthF = smoothstep(0.35, 1.00, sinTheta * (ior / 1.46));

            float outerBand = smoothstep(0.78, 0.96, dropR) * (1.0 - smoothstep(0.96, 1.03, dropR));
            float innerBand = smoothstep(0.56, 0.84, dropR) * (1.0 - smoothstep(0.84, 0.97, dropR)) * lowerCrystalMask;
            float angleSweep = 0.62 + 0.38 * clamp(bevelAlign, -0.35, 1.0);

            return float2(
                schlick * outerBand * angleSweep,
                innerDepthF * innerBand * angleSweep
            );
        }

        float2 photoHash21(float2 p) {
            float3 p3 = fract(float3(p.xyx) * float3(0.1031, 0.1030, 0.0973));
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.xx + p3.yz) * p3.zy);
        }

        float samplePhotoSpectrumBand(float u, float4 s0, float4 s1, float4 s2, float4 s3) {
            float idx = clamp(u, 0.0, 1.0) * 15.0;
            float4 w0 = max(1.0 - abs(float4(0.0, 1.0, 2.0, 3.0) - idx), 0.0);
            float4 w1 = max(1.0 - abs(float4(4.0, 5.0, 6.0, 7.0) - idx), 0.0);
            float4 w2 = max(1.0 - abs(float4(8.0, 9.0, 10.0, 11.0) - idx), 0.0);
            float4 w3 = max(1.0 - abs(float4(12.0, 13.0, 14.0, 15.0) - idx), 0.0);
            return dot(s0, w0) + dot(s1, w1) + dot(s2, w2) + dot(s3, w3);
        }

        float3 evalPhotoParticleField(
            float2 dp,
            float dropR,
            float t,
            float activity,
            float4 s0,
            float4 s1,
            float4 s2,
            float4 s3,
            float3 tint
        ) {
            float dropInside = 1.0 - smoothstep(0.86, 1.02, dropR);
            float bandEnv = smoothstep(-0.28, 0.08, dp.y) * (1.0 - smoothstep(0.55, 0.92, dp.y)) * dropInside;
            if (bandEnv <= 0.005) {
                return float3(0.0);
            }
            float uDir = clamp(dp.x * 0.48 + 0.50, 0.0, 1.0);
            float uFreq = mix(uDir, clamp(abs(dp.x) * 0.92, 0.0, 1.0), 0.20);
            float bandAmp = samplePhotoSpectrumBand(uFreq, s0, s1, s2, s3);

            float yRel = (dp.y - 0.22) / 0.42;
            float waveAmp = (0.06 + bandAmp * 0.40 + activity * 0.14) * smoothstep(0.96, 0.55, abs(dp.x));
            float waveY = sin(dp.x * (7.5 + uFreq * 10.0) - t * (3.1 + uFreq * 2.6)) * waveAmp;
            float dSpine = abs(yRel - waveY);
            float spine = exp(-dSpine / 0.052) * (0.24 + bandAmp * 0.90) + exp(-dSpine / 0.16) * (0.12 + bandAmp * 0.36);

            float3 cSpec = (uFreq < 0.5)
                ? mix(float3(1.00, 0.62, 0.22), float3(0.28, 0.92, 1.00), uFreq * 2.0)
                : mix(float3(0.28, 0.92, 1.00), float3(0.95, 0.44, 0.88), (uFreq - 0.5) * 2.0);
            float3 colWave = mix(cSpec, tint, 0.22);

            float3 pAccum = colWave * spine * 0.52;
            for (int layer = 0; layer < 2; layer++) {
                float fl = float(layer);
                float cols = 16.0 + fl * 10.0;
                float rows = 2.0 + fl;
                float2 gUv = float2(dp.x * cols * 0.5 + cols * 0.5, (yRel + 0.80) * 0.55 * rows);
                float2 cid = floor(gUv);
                float2 cloc = fract(gUv) - float2(0.5);
                for (int ox = -1; ox <= 1; ox++) {
                    float2 nid = cid + float2(float(ox), 0.0);
                    float cellU = clamp((nid.x + 0.5) / cols, 0.0, 1.0);
                    float cellBand = samplePhotoSpectrumBand(mix(cellU, abs(cellU * 2.0 - 1.0), 0.20), s0, s1, s2, s3);
                    if (cellBand + activity * 0.25 <= 0.02) {
                        continue;
                    }
                    float2 rnd = photoHash21(nid + float2(fl * 13.7, fl * 7.3));
                    float2 jit = float2(
                        (rnd.x - 0.5) * 0.54 + sin(t * (2.0 + rnd.x * 2.6) + rnd.y * 6.283) * 0.15,
                        (rnd.y - 0.5) * 0.50 + cos(t * (1.8 + rnd.y * 2.2) + rnd.x * 6.283) * (0.14 + cellBand * 0.34)
                    );
                    float2 diff = cloc - float2(float(ox), 0.0) - jit;
                    float distSq = dot(diff, diff);
                    if (distSq >= 0.42) {
                        continue;
                    }
                    float pRad = 0.082 + cellBand * 0.13 + activity * 0.04;
                    float spark = exp(-distSq / max(pRad * pRad, 0.004));
                    float3 pTint = mix(float3(0.28, 0.92, 1.00), float3(1.00, 0.48, 0.82), cellU);
                    pAccum += mix(pTint, float3(1.0), 0.45) * spark * (0.20 + cellBand * 1.10) * (1.0 - fl * 0.25);
                }
            }
            return pAccum * bandEnv * (0.12 + activity * 0.92);
        }

        float4 evalPhotoTouchRipple(float2 fragCoord, float4 rp, float2 res) {
            if (rp.w <= 0.005 || rp.z <= 0.0 || rp.z >= 1.0) {
                return float4(0.0);
            }
            float2 delta = fragCoord - rp.xy;
            float dist = length(delta);
            float2 dir = (dist > 0.5) ? (delta / dist) : float2(0.0, 0.0);
            float maxR = max(max(res.x, res.y) * 0.88, 360.0);
            float waveR = rp.z * maxR;
            float band = max(28.0, min(res.x, res.y) * 0.14);
            float d = (dist - waveR) / band;
            float env = exp(-(d * d) * 1.85) * (1.0 - smoothstep(0.52, 1.0, rp.z)) * rp.w;
            float slope = cos(d * 4.4) * env;
            float ca = abs(sin(d * 4.4)) * env;
            float glint = pow(max(sin(d * 4.4 + 0.55), 0.0), 2.6) * env;
            return float4(dir.x * slope * 26.0, dir.y * slope * 26.0, ca, glint);
        }

        float3 samplePhotoEnvCubemap(float3 dir, float roughness, float3 ambPrimary, float3 ambAccent) {
            float3 d = normalize(dir);
            float3 ad = abs(d);
            float rough = clamp(roughness, 0.02, 0.95);
            float blurW = mix(0.032, 0.38, rough);
            float hdrDamp = 1.0 - rough * 0.50;

            float2 faceUv;
            float faceTag = 0.0;
            if (ad.y >= ad.x && ad.y >= ad.z) {
                faceUv = d.xz / max(ad.y, 0.0001);
                faceTag = (d.y >= 0.0) ? 1.0 : -1.0;
            } else {
                faceUv = float2((ad.x >= ad.z ? d.z : d.x) / max(max(ad.x, ad.z), 0.0001), d.y / max(max(ad.x, ad.z), 0.0001));
                faceTag = 0.0;
            }

            float elev = clamp(d.y, -1.0, 1.0);
            float3 skyCol = mix(float3(0.24, 0.32, 0.44), ambAccent * 0.55 + float3(0.20), 0.45);
            float3 floorCol = mix(float3(0.03, 0.035, 0.05), ambPrimary * 0.16, 0.40);
            float3 envCol = mix(floorCol, skyCol, smoothstep(-blurW, blurW, elev));

            float horizonBand = exp(-abs(elev) / mix(0.05, 0.22, rough)) * hdrDamp;
            envCol += mix(float3(0.94, 0.97, 1.0), ambAccent, 0.22) * horizonBand * 0.65;

            if (faceTag > 0.5) {
                float strip1 = exp(-pow(abs(abs(faceUv.x) - 0.36) / mix(0.11, 0.34, rough), 2.0));
                float stripLen = smoothstep(0.95 + blurW, 0.55 - blurW * 0.4, abs(faceUv.y));
                envCol += float3(1.16, 1.12, 1.05) * strip1 * stripLen * hdrDamp;
            } else if (faceTag == 0.0) {
                float sideStrip = exp(-pow(abs(abs(faceUv.x) - 0.42) / mix(0.12, 0.36, rough), 2.0));
                envCol += mix(float3(0.80, 0.92, 1.0), ambAccent, 0.35) * sideStrip * smoothstep(-0.2, 0.7, faceUv.y) * 0.46 * hdrDamp;
            }
            return clamp(envCol, 0.0, 1.6);
        }

        half4 main(float2 fragCoord) {
            float2 safePhotoSize = max(photoRect.zw, float2(1.0));
            float2 uv = (fragCoord - photoRect.xy) / safePhotoSize;

            float2 dropCenter = float2(0.500, 0.366);
            float2 dropRadii = float2(0.141, 0.183);
            float2 dp = (uv - dropCenter) / dropRadii;
            float dropR = length(dp);

            float waveBandMask = smoothstep(-0.34, -0.10, dp.y) * (1.0 - smoothstep(0.14, 0.36, dp.y));
            float radialMask = smoothstep(1.0, 0.72, dropR);
            float refrScale = clamp(refractionIntensity, 0.0, 2.5);
            float audioRefrGain = clamp(audioRefractionMultiplier, 0.0, 2.5);
            float audioRefrEnergy = clamp(audioLevel * audioRefrGain, 0.0, 1.85);
            float energy = clamp(0.45 + audioRefrEnergy * 0.95, 0.45, 1.75);

            float bendGain = clamp(((refractionIndex - 1.0) / 0.46) * refrScale, 0.0, 3.2);
            float dispScale = clamp(dispersionIntensity, 0.0, 3.5);
            float lensWarp = ((bendGain - 1.0) * 0.032 * refrScale + (refrScale - 1.0) * 0.016 + audioRefrEnergy * 0.018 * refrScale) *
                smoothstep(1.02, 0.18, dropR) * (1.0 - smoothstep(1.0, 1.06, dropR));
            float2 warpDelta = dp * lensWarp * dropRadii;

            float rippleX = (sin(dp.x * 5.4 - time * 2.2) * 0.0044 + cos(dp.y * 9.0 + time * 1.9) * 0.0022) * waveBandMask * radialMask * energy;
            float rippleY = (sin(dp.x * 4.8 - time * 2.5) * 0.0115 + cos(dp.x * 7.6 + time * 1.8) * 0.0068) * waveBandMask * radialMask * energy;

            float rimMask = smoothstep(0.78, 0.95, dropR) * (1.0 - smoothstep(0.95, 1.03, dropR)) * smoothstep(-0.1, 0.55, dp.y);
            float rimShift = sin(atan(dp.y, dp.x) * 4.0 - time * 2.0) * 0.0018 * rimMask * energy;

            float2 safeTilt = clamp(envTilt, float2(-1.0), float2(1.0));
            float parallaxScale = clamp(parallaxDepth, 0.0, 2.5);
            float2 parallaxUvShift = float2(-safeTilt.x, safeTilt.y) *
                (16.0 * parallaxScale * (0.65 + 0.35 * bendGain) * smoothstep(1.04, 0.25, dropR)) / safePhotoSize;

            float4 touchRp = evalPhotoTouchRipple(fragCoord, ripple0, resolution) +
                             evalPhotoTouchRipple(fragCoord, ripple1, resolution);
            float2 touchUvShift = (touchRp.xy * (0.72 + 0.35 * bendGain)) / safePhotoSize;
            float touchCa = clamp(touchRp.z, 0.0, 1.5);
            float touchGlint = clamp(touchRp.w, 0.0, 1.2);

            float2 sampleUv = clamp(uv + warpDelta + float2(rippleX + rimShift, rippleY) + touchUvShift + parallaxUvShift, float2(0.001), float2(0.999));
            float nCenter = clamp(refractionIndex, 1.0, 2.4);
            float effectiveDisp = dispScale + touchCa * 0.95;
            float3 baseColor;
            if ((dropR > 1.06 || effectiveDisp < 0.025) && touchCa < 0.015) {
                baseColor = evalPhoto(sampleUv, photoRect.xy, safePhotoSize);
            } else {
                float edgeMask = (dropR <= 1.06)
                    ? smoothstep(1.05, 0.30, dropR) * (0.28 + 1.45 * smoothstep(0.45, 0.96, dropR) * (1.0 - smoothstep(0.96, 1.05, dropR)))
                    : 0.0;
                float iorScaling = 0.65 + 0.35 * (max(nCenter - 1.0, 0.08) / 0.46);
                float cauchyB = 0.0165 * effectiveDisp * iorScaling;
                float2 radialDir = (dropR > 0.001) ? (dp / dropR) : float2(0.0);
                float2 domeCaVec = radialDir * dropRadii * (0.0115 * edgeMask);
                float2 touchDir = (length(touchRp.xy) > 0.01) ? normalize(touchRp.xy) : float2(0.707, 0.707);
                float2 rippleCaVec = (touchDir * touchCa * 9.5) / safePhotoSize;

                float n0 = evalPhotoCauchyIor(nCenter, cauchyB, 0.656);
                float n1 = evalPhotoCauchyIor(nCenter, cauchyB, 0.610);
                float n2 = evalPhotoCauchyIor(nCenter, cauchyB, 0.570);
                float n3 = evalPhotoCauchyIor(nCenter, cauchyB, 0.532);
                float n4 = evalPhotoCauchyIor(nCenter, cauchyB, 0.486);
                float n5 = evalPhotoCauchyIor(nCenter, cauchyB, 0.450);
                float n6 = evalPhotoCauchyIor(nCenter, cauchyB, 0.415);

                float2 dispDeltaVec = domeCaVec + rippleCaVec;
                // Normalized Cauchy wavelength deflection relative to helium d-line (negative for red, positive for blue/violet)
                float d0 = clamp((n0 - nCenter) * 18.0, -1.5, 2.5);
                float d1 = clamp((n1 - nCenter) * 18.0, -1.5, 2.5);
                float d2 = clamp((n2 - nCenter) * 18.0, -1.5, 2.5);
                float d3 = clamp((n3 - nCenter) * 18.0, -1.5, 2.5);
                float d4 = clamp((n4 - nCenter) * 18.0, -1.5, 2.5);
                float d5 = clamp((n5 - nCenter) * 18.0, -1.5, 2.5);
                float d6 = clamp((n6 - nCenter) * 18.0, -1.5, 2.5);

                float3 p0 = evalPhoto(sampleUv + dispDeltaVec * d0, photoRect.xy, safePhotoSize);
                float3 p1 = evalPhoto(sampleUv + dispDeltaVec * d1, photoRect.xy, safePhotoSize);
                float3 p2 = evalPhoto(sampleUv + dispDeltaVec * d2, photoRect.xy, safePhotoSize);
                float3 p3 = evalPhoto(sampleUv + dispDeltaVec * d3, photoRect.xy, safePhotoSize);
                float3 p4 = evalPhoto(sampleUv + dispDeltaVec * d4, photoRect.xy, safePhotoSize);
                float3 p5 = evalPhoto(sampleUv + dispDeltaVec * d5, photoRect.xy, safePhotoSize);
                float3 p6 = evalPhoto(sampleUv + dispDeltaVec * d6, photoRect.xy, safePhotoSize);

                float rCh = p0.r * 0.42 + p1.r * 0.38 + p2.r * 0.16 + p6.r * 0.04;
                float gCh = p1.g * 0.14 + p2.g * 0.30 + p3.g * 0.36 + p4.g * 0.16 + p5.g * 0.04;
                float bCh = p3.b * 0.06 + p4.b * 0.26 + p5.b * 0.40 + p6.b * 0.28;
                baseColor = float3(rCh, gCh, bCh);
            }

            float frostInput = clamp(frostBlurIntensity, 0.0, 1.0);
            float scatterPx = clamp(gaussianScatter, 0.0, 24.0);
            float lowerGlassMask = smoothstep(1.02, 0.78, dropR) * smoothstep(-0.08, 0.26, dp.y);
            float photoFrostFactor = clamp(lowerGlassMask * frostInput * 0.85, 0.0, 0.85) * smoothstep(0.0, 0.06, frostInput);
            if (photoFrostFactor > 0.01) {
                float effectiveSigma = scatterPx * (0.45 + 0.85 * frostInput);
                if (effectiveSigma > 0.15) {
                    float angle = fract(52.9829189 * fract(dot(fragCoord, float2(0.06711056, 0.00583715)))) * 1.570796;
                    float2 uvStep = float2(effectiveSigma / safePhotoSize.x, effectiveSigma / safePhotoSize.y);
                    float cA = cos(angle);
                    float sA = sin(angle);
                    float3 blurCol = baseColor * 0.28 +
                        evalPhoto(sampleUv + float2(cA, sA) * uvStep, photoRect.xy, safePhotoSize) * 0.18 +
                        evalPhoto(sampleUv - float2(cA, sA) * uvStep, photoRect.xy, safePhotoSize) * 0.18 +
                        evalPhoto(sampleUv + float2(-sA, cA) * uvStep, photoRect.xy, safePhotoSize) * 0.18 +
                        evalPhoto(sampleUv - float2(-sA, cA) * uvStep, photoRect.xy, safePhotoSize) * 0.18;
                    baseColor = mix(baseColor, blurCol + float3(0.018, 0.020, 0.026) * photoFrostFactor, photoFrostFactor);
                }
            }

            // Background pixels outside the droplet dome only need crisp photo sampling + optional touch ripple glint
            float a = clamp(opacity, 0.0, 1.0);
            if (dropR > 1.06) {
                float3 touchGlintOnly = (touchGlint > 0.005)
                    ? mix(float3(0.88, 0.97, 1.0), ambientAccent, 0.42) * (touchGlint * 0.28)
                    : float3(0.0);
                float3 bgRgb = clamp(baseColor + touchGlintOnly + float3(photoDither(fragCoord)), 0.0, 1.0);
                return half4(half3(bgRgb * a), half(a));
            }

            // Real-time ambient tint sampled smoothly around the droplet edges
            float3 wallSampleL = float3(photo.eval(clamp(photoRect.xy + float2(0.28, 0.40) * safePhotoSize, float2(0.5), resolution - float2(0.5))).rgb);
            float3 wallSampleR = float3(photo.eval(clamp(photoRect.xy + float2(0.72, 0.40) * safePhotoSize, float2(0.5), resolution - float2(0.5))).rgb);
            float3 liveWallpaperTint = mix((wallSampleL + wallSampleR) * 0.5, mix(ambientPrimary, ambientAccent, 0.5 + 0.5 * sin(time * 0.55 + dp.x)), 0.45);

            float2 dpWave = dp - safeTilt * float2(0.11, -0.07) * parallaxScale;
            float bandEnv = smoothstep(0.98, 0.15, abs(dp.x)) * waveBandMask * radialMask;
            float arcCenter = -0.02 + 0.13 * (dpWave.x * dpWave.x);

            float yAmber  = arcCenter - 0.046 + sin(dpWave.x * 4.6 - time * 2.4) * (0.032 * energy) + cos(dpWave.x * 7.2 + time * 1.7) * (0.009 * energy);
            float yWhite  = arcCenter         + cos(dpWave.x * 5.8 + time * 2.0) * (0.026 * energy) + sin(dpWave.x * 8.4 - time * 1.9) * (0.008 * energy);
            float yCyan   = arcCenter + 0.048 + sin(dpWave.x * 5.2 - time * 2.7 + 1.4) * (0.034 * energy) + cos(dpWave.x * 7.8 + time * 2.1) * (0.009 * energy);
            float yCobalt = arcCenter + 0.096 + cos(dpWave.x * 4.2 + time * 2.1 + 2.6) * (0.028 * energy) + sin(dpWave.x * 6.6 - time * 1.6) * (0.008 * energy);

            float gAmber  = exp(-abs(dpWave.y - yAmber)  / 0.036) * bandEnv;
            float gWhite  = exp(-abs(dpWave.y - yWhite)  / 0.026) * bandEnv;
            float gWhiteCore = exp(-abs(dpWave.y - yWhite) / 0.012) * bandEnv;
            float gCyan   = exp(-abs(dpWave.y - yCyan)   / 0.038) * bandEnv;
            float gCobalt = exp(-abs(dpWave.y - yCobalt) / 0.042) * bandEnv;

            float sweep = 0.72 + 0.28 * sin(dpWave.x * 3.8 - time * 2.8);
            float waveDispGain = 0.28 + 0.72 * clamp(dispScale, 0.0, 2.2);
            float3 animatedWaves = ((float3(1.00, 0.60, 0.20) * gAmber  * 0.38) +
                                    (float3(1.00, 0.99, 0.97) * (gWhite * 0.42 + gWhiteCore * 0.30)) +
                                    (float3(0.26, 0.86, 1.00) * gCyan   * 0.40) +
                                    (float3(0.22, 0.48, 1.00) * gCobalt * 0.32)) * waveDispGain;

            float rimGlint = pow(max(0.5 + 0.5 * sin(dp.x * 3.0 - time * 2.4), 0.0001), 4.0) * rimMask * (0.42 + 0.38 * audioLevel);
            float3 dynamicRimColor = mix(float3(0.95, 0.98, 1.0), liveWallpaperTint, 0.46);

            // Real-Time 3D Cubemap & Specular Pass on the Droplet Dome & Metallic Rim
            float domeMask = smoothstep(1.03, 0.88, dropR);
            float2 domeNxy = dp * smoothstep(0.25, 0.98, dropR) * 0.84 + touchRp.xy * 0.012;
            float domeNz = sqrt(max(1.0 - dot(domeNxy, domeNxy), 0.08));
            float3 worldN = normalize(float3(domeNxy.x, -domeNxy.y, domeNz));
            float viewTiltWeight = 0.34 + 0.12 * parallaxScale;
            float3 viewVec = normalize(float3(-dp.x * 0.22 + safeTilt.x * viewTiltWeight, dp.y * 0.18 - safeTilt.y * viewTiltWeight, 1.0));
            float3 reflDir = reflect(-viewVec, worldN);

            float specGain = clamp(specularIntensity, 0.0, 2.5);
            float envGain = clamp(envReflectionIntensity, 0.0, 2.5);
            float envRoughness = clamp(frostBlurIntensity * 0.65, 0.04, 0.88);
            float3 envCol = samplePhotoEnvCubemap(reflDir, envRoughness, ambientPrimary, ambientAccent);

            float ndv = clamp(dot(worldN, viewVec), 0.001, 1.0);
            float f0Glass = clamp(pow((refractionIndex - 1.0) / (refractionIndex + 1.0), 2.0), 0.025, 0.18);
            float schlickFresnel = f0Glass + (1.0 - f0Glass) * pow(max(1.0 - ndv, 0.0001), 5.0);

            float3 lightKeyDir = normalize(float3(-0.44 + sin(time * 0.42) * 0.18 + safeTilt.x * 0.45, 0.72 - safeTilt.y * 0.38, 0.54));
            float3 lightRimDir = normalize(float3(0.56 + cos(time * 0.48) * 0.16 - safeTilt.x * 0.35, -0.44 - safeTilt.y * 0.30, 0.68));
            float3 halfKey = normalize(lightKeyDir + viewVec);
            float3 halfRim = normalize(lightRimDir + viewVec);
            float sharpExp = mix(112.0, 14.0, envRoughness);
            float specKey = pow(max(dot(worldN, halfKey), 0.0001), sharpExp) * (1.0 - envRoughness * 0.45);
            float specRim = pow(max(dot(worldN, halfRim), 0.0001), sharpExp * 0.82) * (1.0 - envRoughness * 0.40);

            float lowerCrystalMask = smoothstep(-0.22, 0.35, dp.y);
            float viewHorizLen = length(viewVec.xy);
            float2 viewHorizDir = (viewHorizLen > 0.001) ? (viewVec.xy / viewHorizLen) : float2(0.0, 0.0);
            float bevelAlign = -dot(normalize(worldN.xy + float2(0.0001)), viewHorizDir) * clamp(viewHorizLen * 2.4, 0.0, 1.0);
            float2 photoDynRim = evalPhotoFresnelRim(ndv, nCenter, dropR, lowerCrystalMask, bevelAlign);

            float3 envOverlay = envCol * domeMask * (schlickFresnel * 0.46 * lowerCrystalMask + rimMask * 0.44) * envGain;
            float3 specOverlay = (
                float3(1.00, 0.98, 0.95) * specKey * 0.95 +
                mix(float3(0.76, 0.93, 1.00), liveWallpaperTint, 0.35) * specRim * 0.75
            ) * domeMask * (0.20 * lowerCrystalMask + 0.72 * schlickFresnel * lowerCrystalMask + 0.92 * rimMask) * specGain;

            float3 photoFresnelRimCol = mix(float3(0.92, 0.96, 1.00), liveWallpaperTint, 0.35) *
                (photoDynRim.x * (0.25 + 0.75 * lowerCrystalMask) * 0.62 + photoDynRim.y * 0.42) *
                clamp(0.45 + 0.55 * specGain, 0.45, 1.45);

            float avgPhotoSpec = dot(spec0 + spec1 + spec2 + spec3, float4(0.0625));
            float photoParticleActivity = clamp(max(audioLevel * 0.95, avgPhotoSpec * 1.75) * (0.20 + 0.80 * audioRefrGain), 0.0, 1.40);
            float3 photoParticles = float3(0.0);
            if (photoParticleActivity > 0.015) {
                photoParticles = evalPhotoParticleField(
                    dp,
                    dropR,
                    time,
                    photoParticleActivity,
                    spec0,
                    spec1,
                    spec2,
                    spec3,
                    liveWallpaperTint
                ) * 0.0;
            }

            float3 touchGlintCol = float3(0.92, 0.96, 1.0) * (touchGlint * 0.24);
            float3 outRgb = clamp(baseColor + photoParticles + float3(0.96, 0.98, 1.0) * rimGlint + envOverlay + specOverlay + photoFresnelRimCol + touchGlintCol + float3(photoDither(fragCoord)), 0.0, 1.0);
            return half4(half3(outRgb * a), half(a));
        }
    """

    @Volatile
    private var sharedRefBitmap: Bitmap? = null

    fun peekSharedRefPhoto(): Bitmap? =
        sharedRefBitmap?.takeIf { !it.isRecycled }

    fun getOrLoadSharedRefPhoto(context: Context): Bitmap? {
        val existing = sharedRefBitmap
        if (existing != null && !existing.isRecycled) return existing
        return synchronized(this) {
            val cached = sharedRefBitmap
            if (cached != null && !cached.isRecycled) {
                cached
            } else {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeResource(context.resources, R.drawable.ref_liquid_glass_lockscreen, boundsOpts)
                val maxDim = RenderPerfProfile.maxRefPhotoDimensionPx
                var sample = 1
                while (boundsOpts.outWidth / sample > maxDim) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inScaled = false
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeResource(context.resources, R.drawable.ref_liquid_glass_lockscreen, decodeOpts)
                    ?.also { sharedRefBitmap = it }
            }
        }
    }

    /**
     * Zero-loop, single-pass Liquid Glass AGSL shader tuned for Qualcomm Snapdragon 888 (Adreno 660),
     * MediaTek Dimensity 1200 (Mali-G77 MC9), and Xiaomi HyperOS 1 SkSL drivers.
     * Declares the exact same uniform signature as [AGSL_SOURCE] so controllers bind seamlessly
     * while eliminating multi-tap dispersion/blur loops that can cause GPU watchdog resets or crashes.
     */
    const val AGSL_LIGHTWEIGHT_SOURCE: String = """
        uniform shader backdrop;
        uniform shader refPhoto;
        uniform float2 refPhotoSize;
        uniform float hasRefPhoto;
        uniform float2 resolution;
        uniform float2 cardCenter;
        uniform float2 cardHalfSize;
        uniform float cornerRadius;
        uniform float stageProgress;
        uniform float morphEnergy;
        uniform float voiceEnergy;
        uniform float stateMode;
        uniform float time;
        uniform float audioLevel;
        uniform float hasBackdrop;
        uniform float3 ambientPrimary;
        uniform float3 ambientAccent;
        uniform float ambientStrength;
        uniform float waveVisibility;
        uniform float refractionIndex;
        uniform float dispersionIntensity;
        uniform float frostBlurIntensity;
        uniform float gaussianScatter;
        uniform float specularIntensity;
        uniform float envReflectionIntensity;
        uniform float2 envTilt;
        uniform float parallaxDepth;
        uniform float refractionIntensity;
        uniform float audioRefractionMultiplier;
        uniform float4 ripple0;
        uniform float4 ripple1;
        uniform float4 spec0;
        uniform float4 spec1;
        uniform float4 spec2;
        uniform float4 spec3;

        float sdRoundedBoxFast(float2 p, float2 b, float r) {
            float cr = clamp(r, 1.0, min(b.x, b.y));
            float2 q = abs(p) - b + float2(cr);
            return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - cr;
        }

        float2 gradRoundedBoxFast(float2 p, float2 b, float r) {
            float e = 1.5;
            float dx = sdRoundedBoxFast(p + float2(e, 0.0), b, r) - sdRoundedBoxFast(p - float2(e, 0.0), b, r);
            float dy = sdRoundedBoxFast(p + float2(0.0, e), b, r) - sdRoundedBoxFast(p - float2(0.0, e), b, r);
            float2 g = float2(dx, dy);
            float len = length(g);
            return len > 0.0001 ? g / len : float2(0.0, -1.0);
        }

        float evalCauchyIorFast(float nD, float disp, float lambdaUm) {
            float B = 0.0155 * disp * (0.65 + 0.35 * (max(nD - 1.0, 0.08) / 0.46));
            float invL2 = 1.0 / (lambdaUm * lambdaUm);
            return clamp(nD + B * (invL2 - 2.89660), 1.0, 2.55);
        }

        float2 snellShiftFast(float3 normal, float ior, float thicknessPx) {
            float3 refracted = refract(float3(0.0, 0.0, -1.0), normal, 1.0 / max(ior, 1.0));
            return (refracted.xy / max(-refracted.z, 0.24)) * thicknessPx;
        }

        float schlickFresnelFast(float ndv, float ior) {
            float r0 = (ior - 1.0) / (ior + 1.0);
            float f0 = r0 * r0;
            float c = clamp(1.0 - ndv, 0.0, 1.0);
            float c2 = c * c;
            return f0 + (1.0 - f0) * (c2 * c2 * c);
        }

        float2 evalRippleFast(float2 coord, float4 rip, float strength) {
            if (rip.z <= 0.001 || rip.w <= 0.001) {
                return float2(0.0);
            }
            float2 d = coord - rip.xy;
            float dist = length(d);
            float ringDist = dist - rip.z * 300.0;
            float envelope = exp(-(ringDist * ringDist) / 1800.0) * rip.w;
            float wave = sin(ringDist * 0.14 - rip.z * 10.0) * envelope;
            float2 dir = dist > 0.5 ? (d / dist) : float2(0.0, 1.0);
            return dir * wave * 12.0 * strength;
        }

        half4 main(float2 fragCoord) {
            float2 p = fragCoord - cardCenter;
            float r = min(cornerRadius, min(cardHalfSize.x, cardHalfSize.y));
            float d = sdRoundedBoxFast(p, cardHalfSize, r);

            float2 normP = p / max(cardHalfSize, float2(1.0));
            float activeEnergy = clamp(max(voiceEnergy, audioLevel * 1.15), 0.0, 1.0);
            float morphGlow = clamp(morphEnergy, 0.0, 1.0);
            float dropletWeight = 1.0 - smoothstep(0.05, 0.45, stageProgress);
            float askWeight = smoothstep(0.08, 0.46, stageProgress) * (1.0 - smoothstep(0.55, 0.92, stageProgress));
            float expWeight = smoothstep(0.55, 0.94, stageProgress);
            float belowMask = smoothstep(-0.15, 0.95, normP.y);

            // Layer 2: Soft realistic ambient contact shadow + subtle optical caustic spill (zero rainbow ring)
            if (d > 1.0) {
                float causticHalo = exp(-d * 0.052) * belowMask * (0.20 * dropletWeight + 0.10 * askWeight + 0.08 * expWeight + 0.14 * activeEnergy + 0.10 * morphGlow);
                float3 causticTint = mix(float3(0.78, 0.90, 1.00), ambientAccent, 0.35 * clamp(ambientStrength, 0.0, 1.0));
                float tightContact = exp(-d * 0.14) * mix(0.20, 0.28, clamp(stageProgress, 0.0, 1.0));
                float broadShadow = exp(-d * 0.046) * mix(0.16, 0.26, clamp(stageProgress, 0.0, 1.0)) * (0.45 + 0.55 * belowMask);
                float shadow = clamp(tightContact + broadShadow * (1.0 - belowMask * 0.45), 0.0, 0.44);
                float outAlpha = clamp(shadow + causticHalo, 0.0, 0.76);
                float3 outRgb = min(causticTint * causticHalo * 0.82, float3(outAlpha));
                return half4(half3(outRgb), half(outAlpha));
            }

            float insideDepth = max(-d, 0.0);
            float minAxis = max(min(cardHalfSize.x, cardHalfSize.y), 12.0);
            float rimWidth = clamp(minAxis * 0.48, 18.0, 44.0);
            float edgeRatio = clamp(1.0 - insideDepth / rimWidth, 0.0, 1.0);
            float meniscusSlope = edgeRatio * edgeRatio;

            float safeWaveVis = clamp(waveVisibility, 0.0, 1.0);
            float avgSpec = dot(spec0 + spec1 + spec2 + spec3, float4(0.0625));
            float fluidDrive = clamp(max(activeEnergy, avgSpec * 1.40), 0.0, 1.20) * safeWaveVis;

            // Curved convex optical lens normal with subtle organic fluid distortion when voice is active
            float2 outNormal2D = gradRoundedBoxFast(p, cardHalfSize, r);
            float2 tiltClamped = clamp(envTilt, float2(-1.0), float2(1.0));
            float fluidBend = sin(time * 2.2 + normP.x * 2.6 - normP.y * 2.1) * (0.015 + fluidDrive * 0.068) * safeWaveVis;
            float2 normalXY = outNormal2D * (0.14 + 0.78 * meniscusSlope + fluidBend) + normP * 0.18;
            float nxyLen = length(normalXY);
            if (nxyLen > 0.94) {
                normalXY = (normalXY / nxyLen) * 0.94;
            }
            float3 surfNormal = normalize(float3(normalXY, sqrt(max(1.0 - dot(normalXY, normalXY), 0.05))));

            float baseIor = clamp(refractionIndex, 1.0, 2.2);
            float disp = clamp(dispersionIntensity, 0.0, 2.2);
            float refrScale = clamp(refractionIntensity, 0.0, 1.8);
            float thicknessPx = (14.0 + 16.0 * edgeRatio) * refrScale;
            float2 parallaxShift = tiltClamped * (9.0 * clamp(parallaxDepth, 0.0, 1.5)) * (0.45 + 0.55 * refrScale);
            float2 rippleShift = evalRippleFast(fragCoord, ripple0, 0.55 + 0.30 * refrScale) +
                                 evalRippleFast(fragCoord, ripple1, 0.55 + 0.30 * refrScale);
            float2 lensWrapShift = -outNormal2D * (edgeRatio * edgeRatio * mix(16.0, 9.0, clamp(stageProgress, 0.0, 1.0)) * refrScale);

            float2 shiftR = snellShiftFast(surfNormal, evalCauchyIorFast(baseIor, disp, 0.656), thicknessPx) + lensWrapShift + parallaxShift + rippleShift;
            float2 shiftG = snellShiftFast(surfNormal, evalCauchyIorFast(baseIor, disp, 0.532), thicknessPx) + lensWrapShift + parallaxShift + rippleShift;
            float2 shiftB = snellShiftFast(surfNormal, evalCauchyIorFast(baseIor, disp, 0.450), thicknessPx) + lensWrapShift + parallaxShift + rippleShift;

            float3 bg;
            if (hasBackdrop > 0.5) {
                float2 resMax = max(resolution - float2(0.5), float2(1.0));
                float2 spectralSplit = outNormal2D * (disp * (edgeRatio * 1.65 + activeEnergy * 0.25) * refrScale);
                float2 cR = clamp(fragCoord + shiftR - spectralSplit * 0.42, float2(0.5), resMax);
                float2 cG = clamp(fragCoord + shiftG, float2(0.5), resMax);
                float2 cB = clamp(fragCoord + shiftB + spectralSplit * 0.45, float2(0.5), resMax);
                bg = float3(
                    float(backdrop.eval(cR).r),
                    float(backdrop.eval(cG).g),
                    float(backdrop.eval(cB).b)
                );
            } else {
                float gradY = clamp(normP.y * 0.5 + 0.5, 0.0, 1.0);
                bg = mix(float3(0.012, 0.015, 0.022), float3(0.055, 0.068, 0.095), gradY);
            }

            // Physical Schlick Fresnel grazing reflectance
            float ndv = clamp(surfNormal.z, 0.03, 1.0);
            float fresnel = schlickFresnelFast(ndv, baseIor);

            // Pitch-black Dynamic Island upper dome melting smoothly into crystal-clear refractive lower glass
            float horizonCurve = -0.04 + 0.15 * (normP.x * normP.x);
            float dropletDark = smoothstep(0.24, -0.22, normP.y - horizonCurve) * 0.95 + 0.04;
            float askDark = mix(0.84, 0.24, smoothstep(-0.34, 0.72, normP.y));
            float expDark = mix(0.86, 0.34, smoothstep(-0.26, 0.86, normP.y));
            float darkMask = clamp(dropletWeight * dropletDark + askWeight * askDark + expWeight * expDark, 0.0, 0.98);
            float ambStr = clamp(ambientStrength, 0.0, 1.0);
            float3 obsidianBlack = mix(float3(0.005, 0.007, 0.011), ambientPrimary * 0.018 + ambientAccent * 0.014, 0.16 * ambStr * (1.0 - dropletWeight * 0.72));
            float3 col = mix(bg, obsidianBlack, darkMask);

            // Physical 3D curved glass inner bevel ring in the clear lower lens
            float lowerCrystalZone = clamp(1.0 - darkMask * 0.92, 0.06, 1.0);
            float innerWallShadow = exp(-pow((insideDepth - 3.4) / 3.2, 2.0)) * 0.14 * lowerCrystalZone;
            float innerCausticRing = exp(-pow((insideDepth - 8.0) / 5.0, 2.0)) * lowerCrystalZone;
            col *= (1.0 - innerWallShadow);
            col += mix(float3(0.86, 0.94, 1.00), ambientAccent, 0.30 * ambStr) * innerCausticRing * 0.10;

            // Iconic curved Siri rainbow prism wave (orange -> gold -> pure white -> cyan -> cobalt -> violet, zero loops!)
            float listenW = clamp(1.0 - abs(stateMode - 1.0), 0.0, 1.0);
            float thinkW  = clamp(1.0 - abs(stateMode - 2.0), 0.0, 1.0);
            float speakW  = clamp(1.0 - abs(stateMode - 3.0), 0.0, 1.0);
            float bevelBand = exp(-insideDepth / mix(24.0, 32.0, clamp(stageProgress, 0.0, 1.0)));
            float angleAround = atan(normP.y, normP.x);

            float lowSpec = (spec0.x + spec0.y + spec0.z + spec0.w) * 0.25;
            float midSpec = (spec1.x + spec1.y + spec2.x + spec2.y) * 0.25;
            float highSpec = (spec2.z + spec2.w + spec3.x + spec3.y) * 0.25;

            float waveEnergy = clamp(0.58 + activeEnergy * 1.35 + avgSpec * 1.10 + morphGlow * 0.65, 0.58, 2.30);
            float2 waveP = normP - tiltClamped * float2(0.08, -0.05) * clamp(parallaxDepth, 0.0, 1.5);
            float arcBaseY = (-0.04 + 0.16 * (waveP.x * waveP.x)) * dropletWeight +
                (0.18 + 0.08 * (waveP.x * waveP.x)) * askWeight +
                (-0.34 + 0.08 * (waveP.x * waveP.x)) * expWeight;
            float dyWave = waveP.y - arcBaseY;
            float xTaper = smoothstep(0.96, 0.16, abs(normP.x));
            float xTaperSoft = xTaper * xTaper;
            float yBandEnv = smoothstep(-0.66, -0.10, dyWave) * (1.0 - smoothstep(0.18, 0.72, dyWave));

            float wSpeed = 1.9 + activeEnergy * 2.1 + listenW * 0.6 + speakW * 0.8;
            float wOrange = exp(-abs(dyWave - (-0.058 + sin(waveP.x * 3.8 - time * wSpeed) * 0.036 * waveEnergy)) / 0.058) * xTaperSoft;
            float wGold   = exp(-abs(dyWave - (-0.022 + cos(waveP.x * 4.4 + time * (wSpeed * 0.92) + 0.7) * 0.030 * waveEnergy)) / 0.048) * xTaperSoft;
            float wWhite  = exp(-abs(dyWave - ( 0.004 + sin(waveP.x * 3.6 - time * (wSpeed * 1.05) + 1.1) * 0.024 * waveEnergy)) / 0.032) * xTaperSoft;
            float wCore   = exp(-abs(dyWave - ( 0.004 + sin(waveP.x * 3.6 - time * (wSpeed * 1.05) + 1.1) * 0.024 * waveEnergy)) / 0.015) * xTaperSoft;
            float wCyan   = exp(-abs(dyWave - ( 0.046 + cos(waveP.x * 4.2 + time * (wSpeed * 0.96) + 1.8) * 0.038 * waveEnergy)) / 0.064) * xTaperSoft;
            float wCobalt = exp(-abs(dyWave - ( 0.092 + sin(waveP.x * 3.4 - time * (wSpeed * 1.10) + 2.5) * 0.040 * waveEnergy)) / 0.074) * xTaperSoft;
            float wViolet = exp(-abs(dyWave - ( 0.128 + cos(waveP.x * 4.8 + time * (wSpeed * 0.88) + 3.2) * 0.036 * waveEnergy)) / 0.078) * xTaperSoft;

            float siriVis = clamp(
                dropletWeight * 1.08 +
                askWeight * (0.42 + activeEnergy * 0.68) +
                expWeight * (0.34 + activeEnergy * 0.72) +
                morphGlow * 0.35,
                0.0,
                1.25
            ) * safeWaveVis * yBandEnv;

            float waveShimmer = 0.84 + 0.16 * sin(waveP.x * 3.4 - time * 2.4 + activeEnergy * 2.0);
            float3 siriRainbowWave = (
                float3(1.00, 0.36, 0.10) * wOrange * 0.56 +
                float3(1.00, 0.74, 0.24) * wGold   * 0.52 +
                float3(1.00, 0.99, 0.97) * (wWhite * 0.54 + wCore * 0.64) +
                float3(0.18, 0.86, 1.00) * wCyan   * 0.62 +
                float3(0.24, 0.46, 1.00) * wCobalt * 0.52 +
                float3(0.72, 0.30, 1.00) * wViolet * (0.34 + highSpec * 0.42 + listenW * 0.22 + speakW * 0.20)
            ) * siriVis * waveShimmer * (0.88 + 0.52 * activeEnergy);

            // Complementary state-reactive volumetric rim & lens glow
            float2 listenPtA = float2(-0.44 + sin(time * 1.15) * 0.16, -0.06 + cos(time * 0.95) * 0.16);
            float2 listenPtB = float2( 0.44 + cos(time * 1.05) * 0.16,  0.18 + sin(time * 1.20) * 0.16);
            float listenPool = (exp(-dot(normP - listenPtA, normP - listenPtA) * 2.4) + exp(-dot(normP - listenPtB, normP - listenPtB) * 2.4)) *
                (0.36 + activeEnergy * 0.65 + (lowSpec + midSpec) * 0.45);
            float3 listenGlow = mix(float3(0.24, 0.86, 1.00), float3(0.62, 0.36, 1.00), 0.5 + 0.5 * normP.x) *
                listenPool * (0.18 + 0.26 * bevelBand) * listenW * safeWaveVis;

            float orbitA = pow(max(0.5 + 0.5 * cos(angleAround - time * 2.5), 0.0001), 4.0);
            float orbitB = pow(max(0.5 + 0.5 * cos(angleAround + time * 1.8 + 2.4), 0.0001), 4.5);
            float3 thinkGlow = (float3(0.26, 0.86, 1.00) * orbitA + float3(1.00, 0.56, 0.26) * orbitB * 0.78) *
                (0.26 * bevelBand + 0.08) * thinkW * safeWaveVis;

            float speakBreath = 0.55 + 0.45 * sin(time * 3.0 + normP.x * 1.3);
            float3 speakGlow = mix(float3(1.00, 0.58, 0.24), float3(0.28, 0.88, 1.00), 0.5 + 0.5 * sin(angleAround * 0.8 - time * 1.5)) *
                (bevelBand * speakBreath * 0.26 + 0.09 * activeEnergy) * speakW * safeWaveVis;

            float3 volumetricGlassLight = siriRainbowWave + listenGlow + thinkGlow + speakGlow;
            col += volumetricGlassLight;

            // Signature gleaming silver-white lower glass meniscus rim fading smoothly into black top dome
            float lowerGlassRim = smoothstep(-0.24, 0.78, outNormal2D.y);
            float sideMeniscus = abs(outNormal2D.x) * smoothstep(-0.25, 0.45, normP.y) * 0.46;
            float2 keyDir2D = normalize(float2(-0.48 + tiltClamped.x * 0.40, -0.88 + tiltClamped.y * 0.30));
            float topSoftCatch = pow(max(dot(outNormal2D, keyDir2D), 0.0), 2.8) * 0.22;
            float directionalRimMask = clamp(0.06 + lowerGlassRim * 0.86 + sideMeniscus + topSoftCatch, 0.06, 1.05);

            float3 directionalFresnelTint = mix(
                float3(0.97, 0.985, 1.00),
                mix(float3(0.86, 0.94, 1.00), ambientAccent, 0.32 * ambStr),
                clamp(lowerGlassRim * 0.65, 0.0, 1.0)
            );
            float rimLine = exp(-abs(insideDepth - 1.35) / 1.25);
            float topHighlight = smoothstep(0.18, -0.92, normP.y) * exp(-insideDepth * 0.085) * 0.36;
            float3 keyLightDir = normalize(float3(-0.38 + tiltClamped.x * 0.45, -0.78 + tiltClamped.y * 0.35, 0.68));
            float3 halfVec = normalize(keyLightDir + float3(0.0, 0.0, 1.0));
            float studioSpec = pow(max(dot(surfNormal, halfVec), 0.0), 30.0) * (0.28 + 0.72 * edgeRatio) * lowerCrystalZone;
            float specMul = clamp(specularIntensity, 0.0, 2.0);
            col += directionalFresnelTint * ((rimLine * 0.76 * directionalRimMask + fresnel * 0.40 * edgeRatio * lowerCrystalZone) * specMul);
            col += float3(0.96, 0.98, 1.0) * ((topHighlight * 0.18 + studioSpec * 0.32) * specMul);
            col = clamp(col, 0.0, 1.0);

            float volLum = clamp(max(volumetricGlassLight.r, max(volumetricGlassLight.g, volumetricGlassLight.b)) * 1.35, 0.0, 0.95);
            float bodyAlpha = 1.0;
            if (hasBackdrop < 0.5) {
                float dropletAlpha = mix(0.20, 0.97, darkMask);
                float panelAlpha = mix(0.36, 0.84, darkMask);
                float baseLiveAlpha = mix(panelAlpha, dropletAlpha, dropletWeight);
                bodyAlpha = clamp(baseLiveAlpha + volLum * 0.68 + rimLine * 0.56 * directionalRimMask + fresnel * 0.30 * lowerCrystalZone, 0.20, 0.98);
            }
            float edgeAa = 1.0 - smoothstep(-1.0, 1.0, d);
            if (d > -1.0) {
                float extDist = max(d, 0.0);
                float causticHalo = exp(-extDist * 0.052) * belowMask * (0.22 * dropletWeight + 0.10 * askWeight + 0.08 * expWeight + 0.14 * activeEnergy + 0.10 * morphGlow);
                float3 causticTint = mix(float3(0.78, 0.90, 1.00), ambientAccent, 0.35 * ambStr);
                float tightContact = exp(-extDist * 0.14) * mix(0.20, 0.28, clamp(stageProgress, 0.0, 1.0));
                float broadShadow = exp(-extDist * 0.046) * mix(0.16, 0.26, clamp(stageProgress, 0.0, 1.0)) * (0.45 + 0.55 * belowMask);
                float shadow = clamp(tightContact + broadShadow * (1.0 - belowMask * 0.45), 0.0, 0.44);
                float extAlpha = clamp(shadow + causticHalo, 0.0, 0.76);
                float3 extRgb = min(causticTint * causticHalo * 0.82, float3(extAlpha));
                float3 blendedRgb = mix(extRgb, col * bodyAlpha, edgeAa);
                float blendedAlpha = mix(extAlpha, bodyAlpha, edgeAa);
                return half4(half3(clamp(blendedRgb, 0.0, blendedAlpha)), half(blendedAlpha));
            }
            return half4(half3(col * bodyAlpha), half(bodyAlpha));
        }
    """

    class Controller(
        useLightweight: Boolean = RenderPerfProfile.useLightweightShaderPath
    ) {
        val runtimeShader: RuntimeShader? = run {
            val primarySource = if (useLightweight) {
                AGSL_LIGHTWEIGHT_SOURCE
            } else {
                AGSL_SOURCE
            }
            runCatching { RuntimeShader(primarySource) }.getOrNull()
                ?: runCatching { RuntimeShader(AGSL_LIGHTWEIGHT_SOURCE) }.getOrNull()
        }

        private val fallbackBitmap: Bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.rgb(42, 34, 28))
        }
        private val fallbackShader: BitmapShader =
            BitmapShader(fallbackBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)

        private var refBitmap: Bitmap? = peekSharedRefPhoto()
        private var refShader: BitmapShader = refBitmap
            ?.takeIf { !it.isRecycled }
            ?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            ?: fallbackShader

        private var lastBoundBitmap: Bitmap? = null
        private var activeBackdropShader: BitmapShader = fallbackShader
        private val shaderMatrix = Matrix()

        init {
            runtimeShader?.let { shader ->
                runCatching {
                    shader.setInputShader("backdrop", fallbackShader)
                    bindRefPhoto(refBitmap)
                    shader.setFloatUniform("hasBackdrop", 0f)
                    shader.setFloatUniform("morphEnergy", 0f)
                    shader.setFloatUniform("voiceEnergy", 0f)
                    shader.setFloatUniform("stateMode", 0f)
                    shader.setFloatUniform("ambientPrimary", 0.85f, 0.69f, 0.51f)
                    shader.setFloatUniform("ambientAccent", 0.24f, 0.89f, 1.00f)
                    shader.setFloatUniform("ambientStrength", 0.88f)
                    shader.setFloatUniform("waveVisibility", 1.0f)
                    shader.setFloatUniform("refractionIndex", 1.46f)
                    shader.setFloatUniform("dispersionIntensity", 1.0f)
                    shader.setFloatUniform("frostBlurIntensity", 0.36f)
                    shader.setFloatUniform("gaussianScatter", 4.5f)
                    shader.setFloatUniform("specularIntensity", 1.05f)
                    shader.setFloatUniform("envReflectionIntensity", 0.90f)
                    shader.setFloatUniform("envTilt", 0f, 0f)
                    shader.setFloatUniform("parallaxDepth", 1.00f)
                    shader.setFloatUniform("refractionIntensity", 1.00f)
                    shader.setFloatUniform("audioRefractionMultiplier", 1.00f)
                    shader.setFloatUniform("ripple0", 0f, 0f, 0f, 0f)
                    shader.setFloatUniform("ripple1", 0f, 0f, 0f, 0f)
                    shader.setFloatUniform("spec0", 0f, 0f, 0f, 0f)
                    shader.setFloatUniform("spec1", 0f, 0f, 0f, 0f)
                    shader.setFloatUniform("spec2", 0f, 0f, 0f, 0f)
                    shader.setFloatUniform("spec3", 0f, 0f, 0f, 0f)
                }
            }
        }

        fun bindRefPhoto(bitmap: Bitmap?) {
            val shader = runtimeShader ?: return
            runCatching {
                if (bitmap != null && !bitmap.isRecycled) {
                    if (refBitmap !== bitmap) {
                        refBitmap = bitmap
                        refShader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    }
                    shader.setInputShader("refPhoto", refShader)
                    shader.setFloatUniform(
                        "refPhotoSize",
                        bitmap.width.toFloat().coerceAtLeast(1f),
                        bitmap.height.toFloat().coerceAtLeast(1f)
                    )
                    shader.setFloatUniform("hasRefPhoto", 1f)
                } else {
                    refBitmap = null
                    refShader = fallbackShader
                    shader.setInputShader("refPhoto", fallbackShader)
                    shader.setFloatUniform("refPhotoSize", 2f, 2f)
                    shader.setFloatUniform("hasRefPhoto", 0f)
                }
            }
        }

        fun updateUniforms(
            canvasSize: Size,
            cardCenter: Offset,
            cardHalfSize: Offset,
            cornerRadius: Float,
            stageProgress: Float,
            morphEnergy: Float,
            voiceEnergy: Float,
            time: Float,
            audioLevel: Float,
            backdrop: Bitmap?,
            backdropOffsetInScreen: Offset = Offset.Zero,
            backdropScale: Float = 1f,
            backdropScaleX: Float = backdropScale,
            backdropScaleY: Float = backdropScale,
            ambientPrimaryR: Float = 0.85f,
            ambientPrimaryG: Float = 0.69f,
            ambientPrimaryB: Float = 0.51f,
            ambientAccentR: Float = 0.24f,
            ambientAccentG: Float = 0.89f,
            ambientAccentB: Float = 1.00f,
            ambientStrength: Float = 0.88f,
            waveVisibility: Float = 1.0f,
            refractionIndex: Float = 1.46f,
            dispersionIntensity: Float = 1.0f,
            frostBlurIntensity: Float = 0.36f,
            gaussianScatter: Float = 4.5f,
            specularIntensity: Float = 1.05f,
            envReflectionIntensity: Float = 0.90f,
            envTilt: Offset = Offset.Zero,
            parallaxDepth: Float = 1.00f,
            refractionIntensity: Float = 1.00f,
            audioRefractionMultiplier: Float = 1.00f,
            ripple0: ActiveRippleUniform = ActiveRippleUniform.INACTIVE,
            ripple1: ActiveRippleUniform = ActiveRippleUniform.INACTIVE,
            spectrumBands: FloatArray = ZERO_SPECTRUM,
            stateMode: Float = 0f
        ) {
            val shader = runtimeShader ?: return
            runCatching {
                if (backdrop != null && !backdrop.isRecycled) {
                    if (lastBoundBitmap !== backdrop) {
                        activeBackdropShader = BitmapShader(
                            backdrop,
                            Shader.TileMode.CLAMP,
                            Shader.TileMode.CLAMP
                        )
                        lastBoundBitmap = backdrop
                    }
                    shaderMatrix.reset()
                    val safeScaleX = backdropScaleX.takeIf { it.isFinite() && it > 0.01f } ?: 1f
                    val safeScaleY = backdropScaleY.takeIf { it.isFinite() && it > 0.01f } ?: 1f
                    if (safeScaleX != 1f || safeScaleY != 1f) {
                        shaderMatrix.setScale(safeScaleX, safeScaleY)
                    }
                    if (backdropOffsetInScreen != Offset.Zero) {
                        shaderMatrix.postTranslate(-backdropOffsetInScreen.x, -backdropOffsetInScreen.y)
                    }
                    activeBackdropShader.setLocalMatrix(shaderMatrix)
                    shader.setInputShader("backdrop", activeBackdropShader)
                    shader.setFloatUniform("hasBackdrop", 1f)
                } else {
                    if (lastBoundBitmap != null) {
                        lastBoundBitmap = null
                        activeBackdropShader = fallbackShader
                        shader.setInputShader("backdrop", fallbackShader)
                    }
                    shader.setFloatUniform("hasBackdrop", 0f)
                }

                shader.setFloatUniform("resolution", canvasSize.width.coerceAtLeast(1f), canvasSize.height.coerceAtLeast(1f))
                shader.setFloatUniform("cardCenter", cardCenter.x, cardCenter.y)
                shader.setFloatUniform("cardHalfSize", cardHalfSize.x.coerceAtLeast(1f), cardHalfSize.y.coerceAtLeast(1f))
                shader.setFloatUniform("cornerRadius", cornerRadius.coerceAtLeast(1f))
                shader.setFloatUniform("stageProgress", stageProgress.coerceIn(0f, 1f))
                shader.setFloatUniform("morphEnergy", morphEnergy.coerceIn(0f, 1f))
                shader.setFloatUniform("voiceEnergy", voiceEnergy.coerceIn(0f, 1f))
                shader.setFloatUniform("stateMode", stateMode.coerceIn(0f, 3f))
                shader.setFloatUniform("time", time)
                shader.setFloatUniform("audioLevel", audioLevel.coerceIn(0f, 1f))
                shader.setFloatUniform("ambientPrimary", ambientPrimaryR, ambientPrimaryG, ambientPrimaryB)
                shader.setFloatUniform("ambientAccent", ambientAccentR, ambientAccentG, ambientAccentB)
                shader.setFloatUniform("ambientStrength", ambientStrength.coerceIn(0f, 1f))
                shader.setFloatUniform("waveVisibility", waveVisibility.coerceIn(0f, 1f))
                shader.setFloatUniform("refractionIndex", refractionIndex.coerceIn(1.0f, 2.4f))
                shader.setFloatUniform("dispersionIntensity", dispersionIntensity.coerceIn(0f, 3.5f))
                shader.setFloatUniform("frostBlurIntensity", frostBlurIntensity.coerceIn(0f, 1f))
                shader.setFloatUniform("gaussianScatter", gaussianScatter.coerceIn(0f, 24f))
                shader.setFloatUniform("specularIntensity", specularIntensity.coerceIn(0f, 2.5f))
                shader.setFloatUniform("envReflectionIntensity", envReflectionIntensity.coerceIn(0f, 2.5f))
                shader.setFloatUniform("envTilt", envTilt.x.coerceIn(-1f, 1f), envTilt.y.coerceIn(-1f, 1f))
                shader.setFloatUniform("parallaxDepth", parallaxDepth.coerceIn(0f, 2.5f))
                shader.setFloatUniform("refractionIntensity", refractionIntensity.coerceIn(0f, 2.5f))
                shader.setFloatUniform("audioRefractionMultiplier", audioRefractionMultiplier.coerceIn(0f, 2.5f))
                shader.setFloatUniform("ripple0", ripple0.x, ripple0.y, ripple0.progress, ripple0.strength)
                shader.setFloatUniform("ripple1", ripple1.x, ripple1.y, ripple1.progress, ripple1.strength)
                setSpectrumUniforms(shader, spectrumBands)
            }
        }
    }

    class PhotoWaveController {
        val runtimeShader: RuntimeShader? = if (RenderPerfProfile.useLightweightShaderPath) {
            null
        } else {
            runCatching { RuntimeShader(PHOTO_WAVE_AGSL) }.getOrNull()
        }

        private var lastPhotoBitmap: Bitmap? = null
        private var photoShader: BitmapShader? = null
        private val matrix = Matrix()

        init {
            runtimeShader?.let { shader ->
                runCatching {
                    shader.setFloatUniform("ambientPrimary", 0.85f, 0.69f, 0.51f)
                    shader.setFloatUniform("ambientAccent", 0.24f, 0.89f, 1.00f)
                    shader.setFloatUniform("refractionIndex", 1.46f)
                    shader.setFloatUniform("dispersionIntensity", 1.0f)
                    shader.setFloatUniform("frostBlurIntensity", 0.36f)
                    shader.setFloatUniform("gaussianScatter", 4.5f)
                    shader.setFloatUniform("specularIntensity", 1.05f)
                    shader.setFloatUniform("envReflectionIntensity", 0.90f)
                    shader.setFloatUniform("envTilt", 0f, 0f)
                    shader.setFloatUniform("parallaxDepth", 1.00f)
                    shader.setFloatUniform("refractionIntensity", 1.00f)
                    shader.setFloatUniform("audioRefractionMultiplier", 1.00f)
                    shader.setFloatUniform("ripple0", 0f, 0f, 0f, 0f)
                    shader.setFloatUniform("ripple1", 0f, 0f, 0f, 0f)
                    shader.setFloatUniform("spec0", 0f, 0f, 0f, 0f)
                    shader.setFloatUniform("spec1", 0f, 0f, 0f, 0f)
                    shader.setFloatUniform("spec2", 0f, 0f, 0f, 0f)
                    shader.setFloatUniform("spec3", 0f, 0f, 0f, 0f)
                }
            }
        }

        fun updateUniforms(
            canvasSize: Size,
            photo: Bitmap,
            drawLeft: Float,
            drawTop: Float,
            drawWidth: Float,
            drawHeight: Float,
            time: Float,
            audioLevel: Float,
            opacity: Float,
            ambientPrimaryR: Float = 0.85f,
            ambientPrimaryG: Float = 0.69f,
            ambientPrimaryB: Float = 0.51f,
            ambientAccentR: Float = 0.24f,
            ambientAccentG: Float = 0.89f,
            ambientAccentB: Float = 1.00f,
            refractionIndex: Float = 1.46f,
            dispersionIntensity: Float = 1.0f,
            frostBlurIntensity: Float = 0.36f,
            gaussianScatter: Float = 4.5f,
            specularIntensity: Float = 1.05f,
            envReflectionIntensity: Float = 0.90f,
            envTilt: Offset = Offset.Zero,
            parallaxDepth: Float = 1.00f,
            refractionIntensity: Float = 1.00f,
            audioRefractionMultiplier: Float = 1.00f,
            ripple0: ActiveRippleUniform = ActiveRippleUniform.INACTIVE,
            ripple1: ActiveRippleUniform = ActiveRippleUniform.INACTIVE,
            spectrumBands: FloatArray = ZERO_SPECTRUM
        ) {
            val shader = runtimeShader ?: return
            runCatching {
                if (lastPhotoBitmap !== photo && !photo.isRecycled) {
                    photoShader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    lastPhotoBitmap = photo
                }
                val activeShader = photoShader ?: return
                matrix.reset()
                val sx = drawWidth / photo.width.coerceAtLeast(1)
                val sy = drawHeight / photo.height.coerceAtLeast(1)
                matrix.postScale(sx, sy)
                matrix.postTranslate(drawLeft, drawTop)
                activeShader.setLocalMatrix(matrix)

                shader.setInputShader("photo", activeShader)
                shader.setFloatUniform(
                    "resolution",
                    canvasSize.width.coerceAtLeast(1f),
                    canvasSize.height.coerceAtLeast(1f)
                )
                shader.setFloatUniform("photoRect", drawLeft, drawTop, drawWidth.coerceAtLeast(1f), drawHeight.coerceAtLeast(1f))
                shader.setFloatUniform("time", time)
                shader.setFloatUniform("audioLevel", audioLevel.coerceIn(0f, 1f))
                shader.setFloatUniform("opacity", opacity.coerceIn(0f, 1f))
                shader.setFloatUniform("ambientPrimary", ambientPrimaryR, ambientPrimaryG, ambientPrimaryB)
                shader.setFloatUniform("ambientAccent", ambientAccentR, ambientAccentG, ambientAccentB)
                shader.setFloatUniform("refractionIndex", refractionIndex.coerceIn(1.0f, 2.4f))
                shader.setFloatUniform("dispersionIntensity", dispersionIntensity.coerceIn(0f, 3.5f))
                shader.setFloatUniform("frostBlurIntensity", frostBlurIntensity.coerceIn(0f, 1f))
                shader.setFloatUniform("gaussianScatter", gaussianScatter.coerceIn(0f, 24f))
                shader.setFloatUniform("specularIntensity", specularIntensity.coerceIn(0f, 2.5f))
                shader.setFloatUniform("envReflectionIntensity", envReflectionIntensity.coerceIn(0f, 2.5f))
                shader.setFloatUniform("envTilt", envTilt.x.coerceIn(-1f, 1f), envTilt.y.coerceIn(-1f, 1f))
                shader.setFloatUniform("parallaxDepth", parallaxDepth.coerceIn(0f, 2.5f))
                shader.setFloatUniform("refractionIntensity", refractionIntensity.coerceIn(0f, 2.5f))
                shader.setFloatUniform("audioRefractionMultiplier", audioRefractionMultiplier.coerceIn(0f, 2.5f))
                shader.setFloatUniform("ripple0", ripple0.x, ripple0.y, ripple0.progress, ripple0.strength)
                shader.setFloatUniform("ripple1", ripple1.x, ripple1.y, ripple1.progress, ripple1.strength)
                setSpectrumUniforms(shader, spectrumBands)
            }
        }
    }

    private val ZERO_SPECTRUM: FloatArray = FloatArray(16)

    private fun setSpectrumUniforms(shader: RuntimeShader, bands: FloatArray) {
        fun b(idx: Int): Float = if (idx < bands.size) bands[idx].coerceIn(0f, 1f) else 0f
        shader.setFloatUniform("spec0", b(0), b(1), b(2), b(3))
        shader.setFloatUniform("spec1", b(4), b(5), b(6), b(7))
        shader.setFloatUniform("spec2", b(8), b(9), b(10), b(11))
        shader.setFloatUniform("spec3", b(12), b(13), b(14), b(15))
    }
}
