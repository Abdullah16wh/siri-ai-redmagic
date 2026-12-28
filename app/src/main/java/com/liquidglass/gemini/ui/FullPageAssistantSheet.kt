package com.liquidglass.gemini.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.R
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.PrismCyan
import com.example.ui.theme.SpaceGroteskFontFamily
import com.liquidglass.gemini.model.AiEngineMode
import com.liquidglass.gemini.model.ConversationMessage
import com.liquidglass.gemini.model.DemoWidgets
import com.liquidglass.gemini.model.GeminiWidgetAction
import com.liquidglass.gemini.model.MessageCitationData
import com.liquidglass.gemini.model.MessageRole
import com.liquidglass.gemini.model.OverlayMode
import com.liquidglass.gemini.model.OverlayUiState
import com.liquidglass.gemini.model.ReaderArticleData
import com.liquidglass.gemini.model.SourceChipData
import com.liquidglass.gemini.model.VoiceSessionState
import com.liquidglass.gemini.shader.LiquidGlassShader
import com.liquidglass.gemini.system.RenderPerfProfile
import com.liquidglass.gemini.system.rememberEnvironmentTiltState

/**
 * Pure Kotlin helper for parsing `**bold**` spans and computing 2-stage pull-down
 * expansion thresholds (Half-Sheet -> Full-Page) so JVM tests stay deterministic.
 */
object FullPageAssistantFormatter {

    const val PULL_DOWN_EXPAND_THRESHOLD_PX: Float = 48f
    const val PULL_DOWN_HALF_THRESHOLD_PX: Float = 48f
    const val PULL_DOWN_FULL_THRESHOLD_PX: Float = 136f
    const val SWIPE_UP_COLLAPSE_THRESHOLD_PX: Float = -64f

    const val HALF_SHEET_HEIGHT_FRACTION: Float = 0.50f
    const val FULL_PAGE_HEIGHT_FRACTION: Float = 1.00f
    const val MIN_DRAG_HEIGHT_FRACTION: Float = 0.24f
    const val FLING_TO_HALF_VELOCITY_PX: Float = 420f
    const val FLING_TO_FULL_VELOCITY_PX: Float = 1150f
    const val FLING_HALF_TO_FULL_VELOCITY_PX: Float = 480f
    const val FLING_COLLAPSE_VELOCITY_PX: Float = -550f
    const val SPRING_PROJECTION_HORIZON_SEC: Float = 0.14f

    enum class SheetReleaseAction {
        REST_AT_HALF,
        EXPAND_TO_FULL,
        COLLAPSE
    }

    data class TextSegment(
        val text: String,
        val isBold: Boolean = false,
        val isItalic: Boolean = false,
        val isCode: Boolean = false
    )

    private val INLINE_MARKDOWN_REGEX = Regex("""(\*\*[^*]+\*\*|`[^`]+`|\*[^*\n]+\*)""")

    fun parseBoldSegments(input: String): List<TextSegment> {
        if (input.isEmpty()) return emptyList()
        val segments = mutableListOf<TextSegment>()
        var index = 0
        while (index < input.length) {
            val open = input.indexOf("**", index)
            if (open == -1) {
                segments.add(TextSegment(input.substring(index), isBold = false))
                break
            }
            if (open > index) {
                segments.add(TextSegment(input.substring(index, open), isBold = false))
            }
            val close = input.indexOf("**", open + 2)
            if (close == -1) {
                segments.add(TextSegment(input.substring(open), isBold = false))
                break
            }
            val boldBody = input.substring(open + 2, close)
            if (boldBody.isNotEmpty()) {
                segments.add(TextSegment(boldBody, isBold = true))
            }
            index = close + 2
        }
        return segments
    }

    fun parseRichSegments(input: String): List<TextSegment> {
        if (input.isEmpty()) return emptyList()
        val segments = mutableListOf<TextSegment>()
        var cursor = 0
        for (match in INLINE_MARKDOWN_REGEX.findAll(input)) {
            val start = match.range.first
            val end = match.range.last + 1
            if (start > cursor) {
                segments.add(TextSegment(input.substring(cursor, start)))
            }
            val token = match.value
            when {
                token.startsWith("**") && token.endsWith("**") && token.length > 4 -> {
                    segments.add(TextSegment(token.substring(2, token.length - 2), isBold = true))
                }
                token.startsWith("`") && token.endsWith("`") && token.length > 2 -> {
                    segments.add(TextSegment(token.substring(1, token.length - 1), isCode = true))
                }
                token.startsWith("*") && token.endsWith("*") && token.length > 2 -> {
                    segments.add(TextSegment(token.substring(1, token.length - 1), isItalic = true))
                }
                else -> segments.add(TextSegment(token))
            }
            cursor = end
        }
        if (cursor < input.length) {
            segments.add(TextSegment(input.substring(cursor)))
        }
        return segments
    }

