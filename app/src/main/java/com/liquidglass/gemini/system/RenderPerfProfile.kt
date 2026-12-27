package com.liquidglass.gemini.system

import android.os.Build

/**
 * Hardware classification tier for tuning AGSL shader complexity, frame pacing,
 * display refresh overrides, and screenshot texture sizes across SoCs and OEM ROMs.
 */
enum class DeviceHardwareTier {
    EMULATOR,
    SNAPDRAGON_888,
    DIMENSITY_1200,
    HYPEROS_COMPAT,
    FLAGSHIP_DEFAULT
}

/**
 * Immutable, JVM-testable hardware optimization profile derived from device properties.
 */
data class HardwareRenderProfile(
    val tier: DeviceHardwareTier,
    val isEmulator: Boolean,
    val isSnapdragon888: Boolean,
    val isDimensity1200: Boolean,
    val isHyperOs1: Boolean,
    val isRedMagic10Pro: Boolean = false
) {
    val isLegacyFlagshipSoc: Boolean
        get() = isSnapdragon888 || isDimensity1200

    /**
     * Enables the single-pass, zero-loop lightweight AGSL Liquid Glass shader so Adreno 660
     * (Snapdragon 888), Mali-G77 MC9 (MediaTek Dimensity 1200), Xiaomi HyperOS 1 SkSL drivers,
     * and software emulators never trigger GPU TDR resets, thermal stalls, or shader compile crashes.
     */
    val useLightweightShaderPath: Boolean
        get() = isEmulator || isLegacyFlagshipSoc || isHyperOs1

    /**
     * Xiaomi HyperOS 1 AdaptiveSync and older Adreno 660 / Mali-G77 compositors can crash or
     * freeze surfaces when an overlay forces `preferredDisplayModeId`.
     */
    val allowPreferredDisplayModeOverride: Boolean
        get() = !isEmulator && !isHyperOs1 && !isLegacyFlagshipSoc

    val maxRefPhotoDimensionPx: Int
        get() = when {
            isEmulator -> 640
            isLegacyFlagshipSoc || isHyperOs1 -> 768
            else -> 1080
        }

    val maxScreenshotDimensionPx: Int
        get() = when {
            isEmulator -> 640
            isLegacyFlagshipSoc || isHyperOs1 -> 720
            else -> 1080
        }

    val backdropRenderScale: Float
        get() = when {
            isEmulator -> 0.55f
            isLegacyFlagshipSoc || isHyperOs1 -> 0.72f
            else -> 1.0f
        }

    fun shouldRunContinuousClock(isActivelyAnimating: Boolean): Boolean = when {
        isEmulator -> isActivelyAnimating
        isLegacyFlagshipSoc || isHyperOs1 -> isActivelyAnimating
        else -> true
    }

    fun frameDelayMillis(isActivelyAnimating: Boolean): Long = when {
        isEmulator && isActivelyAnimating -> 28L
        isEmulator -> 80L
        (isLegacyFlagshipSoc || isHyperOs1) && isActivelyAnimating -> 16L
        isLegacyFlagshipSoc || isHyperOs1 -> 48L
        isActivelyAnimating -> 0L
        else -> 32L
    }

    fun minFrameIntervalNanos(isActivelyAnimating: Boolean): Long = when {
        isEmulator && isActivelyAnimating -> 28_000_000L
        isEmulator -> 80_000_000L
        (isLegacyFlagshipSoc || isHyperOs1) && isActivelyAnimating -> 16_000_000L
        isLegacyFlagshipSoc || isHyperOs1 -> 48_000_000L
        isActivelyAnimating -> 0L
        else -> 32_000_000L
    }

    val badgeLabel: String
        get() = when {
            isRedMagic10Pro -> "REDMAGIC 10 Pro · 144Hz"
            isSnapdragon888 && isHyperOs1 -> "SD 888 · HyperOS 1"
            isDimensity1200 && isHyperOs1 -> "Dimensity 1200 · HyperOS 1"
            isSnapdragon888 -> "Snapdragon 888"
            isDimensity1200 -> "Dimensity 1200"
            isHyperOs1 -> "HyperOS 1 Safe"
            else -> ""
        }
}

