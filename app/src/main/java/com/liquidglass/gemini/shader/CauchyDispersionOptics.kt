package com.liquidglass.gemini.shader

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Physical optical dispersion constants and Cauchy equation helpers mirrored identically
 * across [LiquidGlassShader] and [BackdropRippleShader].
 *
 * Uses Cauchy's equation relative to the Fraunhofer helium d-line (lambda_d = 0.58756 um):
 *   n(lambda) = n_d + B * (1 / lambda^2 - 1 / lambda_d^2)
 */
object CauchyDispersionOptics {

    const val LAMBDA_D_UM: Float = 0.58756f
    const val INV_LAMBDA_D_SQ: Float = 1f / (LAMBDA_D_UM * LAMBDA_D_UM) // ~2.89660 um^-2

    data class SpectralChannel(
        val wavelengthUm: Float,
        val label: String,
        val weightR: Float,
        val weightG: Float,
        val weightB: Float
    ) {
        val invLambdaSqDelta: Float = (1f / (wavelengthUm * wavelengthUm)) - INV_LAMBDA_D_SQ
    }

    /**
     * 7-band visible spectrum from Fraunhofer C-line red (656 nm) to violet (415 nm).
     * Channel weights sum to strictly 1.0f for R, G, and B so unrefracted neutral surfaces
     * remain color-accurate with zero tint cast.
     */
    val SEVEN_BAND_SPECTRUM: List<SpectralChannel> = listOf(
        SpectralChannel(wavelengthUm = 0.656f, label = "Red-C", weightR = 0.42f, weightG = 0.00f, weightB = 0.00f),
        SpectralChannel(wavelengthUm = 0.610f, label = "Orange", weightR = 0.38f, weightG = 0.14f, weightB = 0.00f),
        SpectralChannel(wavelengthUm = 0.570f, label = "Yellow", weightR = 0.16f, weightG = 0.30f, weightB = 0.00f),
        SpectralChannel(wavelengthUm = 0.532f, label = "Green", weightR = 0.00f, weightG = 0.36f, weightB = 0.06f),
        SpectralChannel(wavelengthUm = 0.486f, label = "Cyan-F", weightR = 0.00f, weightG = 0.16f, weightB = 0.26f),
        SpectralChannel(wavelengthUm = 0.450f, label = "Blue", weightR = 0.00f, weightG = 0.04f, weightB = 0.40f),
        SpectralChannel(wavelengthUm = 0.415f, label = "Violet", weightR = 0.04f, weightG = 0.00f, weightB = 0.28f)
    )

    /**
     * Computes Cauchy dispersion coefficient B (in um^2) scaled by user dispersion intensity
     * and base index of refraction.
     */
    fun computeCauchyB(nD: Float, dispersionIntensity: Float): Float {
        val clampedN = nD.coerceIn(1.0f, 2.4f)
        val clampedDisp = dispersionIntensity.coerceIn(0f, 3.5f)
        val iorScaling = 0.65f + 0.35f * ((clampedN - 1.0f).coerceAtLeast(0.08f) / 0.46f)
        return 0.0165f * clampedDisp * iorScaling
    }

    /**
     * Evaluates wavelength-dependent refractive index n(lambda) via Cauchy's equation.
     */
    fun evaluateCauchyIor(nD: Float, dispersionIntensity: Float, wavelengthUm: Float): Float {
        val clampedN = nD.coerceIn(1.0f, 2.4f)
        val cauchyB = computeCauchyB(clampedN, dispersionIntensity)
        val deltaInvSq = (1f / (wavelengthUm * wavelengthUm)) - INV_LAMBDA_D_SQ
        return (clampedN + cauchyB * deltaInvSq).coerceIn(1.0f, 2.65f)
    }

