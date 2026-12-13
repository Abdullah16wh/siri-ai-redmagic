package com.liquidglass.gemini.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.ChromeMuted
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.IndigoTrack
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PrismCyan
import com.example.ui.theme.PrismMagenta
import com.liquidglass.gemini.model.HapticPatternStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Tactile feedback configurator synchronized with the Siri oval orb and live harmonic waves.
 */
@Composable
fun HapticSyncSelector(
    hapticSyncEnabled: Boolean,
    selectedPattern: HapticPatternStyle,
    hapticIntensity: Float,
    onToggleSync: (Boolean) -> Unit,
    onSelectPattern: (HapticPatternStyle) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onPreviewHaptic: () -> Unit,
    testTagPrefix: String = "haptic",
    modifier: Modifier = Modifier
) {
    val isEngaged = hapticSyncEnabled && selectedPattern != HapticPatternStyle.OFF
    val clampedIntensity = hapticIntensity.coerceIn(0.15f, 1.00f)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(20.dp))
                .liquidGlassSurface(
                    cornerRadius = 20.dp,
                    tint = if (isEngaged) AppleBlue else Color.Transparent,
                    elevated = isEngaged
                )
                .clickable(role = Role.Switch) {
                    onToggleSync(!hapticSyncEnabled)
                }
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("${testTagPrefix}_row_sync"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.voice_haptic_sync_label),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.voice_haptic_sync_subtitle),
                    fontSize = 12.sp,
                    color = ChromeMuted
                )
            }
            Switch(
                checked = isEngaged,
                onCheckedChange = onToggleSync,
                modifier = Modifier.testTag("${testTagPrefix}_switch_sync"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = AppleBlue
                )
            )
        }

        AnimatedVisibility(
            visible = isEngaged,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.voice_haptic_pattern_label),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = ChromeMuted
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(
                                role = Role.Button,
                                onClick = onPreviewHaptic
                            )
                            .padding(horizontal = 10.dp)
                            .testTag("${testTagPrefix}_test_pulse_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.voice_haptic_test_button),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HapticPatternStyle.selectableStyles.forEach { style ->
                        val isSelected = style == selectedPattern
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable(role = Role.RadioButton) { onSelectPattern(style) }
                                .testTag("${testTagPrefix}_style_${style.name.lowercase(Locale.US)}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(50))
                                    .then(
                                        if (isSelected) {
                                            Modifier.liquidGlassSurface(
                                                cornerRadius = 50.dp,
                                                tint = Color.Transparent,
                                                elevated = true
                                            )
                                        } else {
                                            Modifier.liquidGlassWell(cornerRadius = 50.dp)
                                        }
                                    )
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = style.displayName,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else ChromeSilver,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                HapticCadenceStrip(
                    pattern = selectedPattern,
                    intensity = clampedIntensity
                )

                Spacer(modifier = Modifier.height(10.dp))

                VoiceCapsuleSlider(
                    label = stringResource(R.string.voice_haptic_intensity_label),
                    value = ((clampedIntensity - 0.15f) / (1.00f - 0.15f)).coerceIn(0f, 1f),
                    valueLabel = "${(clampedIntensity * 100f).roundToInt()}%",
                    onValueChange = { fraction ->
                        val next = (0.15f + fraction * (1.00f - 0.15f)).coerceIn(0.15f, 1.00f)
                        onIntensityChange(next)
                    },
                    onGestureFinished = onPreviewHaptic,
                    testTagName = "${testTagPrefix}_intensity_slider"
                )
            }
        }
    }
}

@Composable
private fun HapticCadenceStrip(
    pattern: HapticPatternStyle,
    intensity: Float
) {
    val envelope = remember(pattern) {
        when (pattern) {
            HapticPatternStyle.ORB_HARMONIC -> listOf(
                0.35f, 0.72f, 0.95f, 0.60f, 0.28f, 0.55f, 0.88f, 1.00f,
                0.68f, 0.34f, 0.48f, 0.84f, 0.92f, 0.52f, 0.25f, 0.64f
            )
            HapticPatternStyle.LIQUID_PULSE -> listOf(
                0.22f, 0.48f, 0.86f, 0.96f, 0.62f, 0.28f, 0.14f, 0.14f,
                0.32f, 0.66f, 0.98f, 0.84f, 0.46f, 0.20f, 0.14f, 0.18f
            )
            HapticPatternStyle.CRYSTAL_CADENCE -> listOf(
                0.95f, 0.18f, 0.82f, 0.18f, 1.00f, 0.18f, 0.76f, 0.18f,
                0.92f, 0.18f, 0.86f, 0.18f, 1.00f, 0.18f, 0.72f, 0.18f
            )
            HapticPatternStyle.OFF -> List(16) { 0.12f }
        }
    }

    val animatedScale by animateFloatAsState(
        targetValue = intensity,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "haptic_strip_intensity"
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(12.dp))
            .liquidGlassWell(cornerRadius = 12.dp)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        val count = envelope.size
        val barSpacing = size.width / count.toFloat()
        val barWidth = (barSpacing * 0.44f).coerceIn(2.dp.toPx(), 5.dp.toPx())
        val centerY = size.height * 0.5f
        val barBrush = Brush.horizontalGradient(
            colors = listOf(IndigoTrack, PrismCyan, PrismMagenta)
        )

        for (i in 0 until count) {
            val hRatio = (envelope[i] * (0.35f + 0.65f * animatedScale)).coerceIn(0.14f, 1.0f)
            val barH = (size.height * hRatio).coerceAtLeast(3.dp.toPx())
            val x = i * barSpacing + (barSpacing - barWidth) * 0.5f
            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(x, centerY - barH * 0.5f),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f),
                alpha = 0.45f + 0.50f * hRatio
            )
        }
    }
}
