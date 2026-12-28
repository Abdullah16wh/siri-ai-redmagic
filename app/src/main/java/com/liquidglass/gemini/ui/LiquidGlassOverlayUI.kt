package com.liquidglass.gemini.ui

import android.net.Uri
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.PrismAmber
import com.example.ui.theme.PrismCyan
import com.example.ui.theme.PrismViolet
import com.example.ui.theme.SpaceGroteskFontFamily
import com.liquidglass.gemini.live.AudioSpectrumAnalyzer
import com.liquidglass.gemini.model.AiEngineMode
import com.liquidglass.gemini.model.GeminiWidgetAction
import com.liquidglass.gemini.model.GeminiWidgetType
import com.liquidglass.gemini.model.OverlayMode
import com.liquidglass.gemini.model.OverlayUiState
import com.liquidglass.gemini.model.RichWidgetData
import com.liquidglass.gemini.model.VoiceSessionState
import com.liquidglass.gemini.shader.LiquidGlassShader
import com.liquidglass.gemini.shader.TouchRippleController
import com.liquidglass.gemini.system.RenderPerfProfile
import com.liquidglass.gemini.system.rememberEnvironmentTiltState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

private const val MORPH_DAMPING_RATIO = 0.82f
private const val MORPH_STIFFNESS = 420f

/**
 * 3-Stage Viscous Morphing Liquid Glass Gemini Overlay UI.
 *
 * Uses continuous spring-physics morph progress (`stageProgress`) paired with kinetic morph energy
 * (`morphEnergy`) and living Siri/Gemini aurora harmonics fed directly into [LiquidGlassShader]:
 *  1. **Compact Punch-Hole Droplet (`80dp × 70dp`, `35dp` radius)**
 *  2. **"Search or Ask" Pill (`378dp × 82dp`, `41dp` radius)**
 *  3. **Expanded Gemini Glass Card (`382dp × 188–364dp`, `40–48dp` radius)**
 */
