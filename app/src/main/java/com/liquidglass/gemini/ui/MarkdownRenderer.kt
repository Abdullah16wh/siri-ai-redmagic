package com.liquidglass.gemini.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.liquidglass.gemini.model.GeminiWidgetAction

/**
 * Lightweight, zero-dependency Markdown parser & Compose renderer tailored for
 * high-contrast Liquid Glass cards on AMOLED displays.
 *
 * Handles:
 * - Stripping outer triple-backtick fences (```` ```markdown ... ``` ````) and stray leading
 *   `markdown` / `md` language headers often copied from Gemini outputs.
 * - `#`, `##`, `###` headings with crisp visual hierarchy.
 * - `**bold**`, `*italic*`, and inline `` `code` `` spans.
 * - Bullet lists (`•`, `-`, `*`) and numbered lists with optional interactive `geo:` place links.
 * - Inner fenced code blocks rendered in frosted monospace pills.
 */
sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class Bullet(val text: String) : MarkdownBlock
    data class Numbered(val number: String, val leadIn: String?, val body: String) : MarkdownBlock
    data class CodeBlock(val language: String?, val code: String) : MarkdownBlock
}

sealed interface InlineMarkdownSpan {
    data class Plain(val text: String) : InlineMarkdownSpan
    data class Bold(val text: String) : InlineMarkdownSpan
    data class Italic(val text: String) : InlineMarkdownSpan
    data class Code(val text: String) : InlineMarkdownSpan
}

object MarkdownParser {

    private val OPENING_FENCE_REGEX = Regex("""^```([a-zA-Z0-9_+-]*)\s*$""")
    private val HEADING_REGEX = Regex("""^(#{1,3})\s+(.+)$""")
    private val NUMBERED_REGEX = Regex("""^(\d+)[.)]\s+(.+)$""")
    private val BULLET_REGEX = Regex("""^[•\-*]\s+(.+)$""")
    private val HORIZONTAL_RULE_REGEX = Regex("""^([-*_])\1{2,}\s*$""")

    /**
     * Strips outer triple-backtick markdown wrappers (e.g. ```` ```markdown\n...\n``` ````)
     * as well as stray leading `"markdown"` / `"md"` language labels when followed by
     * Markdown syntax.
     */
    fun stripOuterMarkdownFences(raw: String): String {
        var text = raw.replace("\r\n", "\n").trim()
        if (text.isEmpty()) return ""

        // Strip outer ```markdown ... ``` or ``` ... ``` fence if it wraps the whole block
        val lines = text.lines()
        if (lines.size >= 2) {
            val firstTrim = lines.first().trim()
            val lastTrim = lines.last().trim()
            val openMatch = OPENING_FENCE_REGEX.matchEntire(firstTrim)
            if (openMatch != null && lastTrim == "```") {
                val lang = openMatch.groupValues[1].lowercase()
                if (lang.isEmpty() || lang == "markdown" || lang == "md" || lang == "txt" || lang == "text") {
                    text = lines.subList(1, lines.size - 1).joinToString("\n").trim()
                }
            } else if (openMatch != null) {
                val lang = openMatch.groupValues[1].lowercase()
                if (lang == "markdown" || lang == "md") {
                    // Streaming response that hasn't emitted its closing fence yet
                    text = lines.drop(1).joinToString("\n").trim()
                }
            }
        }

        // Strip stray bare "markdown" or "md" header line (common in Gemini scraped/copied output)
        val afterFenceLines = text.lines()
        if (afterFenceLines.size >= 2) {
            val firstLower = afterFenceLines.first().trim().lowercase()
            if (firstLower == "markdown" || firstLower == "md") {
                val nextNonBlank = afterFenceLines.drop(1).firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                val looksLikeMarkdown = nextNonBlank.startsWith("#") ||
                    nextNonBlank.startsWith("-") ||
                    nextNonBlank.startsWith("*") ||
                    nextNonBlank.startsWith("•") ||
                    nextNonBlank.contains("**") ||
                    nextNonBlank.contains("`") ||
                    NUMBERED_REGEX.matches(nextNonBlank)
                if (looksLikeMarkdown) {
                    text = afterFenceLines.drop(1).joinToString("\n").trim()
                }
            }
        }

        return text
    }

