package com.liquidglass.gemini.system

import com.liquidglass.gemini.shader.LiquidGlassShader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RenderPerfProfileTest {

    @Test
    fun `detects Snapdragon 888 with Xiaomi HyperOS 1 and enables lightweight safe path`() {
        val profile = RenderPerfProfile.classifyHardwareProfile(
            manufacturer = "Xiaomi",
            brand = "Xiaomi",
            model = "2107113SG",
            hardware = "qcom",
            board = "lahaina",
            socModel = "SM8350",
            miOsVersion = "OS1.0.5.0.UKWMIXM",
            sdkInt = 34
        )

        assertEquals(DeviceHardwareTier.SNAPDRAGON_888, profile.tier)
        assertTrue(profile.isSnapdragon888)
        assertFalse(profile.isDimensity1200)
        assertTrue(profile.isHyperOs1)
        assertTrue(profile.isLegacyFlagshipSoc)
        assertTrue(profile.useLightweightShaderPath)
        assertFalse(profile.allowPreferredDisplayModeOverride)
        assertEquals(720, profile.maxScreenshotDimensionPx)
        assertEquals(16L, profile.frameDelayMillis(isActivelyAnimating = true))
        assertEquals("SD 888 · HyperOS 1", profile.badgeLabel)
    }

    @Test
    fun `detects MediaTek Dimensity 1200 with Xiaomi HyperOS 1 and enables lightweight safe path`() {
        val profile = RenderPerfProfile.classifyHardwareProfile(
            manufacturer = "Xiaomi",
            brand = "Redmi",
            model = "21081111RG",
            hardware = "mt6893",
            board = "agate",
            socModel = "MT6893",
            mediatekPlatform = "MT6893",
            miOsVersion = "OS1.0.2.0.UKWMIXM",
            sdkInt = 34
        )

        assertEquals(DeviceHardwareTier.DIMENSITY_1200, profile.tier)
        assertTrue(profile.isDimensity1200)
        assertFalse(profile.isSnapdragon888)
        assertTrue(profile.isHyperOs1)
        assertTrue(profile.isLegacyFlagshipSoc)
        assertTrue(profile.useLightweightShaderPath)
        assertFalse(profile.allowPreferredDisplayModeOverride)
        assertEquals(720, profile.maxScreenshotDimensionPx)
        assertEquals("Dimensity 1200 · HyperOS 1", profile.badgeLabel)
    }

    @Test
    fun `detects Xiaomi HyperOS 1 via V816 miui marker even on other SoCs`() {
        val profile = RenderPerfProfile.classifyHardwareProfile(
            manufacturer = "Xiaomi",
            brand = "POCO",
            hardware = "qcom",
            socModel = "SM8475",
            miuiVersionName = "V816",
            sdkInt = 34
        )

        assertEquals(DeviceHardwareTier.HYPEROS_COMPAT, profile.tier)
        assertTrue(profile.isHyperOs1)
        assertTrue(profile.useLightweightShaderPath)
        assertFalse(profile.allowPreferredDisplayModeOverride)
    }

    @Test
    fun `modern non-HyperOS flagship keeps full shader path and display mode override`() {
        val profile = RenderPerfProfile.classifyHardwareProfile(
            manufacturer = "ZTE",
            brand = "nubia",
            model = "NX789J",
            hardware = "qcom",
            socModel = "SM8750",
            sdkInt = 35
        )

        assertEquals(DeviceHardwareTier.FLAGSHIP_DEFAULT, profile.tier)
        assertFalse(profile.isEmulator)
        assertFalse(profile.isSnapdragon888)
        assertFalse(profile.isDimensity1200)
        assertFalse(profile.isHyperOs1)
        assertFalse(profile.useLightweightShaderPath)
        assertTrue(profile.allowPreferredDisplayModeOverride)
        assertTrue(profile.isRedMagic10Pro)
        assertEquals("REDMAGIC 10 Pro · 144Hz", profile.badgeLabel)
        assertEquals(1080, profile.maxScreenshotDimensionPx)
        assertEquals(0L, profile.frameDelayMillis(isActivelyAnimating = true))
    }

    @Test
    fun `lightweight AGSL shader declares required Liquid Glass uniforms without heavy loops`() {
        val src = LiquidGlassShader.AGSL_LIGHTWEIGHT_SOURCE
        assertTrue(src.contains("uniform shader backdrop;"))
        assertTrue(src.contains("uniform float2 cardCenter;"))
        assertTrue(src.contains("uniform float2 cardHalfSize;"))
        assertTrue(src.contains("uniform float cornerRadius;"))
        assertTrue(src.contains("half4 main(float2 fragCoord)"))
        assertTrue(src.contains("uniform float waveVisibility;"))
        assertTrue(src.contains("refract(float3(0.0, 0.0, -1.0)"))
        assertTrue(src.contains("evalCauchyIorFast("))
        assertTrue(src.contains("schlickFresnelFast("))
        assertTrue(src.contains("evalRippleFast("))
        assertTrue(src.contains("prismWaves"))
        assertTrue(src.contains("silverRim"))
        assertFalse("Lightweight shader must not restore rainbow aurora ring", src.contains("siriAuroraPalette"))
        assertFalse("Lightweight shader must not contain heavy for-loops", src.contains("for ("))
    }
}