@Composable
fun LiquidGlassOverlayUI(
    state: OverlayUiState,
    onTapToggle: () -> Unit,
    onLongPressVoice: () -> Unit,
    onSwipeDownCapture: () -> Unit,
    onPullDownHalf: () -> Unit = onSwipeDownCapture,
    onPullDownExpand: () -> Unit = onSwipeDownCapture,
    onSearchQueryChange: (String) -> Unit = {},
    onSubmitQuery: (String) -> Unit = {},
    onInputFocusChanged: (Boolean) -> Unit = {},
    onWidgetAction: (GeminiWidgetAction) -> Unit = {},
    modifier: Modifier = Modifier,
    backdropOriginOverride: Offset? = null,
    stageOriginInRoot: Offset = Offset.Zero,
    backdropScale: Float = 1f,
    applyGeometryOffsets: Boolean = true,
    animateClock: Boolean = true,
    rippleController: TouchRippleController? = null,
    captureLocalTaps: Boolean = true
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    val morphSpringDp = remember {
        spring<Dp>(dampingRatio = MORPH_DAMPING_RATIO, stiffness = MORPH_STIFFNESS)
    }
    val morphSpringFloat = remember {
        spring<Float>(dampingRatio = MORPH_DAMPING_RATIO, stiffness = MORPH_STIFFNESS)
    }

    val smoothSpectrumBands = remember { FloatArray(AudioSpectrumAnalyzer.BAND_COUNT) }
    val zeroSpectrumBands = remember { FloatArray(AudioSpectrumAnalyzer.BAND_COUNT) }
    val latestTargetSpectrum = rememberUpdatedState(state.audioSpectrum)
    if (!animateClock) {
        for (i in 0 until AudioSpectrumAnalyzer.BAND_COUNT) {
            smoothSpectrumBands[i] = state.audioSpectrum.getOrElse(i) { 0f }.coerceIn(0f, 1f)
        }
    }

    val isLiveVoice = state.voiceState == VoiceSessionState.LISTENING ||
        state.voiceState == VoiceSessionState.SPEAKING ||
        state.voiceState == VoiceSessionState.CONNECTING ||
        state.voiceState == VoiceSessionState.THINKING

    var swipeAccumulator by remember { mutableFloatStateOf(0f) }
    var shaderTime by remember { mutableFloatStateOf(0f) }

    val activeRippleController = rippleController ?: remember { TouchRippleController() }
    var rippleTickNanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(activeRippleController, activeRippleController.rippleEpoch) {
        var now = System.nanoTime()
        if (!activeRippleController.hasActiveRipples(now)) return@LaunchedEffect
        rippleTickNanos = now
        while (activeRippleController.hasActiveRipples(now)) {
            val delayMs = RenderPerfProfile.frameDelayMillis(isActivelyAnimating = true)
            if (delayMs > 0L) delay(delayMs)
            withFrameNanos {
                now = System.nanoTime()
                rippleTickNanos = now
            }
        }
    }

    var localInputFocused by remember { mutableStateOf(false) }
    var lastInputWasTyped by remember { mutableStateOf(false) }
    val effectiveInputFocused = state.isInputFocused || localInputFocused
    LaunchedEffect(effectiveInputFocused, state.searchQuery, state.voiceState) {
        if (effectiveInputFocused || state.searchQuery.isNotBlank()) {
            lastInputWasTyped = true
        } else if (state.voiceState == VoiceSessionState.LISTENING || state.voiceState == VoiceSessionState.SPEAKING) {
            lastInputWasTyped = false
        } else if (state.voiceState == VoiceSessionState.IDLE) {
            lastInputWasTyped = false
        }
    }
    val suppressForTyping = effectiveInputFocused ||
        (state.searchQuery.isNotBlank() && state.voiceState != VoiceSessionState.SPEAKING) ||
        (lastInputWasTyped && (state.voiceState == VoiceSessionState.THINKING || state.voiceState == VoiceSessionState.CONNECTING))

    val showAmbientWaves = shouldShowAmbientGlassWaves(
        isInputFocused = effectiveInputFocused,
        searchQuery = state.searchQuery,
        voiceState = state.voiceState,
        lastInputWasTyped = lastInputWasTyped
    )
    val waveVisibility by animateFloatAsState(
        targetValue = if (showAmbientWaves) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
        label = "wave_visibility"
    )

    val smoothedAudioLevel by animateFloatAsState(
        targetValue = if (suppressForTyping) 0f else state.audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 400f),
        label = "audio_level"
    )

    val voiceEnergy by animateFloatAsState(
        targetValue = if (isLiveVoice && !suppressForTyping) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 260f),
        label = "voice_energy"
    )
    val smoothStateMode by animateFloatAsState(
        targetValue = if (suppressForTyping) 0f else state.voiceState.toOrbStateMode(),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 240f),
        label = "glass_state_mode"
    )

    val targetStage = when (state.mode) {
        OverlayMode.COMPACT_DROPLET -> 0.0f
        OverlayMode.ASK_BAR -> 0.5f
        OverlayMode.EXPANDED_CARD, OverlayMode.HALF_SHEET, OverlayMode.FULL_PAGE -> 1.0f
    }

    val stageProgress by animateFloatAsState(
        targetValue = targetStage,
        animationSpec = morphSpringFloat,
        label = "stage_progress"
    )

    val smoothAmbPrimary by animateColorAsState(
        targetValue = Color(state.ambientPrimaryArgb),
        animationSpec = spring(stiffness = 180f),
        label = "overlay_ambient_primary"
    )
    val smoothAmbAccent by animateColorAsState(
        targetValue = Color(state.ambientAccentArgb),
        animationSpec = spring(stiffness = 180f),
        label = "overlay_ambient_accent"
    )

    // Real-time kinetic ripple energy proportional to spring distance-to-target
    val morphEnergy = (abs(stageProgress - targetStage) * 2.6f).coerceIn(0f, 1f)

    // Low-power static idle mode on Exynos 2100 / Mali-G78: stop the continuous animation clock
    // when the Orb is at rest, waking immediately on voice, morphing, swipe, or touch ripples.
    val isOverlayActivelyAnimating = isLiveVoice ||
        state.audioLevel > 0.03f ||
        swipeAccumulator > 1f ||
        morphEnergy > 0.005f
    val shouldRunWaveClock = animateClock && isOverlayActivelyAnimating
    LaunchedEffect(shouldRunWaveClock, isOverlayActivelyAnimating) {
        if (!shouldRunWaveClock) {
            return@LaunchedEffect
        }
        var startNanos = 0L
        var prevNanos = 0L
        var lastAdvanceNanos = 0L
        val baseShaderTime = shaderTime
        while (true) {
            val delayMs = RenderPerfProfile.frameDelayMillis(isActivelyAnimating = isOverlayActivelyAnimating)
            if (delayMs > 0L) delay(delayMs)
            withFrameNanos { frameNanos ->
                if (startNanos == 0L) {
                    startNanos = frameNanos
                    prevNanos = frameNanos
                }
                if (RenderPerfProfile.shouldAdvanceFrame(lastAdvanceNanos, frameNanos, isActivelyAnimating = isOverlayActivelyAnimating)) {
                    val dt = ((frameNanos - prevNanos) / 1_000_000_000f).coerceIn(0f, 0.08f)
                    prevNanos = frameNanos
                    lastAdvanceNanos = frameNanos
                    shaderTime = baseShaderTime + (frameNanos - startNanos) / 1_000_000_000f
                    AudioSpectrumAnalyzer.smoothSpectrumStep(
                        current = smoothSpectrumBands,
                        target = latestTargetSpectrum.value,
                        dtSeconds = dt
                    )
                }
            }
        }
    }

    val userGraphicsQuality by RenderPerfProfile.userGraphicsQuality.collectAsState()
    val useLightweightShader = remember(userGraphicsQuality) {
        RenderPerfProfile.activeProfile.useLightweightShaderPath(
            RenderPerfProfile.activeProfile.resolveGraphicsQuality(userGraphicsQuality)
        )
    }
    val shaderController = remember(useLightweightShader) {
        LiquidGlassShader.Controller(useLightweight = useLightweightShader)
    }
    LaunchedEffect(context, shaderController) {
        if (LiquidGlassShader.peekSharedRefPhoto() == null) {
            val loaded = withContext(Dispatchers.IO) {
                LiquidGlassShader.getOrLoadSharedRefPhoto(context)
            }
            shaderController.bindRefPhoto(loaded)
        } else {
            shaderController.bindRefPhoto(LiquidGlassShader.peekSharedRefPhoto())
        }
    }
    val shaderBrush = remember(shaderController) {
        shaderController.runtimeShader?.let { ShaderBrush(it) }
    }
    val envTiltState = rememberEnvironmentTiltState(enabled = animateClock)
    var cardPositionInRoot by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.TopCenter
    ) {
        val availableWidth = maxWidth
        val scale = state.geometry.scale.coerceIn(0.75f, 1.35f)
        val clampedOrbDp = state.geometry.orbSizeDp.coerceIn(80f, 140f)
        val clampedCrownDp = state.geometry.orbCrownHeightDp.coerceIn(0f, 24f)

        // Pill-crowned Liquid Glass Orb (default 112dp x 118dp, tunable 80..140dp)
        // centered inside 156x156dp window buffer (22dp side, 4dp top, 34dp bottom caustic halo)
        val compactWidth = (clampedOrbDp * scale)
            .coerceIn(80f, 140f)
            .dp
            .coerceAtMost((availableWidth - 12.dp).coerceAtLeast(80.dp))
        val compactHeight = ((clampedOrbDp + clampedCrownDp) * scale)
            .coerceIn(80f, 164f)
            .dp
        val compactRadius = compactWidth * 0.5f

        val isPreviewStage = stageOriginInRoot != Offset.Zero
        val contentCutoutTopPad = if (isPreviewStage) {
            26.dp
        } else {
            (state.cutoutBottomDp.coerceIn(28f, 64f) + 8f).dp
        }

        val askBarWidth = 378.dp.coerceAtMost((availableWidth - 12.dp).coerceAtLeast(280.dp))
        val askBarHeight = contentCutoutTopPad + 64.dp
        val askBarRadius = 38.dp

        val expandedWidth = 382.dp.coerceAtMost((availableWidth - 12.dp).coerceAtLeast(280.dp))
        val hasRichWidget = state.richWidget != null
        val expandedHeight = remember(state.transcriptText, hasRichWidget, contentCutoutTopPad) {
            (computeExpandedCardHeightDp(
                transcriptText = state.transcriptText,
                hasRichWidget = hasRichWidget
            ) + (contentCutoutTopPad.value - 14f).coerceAtLeast(0f).toInt()).dp
        }
        val expandedRadius = (expandedHeight * 0.22f).coerceIn(38.dp, 46.dp)

        val targetWidth = when (state.mode) {
            OverlayMode.COMPACT_DROPLET -> compactWidth
            OverlayMode.ASK_BAR -> askBarWidth
            OverlayMode.EXPANDED_CARD, OverlayMode.HALF_SHEET, OverlayMode.FULL_PAGE -> expandedWidth
        }
        val targetHeight = when (state.mode) {
            OverlayMode.COMPACT_DROPLET -> compactHeight
            OverlayMode.ASK_BAR -> askBarHeight
            OverlayMode.EXPANDED_CARD, OverlayMode.HALF_SHEET, OverlayMode.FULL_PAGE -> expandedHeight
        }
        val targetRadius = when (state.mode) {
            OverlayMode.COMPACT_DROPLET -> compactRadius
            OverlayMode.ASK_BAR -> askBarRadius
            OverlayMode.EXPANDED_CARD, OverlayMode.HALF_SHEET, OverlayMode.FULL_PAGE -> expandedRadius
        }

        val animatedPullStretch by animateFloatAsState(
            targetValue = (swipeAccumulator.coerceIn(0f, 260f) / 260f),
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
            label = "pull_down_stretch"
        )

        val animatedWidth by animateDpAsState(
            targetValue = targetWidth,
            animationSpec = morphSpringDp,
            label = "card_width"
        )
        val animatedHeight by animateDpAsState(
            targetValue = targetHeight,
            animationSpec = morphSpringDp,
            label = "card_height"
        )
        val pullStretchExtraHeight = (animatedPullStretch * 68f).dp
        val effectiveAnimatedHeight = animatedHeight + pullStretchExtraHeight
        val animatedRadius by animateDpAsState(
            targetValue = targetRadius,
            animationSpec = morphSpringDp,
            label = "card_radius"
        )

        val isCompact = state.mode == OverlayMode.COMPACT_DROPLET
        val sideHalo = if (isCompact) 22.dp else 16.dp
        val topHalo = if (isCompact) 4.dp else 4.dp
        val bottomHalo = if (isCompact) 34.dp else 32.dp
        val offsetX = if (applyGeometryOffsets && isCompact) state.geometry.offsetX.dp else 0.dp
        val offsetY = if (applyGeometryOffsets) {
            if (isCompact) (state.geometry.orbTopOffsetDp - 4f).dp
            else state.geometry.orbTopOffsetDp.coerceAtLeast(0f).dp
        } else {
            0.dp
        }

        // Continuous crossfade weights so UI elements flow in/out gracefully with the liquid morph
        val askAlpha = (1f - abs(stageProgress - 0.5f) / 0.30f).coerceIn(0f, 1f)
        val expandedAlpha = ((stageProgress - 0.62f) / 0.32f).coerceIn(0f, 1f)

        val hostView = LocalView.current
        val pullVelocityTracker = remember { VelocityTracker() }
        val windowLocation = remember { IntArray(2) }
        var cachedHostScreenOrigin by remember { mutableStateOf(Offset.Zero) }
        val initialScreenBounds = remember(context) {
            val wm = context.getSystemService(WindowManager::class.java)
            val bounds = wm?.maximumWindowMetrics?.bounds
            val dm = context.resources.displayMetrics
            Offset(
                (bounds?.width() ?: dm.widthPixels).toFloat().coerceAtLeast(1f),
                (bounds?.height() ?: dm.heightPixels).toFloat().coerceAtLeast(1f)
            )
        }
        var cachedScreenWidthPx by remember { mutableFloatStateOf(initialScreenBounds.x) }
        var cachedScreenHeightPx by remember { mutableFloatStateOf(initialScreenBounds.y) }
        var lastMeasuredSize by remember { mutableStateOf(IntSize.Zero) }
        var lastRootOrigin by remember { mutableStateOf(Offset.Unspecified) }
        val timeProvider = remember { { shaderTime } }

        LaunchedEffect(state.mode, state.geometry.offsetX, state.geometry.offsetY, state.backdropBitmap) {
            val wm = context.getSystemService(WindowManager::class.java)
            val bounds = wm?.maximumWindowMetrics?.bounds
            val dm = context.resources.displayMetrics
            cachedScreenWidthPx = (bounds?.width() ?: dm.widthPixels).toFloat().coerceAtLeast(1f)
            cachedScreenHeightPx = (bounds?.height() ?: dm.heightPixels).toFloat().coerceAtLeast(1f)
            if (stageOriginInRoot == Offset.Zero) {
                hostView.getLocationOnScreen(windowLocation)
                cachedHostScreenOrigin = Offset(
                    windowLocation[0].toFloat(),
                    windowLocation[1].toFloat()
                )
            }
        }

        Box(
            modifier = Modifier
                .offset(x = offsetX, y = offsetY)
                .graphicsLayer {
                    scaleX = 1f + morphEnergy * 0.018f - animatedPullStretch * 0.012f
                    scaleY = 1f - morphEnergy * 0.012f + animatedPullStretch * 0.018f
                }
                .size(
                    width = animatedWidth + sideHalo * 2,
                    height = effectiveAnimatedHeight + topHalo + bottomHalo
                )
                .onGloballyPositioned { coords ->
                    val newPos = coords.positionInRoot()
                    val newSize = coords.size
                    cardPositionInRoot = newPos
                    // Immediately resync window screen origin whenever the overlay resizes or moves
                    // (fixes jagged left-edge backdrop UV misalignment during Orb -> Ask morphs).
                    if (stageOriginInRoot == Offset.Zero &&
                        (newSize != lastMeasuredSize || newPos != lastRootOrigin)
                    ) {
                        lastMeasuredSize = newSize
                        lastRootOrigin = newPos
                        hostView.getLocationOnScreen(windowLocation)
                        cachedHostScreenOrigin = Offset(
                            windowLocation[0].toFloat(),
                            windowLocation[1].toFloat()
                        )
                    }
                }
                .testTag("liquid_glass_overlay_card")
                .then(
                    if (captureLocalTaps) {
                        Modifier.pointerInput(activeRippleController) {
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                                activeRippleController.trigger(down.position.x, down.position.y)
                            }
                        }
                    } else {
                        Modifier
                    }
                )
                .pointerInput(onTapToggle, onLongPressVoice) {
                    detectTapGestures(
                        onTap = {
                            onTapToggle()
                        },
                        onLongPress = {
                            onLongPressVoice()
                        }
                    )
                }
                .pointerInput(state.mode, onSwipeDownCapture, onPullDownHalf, onPullDownExpand) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            swipeAccumulator = 0f
                            pullVelocityTracker.resetTracking()
                        },
                        onVerticalDrag = { change, dragAmount ->
                            pullVelocityTracker.addPosition(change.uptimeMillis, change.position)
                            swipeAccumulator = (swipeAccumulator + dragAmount).coerceAtLeast(0f)
                        },
                        onDragEnd = {
                            val velocityY = pullVelocityTracker.calculateVelocity().y
                            val containerHeightPx = hostView.rootView.height.toFloat().takeIf { it > 100f } ?: 2200f
                            when (
                                FullPageAssistantFormatter.resolvePullDownPhysicsTarget(
                                    currentMode = state.mode,
                                    accumulatedDyPx = swipeAccumulator,
                                    velocityYPxPerSec = velocityY,
                                    containerHeightPx = containerHeightPx
                                )
                            ) {
                                OverlayMode.HALF_SHEET -> {
                                    onSwipeDownCapture()
                                    onPullDownHalf()
                                }
                                OverlayMode.FULL_PAGE -> {
                                    onSwipeDownCapture()
                                    onPullDownExpand()
                                }
                                else -> Unit
                            }
                            swipeAccumulator = 0f
                        },
                        onDragCancel = {
                            swipeAccumulator = 0f
                            pullVelocityTracker.resetTracking()
                        }
                    )
                },
            contentAlignment = Alignment.TopCenter
        ) {
            // AGSL Spectral Dispersion & Optical Liquid Glass Layer (with fail-safe Compose Safe Glass fallback)
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (size.width <= 1f || size.height <= 1f) return@Canvas
                val sidePx = with(density) { sideHalo.toPx() }
                val topPx = with(density) { topHalo.toPx() }
                val cardW = (size.width - sidePx * 2f).coerceAtLeast(4f)
                val cardH = with(density) { effectiveAnimatedHeight.toPx() }.coerceAtLeast(4f)
                val radiusPx = with(density) { animatedRadius.toPx() }

                val backdropOrigin = when {
                    backdropOriginOverride != null -> backdropOriginOverride
                    stageOriginInRoot != Offset.Zero -> cardPositionInRoot - stageOriginInRoot
                    else -> cachedHostScreenOrigin + cardPositionInRoot
                }

                val rippleOriginOffset = if (stageOriginInRoot != Offset.Zero) {
                    cardPositionInRoot - stageOriginInRoot
                } else {
                    Offset.Zero
                }
                val rippleNowNanos = rippleTickNanos
                val (ripple0, ripple1) = activeRippleController.sampleSlots(
                    nowNanos = if (rippleNowNanos != 0L) rippleNowNanos else System.nanoTime(),
                    originOffset = rippleOriginOffset
                )

                val useAgslShader = shaderBrush != null && !state.safeGlassMode
                if (useAgslShader) {
                    val bmp = state.backdropBitmap
                    val autoScaleBackdrop = backdropScale == 1f &&
                        backdropOriginOverride == null &&
                        bmp != null &&
                        !bmp.isRecycled &&
                        bmp.width > 0 &&
                        bmp.height > 0 &&
                        cachedScreenWidthPx > 0f &&
                        cachedScreenHeightPx > 0f
                    val effectiveScaleX = if (autoScaleBackdrop) {
                        cachedScreenWidthPx / bmp.width.toFloat()
                    } else {
                        backdropScale
                    }
                    val effectiveScaleY = if (autoScaleBackdrop) {
                        cachedScreenHeightPx / bmp.height.toFloat()
                    } else {
                        backdropScale
                    }
                    val effectiveSpectrum = if (showAmbientWaves) smoothSpectrumBands else zeroSpectrumBands
                    shaderController.updateUniforms(
                        canvasSize = size,
                        cardCenter = Offset(size.width * 0.5f, topPx + cardH * 0.5f),
                        cardHalfSize = Offset(cardW * 0.5f, cardH * 0.5f),
                        cornerRadius = radiusPx,
                        stageProgress = stageProgress,
                        morphEnergy = if (showAmbientWaves) morphEnergy else 0f,
                        voiceEnergy = voiceEnergy,
                        time = timeProvider(),
                        audioLevel = smoothedAudioLevel,
                        backdrop = bmp,
                        backdropOffsetInScreen = backdropOrigin,
                        backdropScale = backdropScale,
                        backdropScaleX = effectiveScaleX,
                        backdropScaleY = effectiveScaleY,
                        ambientPrimaryR = smoothAmbPrimary.red,
                        ambientPrimaryG = smoothAmbPrimary.green,
                        ambientPrimaryB = smoothAmbPrimary.blue,
                        ambientAccentR = smoothAmbAccent.red,
                        ambientAccentG = smoothAmbAccent.green,
                        ambientAccentB = smoothAmbAccent.blue,
                        waveVisibility = waveVisibility,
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
                        ripple0 = ripple0,
                        ripple1 = ripple1,
                        spectrumBands = effectiveSpectrum,
                        stateMode = smoothStateMode,
                        causticPosition = state.geometry.causticPosition,
                        causticStrength = state.geometry.causticStrength,
                        topMaskOpacity = state.geometry.topMaskOpacity,
                        lowerScrimDarkness = state.geometry.lowerScrimDarkness,
                        density = density.density,
                        pillWidthDp = state.geometry.pillWidthDp,
                        pillHeightDp = state.geometry.pillHeightDp
                    )
                    drawRect(brush = shaderBrush)
                } else {
                    // Fail-safe Native Compose Safe Glass with exact pill-crowned glass droplet
                    // silhouette (pillWidthDp x pillHeightDp jet-black pill fused into 112dp clear
                    // lower glass sphere) + arched blue->white->amber caustic + bottom-only Fresnel rim.
                    val corner = androidx.compose.ui.geometry.CornerRadius(radiusPx, radiusPx)
                    val topLeft = Offset(sidePx, topPx)
                    val rectSize = androidx.compose.ui.geometry.Size(cardW, cardH)
                    val orbWeight = (1f - stageProgress * 2.8f).coerceIn(0f, 1f)
                    val orbWeightSq = orbWeight * orbWeight
                    val cx = size.width * 0.5f
                    val s = (cardW / 112f).coerceAtLeast(0.5f)
                    val tNow = timeProvider()
                    val voiceSwell = (voiceEnergy * 0.45f + smoothedAudioLevel * 0.55f).coerceIn(0f, 1f)
                    val pillW = state.geometry.pillWidthDp.coerceIn(64f, 112f)
                    val pillH = state.geometry.pillHeightDp.coerceIn(24f, 48f)
                    val pillHalfW = pillW * 0.5f
                    val pillR = pillH * 0.5f
                    val flatHalfW = (pillHalfW - pillR).coerceAtLeast(4f)
                    val causticGain = state.geometry.causticStrength.coerceIn(0f, 2f)

                    if (orbWeight > 0.10f) {
                        val dropletPath = Path().apply {
                            moveTo(cx - flatHalfW * s, topPx)
                            lineTo(cx + flatHalfW * s, topPx)
                            cubicTo(
                                cx + (flatHalfW + pillR * 0.55f) * s, topPx,
                                cx + pillHalfW * s, topPx + (pillR * 0.45f) * s,
                                cx + pillHalfW * s, topPx + pillR * s
                            )
                            cubicTo(
                                cx + pillHalfW * s, topPx + (pillR + 12f) * s,
                                cx + 56f * s, topPx + 38f * s,
                                cx + 56f * s, topPx + 62f * s
                            )
                            arcTo(
                                rect = androidx.compose.ui.geometry.Rect(
                                    left = cx - 56f * s,
                                    top = topPx + 6f * s,
                                    right = cx + 56f * s,
                                    bottom = topPx + 118f * s
                                ),
                                startAngleDegrees = 0f,
                                sweepAngleDegrees = 180f,
                                forceMoveTo = false
                            )
                            cubicTo(
                                cx - 56f * s, topPx + 38f * s,
                                cx - pillHalfW * s, topPx + (pillR + 12f) * s,
                                cx - pillHalfW * s, topPx + pillR * s
                            )
                            cubicTo(
                                cx - pillHalfW * s, topPx + (pillR * 0.45f) * s,
                                cx - (flatHalfW + pillR * 0.55f) * s, topPx,
                                cx - flatHalfW * s, topPx
                            )
                            close()
                        }

                        // Soft ambient glow pooling just beneath the lower semicircular glass arc
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to Color(0xFFDCEEFF).copy(alpha = (0.24f * orbWeightSq * causticGain).coerceIn(0f, 0.45f)),
                                0.50f to Color(0xFF8CD3FF).copy(alpha = (0.11f * orbWeightSq * causticGain).coerceIn(0f, 0.25f)),
                                1f to Color.Transparent,
                                center = Offset(cx, topPx + 114f * s),
                                radius = (58f * s).coerceAtLeast(12f)
                            ),
                            center = Offset(cx, topPx + 114f * s),
                            radius = (58f * s).coerceAtLeast(12f)
                        )

                        clipPath(dropletPath) {
                            val topMaskAlpha = state.geometry.topMaskOpacity.coerceIn(0.95f, 1.0f)
                            // Crystal-clear lower lens body (0.05..0.16 alpha) with soft smoked upper shoulders
                            drawPath(
                                path = dropletPath,
                                brush = Brush.verticalGradient(
                                    0.00f to Color(0xFF000000).copy(alpha = topMaskAlpha),
                                    0.28f to Color(0xFF05070B).copy(alpha = 0.72f),
                                    0.42f to Color(0xFF0C1018).copy(alpha = 0.26f),
                                    0.58f to Color(0xFF101824).copy(alpha = 0.11f),
                                    1.00f to Color(0xFF182436).copy(alpha = 0.08f),
                                    startY = topPx,
                                    endY = topPx + 118f * s
                                )
                            )

                            // Opaque jet-black inner pill mask absorbing S21 FE punch-hole camera
                            val innerPillW = (pillW - 2f).coerceAtLeast(48f) * s
                            val innerPillH = pillH * s
                            drawRoundRect(
                                color = Color.Black.copy(alpha = topMaskAlpha),
                                topLeft = Offset(cx - innerPillW * 0.5f, topPx),
                                size = androidx.compose.ui.geometry.Size(innerPillW, innerPillH),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(innerPillH * 0.5f, innerPillH * 0.5f)
                            )

                            // Arched horizon rainbow caustic band strictly below pill (cyan/blue -> white -> amber)
                            if (causticGain > 0.01f) {
                                val causticCenterY = topPx + ((pillH + 11f) + state.geometry.causticPosition.coerceIn(-0.25f, 0.25f) * 28f) * s
                                val arcHalfSpan = 34f * s
                                val bandSpecs = listOf(
                                    Triple(Color(0xFF60B2FF).copy(alpha = ((0.48f + voiceSwell * 0.18f) * orbWeightSq * causticGain).coerceIn(0f, 1f)), -4.0f * s, 5.5f * s),
                                    Triple(Color(0xFFFAFDFF).copy(alpha = ((0.86f + voiceSwell * 0.12f) * orbWeightSq * causticGain).coerceIn(0f, 1f)), 0.0f, 3.8f * s),
                                    Triple(Color(0xFFFFAF54).copy(alpha = ((0.56f + voiceSwell * 0.18f) * orbWeightSq * causticGain).coerceIn(0f, 1f)), 4.0f * s, 5.5f * s)
                                )
                                val steps = 20
                                bandSpecs.forEach { (bandColor, dyOffset, strokeW) ->
                                    val arcPath = Path()
                                    for (i in 0..steps) {
                                        val u = i.toFloat() / steps.toFloat()
                                        val xDp = (u * 2f - 1f) * 34f
                                        val x = cx + xDp * s
                                        val voiceRipple = if (voiceSwell > 0.01f) {
                                            kotlin.math.sin((xDp * 0.16f - tNow * 2.2f).toDouble()).toFloat() * 1.8f * voiceSwell * s
                                        } else {
                                            0f
                                        }
                                        val y = causticCenterY + dyOffset + (xDp * xDp) * 0.0055f * s + voiceRipple
                                        if (i == 0) arcPath.moveTo(x, y) else arcPath.lineTo(x, y)
                                    }
                                    drawPath(
                                        path = arcPath,
                                        brush = Brush.horizontalGradient(
                                            0.0f to Color.Transparent,
                                            0.24f to bandColor,
                                            0.50f to bandColor,
                                            0.76f to bandColor,
                                            1.0f to Color.Transparent,
                                            startX = cx - arcHalfSpan,
                                            endX = cx + arcHalfSpan
                                        ),
                                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                                    )
                                }
                            }

                            // Faint compressed internal bottom-lip bevel reflection
                            drawArc(
                                brush = Brush.horizontalGradient(
                                    0.0f to Color.Transparent,
                                    0.25f to Color.White.copy(alpha = 0.22f * orbWeightSq),
                                    0.50f to Color(0xFFDCEFFF).copy(alpha = 0.34f * orbWeightSq),
                                    0.75f to Color.White.copy(alpha = 0.22f * orbWeightSq),
                                    1.0f to Color.Transparent,
                                    startX = cx - 44f * s,
                                    endX = cx + 44f * s
                                ),
                                startAngle = 22f,
                                sweepAngle = 136f,
                                useCenter = false,
                                topLeft = Offset(cx - 50f * s, topPx + 12f * s),
                                size = androidx.compose.ui.geometry.Size(100f * s, 100f * s),
                                style = Stroke(width = 2.0f * s, cap = StrokeCap.Round)
                            )
                        }

                        // Directional Fresnel hairline rim (~1.2dp) strictly on lower cheeks & bottom arc,
                        // fading cleanly to 0.0 along the top black pill crown (p.y < 24dp).
                        drawPath(
                            path = dropletPath,
                            brush = Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.20f to Color.Transparent,
                                0.42f to Color.White.copy(alpha = 0.34f),
                                0.75f to Color(0xFFEAF3FF).copy(alpha = 0.72f),
                                1.00f to Color.White.copy(alpha = 0.88f),
                                startY = topPx,
                                endY = topPx + 118f * s
                            ),
                            style = Stroke(width = 1.25f * density.density)
                        )
                    } else {
                        // Expanded Ask / Card / Half Safe Glass container
                        val clipRoundPath = Path().apply {
                            addRoundRect(
                                androidx.compose.ui.geometry.RoundRect(
                                    left = sidePx,
                                    top = topPx,
                                    right = sidePx + cardW,
                                    bottom = topPx + cardH,
                                    cornerRadius = corner
                                )
                            )
                        }
                        clipPath(clipRoundPath) {
                            val topObsidianAlpha = state.geometry.topMaskOpacity.coerceIn(0.84f, 0.96f)
                            val lowerGlassAlpha = state.geometry.lowerScrimDarkness.coerceIn(0.32f, 0.78f)
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    0.00f to Color(0xFF04060B).copy(alpha = topObsidianAlpha),
                                    0.58f to Color(0xFF090D16).copy(alpha = (topObsidianAlpha * 0.90f).coerceIn(0.72f, 0.94f)),
                                    1.00f to Color(0xFF141B29).copy(alpha = lowerGlassAlpha + 0.16f),
                                    startY = topPx,
                                    endY = topPx + cardH
                                ),
                                topLeft = topLeft,
                                size = rectSize,
                                cornerRadius = corner
                            )
                        }
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                0.00f to Color.White.copy(alpha = 0.16f),
                                0.50f to Color.White.copy(alpha = 0.24f),
                                1.00f to Color(0xFFE8F2FF).copy(alpha = 0.62f),
                                startY = topPx,
                                endY = topPx + cardH
                            ),
                            topLeft = topLeft,
                            size = rectSize,
                            cornerRadius = corner,
                            style = Stroke(width = 1.25f * density.density)
                        )
                    }
                }
            }

            // Inner Foreground Content smoothly melting inside the SDF liquid boundary
            Box(
                modifier = Modifier
                    .padding(top = topHalo)
                    .size(width = animatedWidth, height = effectiveAnimatedHeight)
                    .clip(RoundedCornerShape(animatedRadius))
            ) {
                // Stage 1: Compact Droplet Live Activity Timer readout when a timer is active or just finished
                val compactTimerAlpha = (1f - stageProgress * 3.4f).coerceIn(0f, 1f)
                val activeTimer = state.richWidget?.takeIf {
                    it.type == GeminiWidgetType.TIMER && (it.isActive || it.badge == "Done")
                }
                if (compactTimerAlpha > 0.01f && activeTimer != null) {
                    CompactDropletTimerBadge(
                        widget = activeTimer,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = compactTimerAlpha
                                val s = 0.88f + compactTimerAlpha * 0.12f
                                scaleX = s
                                scaleY = s
                            }
                    )
                }

                // Clear active microphone dot strictly while voiceState == LISTENING
                if (state.voiceState == VoiceSessionState.LISTENING && !state.isMicMuted) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(
                                top = if (isCompact) 9.dp else 10.dp,
                                end = if (isCompact) 9.dp else 14.dp
                            )
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF34D399))
                            .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                            .testTag("overlay_mic_listening_dot")
                    )
                }

                // Stage 2: "Search or Ask" Liquid Glass Capsule with integrated AI Orb (zero waveform lines)
                if (askAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = askAlpha
                                val s = 0.90f + askAlpha * 0.10f
                                scaleX = s
                                scaleY = s
                                translationY = (1f - askAlpha) * -10f
                            }
                    ) {
                        SearchOrAskBarContent(
                            query = state.searchQuery,
                            voiceState = state.voiceState,
                            engineMode = state.engineMode,
                            audioLevel = smoothedAudioLevel,
                            audioSpectrum = state.audioSpectrum,
                            isTypingSuppressed = suppressForTyping,
                            animateClock = animateClock,
                            ambientPrimary = smoothAmbPrimary,
                            ambientAccent = smoothAmbAccent,
                            cutoutTopPadding = contentCutoutTopPad,
                            onQueryChange = { q ->
                                if (q.isNotBlank()) lastInputWasTyped = true
                                onSearchQueryChange(q)
                            },
                            onSubmitQuery = { submitted ->
                                localInputFocused = false
                                lastInputWasTyped = true
                                onSubmitQuery(submitted)
                            },
                            onFocusChanged = { focused ->
                                localInputFocused = focused
                                if (focused) lastInputWasTyped = true
                                onInputFocusChanged(focused)
                            },
                            onMicClick = {
                                localInputFocused = false
                                lastInputWasTyped = false
                                onLongPressVoice()
                            }
                        )
                    }
                }

                // Stage 3: Expanded Multi-Layer Liquid Glass Card + Floating Secondary Glass Dock
                if (expandedAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = expandedAlpha
                                val s = 0.92f + expandedAlpha * 0.08f
                                scaleX = s
                                scaleY = s
                                translationY = (1f - expandedAlpha) * 18f
                            }
                    ) {
                        ExpandedGlassCardContent(
                            state = state,
                            audioLevel = smoothedAudioLevel,
                            animateClock = animateClock,
                            ambientPrimary = smoothAmbPrimary,
                            ambientAccent = smoothAmbAccent,
                            cutoutTopPadding = contentCutoutTopPad,
                            onToggleVoice = {
                                localInputFocused = false
                                lastInputWasTyped = false
                                onLongPressVoice()
                            },
                            onRefreshCapture = onSwipeDownCapture,
                            onExpandFullPage = onPullDownExpand,
                            onCollapse = onTapToggle,
                            onWidgetAction = onWidgetAction
                        )
                    }
                }
            }
        }
    }
}

