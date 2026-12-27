package com.liquidglass.gemini.system

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.TextView
import androidx.compose.runtime.Immutable
import com.liquidglass.gemini.model.DemoBackdropTheme
import com.liquidglass.gemini.model.OverlayUiState
import java.util.Locale

@Immutable
data class ExtractedUiElement(
    val role: String,
    val text: String,
    val contentDescription: String = "",
    val hintText: String = "",
    val stateDescription: String = "",
    val isInteractive: Boolean = false,
    val isEditable: Boolean = false,
    val isChecked: Boolean? = null,
    val isFocused: Boolean = false,
    val region: String = ""
)

@Immutable
data class ScreenContextSnapshot(
    val packageName: String,
    val appLabel: String,
    val windowTitle: String,
    val activityOrClassName: String = "",
    val capturedAtMs: Long = System.currentTimeMillis(),
    val visibleTextItems: List<String> = emptyList(),
    val structuredNodes: List<ExtractedUiElement> = emptyList(),
    val summaryPromptBlock: String = ""
)

/**
 * Pure Kotlin formatting, sanitization, and deduplication utilities for converting
 * Android Accessibility UI hierarchies and stage metadata into compact, high-signal
 * Gemini prompt context blocks.
 */
object ScreenContextFormatter {

    const val MAX_ELEMENTS = 48
    const val MAX_PROMPT_CHARS = 2200
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun compactRole(rawClassName: CharSequence?): String {
        val raw = rawClassName?.toString()?.trim().orEmpty()
        if (raw.isEmpty()) return "Node"
        val simple = raw.substringAfterLast('.')
        return when {
            simple.contains("EditText", ignoreCase = true) -> "Input"
            simple.contains("Button", ignoreCase = true) -> "Button"
            simple.contains("Switch", ignoreCase = true) || simple.contains("Toggle", ignoreCase = true) -> "Switch"
            simple.contains("CheckBox", ignoreCase = true) -> "CheckBox"
            simple.contains("TextView", ignoreCase = true) -> "Text"
            simple.contains("Image", ignoreCase = true) -> "Image"
            simple.contains("RecyclerView", ignoreCase = true) || simple.contains("ListView", ignoreCase = true) -> "List"
            simple.contains("WebView", ignoreCase = true) -> "Web"
            else -> simple.take(18)
        }
    }

    fun classifyRegion(top: Int, bottom: Int, screenHeight: Int): String {
        if (screenHeight <= 0) return ""
        val center = (top + bottom) * 0.5f / screenHeight.toFloat()
        return when {
            center < 0.25f -> "top"
            center > 0.72f -> "bottom"
            else -> "mid"
        }
    }

    fun sanitizeText(raw: CharSequence?, maxLen: Int = 140): String {
        if (raw == null) return ""
        val collapsed = raw.toString()
            .replace(WHITESPACE_REGEX, " ")
            .trim()
        if (collapsed.isEmpty()) return ""
        return if (collapsed.length <= maxLen) collapsed else collapsed.take(maxLen - 1) + "…"
    }

    fun deduplicateTextItems(items: List<String>, maxItems: Int = 36): List<String> {
        val seen = LinkedHashSet<String>()
        for (item in items) {
            val clean = sanitizeText(item)
            if (clean.isNotEmpty() && seen.add(clean)) {
                if (seen.size >= maxItems) break
            }
        }
        return seen.toList()
    }

