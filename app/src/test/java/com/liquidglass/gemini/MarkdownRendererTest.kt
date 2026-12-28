package com.liquidglass.gemini

import com.liquidglass.gemini.ui.InlineMarkdownSpan
import com.liquidglass.gemini.ui.MarkdownBlock
import com.liquidglass.gemini.ui.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownRendererTest {

    @Test
    fun `stripOuterMarkdownFences strips fenced markdown wrapper and stray bare markdown label`() {
        val fenced = """
            ```markdown
            # Task: Build & Upgrade
            Use `RuntimeShader` for glass.
            ```
        """.trimIndent()

        val stripped = MarkdownParser.stripOuterMarkdownFences(fenced)
        assertTrue(stripped.startsWith("# Task: Build & Upgrade"))
        assertTrue(!stripped.contains("```"))

        val bareLabel = """
            markdown
            # Task: Build & Upgrade "LiquidGlassGemini"
            You are a senior engineer specializing in AGSL (`RuntimeShader`).
        """.trimIndent()
        val strippedBare = MarkdownParser.stripOuterMarkdownFences(bareLabel)
        assertTrue(strippedBare.startsWith("# Task: Build & Upgrade"))
        assertTrue(!strippedBare.lowercase().startsWith("markdown"))
    }

    @Test
    fun `parseBlocks parses headings bullets numbered lists and fenced code blocks`() {
        val sample = """
            markdown
            # LiquidGlassGemini
            ## Shader Fixes
            - Clamp UV inside `resolution`
            1. Mali-G78: Zero loops in lightweight path.
            ```glsl
            float2 uv = clamp(p, float2(1.0), resolution - float2(1.0));
            ```
        """.trimIndent()

        val blocks = MarkdownParser.parseBlocks(sample)
        assertEquals(5, blocks.size)
        assertEquals(MarkdownBlock.Heading(1, "LiquidGlassGemini"), blocks[0])
        assertEquals(MarkdownBlock.Heading(2, "Shader Fixes"), blocks[1])
        assertEquals(MarkdownBlock.Bullet("Clamp UV inside `resolution`"), blocks[2])
        assertEquals(
            MarkdownBlock.Numbered("1", "Mali-G78:", "Zero loops in lightweight path."),
            blocks[3]
        )
        val codeBlock = blocks[4] as MarkdownBlock.CodeBlock
        assertEquals("glsl", codeBlock.language)
        assertTrue(codeBlock.code.contains("clamp(p"))
    }

    @Test
    fun `parseInlineSpans parses bold italic and inline code accurately`() {
        val spans = MarkdownParser.parseInlineSpans(
            "Use **AGSL** (`RuntimeShader`) with *smooth* refraction."
        )
        assertEquals(
            listOf(
                InlineMarkdownSpan.Plain("Use "),
                InlineMarkdownSpan.Bold("AGSL"),
                InlineMarkdownSpan.Plain(" ("),
                InlineMarkdownSpan.Code("RuntimeShader"),
                InlineMarkdownSpan.Plain(") with "),
                InlineMarkdownSpan.Italic("smooth"),
                InlineMarkdownSpan.Plain(" refraction.")
            ),
            spans
        )
    }
}