    fun buildRichAnnotatedString(
        input: String,
        baseColor: Color,
        boldColor: Color,
        codeColor: Color,
        codeBackground: Color,
        baseWeight: FontWeight = FontWeight.Normal,
        shadow: Shadow? = null
    ): AnnotatedString {
        val segments = parseRichSegments(input)
        return buildAnnotatedString {
            segments.forEach { seg ->
                when {
                    seg.isCode -> withStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = codeColor,
                            background = codeBackground
                        )
                    ) {
                        append(" ${seg.text} ")
                    }
                    seg.isBold -> withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = boldColor,
                            shadow = shadow
                        )
                    ) {
                        append(seg.text)
                    }
                    seg.isItalic -> withStyle(
                        SpanStyle(
                            fontStyle = FontStyle.Italic,
                            fontWeight = baseWeight,
                            color = baseColor,
                            shadow = shadow
                        )
                    ) {
                        append(seg.text)
                    }
                    else -> withStyle(
                        SpanStyle(
                            fontWeight = baseWeight,
                            color = baseColor,
                            shadow = shadow
                        )
                    ) {
                        append(seg.text)
                    }
                }
            }
        }
    }

    fun shouldExpandOnPullDown(accumulatedDyPx: Float): Boolean =
        accumulatedDyPx >= PULL_DOWN_EXPAND_THRESHOLD_PX

    fun shouldCollapseOnSwipeUp(accumulatedDyPx: Float): Boolean =
        accumulatedDyPx <= SWIPE_UP_COLLAPSE_THRESHOLD_PX

    fun resolvePullDownTarget(currentMode: OverlayMode, accumulatedDyPx: Float): OverlayMode? {
        if (accumulatedDyPx < PULL_DOWN_HALF_THRESHOLD_PX) return null
        return when (currentMode) {
            OverlayMode.FULL_PAGE -> null
            OverlayMode.HALF_SHEET -> OverlayMode.FULL_PAGE
            OverlayMode.COMPACT_DROPLET,
            OverlayMode.ASK_BAR,
            OverlayMode.EXPANDED_CARD -> {
                if (accumulatedDyPx >= PULL_DOWN_FULL_THRESHOLD_PX) {
                    OverlayMode.FULL_PAGE
                } else {
                    OverlayMode.HALF_SHEET
                }
            }
        }
    }

    fun projectSpringReleaseFraction(
        currentFraction: Float,
        velocityFractionPerSec: Float
    ): Float = currentFraction + velocityFractionPerSec * SPRING_PROJECTION_HORIZON_SEC

    /**
     * Spring-physics release resolver for the top pull-down overlay:
     * - Gentle/normal pull-downs intuitively land and rest at 50% ([OverlayMode.HALF_SHEET]).
     * - A fast downward fling (`>= 1150 px/s`) or deep drag past ~34% screen height expands
     *   straight into 100% full screen ([OverlayMode.FULL_PAGE]).
     */
    fun resolvePullDownPhysicsTarget(
        currentMode: OverlayMode,
        accumulatedDyPx: Float,
        velocityYPxPerSec: Float,
        containerHeightPx: Float = 2200f
    ): OverlayMode? {
        val safeHeight = containerHeightPx.coerceAtLeast(1f)
        val deepPullThresholdPx = (safeHeight * 0.34f).coerceIn(220f, 380f)
        return when (currentMode) {
            OverlayMode.FULL_PAGE -> null
            OverlayMode.HALF_SHEET -> {
                val fastFlingFull = velocityYPxPerSec >= FLING_HALF_TO_FULL_VELOCITY_PX && accumulatedDyPx >= 18f
                if (fastFlingFull || accumulatedDyPx >= PULL_DOWN_HALF_THRESHOLD_PX) {
                    OverlayMode.FULL_PAGE
                } else {
                    null
                }
            }
            OverlayMode.COMPACT_DROPLET,
            OverlayMode.ASK_BAR,
            OverlayMode.EXPANDED_CARD -> {
                val fastFlingToFull = velocityYPxPerSec >= FLING_TO_FULL_VELOCITY_PX && accumulatedDyPx >= 36f
                val fastFlingToHalf = velocityYPxPerSec >= FLING_TO_HALF_VELOCITY_PX && accumulatedDyPx >= 24f
                when {
                    fastFlingToFull || accumulatedDyPx >= deepPullThresholdPx -> OverlayMode.FULL_PAGE
                    accumulatedDyPx >= PULL_DOWN_HALF_THRESHOLD_PX || fastFlingToHalf -> OverlayMode.HALF_SHEET
                    else -> null
                }
            }
        }
    }

    /**
     * Resolves where an active vertical sheet drag settles upon finger lift, combining live
     * height fraction, drag displacement, and release velocity along a damped spring horizon.
     */
    fun resolveSheetReleaseAction(
        isHalfSheet: Boolean,
        currentFraction: Float,
        dragDyPx: Float,
        velocityYPxPerSec: Float,
        containerHeightPx: Float = 2200f
    ): SheetReleaseAction {
        val safeHeight = containerHeightPx.coerceAtLeast(1f)
        val velocityFractionPerSec = velocityYPxPerSec / safeHeight
        val projectedFraction = projectSpringReleaseFraction(currentFraction, velocityFractionPerSec)

        return if (isHalfSheet) {
            val flingCollapse = velocityYPxPerSec <= FLING_COLLAPSE_VELOCITY_PX && dragDyPx <= -16f
            val flingExpand = velocityYPxPerSec >= FLING_HALF_TO_FULL_VELOCITY_PX && dragDyPx >= 18f
            when {
                flingCollapse || dragDyPx <= SWIPE_UP_COLLAPSE_THRESHOLD_PX || projectedFraction < 0.34f ->
                    SheetReleaseAction.COLLAPSE
                flingExpand || dragDyPx >= PULL_DOWN_HALF_THRESHOLD_PX || projectedFraction >= 0.72f ->
                    SheetReleaseAction.EXPAND_TO_FULL
                else -> SheetReleaseAction.REST_AT_HALF
            }
        } else {
            val flingCollapse = velocityYPxPerSec <= FLING_COLLAPSE_VELOCITY_PX && dragDyPx <= -20f
            when {
                flingCollapse || dragDyPx <= SWIPE_UP_COLLAPSE_THRESHOLD_PX || projectedFraction < 0.80f ->
                    SheetReleaseAction.COLLAPSE
                else -> SheetReleaseAction.EXPAND_TO_FULL
            }
        }
    }
}

/**
 * Dual-mode Liquid Glass Assistant Sheet supporting BOTH:
 * - [OverlayMode.HALF_SHEET]: Smoked dark translucent half-sheet with warm blurred perimeter rim,
 *   top-right expand (`OpenInFull`) icon, bold-formatted message summary + citation card, and crystal Ask dock.
 * - [OverlayMode.FULL_PAGE]: Full-screen deep OLED canvas melting into bottom dock bokeh, top-right
 *   collapse (`CloseFullscreen`) icon, full thread stream, citation card, and colored `+`/Mic Ask dock.
 */
