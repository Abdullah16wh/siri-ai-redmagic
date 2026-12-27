package com.liquidglass.gemini.system

import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Hardware classification tier for tuning AGSL shader complexity, frame pacing,
 * display refresh overrides, and screenshot texture sizes across SoCs and OEM ROMs.
 */
enum class DeviceHardwareTier {
    EMULATOR,
    SNAPDRAGON_888,
    DIMENSITY_1200,
    EXYNOS_2100,
    HYPEROS_COMPAT,
    FLAGSHIP_DEFAULT
}

/**
 * User-selectable adaptive graphics preset. [AUTO] selects the optimal tier for the detected GPU/SoC.
 */
enum class GraphicsQualityTier(val label: String, val shortLabel: String) {
    AUTO("Auto", "Auto"),
    HIGH_QUALITY("High Quality", "High"),
    BALANCED("Balanced", "Balanced"),
    PERFORMANCE("Performance", "Perf")
}

/**
 * Concrete graphics tier used by AGSL shaders, backdrop capture, blur radius, and frame pacing.
 */
enum class ResolvedGraphicsQuality {
    HIGH_QUALITY,
    BALANCED,
    PERFORMANCE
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
    val isRedMagic10Pro: Boolean = false,
    val isExynos2100: Boolean = false,
    val isSamsungOneUi: Boolean = false,
    val isMaliG78: Boolean = false
) {
    val isLegacyFlagshipSoc: Boolean
        get() = isSnapdragon888 || isDimensity1200

    /**
     * Hardware-recommended graphics tier when user preference is set to [GraphicsQualityTier.AUTO].
     * - REDMAGIC 10 Pro / modern flagships -> [ResolvedGraphicsQuality.HIGH_QUALITY]
     * - Samsung Galaxy S21 FE 5G (Exynos 2100 / Mali-G78 MP14) -> [ResolvedGraphicsQuality.BALANCED]
     * - Snapdragon 888, Dimensity 1200, Xiaomi HyperOS 1, Emulator -> [ResolvedGraphicsQuality.PERFORMANCE]
     */
    val defaultGraphicsQuality: ResolvedGraphicsQuality
        get() = when {
            isEmulator || isLegacyFlagshipSoc || isHyperOs1 -> ResolvedGraphicsQuality.PERFORMANCE
            isExynos2100 || isMaliG78 -> ResolvedGraphicsQuality.BALANCED
            else -> ResolvedGraphicsQuality.HIGH_QUALITY
        }

    fun resolveGraphicsQuality(override: GraphicsQualityTier): ResolvedGraphicsQuality = when (override) {
        GraphicsQualityTier.AUTO -> defaultGraphicsQuality
        GraphicsQualityTier.HIGH_QUALITY -> ResolvedGraphicsQuality.HIGH_QUALITY
        GraphicsQualityTier.BALANCED -> ResolvedGraphicsQuality.BALANCED
        GraphicsQualityTier.PERFORMANCE -> ResolvedGraphicsQuality.PERFORMANCE
    }

    /**
     * Enables the single-pass, zero-loop lightweight AGSL Liquid Glass shader so ARM Mali-G78 MP14
     * (Exynos 2100), Adreno 660 (Snapdragon 888), Mali-G77 MC9 (MediaTek Dimensity 1200),
     * Xiaomi HyperOS 1 SkSL drivers, and software emulators maintain smooth frame pacing without
     * GPU TDR resets, thermal stalls, or shader compile spikes.
     */
    fun useLightweightShaderPath(quality: ResolvedGraphicsQuality = defaultGraphicsQuality): Boolean =
        when (quality) {
            ResolvedGraphicsQuality.HIGH_QUALITY -> false
            ResolvedGraphicsQuality.BALANCED -> true
            ResolvedGraphicsQuality.PERFORMANCE -> true
        }

    val useLightweightShaderPath: Boolean
        get() = useLightweightShaderPath(defaultGraphicsQuality)

    /**
     * Samsung One UI Adaptive Refresh, Xiaomi HyperOS 1 AdaptiveSync, and older Adreno 660 /
     * Mali-G77 / Mali-G78 compositors can flicker or freeze surfaces when an overlay forces
     * `preferredDisplayModeId`. Only modern high-refresh non-OneUI/non-HyperOS flagships (e.g.,
     * REDMAGIC 10 Pro 144Hz) override the preferred display mode directly.
     */
    val allowPreferredDisplayModeOverride: Boolean
        get() = !isEmulator && !isHyperOs1 && !isLegacyFlagshipSoc && !isExynos2100 && !isSamsungOneUi

    /**
     * Samsung One UI punch-hole status bars and HyperOS 1 / legacy SoCs behave more reliably with
     * `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES` than `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`.
     */
    val useShortEdgesCutoutMode: Boolean
        get() = isHyperOs1 || isLegacyFlagshipSoc || isExynos2100 || isSamsungOneUi

    fun effectiveBlurRadiusDp(quality: ResolvedGraphicsQuality = defaultGraphicsQuality): Int =
        when (quality) {
            ResolvedGraphicsQuality.HIGH_QUALITY -> 22
            ResolvedGraphicsQuality.BALANCED -> 14
            ResolvedGraphicsQuality.PERFORMANCE -> 8
        }

    fun maxRefPhotoDimensionPx(quality: ResolvedGraphicsQuality = defaultGraphicsQuality): Int =
        when {
            isEmulator && quality != ResolvedGraphicsQuality.HIGH_QUALITY -> 640
            quality == ResolvedGraphicsQuality.HIGH_QUALITY -> 1080
            quality == ResolvedGraphicsQuality.BALANCED -> 900
            else -> 768
        }

    val maxRefPhotoDimensionPx: Int
        get() = maxRefPhotoDimensionPx(defaultGraphicsQuality)

    fun maxScreenshotDimensionPx(quality: ResolvedGraphicsQuality = defaultGraphicsQuality): Int =
        when {
            isEmulator && quality != ResolvedGraphicsQuality.HIGH_QUALITY -> 640
            quality == ResolvedGraphicsQuality.HIGH_QUALITY -> 1080
            quality == ResolvedGraphicsQuality.BALANCED -> 900
            else -> 720
        }

    val maxScreenshotDimensionPx: Int
        get() = maxScreenshotDimensionPx(defaultGraphicsQuality)

    fun backdropRenderScale(quality: ResolvedGraphicsQuality = defaultGraphicsQuality): Float =
        when {
            isEmulator && quality != ResolvedGraphicsQuality.HIGH_QUALITY -> 0.55f
            quality == ResolvedGraphicsQuality.HIGH_QUALITY -> 1.0f
            quality == ResolvedGraphicsQuality.BALANCED -> 0.85f
            else -> 0.72f
        }

    val backdropRenderScale: Float
        get() = backdropRenderScale(defaultGraphicsQuality)

    fun shouldRunContinuousClock(
        isActivelyAnimating: Boolean,
        quality: ResolvedGraphicsQuality = defaultGraphicsQuality
    ): Boolean = when {
        isEmulator && quality == ResolvedGraphicsQuality.PERFORMANCE -> isActivelyAnimating
        quality == ResolvedGraphicsQuality.PERFORMANCE -> isActivelyAnimating
        else -> true
    }

    fun frameDelayMillis(
        isActivelyAnimating: Boolean,
        quality: ResolvedGraphicsQuality = defaultGraphicsQuality
    ): Long = when {
        isEmulator && quality == ResolvedGraphicsQuality.PERFORMANCE && isActivelyAnimating -> 28L
        isEmulator && quality == ResolvedGraphicsQuality.PERFORMANCE -> 80L
        quality == ResolvedGraphicsQuality.PERFORMANCE && isActivelyAnimating -> 16L
        quality == ResolvedGraphicsQuality.PERFORMANCE -> 48L
        quality == ResolvedGraphicsQuality.BALANCED && isActivelyAnimating -> 8L
        quality == ResolvedGraphicsQuality.BALANCED -> 40L
        isActivelyAnimating -> 0L
        else -> 32L
    }

    fun minFrameIntervalNanos(
        isActivelyAnimating: Boolean,
        quality: ResolvedGraphicsQuality = defaultGraphicsQuality
    ): Long = frameDelayMillis(isActivelyAnimating, quality) * 1_000_000L

    val badgeLabel: String
        get() = when {
            isRedMagic10Pro -> "REDMAGIC 10 Pro · 144Hz"
            isExynos2100 && isSamsungOneUi -> "S21 FE · Exynos 2100"
            isExynos2100 -> "Exynos 2100 · Mali-G78"
            isSnapdragon888 && isSamsungOneUi -> "S21 FE · SD 888"
            isSnapdragon888 && isHyperOs1 -> "SD 888 · HyperOS 1"
            isDimensity1200 && isHyperOs1 -> "Dimensity 1200 · HyperOS 1"
            isSnapdragon888 -> "Snapdragon 888"
            isDimensity1200 -> "Dimensity 1200"
            isHyperOs1 -> "HyperOS 1 Safe"
            isSamsungOneUi -> "Samsung One UI"
            else -> ""
        }
}

