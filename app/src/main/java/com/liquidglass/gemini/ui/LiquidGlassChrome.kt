package com.liquidglass.gemini.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.GlassSpecular
import com.example.ui.theme.GlassSurfaceBottom
import com.example.ui.theme.GlassSurfaceMid
import com.example.ui.theme.GlassSurfaceTop
import com.example.ui.theme.GlassWell
import com.example.ui.theme.IndigoTrack
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PrismAmber
import com.example.ui.theme.PrismCyan
import com.example.ui.theme.PrismMagenta
import com.liquidglass.gemini.system.rememberEnvironmentTiltState

/**
 * Multi-layer Liquid Glass surface modifier using cached gradients for zero-jank rendering:
 * - Translucent smoked-crystal body gradient allowing ambient caustic pools to bleed through
 * - Upper meniscus optical catchlight + bottom bounce rim
 * - Diagonal Fresnel specular bevel border with subtle chromatic edge dispersion
 */
fun Modifier.liquidGlassSurface(
    cornerRadius: Dp = 26.dp,
    tint: Color = Color.Transparent,
    elevated: Boolean = false,
    strokeWidth: Dp = 1.dp,
    meniscusStrength: Float = 1.0f,
    rimStrength: Float = 1.0f
): Modifier = this.drawWithCache {
    val radiusPx = cornerRadius.toPx().coerceAtMost(size.minDimension * 0.5f)
    val cr = CornerRadius(radiusPx, radiusPx)
    val strokePx = strokeWidth.toPx()
    val halfStroke = strokePx * 0.5f

    val topAlpha = if (elevated) 0.66f else 0.54f
    val midAlpha = if (elevated) 0.72f else 0.62f
    val bottomAlpha = if (elevated) 0.80f else 0.72f

    val topColor = if (tint != Color.Transparent) {
        androidx.compose.ui.graphics.lerp(GlassSurfaceTop, tint, 0.24f).copy(alpha = topAlpha)
    } else {
        GlassSurfaceTop.copy(alpha = topAlpha)
    }
    val midColor = if (tint != Color.Transparent) {
        androidx.compose.ui.graphics.lerp(GlassSurfaceMid, tint, 0.14f).copy(alpha = midAlpha)
    } else {
        GlassSurfaceMid.copy(alpha = midAlpha)
    }
    val bottomColor = GlassSurfaceBottom.copy(alpha = bottomAlpha)

    val bodyBrush = Brush.verticalGradient(
        0.0f to topColor,
        0.40f to midColor,
        1.0f to bottomColor
    )

    val meniscusBrush = Brush.verticalGradient(
        colors = listOf(
            GlassSpecular.copy(alpha = (if (elevated) 0.22f else 0.16f) * meniscusStrength),
            GlassSpecular.copy(alpha = 0.05f * meniscusStrength),
            Color.Transparent
        ),
        startY = 0f,
        endY = (size.height * 0.36f).coerceAtLeast(20f)
    )

    val bottomBounceBrush = Brush.verticalGradient(
        colors = listOf(
            Color.Transparent,
            (if (tint != Color.Transparent) tint else GlassSpecular).copy(alpha = 0.08f * meniscusStrength)
        ),
        startY = size.height * 0.68f,
        endY = size.height
    )

    val bevelTint = if (tint != Color.Transparent) tint else GlassSpecular
    val borderBrush = Brush.linearGradient(
        0.00f to GlassSpecular.copy(alpha = (if (elevated) 0.68f else 0.54f) * rimStrength),
        0.24f to bevelTint.copy(alpha = (if (tint != Color.Transparent) 0.34f else 0.24f) * rimStrength),
        0.52f to GlassSpecular.copy(alpha = 0.14f * rimStrength),
        0.80f to bevelTint.copy(alpha = (if (tint != Color.Transparent) 0.24f else 0.18f) * rimStrength),
        1.00f to GlassSpecular.copy(alpha = 0.38f * rimStrength),
        start = Offset.Zero,
        end = Offset(size.width, size.height)
    )

    val topHighlightBrush = Brush.horizontalGradient(
        0.00f to Color.Transparent,
        0.16f to GlassSpecular.copy(alpha = 0.44f * rimStrength),
        0.50f to GlassSpecular.copy(alpha = (if (elevated) 0.76f else 0.62f) * rimStrength),
        0.84f to bevelTint.copy(alpha = (if (tint != Color.Transparent) 0.36f else 0.42f) * rimStrength),
        1.00f to Color.Transparent
    )

    onDrawBehind {
        // 1. Smoked crystal glass body
        drawRoundRect(
            brush = bodyBrush,
            cornerRadius = cr
        )
        // 2. Curved overhead meniscus sheen
        drawRoundRect(
            brush = meniscusBrush,
            cornerRadius = cr
        )
        // 3. Subtle bottom internal caustic bounce
        drawRoundRect(
            brush = bottomBounceBrush,
            cornerRadius = cr
        )
        // 4. Directional Fresnel specular bevel border
        drawRoundRect(
            brush = borderBrush,
            topLeft = Offset(halfStroke, halfStroke),
            size = Size(
                (size.width - strokePx).coerceAtLeast(1f),
                (size.height - strokePx).coerceAtLeast(1f)
            ),
            cornerRadius = cr,
            style = Stroke(width = strokePx)
        )
        // 5. Crisp razor top specular catchlight along straight edge
        val insetX = (radiusPx * 0.68f).coerceAtLeast(10f)
        if (size.width > insetX * 2.2f) {
            drawLine(
                brush = topHighlightBrush,
                start = Offset(insetX, strokePx * 0.9f),
                end = Offset(size.width - insetX, strokePx * 0.9f),
                strokeWidth = (strokePx * 0.95f).coerceAtLeast(1.1f),
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Concave smoked-glass trough used behind segmented switches, chips, and tabs.
 */
fun Modifier.liquidGlassWell(
    cornerRadius: Dp = 50.dp
): Modifier = this.drawWithCache {
    val radiusPx = cornerRadius.toPx().coerceAtMost(size.minDimension * 0.5f)
    val cr = CornerRadius(radiusPx, radiusPx)
    val strokePx = 1.dp.toPx()
    val halfStroke = strokePx * 0.5f

    val wellFill = Brush.verticalGradient(
        colors = listOf(
            GlassWell.copy(alpha = 0.84f),
            Color(0xFF151C2D).copy(alpha = 0.78f)
        )
    )
    val rimBrush = Brush.verticalGradient(
        colors = listOf(
            Color.Black.copy(alpha = 0.35f),
            GlassSpecular.copy(alpha = 0.22f)
        )
    )

    onDrawBehind {
        drawRoundRect(brush = wellFill, cornerRadius = cr)
        drawRoundRect(
            brush = rimBrush,
            topLeft = Offset(halfStroke, halfStroke),
            size = Size(
                (size.width - strokePx).coerceAtLeast(1f),
                (size.height - strokePx).coerceAtLeast(1f)
            ),
            cornerRadius = cr,
            style = Stroke(width = strokePx)
        )
    }
}

/**
 * Midnight-sapphire studio backdrop with gyroscope-reactive luminous chromatic caustics
 * so every translucent Liquid Glass panel visibly refracts ambient light and layered depth.
 */
@Composable
fun LiquidGlassAmbientCanvas(
    primaryTint: Color,
    accentTint: Color,
    animateTilt: Boolean = true,
    modifier: Modifier = Modifier
) {
    val tiltState = rememberEnvironmentTiltState(enabled = animateTilt)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.00f to Color(0xFF0A1020),
                    0.42f to Color(0xFF0D1426),
                    1.00f to ObsidianVoid
                )
            )
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val topSheen = Brush.verticalGradient(
                    0.00f to Color(0xFF9AC8FF).copy(alpha = 0.11f),
                    0.30f to Color.Transparent,
                    1.00f to Color.Transparent
                )
                onDrawBehind {
                    val tilt = tiltState.value
                    val shiftX = tilt.x.coerceIn(-1f, 1f) * w * 0.06f
                    val shiftY = tilt.y.coerceIn(-1f, 1f) * h * 0.04f

                    drawRect(brush = topSheen)
                    // Luminous deep atmospheric caustic pools so translucent panels refract real depth
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryTint.copy(alpha = 0.24f),
                                primaryTint.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            center = Offset(w * 0.20f + shiftX, h * 0.13f + shiftY),
                            radius = w * 0.78f
                        ),
                        center = Offset(w * 0.20f + shiftX, h * 0.13f + shiftY),
                        radius = w * 0.78f
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentTint.copy(alpha = 0.22f),
                                IndigoTrack.copy(alpha = 0.09f),
                                Color.Transparent
                            ),
                            center = Offset(w * 0.85f - shiftX * 0.8f, h * 0.34f - shiftY * 0.8f),
                            radius = w * 0.74f
                        ),
                        center = Offset(w * 0.85f - shiftX * 0.8f, h * 0.34f - shiftY * 0.8f),
                        radius = w * 0.74f
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                PrismCyan.copy(alpha = 0.14f),
                                PrismMagenta.copy(alpha = 0.06f),
                                Color.Transparent
                            ),
                            center = Offset(w * 0.50f + shiftX * 0.5f, h * 0.84f + shiftY * 0.5f),
                            radius = w * 0.68f
                        ),
                        center = Offset(w * 0.50f + shiftX * 0.5f, h * 0.84f + shiftY * 0.5f),
                        radius = w * 0.68f
                    )
                }
            }
    )
}

/**
 * Reusable molded Liquid Glass panel container with beveled edges and subtle meniscus reflection.
 */
@Composable
fun LiquidGlassPanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    tint: Color = Color.Transparent,
    elevated: Boolean = false,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cornerRadius))
            .liquidGlassSurface(
                cornerRadius = cornerRadius,
                tint = tint,
                elevated = elevated
            )
            .padding(contentPadding),
        content = content
    )
}

/**
 * Tactile glossy Liquid Glass capsule button with saturated optical core or smoked-crystal finish.
 */
@Composable
fun LiquidGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color? = null,
    height: Dp = 50.dp,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 480f),
        label = "glass_button_press"
    )
    val resolvedTint = accentColor ?: Color.Transparent
    val coreModifier = Modifier.liquidGlassSurface(
        cornerRadius = height * 0.5f,
        tint = resolvedTint,
        elevated = true,
        meniscusStrength = if (enabled) 1.25f else 0.6f,
        rimStrength = if (enabled) 1.20f else 0.55f
    )

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                alpha = if (enabled) 1f else 0.58f
            }
            .heightIn(min = 48.dp)
            .height(height)
            .clip(RoundedCornerShape(50))
            .then(coreModifier)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White),
                onClick = onClick
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content
    )
}
