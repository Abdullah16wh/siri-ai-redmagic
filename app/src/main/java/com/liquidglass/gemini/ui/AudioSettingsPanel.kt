package com.liquidglass.gemini.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.ChromeMuted
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.IndigoTrack
import com.example.ui.theme.PrismCyan
import com.liquidglass.gemini.model.OverlayGeometryConfig
import com.liquidglass.gemini.model.VoiceCustomizationConfig
import java.util.Locale
import kotlin.math.abs

private data class AudioOpticsPreset(
    val id: String,
    val label: String,
    val pitchSemitones: Float,
    val speechSpeed: Float,
    val refractionMultiplier: Float,
    val audioRefractionMultiplier: Float
)

private val AUDIO_OPTICS_PRESETS = listOf(
    AudioOpticsPreset("balanced", "Balanced", 0.0f, 1.00f, 1.00f, 1.00f),
    AudioOpticsPreset("deep_prism", "Deep Prism", -2.0f, 0.92f, 1.65f, 1.80f),
    AudioOpticsPreset("rapid_crisp", "Rapid Crisp", 1.5f, 1.35f, 1.25f, 1.40f),
    AudioOpticsPreset("hyper_glass", "Hyper Glass", 0.5f, 1.10f, 2.15f, 2.25f)
)

/**
 * Real-Time Liquid Glass Audio & AGSL Refraction Settings Panel.
 *
 * Adjusts Gemini Live voice pitch (`-6.0 .. +6.0 st`), WSOLA speech speed (`0.50x .. 2.00x`),
 * master AGSL optical refraction multiplier (`0.00x .. 2.50x`), and voice-driven AGSL
 * refraction multiplier (`0.00x .. 2.50x`) with zero-latency live updates.
 */