    fun buildSnapshot(
        packageName: String,
        appLabel: String,
        windowTitle: String,
        activityOrClassName: String = "",
        elements: List<ExtractedUiElement>,
        capturedAtMs: Long = System.currentTimeMillis()
    ): ScreenContextSnapshot {
        val filtered = ArrayList<ExtractedUiElement>(elements.size.coerceAtMost(MAX_ELEMENTS))
        val seenSignatures = HashSet<String>()
        val textPool = ArrayList<String>()

        for (el in elements) {
            val txt = sanitizeText(el.text)
            val desc = sanitizeText(el.contentDescription)
            val hint = sanitizeText(el.hintText, maxLen = 80)
            val state = sanitizeText(el.stateDescription, maxLen = 60)
            if (txt.isEmpty() && desc.isEmpty() && hint.isEmpty() && state.isEmpty()) continue

            val sig = "${el.role}|$txt|$desc|$hint|${el.isChecked}"
            if (!seenSignatures.add(sig)) continue

            val cleaned = el.copy(
                text = txt,
                contentDescription = if (desc == txt) "" else desc,
                hintText = hint,
                stateDescription = state
            )
            filtered.add(cleaned)
            if (txt.isNotEmpty()) textPool.add(txt)
            else if (desc.isNotEmpty()) textPool.add(desc)
            if (filtered.size >= MAX_ELEMENTS) break
        }

        val visibleTexts = deduplicateTextItems(textPool)
        val promptBlock = formatPromptBlock(
            packageName = packageName,
            appLabel = appLabel,
            windowTitle = windowTitle,
            activityOrClassName = activityOrClassName,
            elements = filtered
        )

        return ScreenContextSnapshot(
            packageName = packageName,
            appLabel = appLabel.ifBlank { packageName.substringAfterLast('.').ifBlank { "Screen" } },
            windowTitle = windowTitle,
            activityOrClassName = activityOrClassName,
            capturedAtMs = capturedAtMs,
            visibleTextItems = visibleTexts,
            structuredNodes = filtered,
            summaryPromptBlock = promptBlock
        )
    }

    fun formatPromptBlock(
        packageName: String,
        appLabel: String,
        windowTitle: String,
        activityOrClassName: String = "",
        elements: List<ExtractedUiElement>
    ): String {
        val sb = StringBuilder()
        sb.append("[VISIBLE SCREEN UI HIERARCHY & METADATA]\n")
        val resolvedApp = appLabel.ifBlank { packageName.substringAfterLast('.').ifBlank { "Unknown App" } }
        sb.append("App: ").append(resolvedApp)
        if (packageName.isNotBlank()) {
            sb.append(" (").append(packageName).append(')')
        }
        sb.append('\n')
        if (windowTitle.isNotBlank()) {
            sb.append("Window Title: ").append(sanitizeText(windowTitle, 100)).append('\n')
        }
        if (activityOrClassName.isNotBlank()) {
            sb.append("Screen/Component: ").append(activityOrClassName.substringAfterLast('.')).append('\n')
        }

        if (elements.isEmpty()) {
            sb.append("UI Elements: (no readable text nodes exposed)\n")
            return sb.toString().trim()
        }

        sb.append("UI Elements:\n")
        for (el in elements) {
            val line = buildString {
                append("- [").append(el.role)
                if (el.region.isNotEmpty()) append('@').append(el.region)
                append(']')
                if (el.isFocused) append(" *focused*")
                if (el.isInteractive) append(" (tap)")
                if (el.isEditable) append(" (editable)")
                el.isChecked?.let { checked ->
                    append(if (checked) " [checked]" else " [unchecked]")
                }
                if (el.text.isNotEmpty()) {
                    append(" \"").append(el.text).append('"')
                }
                if (el.contentDescription.isNotEmpty()) {
                    append(" desc=\"").append(el.contentDescription).append('"')
                }
                if (el.hintText.isNotEmpty()) {
                    append(" hint=\"").append(el.hintText).append('"')
                }
                if (el.stateDescription.isNotEmpty()) {
                    append(" state=\"").append(el.stateDescription).append('"')
                }
                append('\n')
            }
            if (sb.length + line.length > MAX_PROMPT_CHARS) {
                sb.append("... (truncated)\n")
                break
            }
            sb.append(line)
        }
        return sb.toString().trim()
    }
}

/**
 * Extracts active foreground UI hierarchies & metadata from Android [AccessibilityService]
 * windows (skipping password fields and our own overlay windows) as well as in-app demo stages.
 */
object ScreenContextExtractor {

    private const val MAX_TRAVERSAL_DEPTH = 18
    private const val MAX_VISITED_NODES = 120

