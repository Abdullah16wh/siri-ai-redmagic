package com.liquidglass.gemini.ui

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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val MORPH_DAMPING_RATIO = 0.80f
private const val MORPH_STIFFNESS = 320f

/**
 * 3-Stage Viscous Morphing Liquid Glass Gemini Overlay UI.
 *
 * Uses continuous spring-physics morph progress (`stageProgress`) paired with kinetic morph energy
 * (`morphEnergy`) and living Siri/Gemini aurora harmonics fed directly into [LiquidGlassShader]:
 *  1. **Compact Wide Droplet (`152dp × 114dp`, `57dp` radius)**
 *  2. **"Search or Ask" Pill (`378dp × 114dp`, `56dp` radius)**
 *  3. **Expanded Gemini Glass Card (`382dp × 258dp`, `38dp` radius)**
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
    val isOverlayActivelyAnimating = isLiveVoice ||
        state.isGeminiIntelligenceActive ||
        state.mode != OverlayMode.COMPACT_DROPLET ||
        state.audioLevel > 0.03f ||
        swipeAccumulator > 1f
    LaunchedEffect(animateClock, isOverlayActivelyAnimating) {
        if (!animateClock || !RenderPerfProfile.shouldRunContinuousClock(isOverlayActivelyAnimating)) {
            return@LaunchedEffect
        }
        var startNanos = 0L
        var prevNanos = 0L
        var lastAdvanceNanos = 0L
        val baseShaderTime = shaderTime
        while (true) {
            val delayMs = RenderPerfProfile.frameDelayMillis(isOverlayActivelyAnimating)
            if (delayMs > 0L) delay(delayMs)
            withFrameNanos { frameNanos ->
                if (startNanos == 0L) {
                    startNanos = frameNanos
                    prevNanos = frameNanos
                }
                if (RenderPerfProfile.shouldAdvanceFrame(lastAdvanceNanos, frameNanos, isOverlayActivelyAnimating)) {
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
    val showReactiveWaves = shouldShowReactiveWaves(
        voiceState = state.voiceState,
        isInputFocused = effectiveInputFocused,
        searchQuery = state.searchQuery,
        audioLevel = state.audioLevel,
        lastInputWasTyped = lastInputWasTyped
    )
    val waveVisibility by animateFloatAsState(
        targetValue = if (showAmbientWaves) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
        label = "wave_visibility"
    )
    val reactiveWaveAlpha by animateFloatAsState(
        targetValue = if (showReactiveWaves) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f),
        label = "reactive_wave_alpha"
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

        val compactWidth = (156.dp * scale).coerceAtMost(availableWidth - 16.dp)
        val compactHeight = 118.dp * scale
        val compactRadius = 59.dp * scale

        val askBarWidth = 378.dp.coerceAtMost((availableWidth - 12.dp).coerceAtLeast(280.dp))
        val askBarHeight = 108.dp
        val askBarRadius = 46.dp

        val expandedWidth = 382.dp.coerceAtMost((availableWidth - 12.dp).coerceAtLeast(280.dp))
        val hasRichWidget = state.richWidget != null
        val expandedHeight = remember(state.transcriptText, hasRichWidget) {
            computeExpandedCardHeightDp(
                transcriptText = state.transcriptText,
                hasRichWidget = hasRichWidget
            ).dp
        }
        val expandedRadius = (expandedHeight * 0.24f).coerceIn(38.dp, 46.dp)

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

        val sideHalo = 20.dp
        val topHalo = 6.dp
        val bottomHalo = 34.dp
        val isCompact = state.mode == OverlayMode.COMPACT_DROPLET
        val offsetX = if (applyGeometryOffsets && isCompact) state.geometry.offsetX.dp else 0.dp
        val offsetY = if (applyGeometryOffsets) state.geometry.offsetY.dp else 0.dp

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
        var lastOriginQueryMs by remember { mutableLongStateOf(0L) }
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
                lastOriginQueryMs = System.currentTimeMillis()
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
                    cardPositionInRoot = coords.positionInRoot()
                    if (stageOriginInRoot == Offset.Zero) {
                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastOriginQueryMs >= 250L) {
                            hostView.getLocationOnScreen(windowLocation)
                            cachedHostScreenOrigin = Offset(
                                windowLocation[0].toFloat(),
                                windowLocation[1].toFloat()
                            )
                            lastOriginQueryMs = nowMs
                        }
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
            // AGSL Spectral Dispersion & Optical Liquid Glass Layer
            Canvas(modifier = Modifier.fillMaxSize()) {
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

                if (shaderBrush != null) {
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
                    // Keep one cohesive wave: dim shader horizon ribbon when foreground SiriWaveRibbon is active
                    val effectiveShaderWaveVis = if (state.mode == OverlayMode.COMPACT_DROPLET) {
                        waveVisibility
                    } else {
                        (waveVisibility * (1f - reactiveWaveAlpha * 0.88f)).coerceIn(0f, 1f)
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
                        waveVisibility = effectiveShaderWaveVis,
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
                        spectrumBands = effectiveSpectrum
                    )
                    drawRect(brush = shaderBrush)
                } else {
                    val corner = androidx.compose.ui.geometry.CornerRadius(radiusPx, radiusPx)
                    val topLeft = Offset(sidePx, topPx)
                    val rectSize = androidx.compose.ui.geometry.Size(cardW, cardH)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            0f to Color(0xB820283C),
                            0.55f to Color(0xA8161C2C),
                            1f to Color(0x96111726),
                            startY = topPx,
                            endY = topPx + cardH
                        ),
                        topLeft = topLeft,
                        size = rectSize,
                        cornerRadius = corner
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.44f),
                        topLeft = topLeft,
                        size = rectSize,
                        cornerRadius = corner,
                        style = Stroke(width = 1.35f * density.density)
                    )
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

                // Stage 2: "Search or Ask" Liquid Glass Pill with live Siri Oval Spectrum Orb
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
                            reactiveWaveAlpha = reactiveWaveAlpha,
                            timeProvider = timeProvider,
                            animateClock = animateClock,
                            ambientPrimary = smoothAmbPrimary,
                            ambientAccent = smoothAmbAccent,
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

                // Stage 3: Expanded Gemini Glass Card + Nested Frosted Sub-Card Pill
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
                            reactiveWaveAlpha = reactiveWaveAlpha,
                            timeProvider = timeProvider,
                            animateClock = animateClock,
                            ambientPrimary = smoothAmbPrimary,
                            ambientAccent = smoothAmbAccent,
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

private data class SiriWaveSpec(
    val color: Color,
    val freq: Float,
    val speed: Float,
    val phaseOffset: Float,
    val baselineFrac: Float,
    val ampMul: Float
)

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

private val SIRI_WAVE_SPECS = listOf(
    SiriWaveSpec(Color(0xFFFFB266), 0.95f, -2.5f, 4.71f, -0.10f, 0.78f),
    SiriWaveSpec(Color(0xFFFFFCFA), 1.15f, 2.9f, 0.00f, 0.00f, 0.88f),
    SiriWaveSpec(Color(0xFF6BDBFF), 1.38f, -3.2f, 1.57f, 0.06f, 0.92f),
    SiriWaveSpec(Color(0xFF618AFF), 1.62f, 3.7f, 3.14f, 0.12f, 0.84f)
)

/**
 * Multi-Harmonic 144Hz Fluid Siri / Gemini Wave Ribbon (Zero-Allocation DrawScope Pipeline).
 * Draws 4 clearly separated, silky quadratic-spline sine wave ribbons with bright inner
 * filament spines driven directly by live spectrum bands.
 */
