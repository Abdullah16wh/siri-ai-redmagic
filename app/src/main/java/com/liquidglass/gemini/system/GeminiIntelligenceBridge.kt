package com.liquidglass.gemini.system

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.runtime.Immutable
import com.liquidglass.gemini.model.VoiceSessionState

/**
 * Live state snapshot extracted from an active Google Gemini Intelligence window
 * (`com.google.android.apps.bard` or the `com.google.android.googlequicksearchbox`
 * Gemini/Robin/Assistant overlay).
 */
@Immutable
data class GeminiIntelligenceSnapshot(
    val isGeminiActive: Boolean = false,
    val isOverlaySheet: Boolean = false,
    val sourcePackage: String = "",
    val windowClassName: String = "",
    val voiceState: VoiceSessionState = VoiceSessionState.IDLE,
    val latestUserPrompt: String = "",
    val latestResponseText: String = "",
    val hasEditableInput: Boolean = false,
    val hasMicButton: Boolean = false,
    val lowerSheetTopPx: Int = -1,
    val screenHeightPx: Int = 0
)

/**
 * Pure Kotlin classifier & text-filtering logic for detecting Google Gemini Intelligence
 * activation and extracting live prompts/responses from Accessibility node trees.
 * Kept pure so Robolectric / JVM unit tests can verify every edge case deterministically.
 */
object GeminiIntelligenceAnalyzer {

    const val GEMINI_APP_PACKAGE = "com.google.android.apps.bard"
    const val GOOGLE_APP_PACKAGE = "com.google.android.googlequicksearchbox"

    private val GEMINI_CLASS_MARKERS = listOf(
        "robin",
        "gemini",
        "assistant",
        "assist",
        "voiceplate",
        "nga",
        "opa",
        "tng.assistant",
        "bard"
    )

    private val GEMINI_UI_TEXT_MARKERS = listOf(
        "ask gemini",
        "gemini live",
        "talk live",
        "go live",
        "hey google",
        "ask about screen",
        "ask about this screen",
        "ask about this video",
        "ask about this pdf",
        "share screen with live",
        "gemini can make mistakes"
    )

    private val LISTENING_MARKERS = listOf(
        "listening",
        "speak now",
        "say something",
        "listening…",
        "stop listening",
        "gemini live is listening",
        "live session active"
    )

    private val THINKING_MARKERS = listOf(
        "thinking",
        "just a sec",
        "working on it",
        "stop response",
        "stop generating",
        "show thinking"
    )

    private val SPEAKING_MARKERS = listOf(
        "stop speaking",
        "pause response",
        "mute gemini",
        "end live"
    )

    private val BOILERPLATE_EXACT = setOf(
        "gemini",
        "ask gemini",
        "ask anything",
        "search or ask",
        "type, talk, or share a photo",
        "gemini live",
        "talk live",
        "go live",
        "live",
        "send",
        "submit",
        "use microphone",
        "microphone",
        "voice input",
        "add image",
        "add file",
        "camera",
        "gallery",
        "more options",
        "close",
        "back",
        "new chat",
        "open app",
        "expand",
        "share",
        "copy",
        "good response",
        "bad response",
        "listen",
        "modify response",
        "drafts",
        "sources",
        "ask about screen",
        "ask about this screen",
        "ask about this video",
        "share screen with live",
        "thinking",
        "show thinking",
        "listening",
        "listening…",
        "speak now",
        "google",
        "double-check response",
        "gemini can make mistakes, so double-check it.",
        "gemini can make mistakes, including about people, so double-check its responses.",
        "gemini apps activity"
    )

    private val BOILERPLATE_PREFIXES = listOf(
        "gemini can make mistakes",
        "double-check",
        "ask about ",
        "share screen",
        "open in ",
        "suggested ",
        "try asking"
    )

    data class RawNodeText(
        val text: String,
        val contentDescription: String = "",
        val hintText: String = "",
        val className: String = "",
        val isEditable: Boolean = false,
        val isClickable: Boolean = false
    )

