package com.liquidglass.gemini.shader

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.ui.geometry.Size

/**
 * Full-screen / backdrop AGSL optical touch-ripple shader that renders Snell-inspired radial
 * refraction distortion, spectral dispersion, and liquid caustic highlights when tapping anywhere
 * on the stage or preview backdrop.
 */
object BackdropRippleShader {

    const val BACKDROP_RIPPLE_AGSL: String = """
        uniform shader backdrop;
        uniform float2 resolution;
        uniform float2 bitmapSize;
        uniform float4 ripple0;
        uniform float4 ripple1;
        uniform float refractionIndex;
        uniform float dispersionIntensity;
        uniform float refractionIntensity;

        float4 evalBackdropRipple(float2 fragCoord, float4 rp, float2 res, float bendScale) {
            if (rp.w <= 0.005 || rp.z <= 0.0 || rp.z >= 1.0) {
                return float4(0.0);
            }
            float2 delta = fragCoord - rp.xy;
            float dist = length(delta);
            float2 dir = (dist > 0.5) ? (delta / dist) : float2(0.0, 0.0);
            float maxR = max(max(res.x, res.y) * 0.88, 360.0);
            float waveR = rp.z * maxR;
            float band = max(30.0, min(res.x, res.y) * 0.14);
            float d = (dist - waveR) / band;
            float env = exp(-(d * d) * 1.85) * (1.0 - smoothstep(0.52, 1.0, rp.z)) * rp.w;
            float slope = cos(d * 4.4) * env;
            float ca = abs(sin(d * 4.4)) * env;
            float glint = pow(max(sin(d * 4.4 + 0.55), 0.0), 2.8) * env;
            return float4(dir.x * slope * 28.0 * bendScale, dir.y * slope * 28.0 * bendScale, ca, glint);
        }

        float evalRippleCauchyIor(float nD, float cauchyB, float lambdaUm) {
            float invSqDelta = (1.0 / max(lambdaUm * lambdaUm, 0.05)) - 2.89660;
            return clamp(nD + cauchyB * invSqDelta, 1.00, 2.65);
        }

        half4 main(float2 fragCoord) {
            float nCenter = clamp(refractionIndex, 1.0, 2.4);
            float refrScale = clamp(refractionIntensity, 0.0, 2.5);
            float bendScale = clamp((0.65 + (nCenter - 1.0) * 0.85) * refrScale, 0.0, 3.2);
            float dispScale = clamp(dispersionIntensity, 0.0, 3.5);
            float4 r0 = evalBackdropRipple(fragCoord, ripple0, resolution, bendScale);
            float4 r1 = evalBackdropRipple(fragCoord, ripple1, resolution, bendScale);
            float4 rTot = r0 + r1;

            float2 shift = rTot.xy;
            float ca = clamp(rTot.z, 0.0, 1.5);
            float2 safeCoord = clamp(fragCoord + shift, float2(0.5), resolution - float2(0.5));

            float3 rgb;
            if (ca < 0.015 || dispScale < 0.02) {
                rgb = float3(backdrop.eval(safeCoord).rgb);
            } else {
                float2 shiftDir = (length(shift) > 0.01) ? normalize(shift) : float2(0.707, 0.707);
                float iorScaling = 0.65 + 0.35 * (max(nCenter - 1.0, 0.08) / 0.46);
                float cauchyB = 0.0165 * dispScale * iorScaling;

                float n0 = evalRippleCauchyIor(nCenter, cauchyB, 0.656); // Red
                float n1 = evalRippleCauchyIor(nCenter, cauchyB, 0.587); // Amber/Yellow (d-line)
                float n2 = evalRippleCauchyIor(nCenter, cauchyB, 0.532); // Green
                float n3 = evalRippleCauchyIor(nCenter, cauchyB, 0.486); // Cyan
                float n4 = evalRippleCauchyIor(nCenter, cauchyB, 0.430); // Blue-Violet

                float baseSpanPx = ca * 135.0;
                float2 c0 = clamp(safeCoord + shiftDir * ((n0 - nCenter) * baseSpanPx), float2(0.5), resolution - float2(0.5));
                float2 c1 = clamp(safeCoord + shiftDir * ((n1 - nCenter) * baseSpanPx), float2(0.5), resolution - float2(0.5));
                float2 c2 = clamp(safeCoord + shiftDir * ((n2 - nCenter) * baseSpanPx), float2(0.5), resolution - float2(0.5));
                float2 c3 = clamp(safeCoord + shiftDir * ((n3 - nCenter) * baseSpanPx), float2(0.5), resolution - float2(0.5));
                float2 c4 = clamp(safeCoord + shiftDir * ((n4 - nCenter) * baseSpanPx), float2(0.5), resolution - float2(0.5));

                float3 s0 = float3(backdrop.eval(c0).rgb);
                float3 s1 = float3(backdrop.eval(c1).rgb);
                float3 s2 = float3(backdrop.eval(c2).rgb);
                float3 s3 = float3(backdrop.eval(c3).rgb);
                float3 s4 = float3(backdrop.eval(c4).rgb);

                float rCh = s0.r * 0.52 + s1.r * 0.44 + s4.r * 0.04;
                float gCh = s1.g * 0.24 + s2.g * 0.52 + s3.g * 0.24;
                float bCh = s2.b * 0.08 + s3.b * 0.42 + s4.b * 0.50;
                rgb = float3(rCh, gCh, bCh);
            }

            float glint = clamp(rTot.w, 0.0, 1.0);
            rgb = clamp(rgb + float3(0.84, 0.94, 1.0) * (glint * 0.24), 0.0, 1.0);
            return half4(half3(rgb), half(1.0));
        }
    """