    fun parseBlocks(raw: String): List<MarkdownBlock> {
        val cleaned = stripOuterMarkdownFences(raw)
        if (cleaned.isEmpty()) return emptyList()

        val lines = cleaned.lines()
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0
        while (i < lines.size) {
            val rawLine = lines[i]
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || HORIZONTAL_RULE_REGEX.matches(trimmed)) {
                i++
                continue
            }

            // Inner fenced code block
            val fenceMatch = OPENING_FENCE_REGEX.matchEntire(trimmed)
            if (fenceMatch != null) {
                val lang = fenceMatch.groupValues[1].takeIf { it.isNotBlank() }
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && lines[i].trim() != "```") {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size && lines[i].trim() == "```") {
                    i++
                }
                val codeBody = codeLines.joinToString("\n").trimEnd()
                if (codeBody.isNotEmpty()) {
                    blocks.add(MarkdownBlock.CodeBlock(language = lang, code = codeBody))
                }
                continue
            }

            // Headings (#, ##, ###)
            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length.coerceIn(1, 3)
                val title = headingMatch.groupValues[2].trim().trimEnd('#').trim()
                if (title.isNotEmpty()) {
                    blocks.add(MarkdownBlock.Heading(level = level, text = title))
                }
                i++
                continue
            }

            // Numbered list item
            val numMatch = NUMBERED_REGEX.matchEntire(trimmed)
            if (numMatch != null) {
                val num = numMatch.groupValues[1]
                val content = numMatch.groupValues[2].trim()
                val colonIdx = content.indexOf(':')
                if (colonIdx in 2..36 && !content.substring(0, colonIdx).contains("http")) {
                    val lead = content.substring(0, colonIdx + 1)
                    val rest = content.substring(colonIdx + 1).trimStart()
                    blocks.add(MarkdownBlock.Numbered(number = num, leadIn = lead, body = rest))
                } else {
                    blocks.add(MarkdownBlock.Numbered(number = num, leadIn = null, body = content))
                }
                i++
                continue
            }

            // Bullet list item
            val bulletMatch = BULLET_REGEX.matchEntire(trimmed)
            if (bulletMatch != null) {
                blocks.add(MarkdownBlock.Bullet(bulletMatch.groupValues[1].trim()))
                i++
                continue
            }

            // Plain paragraph
            blocks.add(MarkdownBlock.Paragraph(trimmed))
            i++
        }

        return blocks
    }

    /**
     * Parses inline `` `code` ``, `**bold**`, and `*italic*` spans cleanly without regex backtracking.
     */
    fun parseInlineSpans(text: String): List<InlineMarkdownSpan> {
        if (text.isEmpty()) return emptyList()
        val spans = mutableListOf<InlineMarkdownSpan>()
        val plainBuffer = StringBuilder()
        var i = 0
        val n = text.length

        fun flushPlain() {
            if (plainBuffer.isNotEmpty()) {
                spans.add(InlineMarkdownSpan.Plain(plainBuffer.toString()))
                plainBuffer.setLength(0)
            }
        }

        while (i < n) {
            val ch = text[i]
            // Inline code: `...`
            if (ch == '`') {
                val close = text.indexOf('`', i + 1)
                if (close > i + 1) {
                    flushPlain()
                    spans.add(InlineMarkdownSpan.Code(text.substring(i + 1, close)))
                    i = close + 1
                    continue
                }
            }
            // Bold: **...**
            if (ch == '*' && i + 1 < n && text[i + 1] == '*') {
                val close = text.indexOf("**", i + 2)
                if (close > i + 2) {
                    flushPlain()
                    spans.add(InlineMarkdownSpan.Bold(text.substring(i + 2, close)))
                    i = close + 2
                    continue
                }
            }
            // Italic: *...* (single star, not followed by whitespace)
            if (ch == '*' && i + 1 < n && text[i + 1] != '*' && !text[i + 1].isWhitespace()) {
                val close = text.indexOf('*', i + 1)
                if (close > i + 1 && !text[close - 1].isWhitespace()) {
                    flushPlain()
                    spans.add(InlineMarkdownSpan.Italic(text.substring(i + 1, close)))
                    i = close + 1
                    continue
                }
            }
            plainBuffer.append(ch)
            i++
        }
        flushPlain()
        return spans
    }
}

private fun buildStyledInlineMarkdown(
    text: String,
    baseColor: Color,
    baseWeight: FontWeight,
    textShadow: Shadow
): AnnotatedString {
    val spans = MarkdownParser.parseInlineSpans(text)
    return buildAnnotatedString {
        for (span in spans) {
            when (span) {
                is InlineMarkdownSpan.Plain -> {
                    withStyle(
                        SpanStyle(
                            fontWeight = baseWeight,
                            color = baseColor,
                            shadow = textShadow
                        )
                    ) {
                        append(span.text)
                    }
                }
                is InlineMarkdownSpan.Bold -> {
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            shadow = textShadow
                        )
                    ) {
                        append(span.text)
                    }
                }
                is InlineMarkdownSpan.Italic -> {
                    withStyle(
                        SpanStyle(
                            fontWeight = baseWeight,
                            fontStyle = FontStyle.Italic,
                            color = baseColor,
                            shadow = textShadow
                        )
                    ) {
                        append(span.text)
                    }
                }
                is InlineMarkdownSpan.Code -> {
                    withStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFE6F4FF),
                            background = Color(0x33FFFFFF)
                        )
                    ) {
                        append(" ${span.text} ")
                    }
                }
            }
        }
    }
}