@Composable
fun FullPageAssistantSheet(
    state: OverlayUiState,
    threadMessages: List<ConversationMessage> = emptyList(),
    animateClock: Boolean = true,
    onCollapse: () -> Unit,
    onExpandToFull: () -> Unit = {},
    onDismissSheet: () -> Unit = onCollapse,
    onQueryChange: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onMicClick: () -> Unit,
    onToggleMute: () -> Unit = {},
    onStopLiveVoice: () -> Unit = onMicClick,
    onCaptureScreen: () -> Unit = {},
    onPickPhoto: (() -> Unit)? = null,
    onNewChat: () -> Unit = {},
    onWidgetAction: (GeminiWidgetAction) -> Unit = {},
    onInputFocusChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isHalfSheet = state.mode == OverlayMode.HALF_SHEET
    BackHandler(onBack = onCollapse)

    var isTtsSpeaking by remember { mutableStateOf(false) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                runCatching {
                    engine?.language = java.util.Locale.getDefault()
                }
            }
        }
        ttsEngine = engine
        onDispose {
            runCatching {
                engine?.stop()
                engine?.shutdown()
            }
            ttsEngine = null
            isTtsSpeaking = false
        }
    }

    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    var showQuickActions by remember { mutableStateOf(false) }
    var verticalDragPx by remember { mutableFloatStateOf(0f) }
    var isActivelyDragging by remember { mutableStateOf(false) }
    val velocityTracker = remember { VelocityTracker() }

    // Continuous height fraction animated with velocity-aware spring physics:
    // pours down smoothly from top to 50% (HALF_SHEET) or expands seamlessly to 100% (FULL_PAGE).
    val sheetHeightFraction: Animatable<Float, AnimationVector1D> = remember {
        Animatable(
            if (state.mode == OverlayMode.FULL_PAGE) {
                FullPageAssistantFormatter.FULL_PAGE_HEIGHT_FRACTION
            } else {
                0.20f
            }
        )
    }

    LaunchedEffect(state.mode) {
        if (!isActivelyDragging) {
            val targetFraction = if (state.mode == OverlayMode.FULL_PAGE) {
                FullPageAssistantFormatter.FULL_PAGE_HEIGHT_FRACTION
            } else {
                FullPageAssistantFormatter.HALF_SHEET_HEIGHT_FRACTION
            }
            sheetHeightFraction.animateTo(
                targetValue = targetFraction,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = 310f
                )
            )
        }
    }

    val isLiveVoice = state.voiceState == VoiceSessionState.LISTENING ||
        state.voiceState == VoiceSessionState.SPEAKING ||
        state.voiceState == VoiceSessionState.CONNECTING ||
        state.voiceState == VoiceSessionState.THINKING

    val effectiveUserPrompt = remember(state.lastUserPrompt, state.transcriptText, threadMessages, isHalfSheet) {
        when {
            state.lastUserPrompt.isNotBlank() -> state.lastUserPrompt
            threadMessages.any { it.role == MessageRole.USER } ->
                threadMessages.last { it.role == MessageRole.USER }.text
            !isHalfSheet && state.transcriptText.isBlank() -> DemoWidgets.MARIA_DESSERT_PROMPT
            else -> ""
        }
    }

    val effectiveResponse = remember(state.transcriptText, threadMessages, isHalfSheet) {
        when {
            state.transcriptText.isNotBlank() -> state.transcriptText
            threadMessages.any { it.role == MessageRole.GEMINI } ->
                threadMessages.last { it.role == MessageRole.GEMINI }.text
            isHalfSheet -> DemoWidgets.AGA_CALATHEA_RESPONSE
            else -> DemoWidgets.MARIA_DESSERT_RESPONSE
        }
    }

    val effectiveCitation = remember(state.messageCitation, state.transcriptText, effectiveUserPrompt, isHalfSheet) {
        state.messageCitation ?: when {
            effectiveResponse == DemoWidgets.AGA_CALATHEA_RESPONSE -> DemoWidgets.agaCalatheaCitation
            effectiveUserPrompt == DemoWidgets.MARIA_DESSERT_PROMPT ||
                effectiveResponse == DemoWidgets.MARIA_DESSERT_RESPONSE -> DemoWidgets.mariaDessertCitation
            else -> null
        }
    }

    val effectiveFollowUp = remember(state.followUpPrompt, state.transcriptText, effectiveCitation, isHalfSheet) {
        when {
            state.followUpPrompt.isNotBlank() -> state.followUpPrompt
            !isHalfSheet &&
                effectiveCitation == DemoWidgets.mariaDessertCitation &&
                (state.transcriptText.isBlank() || state.transcriptText == DemoWidgets.MARIA_DESSERT_RESPONSE) ->
                DemoWidgets.MARIA_DESSERT_FOLLOW_UP
            else -> ""
        }
    }

    LaunchedEffect(effectiveResponse, threadMessages.size, state.richWidget, state.mode) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag(if (isHalfSheet) "half_sheet_assistant_overlay" else "full_page_assistant_sheet")
    ) {
        val density = LocalDensity.current
        val containerHeight = maxHeight
        val containerHeightPx = remember(containerHeight, density) {
            with(density) { containerHeight.toPx() }.coerceAtLeast(1f)
        }
        val currentFraction = sheetHeightFraction.value.coerceIn(0.18f, 1.03f)
        val fullProgress = ((currentFraction - FullPageAssistantFormatter.HALF_SHEET_HEIGHT_FRACTION) /
            (FullPageAssistantFormatter.FULL_PAGE_HEIGHT_FRACTION - FullPageAssistantFormatter.HALF_SHEET_HEIGHT_FRACTION))
            .coerceIn(0f, 1f)
        val dynamicCorner = 52.dp * (1f - fullProgress)
        val sheetShape = RoundedCornerShape(
            topStart = 0.dp,
            topEnd = 0.dp,
            bottomStart = dynamicCorner,
            bottomEnd = dynamicCorner
        )
        var sheetOriginInRoot by remember { mutableStateOf(Offset.Zero) }

        val onSheetDragStart = {
            verticalDragPx = 0f
            isActivelyDragging = true
            velocityTracker.resetTracking()
        }
        val onSheetDragDelta: (uptimeMillis: Long, position: Offset, dragAmount: Float) -> Unit =
            { uptimeMillis, position, dragAmount ->
                velocityTracker.addPosition(uptimeMillis, position)
                verticalDragPx += dragAmount
                val baseFraction = if (isHalfSheet) {
                    FullPageAssistantFormatter.HALF_SHEET_HEIGHT_FRACTION
                } else {
                    FullPageAssistantFormatter.FULL_PAGE_HEIGHT_FRACTION
                }
                val rawFraction = baseFraction + (verticalDragPx / containerHeightPx)
                val clampedFraction = if (isHalfSheet) {
                    rawFraction.coerceIn(FullPageAssistantFormatter.MIN_DRAG_HEIGHT_FRACTION, 1.02f)
                } else {
                    rawFraction.coerceIn(0.42f, FullPageAssistantFormatter.FULL_PAGE_HEIGHT_FRACTION)
                }
                coroutineScope.launch {
                    sheetHeightFraction.snapTo(clampedFraction)
                }
            }
        val onSheetDragEnd = {
            val velY = velocityTracker.calculateVelocity().y
            val velFractionPerSec = (velY / containerHeightPx).coerceIn(-3.5f, 3.5f)
            val action = FullPageAssistantFormatter.resolveSheetReleaseAction(
                isHalfSheet = isHalfSheet,
                currentFraction = sheetHeightFraction.value,
                dragDyPx = verticalDragPx,
                velocityYPxPerSec = velY,
                containerHeightPx = containerHeightPx
            )
            isActivelyDragging = false
            verticalDragPx = 0f
            when (action) {
                FullPageAssistantFormatter.SheetReleaseAction.EXPAND_TO_FULL -> {
                    if (isHalfSheet) {
                        onExpandToFull()
                    }
                    coroutineScope.launch {
                        sheetHeightFraction.animateTo(
                            targetValue = FullPageAssistantFormatter.FULL_PAGE_HEIGHT_FRACTION,
                            animationSpec = spring(dampingRatio = 0.80f, stiffness = 300f),
                            initialVelocity = velFractionPerSec.coerceAtLeast(0f)
                        )
                    }
                }
                FullPageAssistantFormatter.SheetReleaseAction.REST_AT_HALF -> {
                    coroutineScope.launch {
                        sheetHeightFraction.animateTo(
                            targetValue = FullPageAssistantFormatter.HALF_SHEET_HEIGHT_FRACTION,
                            animationSpec = spring(dampingRatio = 0.74f, stiffness = 320f),
                            initialVelocity = velFractionPerSec
                        )
                    }
                }
                FullPageAssistantFormatter.SheetReleaseAction.COLLAPSE -> {
                    onCollapse()
                    coroutineScope.launch {
                        sheetHeightFraction.animateTo(
                            targetValue = if (!isHalfSheet) {
                                FullPageAssistantFormatter.HALF_SHEET_HEIGHT_FRACTION
                            } else {
                                0.18f
                            },
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = 340f),
                            initialVelocity = velFractionPerSec.coerceAtMost(0f)
                        )
                    }
                }
            }
        }
        val onSheetDragCancel = {
            isActivelyDragging = false
            verticalDragPx = 0f
            val fallback = if (isHalfSheet) {
                FullPageAssistantFormatter.HALF_SHEET_HEIGHT_FRACTION
            } else {
                FullPageAssistantFormatter.FULL_PAGE_HEIGHT_FRACTION
            }
            coroutineScope.launch {
                sheetHeightFraction.animateTo(
                    targetValue = fallback,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 320f)
                )
            }
        }

        // Smooth color polarity transition: Dark Smoked Glass (Half) -> Light Frosted Reader (Full)
        val lightModeBlend = ((fullProgress - 0.30f) / 0.55f).coerceIn(0f, 1f)
        val isLightReader = lightModeBlend > 0.55f
        val primaryInk = lerp(Color(0xFFF3F4F6), Color(0xFF111318), lightModeBlend)
        val secondaryInk = lerp(Color(0xFFD1D5DB), Color(0xFF4B5563), lightModeBlend)
        val handleColor = lerp(Color.White.copy(alpha = 0.36f), Color(0xFF9CA3AF).copy(alpha = 0.52f), lightModeBlend)

        // Scrim & Backdrop fade smoothly across half-sheet (0.0) -> light frosted full reader (1.0)
        val topScrimAlpha = (0.22f * (1f - lightModeBlend)).coerceIn(0f, 0.30f)
        val midScrimAlpha = (0.20f * (1f - lightModeBlend)).coerceIn(0f, 0.28f)
        val lowerFadeAlpha = (0.16f * (1f - lightModeBlend)).coerceIn(0f, 0.22f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color(0xFF060A14).copy(alpha = topScrimAlpha),
                        0.50f to Color(0xFF080D19).copy(alpha = midScrimAlpha),
                        1.00f to Color(0xFF0E1526).copy(alpha = lowerFadeAlpha)
                    )
                )
        )

        if (fullProgress < 0.96f) {
            // Tapping the lower visible half of the screen beneath the upper sheet dismisses cleanly
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissSheet
                    )
                    .testTag("half_sheet_scrim")
            )
        }
        if (fullProgress > 0.05f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = fullProgress }
            ) {
                FullPageLightReaderBackdrop(
                    backdropBitmap = state.backdropBitmap,
                    ambientPrimary = Color(state.ambientPrimaryArgb),
                    ambientAccent = Color(state.ambientAccentArgb)
                )
            }
        }

        val dynamicSheetHeight = (containerHeight * currentFraction).coerceIn(220.dp, containerHeight)
        val sheetModifier = if (fullProgress < 0.995f) {
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 580.dp + (1200.dp * fullProgress))
                .fillMaxWidth()
                .height(dynamicSheetHeight)
                .onGloballyPositioned { coords ->
                    sheetOriginInRoot = coords.positionInRoot()
                }
                .clip(sheetShape)
        } else {
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
        }

        Box(modifier = sheetModifier) {
            if (fullProgress < 0.98f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 1f - fullProgress }
                ) {
                    HalfSheetWarmSmokedBackdrop(
                        state = state,
                        cornerRadiusDp = dynamicCorner,
                        sheetOriginInRoot = sheetOriginInRoot,
                        animateClock = animateClock,
                        morphEnergy = ((currentFraction - 0.50f).coerceIn(0f, 0.35f) / 0.35f)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .then(
                        if (fullProgress < 0.995f) {
                            Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                                .imePadding()
                        } else {
                            Modifier
                                .fillMaxSize()
                                .widthIn(max = 580.dp)
                        }
                    )
                    .align(Alignment.Center)
            ) {
                // Top bar: velocity-tracked pull down on Half -> Full, swipe up -> collapse, plus top-right expand/collapse icon
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (isHalfSheet) 14.dp else 18.dp,
                            vertical = if (isHalfSheet) 2.dp else 10.dp
                        )
                        .pointerInput(isHalfSheet, containerHeightPx, onCollapse, onExpandToFull) {
                            detectVerticalDragGestures(
                                onDragStart = { onSheetDragStart() },
                                onVerticalDrag = { change, dragAmount ->
                                    onSheetDragDelta(change.uptimeMillis, change.position, dragAmount)
                                },
                                onDragEnd = { onSheetDragEnd() },
                                onDragCancel = { onSheetDragCancel() }
                            )
                        }
                ) {
                    if (isHalfSheet) {
                        val badgeLabel = when {
                            isTtsSpeaking || state.voiceState == VoiceSessionState.SPEAKING -> "Speaking"
                            state.voiceState == VoiceSessionState.LISTENING -> "Listening"
                            state.voiceState == VoiceSessionState.THINKING ||
                                state.voiceState == VoiceSessionState.CONNECTING -> "Thinking"
                            else -> "Gemini"
                        }
                        val badgeColor = when (badgeLabel) {
                            "Speaking" -> Color(0xFFFFB454)
                            "Listening" -> PrismCyan
                            "Thinking" -> Color(0xFF9E7BFF)
                            else -> EmeraldLive
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .border(0.85.dp, badgeColor.copy(alpha = 0.45f), CircleShape)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("half_sheet_status_pill"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(badgeColor)
                            )
                            Text(
                                text = badgeLabel,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .width(40.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(handleColor)
                        )
                    }

                    IconButton(
                        onClick = {
                            if (isHalfSheet) onExpandToFull() else onCollapse()
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(48.dp)
                            .testTag(if (isHalfSheet) "half_sheet_expand_button" else "full_page_collapse_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    lerp(
                                        Color(0xFF282624).copy(alpha = 0.72f),
                                        Color(0xFFECEFF4).copy(alpha = 0.92f),
                                        lightModeBlend
                                    )
                                )
                                .border(
                                    width = 0.85.dp,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            lerp(Color.White.copy(alpha = 0.30f), Color(0xFFCBD5E1), lightModeBlend),
                                            lerp(Color.White.copy(alpha = 0.08f), Color(0xFFE2E8F0), lightModeBlend)
                                        )
                                    ),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isHalfSheet) {
                                    Icons.Rounded.OpenInFull
                                } else {
                                    Icons.Rounded.CloseFullscreen
                                },
                                contentDescription = stringResource(
                                    if (isHalfSheet) R.string.cd_expand_full_page else R.string.cd_collapse_full_page
                                ),
                                tint = primaryInk,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Scrollable conversation / rich light-reader stream
                val activeReaderArticle = state.readerArticle?.takeIf { !isHalfSheet }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(
                            horizontal = if (isHalfSheet) 22.dp else 24.dp,
                            vertical = if (isHalfSheet) 2.dp else 6.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(if (isHalfSheet) 14.dp else 18.dp)
                ) {
                    if (activeReaderArticle != null) {
                        ReaderArticleSection(
                            article = activeReaderArticle,
                            primaryInk = primaryInk,
                            secondaryInk = secondaryInk,
                            isLightReader = isLightReader,
                            onOpenSource = { chip ->
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(chip.url)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(intent) }
                                onWidgetAction(GeminiWidgetAction.OpenActionUri(chip.url, chip.label))
                            },
                            onFollowUpClick = { prompt -> onSubmitQuery(prompt) }
                        )
                    } else {
                        if (!isHalfSheet && threadMessages.size > 2) {
                            threadMessages.dropLast(2).takeLast(4).forEach { pastMsg ->
                                if (pastMsg.role == MessageRole.USER) {
                                    UserPromptGlassBubble(
                                        text = pastMsg.text,
                                        isLightReader = isLightReader
                                    )
                                } else {
                                    AssistantBoldFormattedText(
                                        text = pastMsg.text,
                                        primaryInk = primaryInk,
                                        secondaryInk = secondaryInk,
                                        onWidgetAction = onWidgetAction
                                    )
                                }
                            }
                        }

                        if (effectiveUserPrompt.isNotBlank() && (!isHalfSheet || state.lastUserPrompt.isNotBlank())) {
                            UserPromptGlassBubble(
                                text = effectiveUserPrompt,
                                isLightReader = isLightReader,
                                modifier = Modifier.testTag("full_page_user_bubble")
                            )
                        }

                        if (effectiveResponse.isNotBlank()) {
                            AssistantBoldFormattedText(
                                text = effectiveResponse,
                                primaryInk = primaryInk,
                                secondaryInk = secondaryInk,
                                onWidgetAction = onWidgetAction,
                                modifier = Modifier.testTag("full_page_assistant_text")
                            )
                        }

                        if (effectiveCitation != null) {
                            EmbeddedSourceCitationCard(
                                citation = effectiveCitation,
                                isWarmHalfGlass = isHalfSheet,
                                isLightReader = isLightReader,
                                onClick = {
                                    val prompt = if (effectiveCitation.senderName == "Aga") {
                                        "Tell me care tips for Calathea and draft a reply to Aga"
                                    } else {
                                        "Find a quick recipe for coconut cookies and draft a reply to ${effectiveCitation.senderName}"
                                    }
                                    onSubmitQuery(prompt)
                                }
                            )
                        }

                        if (state.richWidget != null) {
                            NestedFrostedWidgetPill(
                                widget = state.richWidget,
                                ambientPrimary = Color(state.ambientPrimaryArgb),
                                ambientAccent = Color(state.ambientAccentArgb),
                                onAction = onWidgetAction
                            )
                        }

                        if (effectiveFollowUp.isNotBlank()) {
                            UserPromptGlassBubble(
                                text = effectiveFollowUp,
                                isLightReader = isLightReader,
                                onClick = { onSubmitQuery(effectiveFollowUp) },
                                modifier = Modifier.testTag("full_page_followup_text")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Quick action pills triggered by `+` button (Grab Screen, Pick Photo, Paste Clipboard, New Chat)
                AnimatedVisibility(
                    visible = showQuickActions,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FullPageQuickActionPill(
                            icon = Icons.Rounded.ScreenshotMonitor,
                            label = stringResource(R.string.full_page_action_capture),
                            isLightReader = isLightReader,
                            onClick = {
                                showQuickActions = false
                                onCaptureScreen()
                            },
                            testTag = "full_page_action_capture"
                        )
                        FullPageQuickActionPill(
                            icon = Icons.Rounded.PhotoLibrary,
                            label = "Pick Photo",
                            isLightReader = isLightReader,
                            onClick = {
                                showQuickActions = false
                                if (onPickPhoto != null) {
                                    onPickPhoto()
                                } else {
                                    val pickerIntent = Intent(android.provider.MediaStore.ACTION_PICK_IMAGES).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { context.startActivity(pickerIntent) }
                                }
                            },
                            testTag = "full_page_action_pick_photo"
                        )
                        FullPageQuickActionPill(
                            icon = Icons.Rounded.ContentPaste,
                            label = "Paste",
                            isLightReader = isLightReader,
                            onClick = {
                                showQuickActions = false
                                val clipMgr = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val pasted = clipMgr?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (pasted.isNotBlank()) {
                                    onQueryChange(pasted.trim())
                                }
                            },
                            testTag = "full_page_action_paste"
                        )
                        FullPageQuickActionPill(
                            icon = Icons.Rounded.Share,
                            label = "Share Context",
                            isLightReader = isLightReader,
                            onClick = {
                                showQuickActions = false
                                val shareBody = buildString {
                                    if (state.screenContextApp.isNotBlank()) {
                                        append("App: ").append(state.screenContextApp).append("\n")
                                    }
                                    if (effectiveResponse.isNotBlank()) {
                                        append(effectiveResponse.replace("**", "").replace("`", ""))
                                    } else if (state.screenContextSummary.isNotBlank()) {
                                        append(state.screenContextSummary)
                                    } else {
                                        append("LiquidGlassGemini")
                                    }
                                }.trim()
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareBody)
                                }
                                val chooser = Intent.createChooser(sendIntent, "Share Context").apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(chooser) }
                            },
                            testTag = "full_page_action_share_context"
                        )
                        FullPageQuickActionPill(
                            icon = Icons.Rounded.GraphicEq,
                            label = stringResource(R.string.full_page_action_new_chat),
                            isLightReader = isLightReader,
                            onClick = {
                                showQuickActions = false
                                onNewChat()
                            },
                            testTag = "full_page_action_new_chat"
                        )
                    }
                }

                // Minimal Neutral Liquid Glass Live Bidirectional Audio Strip
                AnimatedVisibility(
                    visible = isLiveVoice,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 }
                ) {
                    LiveVoiceSessionStrip(
                        voiceState = state.voiceState,
                        isMicMuted = state.isMicMuted,
                        isPlaceholderMode = state.isVoicePlaceholderMode,
                        liveInputTranscript = state.liveInputTranscript,
                        audioLevel = state.audioLevel,
                        audioSpectrum = state.audioSpectrum,
                        animateClock = animateClock,
                        ambientPrimary = Color(state.ambientPrimaryArgb),
                        ambientAccent = Color(state.ambientAccentArgb),
                        onToggleMute = onToggleMute,
                        onStopSession = onStopLiveVoice
                    )
                }

                // Bottom Liquid Glass Ask Dock (Smoked crystal in Half-Sheet; Frosted Light Glass in Full Reader)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(isHalfSheet, containerHeightPx, onCollapse, onExpandToFull) {
                            detectVerticalDragGestures(
                                onDragStart = { onSheetDragStart() },
                                onVerticalDrag = { change, dragAmount ->
                                    onSheetDragDelta(change.uptimeMillis, change.position, dragAmount)
                                },
                                onDragEnd = { onSheetDragEnd() },
                                onDragCancel = { onSheetDragCancel() }
                            )
                        }
                ) {
                    FullPageBottomAskDock(
                        query = state.searchQuery,
                        engineMode = state.engineMode,
                        isHalfSheet = isHalfSheet,
                        isLightReader = isLightReader,
                        isLiveVoice = isLiveVoice,
                        audioLevel = state.audioLevel,
                        audioSpectrum = state.audioSpectrum,
                        animateClock = animateClock,
                        ambientPrimary = Color(state.ambientPrimaryArgb),
                        ambientAccent = Color(state.ambientAccentArgb),
                        onTogglePlusMenu = { showQuickActions = !showQuickActions },
                        onQueryChange = onQueryChange,
                        onSubmitQuery = onSubmitQuery,
                        onFocusChanged = onInputFocusChanged,
                        onMicClick = onMicClick
                    )
                }

                // Cleanly padded 4-button action capsule (Replay, Mic/Stop, Expand, Collapse) + drag handle on Half sheet
                if (isHalfSheet) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.09f))
                                .border(0.85.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .padding(horizontal = 10.dp, vertical = 2.dp)
                                .testTag("half_sheet_action_capsule"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    val spoken = effectiveResponse.replace("**", "").trim()
                                    val tts = ttsEngine
                                    if (tts != null && spoken.isNotEmpty()) {
                                        if (isTtsSpeaking) {
                                            runCatching { tts.stop() }
                                            isTtsSpeaking = false
                                        } else {
                                            isTtsSpeaking = true
                                            runCatching {
                                                tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "lg_replay")
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("half_action_replay")
                            ) {
                                Icon(
                                    imageVector = if (isTtsSpeaking) Icons.Rounded.Stop else Icons.Rounded.Replay,
                                    contentDescription = "Replay response aloud",
                                    tint = if (isTtsSpeaking) Color(0xFFFFB454) else Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (isLiveVoice) onStopLiveVoice() else onMicClick()
                                },
                                modifier = Modifier.testTag("half_action_mic_stop")
                            ) {
                                Icon(
                                    imageVector = if (isLiveVoice) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = if (isLiveVoice) "Stop listening" else "Start voice follow-up",
                                    tint = if (isLiveVoice) PrismCyan else Color.White.copy(alpha = 0.92f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = onExpandToFull,
                                modifier = Modifier.testTag("half_action_expand")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInFull,
                                    contentDescription = "Expand to full reader",
                                    tint = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onDismissSheet,
                                modifier = Modifier.testTag("half_action_collapse")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "Collapse to Orb",
                                    tint = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp, top = 2.dp)
                            .pointerInput(isHalfSheet, containerHeightPx, onCollapse, onExpandToFull) {
                                detectVerticalDragGestures(
                                    onDragStart = { onSheetDragStart() },
                                    onVerticalDrag = { change, dragAmount ->
                                        onSheetDragDelta(change.uptimeMillis, change.position, dragAmount)
                                    },
                                    onDragEnd = { onSheetDragEnd() },
                                    onDragCancel = { onSheetDragCancel() }
                                )
                            }
                            .testTag("half_sheet_bottom_pull_handle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(44.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.36f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HalfSheetWarmSmokedBackdrop(
    state: OverlayUiState,
    cornerRadiusDp: androidx.compose.ui.unit.Dp,
    sheetOriginInRoot: Offset,
    animateClock: Boolean,
    morphEnergy: Float
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val backdropBitmap = state.backdropBitmap
    val ambientPrimary = Color(state.ambientPrimaryArgb)
    val ambientAccent = Color(state.ambientAccentArgb)
    val screenBoundsPx = remember(context, backdropBitmap) {
        val wm = context.getSystemService(WindowManager::class.java)
        val bounds = wm?.maximumWindowMetrics?.bounds
        val dm = context.resources.displayMetrics
        Offset(
            (bounds?.width() ?: dm.widthPixels).toFloat().coerceAtLeast(1f),
            (bounds?.height() ?: dm.heightPixels).toFloat().coerceAtLeast(1f)
        )
    }

    val userQuality by RenderPerfProfile.userGraphicsQuality.collectAsState()
    val effectiveQuality = remember(userQuality) {
        RenderPerfProfile.activeProfile.resolveGraphicsQuality(userQuality)
    }
    val useLightweight = remember(effectiveQuality) {
        RenderPerfProfile.activeProfile.useLightweightShaderPath(effectiveQuality)
    }
    val useHalfSheetAgsl = backdropBitmap != null &&
        !backdropBitmap.isRecycled &&
        effectiveQuality != com.liquidglass.gemini.system.ResolvedGraphicsQuality.PERFORMANCE
    val shaderController = remember(useHalfSheetAgsl, useLightweight) {
        if (useHalfSheetAgsl) LiquidGlassShader.Controller(useLightweight = useLightweight) else null
    }
    val shaderBrush = remember(shaderController) {
        shaderController?.runtimeShader?.let { ShaderBrush(it) }
    }

    if (useHalfSheetAgsl && shaderController != null && shaderBrush != null) {
        val isTypingInSheet = state.isInputFocused ||
            (state.searchQuery.isNotBlank() && state.voiceState != VoiceSessionState.SPEAKING)
        val sheetWaveVisibility = if (isTypingInSheet) 0f else 1f
        val isSheetShaderActive = !isTypingInSheet && (state.audioLevel > 0.02f || morphEnergy > 0.02f)
        val envTiltState = rememberEnvironmentTiltState(enabled = animateClock && isSheetShaderActive)
        var shaderTime by remember { mutableFloatStateOf(0f) }

        LaunchedEffect(animateClock, isSheetShaderActive) {
            if (!animateClock || !isSheetShaderActive) return@LaunchedEffect
            var startNanos = 0L
            var lastAdvanceNanos = 0L
            while (true) {
                val delayMs = RenderPerfProfile.frameDelayMillis(isActivelyAnimating = true)
                if (delayMs > 0L) delay(delayMs)
                withFrameNanos { frameNanos ->
                    if (startNanos == 0L) startNanos = frameNanos
                    if (RenderPerfProfile.shouldAdvanceFrame(lastAdvanceNanos, frameNanos, isActivelyAnimating = true)) {
                        lastAdvanceNanos = frameNanos
                        shaderTime = (frameNanos - startNanos) / 1_000_000_000f
                    }
                }
            }
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val radiusPx = with(density) { cornerRadiusDp.toPx() }
            val scaleX = if (backdropBitmap.width > 0) screenBoundsPx.x / backdropBitmap.width.toFloat() else 1f
            val scaleY = if (backdropBitmap.height > 0) screenBoundsPx.y / backdropBitmap.height.toFloat() else 1f
            shaderController.updateUniforms(
                canvasSize = size,
                cardCenter = Offset(size.width * 0.5f, size.height * 0.5f - 6f),
                cardHalfSize = Offset(size.width * 0.5f - 1.5f, size.height * 0.5f - 1.5f),
                cornerRadius = radiusPx,
                stageProgress = 1.0f,
                morphEnergy = if (isTypingInSheet) 0f else morphEnergy,
                voiceEnergy = if (isTypingInSheet) 0f else state.audioLevel,
                time = shaderTime,
                audioLevel = if (isTypingInSheet) 0f else state.audioLevel,
                backdrop = backdropBitmap,
                backdropOffsetInScreen = sheetOriginInRoot,
                backdropScaleX = scaleX,
                backdropScaleY = scaleY,
                ambientPrimaryR = ambientPrimary.red,
                ambientPrimaryG = ambientPrimary.green,
                ambientPrimaryB = ambientPrimary.blue,
                ambientAccentR = ambientAccent.red,
                ambientAccentG = ambientAccent.green,
                ambientAccentB = ambientAccent.blue,
                waveVisibility = sheetWaveVisibility,
                refractionIndex = state.geometry.refractionIndex,
                dispersionIntensity = state.geometry.dispersionIntensity,
                frostBlurIntensity = state.geometry.frostBlurIntensity,
                gaussianScatter = state.geometry.gaussianScatter,
                specularIntensity = state.geometry.specularIntensity,
                envReflectionIntensity = state.geometry.envReflectionIntensity,
                envTilt = envTiltState.value,
                parallaxDepth = state.geometry.parallaxDepth,
                refractionIntensity = state.geometry.refractionIntensity,
                audioRefractionMultiplier = state.geometry.audioRefractionMultiplier,
                causticPosition = state.geometry.causticPosition,
                topMaskOpacity = state.geometry.topMaskOpacity,
                lowerScrimDarkness = state.geometry.lowerScrimDarkness,
                stateMode = if (isTypingInSheet) 0f else state.voiceState.toOrbStateMode()
            )
            drawRect(brush = shaderBrush)
        }
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            if (backdropBitmap != null && !backdropBitmap.isRecycled) {
                Image(
                    bitmap = backdropBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 0.56f }
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color(0x88151D30),
                            0.55f to Color(0x761A243A),
                            0.86f to Color(0x64212D46),
                            1.00f to Color(0x52283654)
                        )
                    )
                    .border(
                        width = 0.85.dp,
                        brush = Brush.linearGradient(
                            0.00f to Color.White.copy(alpha = 0.28f),
                            0.45f to Color.White.copy(alpha = 0.05f),
                            1.00f to ambientAccent.copy(alpha = 0.24f)
                        ),
                        shape = RoundedCornerShape(
                            topStart = 0.dp,
                            topEnd = 0.dp,
                            bottomStart = cornerRadiusDp,
                            bottomEnd = cornerRadiusDp
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(84.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                ambientPrimary.copy(alpha = 0.08f),
                                ambientAccent.copy(alpha = 0.12f)
                            )
                        )
                    )
            )
        }
    }
}

@Composable
private fun FullPageLightReaderBackdrop(
    backdropBitmap: Bitmap?,
    ambientPrimary: Color,
    ambientAccent: Color
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.00f to Color(0xFAFFFFFF),
                    0.72f to Color(0xF6F8FAFC),
                    1.00f to Color(0xF2EFF3F8)
                )
            )
    ) {
        if (backdropBitmap != null && !backdropBitmap.isRecycled) {
            Image(
                bitmap = backdropBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.BottomCenter,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(220.dp)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        alpha = 0.14f
                    }
                    .then(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Modifier.blur(if (RenderPerfProfile.isEmulator) 12.dp else 26.dp)
                        } else {
                            Modifier
                        }
                    )
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.45f to Color.Black,
                                1.00f to Color.Black
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
            )
        }

        // Subtle refractive bottom edge sheen for the pinned Liquid Glass reader dock
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(140.dp)
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        0.60f to ambientAccent.copy(alpha = 0.04f),
                        1.00f to ambientPrimary.copy(alpha = 0.06f)
                    )
                )
        )
    }
}