/**
 * Adaptive frame pacing, shader tiering, and GPU/WindowManager safety profile with dedicated
 * support for REDMAGIC 10 Pro (SM8750 / 144Hz), Samsung Galaxy S21 FE 5G (Exynos 2100 /
 * Mali-G78 MP14 / One UI), Qualcomm Snapdragon 888 (SM8350 / Adreno 660), MediaTek Dimensity 1200
 * (MT6893 / Mali-G77 MC9), and Xiaomi HyperOS 1.
 */
object RenderPerfProfile {

    private val _userGraphicsQuality = MutableStateFlow(GraphicsQualityTier.AUTO)
    val userGraphicsQuality: StateFlow<GraphicsQualityTier> = _userGraphicsQuality.asStateFlow()

    val activeProfile: HardwareRenderProfile by lazy {
        val socModel = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL.orEmpty() else ""
        } catch (_: Throwable) {
            ""
        }
        val miOsVersion = readSystemProperty("ro.mi.os.version.name")
        val miuiVersionName = readSystemProperty("ro.miui.ui.version.name")
        val oneUiVersion = readSystemProperty("ro.build.version.oneui")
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
            oneUiVersion = oneUiVersion,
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
        oneUiVersion: String = "",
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
        val oneUi = oneUiVersion.lowercase()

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