    fun extractFromAccessibilityService(service: AccessibilityService): ScreenContextSnapshot? {
        val ownPackage = service.packageName
        val windows = runCatching { service.windows }.getOrNull().orEmpty()

        val targetWindow: AccessibilityWindowInfo? = windows
            .filter { win ->
                win.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                    win.root != null &&
                    win.root?.packageName?.toString() != ownPackage
            }
            .maxWithOrNull(
                compareBy<AccessibilityWindowInfo> { it.isActive }
                    .thenBy { it.isFocused }
                    .thenBy { it.layer }
            )

        val rootNode: AccessibilityNodeInfo? = targetWindow?.root ?: service.rootInActiveWindow
        if (rootNode == null) return null

        val pkg = rootNode.packageName?.toString().orEmpty()
        if (pkg == ownPackage) {
            // Do not read our own overlay window as external app screen context unless fallback
            return null
        }

        val appLabel = resolveAppLabel(service, pkg)
        val windowTitle = targetWindow?.title?.toString()?.trim().orEmpty()
        val className = rootNode.className?.toString().orEmpty()
        val displayHeight = service.resources.displayMetrics.heightPixels.coerceAtLeast(1)

        val collected = ArrayList<ExtractedUiElement>(32)
        val rect = Rect()
        traverseAccessibilityNode(
            node = rootNode,
            depth = 0,
            screenHeight = displayHeight,
            rect = rect,
            out = collected
        )

        if (collected.isEmpty() && windowTitle.isEmpty() && pkg.isEmpty()) {
            return null
        }

        return ScreenContextFormatter.buildSnapshot(
            packageName = pkg,
            appLabel = appLabel,
            windowTitle = windowTitle,
            activityOrClassName = className,
            elements = collected
        )
    }

    private fun traverseAccessibilityNode(
        node: AccessibilityNodeInfo,
        depth: Int,
        screenHeight: Int,
        rect: Rect,
        out: MutableList<ExtractedUiElement>,
        visitedCounter: IntArray = intArrayOf(0)
    ) {
        if (depth > MAX_TRAVERSAL_DEPTH || visitedCounter[0] >= MAX_VISITED_NODES || out.size >= ScreenContextFormatter.MAX_ELEMENTS) {
            return
        }
        visitedCounter[0]++

        // Privacy protection: skip password inputs and invisible nodes completely
        if (node.isPassword || !node.isVisibleToUser) {
            return
        }

        val text = node.text?.toString().orEmpty()
        val desc = node.contentDescription?.toString().orEmpty()
        val hint = node.hintText?.toString().orEmpty()
        val state = node.stateDescription?.toString().orEmpty()

        if (text.isNotBlank() || desc.isNotBlank() || hint.isNotBlank() || state.isNotBlank()) {
            node.getBoundsInScreen(rect)
            val region = ScreenContextFormatter.classifyRegion(rect.top, rect.bottom, screenHeight)
            out.add(
                ExtractedUiElement(
                    role = ScreenContextFormatter.compactRole(node.className),
                    text = text,
                    contentDescription = desc,
                    hintText = hint,
                    stateDescription = state,
                    isInteractive = node.isClickable,
                    isEditable = node.isEditable,
                    isChecked = if (node.isCheckable) {
                        @Suppress("DEPRECATION")
                        node.isChecked
                    } else {
                        null
                    },
                    isFocused = node.isFocused,
                    region = region
                )
            )
        }

        val childCount = node.childCount
        for (i in 0 until childCount) {
            if (visitedCounter[0] >= MAX_VISITED_NODES || out.size >= ScreenContextFormatter.MAX_ELEMENTS) break
            val child = node.getChild(i) ?: continue
            traverseAccessibilityNode(
                node = child,
                depth = depth + 1,
                screenHeight = screenHeight,
                rect = rect,
                out = out,
                visitedCounter = visitedCounter
            )
        }
    }