@Composable
private fun ReaderArticleSection(
    article: ReaderArticleData,
    primaryInk: Color,
    secondaryInk: Color,
    isLightReader: Boolean,
    onOpenSource: (SourceChipData) -> Unit,
    onFollowUpClick: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("full_page_reader_article"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = article.title,
            fontFamily = PlusJakartaSansFontFamily,
            fontSize = 27.sp,
            lineHeight = 33.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
            color = primaryInk,
            modifier = Modifier.testTag("reader_article_title")
        )

        AssistantBoldFormattedText(
            text = article.leadParagraph,
            primaryInk = primaryInk,
            secondaryInk = secondaryInk,
            modifier = Modifier.testTag("full_page_assistant_text")
        )

        if (article.bulletFacts.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                article.bulletFacts.forEach { fact ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "•",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 17.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = secondaryInk
                        )
                        AssistantBoldFormattedText(
                            text = fact,
                            primaryInk = primaryInk,
                            secondaryInk = secondaryInk,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (article.sourceChips.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                article.sourceChips.forEachIndexed { idx, chip ->
                    SourceCitationPill(
                        chip = chip,
                        isLightReader = isLightReader,
                        onClick = { onOpenSource(chip) },
                        modifier = Modifier.testTag("reader_source_chip_$idx")
                    )
                }
            }
        }

        if (article.followUpBubble.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            UserPromptGlassBubble(
                text = article.followUpBubble,
                isLightReader = isLightReader,
                onClick = { onFollowUpClick(article.followUpBubble) },
                modifier = Modifier.testTag("full_page_followup_text")
            )
        }
    }
}

