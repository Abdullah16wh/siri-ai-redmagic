package com.liquidglass.gemini.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.ChromeMuted
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.IndigoTrack
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PrismCyan
import com.liquidglass.gemini.model.VoiceEqPreset
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive 5-band graphical frequency equalizer preset selector for Gemini Live voice output.
 *
 * Displays horizontal preset chips (`Flat`, `Bass Boost`, `Vocal Clarity`, `Cinematic`, `Warm Studio`,
 * and `Custom` when tweaked) above a draggable spline frequency-response curve covering
 * `120 Hz`, `380 Hz`, `1 kHz`, `2.8 kHz`, and `6.5 kHz`.
 */
@Composable
fun GraphicEqualizerSelector(
    selectedPreset: VoiceEqPreset,
    bandGainsDb: List<Float>,
    onSelectPreset: (VoiceEqPreset) -> Unit,
    onBandGainChange: (Int, Float) -> Unit,
    onGestureFinished: () -> Unit = {},
    testTagPrefix: String = "eq",
    modifier: Modifier = Modifier
) {
    var activeBandIndex by remember { mutableIntStateOf(-1) }
    val normalizedBands = remember(bandGainsDb) {
        List(5) { idx -> (bandGainsDb.getOrNull(idx) ?: 0f).coerceIn(-8.0f, 8.0f) }
    }

    val animatedBand0 by animateFloatAsState(
        targetValue = normalizedBands[0],
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "eq_band_0"
    )
    val animatedBand1 by animateFloatAsState(
        targetValue = normalizedBands[1],
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "eq_band_1"
    )
    val animatedBand2 by animateFloatAsState(
        targetValue = normalizedBands[2],
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "eq_band_2"
    )
    val animatedBand3 by animateFloatAsState(
        targetValue = normalizedBands[3],
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "eq_band_3"
    )
    val animatedBand4 by animateFloatAsState(
        targetValue = normalizedBands[4],
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "eq_band_4"
    )

    val animatedGains = listOf(animatedBand0, animatedBand1, animatedBand2, animatedBand3, animatedBand4)
    val latestOnBandGainChange by rememberUpdatedState(onBandGainChange)
    val latestOnGestureFinished by rememberUpdatedState(onGestureFinished)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.voice_eq_label),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = ChromeMuted
            )
            val statusBadge = if (activeBandIndex in 0..4) {
                val freq = VoiceEqPreset.BAND_SHORT_LABELS[activeBandIndex]
                val db = normalizedBands[activeBandIndex]
                val sign = if (db >= 0f) "+" else ""
                "$freq · $sign${String.format(Locale.US, "%.1f", db)} dB"
            } else {
                selectedPreset.displayName
            }
            Text(
                text = statusBadge,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (selectedPreset == VoiceEqPreset.FLAT && activeBandIndex < 0) {
                    ChromeMuted
                } else {
                    PrismCyan
                }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Scrollable EQ Preset Pills
        val visiblePresets = remember(selectedPreset) {
            if (selectedPreset == VoiceEqPreset.CUSTOM) {
                VoiceEqPreset.selectablePresets
            } else {
                VoiceEqPreset.selectablePresets.filter { it != VoiceEqPreset.CUSTOM }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            visiblePresets.forEach { preset ->
                val isSelected = preset == selectedPreset
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelectPreset(preset) }
                        .testTag("${testTagPrefix}_preset_${preset.name.lowercase(Locale.US)}"),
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
                            text = preset.displayName,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) Color.White else ChromeSilver,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Interactive Graphical 5-Band Frequency Response Canvas
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .liquidGlassSurface(
                    cornerRadius = 20.dp,
                    elevated = false,
                    rimStrength = 0.85f
                )
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .testTag("${testTagPrefix}_frequency_canvas")
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val colWidth = size.width.toFloat() / 5f
                            val band = (offset.x / colWidth).toInt().coerceIn(0, 4)
                            val gainDb = yToDb(offset.y, size.height.toFloat())
                            activeBandIndex = band
                            latestOnBandGainChange(band, gainDb)
                            latestOnGestureFinished()
                            activeBandIndex = -1
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val colWidth = size.width.toFloat() / 5f
                                activeBandIndex = (start.x / colWidth).toInt().coerceIn(0, 4)
                                val gainDb = yToDb(start.y, size.height.toFloat())
                                latestOnBandGainChange(activeBandIndex, gainDb)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val colWidth = size.width.toFloat() / 5f
                                val band = if (activeBandIndex in 0..4) {
                                    activeBandIndex
                                } else {
                                    (change.position.x / colWidth).toInt().coerceIn(0, 4)
                                }
                                activeBandIndex = band
                                val gainDb = yToDb(change.position.y, size.height.toFloat())
                                latestOnBandGainChange(band, gainDb)
                            },
                            onDragEnd = {
                                activeBandIndex = -1
                                latestOnGestureFinished()
                            },
                            onDragCancel = {
                                activeBandIndex = -1
                            }
                        )
                    }
            ) {
                val w = size.width
                val h = size.height
                val topPad = 12.dp.toPx()
                val bottomPad = 12.dp.toPx()
                val usableH = (h - topPad - bottomPad).coerceAtLeast(24f)
                val zeroY = topPad + usableH * 0.5f

                // Dashed 0 dB center reference line
                drawLine(
                    color = Color.White.copy(alpha = 0.14f),
                    start = Offset(0f, zeroY),
                    end = Offset(w, zeroY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                )

                val colWidth = w / 5f
                val points = animatedGains.mapIndexed { idx, gainDb ->
                    val x = colWidth * (idx + 0.5f)
                    val norm = ((8.0f - gainDb) / 16.0f).coerceIn(0f, 1f)
                    val y = topPad + norm * usableH
                    Offset(x, y)
                }

                // Vertical capsule tracks and active gain fills per band
                points.forEachIndexed { idx, pt ->
                    val trackWidth = 4.dp.toPx()
                    val xLeft = pt.x - trackWidth * 0.5f
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.08f),
                        topLeft = Offset(xLeft, topPad),
                        size = Size(trackWidth, usableH),
                        cornerRadius = CornerRadius(trackWidth * 0.5f, trackWidth * 0.5f)
                    )

                    val fillTop = minOf(pt.y, zeroY)
                    val fillH = kotlin.math.abs(pt.y - zeroY).coerceAtLeast(2.dp.toPx())
                    val isPositive = animatedGains[idx] >= 0f
                    drawRoundRect(
                        color = if (isPositive) IndigoTrack.copy(alpha = 0.85f) else PrismCyan.copy(alpha = 0.65f),
                        topLeft = Offset(xLeft, fillTop),
                        size = Size(trackWidth, fillH),
                        cornerRadius = CornerRadius(trackWidth * 0.5f, trackWidth * 0.5f)
                    )
                }

                // Smooth Catmull-style cubic bezier curve connecting the 5 frequency points
                if (points.size == 5) {
                    val curvePath = Path().apply {
                        moveTo(0f, points.first().y)
                        lineTo(points.first().x, points.first().y)
                        for (i in 0 until points.lastIndex) {
                            val p0 = points[i]
                            val p1 = points[i + 1]
                            val midX = (p0.x + p1.x) * 0.5f
                            cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                        }
                        lineTo(w, points.last().y)
                    }

                    val fillPath = Path().apply {
                        addPath(curvePath)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                IndigoTrack.copy(alpha = 0.34f),
                                PrismCyan.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            startY = topPad,
                            endY = h
                        )
                    )

                    drawPath(
                        path = curvePath,
                        brush = Brush.horizontalGradient(
                            colors = listOf(IndigoTrack, AppleBlue, PrismCyan)
                        ),
                        style = Stroke(
                            width = 2.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // Band handle nodes
                points.forEachIndexed { idx, pt ->
                    val isFocused = activeBandIndex == idx
                    drawCircle(
                        color = PrismCyan.copy(alpha = if (isFocused) 0.42f else 0.20f),
                        radius = if (isFocused) 9.5.dp.toPx() else 6.5.dp.toPx(),
                        center = pt
                    )
                    drawCircle(
                        color = Color.White,
                        radius = if (isFocused) 4.8.dp.toPx() else 3.8.dp.toPx(),
                        center = pt
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 5 Frequency Labels + Compact dB Values
            Row(modifier = Modifier.fillMaxWidth()) {
                VoiceEqPreset.BAND_SHORT_LABELS.forEachIndexed { idx, freqLabel ->
                    val db = normalizedBands[idx]
                    val dbInt = db.roundToInt()
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = freqLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ChromeSilver,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (dbInt > 0) "+${dbInt}" else "$dbInt",
                            fontSize = 9.sp,
                            color = if (dbInt == 0) ChromeMuted else PrismCyan,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

private fun yToDb(yPx: Float, heightPx: Float): Float {
    val usable = (heightPx - 24f).coerceAtLeast(1f)
    val norm = ((yPx - 12f) / usable).coerceIn(0f, 1f)
    return (8.0f - norm * 16.0f).coerceIn(-8.0f, 8.0f)
}