internal fun shouldShowAmbientGlassWaves(
    isInputFocused: Boolean,
    searchQuery: String,
    voiceState: VoiceSessionState,
    lastInputWasTyped: Boolean = false
): Boolean {
    val isTypingNow = isInputFocused ||
        (searchQuery.isNotBlank() && voiceState != VoiceSessionState.SPEAKING)
    val isPendingTypedReply = lastInputWasTyped &&
        (voiceState == VoiceSessionState.THINKING || voiceState == VoiceSessionState.CONNECTING)
    return !(isTypingNow || isPendingTypedReply)
}

internal fun VoiceSessionState.toOrbStateMode(): Float = when (this) {
    VoiceSessionState.IDLE, VoiceSessionState.ERROR -> 0f
    VoiceSessionState.LISTENING -> 1f
    VoiceSessionState.CONNECTING, VoiceSessionState.THINKING -> 2f
    VoiceSessionState.SPEAKING -> 3f
}

internal fun shouldShowReactiveWaves(
    voiceState: VoiceSessionState,
    isInputFocused: Boolean,
    searchQuery: String,
    audioLevel: Float,
    lastInputWasTyped: Boolean = false
): Boolean {
    if (!shouldShowAmbientGlassWaves(isInputFocused, searchQuery, voiceState, lastInputWasTyped)) {
        return false
    }
    val isTalking = voiceState == VoiceSessionState.LISTENING ||
        voiceState == VoiceSessionState.SPEAKING
    return isTalking || audioLevel > 0.08f
}