@Composable
private fun SourceCitationPill(
    chip: SourceChipData,
    isLightReader: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (isLightReader) Color(0xFFF1F3F6) else Color.White.copy(alpha = 0.14f)
    val borderColor = if (isLightReader) Color(0xFFE2E6EC) else Color.White.copy(alpha = 0.24f)
    val ink = if (isLightReader) Color(0xFF1F2937) else Color.White

    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(0.9.dp, borderColor, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = chip.label,
            fontFamily = PlusJakartaSansFontFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = ink,
            maxLines = 1
        )
        Icon(
            imageVector = Icons.Rounded.OpenInNew,
            contentDescription = "Open ${chip.label}",
            tint = ink.copy(alpha = 0.65f),
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun UserPromptGlassBubble(
    text: String,
    isLightReader: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val bubbleBrush = if (isLightReader) {
        Brush.verticalGradient(
            colors = listOf(Color(0xFFF1F3F6), Color(0xFFE9ECF2))
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF23252C).copy(alpha = 0.90f),
                Color(0xFF17181D).copy(alpha = 0.94f)
            )
        )
    }
    val borderBrush = if (isLightReader) {
        Brush.verticalGradient(colors = listOf(Color(0xFFE2E6EE), Color(0xFFD7DCE6)))
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.04f)
            )
        )
    }
    val textColor = if (isLightReader) Color(0xFF111318) else Color(0xFFF3F4F6)

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterEnd
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 286.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(bubbleBrush)
                .border(
                    width = 0.85.dp,
                    brush = borderBrush,
                    shape = RoundedCornerShape(24.dp)
                )
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = text,
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 15.5.sp,
                lineHeight = 21.5.sp,
                fontWeight = FontWeight.Medium,
                color = textColor
            )
        }
    }
}

