package com.liquidglass.gemini.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LensBlur
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt
import com.example.R
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.ChromeMuted
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.IndigoTrack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianVoid
import com.liquidglass.gemini.model.DemoBackdropTheme
import com.liquidglass.gemini.model.GeminiWidgetAction
import com.liquidglass.gemini.model.OverlayMode
import com.liquidglass.gemini.model.OverlayUiState
import com.liquidglass.gemini.shader.BackdropRippleShader
import com.liquidglass.gemini.shader.LiveUiRefractionParams
import com.liquidglass.gemini.shader.TouchRippleController
import com.liquidglass.gemini.shader.liveUiLiquidGlassRefraction
import com.liquidglass.gemini.system.AmbientWallpaperTracker
import com.liquidglass.gemini.system.rememberEnvironmentTiltState

/**
 * Interactive Full-Screen Optical Refraction Stage calibrated to the reference lockscreen shots.
 *
 * Renders the warm champagne-titanium `9:41` / `Wed Apr 1` lockscreen (or toggleable Prism Icons
 * home screen) into a real software [Bitmap] that feeds directly into [LiquidGlassOverlayUI]'s AGSL
 * `backdrop` uniform—showing real convex droplet refraction, rainbow caustic arc, and the wide
 * "Search or Ask" smoked-top / crystal-bottom meniscus bar.
 */
