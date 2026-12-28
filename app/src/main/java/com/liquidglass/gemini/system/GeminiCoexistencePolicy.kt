package com.liquidglass.gemini.system

import com.liquidglass.gemini.model.GeminiCoexistenceMode

/**
 * Pure policy engine deciding when LiquidGlassGemini should auto-hide so it never renders
 * simultaneously over Google's native Gemini app (`com.google.android.apps.bard`) or
 * Google's native Gemini Assistant sheet (dual-UI conflict).
 */
object GeminiCoexistencePolicy {

    const val GOOGLE_BARD_PACKAGE = "com.google.android.apps.bard"
    const val GOOGLE_APP_PACKAGE = "com.google.android.googlequicksearchbox"

    private val IGNORED_TRANSIENT_PACKAGES = setOf(
        "com.android.systemui",
        "com.samsung.android.honeyboard",
        "com.google.android.inputmethod.latin",
        "com.swiftkey.swiftkeyconfigurator",
        "com.touchtype.swiftkey",
        "android"
    )

    fun isTransientSystemOrImePackage(packageName: String?): Boolean {
        val pkg = packageName?.trim()?.lowercase().orEmpty()
        if (pkg.isEmpty()) return true
        return pkg in IGNORED_TRANSIENT_PACKAGES ||
            pkg.contains("inputmethod") ||
            pkg.contains("honeyboard") ||
            pkg.contains("keyboard")
    }

    fun isStandaloneGoogleGeminiApp(packageName: String?): Boolean {
        return packageName?.trim()?.equals(GOOGLE_BARD_PACKAGE, ignoreCase = true) == true
    }

    fun isGoogleAssistantOrGeminiSheet(
        packageName: String?,
        className: String?
    ): Boolean {
        val pkg = packageName?.trim()?.lowercase().orEmpty()
        val cls = className?.trim()?.lowercase().orEmpty()
        if (pkg == GOOGLE_BARD_PACKAGE) return true
        if (pkg != GOOGLE_APP_PACKAGE) return false
        return cls.contains("robin") ||
            cls.contains("bard") ||
            cls.contains("gemini") ||
            cls.contains("assistant") ||
            cls.contains("voiceinteraction") ||
            cls.contains("nga") ||
            cls.contains("opa")
    }

    /**
     * Prevents a permanent visibility deadlock where `onlyShowOnGeminiActivation == true`
     * hides the overlay outside Gemini while `AUTO_HIDE` suppresses it whenever Gemini opens.
     */
    fun resolveSafeActivationSettings(
        onlyShowOnGeminiActivation: Boolean,
        coexistenceMode: GeminiCoexistenceMode
    ): Pair<Boolean, GeminiCoexistenceMode> {
        if (onlyShowOnGeminiActivation && coexistenceMode == GeminiCoexistenceMode.AUTO_HIDE) {
            return false to GeminiCoexistenceMode.AUTO_HIDE
        }
        return onlyShowOnGeminiActivation to coexistenceMode
    }

    /**
     * Returns true when LiquidGlassGemini should smoothly collapse and stay hidden
     * because Google's native Gemini UI owns the foreground.
     */
    fun shouldSuppressOverlay(
        mode: GeminiCoexistenceMode,
        foregroundPackage: String?,
        className: String? = null,
        isGeminiWindowActive: Boolean = false,
        isOverlaySheet: Boolean = false
    ): Boolean {
        val standaloneBard = isStandaloneGoogleGeminiApp(foregroundPackage)
        if (standaloneBard) {
            // Even in REPLACE_ASSISTANT_SHEET mode, tapping Google's standalone Gemini app icon
            // opens Google's full-screen chat Activity on non-root Android; always auto-hide there.
            return true
        }
        return when (mode) {
            GeminiCoexistenceMode.AUTO_HIDE -> {
                isGeminiWindowActive || isGoogleAssistantOrGeminiSheet(foregroundPackage, className)
            }
            GeminiCoexistenceMode.REPLACE_ASSISTANT_SHEET -> {
                // Allow skinning Google's Assistant overlay sheet, but suppress if Google opened
                // a full-screen non-sheet Gemini activity.
                isGeminiWindowActive && !isOverlaySheet &&
                    foregroundPackage?.equals(GOOGLE_APP_PACKAGE, ignoreCase = true) == true &&
                    className?.lowercase()?.contains("robin") == true
            }
        }
    }
}
