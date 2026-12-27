package com.liquidglass.gemini.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.PrismAmber
import com.example.ui.theme.PrismCyan
import com.example.ui.theme.PrismViolet
import com.example.ui.theme.SpaceGroteskFontFamily
import com.liquidglass.gemini.model.GeminiWidgetAction
import com.liquidglass.gemini.model.GeminiWidgetType
import com.liquidglass.gemini.model.RichWidgetData
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders specialized Liquid Glass Gemini widgets inside [NestedFrostedWidgetPill].
 * Supports all Gemini widget categories: Sports, Weather, Flight, Calendar, Timer,
 * Media, Stock/Finance, Navigation, Photo Recall, Smart Home, Translation, and Action Result.
 */
@Composable
fun GeminiRichWidgetBody(
    widget: RichWidgetData,
    ambientPrimary: Color,
    ambientAccent: Color,
    onAction: (GeminiWidgetAction) -> Unit,
    modifier: Modifier = Modifier
) {
    when (widget.type) {
        GeminiWidgetType.WEATHER -> WeatherWidgetBody(widget, modifier)
        GeminiWidgetType.FLIGHT -> FlightWidgetBody(widget, ambientAccent, modifier)
        GeminiWidgetType.CALENDAR -> CalendarWidgetBody(widget, onAction, modifier)
        GeminiWidgetType.TIMER -> TimerWidgetBody(widget, onAction, modifier)
        GeminiWidgetType.MEDIA -> MediaWidgetBody(widget, ambientAccent, onAction, modifier)
        GeminiWidgetType.STOCK -> StockWidgetBody(widget, modifier)
        GeminiWidgetType.NAVIGATION -> NavigationWidgetBody(widget, onAction, modifier)
        GeminiWidgetType.PHOTO_RECALL -> PhotoRecallWidgetBody(widget, ambientPrimary, modifier)
        GeminiWidgetType.SMART_HOME -> SmartHomeWidgetBody(widget, onAction, modifier)
        GeminiWidgetType.TRANSLATION -> TranslationWidgetBody(widget, modifier)
        GeminiWidgetType.ACTION_RESULT -> ActionResultWidgetBody(widget, onAction, modifier)
        GeminiWidgetType.SPORTS, GeminiWidgetType.GENERIC_DUAL ->
            SportsAndDualWidgetBody(widget, isSports = widget.type == GeminiWidgetType.SPORTS, modifier = modifier)
    }
}

@Composable
private fun SportsAndDualWidgetBody(
    widget: RichWidgetData,
    isSports: Boolean,
    modifier: Modifier = Modifier
) {
    val labelUpper = widget.centerLabel.uppercase(Locale.getDefault())
    val isLiveStatus = labelUpper.contains("LIVE") || labelUpper.contains("Q") || labelUpper.contains("ACTIVE")

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isSports) {
                TeamEmblemCanvas(
                    teamCode = widget.leftCode,
                    isLeft = true,
                    modifier = Modifier.size(34.dp)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = widget.leftCode,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.6.sp,
                    color = Color.White.copy(alpha = 0.68f)
                )
                Text(
                    text = widget.leftScore,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.5).sp,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (isLiveStatus) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(EmeraldLive)
                    )
                }
                Text(
                    text = widget.centerLabel,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.86f),
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
            }

            if (widget.centerSubLabel.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = widget.centerSubLabel,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color.White.copy(alpha = 0.56f),
                    maxLines = 2,
                    lineHeight = 13.5.sp,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = widget.rightCode,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.6.sp,
                    color = Color.White.copy(alpha = 0.68f)
                )
                Text(
                    text = widget.rightScore,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.5).sp,
                    color = Color.White,
                    maxLines = 1
                )
            }
            if (isSports) {
                TeamEmblemCanvas(
                    teamCode = widget.rightCode,
                    isLeft = false,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
    }
}