@Composable
fun DemoStageOverlay(
    overlayState: OverlayUiState,
    backdropTheme: DemoBackdropTheme,
    isVoicePulsing: Boolean,
    onSelectMode: (OverlayMode) -> Unit,
    onTapToggle: () -> Unit,
    onLongPressVoice: () -> Unit,
    onSwipeDownCapture: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onToggleBackdrop: () -> Unit,
    onCycleWidget: () -> Unit,
    onRefractionIndexChange: (Float) -> Unit = {},
    onDispersionIntensityChange: (Float) -> Unit = {},
    onFrostBlurIntensityChange: (Float) -> Unit = {},
    onGaussianScatterChange: (Float) -> Unit = {},
    onSpecularIntensityChange: (Float) -> Unit = {},
    onEnvReflectionIntensityChange: (Float) -> Unit = {},
    onParallaxDepthChange: (Float) -> Unit = {},
    onRefractionIntensityChange: (Float) -> Unit = {},
    onAudioRefractionMultiplierChange: (Float) -> Unit = {},
    onVoicePitchChange: (Float) -> Unit = {},
    onVoiceSpeechSpeedChange: (Float) -> Unit = {},
    onResetAudioSettings: () -> Unit = {},
    onResetOptics: () -> Unit = {},
    onBackdropPaletteExtracted: (Int, Int) -> Unit = { _, _ -> },
    onWidgetAction: (GeminiWidgetAction) -> Unit = {},
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val density = LocalDensity.current
    var showOpticsPanel by rememberSaveable { mutableStateOf(false) }
    var showAudioPanel by rememberSaveable { mutableStateOf(false) }
    var showLiveUiLens by rememberSaveable { mutableStateOf(false) }
    val liveLensState = rememberLiveUiGlassLensState(initialNormX = 0.50f, initialNormY = 0.44f)
    val envTiltState = rememberEnvironmentTiltState(enabled = showLiveUiLens)
    val (liveLensBounds, liveLensOpacity, liveLensMorphEnergy) = rememberAnimatedLensGeometry(
        lensState = liveLensState,
        visible = showLiveUiLens
    )

    var stageOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    val rippleController = remember { TouchRippleController() }
    val backdropRippleController = remember { BackdropRippleShader.Controller() }
    val backdropRippleBrush = remember(backdropRippleController) {
        ShaderBrush(backdropRippleController.runtimeShader)
    }
    var isBackdropRippleActive by remember { mutableStateOf(false) }
    var rippleTickNanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(rippleController, rippleController.rippleEpoch) {
        var now = System.nanoTime()
        if (!rippleController.hasActiveRipples(now)) {
            isBackdropRippleActive = false
            return@LaunchedEffect
        }
        isBackdropRippleActive = true
        rippleTickNanos = now
        try {
            while (rippleController.hasActiveRipples(now)) {
                withFrameNanos {
                    now = System.nanoTime()
                    rippleTickNanos = now
                }
            }
        } finally {
            isBackdropRippleActive = false
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF06080E))
            .onGloballyPositioned { coords ->
                stageOriginInRoot = coords.positionInRoot()
            }
            .pointerInput(rippleController) {
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial
                    )
                    rippleController.trigger(down.position.x, down.position.y)
                }
            }
            .testTag("demo_refraction_stage")
    ) {
        val widthPx = with(density) { maxWidth.toPx().toInt().coerceAtLeast(360) }
        val heightPx = with(density) { maxHeight.toPx().toInt().coerceAtLeast(640) }
        val statusBarTopPx = with(density) {
            WindowInsets.statusBars.getTop(density).toFloat()
        }

        val stageBitmap by produceState<Bitmap?>(
            initialValue = null,
            widthPx,
            heightPx,
            backdropTheme,
            statusBarTopPx
        ) {
            val rendered = withContext(Dispatchers.Default) {
                when (backdropTheme) {
                    DemoBackdropTheme.HOME_WEATHER ->
                        renderHomeWeatherBackdrop(widthPx, heightPx, statusBarTopPx, density.density)
                    DemoBackdropTheme.TITANIUM_LOCKSCREEN ->
                        renderTitaniumReferenceLockscreen(widthPx, heightPx, statusBarTopPx, density.density)
                    DemoBackdropTheme.PRISM_HOMESCREEN ->
                        renderPrismHomescreenBackdrop(context, widthPx, heightPx, statusBarTopPx, density.density)
                    DemoBackdropTheme.MESSAGES_THREAD ->
                        renderMessagesThreadBackdrop(widthPx, heightPx, statusBarTopPx, density.density)
                    DemoBackdropTheme.MAPS_MANHATTAN ->
                        renderMapsManhattanBackdrop(widthPx, heightPx, statusBarTopPx, density.density)
                }
            }
            value = rendered
        }

        LaunchedEffect(stageBitmap) {
            val bmp = stageBitmap
            if (bmp != null && !bmp.isRecycled) {
                val palette = withContext(Dispatchers.Default) {
                    AmbientWallpaperTracker.extractFromBitmap(bmp)
                }
                onBackdropPaletteExtracted(palette.primaryArgb, palette.accentArgb)
            }
        }

        val stateWithBackdrop = remember(overlayState, stageBitmap) {
            overlayState.copy(backdropBitmap = stageBitmap)
        }

        // Real Rendered Lockscreen / Homescreen Backdrop wrapped with Android 13+ AGSL RuntimeShader RenderEffect
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { liveLensState.containerSize = it }
                .liveUiLiquidGlassRefraction(
                    enabled = showLiveUiLens || liveLensOpacity > 0.01f,
                    lensBoundsProvider = { liveLensBounds },
                    paramsProvider = {
                        LiveUiRefractionParams(
                            refractionIndex = overlayState.geometry.refractionIndex,
                            dispersionIntensity = overlayState.geometry.dispersionIntensity,
                            frostBlurIntensity = overlayState.geometry.frostBlurIntensity,
                            gaussianScatter = overlayState.geometry.gaussianScatter,
                            specularIntensity = overlayState.geometry.specularIntensity,
                            refractionIntensity = overlayState.geometry.refractionIntensity,
                            parallaxDepth = overlayState.geometry.parallaxDepth,
                            morphEnergy = liveLensMorphEnergy,
                            voiceEnergy = if (isVoicePulsing) overlayState.audioLevel else 0f,
                            lensOpacity = liveLensOpacity,
                            ambientTint = Color(overlayState.ambientAccentArgb)
                        )
                    },
                    envTiltProvider = { envTiltState.value },
                    rippleController = rippleController,
                    animateWaves = showLiveUiLens || liveLensOpacity > 0.01f
                )
        ) {
            stageBitmap?.let { bmp ->
                if (isBackdropRippleActive) {
                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                        val frameNow = rippleTickNanos.let { if (it != 0L) it else System.nanoTime() }
                        val (r0, r1) = rippleController.sampleSlots(nowNanos = frameNow)
                        val ready = backdropRippleController.updateUniforms(
                            canvasSize = size,
                            backdrop = bmp,
                            ripple0 = r0,
                            ripple1 = r1,
                            refractionIndex = overlayState.geometry.refractionIndex,
                            dispersionIntensity = overlayState.geometry.dispersionIntensity,
                            refractionIntensity = overlayState.geometry.refractionIntensity
                        )
                        if (ready) {
                            drawRect(brush = backdropRippleBrush)
                        }
                    }
                } else {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Interactive draggable handle for the Android 13+ AGSL RenderEffect optical refraction lens
        if (liveLensOpacity > 0.02f) {
            LiveUiGlassLensHandleOverlay(
                lensState = liveLensState,
                bounds = liveLensBounds,
                opacity = liveLensOpacity,
                refractionIndex = overlayState.geometry.refractionIndex,
                dispersionIntensity = overlayState.geometry.dispersionIntensity,
                rippleController = rippleController,
                onDismiss = { showLiveUiLens = false },
                testTagPrefix = "demo_live_ui_lens"
            )
        }

        // Live AGSL 3-Stage Morphing Liquid Glass Overlay sitting right over "Wed Apr 1" & "9:41"
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 4.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            LiquidGlassOverlayUI(
                state = stateWithBackdrop,
                onTapToggle = onTapToggle,
                onLongPressVoice = onLongPressVoice,
                onSwipeDownCapture = onSwipeDownCapture,
                onSearchQueryChange = onSearchQueryChange,
                onSubmitQuery = onSubmitQuery,
                onWidgetAction = onWidgetAction,
                stageOriginInRoot = stageOriginInRoot,
                applyGeometryOffsets = true,
                rippleController = rippleController,
                captureLocalTaps = false
            )
        }

        // Bottom Minimal Liquid Glass Controls Dock
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .clip(RoundedCornerShape(28.dp))
                .liquidGlassSurface(
                    cornerRadius = 28.dp,
                    elevated = true,
                    meniscusStrength = 1.2f,
                    rimStrength = 1.15f
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.demo_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { showLiveUiLens = !showLiveUiLens },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("demo_toggle_live_lens_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LensBlur,
                        contentDescription = stringResource(R.string.cd_toggle_live_lens),
                        tint = if (showLiveUiLens) com.example.ui.theme.PrismCyan else ChromeMuted
                    )
                }
                IconButton(
                    onClick = {
                        val next = !showAudioPanel
                        showAudioPanel = next
                        if (next) showOpticsPanel = false
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("demo_toggle_audio_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = stringResource(R.string.cd_toggle_audio_settings),
                        tint = if (showAudioPanel) com.example.ui.theme.PrismCyan else ChromeMuted
                    )
                }
                IconButton(
                    onClick = {
                        val next = !showOpticsPanel
                        showOpticsPanel = next
                        if (next) showAudioPanel = false
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("demo_toggle_optics_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Tune AGSL optical refraction and dispersion",
                        tint = if (showOpticsPanel) IndigoTrack else ChromeMuted
                    )
                }
                IconButton(
                    onClick = onToggleBackdrop,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("demo_toggle_backdrop_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Wallpaper,
                        contentDescription = "Switch backdrop theme",
                        tint = ChromeSilver
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("demo_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_demo),
                        tint = Color.White
                    )
                }
            }

            AnimatedVisibility(visible = showAudioPanel) {
                AudioSettingsPanel(
                    voiceConfig = overlayState.voiceConfig,
                    geometry = overlayState.geometry,
                    onPitchChange = onVoicePitchChange,
                    onSpeechSpeedChange = onVoiceSpeechSpeedChange,
                    onRefractionIntensityChange = onRefractionIntensityChange,
                    onAudioRefractionMultiplierChange = onAudioRefractionMultiplierChange,
                    onReset = onResetAudioSettings,
                    isVoicePulsing = isVoicePulsing,
                    onToggleVoicePulse = onLongPressVoice,
                    useWellContainer = true,
                    testTagPrefix = "demo_audio_settings"
                )
            }

            AnimatedVisibility(visible = showOpticsPanel) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 264.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .liquidGlassWell(cornerRadius = 20.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Optical Dispersion & Frost",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        IconButton(
                            onClick = onResetOptics,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("demo_reset_optics_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Reset optics",
                                tint = ChromeMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DemoOpticsSliderRow(
                        label = stringResource(R.string.slider_refraction_index),
                        valueText = String.format(Locale.US, "%.2f IOR", overlayState.geometry.refractionIndex),
                        value = overlayState.geometry.refractionIndex,
                        valueRange = 1.00f..2.20f,
                        onValueChange = onRefractionIndexChange,
                        testTagName = "demo_slider_refraction_index"
                    )

                    DemoOpticsSliderRow(
                        label = stringResource(R.string.slider_dispersion_intensity),
                        valueText = String.format(Locale.US, "%.2fx", overlayState.geometry.dispersionIntensity),
                        value = overlayState.geometry.dispersionIntensity,
                        valueRange = 0.00f..3.00f,
                        onValueChange = onDispersionIntensityChange,
                        testTagName = "demo_slider_dispersion_intensity"
                    )

                    DemoOpticsSliderRow(
                        label = stringResource(R.string.slider_frost_blur_intensity),
                        valueText = "${(overlayState.geometry.frostBlurIntensity * 100f).roundToInt()}%",
                        value = overlayState.geometry.frostBlurIntensity,
                        valueRange = 0.00f..1.00f,
                        onValueChange = onFrostBlurIntensityChange,
                        testTagName = "demo_slider_frost_blur_intensity"
                    )

                    DemoOpticsSliderRow(
                        label = stringResource(R.string.slider_gaussian_scatter),
                        valueText = String.format(Locale.US, "%.1f px", overlayState.geometry.gaussianScatter),
                        value = overlayState.geometry.gaussianScatter,
                        valueRange = 0.0f..18.0f,
                        onValueChange = onGaussianScatterChange,
                        testTagName = "demo_slider_gaussian_scatter"
                    )

                    DemoOpticsSliderRow(
                        label = stringResource(R.string.slider_specular_intensity),
                        valueText = "${(overlayState.geometry.specularIntensity * 100f).roundToInt()}%",
                        value = overlayState.geometry.specularIntensity,
                        valueRange = 0.00f..2.00f,
                        onValueChange = onSpecularIntensityChange,
                        testTagName = "demo_slider_specular_intensity"
                    )

                    DemoOpticsSliderRow(
                        label = stringResource(R.string.slider_env_reflection_intensity),
                        valueText = "${(overlayState.geometry.envReflectionIntensity * 100f).roundToInt()}%",
                        value = overlayState.geometry.envReflectionIntensity,
                        valueRange = 0.00f..2.00f,
                        onValueChange = onEnvReflectionIntensityChange,
                        testTagName = "demo_slider_env_reflection_intensity"
                    )

                    DemoOpticsSliderRow(
                        label = stringResource(R.string.slider_parallax_depth),
                        valueText = "${(overlayState.geometry.parallaxDepth * 100f).roundToInt()}%",
                        value = overlayState.geometry.parallaxDepth,
                        valueRange = 0.00f..2.00f,
                        onValueChange = onParallaxDepthChange,
                        testTagName = "demo_slider_parallax_depth"
                    )

                    DemoOpticsSliderRow(
                        label = stringResource(R.string.slider_refraction_intensity),
                        valueText = String.format(Locale.US, "%.2fx", overlayState.geometry.refractionIntensity),
                        value = overlayState.geometry.refractionIntensity,
                        valueRange = 0.00f..2.50f,
                        onValueChange = onRefractionIntensityChange,
                        testTagName = "demo_slider_refraction_intensity"
                    )

                    DemoOpticsSliderRow(
                        label = stringResource(R.string.slider_audio_refraction_multiplier),
                        valueText = String.format(Locale.US, "%.2fx", overlayState.geometry.audioRefractionMultiplier),
                        value = overlayState.geometry.audioRefractionMultiplier,
                        valueRange = 0.00f..2.50f,
                        onValueChange = onAudioRefractionMultiplierChange,
                        testTagName = "demo_slider_audio_refraction_multiplier"
                    )
                }
            }

            // Clean 3-Stage Liquid Glass Segmented Control (Droplet | Ask | Card)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .liquidGlassWell(cornerRadius = 50.dp)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StagePillTab(
                    label = "Droplet",
                    selected = overlayState.mode == OverlayMode.COMPACT_DROPLET,
                    onClick = { onSelectMode(OverlayMode.COMPACT_DROPLET) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stage_tab_droplet")
                )
                StagePillTab(
                    label = "Ask",
                    selected = overlayState.mode == OverlayMode.ASK_BAR,
                    onClick = { onSelectMode(OverlayMode.ASK_BAR) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stage_tab_ask_bar")
                )
                StagePillTab(
                    label = "Card",
                    selected = overlayState.mode == OverlayMode.EXPANDED_CARD,
                    onClick = { onSelectMode(OverlayMode.EXPANDED_CARD) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stage_tab_card")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidGlassButton(
                    onClick = onCycleWidget,
                    accentColor = null,
                    height = 48.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("demo_cycle_widget_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                        tint = ChromeSilver
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = stringResource(R.string.demo_cycle_widget),
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }

                LiquidGlassButton(
                    onClick = onLongPressVoice,
                    accentColor = if (isVoicePulsing) IndigoTrack else AppleBlue,
                    height = 48.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("demo_pulse_voice_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = if (isVoicePulsing) "Stop Pulse" else stringResource(R.string.demo_simulate_voice),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun StagePillTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .then(
                if (selected) {
                    Modifier.liquidGlassSurface(
                        cornerRadius = 50.dp,
                        tint = IndigoTrack,
                        elevated = true
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else ChromeMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun DemoOpticsSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTagName: String
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    VoiceCapsuleSlider(
        label = label,
        value = fraction,
        valueLabel = valueText,
        onValueChange = { nextFrac ->
            onValueChange(
                (valueRange.start + nextFrac * span).coerceIn(
                    valueRange.start,
                    valueRange.endInclusive
                )
            )
        },
        testTagName = testTagName
    )
}

/**
 * Renders the warm desert-bronze Home Screen + sky-blue Weather Widget + glossy app icons
 * matching the exact reference photo so the Liquid Glass droplet visibly bends the blue widget
 * top edge into a curved U-shaped lens window with a focused caustic light bloom underneath.
 */
internal fun renderHomeWeatherBackdrop(
    width: Int,
    height: Int,
    statusBarTopPx: Float,
    density: Float
): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    // 1. Warm bronze/ivory abstract titanium wallpaper
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(
                android.graphics.Color.rgb(164, 126, 98),
                android.graphics.Color.rgb(218, 198, 180),
                android.graphics.Color.rgb(142, 102, 72),
                android.graphics.Color.rgb(66, 46, 34)
            ),
            floatArrayOf(0f, 0.34f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    // Sweeping curved cream/bronze wallpaper ribbons
    val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            width * 0.78f, height * 0.16f, width * 0.95f,
            intArrayOf(
                android.graphics.Color.rgb(242, 232, 224),
                android.graphics.Color.rgb(188, 152, 124),
                android.graphics.Color.rgb(88, 56, 36)
            ),
            floatArrayOf(0f, 0.50f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    val ribbonPath = Path().apply {
        moveTo(width * 0.18f, 0f)
        cubicTo(
            width * 0.96f, height * 0.12f,
            width * 1.1f, height * 0.52f,
            width * 0.25f, height * 0.68f
        )
        lineTo(width.toFloat(), height * 0.72f)
        lineTo(width.toFloat(), 0f)
        close()
    }
    canvas.drawPath(ribbonPath, curvePaint)

    val darkFoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, height * 0.36f, width.toFloat(), height * 0.65f,
            intArrayOf(
                android.graphics.Color.rgb(156, 102, 54),
                android.graphics.Color.rgb(74, 46, 28),
                android.graphics.Color.rgb(216, 198, 182)
            ),
            null,
            Shader.TileMode.CLAMP
        )
    }
    val foldPath = Path().apply {
        moveTo(0f, height * 0.42f)
        cubicTo(
            width * 0.38f, height * 0.35f,
            width * 0.70f, height * 0.56f,
            width.toFloat(), height * 0.46f
        )
        lineTo(width.toFloat(), height.toFloat())
        lineTo(0f, height.toFloat())
        close()
    }
    canvas.drawPath(foldPath, darkFoldPaint)

    // 2. Frosted Sky-Blue Weather Widget positioned so the bottom half of the droplet overlaps its top edge
    val widgetMarginX = 18f * density
    val widgetTop = statusBarTopPx + (98f * density)
    val widgetHeight = 160f * density
    val widgetRect = RectF(widgetMarginX, widgetTop, width - widgetMarginX, widgetTop + widgetHeight)
    val widgetRadius = 28f * density

    // Soft ambient shadow behind the frosted widget card
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(64, 18, 26, 46)
    }
    canvas.drawRoundRect(
        RectF(widgetRect.left, widgetRect.top + 6f * density, widgetRect.right, widgetRect.bottom + 10f * density),
        widgetRadius,
        widgetRadius,
        shadowPaint
    )

    val weatherPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            widgetRect.left, widgetRect.top, widgetRect.right * 0.6f, widgetRect.bottom,
            intArrayOf(
                android.graphics.Color.argb(246, 54, 118, 224),
                android.graphics.Color.argb(238, 86, 144, 232),
                android.graphics.Color.argb(226, 152, 166, 222)
            ),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRoundRect(widgetRect, widgetRadius, widgetRadius, weatherPaint)

    // Atmospheric specular sheen across the upper glass corner
    val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            widgetRect.left + widgetRect.width() * 0.24f,
            widgetRect.top + 28f * density,
            widgetRect.width() * 0.72f,
            intArrayOf(
                android.graphics.Color.argb(72, 255, 255, 255),
                android.graphics.Color.argb(0, 255, 255, 255)
            ),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRoundRect(widgetRect, widgetRadius, widgetRadius, sheenPaint)

    val weatherBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
        shader = LinearGradient(
            widgetRect.left, widgetRect.top, widgetRect.left, widgetRect.bottom,
            intArrayOf(
                android.graphics.Color.argb(175, 255, 255, 255),
                android.graphics.Color.argb(68, 255, 255, 255)
            ),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRoundRect(widgetRect, widgetRadius, widgetRadius, weatherBorder)

    // Weather text details ("Londrina 24°", "Storm", hourly strip 19..00)
    val cityPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 15.5f * density
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 39f * density
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    val rightSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(242, 255, 255, 255)
        textSize = 14f * density
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
    }
    canvas.drawText("Londrina", widgetRect.left + 18f * density, widgetRect.top + 30f * density, cityPaint)
    canvas.drawText("24°", widgetRect.left + 18f * density, widgetRect.top + 70f * density, tempPaint)
    canvas.drawText("Storm", widgetRect.right - 18f * density, widgetRect.top + 72f * density, rightSubPaint)

    // Layered Storm Cloud + subtle lightning accent on top-right of widget
    val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
    }
    val cx = widgetRect.right - 30f * density
    val cy = widgetRect.top + 45f * density
    canvas.drawCircle(cx, cy - 1f * density, 7.2f * density, cloudPaint)
    canvas.drawCircle(cx - 7.5f * density, cy + 2f * density, 5.5f * density, cloudPaint)
    canvas.drawCircle(cx + 7.5f * density, cy + 2.5f * density, 5.2f * density, cloudPaint)
    canvas.drawRoundRect(
        RectF(cx - 10f * density, cy + 2f * density, cx + 10.5f * density, cy + 7.8f * density),
        4f * density,
        4f * density,
        cloudPaint
    )
    val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(253, 224, 71)
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
        strokeCap = Paint.Cap.ROUND
    }
    canvas.drawLine(cx - 1f * density, cy + 9f * density, cx - 3f * density, cy + 12.5f * density, boltPaint)
    canvas.drawLine(cx - 3f * density, cy + 12.5f * density, cx + 1.5f * density, cy + 13.5f * density, boltPaint)

    // Delicate frosted separator hairline above hourly row
    val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(62, 255, 255, 255)
        strokeWidth = 0.8f * density
    }
    canvas.drawLine(
        widgetRect.left + 16f * density,
        widgetRect.top + 86f * density,
        widgetRect.right - 16f * density,
        widgetRect.top + 86f * density,
        dividerPaint
    )

    // Hourly row (19, 20, 21, 22, 23, 00) with highlighted current-hour capsule and moon/cloud glyphs
    val hours = listOf("19" to "24°", "20" to "23°", "21" to "22°", "22" to "21°", "23" to "21°", "00" to "20°")
    val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(228, 240, 246, 255)
        textSize = 11.5f * density
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val hourTempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 13f * density
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val moonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(235, 254, 240, 138)
    }
    val activeSlotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(46, 255, 255, 255)
    }
    val innerLeft = widgetRect.left + 30f * density
    val innerStep = (widgetRect.width() - 60f * density) / (hours.size - 1)
    hours.forEachIndexed { idx, (hr, deg) ->
        val x = innerLeft + idx * innerStep
        if (idx == 0) {
            canvas.drawRoundRect(
                RectF(x - 16f * density, widgetRect.top + 91f * density, x + 16f * density, widgetRect.top + 150f * density),
                11f * density,
                11f * density,
                activeSlotPaint
            )
        }
        canvas.drawText(hr, x, widgetRect.top + 104f * density, hourPaint)

        // Evening moon + small cloud icon
        val iconY = widgetRect.top + 121f * density
        canvas.drawCircle(x - 3f * density, iconY - 2f * density, 3.2f * density, moonPaint)
        canvas.drawCircle(x + 1.5f * density, iconY + 1.5f * density, 3.6f * density, cloudPaint)
        canvas.drawCircle(x - 2f * density, iconY + 2.5f * density, 2.8f * density, cloudPaint)
        canvas.drawCircle(x + 4.8f * density, iconY + 2.6f * density, 2.5f * density, cloudPaint)

        canvas.drawText(deg, x, widgetRect.top + 144f * density, hourTempPaint)
    }

    val widgetCaptionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(235, 255, 255, 255)
        textSize = 12f * density
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText("Weather", width * 0.5f, widgetRect.bottom + 17f * density, widgetCaptionPaint)

    // 3. Vibrant rounded Home Screen App Icons underneath the Weather Widget
    val apps = listOf(
        Triple("Call", android.graphics.Color.rgb(74, 222, 128), android.graphics.Color.rgb(22, 163, 74)),
        Triple("Calendar", android.graphics.Color.rgb(252, 252, 254), android.graphics.Color.rgb(232, 236, 242)),
        Triple("Photos", android.graphics.Color.rgb(254, 249, 255), android.graphics.Color.rgb(236, 238, 246)),
        Triple("Camera", android.graphics.Color.rgb(196, 202, 212), android.graphics.Color.rgb(112, 120, 134)),
        Triple("Mail", android.graphics.Color.rgb(59, 130, 246), android.graphics.Color.rgb(37, 99, 235)),
        Triple("Clock", android.graphics.Color.rgb(28, 30, 36), android.graphics.Color.rgb(16, 18, 22)),
        Triple("Notes", android.graphics.Color.rgb(254, 215, 76), android.graphics.Color.rgb(245, 158, 11)),
        Triple("Gemini", android.graphics.Color.rgb(86, 225, 255), android.graphics.Color.rgb(124, 58, 237))
    )

    val cols = 4
    val iconSize = 62f * density
    val totalGap = (width - 2 * widgetMarginX - cols * iconSize).coerceAtLeast(16f)
    val gapX = totalGap / (cols - 1)
    val iconsStartY = widgetRect.bottom + 34f * density

    val iconBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 11.5f * density
        textAlign = Paint.Align.CENTER
    }
    val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    apps.forEachIndexed { idx, (name, topC, botC) ->
        val row = idx / cols
        val col = idx % cols
        val left = widgetMarginX + col * (iconSize + gapX)
        val top = iconsStartY + row * (iconSize + 34f * density)
        val rect = RectF(left, top, left + iconSize, top + iconSize)
        val rad = iconSize * 0.24f

        iconBgPaint.shader = LinearGradient(left, top, left, top + iconSize, topC, botC, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, rad, rad, iconBgPaint)

        when (name) {
            "Calendar" -> {
                glyphPaint.color = android.graphics.Color.rgb(239, 68, 68)
                glyphPaint.textSize = 11f * density
                canvas.drawText("FRI", rect.centerX(), rect.top + 18f * density, glyphPaint)
                glyphPaint.color = android.graphics.Color.rgb(24, 26, 32)
                glyphPaint.textSize = 28f * density
                canvas.drawText("14", rect.centerX(), rect.bottom - 14f * density, glyphPaint)
            }
            "Photos" -> {
                val petalColors = intArrayOf(
                    android.graphics.Color.rgb(251, 146, 60),
                    android.graphics.Color.rgb(250, 204, 21),
                    android.graphics.Color.rgb(74, 222, 128),
                    android.graphics.Color.rgb(56, 189, 248),
                    android.graphics.Color.rgb(129, 140, 248),
                    android.graphics.Color.rgb(244, 114, 182)
                )
                val petalPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                for (pIdx in 0 until 6) {
                    val ang = Math.toRadians(pIdx * 60.0)
                    val px = rect.centerX() + (Math.cos(ang) * 12f * density).toFloat()
                    val py = rect.centerY() + (Math.sin(ang) * 12f * density).toFloat()
                    petalPaint.color = petalColors[pIdx]
                    canvas.drawCircle(px, py, 8.5f * density, petalPaint)
                }
            }
            "Camera" -> {
                val lensPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                lensPaint.color = android.graphics.Color.rgb(22, 26, 36)
                canvas.drawCircle(rect.centerX(), rect.centerY(), 19f * density, lensPaint)
                lensPaint.color = android.graphics.Color.rgb(56, 132, 224)
                canvas.drawCircle(rect.centerX(), rect.centerY(), 11f * density, lensPaint)
                lensPaint.color = android.graphics.Color.argb(180, 180, 232, 255)
                canvas.drawCircle(rect.centerX() - 4f * density, rect.centerY() - 4f * density, 4f * density, lensPaint)
            }
            else -> {
                glyphPaint.color = android.graphics.Color.WHITE
                glyphPaint.textSize = 18f * density
                canvas.drawText(name.take(2).uppercase(), rect.centerX(), rect.centerY() + 6f * density, glyphPaint)
            }
        }
        canvas.drawText(name, rect.centerX(), rect.bottom + 15f * density, labelPaint)
    }

    return bmp
}

/**
 * Renders the warm brushed-titanium champagne lockscreen matching the user's exact references:
 * flowing desert-titanium curves, crisp "Wed Apr 1" positioned directly inside the droplet/pill
 * refraction meniscus zone, and tall sculpted champagne-gold "9:41" lockscreen clock numerals.
 */
internal fun renderTitaniumReferenceLockscreen(
    width: Int,
    height: Int,
    statusBarTopPx: Float,
    density: Float
): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    // 1. Warm desert-titanium base gradient
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(
                android.graphics.Color.rgb(66, 52, 38),
                android.graphics.Color.rgb(162, 134, 102),
                android.graphics.Color.rgb(112, 86, 62),
                android.graphics.Color.rgb(42, 33, 27)
            ),
            floatArrayOf(0f, 0.32f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    // 2. Sculpted sweeping champagne-gold & ivory titanium ribbons (like the reference wallpaper)
    val ribbonPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            width * 0.82f, height * 0.22f, width * 0.85f,
            intArrayOf(
                android.graphics.Color.rgb(236, 224, 208),
                android.graphics.Color.rgb(198, 174, 146),
                android.graphics.Color.rgb(64, 48, 34)
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    val ribbonPath1 = Path().apply {
        moveTo(width * 0.15f, -height * 0.05f)
        cubicTo(
            width * 0.98f, height * 0.08f,
            width * 1.15f, height * 0.42f,
            width * 0.48f, height * 0.56f
        )
        cubicTo(
            width * 0.12f, height * 0.64f,
            width * 0.42f, height * 0.28f,
            width * 0.62f, height * 0.14f
        )
        close()
    }
    canvas.drawPath(ribbonPath1, ribbonPaint1)

    val ribbonPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, height * 0.12f, width * 0.72f, height * 0.62f,
            intArrayOf(
                android.graphics.Color.rgb(122, 92, 64),
                android.graphics.Color.rgb(218, 189, 154),
                android.graphics.Color.rgb(74, 54, 38)
            ),
            null,
            Shader.TileMode.CLAMP
        )
    }
    val ribbonPath2 = Path().apply {
        moveTo(-width * 0.1f, height * 0.06f)
        cubicTo(
            width * 0.45f, height * 0.02f,
            width * 0.62f, height * 0.34f,
            width * 0.08f, height * 0.52f
        )
        lineTo(-width * 0.1f, height * 0.52f)
        close()
    }
    canvas.drawPath(ribbonPath2, ribbonPaint2)

    // Crisp illuminated diagonal specular spine behind the droplet
    val spinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width * 0.018f
        color = android.graphics.Color.argb(185, 250, 240, 224)
    }
    val spinePath = Path().apply {
        moveTo(width * 0.36f, 0f)
        quadTo(width * 0.62f, height * 0.22f, width * 0.34f, height * 0.48f)
    }
    canvas.drawPath(spinePath, spinePaint)

    // 3. Date text ("Wed Apr 1") placed directly behind the lower half of the droplet & Search bar meniscus!
    val dateBaselineY = statusBarTopPx + (104f * density)
    val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(242, 244, 236, 226)
        textSize = 24f * density
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.01f
    }
    canvas.drawText("Wed Apr 1", width * 0.5f, dateBaselineY, datePaint)

    // 4. Giant sculpted champagne-gold "9:41" lockscreen clock numerals right beneath the glass lip
    val clockTopY = dateBaselineY + (14f * density)
    val clockHeight = width * 0.66f
    val clockBaselineY = clockTopY + clockHeight * 0.86f

    val clockFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = width * 0.54f
        textScaleX = 0.72f
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        shader = LinearGradient(
            0f, clockTopY, 0f, clockBaselineY,
            intArrayOf(
                android.graphics.Color.argb(235, 255, 242, 220),
                android.graphics.Color.argb(215, 214, 174, 134),
                android.graphics.Color.argb(235, 248, 226, 198),
                android.graphics.Color.argb(200, 154, 114, 78)
            ),
            floatArrayOf(0f, 0.38f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    val clockStrokePaint = Paint(clockFillPaint).apply {
        shader = null
        style = Paint.Style.STROKE
        strokeWidth = 3.2f * density
        color = android.graphics.Color.argb(185, 255, 246, 234)
    }

    canvas.drawText("9:41", width * 0.5f, clockBaselineY, clockFillPaint)
    canvas.drawText("9:41", width * 0.5f, clockBaselineY, clockStrokePaint)

    return bmp
}

private fun renderPrismHomescreenBackdrop(
    context: Context,
    width: Int,
    height: Int,
    statusBarTopPx: Float,
    density: Float
): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    // Warm desert-titanium home screen wallpaper matching the Chargers reference screenshot
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(
                android.graphics.Color.rgb(184, 152, 124),
                android.graphics.Color.rgb(228, 212, 196),
                android.graphics.Color.rgb(138, 108, 86),
                android.graphics.Color.rgb(58, 44, 34)
            ),
            floatArrayOf(0f, 0.34f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        color = android.graphics.Color.argb(125, 255, 248, 240)
    }
    val sweepPath = Path().apply {
        moveTo(0f, height * 0.48f)
        cubicTo(width * 0.34f, height * 0.32f, width * 0.72f, height * 0.56f, width.toFloat(), height * 0.24f)
    }
    canvas.drawPath(sweepPath, curvePaint)

    val marginX = 20f * density
    val cols = 4
    val iconSize = 60f * density
    val gapX = ((width - 2f * marginX - cols * iconSize) / (cols - 1)).coerceAtLeast(10f)
    // Positioned right so the lower crystal lip of the expanded Chargers card refracts the top icon row
    val startY = statusBarTopPx + (222f * density)

    val apps = listOf(
        Triple("FaceTime", android.graphics.Color.rgb(74, 222, 128), android.graphics.Color.rgb(22, 163, 74)),
        Triple("Calendar", android.graphics.Color.rgb(252, 252, 254), android.graphics.Color.rgb(234, 238, 245)),
        Triple("Photos", android.graphics.Color.rgb(255, 255, 255), android.graphics.Color.rgb(240, 242, 248)),
        Triple("Camera", android.graphics.Color.rgb(206, 212, 222), android.graphics.Color.rgb(112, 120, 134)),
        Triple("Mail", android.graphics.Color.rgb(59, 130, 246), android.graphics.Color.rgb(29, 78, 216)),
        Triple("Notes", android.graphics.Color.rgb(253, 224, 71), android.graphics.Color.rgb(252, 252, 252)),
        Triple("Clock", android.graphics.Color.rgb(252, 252, 254), android.graphics.Color.rgb(228, 232, 238)),
        Triple("Maps", android.graphics.Color.rgb(96, 225, 168), android.graphics.Color.rgb(59, 130, 246)),
        Triple("TV", android.graphics.Color.rgb(24, 24, 28), android.graphics.Color.rgb(8, 10, 14)),
        Triple("News", android.graphics.Color.rgb(252, 252, 254), android.graphics.Color.rgb(244, 63, 94)),
        Triple("App Store", android.graphics.Color.rgb(37, 99, 235), android.graphics.Color.rgb(14, 165, 233)),
        Triple("Games", android.graphics.Color.rgb(249, 115, 22), android.graphics.Color.rgb(239, 68, 68))
    )

    val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 11.5f * density
        textAlign = Paint.Align.CENTER
        setShadowLayer(4f, 0f, 1.5f, android.graphics.Color.argb(110, 0, 0, 0))
    }
    val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    apps.forEachIndexed { idx, (name, topCol, botCol) ->
        val row = idx / cols
        val col = idx % cols
        val left = marginX + col * (iconSize + gapX)
        val top = startY + row * (iconSize + 32f * density)
        val rect = RectF(left, top, left + iconSize, top + iconSize)
        val corner = iconSize * 0.25f

        tilePaint.shader = LinearGradient(left, top, left, top + iconSize, topCol, botCol, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, corner, corner, tilePaint)

        when (name) {
            "Calendar" -> {
                glyphPaint.color = android.graphics.Color.rgb(239, 68, 68)
                glyphPaint.textSize = 10.5f * density
                canvas.drawText("WED", rect.centerX(), rect.top + 17f * density, glyphPaint)
                glyphPaint.color = android.graphics.Color.rgb(24, 26, 32)
                glyphPaint.textSize = 26f * density
                canvas.drawText("1", rect.centerX(), rect.bottom - 13f * density, glyphPaint)
            }
            "Photos" -> {
                val petalColors = intArrayOf(
                    android.graphics.Color.rgb(251, 146, 60),
                    android.graphics.Color.rgb(250, 204, 21),
                    android.graphics.Color.rgb(74, 222, 128),
                    android.graphics.Color.rgb(56, 189, 248),
                    android.graphics.Color.rgb(129, 140, 248),
                    android.graphics.Color.rgb(244, 114, 182)
                )
                val petalPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                for (pIdx in 0 until 6) {
                    val ang = Math.toRadians(pIdx * 60.0)
                    val px = rect.centerX() + (Math.cos(ang) * 11f * density).toFloat()
                    val py = rect.centerY() + (Math.sin(ang) * 11f * density).toFloat()
                    petalPaint.color = petalColors[pIdx]
                    canvas.drawCircle(px, py, 8f * density, petalPaint)
                }
            }
            "Camera" -> {
                val lensPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                lensPaint.color = android.graphics.Color.rgb(22, 26, 36)
                canvas.drawCircle(rect.centerX(), rect.centerY(), 18f * density, lensPaint)
                lensPaint.color = android.graphics.Color.rgb(56, 132, 224)
                canvas.drawCircle(rect.centerX(), rect.centerY(), 10f * density, lensPaint)
            }
            else -> {
                glyphPaint.color = if (name == "Clock" || name == "News") android.graphics.Color.rgb(28, 30, 36) else android.graphics.Color.WHITE
                glyphPaint.textSize = 16f * density
                canvas.drawText(name.take(2).uppercase(Locale.US), rect.centerX(), rect.centerY() + 6f * density, glyphPaint)
            }
        }
        canvas.drawText(name, rect.centerX(), rect.bottom + 14f * density, labelPaint)
    }

    return bmp
}

