package com.liquidglass.gemini.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.automirrored.rounded.ScreenShare
import androidx.compose.material.icons.automirrored.rounded.StopScreenShare
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.IndigoTrack
import com.example.ui.theme.PrismAmber
import com.example.ui.theme.PrismCyan
import com.example.ui.theme.SpaceGroteskFontFamily
import com.liquidglass.gemini.system.ScreenCaptureMode
import com.liquidglass.gemini.system.ScreenCaptureSessionState

@Composable
fun ScreenContextCaptureCard(
    captureState: ScreenCaptureSessionState,
    isSharingToGemini: Boolean,
    detectedScreenApp: String,
    onStartCapture: () -> Unit,
    onStopCapture: () -> Unit,
    onSelectMode: (ScreenCaptureMode) -> Unit,
    onCaptureNow: () -> Unit,
    onShareWithGemini: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLive = captureState.isCapturing
    val accentTint = if (isLive) EmeraldLive else PrismCyan

    LiquidGlassPanel(
        modifier = modifier,
        cornerRadius = 26.dp,
        tint = if (isLive) EmeraldLive else IndigoTrack,
        elevated = isLive,
        contentPadding = 18.dp
    ) {
        // Header Row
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
                        .liquidGlassSurface(
                            cornerRadius = 19.dp,
                            tint = accentTint,
                            elevated = true
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isLive) Icons.AutoMirrored.Rounded.ScreenShare else Icons.AutoMirrored.Rounded.StopScreenShare,
                        contentDescription = null,
                        tint = if (isLive) EmeraldLive else ChromeSilver,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.screen_capture_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = captureState.statusMessage.ifBlank {
                            stringResource(R.string.screen_capture_card_subtitle)
                        },
                        fontSize = 12.sp,
                        color = if (isLive) EmeraldLive.copy(alpha = 0.92f) else ChromeMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .liquidGlassSurface(
                        cornerRadius = 50.dp,
                        tint = if (isLive) EmeraldLive else PrismAmber,
                        elevated = isLive
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("screen_capture_status_pill")
            ) {
                Text(
                    text = if (isLive) "Live" else "Standby",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isLive) EmeraldLive else PrismAmber
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Capture Mode Selector (Live Sync | On-Demand)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .liquidGlassWell(cornerRadius = 50.dp)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ScreenCaptureMode.entries.forEach { mode ->
                val selected = captureState.captureMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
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
                        .clickable(role = Role.Tab) { onSelectMode(mode) }
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                        .testTag("screen_capture_mode_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.displayName,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) Color.White else ChromeMuted,
                        maxLines = 1
                    )
                }
            }
        }

        // Live Visual Semantics & Preview Telemetry when frames have been captured
        AnimatedVisibility(
            visible = isLive || captureState.latestSemantics != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .liquidGlassWell(cornerRadius = 18.dp)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val previewBitmap = captureState.latestPreviewBitmap
                    val imageBitmap = remember(previewBitmap) {
                        previewBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
                    }
                    if (imageBitmap != null) {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = stringResource(R.string.cd_screen_capture_preview),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(54.dp)
                                .aspectRatio(0.56f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = 0.85.dp,
                                    color = accentTint.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .testTag("screen_capture_preview_thumbnail")
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val sem = captureState.latestSemantics
                        Text(
                            text = sem?.layoutArchetype ?: "Waiting for next screen frame…",
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val detailLine = buildString {
                            if (sem != null) {
                                append(sem.themePolarity)
                                append(" · ")
                                append("${sem.widthPx}×${sem.heightPx}")
                                append(" · ")
                                append("${captureState.capturedFrameCount} frames")
                            } else {
                                append("VirtualDisplay ready")
                            }
                            if (detectedScreenApp.isNotBlank()) {
                                append(" · ")
                                append(detectedScreenApp)
                            }
                        }
                        Text(
                            text = detailLine,
                            fontSize = 11.5.sp,
                            color = ChromeMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (sem != null && sem.regionSemantics.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                sem.regionSemantics.forEach { reg ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(Color.White.copy(alpha = 0.08f))
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = reg.label,
                                            fontSize = 10.sp,
                                            color = ChromeSilver,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Primary Start/Stop & Snapshot Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiquidGlassButton(
                onClick = if (isLive) onStopCapture else onStartCapture,
                accentColor = null,
                height = 48.dp,
                modifier = Modifier
                    .weight(1.2f)
                    .testTag(if (isLive) "stop_screen_capture_button" else "start_screen_capture_button")
            ) {
                Icon(
                    imageVector = if (isLive) Icons.AutoMirrored.Rounded.StopScreenShare else Icons.AutoMirrored.Rounded.ScreenShare,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isLive) {
                        stringResource(R.string.screen_capture_stop)
                    } else {
                        stringResource(R.string.screen_capture_start)
                    },
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1
                )
            }

            if (isLive) {
                LiquidGlassButton(
                    onClick = onCaptureNow,
                    accentColor = null,
                    height = 48.dp,
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("capture_screen_snapshot_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.screen_capture_snapshot),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }

        // Direct "Ask Gemini About Screen" Share Action when capture is running
        AnimatedVisibility(
            visible = isLive,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column {
                Spacer(modifier = Modifier.height(8.dp))
                LiquidGlassButton(
                    onClick = onShareWithGemini,
                    enabled = !isSharingToGemini,
                    accentColor = null,
                    height = 48.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_screen_visual_to_gemini_button")
                ) {
                    if (isSharingToGemini) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Sharing Visual State…",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = stringResource(R.string.screen_capture_ask_gemini),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