    /**
     * Quick check on package/class/window title to decide if an event or window belongs
     * to Google Gemini Intelligence (either the standalone Gemini app or the system Gemini
     * overlay sheet hosted by Google App / Robin).
     */
    fun isGeminiWindowCandidate(
        packageName: String?,
        className: String? = null,
        windowTitle: String? = null,
        visibleHints: List<String> = emptyList()
    ): Boolean {
        val pkg = packageName?.trim().orEmpty()
        if (pkg.isEmpty()) return false
        if (pkg == GEMINI_APP_PACKAGE) return true
        if (pkg != GOOGLE_APP_PACKAGE) return false

        val clsLower = className?.lowercase().orEmpty()
        val titleLower = windowTitle?.lowercase().orEmpty()
        if (GEMINI_CLASS_MARKERS.any { clsLower.contains(it) }) {
            return true
        }
        if (titleLower.contains("gemini") || titleLower.contains("assistant")) {
            return true
        }
        return visibleHints.any { hint ->
            val lower = hint.lowercase()
            GEMINI_UI_TEXT_MARKERS.any { marker -> lower.contains(marker) }
        }
    }

    /**
     * Classifies the live Gemini Intelligence state and extracts the latest assistant
     * response text from a flattened list of visible nodes collected from a Gemini window.
     */
    fun analyzeGeminiNodes(
        packageName: String,
        windowClassName: String,
        windowTitle: String,
        isOverlaySheet: Boolean,
        nodes: List<RawNodeText>,
        lastKnownPrompt: String = ""
    ): GeminiIntelligenceSnapshot {
        val signalPool = buildList(nodes.size * 2) {
            if (windowTitle.isNotBlank()) add(windowTitle)
            for (n in nodes) {
                if (n.text.isNotBlank()) add(n.text)
                if (n.contentDescription.isNotBlank()) add(n.contentDescription)
                if (n.hintText.isNotBlank()) add(n.hintText)
            }
        }

        val isGemini = isGeminiWindowCandidate(
            packageName = packageName,
            className = windowClassName,
            windowTitle = windowTitle,
            visibleHints = signalPool
        )
        if (!isGemini) {
            return GeminiIntelligenceSnapshot(isGeminiActive = false)
        }

        val lowerSignals = signalPool.map { it.lowercase() }
        val isListening = lowerSignals.any { s -> LISTENING_MARKERS.any { s.contains(it) } }
        val isThinking = lowerSignals.any { s -> THINKING_MARKERS.any { s.contains(it) } }
        val isSpeaking = lowerSignals.any { s -> SPEAKING_MARKERS.any { s.contains(it) } }

        val voiceState = when {
            isSpeaking -> VoiceSessionState.SPEAKING
            isListening -> VoiceSessionState.LISTENING
            isThinking -> VoiceSessionState.THINKING
            else -> VoiceSessionState.IDLE
        }

        val hasEditable = nodes.any { it.isEditable || it.className.contains("EditText", ignoreCase = true) }
        val hasMic = nodes.any { n ->
            val d = (n.contentDescription + " " + n.text).lowercase()
            n.isClickable && (d.contains("mic") || d.contains("voice") || d.contains("talk live") || d.contains("go live"))
        }

        val normalizedPrompt = lastKnownPrompt.trim()
        val editableText = nodes.firstOrNull {
            (it.isEditable || it.className.contains("EditText", ignoreCase = true)) && it.text.isNotBlank()
        }?.text?.trim().orEmpty()

        val contentParagraphs = LinkedHashSet<String>()
        for (node in nodes) {
            if (node.isEditable || node.className.contains("EditText", ignoreCase = true)) continue
            if (node.isClickable && node.text.length < 28) continue
            val clean = node.text.trim().replace(Regex("\\s+"), " ")
            if (clean.length < 14) continue
            if (isBoilerplateChrome(clean)) continue
            if (normalizedPrompt.isNotEmpty() && clean.equals(normalizedPrompt, ignoreCase = true)) continue
            contentParagraphs.add(clean)
        }

        val responseText = contentParagraphs.toList()
            .takeLast(4)
            .joinToString("\n\n")
            .take(1200)

        return GeminiIntelligenceSnapshot(
            isGeminiActive = true,
            isOverlaySheet = isOverlaySheet,
            sourcePackage = packageName,
            windowClassName = windowClassName,
            voiceState = voiceState,
            latestUserPrompt = editableText.ifBlank { normalizedPrompt },
            latestResponseText = responseText,
            hasEditableInput = hasEditable,
            hasMicButton = hasMic
        )
    }