@Composable
private fun WeatherWidgetBody(
    widget: RichWidgetData,
    modifier: Modifier = Modifier
) {
    val tempDisplay = widget.primaryValue.ifBlank { widget.leftScore }.ifBlank { "--°" }
    val cityDisplay = widget.title.ifBlank { widget.leftCode }.ifBlank { "Weather" }
    val conditionDisplay = widget.badge.ifBlank { widget.centerLabel }.ifBlank { "Clear" }
    val detailDisplay = widget.subtitle.ifBlank { widget.centerSubLabel }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                PrismAmber.copy(alpha = 0.36f),
                                PrismCyan.copy(alpha = 0.14f)
                            )
                        )
                    )
                    .border(0.8.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.WbSunny,
                    contentDescription = null,
                    tint = Color(0xFFFFD875),
                    modifier = Modifier.size(21.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = cityDisplay,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = conditionDisplay,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = PrismCyan,
                        maxLines = 1
                    )
                }
                if (detailDisplay.isNotBlank()) {
                    Text(
                        text = detailDisplay,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.62f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = tempDisplay,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.6).sp,
                color = Color.White,
                maxLines = 1
            )
            val rightMeta = widget.secondaryValue.ifBlank {
                if (widget.rightCode.isNotBlank() && widget.rightScore.isNotBlank()) {
                    "${widget.rightCode} ${widget.rightScore}"
                } else {
                    ""
                }
            }
            if (rightMeta.isNotBlank()) {
                Text(
                    text = rightMeta,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 10.5.sp,
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun FlightWidgetBody(
    widget: RichWidgetData,
    ambientAccent: Color,
    modifier: Modifier = Modifier
) {
    val progress = (widget.progress ?: 0.56f).coerceIn(0.08f, 0.94f)
    val animatedProg by animateFloatAsState(
        targetValue = progress,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 220f),
        label = "flight_progress"
    )

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.Start) {
            Text(
                text = widget.leftCode.ifBlank { "DEP" },
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = widget.leftScore,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.72f)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(EmeraldLive)
                )
                Text(
                    text = widget.centerLabel.ifBlank { "On Time" },
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EmeraldLive,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val y = size.height * 0.52f
                    val startX = 4.dp.toPx()
                    val endX = size.width - 4.dp.toPx()
                    val activeX = startX + (endX - startX) * animatedProg
                    drawLine(
                        color = Color.White.copy(alpha = 0.22f),
                        start = Offset(startX, y),
                        end = Offset(endX, y),
                        strokeWidth = 1.6.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                    drawLine(
                        brush = Brush.horizontalGradient(listOf(PrismCyan, ambientAccent)),
                        start = Offset(startX, y),
                        end = Offset(activeX, y),
                        strokeWidth = 2.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 3.2.dp.toPx(),
                        center = Offset(activeX, y)
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.FlightTakeoff,
                    contentDescription = null,
                    tint = PrismCyan,
                    modifier = Modifier
                        .size(13.dp)
                        .align(Alignment.TopCenter)
                )
            }

            Text(
                text = widget.centerSubLabel.ifBlank { widget.subtitle },
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 10.5.sp,
                color = Color.White.copy(alpha = 0.60f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = widget.rightCode.ifBlank { "ARR" },
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = widget.rightScore,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.72f)
            )
        }
    }
}