@Composable
private fun AssistantBoldFormattedText(
    text: String,
    primaryInk: Color = Color(0xFFEBECEF),
    secondaryInk: Color = Color(0xFFD1D5DB),
    onWidgetAction: (GeminiWidgetAction) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val blocks = remember(text) { parseGlassResponseBlocks(text) }
    val isDarkInk = primaryInk.red < 0.3f
    val boldColor = if (isDarkInk) Color(0xFF0A0C10) else Color.White
    val codeColor = if (isDarkInk) Color(0xFF0F4C81) else PrismCyan
    val codeBg = if (isDarkInk) Color(0xFFE8EEF7) else Color.White.copy(alpha = 0.12f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is GlassTextBlock.Heading -> {
                    val annotated = remember(block.text, boldColor, codeColor, codeBg) {
                        FullPageAssistantFormatter.buildRichAnnotatedString(
                            input = block.text,
                            baseColor = boldColor,
                            boldColor = boldColor,
                            codeColor = codeColor,
                            codeBackground = codeBg,
                            baseWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = annotated,
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = when (block.level) {
                            1 -> 21.sp
                            2 -> 19.sp
                            else -> 17.sp
                        },
                        lineHeight = 26.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                is GlassTextBlock.Paragraph -> {
                    val annotated = remember(block.text, primaryInk, boldColor, codeColor, codeBg) {
                        FullPageAssistantFormatter.buildRichAnnotatedString(
                            input = block.text,
                            baseColor = primaryInk,
                            boldColor = boldColor,
                            codeColor = codeColor,
                            codeBackground = codeBg,
                            baseWeight = FontWeight.Normal
                        )
                    }
                    Text(
                        text = annotated,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 16.5.sp,
                        lineHeight = 23.5.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                is GlassTextBlock.Bullet -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Text(
                            text = "•",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 16.5.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = secondaryInk
                        )
                        val annotated = remember(block.text, primaryInk, boldColor, codeColor, codeBg) {
                            FullPageAssistantFormatter.buildRichAnnotatedString(
                                input = block.text,
                                baseColor = primaryInk,
                                boldColor = boldColor,
                                codeColor = codeColor,
                                codeBackground = codeBg,
                                baseWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = annotated,
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 16.sp,
                            lineHeight = 22.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is GlassTextBlock.Numbered -> {
                    val placeName = block.leadIn?.replace("**", "")?.trimEnd(':')?.trim()
                    val rowMod = if (!placeName.isNullOrBlank()) {
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onWidgetAction(
                                    GeminiWidgetAction.OpenActionUri(
                                        uri = "geo:0,0?q=${Uri.encode(placeName)}",
                                        label = placeName
                                    )
                                )
                            }
                            .padding(vertical = 3.dp)
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    Row(
                        modifier = rowMod,
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${block.number}.",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 15.5.sp,
                            lineHeight = 22.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = secondaryInk
                        )
                        val annotated = remember(block, primaryInk, boldColor, codeColor, codeBg) {
                            buildAnnotatedString {
                                if (!block.leadIn.isNullOrBlank()) {
                                    append(
                                        FullPageAssistantFormatter.buildRichAnnotatedString(
                                            input = block.leadIn,
                                            baseColor = boldColor,
                                            boldColor = boldColor,
                                            codeColor = codeColor,
                                            codeBackground = codeBg,
                                            baseWeight = FontWeight.Bold
                                        )
                                    )
                                    if (block.body.isNotEmpty()) append(" ")
                                }
                                append(
                                    FullPageAssistantFormatter.buildRichAnnotatedString(
                                        input = block.body,
                                        baseColor = primaryInk,
                                        boldColor = boldColor,
                                        codeColor = codeColor,
                                        codeBackground = codeBg,
                                        baseWeight = FontWeight.Normal
                                    )
                                )
                            }
                        }
                        Text(
                            text = annotated,
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 16.sp,
                            lineHeight = 22.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmbeddedSourceCitationCard(
    citation: MessageCitationData,
    isWarmHalfGlass: Boolean,
    isLightReader: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val avatarColors = remember(citation.senderName) {
        if (citation.senderName.equals("Aga", ignoreCase = true)) {
            listOf(Color(0xFFE8649A), Color(0xFFB33974), Color(0xFF622048))
        } else {
            listOf(Color(0xFFE0A98A), Color(0xFF9C583B), Color(0xFF47251D))
        }
    }
    val titleColor = if (isLightReader) Color(0xFF111318) else Color.White
    val snippetColor = if (isLightReader) Color(0xFF4B5563) else Color(0xFFD1D5DB)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .then(
                if (isLightReader) {
                    Modifier
                        .background(Color(0xFFF3F5F8))
                        .border(0.9.dp, Color(0xFFE2E6EE), RoundedCornerShape(24.dp))
                } else {
                    Modifier.liquidGlassSurface(
                        cornerRadius = 24.dp,
                        tint = if (isWarmHalfGlass) Color(0xFF4A3D34) else Color.Transparent,
                        elevated = true,
                        meniscusStrength = 1.15f,
                        rimStrength = 1.10f
                    )
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp)
            .testTag("full_page_citation_card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.size(44.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(colors = avatarColors))
                    .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = citation.avatarInitials.ifBlank { citation.senderName.take(1).uppercase() },
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(18.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF28CD41))
                    .border(1.dp, if (isLightReader) Color.White else Color(0xFF14151A), RoundedCornerShape(5.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChatBubble,
                    contentDescription = citation.sourceApp,
                    tint = Color.White,
                    modifier = Modifier.size(10.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = citation.senderName,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = citation.dateLabel,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 12.sp,
                    color = Color(0xFF8E929B),
                    maxLines = 1
                )
            }
            Text(
                text = citation.messageSnippet,
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                color = snippetColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FullPageQuickActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isLightReader: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val fg = if (isLightReader) Color(0xFF111318) else Color.White
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .then(
                if (isLightReader) {
                    Modifier
                        .background(Color(0xFFF0F3F8))
                        .border(0.9.dp, Color(0xFFDCE2EC), RoundedCornerShape(50))
                } else {
                    Modifier.liquidGlassSurface(
                        cornerRadius = 50.dp,
                        tint = Color.Transparent,
                        elevated = true
                    )
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun FullPageBottomAskDock(
    query: String,
    engineMode: AiEngineMode,
    isHalfSheet: Boolean,
    isLightReader: Boolean,
    isLiveVoice: Boolean,
    audioLevel: Float,
    audioSpectrum: List<Float>,
    animateClock: Boolean,
    ambientPrimary: Color,
    ambientAccent: Color,
    onTogglePlusMenu: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onMicClick: () -> Unit
) {
    val dockInk = if (isLightReader) Color(0xFF111318) else Color.White
    val placeholderInk = if (isLightReader) Color(0xFF6B7280) else Color.White.copy(alpha = 0.86f)
    val glassCircleColors = when {
        isLightReader -> listOf(Color(0xF2F4F6FA), Color(0xE8E7ECF4))
        isHalfSheet -> listOf(Color(0xFF4B4742).copy(alpha = 0.40f), Color(0xFF24221F).copy(alpha = 0.54f))
        else -> listOf(
            Color.White.copy(alpha = 0.22f),
            Color(0xFF1C2029).copy(alpha = 0.26f),
            Color.White.copy(alpha = 0.10f)
        )
    }
    val glassBorderBrush = Brush.verticalGradient(
        colors = when {
            isLightReader -> listOf(Color.White, Color(0xFFD5DCE6))
            isHalfSheet -> listOf(Color.White.copy(alpha = 0.46f), Color.White.copy(alpha = 0.14f))
            else -> listOf(
                Color.White.copy(alpha = 0.64f),
                Color.White.copy(alpha = 0.16f),
                Color.White.copy(alpha = 0.34f)
            )
        }
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        IconButton(
            onClick = onTogglePlusMenu,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(colors = glassCircleColors))
                .border(
                    width = 1.dp,
                    brush = glassBorderBrush,
                    shape = CircleShape
                )
                .testTag("full_page_plus_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.cd_full_page_more_actions),
                tint = dockInk,
                modifier = Modifier.size(22.dp)
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(50))
                .background(Brush.verticalGradient(colors = glassCircleColors))
                .border(
                    width = 1.dp,
                    brush = glassBorderBrush,
                    shape = RoundedCornerShape(50)
                )
                .padding(start = 18.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    cursorBrush = SolidColor(if (isLightReader) Color(0xFF0A84FF) else Color.White),
                    textStyle = TextStyle(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Normal,
                        color = dockInk
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (query.isNotBlank()) {
                                onSubmitQuery(query.trim())
                            }
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("full_page_ask_input")
                        .onFocusChanged { onFocusChanged(it.isFocused) },
                    decorationBox = { innerTextField ->
                        if (query.isEmpty()) {
                            Text(
                                text = if (engineMode == AiEngineMode.GEMINI_INTELLIGENCE) {
                                    stringResource(R.string.full_page_ask_intelligence_placeholder)
                                } else {
                                    stringResource(R.string.full_page_ask_placeholder)
                                },
                                fontFamily = PlusJakartaSansFontFamily,
                                fontSize = 15.5.sp,
                                color = placeholderInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    }
                )
            }

            if (query.isNotBlank()) {
                IconButton(
                    onClick = { onSubmitQuery(query.trim()) },
                    modifier = Modifier.testTag("full_page_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.threads_send_reply),
                        tint = dockInk,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        val micBorderBrush = if (isLiveVoice) {
            Brush.verticalGradient(
                colors = listOf(
                    ambientAccent.copy(alpha = 0.85f),
                    ambientPrimary.copy(alpha = 0.55f)
                )
            )
        } else {
            glassBorderBrush
        }
        IconButton(
            onClick = onMicClick,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(colors = glassCircleColors))
                .border(
                    width = if (isLiveVoice) 1.35.dp else 1.dp,
                    brush = micBorderBrush,
                    shape = CircleShape
                )
                .testTag("full_page_mic_button")
        ) {
            Icon(
                imageVector = if (isLiveVoice) Icons.Rounded.Stop else Icons.Rounded.Mic,
                contentDescription = stringResource(R.string.cd_mic_action),
                tint = if (isLiveVoice) PrismCyan else dockInk,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun LiveVoiceSessionStrip(
    voiceState: VoiceSessionState,
    isMicMuted: Boolean,
    isPlaceholderMode: Boolean,
    liveInputTranscript: String,
    audioLevel: Float,
    audioSpectrum: List<Float>,
    animateClock: Boolean,
    ambientPrimary: Color,
    ambientAccent: Color,
    onToggleMute: () -> Unit,
    onStopSession: () -> Unit
) {
    val statusText = when {
        isMicMuted -> stringResource(R.string.live_voice_status_muted)
        voiceState == VoiceSessionState.CONNECTING -> stringResource(R.string.live_voice_status_connecting)
        voiceState == VoiceSessionState.SPEAKING -> stringResource(R.string.live_voice_status_speaking)
        voiceState == VoiceSessionState.THINKING -> stringResource(R.string.live_voice_status_thinking)
        else -> stringResource(R.string.live_voice_status_listening)
    }
    val stripTint = when {
        isMicMuted -> Color.Transparent
        voiceState == VoiceSessionState.SPEAKING -> EmeraldLive
        voiceState == VoiceSessionState.CONNECTING || voiceState == VoiceSessionState.THINKING -> com.example.ui.theme.PrismAmber
        else -> PrismCyan
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(28.dp))
            .liquidGlassSurface(
                cornerRadius = 28.dp,
                tint = stripTint,
                elevated = true,
                meniscusStrength = 1.15f,
                rimStrength = 1.15f
            )
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("live_voice_session_strip"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                LiquidMetalOrbIcon(
                    size = 24.dp,
                    audioLevel = if (isMicMuted) 0f else audioLevel,
                    spectrumBands = if (isMicMuted) emptyList() else audioSpectrum,
                    isActive = !isMicMuted,
                    showSpectrum = !isMicMuted && (voiceState == VoiceSessionState.LISTENING || voiceState == VoiceSessionState.SPEAKING),
                    stateMode = if (isMicMuted) 0f else voiceState.toOrbStateMode(),
                    animateClock = animateClock,
                    ambientPrimary = ambientPrimary,
                    ambientAccent = ambientAccent,
                    testTagName = "live_voice_strip_orb"
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = statusText,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (liveInputTranscript.isNotBlank()) {
                        Text(
                            text = liveInputTranscript,
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (isMicMuted) 0.22f else 0.10f))
                        .border(1.dp, Color.White.copy(alpha = 0.32f), CircleShape)
                        .testTag("live_voice_mute_button")
                ) {
                    Icon(
                        imageVector = if (isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = stringResource(R.string.cd_live_voice_mute),
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }

                IconButton(
                    onClick = onStopSession,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.36f), CircleShape)
                        .testTag("live_voice_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = stringResource(R.string.cd_live_voice_stop),
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        if (isPlaceholderMode) {
            Text(
                text = stringResource(R.string.live_voice_firebase_notice),
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 11.5.sp,
                color = Color.White.copy(alpha = 0.72f),
                lineHeight = 15.sp,
                modifier = Modifier.testTag("live_voice_firebase_notice")
            )
        }
    }
}