        // Samsung One UI detection
        val samsungOneUi = !emulator && (
            mfg.contains("samsung") ||
                br.contains("samsung") ||
                oneUi.isNotBlank() ||
                mdl.startsWith("sm-")
            )

        // Samsung Exynos 2100 (S5E9925 / universal2100 / Mali-G78 MP14 / Galaxy S21 FE SM-G990E r9s)
        val exynos2100 = !emulator && !snapdragon888 && (
            chipTokens.contains("exynos2100") ||
                chipTokens.contains("exynos 2100") ||
                chipTokens.contains("s5e9925") ||
                chipTokens.contains("universal2100") ||
                chipTokens.contains("erd2100") ||
                mdl.contains("sm-g990e") ||
                dev == "r9s" ||
                dev.startsWith("r9s") ||
                prod.startsWith("r9s")
            )

        val maliG78 = !emulator && (
            exynos2100 ||
                chipTokens.contains("mali-g78") ||
                chipTokens.contains("malig78") ||
                chipTokens.contains("gs101") ||
                chipTokens.contains("exynos1080")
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
            exynos2100 -> DeviceHardwareTier.EXYNOS_2100
            hyperOs1 -> DeviceHardwareTier.HYPEROS_COMPAT
            else -> DeviceHardwareTier.FLAGSHIP_DEFAULT
        }

        return HardwareRenderProfile(
            tier = tier,
            isEmulator = emulator,
            isSnapdragon888 = snapdragon888,
            isDimensity1200 = dimensity1200,
            isHyperOs1 = hyperOs1,
            isRedMagic10Pro = redMagic10Pro,
            isExynos2100 = exynos2100,
            isSamsungOneUi = samsungOneUi,
            isMaliG78 = maliG78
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

    fun setUserGraphicsQuality(tier: GraphicsQualityTier) {
        _userGraphicsQuality.value = tier
    }

    val effectiveGraphicsQuality: ResolvedGraphicsQuality
        get() = activeProfile.resolveGraphicsQuality(_userGraphicsQuality.value)

    val isEmulator: Boolean
        get() = activeProfile.isEmulator

    val isSnapdragon888: Boolean
        get() = activeProfile.isSnapdragon888

    val isDimensity1200: Boolean
        get() = activeProfile.isDimensity1200

    val isExynos2100: Boolean
        get() = activeProfile.isExynos2100

    val isSamsungOneUi: Boolean
        get() = activeProfile.isSamsungOneUi

    val isHyperOs1: Boolean
        get() = activeProfile.isHyperOs1

    val isLegacyFlagshipSoc: Boolean
        get() = activeProfile.isLegacyFlagshipSoc

    val useLightweightShaderPath: Boolean
        get() = activeProfile.useLightweightShaderPath(effectiveGraphicsQuality)

    val allowPreferredDisplayModeOverride: Boolean
        get() = activeProfile.allowPreferredDisplayModeOverride

    val useShortEdgesCutoutMode: Boolean
        get() = activeProfile.useShortEdgesCutoutMode

    val effectiveBlurRadiusDp: Int
        get() = activeProfile.effectiveBlurRadiusDp(effectiveGraphicsQuality)

    val maxRefPhotoDimensionPx: Int
        get() = activeProfile.maxRefPhotoDimensionPx(effectiveGraphicsQuality)

    val maxScreenshotDimensionPx: Int
        get() = activeProfile.maxScreenshotDimensionPx(effectiveGraphicsQuality)

    val backdropRenderScale: Float
        get() = activeProfile.backdropRenderScale(effectiveGraphicsQuality)

    val hardwareBadgeLabel: String
        get() = activeProfile.badgeLabel

    fun shouldRunContinuousClock(isActivelyAnimating: Boolean): Boolean =
        activeProfile.shouldRunContinuousClock(isActivelyAnimating, effectiveGraphicsQuality)

    fun frameDelayMillis(isActivelyAnimating: Boolean): Long =
        activeProfile.frameDelayMillis(isActivelyAnimating, effectiveGraphicsQuality)

    fun minFrameIntervalNanos(isActivelyAnimating: Boolean): Long =
        activeProfile.minFrameIntervalNanos(isActivelyAnimating, effectiveGraphicsQuality)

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

