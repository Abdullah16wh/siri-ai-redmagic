package com.liquidglass.gemini.ui

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.ChromeMuted
import com.example.ui.theme.IndigoTrack
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianVoid
import com.liquidglass.gemini.system.RenderPerfProfile
import com.example.ui.theme.PrismAmber
import com.example.ui.theme.PrismCyan
import com.example.ui.theme.PrismMagenta
import com.liquidglass.gemini.model.HapticPatternStyle
import com.liquidglass.gemini.model.VoiceAccent
import com.liquidglass.gemini.model.VoiceCustomizationConfig
import com.liquidglass.gemini.model.VoiceEqPreset
import com.liquidglass.gemini.model.VoicePreset
import com.liquidglass.gemini.model.VoicePresets
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private data class StarlightParticle(
    val baseAngle: Float,
    val radiusRatio: Float,
    val sizeDp: Float,
    val driftSpeed: Float,
    val phase: Float,
    val alpha: Float
)

@Composable
fun VoiceStudioScreen(
    config: VoiceCustomizationConfig,
    onSelectAccent: (VoiceAccent) -> Unit,
    onSelectVoiceIndex: (Int) -> Unit,
    onPaceChange: (Float) -> Unit,
    onExpressivityChange: (Float) -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit = {},
    onPitchChange: (Float) -> Unit = {},
    onResonanceChange: (Float) -> Unit = {},
    onSpatialSurround3dChange: (Boolean) -> Unit = {},
    onSelectEqPreset: (VoiceEqPreset) -> Unit = {},
    onUpdateEqBand: (Int, Float) -> Unit = { _, _ -> },
    onHapticSyncChange: (Boolean) -> Unit = {},
    onSelectHapticPattern: (HapticPatternStyle) -> Unit = {},
    onHapticIntensityChange: (Float) -> Unit = {},
    onPreviewHaptic: () -> Unit = {},
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onContinue)

    val context = LocalContext.current
    val selectedPreset = remember(config.voiceIndex) {
        VoicePresets.byIndex(config.voiceIndex)
    }

    var isTtsReady by remember { mutableStateOf(false) }
    var isSpeakingTts by remember { mutableStateOf(false) }
    var pulseTriggerCounter by remember { mutableIntStateOf(0) }
    var isManualPulseActive by remember { mutableStateOf(false) }
    var ttsInstance by remember { mutableStateOf<TextToSpeech?>(null) }

    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        engine = runCatching {
            TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isTtsReady = true
                }
            }
        }.getOrNull()
        engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                isSpeakingTts = true
            }

            override fun onDone(utteranceId: String?) {
                isSpeakingTts = false
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                isSpeakingTts = false
            }
        })
        ttsInstance = engine
        onDispose {
            runCatching {
                engine?.stop()
                engine?.shutdown()
            }
            ttsInstance = null
        }
    }

    LaunchedEffect(pulseTriggerCounter) {
        if (pulseTriggerCounter == 0) return@LaunchedEffect
        isManualPulseActive = true
        delay(2100L)
        isManualPulseActive = false
    }

    fun auditionVoice(targetConfig: VoiceCustomizationConfig) {
        pulseTriggerCounter += 1
        val tts = ttsInstance ?: return
        if (!isTtsReady) return
        val preset = VoicePresets.byIndex(targetConfig.voiceIndex)
        val locale = Locale.forLanguageTag(targetConfig.accent.bcp47Tag)
        val expressivenessPitch = preset.basePitch + (targetConfig.expressivity - 0.5f) * 0.20f
        val semitoneScale = 2.0.pow(targetConfig.pitchSemitones.toDouble() / 12.0).toFloat()
        val combinedPitch = (expressivenessPitch * semitoneScale).coerceIn(0.55f, 1.85f)
        runCatching {
            tts.language = locale
            tts.setSpeechRate((targetConfig.pace * targetConfig.playbackSpeed).coerceIn(0.50f, 2.00f))
            tts.setPitch(combinedPitch)
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 0.95f)
            }
            tts.speak(
                "Hi, I'm Gemini. Ready whenever you are.",
                TextToSpeech.QUEUE_FLUSH,
                params,
                "voice_audition_${System.currentTimeMillis()}"
            )
        }
    }

    val isOrbPulsing = isSpeakingTts || isManualPulseActive
    val orbEnergy by animateFloatAsState(
        targetValue = if (isOrbPulsing) 1.0f else 0.14f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 240f),
        label = "starlight_orb_energy"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        LiquidGlassAmbientCanvas(
            primaryTint = Color(selectedPreset.swatchArgb),
            accentTint = PrismCyan,
            animateTilt = true
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            ) {
                // Top Back Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val backDesc = stringResource(R.string.cd_voice_studio_back)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = backDesc,
                                onClick = onContinue
                            )
                            .testTag("voice_studio_back_button")
                            .semantics { contentDescription = backDesc },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .liquidGlassSurface(
                                    cornerRadius = 22.dp,
                                    elevated = true
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                // Starlight Voice Orb Hero
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(276.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .clickable { auditionVoice(config) }
                        .testTag("starlight_voice_orb"),
                    contentAlignment = Alignment.Center
                ) {
                    StarlightVoiceOrb(
                        accentTint = Color(selectedPreset.swatchArgb),
                        energy = orbEnergy,
                        expressivity = config.expressivity,
                        pace = (config.pace * config.playbackSpeed).coerceIn(0.50f, 2.10f),
                        pitchSemitones = config.pitchSemitones,
                        resonanceFreqHz = config.resonanceFreqHz,
                        spatialSurround3d = config.spatialSurround3d,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Voice Accent Header Row
                VoiceAccentRow(
                    selectedAccent = config.accent,
                    onSelectAccent = { accent ->
                        onSelectAccent(accent)
                        auditionVoice(config.copy(accent = accent))
                    }
                )

                Spacer(modifier = Modifier.height(18.dp))

                // 7 Colorful Voice Swatch Dots
                VoiceSwatchRow(
                    selectedIndex = config.voiceIndex,
                    onSelectVoice = { idx ->
                        onSelectVoiceIndex(idx)
                        auditionVoice(config.copy(voiceIndex = idx))
                    }
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Pace Capsule Slider
                VoiceCapsuleSlider(
                    label = stringResource(R.string.voice_pace_label),
                    value = ((config.pace - 0.65f) / (1.45f - 0.65f)).coerceIn(0f, 1f),
                    onValueChange = { fraction ->
                        val nextPace = (0.65f + fraction * (1.45f - 0.65f)).coerceIn(0.65f, 1.45f)
                        onPaceChange(nextPace)
                    },
                    onGestureFinished = {
                        auditionVoice(config)
                    },
                    testTagName = "slider_voice_pace"
                )

                Spacer(modifier = Modifier.height(18.dp))

                // Expressivity Capsule Slider
                VoiceCapsuleSlider(
                    label = stringResource(R.string.voice_expressivity_label),
                    value = config.expressivity.coerceIn(0f, 1f),
                    onValueChange = { fraction ->
                        onExpressivityChange(fraction.coerceIn(0f, 1f))
                    },
                    onGestureFinished = {
                        auditionVoice(config)
                    },
                    testTagName = "slider_voice_expressivity"
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Real-time Playback Speed Capsule Slider (0.50x .. 1.00x center .. 2.00x)
                VoiceCapsuleSlider(
                    label = stringResource(R.string.voice_playback_speed_label),
                    value = speedToFraction(config.playbackSpeed),
                    valueLabel = String.format(Locale.US, "%.2fx", config.playbackSpeed),
                    onValueChange = { fraction ->
                        onPlaybackSpeedChange(fractionToSpeed(fraction))
                    },
                    onGestureFinished = {
                        auditionVoice(config)
                    },
                    testTagName = "slider_voice_playback_speed"
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Real-time Pitch Capsule Slider (-6.0 .. +6.0 semitones)
                val pitchLabel = if (abs(config.pitchSemitones) < 0.08f) {
                    "0.0 st"
                } else {
                    String.format(Locale.US, "%+.1f st", config.pitchSemitones)
                }
                VoiceCapsuleSlider(
                    label = stringResource(R.string.voice_pitch_label),
                    value = ((config.pitchSemitones + 6.0f) / 12.0f).coerceIn(0f, 1f),
                    valueLabel = pitchLabel,
                    onValueChange = { fraction ->
                        val nextPitch = (-6.0f + fraction * 12.0f).coerceIn(-6.0f, 6.0f)
                        onPitchChange(nextPitch)
                    },
                    onGestureFinished = {
                        auditionVoice(config)
                    },
                    testTagName = "slider_voice_pitch"
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Real-time Resonance Frequency Capsule Slider (280 Hz .. 3600 Hz)
                VoiceCapsuleSlider(
                    label = stringResource(R.string.voice_resonance_label),
                    value = ((config.resonanceFreqHz - 280f) / (3600f - 280f)).coerceIn(0f, 1f),
                    valueLabel = "${config.resonanceFreqHz.roundToInt()} Hz",
                    onValueChange = { fraction ->
                        val nextResonance = (280f + fraction * (3600f - 280f)).coerceIn(280f, 3600f)
                        onResonanceChange(nextResonance)
                    },
                    onGestureFinished = {
                        auditionVoice(config)
                    },
                    testTagName = "slider_voice_resonance"
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Spatial 3D Surround Toggle Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .liquidGlassSurface(
                            cornerRadius = 20.dp,
                            tint = if (config.spatialSurround3d) AppleBlue else Color.Transparent,
                            elevated = config.spatialSurround3d
                        )
                        .clickable(role = Role.Switch) {
                            val next = !config.spatialSurround3d
                            onSpatialSurround3dChange(next)
                            auditionVoice(config.copy(spatialSurround3d = next))
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("row_voice_spatial_3d"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.voice_spatial_3d_label),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.voice_spatial_3d_subtitle),
                            fontSize = 12.sp,
                            color = ChromeMuted
                        )
                    }
                    Switch(
                        checked = config.spatialSurround3d,
                        onCheckedChange = { checked ->
                            onSpatialSurround3dChange(checked)
                            auditionVoice(config.copy(spatialSurround3d = checked))
                        },
                        modifier = Modifier.testTag("switch_voice_spatial_3d"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AppleBlue
                        )
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                GraphicEqualizerSelector(
                    selectedPreset = config.eqPreset,
                    bandGainsDb = config.eqBandGainsDb,
                    onSelectPreset = { preset ->
                        onSelectEqPreset(preset)
                        auditionVoice(config.copy(eqPreset = preset, eqBandGainsDb = preset.defaultGainsDb))
                    },
                    onBandGainChange = onUpdateEqBand,
                    onGestureFinished = { auditionVoice(config) },
                    testTagPrefix = "studio_eq"
                )

                Spacer(modifier = Modifier.height(18.dp))

                HapticSyncSelector(
                    hapticSyncEnabled = config.hapticSyncEnabled,
                    selectedPattern = config.hapticPattern,
                    hapticIntensity = config.hapticIntensity,
                    onToggleSync = onHapticSyncChange,
                    onSelectPattern = onSelectHapticPattern,
                    onIntensityChange = onHapticIntensityChange,
                    onPreviewHaptic = onPreviewHaptic,
                    testTagPrefix = "studio_haptic"
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Editorial Headline + Subtitle
                Text(
                    text = stringResource(R.string.voice_studio_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = stringResource(R.string.voice_studio_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    color = ChromeMuted
                )

                Spacer(modifier = Modifier.height(26.dp))

                // Crystal Liquid Glass Continue CTA
                LiquidGlassButton(
                    onClick = onContinue,
                    accentColor = null,
                    height = 54.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_studio_continue_button")
                ) {
                    Text(
                        text = stringResource(R.string.voice_studio_continue),
                        fontSize = 17.sp,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun StarlightVoiceOrb(
    accentTint: Color,
    energy: Float,
    expressivity: Float,
    pace: Float,
    pitchSemitones: Float,
    resonanceFreqHz: Float,
    spatialSurround3d: Boolean,
    modifier: Modifier = Modifier
) {
    val spatialPresence by animateFloatAsState(
        targetValue = if (spatialSurround3d) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "spatial_3d_presence"
    )
    val isStarlightActive = energy > 0.25f
    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isStarlightActive) {
        if (!RenderPerfProfile.shouldRunContinuousClock(isStarlightActive)) return@LaunchedEffect
        var startNanos = 0L
        var lastAdvanceNanos = 0L
        while (true) {
            val delayMs = RenderPerfProfile.frameDelayMillis(isStarlightActive)
            if (delayMs > 0L) delay(delayMs)
            withFrameNanos { frameNanos ->
                if (startNanos == 0L) startNanos = frameNanos
                if (RenderPerfProfile.shouldAdvanceFrame(lastAdvanceNanos, frameNanos, isActivelyAnimating = isStarlightActive)) {
                    lastAdvanceNanos = frameNanos
                    timeSec = (frameNanos - startNanos) / 1_000_000_000f
                }
            }
        }
    }

    val particles = remember {
        List(86) { idx ->
            val golden = (idx * 2.3999632f) % (2f * PI.toFloat())
            val pseudo = ((idx * 37 + 13) % 100) / 100f
            val pseudoB = ((idx * 73 + 29) % 100) / 100f
            StarlightParticle(
                baseAngle = golden,
                radiusRatio = 0.28f + pseudo * 0.68f,
                sizeDp = 0.7f + pseudoB * 1.1f,
                driftSpeed = 0.08f + pseudo * 0.14f,
                phase = pseudoB * 6.283f,
                alpha = 0.12f + (1f - pseudo) * 0.34f
            )
        }
    }

    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val center = Offset(cx, cy)
        val minDim = size.minDimension
        val pitchShiftNorm = (pitchSemitones / 6.0f).coerceIn(-1f, 1f)
        val resonanceNorm = ((resonanceFreqHz - 280f) / (3600f - 280f)).coerceIn(0f, 1f)
        val coreR = minDim * (0.145f + energy * 0.014f * sin(timeSec * (4.2f * pace)))
        val speedFactor = 0.65f + pace * 0.55f + energy * 0.8f + resonanceNorm * 0.35f
        val lobeStrength = (0.045f + expressivity * 0.032f + energy * 0.038f + abs(pitchShiftNorm) * 0.012f)

        // 1. Soft atmospheric dark-to-silver halo glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.24f + energy * 0.14f),
                    accentTint.copy(alpha = 0.11f + energy * 0.08f + spatialPresence * 0.06f),
                    Color.White.copy(alpha = 0.04f),
                    Color.Transparent
                ),
                center = center,
                radius = minDim * (0.48f + spatialPresence * 0.06f)
            ),
            radius = minDim * (0.48f + spatialPresence * 0.06f),
            center = center
        )

        // Optional Spatial 3D Surround outer orbital wave field
        if (spatialPresence > 0.01f) {
            val orbitR = minDim * (0.445f + 0.028f * spatialPresence)
            val orbitRot = timeSec * (0.45f * speedFactor)
            val steps = 120
            val orbitPath = Path()
            for (s in 0..steps) {
                val theta = (s.toFloat() / steps) * (2f * PI.toFloat())
                val wobble = sin(3f * theta - orbitRot) * 0.035f + cos(5f * theta + orbitRot) * 0.02f
                val rx = orbitR * (1.14f + wobble)
                val ry = orbitR * (0.86f - wobble)
                val px = cx + cos(theta) * rx
                val py = cy + sin(theta) * ry
                if (s == 0) orbitPath.moveTo(px, py) else orbitPath.lineTo(px, py)
            }
            orbitPath.close()
            drawPath(
                path = orbitPath,
                brush = Brush.sweepGradient(
                    colors = listOf(
                        PrismCyan.copy(alpha = 0.36f * spatialPresence),
                        accentTint.copy(alpha = 0.28f * spatialPresence),
                        IndigoTrack.copy(alpha = 0.36f * spatialPresence),
                        PrismCyan.copy(alpha = 0.36f * spatialPresence)
                    ),
                    center = center
                ),
                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // 2. Two concentric 6-lobed undulating harmonic wave rings (matching the reference photo)
        for (ringIdx in 0..1) {
            val baseRingR = if (ringIdx == 0) {
                minDim * (0.315f + energy * 0.024f * sin(timeSec * 3.1f))
            } else {
                minDim * (0.425f + energy * 0.030f * cos(timeSec * 2.4f))
            }
            val dir = if (ringIdx == 0) 1f else -1f
            val rot = timeSec * (0.28f * speedFactor) * dir + ringIdx * 0.52f
            val steps = 144
            val wavePath = Path()
            for (s in 0..steps) {
                val theta = (s.toFloat() / steps) * (2f * PI.toFloat())
                val primaryWave = sin(6f * theta + rot)
                val harmonicRipple = sin(12f * theta - rot * 1.4f) * (0.22f + energy * 0.18f)
                val r = baseRingR * (1f + lobeStrength * primaryWave + lobeStrength * 0.35f * harmonicRipple)
                val px = cx + cos(theta) * r
                val py = cy + sin(theta) * r
                if (s == 0) wavePath.moveTo(px, py) else wavePath.lineTo(px, py)
            }
            wavePath.close()

            val ringAlpha = if (ringIdx == 0) 0.16f + energy * 0.12f else 0.09f + energy * 0.08f
            drawPath(
                path = wavePath,
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = ringAlpha * 0.30f),
                        accentTint.copy(alpha = ringAlpha * 0.18f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRingR * 1.18f
                )
            )
            drawPath(
                path = wavePath,
                color = Color.White.copy(alpha = ringAlpha),
                style = Stroke(width = (1.15f - ringIdx * 0.25f).dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // 3. Drifting fine starlight particles within the harmonic field
        val maxParticleR = minDim * 0.45f
        particles.forEach { p ->
            val a = p.baseAngle + timeSec * p.driftSpeed * 0.35f
            val radialOsc = p.radiusRatio + 0.025f * sin(timeSec * 1.4f + p.phase)
            val dist = (coreR * 1.35f) + (maxParticleR - coreR * 1.35f) * radialOsc.coerceIn(0f, 1f)
            val fade = (1f - radialOsc).coerceIn(0.15f, 1f)
            val twinkle = 0.65f + 0.35f * sin(timeSec * 2.2f + p.phase)
            drawCircle(
                color = Color.White.copy(alpha = (p.alpha * fade * twinkle * (0.85f + energy * 0.35f)).coerceIn(0f, 0.7f)),
                radius = p.sizeDp.dp.toPx(),
                center = Offset(cx + cos(a) * dist, cy + sin(a) * dist)
            )
        }

        // 4. Chromatic prism outer bloom rim around the incandescent white sphere
        val prismColors = listOf(
            PrismCyan.copy(alpha = 0.62f),
            IndigoTrack.copy(alpha = 0.68f),
            PrismMagenta.copy(alpha = 0.58f),
            PrismAmber.copy(alpha = 0.54f),
            accentTint.copy(alpha = 0.70f),
            PrismCyan.copy(alpha = 0.62f)
        )
        drawCircle(
            brush = Brush.sweepGradient(colors = prismColors, center = center),
            radius = coreR * 1.11f,
            center = center,
            alpha = 0.68f + energy * 0.28f
        )

        // Subtle soft chromatic blur halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White,
                    Color.White.copy(alpha = 0.96f),
                    accentTint.copy(alpha = 0.48f),
                    PrismCyan.copy(alpha = 0.18f),
                    Color.Transparent
                ),
                center = center,
                radius = coreR * 1.36f
            ),
            radius = coreR * 1.36f,
            center = center
        )

        // 5. Incandescent luminous white core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White,
                    Color.White,
                    Color(0xFFF3F6FF)
                ),
                center = Offset(cx - coreR * 0.18f, cy - coreR * 0.18f),
                radius = coreR
            ),
            radius = coreR,
            center = center
        )
    }
}

@Composable
private fun VoiceAccentRow(
    selectedAccent: VoiceAccent,
    onSelectAccent: (VoiceAccent) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringResource(R.string.voice_label),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = ChromeMuted
        )

        Box(
            modifier = Modifier.height(48.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Row(
                modifier = Modifier
                    .height(44.dp)
                    .clip(RoundedCornerShape(50))
                    .liquidGlassSurface(
                        cornerRadius = 50.dp,
                        elevated = true
                    )
                    .clickable { expanded = true }
                    .padding(horizontal = 16.dp)
                    .testTag("voice_accent_selector"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = selectedAccent.displayName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                Icon(
                    imageVector = Icons.Rounded.UnfoldMore,
                    contentDescription = "Choose voice accent",
                    tint = ChromeMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(ObsidianCardElevated)
            ) {
                VoiceAccent.entries.forEach { accent ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = accent.displayName,
                                color = if (accent == selectedAccent) AppleBlue else Color.White,
                                fontWeight = if (accent == selectedAccent) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelectAccent(accent)
                        },
                        modifier = Modifier.testTag("voice_accent_option_${accent.name.lowercase(Locale.US)}")
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceSwatchRow(
    selectedIndex: Int,
    onSelectVoice: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        VoicePresets.all.forEach { preset ->
            VoicePresetDot(
                preset = preset,
                selected = preset.index == selectedIndex,
                onClick = { onSelectVoice(preset.index) }
            )
        }
    }
}

@Composable
private fun VoicePresetDot(
    preset: VoicePreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val swatchColor = Color(preset.swatchArgb)
    val outerRingSize by animateDpAsState(
        targetValue = if (selected) 40.dp else 32.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "voice_dot_ring"
    )
    val innerDotSize by animateDpAsState(
        targetValue = if (selected) 31.dp else 30.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "voice_dot_inner"
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                role = Role.RadioButton,
                onClick = onClick
            )
            .testTag("voice_dot_${preset.index}")
            .semantics { contentDescription = "Voice ${preset.index}: ${preset.label}" },
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(outerRingSize)
                    .clip(CircleShape)
                    .border(2.dp, swatchColor, CircleShape)
                    .padding(3.dp)
                    .background(ObsidianVoid, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(innerDotSize)
                        .clip(CircleShape)
                        .background(swatchColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = preset.index.toString(),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0A0A0C)
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .size(innerDotSize)
                    .clip(CircleShape)
                    .background(swatchColor)
            )
        }
    }
}

@Composable
fun VoiceCapsuleSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    onGestureFinished: () -> Unit = {},
    testTagName: String,
    valueLabel: String? = null
) {
    val clamped = value.coerceIn(0f, 1f)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = ChromeMuted
            )
            if (valueLabel != null) {
                Text(
                    text = valueLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = ChromeMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag(testTagName)
                .pointerInput(onValueChange, onGestureFinished) {
                    detectTapGestures { offset ->
                        val next = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onValueChange(next)
                        onGestureFinished()
                    }
                }
                .pointerInput(onValueChange, onGestureFinished) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val next = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            onValueChange(next)
                        },
                        onDragEnd = { onGestureFinished() },
                        onDragCancel = { onGestureFinished() }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            val density = LocalDensity.current
            val thumbWidth = 30.dp
            val thumbHeight = 19.dp
            val maxWidthPx = with(density) { maxWidth.toPx() }
            val thumbWidthPx = with(density) { thumbWidth.toPx() }
            val usablePx = (maxWidthPx - thumbWidthPx).coerceAtLeast(1f)
            val thumbX = (usablePx * clamped).roundToInt()

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
            ) {
                val trackH = 6.dp.toPx()
                val topY = (size.height - trackH) * 0.5f
                val corner = CornerRadius(trackH * 0.5f, trackH * 0.5f)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0A0C12).copy(alpha = 0.92f),
                            Color(0xFF181C26).copy(alpha = 0.80f)
                        )
                    ),
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, trackH),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, trackH),
                    cornerRadius = corner,
                    style = Stroke(width = 0.8.dp.toPx())
                )

                val fillWidth = (thumbWidthPx * 0.5f + usablePx * clamped).coerceIn(trackH, size.width)
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(IndigoTrack, AppleBlue, PrismCyan)
                    ),
                    topLeft = Offset(0f, topY),
                    size = Size(fillWidth, trackH),
                    cornerRadius = corner
                )
                // Glossy top specular edge inside the active optical channel
                drawLine(
                    color = Color.White.copy(alpha = 0.34f),
                    start = Offset(trackH * 0.5f, topY + 1.dp.toPx()),
                    end = Offset((fillWidth - trackH * 0.5f).coerceAtLeast(trackH * 0.5f), topY + 1.dp.toPx()),
                    strokeWidth = 0.8.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Subtle anchor dots along track
                val stops = listOf(0.05f, 0.5f, 0.95f)
                stops.forEach { stop ->
                    drawCircle(
                        color = Color.White.copy(alpha = 0.16f),
                        radius = 1.1.dp.toPx(),
                        center = Offset(size.width * stop, size.height * 0.5f + 9.dp.toPx())
                    )
                }
            }

            // Refractive Liquid Glass Capsule Thumb
            Box(
                modifier = Modifier
                    .offset { IntOffset(x = thumbX, y = 0) }
                    .width(thumbWidth)
                    .height(thumbHeight)
                    .shadow(6.dp, RoundedCornerShape(50), ambientColor = PrismCyan, spotColor = AppleBlue)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.96f),
                            0.48f to Color(0xFFE7EFFC).copy(alpha = 0.84f),
                            1.0f to Color(0xFFC8D7EC).copy(alpha = 0.78f)
                        )
                    )
                    .border(
                        width = 0.9.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White,
                                PrismCyan.copy(alpha = 0.45f),
                                Color.White.copy(alpha = 0.65f)
                            )
                        ),
                        shape = RoundedCornerShape(50)
                    )
            )
        }
    }
}

fun speedToFraction(speed: Float): Float {
    val s = speed.coerceIn(0.50f, 2.00f)
    return if (s <= 1.00f) {
        ((s - 0.50f) / 0.50f) * 0.50f
    } else {
        0.50f + ((s - 1.00f) / 1.00f) * 0.50f
    }.coerceIn(0f, 1f)
}

fun fractionToSpeed(fraction: Float): Float {
    val f = fraction.coerceIn(0f, 1f)
    val raw = if (f <= 0.50f) {
        0.50f + (f / 0.50f) * 0.50f
    } else {
        1.00f + ((f - 0.50f) / 0.50f) * 1.00f
    }
    return if (abs(raw - 1.00f) < 0.025f) 1.00f else raw.coerceIn(0.50f, 2.00f)
}
