package com.liquidglass.gemini

import com.liquidglass.gemini.model.GeminiCoexistenceMode
import com.liquidglass.gemini.system.GeminiCoexistencePolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiCoexistencePolicyTest {

    @Test
    fun `AUTO_HIDE suppresses overlay on standalone Bard app and Google Assistant Gemini sheet`() {
        assertTrue(
            GeminiCoexistencePolicy.shouldSuppressOverlay(
                mode = GeminiCoexistenceMode.AUTO_HIDE,
                foregroundPackage = GeminiCoexistencePolicy.GOOGLE_BARD_PACKAGE,
                className = "com.google.android.apps.bard.shellapp.BardEntryPointActivity",
                isGeminiWindowActive = true,
                isOverlaySheet = false
            )
        )
        assertTrue(
            GeminiCoexistencePolicy.shouldSuppressOverlay(
                mode = GeminiCoexistenceMode.AUTO_HIDE,
                foregroundPackage = GeminiCoexistencePolicy.GOOGLE_APP_PACKAGE,
                className = "com.google.android.apps.search.assistant.surfaces.voice.robin.RobinSheetActivity",
                isGeminiWindowActive = true,
                isOverlaySheet = true
            )
        )
        assertFalse(
            GeminiCoexistencePolicy.shouldSuppressOverlay(
                mode = GeminiCoexistenceMode.AUTO_HIDE,
                foregroundPackage = "com.spotify.music",
                className = "com.spotify.music.MainActivity",
                isGeminiWindowActive = false,
                isOverlaySheet = false
            )
        )
    }

    @Test
    fun `REPLACE_ASSISTANT_SHEET still auto-hides standalone Bard app while allowing assistant sheet`() {
        assertTrue(
            GeminiCoexistencePolicy.shouldSuppressOverlay(
                mode = GeminiCoexistenceMode.REPLACE_ASSISTANT_SHEET,
                foregroundPackage = GeminiCoexistencePolicy.GOOGLE_BARD_PACKAGE,
                className = "com.google.android.apps.bard.shellapp.BardEntryPointActivity",
                isGeminiWindowActive = true,
                isOverlaySheet = false
            )
        )
        assertFalse(
            GeminiCoexistencePolicy.shouldSuppressOverlay(
                mode = GeminiCoexistenceMode.REPLACE_ASSISTANT_SHEET,
                foregroundPackage = GeminiCoexistencePolicy.GOOGLE_APP_PACKAGE,
                className = "com.google.android.apps.search.assistant.surfaces.voice.robin.RobinSheetActivity",
                isGeminiWindowActive = true,
                isOverlaySheet = true
            )
        )
    }

    @Test
    fun `transient IME and SystemUI packages do not accidentally clear suppression`() {
        assertTrue(GeminiCoexistencePolicy.isTransientSystemOrImePackage("com.samsung.android.honeyboard"))
        assertTrue(GeminiCoexistencePolicy.isTransientSystemOrImePackage("com.google.android.inputmethod.latin"))
        assertTrue(GeminiCoexistencePolicy.isTransientSystemOrImePackage("com.android.systemui"))
        assertFalse(GeminiCoexistencePolicy.isTransientSystemOrImePackage("com.android.chrome"))
    }
}
