package com.liquidglass.gemini.model

import androidx.compose.runtime.Immutable
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class MessageRole {
    USER,
    GEMINI
}

enum class ThreadFilter(val label: String) {
    ALL("All"),
    PINNED("Pinned"),
    WIDGETS("Widgets")
}

@Immutable
data class ConversationMessage(
    val id: String,
    val role: MessageRole,
    val text: String,
    val timestampMs: Long,
    val widget: RichWidgetData? = null
)

@Immutable
data class ConversationThread(
    val id: String,
    val title: String,
    val previewText: String,
    val messages: List<ConversationMessage>,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val isPinned: Boolean = false,
    val sourceAppLabel: String = "",
    val topicAccent: GeminiWidgetType? = null
) {
    val latestWidget: RichWidgetData?
        get() = messages.lastOrNull { it.widget != null }?.widget

    val latestGeminiMessage: ConversationMessage?
        get() = messages.lastOrNull { it.role == MessageRole.GEMINI }

    val turnCount: Int
        get() = messages.size
}

/**
 * Pure Kotlin helpers for thread titles, Masonry layout balancing, search/filter sorting,
 * multi-turn continuation prompts, and relative timestamps.
 */
object ConversationThreadHelper {

    fun deriveTitle(firstPrompt: String, sourceAppLabel: String = ""): String {
        val clean = firstPrompt
            .replace('\n', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.', '?', '!', ',', ':')

        if (clean.isEmpty()) {
            return if (sourceAppLabel.isNotBlank()) "$sourceAppLabel Chat" else "Gemini Session"
        }

        val maxLen = 42
        if (clean.length <= maxLen) return clean.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }

        val clipped = clean.take(maxLen)
        val lastSpace = clipped.lastIndexOf(' ')
        val base = if (lastSpace >= 16) clipped.substring(0, lastSpace) else clipped
        return base.trimEnd(',', ';', ':').replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }
    }

    fun derivePreview(text: String): String {
        val clean = text
            .replace("\r\n", "\n")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        return if (clean.length <= 160) clean else clean.take(157).trimEnd() + "…"
    }

    fun filterAndSortThreads(
        threads: List<ConversationThread>,
        query: String,
        filter: ThreadFilter
    ): List<ConversationThread> {
        val cleanQuery = query.trim()
        return threads
            .asSequence()
            .filter { thread ->
                when (filter) {
                    ThreadFilter.ALL -> true
                    ThreadFilter.PINNED -> thread.isPinned
                    ThreadFilter.WIDGETS -> thread.latestWidget != null
                }
            }
            .filter { thread ->
                if (cleanQuery.isEmpty()) {
                    true
                } else {
                    thread.title.contains(cleanQuery, ignoreCase = true) ||
                        thread.previewText.contains(cleanQuery, ignoreCase = true) ||
                        thread.sourceAppLabel.contains(cleanQuery, ignoreCase = true) ||
                        thread.messages.any { it.text.contains(cleanQuery, ignoreCase = true) }
                }
            }
            .sortedWith(
                compareByDescending<ConversationThread> { it.isPinned }
                    .thenByDescending { it.updatedAtMs }
            )
            .toList()
    }

    /**
     * Distributes threads into 2 staggered Masonry columns while estimating relative card heights
     * so adjacent columns stay visually balanced like the reference Masonry layout.
     */
    fun splitIntoMasonryColumns(
        threads: List<ConversationThread>
    ): Pair<List<ConversationThread>, List<ConversationThread>> {
        val left = mutableListOf<ConversationThread>()
        val right = mutableListOf<ConversationThread>()
        var leftWeight = 0
        var rightWeight = 0

        threads.forEach { thread ->
            val estimatedWeight = 64 +
                (thread.title.length.coerceAtMost(44)) +
                (thread.previewText.length.coerceAtMost(140) / 2) +
                (if (thread.latestWidget != null) 78 else 0) +
                (if (thread.sourceAppLabel.isNotBlank()) 22 else 0)

            if (leftWeight <= rightWeight) {
                left.add(thread)
                leftWeight += estimatedWeight
            } else {
                right.add(thread)
                rightWeight += estimatedWeight
            }
        }
        return left to right
    }

    fun buildContinuationPrompt(
        thread: ConversationThread,
        newUserPrompt: String,
        maxHistoryMessages: Int = 6
    ): String {
        val cleanPrompt = newUserPrompt.trim()
        val history = thread.messages.takeLast(maxHistoryMessages)
        if (history.isEmpty()) return cleanPrompt

        return buildString {
            append("[CONVERSATION HISTORY: ")
            append(thread.title)
            append("]\n")
            history.forEach { msg ->
                val speaker = if (msg.role == MessageRole.USER) "User" else "Gemini"
                append(speaker)
                append(": ")
                append(msg.text.trim().take(360))
                append('\n')
            }
            append("\n[FOLLOW-UP MESSAGE]\n")
            append(cleanPrompt)
        }
    }

    fun formatRelativeTimestamp(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val diffMs = (nowMs - timestampMs).coerceAtLeast(0L)
        if (diffMs < 60_000L) return "Just now"

        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val targetCal = Calendar.getInstance().apply { timeInMillis = timestampMs }

        val sameYear = nowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR)
        val nowDay = nowCal.get(Calendar.DAY_OF_YEAR)
        val targetDay = targetCal.get(Calendar.DAY_OF_YEAR)

        if (sameYear && nowDay == targetDay) {
            return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestampMs))
        }
        if (sameYear && nowDay - targetDay == 1) {
            return "Yesterday"
        }
        val diffDays = diffMs / 86_400_000L
        if (diffDays in 1L..6L) {
            return SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(timestampMs))
        }
        return SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestampMs))
    }
}