/**
 * Renders the light iOS Messages conversation backdrop from the middle panel of reference 3,
 * featuring the sunlit hedgehog photo bubble and chat replies right below the expanded glass card.
 */
internal fun renderMessagesThreadBackdrop(
    width: Int,
    height: Int,
    statusBarTopPx: Float,
    density: Float
): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    canvas.drawColor(android.graphics.Color.rgb(246, 247, 250))

    val photoLeft = 72f * density
    val photoRight = width - 48f * density
    val photoTop = statusBarTopPx + 278f * density
    val photoBottom = photoTop + 148f * density
    val photoRect = RectF(photoLeft, photoTop, photoRight, photoBottom)

    val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            photoRect.left, photoRect.top, photoRect.right, photoRect.bottom,
            intArrayOf(
                android.graphics.Color.rgb(52, 68, 36),
                android.graphics.Color.rgb(174, 132, 82),
                android.graphics.Color.rgb(206, 170, 120)
            ),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRoundRect(photoRect, 18f * density, 18f * density, photoPaint)

    // Stylized hedgehog silhouette inside the sunlit photo bubble
    val hedgeBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(92, 68, 48)
    }
    val hcx = photoRect.centerX()
    val hcy = photoRect.centerY() + 14f * density
    canvas.drawCircle(hcx, hcy, 38f * density, hedgeBodyPaint)
    val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(232, 206, 178)
    }
    canvas.drawCircle(hcx, hcy + 6f * density, 24f * density, facePaint)
    val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(28, 22, 18)
    }
    canvas.drawCircle(hcx - 8f * density, hcy + 2f * density, 3.2f * density, eyePaint)
    canvas.drawCircle(hcx + 8f * density, hcy + 2f * density, 3.2f * density, eyePaint)
    canvas.drawCircle(hcx, hcy + 12f * density, 4.2f * density, eyePaint)

    // Sender avatars & message bubbles
    val avatarPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(229, 231, 236)
    }
    val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(112, 118, 128)
        textSize = 11f * density
    }
    val msgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(20, 22, 28)
        textSize = 14f * density
    }

    val row1Top = photoBottom + 16f * density
    avatarPaint.color = android.graphics.Color.rgb(168, 85, 247)
    canvas.drawCircle(34f * density, row1Top + 26f * density, 14f * density, avatarPaint)
    canvas.drawText("Tamara Nguyen", 60f * density, row1Top + 6f * density, namePaint)
    canvas.drawRoundRect(
        RectF(56f * density, row1Top + 12f * density, width * 0.72f, row1Top + 44f * density),
        16f * density, 16f * density, bubblePaint
    )
    canvas.drawText("What should we call him?!", 68f * density, row1Top + 32f * density, msgPaint)

    val row2Top = row1Top + 64f * density
    avatarPaint.color = android.graphics.Color.rgb(245, 158, 11)
    canvas.drawCircle(34f * density, row2Top + 42f * density, 14f * density, avatarPaint)
    canvas.drawText("Timothy Nguyen", 60f * density, row2Top + 6f * density, namePaint)
    canvas.drawRoundRect(
        RectF(56f * density, row2Top + 12f * density, width - 38f * density, row2Top + 70f * density),
        16f * density, 16f * density, bubblePaint
    )
    canvas.drawText("His name is already Rico. The new", 68f * density, row2Top + 33f * density, msgPaint)
    canvas.drawText("name should rhyme or he'll get confused!", 68f * density, row2Top + 53f * density, msgPaint)

    return bmp
}

