package com.liquidglass.gemini

import com.liquidglass.gemini.live.GeminiRestClient
import com.liquidglass.gemini.system.ExtractedUiElement
import com.liquidglass.gemini.system.ScreenContextFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenContextExtractorTest {

    @Test
    fun compactRole_mapsAndroidWidgetNamesToConciseRoles() {
        assertEquals("Input", ScreenContextFormatter.compactRole("android.widget.EditText"))
        assertEquals("Input", ScreenContextFormatter.compactRole("androidx.appcompat.widget.AppCompatEditText"))
        assertEquals("Button", ScreenContextFormatter.compactRole("com.google.android.material.button.MaterialButton"))
        assertEquals("Switch", ScreenContextFormatter.compactRole("androidx.appcompat.widget.SwitchCompat"))
        assertEquals("CheckBox", ScreenContextFormatter.compactRole("android.widget.CheckBox"))
        assertEquals("Text", ScreenContextFormatter.compactRole("android.widget.TextView"))
        assertEquals("Image", ScreenContextFormatter.compactRole("android.widget.ImageView"))
        assertEquals("List", ScreenContextFormatter.compactRole("androidx.recyclerview.widget.RecyclerView"))
        assertEquals("Web", ScreenContextFormatter.compactRole("android.webkit.WebView"))
        assertEquals("Node", ScreenContextFormatter.compactRole(null))
        assertEquals("Node", ScreenContextFormatter.compactRole("   "))
    }

    @Test
    fun classifyRegion_mapsVerticalCoordinatesCorrectly() {
        assertEquals("top", ScreenContextFormatter.classifyRegion(100, 300, 2400))
        assertEquals("mid", ScreenContextFormatter.classifyRegion(900, 1200, 2400))
        assertEquals("bottom", ScreenContextFormatter.classifyRegion(1900, 2200, 2400))
        assertEquals("", ScreenContextFormatter.classifyRegion(100, 300, 0))
    }

    @Test
    fun sanitizeAndDeduplicate_collapseWhitespaceTruncateAndRemoveDuplicates() {
        assertEquals("Hello world", ScreenContextFormatter.sanitizeText("  Hello   \n\t world  "))
        assertEquals("", ScreenContextFormatter.sanitizeText("   \n  "))

        val longText = "A".repeat(30)
        val truncated = ScreenContextFormatter.sanitizeText(longText, maxLen = 10)
        assertEquals(10, truncated.length)
        assertTrue(truncated.endsWith("…"))

        val deduped = ScreenContextFormatter.deduplicateTextItems(
            listOf("  Inbox  ", "Inbox", "   ", "Drafts", "Sent\nMail", "Sent Mail")
        )
        assertEquals(listOf("Inbox", "Drafts", "Sent Mail"), deduped)
    }

    @Test
    fun buildSnapshot_filtersEmptyDeduplicatesAndFormatsPromptBlock() {
        val elements = listOf(
            ExtractedUiElement(role = "Text", text = "   "),
            ExtractedUiElement(
                role = "Button",
                text = "Send",
                contentDescription = "Send", // identical to text, should be cleared
                isInteractive = true,
                region = "bottom"
            ),
            ExtractedUiElement(
                role = "Button",
                text = "Send",
                contentDescription = "Send",
                isInteractive = true,
                region = "bottom"
            ),
            ExtractedUiElement(
                role = "Input",
                text = "Quarterly budget",
                hintText = "Subject line",
                isEditable = true,
                isFocused = true,
                region = "top"
            ),
            ExtractedUiElement(
                role = "Switch",
                text = "Auto Sync",
                isChecked = true,
                stateDescription = "On",
                region = "mid"
            )
        )

        val snapshot = ScreenContextFormatter.buildSnapshot(
            packageName = "com.example.mail",
            appLabel = "Mail",
            windowTitle = "Compose",
            activityOrClassName = "com.example.mail.ComposeActivity",
            elements = elements,
            capturedAtMs = 123456L
        )

        assertEquals("Mail", snapshot.appLabel)
        assertEquals(3, snapshot.structuredNodes.size)
        assertEquals("", snapshot.structuredNodes[0].contentDescription)
        assertEquals(listOf("Send", "Quarterly budget", "Auto Sync"), snapshot.visibleTextItems)

        val block = snapshot.summaryPromptBlock
        assertTrue(block.startsWith("[VISIBLE SCREEN UI HIERARCHY & METADATA]"))
        assertTrue(block.contains("App: Mail (com.example.mail)"))
        assertTrue(block.contains("Window Title: Compose"))
        assertTrue(block.contains("Screen/Component: ComposeActivity"))
        assertTrue(block.contains("[Button@bottom] (tap) \"Send\""))
        assertTrue(block.contains("[Input@top] *focused* (editable) \"Quarterly budget\" hint=\"Subject line\""))
        assertTrue(block.contains("[Switch@mid] [checked] \"Auto Sync\" state=\"On\""))
        assertFalse(block.contains("desc=\"Send\""))
    }

    @Test
    fun formatPromptBlock_capsVeryLargeHierarchiesAtMaxPromptChars() {
        val manyElements = (1..ScreenContextFormatter.MAX_ELEMENTS).map { idx ->
            ExtractedUiElement(
                role = "Text",
                text = "Item #$idx - " + "detail ".repeat(14),
                region = "mid"
            )
        }

        val block = ScreenContextFormatter.formatPromptBlock(
            packageName = "com.example.catalog",
            appLabel = "Catalog",
            windowTitle = "All Products",
            elements = manyElements
        )

        assertTrue(block.length <= ScreenContextFormatter.MAX_PROMPT_CHARS + 32)
        assertTrue(block.contains("... (truncated)"))
    }

    @Test
    fun buildScreenAwarePrompt_injectsContextWhenPresentAndPreservesPlainWhenEmpty() {
        assertEquals(
            "Summarize this page",
            GeminiRestClient.buildScreenAwarePrompt("  Summarize this page  ", null)
        )
        assertEquals(
            "Summarize this page",
            GeminiRestClient.buildScreenAwarePrompt("Summarize this page", "   ")
        )

        val combined = GeminiRestClient.buildScreenAwarePrompt(
            prompt = "Who sent this?",
            screenContextSummary = "[VISIBLE SCREEN UI HIERARCHY & METADATA]\nApp: Mail"
        )
        assertTrue(combined.contains("[VISIBLE SCREEN UI HIERARCHY & METADATA]"))
        assertTrue(combined.contains("App: Mail"))
        assertTrue(combined.endsWith("[USER PROMPT]\nWho sent this?"))
    }
}