@Composable
private fun CalendarWidgetBody(
    widget: RichWidgetData,
    onAction: (GeminiWidgetAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val eventTitle = widget.title.ifBlank { widget.centerSubLabel }.ifBlank { "Upcoming Event" }
    val eventSub = widget.subtitle.ifBlank { "${widget.leftScore} · ${widget.rightScore}".trim(' ', '·') }
    val badge = widget.badge.ifBlank { widget.centerLabel }.ifBlank { "Today" }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(AppleBlue.copy(alpha = 0.24f))
                    .border(0.8.dp, AppleBlue.copy(alpha = 0.55f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    tint = PrismCyan,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = badge,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PrismCyan,
                        maxLines = 1
                    )
                    Text(
                        text = widget.primaryValue.ifBlank { widget.leftScore },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1
                    )
                }
                Text(
                    text = eventTitle,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (eventSub.isNotBlank()) {
                    Text(
                        text = eventSub,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.58f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (widget.actionUri.isNotBlank()) {
            WidgetActionChip(
                label = widget.actionLabel.ifBlank { "Open" },
                tint = AppleBlue,
                onClick = {
                    onAction(GeminiWidgetAction.OpenActionUri(widget.actionUri, widget.actionLabel.ifBlank { "Open Calendar" }))
                },
                testTagName = "widget_calendar_open_button"
            )
        }
    }
}

@Composable
private fun TimerWidgetBody(
    widget: RichWidgetData,
    onAction: (GeminiWidgetAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val label = widget.title.ifBlank { widget.centerSubLabel }.ifBlank { "Timer" }
    val timeText = widget.primaryValue.ifBlank { widget.leftScore }.ifBlank { "00:00" }
    val totalText = widget.rightScore.takeIf { it.isNotBlank() && it != timeText }
    val isCompleted = widget.durationSeconds <= 0 ||
        widget.badge.equals("Done", ignoreCase = true) ||
        widget.centerLabel.equals("Done", ignoreCase = true)
    val isUrgent = widget.isActive && widget.durationSeconds in 1..15

    val progress = (widget.progress ?: if (isCompleted) 0f else 0.75f).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 360, easing = LinearEasing),
        label = "timer_progress"
    )

    val ringAccent by animateColorAsState(
        targetValue = when {
            isCompleted -> EmeraldLive
            isUrgent -> CrimsonAlert
            widget.isActive -> PrismCyan
            else -> PrismAmber
        },
        animationSpec = spring(stiffness = 320f),
        label = "timer_ring_accent"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "timer_pulse")
    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isUrgent) 850 else 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "timer_pulse_phase"
    )
    val pulseWave = 0.5f + 0.5f * sin(pulsePhase)
    val dialPulseScale = when {
        isUrgent -> 1f + pulseWave * 0.06f
        isCompleted -> 1f + pulseWave * 0.045f
        widget.isActive -> 1f + pulseWave * 0.02f
        else -> 1f
    }

    Box(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .graphicsLayer {
                            scaleX = dialPulseScale
                            scaleY = dialPulseScale
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width * 0.5f, size.height * 0.5f)
                        val strokeW = 3.1.dp.toPx()
                        val radius = size.minDimension * 0.5f - strokeW * 1.1f

                        // 30 precision chronograph ticks along inner bezel
                        for (t in 0 until 30) {
                            val angleRad = (-PI / 2.0 + t * (2.0 * PI / 30.0)).toFloat()
                            val isMajor = t % 5 == 0
                            val innerR = radius - (if (isMajor) 4.4.dp.toPx() else 2.6.dp.toPx())
                            val outerR = radius - 1.2.dp.toPx()
                            val tickAlpha = if (isMajor) 0.34f else 0.14f
                            drawLine(
                                color = Color.White.copy(alpha = tickAlpha),
                                start = Offset(
                                    center.x + cos(angleRad) * innerR,
                                    center.y + sin(angleRad) * innerR
                                ),
                                end = Offset(
                                    center.x + cos(angleRad) * outerR,
                                    center.y + sin(angleRad) * outerR
                                ),
                                strokeWidth = if (isMajor) 1.2.dp.toPx() else 0.8.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }

                        // Base glass track
                        drawCircle(
                            color = Color.White.copy(alpha = 0.12f),
                            radius = radius,
                            center = center,
                            style = Stroke(width = strokeW)
                        )

                        val sweep = if (isCompleted) 360f else 360f * animatedProgress
                        if (sweep > 0.5f) {
                            // Soft bloom behind arc
                            drawArc(
                                color = ringAccent.copy(alpha = if (widget.isActive || isCompleted) 0.24f + pulseWave * 0.12f else 0.14f),
                                startAngle = -90f,
                                sweepAngle = sweep,
                                useCenter = false,
                                style = Stroke(width = strokeW * 2.1f, cap = StrokeCap.Round)
                            )
                            drawArc(
                                brush = Brush.sweepGradient(
                                    listOf(
                                        ringAccent,
                                        if (isUrgent) PrismAmber else AppleBlue,
                                        ringAccent
                                    )
                                ),
                                startAngle = -90f,
                                sweepAngle = sweep,
                                useCenter = false,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round)
                            )

                            // Luminous tip orb at leading edge of remaining time arc
                            if (!isCompleted && animatedProgress in 0.02f..0.99f) {
                                val tipRad = Math.toRadians((-90f + sweep).toDouble()).toFloat()
                                val tipOffset = Offset(
                                    center.x + cos(tipRad) * radius,
                                    center.y + sin(tipRad) * radius
                                )
                                drawCircle(
                                    color = ringAccent.copy(alpha = 0.45f),
                                    radius = 4.6.dp.toPx(),
                                    center = tipOffset
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = 2.0.dp.toPx(),
                                    center = tipOffset
                                )
                            }
                        }
                    }

                    Icon(
                        imageVector = if (isCompleted) Icons.Rounded.Check else Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = ringAccent,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = timeText,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.5).sp,
                                color = if (isCompleted) EmeraldLive else Color.White
                            ),
                            maxLines = 1
                        )
                        if (totalText != null) {
                            Text(
                                text = "/ $totalText",
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White.copy(alpha = 0.46f)
                                ),
                                maxLines = 1,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (widget.isActive) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(ringAccent.copy(alpha = 0.55f + pulseWave * 0.45f))
                            )
                        }
                        val statusText = when {
                            isCompleted -> "Done!"
                            widget.isActive -> "Running"
                            else -> "Paused"
                        }
                        Text(
                            text = "$label · $statusText",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (widget.isActive || isCompleted) ringAccent else Color.White.copy(alpha = 0.62f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // +1m quick add button with 48dp touch height
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(
                            role = Role.Button,
                            onClick = { onAction(GeminiWidgetAction.AddTimerMinute) }
                        )
                        .testTag("widget_timer_add_minute_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(Color.White.copy(alpha = 0.11f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(15.dp))
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+1m",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 1
                        )
                    }
                }

                // Play / Pause / Restart button (48dp touch target)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClick = { onAction(GeminiWidgetAction.ToggleTimerPlayPause) }
                        )
                        .testTag("widget_timer_toggle_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(ringAccent.copy(alpha = 0.24f))
                            .border(0.85.dp, ringAccent.copy(alpha = 0.58f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isCompleted -> Icons.Rounded.PlayArrow
                                widget.isActive -> Icons.Rounded.Pause
                                else -> Icons.Rounded.PlayArrow
                            },
                            contentDescription = when {
                                isCompleted -> "Restart timer"
                                widget.isActive -> "Pause timer"
                                else -> "Resume timer"
                            },
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Reset button (48dp touch target)
                IconButton(
                    onClick = { onAction(GeminiWidgetAction.ResetTimer) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("widget_timer_reset_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(0.7.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reset timer",
                            tint = Color.White.copy(alpha = 0.80f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Subtle progress shimmer line along the bottom frosted meniscus
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(if (isCompleted) 1f else animatedProgress)
                .height(2.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            ringAccent.copy(alpha = 0.0f),
                            ringAccent.copy(alpha = 0.65f)
                        )
                    )
                )
        )
    }
}

@Composable
private fun MediaWidgetBody(
    widget: RichWidgetData,
    ambientAccent: Color,
    onAction: (GeminiWidgetAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackTitle = widget.title.ifBlank { widget.centerSubLabel.substringBefore(" · ") }.ifBlank { "Now Playing" }
    val artist = widget.subtitle.ifBlank { widget.centerSubLabel.substringAfter(" · ", "") }
    val infiniteTransition = rememberInfiniteTransition(label = "media_eq")
    val barPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "media_bar_phase"
    )

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(PrismViolet.copy(alpha = 0.55f), ambientAccent.copy(alpha = 0.45f))
                        )
                    )
                    .border(0.8.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (widget.isActive) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.height(18.dp)
                    ) {
                        for (i in 0 until 4) {
                            val frac = 0.35f + 0.65f * (0.5f + 0.5f * sin(barPhase + i * 1.15f))
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight(frac)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White)
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = trackTitle,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (artist.isNotBlank()) {
                    Text(
                        text = artist,
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.62f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = { onAction(GeminiWidgetAction.MediaPlayPause) },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .testTag("widget_media_play_pause_button")
            ) {
                Icon(
                    imageVector = if (widget.isActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (widget.isActive) "Pause media" else "Play media",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = { onAction(GeminiWidgetAction.MediaNext) },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("widget_media_next_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = Color.White.copy(alpha = 0.80f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun StockWidgetBody(
    widget: RichWidgetData,
    modifier: Modifier = Modifier
) {
    val positive = widget.isPositive ?: !widget.centerLabel.startsWith("-")
    val trendColor = if (positive) EmeraldLive else CrimsonAlert
    val points = widget.sparkline.ifEmpty {
        if (positive) listOf(10f, 10.4f, 10.2f, 10.8f, 11.3f, 11.1f, 11.9f)
        else listOf(11.9f, 11.5f, 11.7f, 11.1f, 10.7f, 10.9f, 10.2f)
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = widget.leftCode.ifBlank { "STK" },
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Icon(
                    imageVector = if (positive) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                    contentDescription = null,
                    tint = trendColor,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = widget.title.ifBlank { widget.centerSubLabel },
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.58f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Smooth Sparkline Canvas
        Canvas(
            modifier = Modifier
                .width(78.dp)
                .height(34.dp)
                .padding(horizontal = 4.dp)
        ) {
            if (points.size >= 2) {
                val minVal = points.minOrNull() ?: 0f
                val maxVal = points.maxOrNull() ?: 1f
                val span = (maxVal - minVal).coerceAtLeast(0.0001f)
                val path = Path()
                points.forEachIndexed { idx, v ->
                    val x = (idx.toFloat() / (points.size - 1)) * size.width
                    val y = size.height - ((v - minVal) / span) * (size.height * 0.78f) - size.height * 0.11f
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = trendColor,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = widget.primaryValue.ifBlank { widget.leftScore },
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1
            )
            Text(
                text = widget.badge.ifBlank { widget.centerLabel },
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = trendColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun NavigationWidgetBody(
    widget: RichWidgetData,
    onAction: (GeminiWidgetAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val place = widget.title.ifBlank { widget.centerSubLabel }.ifBlank { "Destination" }
    val eta = widget.primaryValue.ifBlank { widget.leftScore }.ifBlank { "--" }
    val dist = widget.secondaryValue.ifBlank { widget.centerLabel }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(EmeraldLive.copy(alpha = 0.22f))
                    .border(0.8.dp, EmeraldLive.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Navigation,
                    contentDescription = null,
                    tint = EmeraldLive,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = eta,
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldLive
                    )
                    if (dist.isNotBlank()) {
                        Text(
                            text = "· $dist",
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = place,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val uri = widget.actionUri.ifBlank { "geo:0,0?q=${place.replace(' ', '+')}" }
        WidgetActionChip(
            label = widget.actionLabel.ifBlank { "Go" },
            tint = EmeraldLive,
            onClick = { onAction(GeminiWidgetAction.OpenActionUri(uri, "Directions")) },
            testTagName = "widget_navigation_go_button"
        )
    }
}

@Composable
private fun PhotoRecallWidgetBody(
    widget: RichWidgetData,
    ambientPrimary: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ambientPrimary.copy(alpha = 0.24f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = widget.title.ifBlank { widget.centerLabel }.ifBlank { "Photos" },
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (widget.badge.isNotBlank()) {
                        Text(
                            text = widget.badge,
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PrismCyan,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = widget.subtitle.ifBlank { widget.centerSubLabel },
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = widget.leftScore.ifBlank { "1" },
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Text(
                text = widget.rightScore.ifBlank { "GPS" },
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 10.5.sp,
                color = Color.White.copy(alpha = 0.60f)
            )
        }
    }
}

@Composable
private fun SmartHomeWidgetBody(
    widget: RichWidgetData,
    onAction: (GeminiWidgetAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTint by animateColorAsState(
        targetValue = if (widget.isActive) PrismAmber else Color.White.copy(alpha = 0.45f),
        animationSpec = spring(stiffness = 320f),
        label = "smart_home_tint"
    )
    val deviceName = widget.title.ifBlank { widget.centerSubLabel }.ifBlank { "Device" }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(activeTint.copy(alpha = 0.22f))
                    .border(0.8.dp, activeTint.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Home,
                    contentDescription = null,
                    tint = activeTint,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = deviceName,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = widget.subtitle.ifBlank { "${widget.centerLabel} · ${widget.primaryValue.ifBlank { widget.leftScore }}" },
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(
            onClick = { onAction(GeminiWidgetAction.ToggleSmartDevice) },
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(activeTint.copy(alpha = 0.25f))
                .testTag("widget_smart_home_toggle_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.PowerSettingsNew,
                contentDescription = if (widget.isActive) "Turn off" else "Turn on",
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun TranslationWidgetBody(
    widget: RichWidgetData,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(PrismCyan.copy(alpha = 0.20f))
                    .border(0.8.dp, PrismCyan.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Translate,
                    contentDescription = null,
                    tint = PrismCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = widget.badge.ifBlank { "${widget.leftCode} → ${widget.rightCode}" },
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PrismCyan,
                    maxLines = 1
                )
                Text(
                    text = widget.title.ifBlank { widget.rightScore },
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = widget.subtitle.ifBlank { widget.centerSubLabel },
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.60f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ActionResultWidgetBody(
    widget: RichWidgetData,
    onAction: (GeminiWidgetAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(EmeraldLive.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = EmeraldLive,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = widget.title.ifBlank { widget.centerLabel }.ifBlank { "Completed" },
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = widget.subtitle.ifBlank { widget.centerSubLabel },
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.64f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (widget.actionUri.isNotBlank()) {
            WidgetActionChip(
                label = widget.actionLabel.ifBlank { "Open" },
                tint = PrismCyan,
                onClick = { onAction(GeminiWidgetAction.OpenActionUri(widget.actionUri, widget.actionLabel)) },
                testTagName = "widget_action_open_button"
            )
        } else if (widget.primaryValue.isNotBlank() || widget.rightScore.isNotBlank()) {
            Text(
                text = widget.primaryValue.ifBlank { widget.rightScore },
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = PrismCyan,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WidgetActionChip(
    label: String,
    tint: Color,
    onClick: () -> Unit,
    testTagName: String
) {
    Row(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.24f))
            .border(0.9.dp, tint.copy(alpha = 0.55f), RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(testTagName),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaSansFontFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(12.dp)
        )
    }
}

@Composable
fun TeamEmblemCanvas(
    teamCode: String,
    isLeft: Boolean,
    modifier: Modifier = Modifier
) {
    val upper = teamCode.uppercase(Locale.US)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f

        when {
            upper == "LAC" -> {
                val outerArc = Path().apply {
                    moveTo(w * 0.08f, h * 0.62f)
                    cubicTo(w * 0.28f, h * 0.30f, w * 0.72f, h * 0.30f, w * 0.92f, h * 0.64f)
                    cubicTo(w * 0.70f, h * 0.44f, w * 0.30f, h * 0.44f, w * 0.08f, h * 0.62f)
                    close()
                }
                drawPath(path = outerArc, color = Color(0xFF0080C6))
                val innerArc = Path().apply {
                    moveTo(w * 0.14f, h * 0.60f)
                    cubicTo(w * 0.32f, h * 0.36f, w * 0.68f, h * 0.36f, w * 0.86f, h * 0.61f)
                    cubicTo(w * 0.66f, h * 0.48f, w * 0.34f, h * 0.48f, w * 0.14f, h * 0.60f)
                    close()
                }
                drawPath(path = innerArc, color = Color(0xFFFFC20E))
            }
            upper == "DAL" -> {
                val outerPath = Path()
                val innerPath = Path()
                val outerR = minOf(w, h) * 0.44f
                val innerR = outerR * 0.39f
                val starInnerR = outerR * 0.30f
                val starScale = 0.78f
                for (i in 0 until 10) {
                    val angle = (-PI / 2.0) + i * (PI / 5.0)
                    val rOuter = if (i % 2 == 0) outerR else innerR
                    val x = cx + (rOuter * cos(angle)).toFloat()
                    val y = cy + (rOuter * sin(angle)).toFloat()
                    if (i == 0) outerPath.moveTo(x, y) else outerPath.lineTo(x, y)

                    val rInner = (if (i % 2 == 0) outerR else starInnerR) * starScale
                    val ix = cx + (rInner * cos(angle)).toFloat()
                    val iy = cy + (rInner * sin(angle)).toFloat()
                    if (i == 0) innerPath.moveTo(ix, iy) else innerPath.lineTo(ix, iy)
                }
                outerPath.close()
                innerPath.close()
                drawPath(path = outerPath, color = Color(0xFF8C97A8))
                drawPath(
                    path = outerPath,
                    color = Color.White.copy(alpha = 0.88f),
                    style = Stroke(width = w * 0.045f, join = StrokeJoin.Round)
                )
                drawPath(path = innerPath, color = Color(0xFF0A1D3D))
            }
            else -> {
                val crestColor = if (isLeft) Color(0xFF38BDF8) else Color(0xFFF59E0B)
                drawCircle(
                    color = crestColor.copy(alpha = 0.25f),
                    radius = minOf(w, h) * 0.38f
                )
                drawCircle(
                    color = crestColor.copy(alpha = 0.85f),
                    radius = minOf(w, h) * 0.38f,
                    style = Stroke(width = w * 0.06f)
                )
            }
        }
    }
}
