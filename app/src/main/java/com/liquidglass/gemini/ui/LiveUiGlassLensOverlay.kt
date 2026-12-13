package com.liquidglass.gemini.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LensBlur
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ChromeMuted
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.IndigoTrack
import com.example.ui.theme.PrismCyan
import com.liquidglass.gemini.shader.LiveLensBoundsPx
import com.liquidglass.gemini.shader.LiveLensShape
import com.liquidglass.gemini.shader.LiveUiRefractionMath
import com.liquidglass.gemini.shader.TouchRippleController
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * State controller for a draggable Android 13+ AGSL [LiveUiRefractionShader] lens hovering
 * over live Compose UI content.
 */
@Stable
class LiveUiGlassLensState(
    initialNormX: Float = 0.50f,
    initialNormY: Float = 0.44f,
    initialShape: LiveLensShape = LiveLensShape.PILL
) {
    var containerSize by mutableStateOf(IntSize.Zero)
    var normX by mutableFloatStateOf(initialNormX.coerceIn(0.15f, 0.85f))
    var normY by mutableFloatStateOf(initialNormY.coerceIn(0.15f, 0.85f))
    var shape by mutableStateOf(initialShape)
    var isDragging by mutableStateOf(false)

    fun cycleShape() {
        shape = when (shape) {
            LiveLensShape.DROPLET -> LiveLensShape.PILL
            LiveLensShape.PILL -> LiveLensShape.WIDE_CARD
            LiveLensShape.WIDE_CARD -> LiveLensShape.DROPLET
        }
    }

    fun dragBy(dxPx: Float, dyPx: Float, halfWidthPx: Float, halfHeightPx: Float) {
        val w = containerSize.width.toFloat().coerceAtLeast(1f)
        val h = containerSize.height.toFloat().coerceAtLeast(1f)
        val desiredX = normX * w + dxPx
        val desiredY = normY * h + dyPx
        val (clampedX, clampedY) = LiveUiRefractionMath.clampLensCenter(
            desiredX = desiredX,
            desiredY = desiredY,
            halfWidth = halfWidthPx,
            halfHeight = halfHeightPx,
            containerWidth = w,
            containerHeight = h,
            marginPx = 10f
        )
        normX = (clampedX / w).coerceIn(0f, 1f)
        normY = (clampedY / h).coerceIn(0f, 1f)
    }

    fun resolveBounds(
        halfWidthPx: Float,
        halfHeightPx: Float,
        cornerRadiusPx: Float
    ): LiveLensBoundsPx {
        val w = containerSize.width.toFloat()
        val h = containerSize.height.toFloat()
        if (w < 4f || h < 4f || halfWidthPx < 2f || halfHeightPx < 2f) {
            return LiveLensBoundsPx.Empty
        }
        val (clampedX, clampedY) = LiveUiRefractionMath.clampLensCenter(
            desiredX = normX * w,
            desiredY = normY * h,
            halfWidth = halfWidthPx,
            halfHeight = halfHeightPx,
            containerWidth = w,
            containerHeight = h,
            marginPx = 10f
        )
        return LiveLensBoundsPx(
            centerX = clampedX,
            centerY = clampedY,
            halfWidth = halfWidthPx,
            halfHeight = halfHeightPx,
            cornerRadius = cornerRadiusPx
        )
    }
}

@Composable
fun rememberLiveUiGlassLensState(
    initialNormX: Float = 0.50f,
    initialNormY: Float = 0.44f,
    initialShape: LiveLensShape = LiveLensShape.PILL
): LiveUiGlassLensState = remember {
    LiveUiGlassLensState(
        initialNormX = initialNormX,
        initialNormY = initialNormY,
        initialShape = initialShape
    )
}

/**
 * Computes spring-animated pixel bounds and fluid morph energy for [LiveUiGlassLensState]
 * so the AGSL [RenderEffect] smoothly grows, shrinks, and morphs between optical lens shapes.
 */
