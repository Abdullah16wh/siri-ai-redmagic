package com.liquidglass.gemini.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.ChromeMuted
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.PrismAmber
import com.example.ui.theme.PrismCyan
import com.liquidglass.gemini.model.GeminiCoexistenceMode
import com.liquidglass.gemini.system.OverlayDiagnosticsSnapshot
import com.liquidglass.gemini.system.OverlayServiceHealth
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverlayHealthRecoveryCard(
    diagnostics: OverlayDiagnosticsSnapshot,
    overlayMasterEnabled: Boolean,
    safeGlassMode: Boolean,
    coexistenceMode: GeminiCoexistenceMode,
    canDrawOverlays: Boolean,
    isAccessibilityEnabled: Boolean,
    hasMicPermission: Boolean,
    hasNotificationPermission: Boolean,
    isBatteryUnrestricted: Boolean,
    onToggleOverlayMaster: (Boolean) -> Unit,
    onForceResetOrb: () -> Unit,
    onToggleSafeGlassMode: (Boolean) -> Unit,
    onToggleAutoHideGemini: (Boolean) -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenAssistSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val healthColor = when (diagnostics.serviceHealth) {
        OverlayServiceHealth.RUNNING -> EmeraldLive
        OverlayServiceHealth.STOPPED -> PrismAmber
        OverlayServiceHealth.CRASHED -> CrimsonAlert
    }

    LiquidGlassPanel(
        modifier = modifier
            .fillMaxWidth()
            .testTag("overlay_health_recovery_card"),
        cornerRadius = 24.dp,
        tint = Color(0xFF0A0F1A),
        elevated = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row with live status pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HealthAndSafety,
                        contentDescription = "Overlay health and recovery",
                        tint = PrismCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Health & Recovery",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "S21 FE · One UI 8.0 Live Telemetry",
                            color = ChromeMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(healthColor.copy(alpha = 0.16f))
                        .border(1.dp, healthColor.copy(alpha = 0.45f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(healthColor)
                    )
                    Text(
                        text = diagnostics.serviceHealth.label,
                        color = healthColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Live Telemetry Matrix
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassWell(cornerRadius = 16.dp)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TelemetryRow(
                    label = "UI State",
                    value = diagnostics.currentUiState.name,
                    valueColor = Color.White
                )
                TelemetryRow(
                    label = "Window Size",
                    value = String.format(
                        Locale.US,
                        "%dx%d px (%.0fx%.0f dp)",
                        diagnostics.windowWidthPx,
                        diagnostics.windowHeightPx,
                        diagnostics.windowWidthDp,
                        diagnostics.windowHeightDp
                    ),
                    valueColor = PrismCyan
                )
                TelemetryRow(
                    label = "Gravity / Offset",
                    value = "${diagnostics.gravityLabel} (${diagnostics.windowX}, ${diagnostics.windowY})",
                    valueColor = ChromeSilver
                )
                TelemetryRow(
                    label = "Cutout Rect",
                    value = diagnostics.detectedCutoutRect,
                    valueColor = PrismCyan
                )
                TelemetryRow(
                    label = "Root Alpha",
                    value = String.format(Locale.US, "%.2f", diagnostics.rootAlpha),
                    valueColor = if (diagnostics.rootAlpha < 0.99f) PrismAmber else EmeraldLive
                )
                TelemetryRow(
                    label = "Window Flags",
                    value = diagnostics.decodedFlags,
                    valueColor = ChromeSilver
                )
                TelemetryRow(
                    label = "Backdrop",
                    value = diagnostics.backdropBackend,
                    valueColor = if (safeGlassMode) PrismAmber else PrismCyan
                )
                TelemetryRow(
                    label = "Shader",
                    value = diagnostics.shaderStatus,
                    valueColor = if (diagnostics.isShaderFallbackActive) PrismAmber else EmeraldLive
                )
                TelemetryRow(
                    label = "Microphone",
                    value = if (diagnostics.isMicActive) "Listening (${diagnostics.micDetail})" else "Idle (${diagnostics.micDetail})",
                    valueColor = if (diagnostics.isMicActive) EmeraldLive else ChromeSilver
                )
            }

            // Last Caught Exception + Copy Logs button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(
                        1.dp,
                        if (diagnostics.lastException == "None") Color.White.copy(alpha = 0.10f)
                        else CrimsonAlert.copy(alpha = 0.45f),
                        RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Last Exception",
                        color = ChromeMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 46.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = diagnostics.lastException,
                            color = if (diagnostics.lastException == "None") ChromeSilver else CrimsonAlert,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 14.sp
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable {
                            copyDiagnosticsToClipboard(context, diagnostics.formatForClipboard())
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("copy_diagnostic_logs_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy diagnostic logs",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Copy Logs",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // One-tap Force Reset Orb button (guaranteed 48dp+ touch target)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(AppleBlue.copy(alpha = 0.24f))
                    .border(1.dp, PrismCyan.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    .clickable(onClick = onForceResetOrb)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("force_reset_orb_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Force Reset Orb to safe defaults",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Reset Orb Defaults (112×118dp @ y=0)",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Master Overlay Active toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Overlay Active",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Master switch for the floating Liquid Glass system overlay",
                        color = ChromeMuted,
                        fontSize = 11.sp,
                        lineHeight = 14.sp
                    )
                }
                Switch(
                    checked = overlayMasterEnabled,
                    onCheckedChange = onToggleOverlayMaster,
                    modifier = Modifier.testTag("overlay_master_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = EmeraldLive
                    )
                )
            }

            // Safe Glass Mode toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = "Safe Glass Mode",
                        tint = if (safeGlassMode) PrismAmber else PrismCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Safe Glass Mode",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Disables screen capture & AGSL; uses crisp fail-safe Compose glass",
                            color = ChromeMuted,
                            fontSize = 11.sp,
                            lineHeight = 14.sp
                        )
                    }
                }
                Switch(
                    checked = safeGlassMode,
                    onCheckedChange = onToggleSafeGlassMode,
                    modifier = Modifier.testTag("safe_glass_mode_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = PrismAmber
                    )
                )
            }

            // Auto-hide when Google Gemini app opens toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-hide when Google Gemini opens",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Stops mic & hides Orb whenever com.google.android.apps.bard is active",
                        color = ChromeMuted,
                        fontSize = 11.sp,
                        lineHeight = 14.sp
                    )
                }
                Switch(
                    checked = coexistenceMode == GeminiCoexistenceMode.AUTO_HIDE,
                    onCheckedChange = onToggleAutoHideGemini,
                    modifier = Modifier.testTag("auto_hide_gemini_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = EmeraldLive
                    )
                )
            }

            // Permission & Samsung Battery Deep-Link Checklist
            Text(
                text = "Permissions & Samsung Battery Checklist",
                color = ChromeSilver,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChecklistPillButton(
                    label = "Overlay",
                    granted = canDrawOverlays,
                    tag = "checklist_overlay_perm",
                    onClick = { openOverlayPermissionSettings(context) }
                )
                ChecklistPillButton(
                    label = "Accessibility",
                    granted = isAccessibilityEnabled,
                    tag = "checklist_accessibility_perm",
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
                ChecklistPillButton(
                    label = "Assistant",
                    granted = true,
                    tag = "checklist_assistant_settings",
                    onClick = onOpenAssistSettings
                )
                ChecklistPillButton(
                    label = "Mic",
                    granted = hasMicPermission,
                    tag = "checklist_mic_perm",
                    onClick = onRequestMicPermission
                )
                ChecklistPillButton(
                    label = "Notifications",
                    granted = hasNotificationPermission,
                    tag = "checklist_notif_perm",
                    onClick = onRequestNotificationPermission
                )
                ChecklistPillButton(
                    label = "Unrestricted Battery",
                    granted = isBatteryUnrestricted,
                    tag = "checklist_battery_opt",
                    onClick = { openBatteryUnrestrictedSettings(context) }
                )
            }
        }
    }
}

@Composable
private fun TelemetryRow(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = ChromeMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.horizontalScroll(rememberScrollState())
        )
    }
}

@Composable
private fun ChecklistPillButton(
    label: String,
    granted: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val accent = if (granted) EmeraldLive else PrismAmber
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
            contentDescription = "$label status",
            tint = accent,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

private fun copyDiagnosticsToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("LiquidGlassGemini Diagnostics", text))
    Toast.makeText(context, "Diagnostic logs copied", Toast.LENGTH_SHORT).show()
}

private fun openOverlayPermissionSettings(context: Context) {
    val uri = Uri.parse("package:${context.packageName}")
    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun openBatteryUnrestrictedSettings(context: Context) {
    val pkgUri = Uri.parse("package:${context.packageName}")
    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val opened = runCatching { context.startActivity(direct) }.isSuccess
    if (!opened) {
        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
    }
}