/**
 * Renders the clean daylight Manhattan NYC Maps backdrop from the right panel of reference 3,
 * featuring West Village, SoHo, Houston St, Hudson River aqua water, parks, and Brooklyn Bridge.
 */
internal fun renderMapsManhattanBackdrop(
    width: Int,
    height: Int,
    statusBarTopPx: Float,
    density: Float
): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    // Light parchment street grid land base
    canvas.drawColor(android.graphics.Color.rgb(241, 242, 236))

    // Hudson & East River waterways
    val waterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(142, 210, 248)
    }
    val hudsonPath = Path().apply {
        moveTo(0f, 0f)
        lineTo(width * 0.14f, 0f)
        lineTo(width * 0.09f, height * 0.78f)
        lineTo(0f, height * 0.78f)
        close()
    }
    canvas.drawPath(hudsonPath, waterPaint)

    val harborPath = Path().apply {
        moveTo(width * 0.24f, height * 0.76f)
        lineTo(width * 0.54f, height * 0.62f)
        lineTo(width.toFloat(), height * 0.56f)
        lineTo(width.toFloat(), height.toFloat())
        lineTo(0f, height.toFloat())
        close()
    }
    canvas.drawPath(harborPath, waterPaint)

    // Green Manhattan parks
    val parkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(174, 230, 168)
    }
    canvas.drawRoundRect(
        RectF(width * 0.66f, statusBarTopPx + 390f * density, width * 0.80f, statusBarTopPx + 422f * density),
        6f * density, 6f * density, parkPaint
    )
    canvas.drawRoundRect(
        RectF(width * 0.20f, statusBarTopPx + 500f * density, width * 0.31f, statusBarTopPx + 545f * density),
        6f * density, 6f * density, parkPaint
    )

    // Manhattan street grid lines
    val roadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        strokeWidth = 2.6f * density
    }
    val majorRoadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(252, 224, 152)
        strokeWidth = 3.8f * density
    }
    for (i in 0..14) {
        val y = statusBarTopPx + (180f + i * 32f) * density
        canvas.drawLine(width * 0.10f, y, width * 0.92f, y + 24f * density, roadPaint)
    }
    for (j in 0..8) {
        val x = width * (0.16f + j * 0.095f)
        canvas.drawLine(x, statusBarTopPx + 140f * density, x - 34f * density, height * 0.72f, roadPaint)
    }
    // Diagonal Broadway / Houston arteries visible through crystal bottom meniscus
    canvas.drawLine(width * 0.12f, statusBarTopPx + 392f * density, width * 0.92f, statusBarTopPx + 448f * density, majorRoadPaint)
    canvas.drawLine(width * 0.56f, statusBarTopPx + 180f * density, width * 0.28f, height * 0.72f, majorRoadPaint)

    // Crisp neighborhood & street typography right behind the crystal lower meniscus and below
    val hoodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(106, 114, 124)
        textSize = 11.5f * density
        letterSpacing = 0.08f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    val streetLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(86, 94, 106)
        textSize = 9.5f * density
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    canvas.drawText("WEST VILLAGE", width * 0.17f, statusBarTopPx + 332f * density, hoodPaint)
    canvas.drawText("W HOUSTON ST", width * 0.15f, statusBarTopPx + 398f * density, streetLabelPaint)
    canvas.drawText("SOHO", width * 0.34f, statusBarTopPx + 432f * density, hoodPaint)
    canvas.drawText("MANHATTAN", width * 0.22f, statusBarTopPx + 478f * density, hoodPaint)
    canvas.drawText("LOWER EAST SIDE", width * 0.58f, statusBarTopPx + 462f * density, hoodPaint)
    canvas.drawText("FINANCIAL", width * 0.20f, statusBarTopPx + 566f * density, hoodPaint)

    // Green pin dot for Tompkins Square Park
    val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(34, 197, 94)
    }
    canvas.drawCircle(width * 0.73f, statusBarTopPx + 404f * density, 7f * density, pinPaint)

    return bmp
}