    class Controller {
        val runtimeShader: RuntimeShader? = runCatching { RuntimeShader(BACKDROP_RIPPLE_AGSL) }.getOrNull()

        private var lastBitmap: Bitmap? = null
        private var bitmapShader: BitmapShader? = null
        private val matrix = Matrix()

        init {
            runtimeShader?.let { shader ->
                runCatching {
                    shader.setFloatUniform("ripple0", 0f, 0f, 0f, 0f)
                    shader.setFloatUniform("ripple1", 0f, 0f, 0f, 0f)
                    shader.setFloatUniform("refractionIndex", 1.46f)
                    shader.setFloatUniform("dispersionIntensity", 1.0f)
                    shader.setFloatUniform("refractionIntensity", 1.00f)
                }
            }
        }

        fun updateUniforms(
            canvasSize: Size,
            backdrop: Bitmap,
            ripple0: ActiveRippleUniform,
            ripple1: ActiveRippleUniform,
            refractionIndex: Float,
            dispersionIntensity: Float,
            refractionIntensity: Float = 1.00f,
            cropTopCenter: Boolean = false
        ): Boolean {
            val shader = runtimeShader ?: return false
            if (backdrop.isRecycled) return false
            return runCatching {
                if (lastBitmap !== backdrop) {
                    bitmapShader = BitmapShader(backdrop, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    lastBitmap = backdrop
                }
                val activeShader = bitmapShader ?: return false
                val cw = canvasSize.width.coerceAtLeast(1f)
                val ch = canvasSize.height.coerceAtLeast(1f)
                val bw = backdrop.width.toFloat().coerceAtLeast(1f)
                val bh = backdrop.height.toFloat().coerceAtLeast(1f)

                matrix.reset()
                if (cropTopCenter) {
                    val scale = maxOf(cw / bw, ch / bh)
                    val dx = (cw - bw * scale) * 0.5f
                    matrix.postScale(scale, scale)
                    matrix.postTranslate(dx, 0f)
                } else {
                    matrix.postScale(cw / bw, ch / bh)
                }
                activeShader.setLocalMatrix(matrix)

                shader.setInputShader("backdrop", activeShader)
                shader.setFloatUniform("resolution", cw, ch)
                shader.setFloatUniform("bitmapSize", bw, bh)
                shader.setFloatUniform("ripple0", ripple0.x, ripple0.y, ripple0.progress, ripple0.strength)
                shader.setFloatUniform("ripple1", ripple1.x, ripple1.y, ripple1.progress, ripple1.strength)
                shader.setFloatUniform("refractionIndex", refractionIndex.coerceIn(1.0f, 2.4f))
                shader.setFloatUniform("dispersionIntensity", dispersionIntensity.coerceIn(0f, 3.5f))
                shader.setFloatUniform("refractionIntensity", refractionIntensity.coerceIn(0f, 2.5f))
                true
            }.getOrDefault(false)
        }
    }
}