@Composable
fun AudioSettingsPanel(
    voiceConfig: VoiceCustomizationConfig,
    geometry: OverlayGeometryConfig,
    onPitchChange: (Float) -> Unit,
    onSpeechSpeedChange: (Float) -> Unit,
    onRefractionIntensityChange: (Float) -> Unit,
    onAudioRefractionMultiplierChange: (Float) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    isVoicePulsing: Boolean = false,
    onToggleVoicePulse: (() -> Unit)? = null,
    useWellContainer: Boolean = false,
    testTagPrefix: String = "audio_settings"
) {
    val pitchLabel = if (abs(voiceConfig.pitchSemitones) < 0.08f) {
        "0.0 st"
    } else {
        String.format(Locale.US, "%+.1f st", voiceConfig.pitchSemitones)
    }

    val isModified = abs(voiceConfig.pitchSemitones) > 0.08f ||
        abs(voiceConfig.playbackSpeed - 1.00f) > 0.02f ||
        abs(geometry.refractionIntensity - 1.00f) > 0.02f ||
        abs(geometry.audioRefractionMultiplier - 1.00f) > 0.02f

    val bodyContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .liquidGlassSurface(
                            cornerRadius = 17.dp,
                            tint = PrismCyan,
                            elevated = true
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.audio_settings_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = if (useWellContainer) 14.sp else 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.audio_settings_subtitle),
                        fontSize = 11.5.sp,
                        color = ChromeMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (onToggleVoicePulse != null) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .liquidGlassSurface(
                                cornerRadius = 50.dp,
                                tint = if (isVoicePulsing) IndigoTrack else AppleBlue,
                                elevated = true
                            )
                            .clickable(
                                role = Role.Button,
                                onClick = onToggleVoicePulse
                            )
                            .padding(horizontal = 13.dp)
                            .testTag("${testTagPrefix}_pulse_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isVoicePulsing) "Stop" else "Pulse",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }

                IconButton(
                    onClick = onReset,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .liquidGlassSurface(
                            cornerRadius = 24.dp,
                            tint = if (isModified) AppleBlue else Color.Transparent,
                            elevated = false,
                            rimStrength = 0.85f
                        )
                        .testTag("${testTagPrefix}_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.audio_settings_reset),
                        tint = if (isModified) Color.White else ChromeMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Quick 1-Tap Audio & Refraction Presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .liquidGlassWell(cornerRadius = 50.dp)
                .horizontalScroll(rememberScrollState())
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AUDIO_OPTICS_PRESETS.forEach { preset ->
                val isSelected = abs(voiceConfig.pitchSemitones - preset.pitchSemitones) < 0.12f &&
                    abs(voiceConfig.playbackSpeed - preset.speechSpeed) < 0.04f &&
                    abs(geometry.refractionIntensity - preset.refractionMultiplier) < 0.05f &&
                    abs(geometry.audioRefractionMultiplier - preset.audioRefractionMultiplier) < 0.05f
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .then(
                            if (isSelected) {
                                Modifier.liquidGlassSurface(
                                    cornerRadius = 50.dp,
                                    tint = PrismCyan,
                                    elevated = true
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clickable(role = Role.Button) {
                            onPitchChange(preset.pitchSemitones)
                            onSpeechSpeedChange(preset.speechSpeed)
                            onRefractionIntensityChange(preset.refractionMultiplier)
                            onAudioRefractionMultiplierChange(preset.audioRefractionMultiplier)
                        }
                        .padding(horizontal = 13.dp)
                        .testTag("${testTagPrefix}_preset_${preset.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = preset.label,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) Color.White else ChromeMuted,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 1. Gemini Live Voice Pitch (-6.0 .. +6.0 semitones)
        VoiceCapsuleSlider(
            label = stringResource(R.string.voice_pitch_label),
            value = ((voiceConfig.pitchSemitones + 6.0f) / 12.0f).coerceIn(0f, 1f),
            valueLabel = pitchLabel,
            onValueChange = { fraction ->
                val rawPitch = (-6.0f + fraction * 12.0f).coerceIn(-6.0f, 6.0f)
                val snappedPitch = if (abs(rawPitch) < 0.16f) 0.0f else rawPitch
                onPitchChange(snappedPitch)
            },
            testTagName = "${testTagPrefix}_pitch_slider"
        )

        Spacer(modifier = Modifier.height(8.dp))

        // 2. Gemini Live Speech Speed (0.50x .. 2.00x with center detent at 1.00x)
        VoiceCapsuleSlider(
            label = stringResource(R.string.voice_speed_label),
            value = speedToFraction(voiceConfig.playbackSpeed),
            valueLabel = String.format(Locale.US, "%.2fx", voiceConfig.playbackSpeed),
            onValueChange = { fraction ->
                onSpeechSpeedChange(fractionToSpeed(fraction))
            },
            testTagName = "${testTagPrefix}_speed_slider"
        )

        Spacer(modifier = Modifier.height(8.dp))

        // 3. Master AGSL Refraction Intensity Multiplier (0.00x .. 2.50x)
        VoiceCapsuleSlider(
            label = stringResource(R.string.slider_refraction_intensity),
            value = (geometry.refractionIntensity / 2.50f).coerceIn(0f, 1f),
            valueLabel = String.format(Locale.US, "%.2fx", geometry.refractionIntensity),
            onValueChange = { fraction ->
                onRefractionIntensityChange((fraction * 2.50f).coerceIn(0f, 2.50f))
            },
            testTagName = "${testTagPrefix}_refraction_multiplier_slider"
        )

        Spacer(modifier = Modifier.height(8.dp))

        // 4. Audio-Reactive AGSL Refraction Multiplier (0.00x .. 2.50x)
        VoiceCapsuleSlider(
            label = stringResource(R.string.slider_audio_refraction_multiplier),
            value = (geometry.audioRefractionMultiplier / 2.50f).coerceIn(0f, 1f),
            valueLabel = String.format(Locale.US, "%.2fx", geometry.audioRefractionMultiplier),
            onValueChange = { fraction ->
                onAudioRefractionMultiplierChange((fraction * 2.50f).coerceIn(0f, 2.50f))
            },
            testTagName = "${testTagPrefix}_audio_refraction_slider"
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .liquidGlassWell(cornerRadius = 14.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = PrismCyan,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Live IOR ${String.format(Locale.US, "%.2f", geometry.refractionIndex)} · DSP Active",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = ChromeSilver
                )
            }
            Text(
                text = String.format(
                    Locale.US,
                    "%s · %.2fx",
                    pitchLabel,
                    voiceConfig.playbackSpeed
                ),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = PrismCyan
            )
        }
    }

    if (useWellContainer) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp)
                .clip(RoundedCornerShape(20.dp))
                .liquidGlassWell(cornerRadius = 20.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("${testTagPrefix}_panel"),
            content = { bodyContent() }
        )
    } else {
        LiquidGlassPanel(
            modifier = modifier.testTag("${testTagPrefix}_panel"),
            cornerRadius = 26.dp,
            tint = PrismCyan,
            elevated = true,
            contentPadding = 18.dp,
            content = { bodyContent() }
        )
    }
}