@Composable
private fun SiriWaveRibbon(
    timeProvider: () -> Float,
    audioLevel: Float,
    audioSpectrum: List<Float> = emptyList(),
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val wavePaths = remember { List(SIRI_WAVE_SPECS.size) { Path() } }
    val strokePx = remember(density) { (1.85f * density.density).coerceIn(2.4f, 5.4f) }
    val auraStroke = remember(strokePx) {
        Stroke(width = strokePx * 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
    val bodyStroke = remember(strokePx) {
        Stroke(width = strokePx * 1.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
    val spineStroke = remember(strokePx) {
        Stroke(width = strokePx * 0.42f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
    val auraColors = remember { SIRI_WAVE_SPECS.map { it.color.copy(alpha = 0.22f) } }
    val bodyColors = remember { SIRI_WAVE_SPECS.map { it.color.copy(alpha = 0.92f) } }
    val spineColor = remember { Color.White.copy(alpha = 0.72f) }
    val edgeFadeBrush = remember {
        Brush.horizontalGradient(
            0.0f to Color.Transparent,
            0.16f to Color.White,
            0.84f to Color.White,
            1.0f to Color.Transparent
        )
    }

    Canvas(
        modifier = modifier.graphicsLayer(
            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
        )
    ) {
        val phase = timeProvider()
        val w = size.width
        val h = size.height
        val midY = h * 0.5f
        val energy = (0.30f + audioLevel * 0.92f).coerceIn(0.30f, 1.25f)

        val steps = 64
        val twoPi = 2f * PI.toFloat()

        for (wIdx in SIRI_WAVE_SPECS.indices) {
            val spec = SIRI_WAVE_SPECS[wIdx]
            val path = wavePaths[wIdx]
            path.reset()

            val bandSlice = if (audioSpectrum.size >= 16) {
                val start = wIdx * 4
                ((audioSpectrum[start] + audioSpectrum[start + 1] + audioSpectrum[start + 2] + audioSpectrum[start + 3]) * 0.25f)
                    .coerceIn(0f, 1f)
            } else {
                0f
            }
            val trackEnergy = (energy * 0.65f + bandSlice * 0.68f).coerceIn(0.28f, 1.32f)
            val maxAmp = (h * 0.42f) * trackEnergy * spec.ampMul
            val trackY = midY + h * spec.baselineFrac * 0.65f

            var prevX = 0f
            var prevY = trackY

            for (i in 0..steps) {
                val u = i.toFloat() / steps
                val x = u * w
                val sEnv = sin(u * PI).toFloat()
                val taper = sEnv * sEnv
                val yOff = (
                    sin(u * twoPi * spec.freq + phase * spec.speed + spec.phaseOffset) +
                        0.38f * cos(u * twoPi * spec.freq * 1.55f - phase * spec.speed * 0.80f + spec.phaseOffset * 1.2f)
                    ) * maxAmp * taper
                val y = trackY + yOff
                if (i == 0) {
                    path.moveTo(x, y)
                } else {
                    path.quadraticTo(prevX, prevY, (prevX + x) * 0.5f, (prevY + y) * 0.5f)
                }
                prevX = x
                prevY = y
            }
            path.lineTo(w, trackY)

            drawPath(
                path = path,
                color = auraColors[wIdx],
                style = auraStroke
            )
            drawPath(
                path = path,
                color = bodyColors[wIdx],
                style = bodyStroke
            )
            drawPath(
                path = path,
                color = spineColor,
                style = spineStroke
            )
        }
        drawRect(
            brush = edgeFadeBrush,
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
        )
    }
}

@Composable
private fun SearchOrAskBarContent(
    query: String,
    voiceState: VoiceSessionState,
    engineMode: AiEngineMode,
    audioLevel: Float,
    audioSpectrum: List<Float>,
    reactiveWaveAlpha: Float,
    timeProvider: () -> Float,
    animateClock: Boolean,
    ambientPrimary: Color,
    ambientAccent: Color,
    onQueryChange: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onMicClick: () -> Unit
) {
    val isLive = voiceState == VoiceSessionState.LISTENING ||
        voiceState == VoiceSessionState.SPEAKING ||
        voiceState == VoiceSessionState.CONNECTING ||
        voiceState == VoiceSessionState.THINKING

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 28.dp, end = 18.dp, top = 12.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.Top
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    cursorBrush = SolidColor(PrismCyan),
                    textStyle = TextStyle(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color.White.copy(alpha = 0.95f),
                        letterSpacing = (-0.2).sp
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
                                    isLive -> "Listening…"
                                    engineMode == AiEngineMode.GEMINI_INTELLIGENCE -> "Ask Gemini"
                                    else -> "Ask anything"
                                },
                                fontFamily = PlusJakartaSansFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = (-0.2).sp,
                                color = if (isLive) {
                                    PrismCyan.copy(alpha = 0.94f)
                                } else {
                                    Color(0xFFC2C8D4).copy(alpha = 0.85f)
                                },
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
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ask_bar_send_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .liquidGlassSurface(
                                cornerRadius = 17.dp,
                                tint = PrismCyan,
                                elevated = true,
                                meniscusStrength = 1.2f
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
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ask_bar_mic_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = stringResource(R.string.cd_mic_action),
                    tint = if (isLive) Color.White else Color(0xFFC2C8D4).copy(alpha = 0.85f),
                    modifier = Modifier.size(25.dp)
                )
            }
        }

        if (reactiveWaveAlpha > 0.01f) {
            SiriWaveRibbon(
                timeProvider = timeProvider,
                audioLevel = audioLevel,
                audioSpectrum = audioSpectrum,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .padding(horizontal = 8.dp)
                    .graphicsLayer { alpha = reactiveWaveAlpha }
                    .testTag("ask_bar_voice_wave_ribbon")
            )
        }
    }
}

internal sealed interface GlassTextBlock {
    data class Paragraph(val text: String) : GlassTextBlock
    data class Bullet(val text: String) : GlassTextBlock
    data class Numbered(val number: String, val leadIn: String?, val body: String) : GlassTextBlock
}

private val NUMBERED_BLOCK_REGEX = Regex("""^(\d+)[.)]\s+(.+)$""")
private val BULLET_BLOCK_REGEX = Regex("""^[•\-*]\s+(.+)$""")

internal fun parseGlassResponseBlocks(text: String): List<GlassTextBlock> {
    val lines = text.replace("\r\n", "\n").lines()
    val result = mutableListOf<GlassTextBlock>()

    for (raw in lines) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) continue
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
    val clean = transcriptText.trim()
    if (clean.isEmpty()) return if (hasRichWidget) 248 else 188
    val blocks = parseGlassResponseBlocks(clean)
    var estimatedLines = 0
    for (block in blocks) {
        val charLen = when (block) {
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
    modifier: Modifier = Modifier
) {
    val blocks = remember(text) { parseGlassResponseBlocks(text) }
    val primaryColor = Color.White.copy(alpha = if (isPlaceholder) 0.78f else 0.98f)
    val secondaryColor = Color.White.copy(alpha = if (isPlaceholder) 0.68f else 0.88f)
    val indexColor = Color.White.copy(alpha = 0.66f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is GlassTextBlock.Paragraph -> {
                    Text(
                        text = block.text,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 15.5.sp,
                        lineHeight = 21.5.sp,
                        fontWeight = FontWeight.Normal,
                        color = primaryColor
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
                            color = secondaryColor
                        )
                        Text(
                            text = block.text,
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 15.5.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Medium,
                            color = primaryColor
                        )
                    }
                }
                is GlassTextBlock.Numbered -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = block.number,
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Medium,
                            color = indexColor,
                            modifier = Modifier.width(14.dp)
                        )
                        val annotated: AnnotatedString = remember(block) {
                            buildAnnotatedString {
                                if (!block.leadIn.isNullOrBlank()) {
                                    withStyle(
                                        SpanStyle(
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White
                                        )
                                    ) {
                                        append(block.leadIn)
                                        if (block.body.isNotEmpty()) append(" ")
                                    }
                                }
                                withStyle(
                                    SpanStyle(
                                        fontWeight = FontWeight.Normal,
                                        color = secondaryColor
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
    reactiveWaveAlpha: Float,
    timeProvider: () -> Float,
    animateClock: Boolean,
    ambientPrimary: Color,
    ambientAccent: Color,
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 32.dp,
                end = 32.dp,
                top = 26.dp,
                bottom = if (hasWidget) 14.dp else 10.dp
            ),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Streaming & Formatted Gemini Response Text Area starting directly in upper smoked glass
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopStart
        ) {
            val isWaitingForReply = state.transcriptText.isBlank() &&
                (state.voiceState == VoiceSessionState.THINKING || state.voiceState == VoiceSessionState.CONNECTING)
            val isPlaceholder = state.transcriptText.isBlank()
            val displayText = when {
                state.transcriptText.isNotBlank() -> state.transcriptText
                isWaitingForReply -> "Thinking…"
                state.voiceState == VoiceSessionState.LISTENING -> "Listening…"
                else -> stringResource(R.string.overlay_ready_prompt)
            }
            if (isPlaceholder && (isLive || isWaitingForReply)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidMetalOrbIcon(
                        size = 24.dp,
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
                    FormattedGlassResponseText(
                        text = displayText,
                        isPlaceholder = true
                    )
                }
            } else {
                FormattedGlassResponseText(
                    text = displayText,
                    isPlaceholder = isPlaceholder
                )
            }
        }

        // Animated Nested Frosted Sub-Card Pill supporting ALL Gemini Widget types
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
                    Spacer(modifier = Modifier.height(10.dp))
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

        if (reactiveWaveAlpha > 0.01f) {
            SiriWaveRibbon(
                timeProvider = timeProvider,
                audioLevel = audioLevel,
                audioSpectrum = state.audioSpectrum,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .graphicsLayer { alpha = reactiveWaveAlpha }
                    .testTag("expanded_card_voice_wave_ribbon")
            )
        }

        // Minimal translucent lower-rim control bar + center glass grabber pill (48dp accessible hit targets)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onRefreshCapture,
                modifier = Modifier.testTag("overlay_refresh_capture_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.cd_capture_action),
                    tint = Color.White.copy(alpha = if (isLive) 0.78f else 0.48f),
                    modifier = Modifier.size(16.dp)
                )
            }

            // Sleek centered bottom grabber handle inside the crystal meniscus edge
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.44f))
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(
                    onClick = onToggleVoice,
                    modifier = Modifier.testTag("overlay_mic_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isLive) Icons.Outlined.Mic else Icons.Rounded.MicOff,
                        contentDescription = stringResource(R.string.cd_mic_action),
                        tint = if (isLive) PrismCyan else Color.White.copy(alpha = 0.52f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = onExpandFullPage,
                    modifier = Modifier.testTag("overlay_expand_full_page_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = stringResource(R.string.cd_expand_full_page),
                        tint = Color.White.copy(alpha = 0.58f),
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.testTag("overlay_collapse_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Collapse overlay",
                        tint = Color.White.copy(alpha = 0.52f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Clean Minimal Frosted Sub-Card Pill (`74dp` height, `24dp` radius) inside the Expanded Glass Card,
 * featuring dark smoked translucent glass, top specular rim, and specialized Gemini widget renderers.
 */
@Composable
fun NestedFrostedWidgetPill(
    widget: RichWidgetData,
    modifier: Modifier = Modifier,
    ambientPrimary: Color = Color(0xFFD8AF82),
    ambientAccent: Color = PrismCyan,
    onAction: (GeminiWidgetAction) -> Unit = {}
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(74.dp)
            .testTag("nested_frosted_widget_pill")
            .clip(RoundedCornerShape(32.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF101218).copy(alpha = 0.50f),
                        Color(0xFF0A0B0F).copy(alpha = 0.62f)
                    )
                )
            )
            .border(
                width = 0.85.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.04f)
                    )
                ),
                shape = RoundedCornerShape(32.dp)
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
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("compact_droplet_timer_badge"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xFF090B10).copy(alpha = 0.42f))
                .border(0.75.dp, accent.copy(alpha = 0.45f), CircleShape)
                .padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Canvas(modifier = Modifier.size(16.dp)) {
                val stroke = 2.1.dp.toPx()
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
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDone) EmeraldLive else Color.White
                ),
                maxLines = 1
            )
        }
    }
}