    fun isBoilerplateChrome(text: String): Boolean {
        val lower = text.trim().lowercase()
        if (lower in BOILERPLATE_EXACT) return true
        if (BOILERPLATE_PREFIXES.any { lower.startsWith(it) }) return true
        // Single short word or timestamp like "12:45 PM"
        if (lower.matches(Regex("^\\d{1,2}:\\d{2}(\\s?[ap]m)?$"))) return true
        return false
    }

    /**
     * Resolves the top Y coordinate (in screen px) of Google's lower Gemini Intelligence bar/sheet
     * from the Gemini Accessibility window bounds and visible interactive nodes in the lower portion
     * of the display. Returns -1 if no lower-sheet bound could be confidently isolated.
     */
    fun computeLowerSheetTopPx(
        screenHeightPx: Int,
        windowTopPx: Int,
        windowBottomPx: Int,
        lowerNodeTopsPx: List<Int>
    ): Int {
        if (screenHeightPx <= 0) return -1
        val minSheetTop = (screenHeightPx * 0.42f).toInt()
        val maxSheetTop = (screenHeightPx * 0.90f).toInt()

        var bestTop = Int.MAX_VALUE
        // If the Gemini Accessibility window itself is a bottom-anchored sheet, trust its top bound
        if (windowTopPx in minSheetTop..maxSheetTop && windowBottomPx >= (screenHeightPx * 0.85f).toInt()) {
            bestTop = windowTopPx
        }
        // Inspect interactive / text nodes placed in the lower region of the screen
        for (nodeTop in lowerNodeTopsPx) {
            if (nodeTop in minSheetTop..maxSheetTop && nodeTop < bestTop) {
                bestTop = nodeTop
            }
        }
        return if (bestTop == Int.MAX_VALUE) -1 else bestTop
    }
}

/**
 * Real-time Accessibility bridge between [com.liquidglass.gemini.service.LiquidGlassOverlayService]
 * and Google Gemini Intelligence. Inspects active Accessibility windows to detect Gemini activation,
 * mirrors Gemini's live listening/thinking/response output into Liquid Glass, and forwards typed
 * prompts or voice clicks straight into Gemini's native input bar.
 */
object GeminiIntelligenceBridge {

    private const val MAX_DEPTH = 16
    private const val MAX_NODES = 110

    fun isEventFromGeminiCandidate(event: AccessibilityEvent?): Boolean {
        if (event == null) return false
        val pkg = event.packageName?.toString()
        val cls = event.className?.toString()
        val eventTexts = event.text?.mapNotNull { it?.toString() }.orEmpty()
        return GeminiIntelligenceAnalyzer.isGeminiWindowCandidate(
            packageName = pkg,
            className = cls,
            windowTitle = event.contentDescription?.toString(),
            visibleHints = eventTexts
        )
    }