    /**
     * Evaluates approximate effective Abbe number V_d = (n_d - 1) / (n_F - n_C)
     * across Fraunhofer F (0.486 um) and C (0.656 um) lines.
     */
    fun evaluateAbbeNumber(nD: Float, dispersionIntensity: Float): Float {
        val nF = evaluateCauchyIor(nD, dispersionIntensity, 0.486f)
        val nC = evaluateCauchyIor(nD, dispersionIntensity, 0.656f)
        val delta = abs(nF - nC)
        if (delta < 1e-5f) return Float.POSITIVE_INFINITY
        return (nD - 1.0f).coerceAtLeast(0.01f) / delta
    }

    /**
     * Evaluates Schlick F0 normal reflectance for a specific wavelength IOR:
     *   F0(lambda) = ((n(lambda) - 1) / (n(lambda) + 1))^2
     */
    fun schlickF0(ior: Float): Float {
        val r = (ior - 1.0f) / (ior + 1.0f)
        return (r * r).coerceIn(0f, 1f)
    }

    /**
     * Computes 2D Snell refraction displacement magnitude along the surface normal (in px)
     * for incident vertical view ray (0, 0, -1), handling grazing-angle TIR cleanly.
     */
    fun snellDisplacementMagnitude(
        normalXYLen: Float,
        ior: Float,
        thicknessPx: Float
    ): Float {
        val nx = normalXYLen.coerceIn(0f, 0.99f)
        val nz = sqrt((1f - nx * nx).coerceAtLeast(0.0001f))
        val eta = 1.0f / ior.coerceAtLeast(1.0f)
        val k = 1.0f - eta * eta * (1.0f - nz * nz)
        if (k <= 0.0001f) {
            return nx * thicknessPx * 1.15f
        }
        val ndoti = -nz
        val factor = -eta * ndoti - sqrt(k) // == eta * nz - sqrt(k)
        val rx = factor * nx
        val rz = (-eta + factor * nz).coerceAtMost(-0.20f)
        return abs(rx / (-rz)) * thicknessPx
    }

    /**
     * Exact Schlick approximation for viewing-angle Fresnel reflectance:
     *   F(ndv) = F0 + (1 - F0) * (1 - clamp(ndv, 0, 1))^5
     */
    fun evalSchlickFresnel(ndv: Float, ior: Float): Float {
        val c = ndv.coerceIn(0.001f, 1.0f)
        val f0 = schlickF0(ior.coerceIn(1.0f, 2.65f))
        val oneMinusC = 1.0f - c
        val p5 = oneMinusC * oneMinusC * oneMinusC * oneMinusC * oneMinusC
        return (f0 + (1.0f - f0) * p5).coerceIn(0f, 1f)
    }

    /**
     * Secondary internal-wall Fresnel depth boost triggered as grazing angle approaches
     * internal glass wall reflection near curved bevels.
     */
    fun evalInternalDepthFresnel(ndv: Float, ior: Float): Float {
        val c = ndv.coerceIn(0.001f, 1.0f)
        val sinTheta = sqrt((1.0f - c * c).coerceAtLeast(0f))
        val opticalRatio = (sinTheta * (ior.coerceIn(1.0f, 2.65f) / 1.46f)).coerceIn(0f, 1.25f)
        val t = ((opticalRatio - 0.35f) / 0.65f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Computes viewing-angle Fresnel rim luminosity combining outer grazing Fresnel
     * and secondary internal thickness bevel reflection.
     */
    fun evalViewingAngleRimLuminance(
        ndv: Float,
        ior: Float,
        depthFromEdgePx: Float,
        rimWidthPx: Float = 6.0f
    ): Float {
        val outerF = evalSchlickFresnel(ndv, ior)
        val innerDepthF = evalInternalDepthFresnel(ndv, ior)
        val d = depthFromEdgePx.coerceAtLeast(0f)
        val outerBand = kotlin.math.exp((-d / 1.4f).toDouble()).toFloat()
        val innerBand = kotlin.math.exp((-abs(d - 2.2f) / rimWidthPx.coerceAtLeast(1f)).toDouble()).toFloat()
        return (outerF * outerBand * 0.92f + innerDepthF * innerBand * 0.42f).coerceIn(0f, 1.5f)
    }
}