@Composable
fun rememberAnimatedLensGeometry(
    lensState: LiveUiGlassLensState,
    visible: Boolean
): Triple<LiveLensBoundsPx, Float, Float> {
    val density = LocalDensity.current
    val targetW = with(density) { lensState.shape.widthDp.dp.toPx() }
    val targetH = with(density) { lensState.shape.heightDp.dp.toPx() }
    val targetR = with(density) { lensState.shape.cornerRadiusDp.dp.toPx() }

    val animW by animateFloatAsState(
        targetValue = targetW,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 320f),
        label = "live_lens_w"
    )
    val animH by animateFloatAsState(
        targetValue = targetH,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 320f),
        label = "live_lens_h"
    )
    val animR by animateFloatAsState(
        targetValue = targetR,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
        label = "live_lens_r"
    )
    val animOpacity by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f),
        label = "live_lens_opacity"
    )

    val widthDelta = abs(animW - targetW) / targetW.coerceAtLeast(1f)
    val heightDelta = abs(animH - targetH) / targetH.coerceAtLeast(1f)
    val morphEnergy = ((widthDelta + heightDelta) * 2.4f + if (lensState.isDragging) 0.42f else 0f)
        .coerceIn(0f, 1f)

    val bounds = lensState.resolveBounds(
        halfWidthPx = animW * 0.5f,
        halfHeightPx = animH * 0.5f,
        cornerRadiusPx = animR
    )
    return Triple(bounds, animOpacity, morphEnergy)
}

/**
 * Ultra-minimal interactive drag handle positioned directly over the AGSL-refracted region.
 * Keeps the interior crystal clear so the live AGSL [RenderEffect] distortion of underlying
 * Compose cards, text, and icons shines through unobstructed.
 */
@Composable
fun LiveUiGlassLensHandleOverlay(
    lensState: LiveUiGlassLensState,
    bounds: LiveLensBoundsPx,
    opacity: Float,
    refractionIndex: Float,
    dispersionIntensity: Float,
    rippleController: TouchRippleController,
    onDismiss: () -> Unit,
    testTagPrefix: String = "live_ui_lens"
) {
    if (opacity <= 0.02f || !bounds.isValid) return

    val density = LocalDensity.current
    val widthDp = with(density) { (bounds.halfWidth * 2f).toDp() }
    val heightDp = with(density) { (bounds.halfHeight * 2f).toDp() }
    val cornerDp = with(density) { bounds.cornerRadius.toDp() }
    val leftPx = (bounds.centerX - bounds.halfWidth).roundToInt()
    val topPx = (bounds.centerY - bounds.halfHeight).roundToInt()

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .offset { IntOffset(leftPx, topPx) }
                .size(width = widthDp, height = heightDp)
                .clip(RoundedCornerShape(cornerDp))
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        0.0f to Color.White.copy(alpha = 0.48f * opacity),
                        0.35f to PrismCyan.copy(alpha = 0.24f * opacity),
                        0.72f to Color.White.copy(alpha = 0.12f * opacity),
                        1.0f to Color.White.copy(alpha = 0.36f * opacity)
                    ),
                    shape = RoundedCornerShape(cornerDp)
                )
                .pointerInput(lensState, rippleController, bounds.halfWidth, bounds.halfHeight) {
                    detectTapGestures(
                        onTap = { localPos ->
                            rippleController.trigger(
                                bounds.centerX - bounds.halfWidth + localPos.x,
                                bounds.centerY - bounds.halfHeight + localPos.y
                            )
                            lensState.cycleShape()
                        }
                    )
                }
                .pointerInput(lensState, bounds.halfWidth, bounds.halfHeight) {
                    detectDragGestures(
                        onDragStart = { lensState.isDragging = true },
                        onDragEnd = { lensState.isDragging = false },
                        onDragCancel = { lensState.isDragging = false },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            lensState.dragBy(
                                dxPx = dragAmount.x,
                                dyPx = dragAmount.y,
                                halfWidthPx = bounds.halfWidth,
                                halfHeightPx = bounds.halfHeight
                            )
                        }
                    )
                }
                .testTag("${testTagPrefix}_draggable_surface")
        ) {
            // Subtle bottom-center telemetry pill so the lens interior stays unobstructed
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x88080D18))
                    .border(
                        width = 0.75.dp,
                        color = Color.White.copy(alpha = 0.24f * opacity),
                        shape = RoundedCornerShape(50)
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenWith,
                    contentDescription = null,
                    tint = PrismCyan.copy(alpha = 0.92f),
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "AGSL %.2f IOR · %.1fx",
                        refractionIndex,
                        dispersionIntensity
                    ),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.92f)
                )
            }

            // Accessible dismiss button anchored near top-end
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp)
                    .testTag("${testTagPrefix}_close_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0x990A101E))
                        .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_live_lens),
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