    /**
     * Scans active Accessibility windows for a live Google Gemini Intelligence window
     * (either the floating Robin/Gemini system overlay or the standalone Gemini app)
     * and extracts its live state & latest response text.
     */
    fun inspectActiveGemini(
        service: AccessibilityService,
        lastKnownPrompt: String = ""
    ): GeminiIntelligenceSnapshot {
        val ownPackage = service.packageName
        val windows = runCatching { service.windows }.getOrNull().orEmpty()
        val displayHeight = service.resources.displayMetrics.heightPixels.coerceAtLeast(1)

        val candidateWindows = windows
            .filter { win ->
                val root = win.root ?: return@filter false
                val pkg = root.packageName?.toString().orEmpty()
                pkg != ownPackage &&
                    (pkg == GeminiIntelligenceAnalyzer.GEMINI_APP_PACKAGE ||
                        pkg == GeminiIntelligenceAnalyzer.GOOGLE_APP_PACKAGE)
            }
            .sortedWith(
                compareByDescending<AccessibilityWindowInfo> { it.isActive }
                    .thenByDescending { it.isFocused }
                    .thenByDescending { it.layer }
            )

        for (win in candidateWindows) {
            val root = win.root ?: continue
            val pkg = root.packageName?.toString().orEmpty()
            val title = win.title?.toString().orEmpty()
            val cls = root.className?.toString().orEmpty()
            val bounds = android.graphics.Rect()
            win.getBoundsInScreen(bounds)
            val isOverlaySheet = pkg == GeminiIntelligenceAnalyzer.GOOGLE_APP_PACKAGE ||
                bounds.height() < (displayHeight * 0.92f).toInt()

            val nodes = ArrayList<GeminiIntelligenceAnalyzer.RawNodeText>(48)
            val lowerNodeTops = ArrayList<Int>(24)
            collectRawNodes(root, depth = 0, out = nodes, lowerNodeTops = lowerNodeTops, displayHeight = displayHeight)

            val snapshot = GeminiIntelligenceAnalyzer.analyzeGeminiNodes(
                packageName = pkg,
                windowClassName = cls,
                windowTitle = title,
                isOverlaySheet = isOverlaySheet,
                nodes = nodes,
                lastKnownPrompt = lastKnownPrompt
            )
            if (snapshot.isGeminiActive) {
                val detectedTop = GeminiIntelligenceAnalyzer.computeLowerSheetTopPx(
                    screenHeightPx = displayHeight,
                    windowTopPx = bounds.top,
                    windowBottomPx = bounds.bottom,
                    lowerNodeTopsPx = lowerNodeTops
                )
                return snapshot.copy(
                    lowerSheetTopPx = detectedTop,
                    screenHeightPx = displayHeight
                )
            }
        }

        // Fallback to rootInActiveWindow if service.windows wasn't populated yet
        val activeRoot = runCatching { service.rootInActiveWindow }.getOrNull()
        if (activeRoot != null) {
            val pkg = activeRoot.packageName?.toString().orEmpty()
            if (pkg != ownPackage &&
                (pkg == GeminiIntelligenceAnalyzer.GEMINI_APP_PACKAGE ||
                    pkg == GeminiIntelligenceAnalyzer.GOOGLE_APP_PACKAGE)
            ) {
                val rootBounds = android.graphics.Rect()
                activeRoot.getBoundsInScreen(rootBounds)
                val nodes = ArrayList<GeminiIntelligenceAnalyzer.RawNodeText>(48)
                val lowerNodeTops = ArrayList<Int>(24)
                collectRawNodes(activeRoot, depth = 0, out = nodes, lowerNodeTops = lowerNodeTops, displayHeight = displayHeight)
                val snapshot = GeminiIntelligenceAnalyzer.analyzeGeminiNodes(
                    packageName = pkg,
                    windowClassName = activeRoot.className?.toString().orEmpty(),
                    windowTitle = "",
                    isOverlaySheet = pkg == GeminiIntelligenceAnalyzer.GOOGLE_APP_PACKAGE,
                    nodes = nodes,
                    lastKnownPrompt = lastKnownPrompt
                )
                if (snapshot.isGeminiActive) {
                    val detectedTop = GeminiIntelligenceAnalyzer.computeLowerSheetTopPx(
                        screenHeightPx = displayHeight,
                        windowTopPx = rootBounds.top,
                        windowBottomPx = rootBounds.bottom,
                        lowerNodeTopsPx = lowerNodeTops
                    )
                    return snapshot.copy(
                        lowerSheetTopPx = detectedTop,
                        screenHeightPx = displayHeight
                    )
                }
            }
        }

        return GeminiIntelligenceSnapshot(isGeminiActive = false, screenHeightPx = displayHeight)
    }

