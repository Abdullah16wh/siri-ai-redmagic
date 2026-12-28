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

    @Test
    fun `resolveSafeActivationSettings breaks AUTO_HIDE plus onlyShowOnGeminiActivation deadlock`() {
        val (safeOnly, safeMode) = GeminiCoexistencePolicy.resolveSafeActivationSettings(
            onlyShowOnGeminiActivation = true,
            coexistenceMode = GeminiCoexistenceMode.AUTO_HIDE
        )
        assertFalse("AUTO_HIDE must not deadlock with onlyShowOnGeminiActivation=true", safeOnly)
        assertTrue(safeMode == GeminiCoexistenceMode.AUTO_HIDE)

        val (replaceOnly, replaceMode) = GeminiCoexistencePolicy.resolveSafeActivationSettings(
            onlyShowOnGeminiActivation = true,
            coexistenceMode = GeminiCoexistenceMode.REPLACE_ASSISTANT_SHEET
        )
        assertTrue("REPLACE_ASSISTANT_SHEET allows onlyShowOnGeminiActivation=true", replaceOnly)
        assertTrue(replaceMode == GeminiCoexistenceMode.REPLACE_ASSISTANT_SHEET)
    }

    @Test
    fun `default OverlayUiState and summonOverlay never deadlock visibility`() {
        val defaults = com.liquidglass.gemini.model.OverlayUiState()
        assertFalse("Default onlyShowOnGeminiActivation must be false so Orb is visible out-of-the-box", defaults.onlyShowOnGeminiActivation)

        com.liquidglass.gemini.model.OverlayRuntimeBus.setHostAppForeground(true)
        com.liquidglass.gemini.model.OverlayRuntimeBus.setSuppressedByForegroundGemini(true)
        com.liquidglass.gemini.model.OverlayRuntimeBus.summonOverlay(
            initialMode = com.liquidglass.gemini.model.OverlayMode.ASK_BAR,
            badge = "Search or Ask"
        )
        val afterSummon = com.liquidglass.gemini.model.OverlayRuntimeBus.state.value
        assertFalse(afterSummon.isHostAppForeground)
        assertFalse(afterSummon.isSuppressedByForegroundGemini)
        assertTrue(afterSummon.isOverlaySummoned)
    }
}