    /**
     * Builds an automatic screen-context snapshot for the in-app interactive optical refraction
     * stage or host view hierarchy when queried directly inside LiquidGlassGemini.
     */
    fun extractForDemoStage(
        context: Context,
        backdropTheme: DemoBackdropTheme,
        overlayState: OverlayUiState,
        rootView: View? = null
    ): ScreenContextSnapshot {
        val elements = mutableListOf<ExtractedUiElement>()

        when (backdropTheme) {
            DemoBackdropTheme.HOME_WEATHER -> {
                elements.add(ExtractedUiElement("Widget", "Weather: Londrina 24° Storm (hourly 19:00 24° to 00:00 20°)", region = "top"))
                elements.add(ExtractedUiElement("Button", "Home Icons: Call, Calendar FRI 14, Photos, Camera, Mail, Clock, Notes, Gemini", isInteractive = true, region = "mid"))
            }
            DemoBackdropTheme.TITANIUM_LOCKSCREEN -> {
                elements.add(ExtractedUiElement("Text", "Lockscreen Date: Wed Apr 1", region = "top"))
                elements.add(ExtractedUiElement("Text", "Lockscreen Clock: 9:41", region = "mid"))
            }
            DemoBackdropTheme.PRISM_HOMESCREEN -> {
                elements.add(ExtractedUiElement("Text", "Lockscreen Clock: 12:10", region = "top"))
                elements.add(ExtractedUiElement("Button", "App Grid: CAM, MAP, MSG, PLY, CAL, MUS, CLD, SET", isInteractive = true, region = "mid"))
            }
            DemoBackdropTheme.MESSAGES_THREAD -> {
                elements.add(ExtractedUiElement("Image", "Group message photo of a hedgehog in sunlight", region = "mid"))
                elements.add(ExtractedUiElement("Text", "Tamara Nguyen: What should we call him?!", region = "mid"))
                elements.add(ExtractedUiElement("Text", "Timothy Nguyen: His name is already Rico. The new name should rhyme or he'll get confused!", region = "bottom"))
            }
            DemoBackdropTheme.MAPS_MANHATTAN -> {
                elements.add(ExtractedUiElement("Map", "Manhattan NYC · West Village · SoHo · Houston St · Financial District", region = "mid"))
                elements.add(ExtractedUiElement("Chip", "Pinned parks: Bryant Park, Little Island, Tompkins Square Park · 5 places", region = "bottom"))
            }
        }

        overlayState.richWidget?.let { widget ->
            elements.add(
                ExtractedUiElement(
                    role = "GlassWidget",
                    text = "${widget.leftCode} ${widget.leftScore} | ${widget.centerLabel} (${widget.centerSubLabel}) | ${widget.rightCode} ${widget.rightScore}",
                    region = "top"
                )
            )
        }

        if (rootView != null) {
            collectViewHierarchyTexts(rootView, elements, maxAdditions = 16)
        }

        val themeLabel = when (backdropTheme) {
            DemoBackdropTheme.HOME_WEATHER -> "Home & Weather Stage"
            DemoBackdropTheme.TITANIUM_LOCKSCREEN -> "Titanium Lockscreen Stage"
            DemoBackdropTheme.PRISM_HOMESCREEN -> "Prism Homescreen Stage"
            DemoBackdropTheme.MESSAGES_THREAD -> "Messages Thread Stage"
            DemoBackdropTheme.MAPS_MANHATTAN -> "NYC Maps Stage"
        }

        return ScreenContextFormatter.buildSnapshot(
            packageName = context.packageName,
            appLabel = "LiquidGlassGemini",
            windowTitle = themeLabel,
            activityOrClassName = "DemoStageOverlay",
            elements = elements
        )
    }

    private fun collectViewHierarchyTexts(
        view: View,
        out: MutableList<ExtractedUiElement>,
        maxAdditions: Int,
        depth: Int = 0
    ) {
        if (depth > 12 || out.size >= ScreenContextFormatter.MAX_ELEMENTS || maxAdditions <= 0) return
        if (view.visibility != View.VISIBLE) return

        val desc = view.contentDescription?.toString().orEmpty()
        val txt = (view as? TextView)?.text?.toString().orEmpty()
        if (txt.isNotBlank() || desc.isNotBlank()) {
            out.add(
                ExtractedUiElement(
                    role = ScreenContextFormatter.compactRole(view.javaClass.simpleName),
                    text = txt,
                    contentDescription = desc,
                    isInteractive = view.isClickable
                )
            )
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectViewHierarchyTexts(view.getChildAt(i), out, maxAdditions - 1, depth + 1)
            }
        }
    }

    private fun resolveAppLabel(context: Context, packageName: String): String {
        if (packageName.isBlank()) return ""
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            pm.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            packageName.substringAfterLast('.')
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
        }
    }
}