    /**
     * Injects a typed prompt from our Liquid Glass Ask Bar directly into an open Google Gemini
     * Intelligence window's EditText and clicks its Send button via Accessibility actions.
     *
     * @return true if the prompt was injected into Gemini's input field.
     */
    fun forwardPromptToActiveGemini(
        service: AccessibilityService,
        prompt: String
    ): Boolean {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return false
        val root = findGeminiRootNode(service) ?: return false

        val inputNode = findFirstNode(root) { node ->
            node.isVisibleToUser &&
                !node.isPassword &&
                (node.isEditable || node.className?.toString()?.contains("EditText", ignoreCase = true) == true)
        } ?: return false

        inputNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, trimmed)
        }
        val setOk = inputNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!setOk) return false

        // Trigger the Send / Submit button inside Gemini immediately after setting text
        val sendNode = findFirstNode(root) { node ->
            if (!node.isVisibleToUser || !node.isClickable) return@findFirstNode false
            val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
            val txt = node.text?.toString()?.lowercase().orEmpty()
            desc.contains("send") || desc.contains("submit") ||
                txt == "send" || txt == "submit" || desc == "ask"
        }
        sendNode?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        return true
    }

    /**
     * Triggers Gemini Intelligence's native microphone / Live voice button if Gemini is already open.
     */
    fun triggerMicInActiveGemini(service: AccessibilityService): Boolean {
        val root = findGeminiRootNode(service) ?: return false
        val micNode = findFirstNode(root) { node ->
            if (!node.isVisibleToUser || !node.isClickable) return@findFirstNode false
            val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
            val txt = node.text?.toString()?.lowercase().orEmpty()
            desc.contains("microphone") || desc.contains("use mic") ||
                desc.contains("voice") || desc.contains("talk live") ||
                desc.contains("go live") || txt.contains("live")
        } ?: return false
        return micNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun findGeminiRootNode(service: AccessibilityService): AccessibilityNodeInfo? {
        val ownPackage = service.packageName
        val windows = runCatching { service.windows }.getOrNull().orEmpty()
        val sorted = windows
            .filter { win ->
                val pkg = win.root?.packageName?.toString().orEmpty()
                pkg != ownPackage &&
                    (pkg == GeminiIntelligenceAnalyzer.GEMINI_APP_PACKAGE ||
                        pkg == GeminiIntelligenceAnalyzer.GOOGLE_APP_PACKAGE)
            }
            .sortedWith(
                compareByDescending<AccessibilityWindowInfo> { it.isActive }
                    .thenByDescending { it.isFocused }
                    .thenByDescending { it.layer }
            )
        for (win in sorted) {
            val root = win.root ?: continue
            val nodes = ArrayList<GeminiIntelligenceAnalyzer.RawNodeText>(32)
            collectRawNodes(root, depth = 0, out = nodes)
            val snap = GeminiIntelligenceAnalyzer.analyzeGeminiNodes(
                packageName = root.packageName?.toString().orEmpty(),
                windowClassName = root.className?.toString().orEmpty(),
                windowTitle = win.title?.toString().orEmpty(),
                isOverlaySheet = true,
                nodes = nodes
            )
            if (snap.isGeminiActive) return root
        }
        return null
    }

    private fun collectRawNodes(
        node: AccessibilityNodeInfo,
        depth: Int,
        out: MutableList<GeminiIntelligenceAnalyzer.RawNodeText>,
        counter: IntArray = intArrayOf(0),
        lowerNodeTops: MutableList<Int>? = null,
        displayHeight: Int = 0
    ) {
        if (depth > MAX_DEPTH || counter[0] >= MAX_NODES) return
        counter[0]++
        if (node.isPassword || !node.isVisibleToUser) return

        val text = node.text?.toString().orEmpty()
        val desc = node.contentDescription?.toString().orEmpty()
        val hint = node.hintText?.toString().orEmpty()
        val cls = node.className?.toString().orEmpty()

        val isMeaningfulNode = text.isNotBlank() || desc.isNotBlank() || hint.isNotBlank() || node.isEditable
        if (isMeaningfulNode) {
            out.add(
                GeminiIntelligenceAnalyzer.RawNodeText(
                    text = text,
                    contentDescription = desc,
                    hintText = hint,
                    className = cls,
                    isEditable = node.isEditable,
                    isClickable = node.isClickable
                )
            )
            if (lowerNodeTops != null && displayHeight > 0) {
                val rect = android.graphics.Rect()
                node.getBoundsInScreen(rect)
                if (rect.height() > 0 && rect.top >= (displayHeight * 0.42f).toInt() && rect.bottom <= displayHeight + 64) {
                    lowerNodeTops.add(rect.top)
                }
            }
        }
        val childCount = node.childCount
        for (i in 0 until childCount) {
            if (counter[0] >= MAX_NODES) break
            val child = node.getChild(i) ?: continue
            collectRawNodes(child, depth + 1, out, counter, lowerNodeTops, displayHeight)
        }
    }

    private fun findFirstNode(
        node: AccessibilityNodeInfo,
        depth: Int = 0,
        counter: IntArray = intArrayOf(0),
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (depth > MAX_DEPTH || counter[0] >= MAX_NODES) return null
        counter[0]++
        if (predicate(node)) return node
        val count = node.childCount
        for (i in 0 until count) {
            if (counter[0] >= MAX_NODES) break
            val child = node.getChild(i) ?: continue
            val match = findFirstNode(child, depth + 1, counter, predicate)
            if (match != null) return match
        }
        return null
    }
}