/**
 * Adaptive frame pacing, shader tiering, and GPU/WindowManager safety profile with dedicated
 * support for Qualcomm Snapdragon 888 (SM8350 / Adreno 660), MediaTek Dimensity 1200
 * (MT6893 / Mali-G77 MC9), and Xiaomi HyperOS 1.
 */
object RenderPerfProfile {

    val activeProfile: HardwareRenderProfile by lazy {
        val socModel = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL.orEmpty() else ""
        } catch (_: Throwable) {
            ""
        }
        val miOsVersion = readSystemProperty("ro.mi.os.version.name")
        val miuiVersionName = readSystemProperty("ro.miui.ui.version.name")
        val boardPlatform = readSystemProperty("ro.board.platform")
        val mediatekPlatform = readSystemProperty("ro.mediatek.platform")

        classifyHardwareProfile(
            fingerprint = Build.FINGERPRINT.orEmpty(),
            model = Build.MODEL.orEmpty(),
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            device = Build.DEVICE.orEmpty(),
            product = Build.PRODUCT.orEmpty(),
            hardware = Build.HARDWARE.orEmpty(),
            board = Build.BOARD.orEmpty(),
            socModel = socModel,
            boardPlatform = boardPlatform,
            mediatekPlatform = mediatekPlatform,
            miOsVersion = miOsVersion,
            miuiVersionName = miuiVersionName,
            sdkInt = Build.VERSION.SDK_INT
        )
    }

    /**
     * Pure, deterministic hardware classifier used both at runtime and in JVM unit tests.
     */
    fun classifyHardwareProfile(
        fingerprint: String = "",
        model: String = "",
        manufacturer: String = "",
        brand: String = "",
        device: String = "",
        product: String = "",
        hardware: String = "",
        board: String = "",
        socModel: String = "",
        boardPlatform: String = "",
        mediatekPlatform: String = "",
        miOsVersion: String = "",
        miuiVersionName: String = "",
        sdkInt: Int = 34
    ): HardwareRenderProfile {
        val fp = fingerprint.lowercase()
        val mdl = model.lowercase()
        val mfg = manufacturer.lowercase()
        val br = brand.lowercase()
        val dev = device.lowercase()
        val prod = product.lowercase()
        val hw = hardware.lowercase()
        val brd = board.lowercase()
        val soc = socModel.lowercase()
        val platform = boardPlatform.lowercase()
        val mtkPlatform = mediatekPlatform.lowercase()
        val miOs = miOsVersion.lowercase()
        val miui = miuiVersionName.lowercase()

        val emulator = fp.startsWith("generic") ||
            fp.startsWith("unknown") ||
            fp.contains("emulator") ||
            mdl.contains("google_sdk") ||
            mdl.contains("emulator") ||
            mdl.contains("android sdk built for") ||
            mfg.contains("genymotion") ||
            hw.contains("goldfish") ||
            hw.contains("ranchu") ||
            hw.contains("cutf") ||
            prod.contains("sdk") ||
            prod.contains("emulator") ||
            prod.contains("vbox") ||
            (br.startsWith("generic") && dev.startsWith("generic"))

        val chipTokens = "$soc $hw $brd $platform $mtkPlatform"

        // Qualcomm Snapdragon 888 / 888+ (SM8350 / lahaina / Adreno 660)
        val snapdragon888 = !emulator && (
            chipTokens.contains("sm8350") ||
                chipTokens.contains("lahaina") ||
                chipTokens.contains("snapdragon 888") ||
                chipTokens.contains("sd888")
            )

        // MediaTek Dimensity 1200 / 1200-Ultra / 1200-AI / 1100 sibling (MT6893 / MT6891 / Mali-G77 MC9)
        val dimensity1200 = !emulator && (
            chipTokens.contains("mt6893") ||
                chipTokens.contains("mt6891") ||
                chipTokens.contains("dimensity 1200") ||
                chipTokens.contains("dimensity1200")
            )

        // Xiaomi HyperOS 1 (OS1.x / V816 / Xiaomi, Redmi, POCO running HyperOS 1 on Android 13-14)
        val isXiaomiFamily = mfg.contains("xiaomi") ||
            br.contains("xiaomi") ||
            br.contains("redmi") ||
            br.contains("poco")
        val hyperOs1 = !emulator && (
            miOs.startsWith("os1") ||
                miOs.startsWith("1.") ||
                miui.contains("v816") ||
                (isXiaomiFamily && miOs.isNotBlank() && !miOs.startsWith("os2") && !miOs.startsWith("2.")) ||
                (isXiaomiFamily && sdkInt in 33..34 && (snapdragon888 || dimensity1200 || miui.isNotBlank()))
            )

        val redMagic10Pro = !emulator && (
            mdl.contains("nx789") ||
                dev.contains("nx789") ||
                prod.contains("nx789") ||
                mdl.contains("redmagic 10") ||
                mdl.contains("redmagic10") ||
                ((mfg.contains("nubia") || br.contains("nubia") || br.contains("redmagic")) &&
                    (chipTokens.contains("sm8750") || chipTokens.contains("sun")))
            )

        val tier = when {
            emulator -> DeviceHardwareTier.EMULATOR
            snapdragon888 -> DeviceHardwareTier.SNAPDRAGON_888
            dimensity1200 -> DeviceHardwareTier.DIMENSITY_1200
            hyperOs1 -> DeviceHardwareTier.HYPEROS_COMPAT
            else -> DeviceHardwareTier.FLAGSHIP_DEFAULT
        }

        return HardwareRenderProfile(
            tier = tier,
            isEmulator = emulator,
            isSnapdragon888 = snapdragon888,
            isDimensity1200 = dimensity1200,
            isHyperOs1 = hyperOs1,
            isRedMagic10Pro = redMagic10Pro
        )
    }

    private fun readSystemProperty(key: String): String {
        return try {
            val spClass = Class.forName("android.os.SystemProperties")
            val getMethod = spClass.getMethod("get", String::class.java, String::class.java)
            (getMethod.invoke(null, key, "") as? String).orEmpty()
        } catch (_: Throwable) {
            ""
        }
    }

    val isEmulator: Boolean
        get() = activeProfile.isEmulator

    val isSnapdragon888: Boolean
        get() = activeProfile.isSnapdragon888

    val isDimensity1200: Boolean
        get() = activeProfile.isDimensity1200

    val isHyperOs1: Boolean
        get() = activeProfile.isHyperOs1

    val isLegacyFlagshipSoc: Boolean
        get() = activeProfile.isLegacyFlagshipSoc

    val useLightweightShaderPath: Boolean
        get() = activeProfile.useLightweightShaderPath

    val allowPreferredDisplayModeOverride: Boolean
        get() = activeProfile.allowPreferredDisplayModeOverride

    val maxRefPhotoDimensionPx: Int
        get() = activeProfile.maxRefPhotoDimensionPx

    val maxScreenshotDimensionPx: Int
        get() = activeProfile.maxScreenshotDimensionPx

    val backdropRenderScale: Float
        get() = activeProfile.backdropRenderScale

    val hardwareBadgeLabel: String
        get() = activeProfile.badgeLabel

    fun shouldRunContinuousClock(isActivelyAnimating: Boolean): Boolean =
        activeProfile.shouldRunContinuousClock(isActivelyAnimating)

    fun frameDelayMillis(isActivelyAnimating: Boolean): Long =
        activeProfile.frameDelayMillis(isActivelyAnimating)

    fun minFrameIntervalNanos(isActivelyAnimating: Boolean): Long =
        activeProfile.minFrameIntervalNanos(isActivelyAnimating)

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