@Composable
fun MarkdownGlassText(
    text: String,
    isPlaceholder: Boolean,
    onWidgetAction: (GeminiWidgetAction) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val blocks = remember(text) { MarkdownParser.parseBlocks(text) }
    val primaryColor = Color.White.copy(alpha = if (isPlaceholder) 0.84f else 0.98f)
    val secondaryColor = Color.White.copy(alpha = if (isPlaceholder) 0.72f else 0.88f)
    val indexColor = Color.White.copy(alpha = 0.70f)
    val textShadow = remember {
        Shadow(
            color = Color(0x6E000000),
            offset = Offset(0f, 1.4f),
            blurRadius = 5f
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val fontSize = when (block.level) {
                        1 -> 18.sp
                        2 -> 16.5.sp
                        else -> 15.5.sp
                    }
                    val lineHeight = when (block.level) {
                        1 -> 23.sp
                        2 -> 21.5.sp
                        else -> 20.5.sp
                    }
                    val weight = if (block.level == 1) FontWeight.Bold else FontWeight.SemiBold
                    val annotated = remember(block.text, block.level) {
                        buildStyledInlineMarkdown(
                            text = block.text,
                            baseColor = Color.White,
                            baseWeight = weight,
                            textShadow = textShadow
                        )
                    }
                    Text(
                        text = annotated,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        letterSpacing = (-0.25).sp,
                        modifier = Modifier.padding(top = if (block.level == 1) 2.dp else 4.dp)
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    val baseWeight = if (isPlaceholder) FontWeight.Medium else FontWeight.Normal
                    val annotated = remember(block.text, isPlaceholder) {
                        buildStyledInlineMarkdown(
                            text = block.text,
                            baseColor = primaryColor,
                            baseWeight = baseWeight,
                            textShadow = textShadow
                        )
                    }
                    Text(
                        text = annotated,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 15.sp,
                        lineHeight = 21.sp
                    )
                }

                is MarkdownBlock.Bullet -> {
                    Row(
                        modifier = Modifier.padding(start = 2.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Text(
                            text = "•",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(shadow = textShadow),
                            color = secondaryColor
                        )
                        val annotated = remember(block.text) {
                            buildStyledInlineMarkdown(
                                text = block.text,
                                baseColor = primaryColor,
                                baseWeight = FontWeight.Normal,
                                textShadow = textShadow
                            )
                        }
                        Text(
                            text = annotated,
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Numbered -> {
                    val cleanLead = block.leadIn?.replace("**", "")?.trimEnd(':')?.trim()
                    val rowModifier = if (!cleanLead.isNullOrBlank()) {
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onWidgetAction(
                                    GeminiWidgetAction.OpenActionUri(
                                        uri = "geo:0,0?q=${Uri.encode(cleanLead)}",
                                        label = cleanLead
                                    )
                                )
                            }
                            .padding(vertical = 2.dp)
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    Row(
                        modifier = rowModifier,
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${block.number}.",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(shadow = textShadow),
                            color = indexColor,
                            modifier = Modifier.width(20.dp)
                        )
                        val annotated = remember(block) {
                            buildAnnotatedString {
                                if (!block.leadIn.isNullOrBlank()) {
                                    append(
                                        buildStyledInlineMarkdown(
                                            text = block.leadIn,
                                            baseColor = Color.White,
                                            baseWeight = FontWeight.SemiBold,
                                            textShadow = textShadow
                                        )
                                    )
                                    if (block.body.isNotEmpty()) append(" ")
                                }
                                append(
                                    buildStyledInlineMarkdown(
                                        text = block.body,
                                        baseColor = secondaryColor,
                                        baseWeight = FontWeight.Normal,
                                        textShadow = textShadow
                                    )
                                )
                            }
                        }
                        Text(
                            text = annotated,
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.CodeBlock -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x5906080E))
                            .border(
                                width = 0.75.dp,
                                color = Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (!block.language.isNullOrBlank()) {
                                Text(
                                    text = block.language.uppercase(),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.6.sp,
                                    color = Color.White.copy(alpha = 0.56f)
                                )
                            }
                            Text(
                                text = block.code,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = Color(0xFFE6F4FF),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }
            }
        }
    }
}