@Composable
private fun SearchOrAskBarContent(
    query: String,
    voiceState: VoiceSessionState,
    engineMode: AiEngineMode,
    audioLevel: Float,
    audioSpectrum: List<Float>,
    isTypingSuppressed: Boolean,
    animateClock: Boolean,
    ambientPrimary: Color,
    ambientAccent: Color,
    cutoutTopPadding: androidx.compose.ui.unit.Dp = 28.dp,
    onQueryChange: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onMicClick: () -> Unit
) {
    val isLive = voiceState == VoiceSessionState.LISTENING ||
        voiceState == VoiceSessionState.SPEAKING ||
        voiceState == VoiceSessionState.CONNECTING ||
        voiceState == VoiceSessionState.THINKING
    val readableShadow = remember {
        Shadow(
            color = Color(0x66000000),
            offset = Offset(0f, 1.5f),
            blurRadius = 5f
        )
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = if (isLive && !isTypingSuppressed) 14.dp else 22.dp,
                end = 12.dp,
                top = cutoutTopPadding,
                bottom = 8.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Reactive AI orb well appears cleanly during live voice activity while idle Ask stays sleek
        AnimatedVisibility(
            visible = isLive && !isTypingSuppressed,
            enter = fadeIn(spring(stiffness = 380f)) + scaleIn(initialScale = 0.8f),
            exit = fadeOut(spring(stiffness = 440f)) + scaleOut(targetScale = 0.8f)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .liquidGlassSurface(
                        cornerRadius = 19.dp,
                        tint = PrismCyan,
                        elevated = true,
                        strokeWidth = 0.75.dp,
                        meniscusStrength = 0.78f,
                        rimStrength = 0.58f
                    ),
                contentAlignment = Alignment.Center
            ) {
                LiquidMetalOrbIcon(
                    size = 24.dp,
                    audioLevel = if (isTypingSuppressed) 0f else audioLevel,
                    spectrumBands = if (isTypingSuppressed) emptyList() else audioSpectrum,
                    isActive = isLive && !isTypingSuppressed,
                    showSpectrum = !isTypingSuppressed &&
                        (voiceState == VoiceSessionState.LISTENING || voiceState == VoiceSessionState.SPEAKING),
                    stateMode = if (isTypingSuppressed) 0f else voiceState.toOrbStateMode(),
                    animateClock = animateClock,
                    ambientPrimary = ambientPrimary,
                    ambientAccent = ambientAccent,
                    testTagName = "ask_bar_status_orb"
                )
            }
        }

        // Crisp high-contrast text input ("Search or Ask" muted #B8BCC4 idle, bright white when typing)
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                cursorBrush = SolidColor(PrismCyan),
                textStyle = TextStyle(
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    letterSpacing = (-0.2).sp,
                    shadow = readableShadow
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
                    .testTag("ask_bar_text_input")
                    .onFocusChanged { focusState ->
                        onFocusChanged(focusState.isFocused)
                    },
                decorationBox = { innerTextField ->
                    if (query.isEmpty()) {
                        Text(
                            text = when {
                                voiceState == VoiceSessionState.THINKING -> "Thinking…"
                                voiceState == VoiceSessionState.SPEAKING -> "Speaking…"
                                isLive -> "Listening…"
                                else -> stringResource(R.string.overlay_ask_placeholder)
                            },
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = (-0.2).sp,
                            style = TextStyle(shadow = readableShadow),
                            color = when {
                                isLive -> Color(0xFFD6F7FF)
                                isTypingSuppressed -> Color.White.copy(alpha = 0.90f)
                                else -> Color(0xFFB8BCC4)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    innerTextField()
                }
            )
        }

        // Layer 4/5: Floating circular secondary glass Send & Mic controls (48dp accessible hit targets)
        if (query.isNotBlank()) {
            IconButton(
                onClick = { onSubmitQuery(query.trim()) },
                modifier = Modifier.testTag("ask_bar_send_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .liquidGlassSurface(
                            cornerRadius = 18.dp,
                            tint = PrismCyan,
                            elevated = true,
                            strokeWidth = 0.8.dp,
                            meniscusStrength = 1.0f,
                            rimStrength = 0.72f
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.threads_send_reply),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        IconButton(
            onClick = onMicClick,
            modifier = Modifier.testTag("ask_bar_mic_button")
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .liquidGlassSurface(
                        cornerRadius = 18.dp,
                        tint = if (isLive) PrismCyan else Color.Transparent,
                        elevated = isLive,
                        strokeWidth = 0.75.dp,
                        meniscusStrength = if (isLive) 0.95f else 0.65f,
                        rimStrength = if (isLive) 0.72f else 0.48f
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = stringResource(R.string.cd_mic_action),
                    tint = if (isLive) Color.White else Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

internal sealed interface GlassTextBlock {
    data class Heading(val level: Int, val text: String) : GlassTextBlock
    data class Paragraph(val text: String) : GlassTextBlock
    data class Bullet(val text: String) : GlassTextBlock
    data class Numbered(val number: String, val leadIn: String?, val body: String) : GlassTextBlock
}

private val HEADING_BLOCK_REGEX = Regex("""^(#{1,4})\s+(.+)$""")
private val NUMBERED_BLOCK_REGEX = Regex("""^(\d+)[.)]\s+(.+)$""")
private val BULLET_BLOCK_REGEX = Regex("""^[•\-*]\s+(.+)$""")

internal fun parseGlassResponseBlocks(text: String): List<GlassTextBlock> {
    val lines = MarkdownParser.stripOuterMarkdownFences(text).replace("\r\n", "\n").lines()
    val result = mutableListOf<GlassTextBlock>()

    for (raw in lines) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "---" || trimmed == "***") continue
        val headingMatch = HEADING_BLOCK_REGEX.matchEntire(trimmed)
        if (headingMatch != null) {
            result.add(
                GlassTextBlock.Heading(
                    level = headingMatch.groupValues[1].length.coerceIn(1, 4),
                    text = headingMatch.groupValues[2].trim()
                )
            )
            continue
        }
        val numMatch = NUMBERED_BLOCK_REGEX.matchEntire(trimmed)
        if (numMatch != null) {
            val num = numMatch.groupValues[1]
            val content = numMatch.groupValues[2].trim()
            val colonIdx = content.indexOf(':')
            if (colonIdx in 2..36) {
                val lead = content.substring(0, colonIdx + 1)
                val rest = content.substring(colonIdx + 1).trimStart()
                result.add(GlassTextBlock.Numbered(number = num, leadIn = lead, body = rest))
            } else {
                result.add(GlassTextBlock.Numbered(number = num, leadIn = null, body = content))
            }
            continue
        }
        val bulletMatch = BULLET_BLOCK_REGEX.matchEntire(trimmed)
        if (bulletMatch != null) {
            result.add(GlassTextBlock.Bullet(bulletMatch.groupValues[1].trim()))
            continue
        }
        result.add(GlassTextBlock.Paragraph(trimmed))
    }
    return result
}

internal fun computeExpandedCardHeightDp(transcriptText: String, hasRichWidget: Boolean): Int {
    val clean = MarkdownParser.stripOuterMarkdownFences(transcriptText)
    if (clean.isEmpty()) return if (hasRichWidget) 248 else 188
    val blocks = parseGlassResponseBlocks(clean)
    var estimatedLines = 0
    for (block in blocks) {
        val charLen = when (block) {
            is GlassTextBlock.Heading -> block.text.length + 6
            is GlassTextBlock.Paragraph -> block.text.length
            is GlassTextBlock.Bullet -> block.text.length + 4
            is GlassTextBlock.Numbered -> (block.leadIn?.length ?: 0) + block.body.length + 5
        }
        estimatedLines += ((charLen + 33) / 34).coerceAtLeast(1)
    }
    val paragraphGaps = (blocks.size - 1).coerceAtLeast(0)
    return if (hasRichWidget) {
        (164 + estimatedLines * 20 + paragraphGaps * 4).coerceIn(258, 326)
    } else {
        when {
            estimatedLines <= 3 && blocks.size <= 1 -> 188
            else -> (102 + estimatedLines * 20 + paragraphGaps * 7).coerceIn(206, 364)
        }
    }
}

@Composable
private fun FormattedGlassResponseText(
    text: String,
    isPlaceholder: Boolean,
    onWidgetAction: (GeminiWidgetAction) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val blocks = remember(text) { parseGlassResponseBlocks(text) }
    val primaryColor = Color.White.copy(alpha = if (isPlaceholder) 0.86f else 0.99f)
    val secondaryColor = Color.White.copy(alpha = if (isPlaceholder) 0.74f else 0.90f)
    val indexColor = Color.White.copy(alpha = 0.72f)
    val textShadow = remember {
        Shadow(
            color = Color(0x5E000000),
            offset = Offset(0f, 1.5f),
            blurRadius = 6f
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is GlassTextBlock.Heading -> {
                    val headingStyled = remember(block.text) {
                        FullPageAssistantFormatter.buildRichAnnotatedString(
                            input = block.text,
                            baseColor = Color.White,
                            boldColor = Color.White,
                            codeColor = PrismCyan,
                            codeBackground = Color.White.copy(alpha = 0.14f),
                            baseWeight = FontWeight.Bold,
                            shadow = textShadow
                        )
                    }
                    Text(
                        text = headingStyled,
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = if (block.level <= 2) 17.5.sp else 16.sp,
                        lineHeight = 22.sp
                    )
                }
                is GlassTextBlock.Paragraph -> {
                    val styledParagraph = remember(block.text, isPlaceholder) {
                        FullPageAssistantFormatter.buildRichAnnotatedString(
                            input = block.text,
                            baseColor = primaryColor,
                            boldColor = Color.White,
                            codeColor = PrismCyan,
                            codeBackground = Color.White.copy(alpha = 0.14f),
                            baseWeight = if (isPlaceholder) FontWeight.Medium else FontWeight.Normal,
                            shadow = textShadow
                        )
                    }
                    Text(
                        text = styledParagraph,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 15.5.sp,
                        lineHeight = 21.5.sp
                    )
                }
                is GlassTextBlock.Bullet -> {
                    Row(
                        modifier = Modifier.padding(start = 2.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Text(
                            text = "•",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 15.5.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(shadow = textShadow),
                            color = secondaryColor
                        )
                        val styledBullet = remember(block.text) {
                            FullPageAssistantFormatter.buildRichAnnotatedString(
                                input = block.text,
                                baseColor = primaryColor,
                                boldColor = Color.White,
                                codeColor = PrismCyan,
                                codeBackground = Color.White.copy(alpha = 0.14f),
                                baseWeight = FontWeight.Medium,
                                shadow = textShadow
                            )
                        }
                        Text(
                            text = styledBullet,
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 15.5.sp,
                            lineHeight = 21.sp
                        )
                    }
                }
                is GlassTextBlock.Numbered -> {
                    val placeName = block.leadIn?.trimEnd(':')?.trim()
                    val rowModifier = if (!placeName.isNullOrBlank()) {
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
                            text = block.number,
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Medium,
                            style = TextStyle(shadow = textShadow),
                            color = indexColor,
                            modifier = Modifier.width(14.dp)
                        )
                        val annotated: AnnotatedString = remember(block) {
                            buildAnnotatedString {
                                if (!block.leadIn.isNullOrBlank()) {
                                    withStyle(
                                        SpanStyle(
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            shadow = textShadow
                                        )
                                    ) {
                                        append(block.leadIn)
                                        if (block.body.isNotEmpty()) append(" ")
                                    }
                                }
                                withStyle(
                                    SpanStyle(
                                        fontWeight = FontWeight.Normal,
                                        color = secondaryColor,
                                        shadow = textShadow
                                    )
                                ) {
                                    append(block.body)
                                }
                            }
                        }
                        Text(
                            text = annotated,
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 15.sp,
                            lineHeight = 20.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedGlassCardContent(
    state: OverlayUiState,
    audioLevel: Float,
    animateClock: Boolean,
    ambientPrimary: Color,
    ambientAccent: Color,
    cutoutTopPadding: androidx.compose.ui.unit.Dp = 28.dp,
    onToggleVoice: () -> Unit,
    onRefreshCapture: () -> Unit,
    onExpandFullPage: () -> Unit,
    onCollapse: () -> Unit,
    onWidgetAction: (GeminiWidgetAction) -> Unit = {}
) {
    val isLive = state.voiceState == VoiceSessionState.LISTENING ||
        state.voiceState == VoiceSessionState.SPEAKING ||
        state.voiceState == VoiceSessionState.CONNECTING ||
        state.voiceState == VoiceSessionState.THINKING

    val hasWidget = state.richWidget != null
    val statusBadgeText = when (state.voiceState) {
        VoiceSessionState.LISTENING -> "Listening"
        VoiceSessionState.CONNECTING, VoiceSessionState.THINKING -> "Thinking"
        VoiceSessionState.SPEAKING -> "Speaking"
        else -> null
    }
    val statusTint = when (state.voiceState) {
        VoiceSessionState.LISTENING -> PrismCyan
        VoiceSessionState.CONNECTING, VoiceSessionState.THINKING -> PrismViolet
        VoiceSessionState.SPEAKING -> PrismAmber
        else -> Color.Transparent
    }
    val readableShadow = remember {
        Shadow(
            color = Color(0x5E000000),
            offset = Offset(0f, 1.2f),
            blurRadius = 4f
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 22.dp,
                end = 22.dp,
                top = cutoutTopPadding,
                bottom = 14.dp
            ),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Layer 4 + 5: Single Unified Status Pill + Scrollable Markdown Viewport with Top/Bottom Fade
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (statusBadgeText != null) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .liquidGlassSurface(
                            cornerRadius = 15.dp,
                            tint = statusTint.copy(alpha = 0.42f),
                            elevated = true,
                            strokeWidth = 0.7.dp,
                            meniscusStrength = 0.65f,
                            rimStrength = 0.48f
                        )
                        .padding(start = 8.dp, end = 12.dp, top = 5.dp, bottom = 5.dp)
                        .testTag("expanded_card_status_pill"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    LiquidMetalOrbIcon(
                        size = 16.dp,
                        audioLevel = audioLevel,
                        spectrumBands = state.audioSpectrum,
                        isActive = isLive,
                        showSpectrum = state.voiceState == VoiceSessionState.LISTENING ||
                            state.voiceState == VoiceSessionState.SPEAKING,
                        stateMode = state.voiceState.toOrbStateMode(),
                        animateClock = animateClock,
                        ambientPrimary = ambientPrimary,
                        ambientAccent = ambientAccent,
                        testTagName = "expanded_card_status_orb"
                    )
                    Text(
                        text = statusBadgeText,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp,
                        style = TextStyle(shadow = readableShadow),
                        color = Color.White.copy(alpha = 0.96f)
                    )
                }
            }

            val scrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        val fadeHeightPx = 18.dp.toPx().coerceAtMost(size.height * 0.22f)
                        if (scrollState.value > 0 && fadeHeightPx > 1f) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black),
                                    startY = 0f,
                                    endY = fadeHeightPx
                                ),
                                topLeft = Offset.Zero,
                                size = Size(size.width, fadeHeightPx),
                                blendMode = BlendMode.DstIn
                            )
                        }
                        if (scrollState.value < scrollState.maxValue && fadeHeightPx > 1f) {
                            val startY = (size.height - fadeHeightPx).coerceAtLeast(0f)
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Black, Color.Transparent),
                                    startY = startY,
                                    endY = size.height
                                ),
                                topLeft = Offset(0f, startY),
                                size = Size(size.width, fadeHeightPx),
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }
                    .verticalScroll(scrollState)
                    .padding(bottom = 8.dp),
                contentAlignment = Alignment.TopStart
            ) {
                val isWaitingForReply = state.transcriptText.isBlank() &&
                    (state.voiceState == VoiceSessionState.THINKING || state.voiceState == VoiceSessionState.CONNECTING)
                val isPlaceholder = state.transcriptText.isBlank()
                val displayText = when {
                    state.transcriptText.isNotBlank() -> state.transcriptText
                    isWaitingForReply -> "Just a moment…"
                    state.voiceState == VoiceSessionState.LISTENING -> "I'm listening…"
                    state.voiceState == VoiceSessionState.SPEAKING -> "Speaking…"
                    else -> stringResource(R.string.overlay_ready_prompt)
                }
                MarkdownGlassText(
                    text = displayText,
                    isPlaceholder = isPlaceholder,
                    onWidgetAction = onWidgetAction
                )
            }
        }

        // Layer 4: Animated Nested Frosted Sub-Card Pill supporting ALL Gemini Widget types
        AnimatedVisibility(
            visible = state.richWidget != null,
            enter = fadeIn(spring(stiffness = 380f)) +
                slideInVertically(spring(dampingRatio = 0.72f, stiffness = 360f)) { it / 3 } +
                scaleIn(spring(dampingRatio = 0.74f, stiffness = 360f), initialScale = 0.94f),
            exit = fadeOut(spring(stiffness = 440f)) +
                slideOutVertically { it / 4 } +
                scaleOut(targetScale = 0.94f)
        ) {
            state.richWidget?.let { activeWidget ->
                Column {
                    Spacer(modifier = Modifier.height(8.dp))
                    AnimatedContent(
                        targetState = activeWidget,
                        contentKey = { "${it.type}_${it.leftCode}_${it.title}" },
                        transitionSpec = {
                            (fadeIn(spring(stiffness = 380f)) +
                                scaleIn(spring(dampingRatio = 0.75f, stiffness = 380f), initialScale = 0.96f))
                                .togetherWith(fadeOut(spring(stiffness = 460f)))
                        },
                        label = "gemini_widget_swap"
                    ) { widget ->
                        NestedFrostedWidgetPill(
                            widget = widget,
                            ambientPrimary = ambientPrimary,
                            ambientAccent = ambientAccent,
                            onAction = onWidgetAction
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Layer 4 + 5: Floating Secondary Liquid Glass Control Dock + Subtle Grabber Pill (48dp accessible hit targets)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(28.dp))
                    .liquidGlassSurface(
                        cornerRadius = 28.dp,
                        tint = if (isLive) statusTint.copy(alpha = 0.32f) else Color.Transparent,
                        elevated = true,
                        strokeWidth = 0.75.dp,
                        meniscusStrength = 0.72f,
                        rimStrength = 0.54f
                    )
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onRefreshCapture,
                    modifier = Modifier.testTag("overlay_refresh_capture_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_capture_action),
                        tint = Color.White.copy(alpha = if (isLive) 0.90f else 0.76f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onToggleVoice,
                    modifier = Modifier.testTag("overlay_mic_toggle_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .then(
                                if (isLive) {
                                    Modifier.liquidGlassSurface(
                                        cornerRadius = 17.dp,
                                        tint = PrismCyan,
                                        elevated = true,
                                        strokeWidth = 0.75.dp,
                                        meniscusStrength = 0.95f,
                                        rimStrength = 0.68f
                                    )
                                } else {
                                    Modifier.background(Color.White.copy(alpha = 0.08f))
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isLive) Icons.Outlined.Mic else Icons.Rounded.MicOff,
                            contentDescription = stringResource(R.string.cd_mic_action),
                            tint = if (isLive) Color.White else Color.White.copy(alpha = 0.80f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onExpandFullPage,
                    modifier = Modifier.testTag("overlay_expand_full_page_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = stringResource(R.string.cd_expand_full_page),
                        tint = Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.size(16.dp)
                    )
                }

                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.testTag("overlay_collapse_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Collapse overlay",
                        tint = Color.White.copy(alpha = 0.80f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Minimal translucent glass drag grabber pill
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(3.5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.36f))
            )
        }
    }
}

/**
 * Secondary Floating Liquid Glass Sub-Card Pill (`74dp` height, `30dp` radius) inside the Expanded Glass Card,
 * featuring multi-layer translucent crystal glass, subtle directional speculars, and Gemini widget renderers.
 */
@Composable
fun NestedFrostedWidgetPill(
    widget: RichWidgetData,
    modifier: Modifier = Modifier,
    ambientPrimary: Color = Color(0xFFD8AF82),
    ambientAccent: Color = PrismCyan,
    onAction: (GeminiWidgetAction) -> Unit = {}
) {
    var isPressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f),
        label = "nested_widget_press_scale"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(74.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    waitForUpOrCancellation()
                    isPressed = false
                }
            }
            .testTag("nested_frosted_widget_pill")
            .clip(RoundedCornerShape(30.dp))
            .liquidGlassSurface(
                cornerRadius = 30.dp,
                tint = ambientAccent.copy(alpha = 0.28f),
                elevated = true,
                strokeWidth = 0.8.dp,
                meniscusStrength = 0.82f,
                rimStrength = 0.56f
            )
    ) {
        GeminiRichWidgetBody(
            widget = widget,
            ambientPrimary = ambientPrimary,
            ambientAccent = ambientAccent,
            onAction = onAction
        )
    }
}

@Composable
private fun CompactDropletTimerBadge(
    widget: RichWidgetData,
    modifier: Modifier = Modifier
) {
    val isDone = widget.durationSeconds <= 0 || widget.badge.equals("Done", ignoreCase = true)
    val isUrgent = widget.isActive && widget.durationSeconds in 1..15
    val accent = when {
        isDone -> EmeraldLive
        isUrgent -> CrimsonAlert
        else -> PrismCyan
    }
    val progress = (widget.progress ?: if (isDone) 1f else 0.75f).coerceIn(0f, 1f)
    val animProg by animateFloatAsState(
        targetValue = progress,
        animationSpec = spring(stiffness = 280f),
        label = "compact_timer_prog"
    )
    val timeText = widget.primaryValue.ifBlank { widget.leftScore }.ifBlank { "00:00" }

    Box(
        modifier = modifier
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag("compact_droplet_timer_badge"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xFF090B10).copy(alpha = 0.52f))
                .border(0.75.dp, accent.copy(alpha = 0.45f), CircleShape)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Canvas(modifier = Modifier.size(12.dp)) {
                val stroke = 1.8.dp.toPx()
                drawCircle(
                    color = Color.White.copy(alpha = 0.16f),
                    style = Stroke(width = stroke)
                )
                drawArc(
                    color = accent,
                    startAngle = -90f,
                    sweepAngle = if (isDone) 360f else 360f * animProg,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Text(
                text = if (isDone) "Done" else timeText,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontFeatureSettings = "tnum",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDone) EmeraldLive else Color.White
                ),
                maxLines = 1
            )
        }
    }
}