/**
 * Compact Liquid Glass control card allowing users to toggle the Android 13+ AGSL
 * Live-UI Refraction Lens directly over the live console UI and pick lens geometry presets.
 */
@Composable
fun LiveUiRefractionLensControlCard(
    isActive: Boolean,
    selectedShape: LiveLensShape,
    refractionIndex: Float,
    dispersionIntensity: Float,
    onToggleActive: (Boolean) -> Unit,
    onSelectShape: (LiveLensShape) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .liquidGlassSurface(
                cornerRadius = 24.dp,
                tint = if (isActive) PrismCyan else IndigoTrack,
                elevated = true
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("live_agsl_lens_control_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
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
                        .size(38.dp)
                        .clip(CircleShape)
                        .liquidGlassWell(cornerRadius = 19.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LensBlur,
                        contentDescription = null,
                        tint = if (isActive) PrismCyan else ChromeSilver,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.live_agsl_lens_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.live_agsl_lens_subtitle),
                        fontSize = 12.sp,
                        color = ChromeMuted
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Switch(
                checked = isActive,
                onCheckedChange = onToggleActive,
                modifier = Modifier.testTag("live_agsl_lens_switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = PrismCyan.copy(alpha = 0.72f),
                    uncheckedThumbColor = ChromeSilver,
                    uncheckedTrackColor = Color.White.copy(alpha = 0.14f)
                )
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .liquidGlassWell(cornerRadius = 50.dp)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            LensShapePresetChip(
                label = stringResource(R.string.live_lens_shape_droplet),
                selected = selectedShape == LiveLensShape.DROPLET,
                onClick = {
                    onSelectShape(LiveLensShape.DROPLET)
                    if (!isActive) onToggleActive(true)
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("live_lens_shape_droplet")
            )
            LensShapePresetChip(
                label = stringResource(R.string.live_lens_shape_pill),
                selected = selectedShape == LiveLensShape.PILL,
                onClick = {
                    onSelectShape(LiveLensShape.PILL)
                    if (!isActive) onToggleActive(true)
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("live_lens_shape_pill")
            )
            LensShapePresetChip(
                label = stringResource(R.string.live_lens_shape_wide),
                selected = selectedShape == LiveLensShape.WIDE_CARD,
                onClick = {
                    onSelectShape(LiveLensShape.WIDE_CARD)
                    if (!isActive) onToggleActive(true)
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("live_lens_shape_wide")
            )
        }

        Text(
            text = String.format(
                Locale.US,
                "Android 13+ RenderEffect · %.2f IOR · %.2fx Cauchy Dispersion · Drag lens over live UI",
                refractionIndex,
                dispersionIntensity
            ),
            fontSize = 11.5.sp,
            color = if (isActive) PrismCyan.copy(alpha = 0.90f) else ChromeMuted
        )
    }
}

@Composable
private fun LensShapePresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(50))
            .then(
                if (selected) {
                    Modifier.liquidGlassSurface(
                        cornerRadius = 50.dp,
                        tint = Color.Transparent,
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
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else ChromeMuted,
            maxLines = 1
        )
    }
}
