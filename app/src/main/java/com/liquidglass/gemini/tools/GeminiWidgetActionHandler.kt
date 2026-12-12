package com.liquidglass.gemini.tools

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import com.liquidglass.gemini.model.GeminiWidgetAction
import com.liquidglass.gemini.model.GeminiWidgetType
import com.liquidglass.gemini.model.RichWidgetData
import kotlin.math.max

data class WidgetActionOutcome(
    val updatedWidget: RichWidgetData? = null,
    val statusBadge: String? = null
)

object GeminiWidgetActionHandler {

    fun parseMmSsToSeconds(text: String, fallbackSeconds: Int = 300): Int {
        val parts = text.trim().split(":")
        if (parts.size == 2) {
            val mins = parts[0].toIntOrNull()
            val secs = parts[1].toIntOrNull()
            if (mins != null && secs != null && mins >= 0 && secs in 0..59) {
                return (mins * 60 + secs).coerceAtLeast(1)
            }
        } else if (parts.size == 3) {
            val hours = parts[0].toIntOrNull()
            val mins = parts[1].toIntOrNull()
            val secs = parts[2].toIntOrNull()
            if (hours != null && mins != null && secs != null && hours >= 0 && mins in 0..59 && secs in 0..59) {
                return (hours * 3600 + mins * 60 + secs).coerceAtLeast(1)
            }
        }
        return fallbackSeconds
    }

    fun tickTimerWidgetOneSecond(widget: RichWidgetData?): RichWidgetData? {
        if (widget == null || widget.type != GeminiWidgetType.TIMER || !widget.isActive) return null
        if (widget.durationSeconds <= 0) {
            return widget.copy(
                isActive = false,
                centerLabel = "Done",
                badge = "Done",
                primaryValue = "00:00",
                leftScore = "00:00",
                progress = 0f
            )
        }
        val nextSec = (widget.durationSeconds - 1).coerceAtLeast(0)
        val totalSec = max(parseMmSsToSeconds(widget.rightScore, nextSec.coerceAtLeast(1)), nextSec.coerceAtLeast(1))
        val formatted = PersonalContextTools.formatDurationMmSs(nextSec)
        val done = nextSec == 0
        return widget.copy(
            durationSeconds = nextSec,
            leftScore = formatted,
            primaryValue = formatted,
            progress = (nextSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f),
            isActive = !done,
            centerLabel = if (done) "Done" else "Active",
            badge = if (done) "Done" else "Running"
        )
    }

    fun applyAction(
        context: Context,
        currentWidget: RichWidgetData?,
        action: GeminiWidgetAction
    ): WidgetActionOutcome {
        return when (action) {
            GeminiWidgetAction.ToggleTimerPlayPause -> {
                val widget = currentWidget ?: return WidgetActionOutcome()
                val totalSec = parseMmSsToSeconds(widget.rightScore, 300)
                val wasCompleted = widget.durationSeconds <= 0
                val nextActive = if (wasCompleted) true else !widget.isActive
                val nextSec = if (wasCompleted) totalSec else widget.durationSeconds
                val formatted = PersonalContextTools.formatDurationMmSs(nextSec)
                WidgetActionOutcome(
                    updatedWidget = widget.copy(
                        durationSeconds = nextSec,
                        leftScore = formatted,
                        primaryValue = formatted,
                        progress = (nextSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f),
                        isActive = nextActive,
                        centerLabel = if (nextActive) "Active" else "Paused",
                        badge = if (nextActive) "Running" else "Paused"
                    ),
                    statusBadge = when {
                        wasCompleted -> "Timer restarted"
                        nextActive -> "Timer running"
                        else -> "Timer paused"
                    }
                )
            }

            GeminiWidgetAction.ResetTimer -> {
                val widget = currentWidget ?: return WidgetActionOutcome()
                val totalSec = parseMmSsToSeconds(widget.rightScore, 300)
                val formatted = PersonalContextTools.formatDurationMmSs(totalSec)
                WidgetActionOutcome(
                    updatedWidget = widget.copy(
                        durationSeconds = totalSec,
                        leftScore = formatted,
                        primaryValue = formatted,
                        progress = 1f,
                        isActive = false,
                        centerLabel = "Paused",
                        badge = "Reset"
                    ),
                    statusBadge = "Timer reset"
                )
            }

            GeminiWidgetAction.AddTimerMinute -> {
                val widget = currentWidget ?: return WidgetActionOutcome()
                val nextSec = (widget.durationSeconds + 60).coerceAtLeast(60)
                val totalSec = max(parseMmSsToSeconds(widget.rightScore, nextSec), nextSec)
                val formatted = PersonalContextTools.formatDurationMmSs(nextSec)
                val totalFormatted = PersonalContextTools.formatDurationMmSs(totalSec)
                val keepActive = widget.isActive
                WidgetActionOutcome(
                    updatedWidget = widget.copy(
                        durationSeconds = nextSec,
                        leftScore = formatted,
                        primaryValue = formatted,
                        rightScore = totalFormatted,
                        secondaryValue = "$totalFormatted total",
                        progress = (nextSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f),
                        centerLabel = if (keepActive) "Active" else "Paused",
                        badge = if (keepActive) "Running" else "+1 min"
                    ),
                    statusBadge = "+1 min added"
                )
            }

            GeminiWidgetAction.MediaPlayPause -> {
                dispatchSystemMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                val widget = currentWidget ?: return WidgetActionOutcome(statusBadge = "Media toggled")
                val nextActive = !widget.isActive
                WidgetActionOutcome(
                    updatedWidget = widget.copy(
                        isActive = nextActive,
                        centerLabel = if (nextActive) "Playing" else "Paused",
                        badge = if (nextActive) "Playing" else "Paused"
                    ),
                    statusBadge = if (nextActive) "Playing media" else "Media paused"
                )
            }

            GeminiWidgetAction.MediaNext -> {
                dispatchSystemMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
                val widget = currentWidget ?: return WidgetActionOutcome(statusBadge = "Next track")
                WidgetActionOutcome(
                    updatedWidget = widget.copy(
                        isActive = true,
                        centerLabel = "Playing",
                        badge = "Next"
                    ),
                    statusBadge = "Skipped track"
                )
            }

            GeminiWidgetAction.ToggleSmartDevice -> {
                val widget = currentWidget ?: return WidgetActionOutcome()
                val nextActive = !widget.isActive
                WidgetActionOutcome(
                    updatedWidget = widget.copy(
                        isActive = nextActive,
                        badge = if (nextActive) "ON" else "OFF",
                        centerLabel = if (nextActive) "Active" else "Standby"
                    ),
                    statusBadge = "${widget.title.ifBlank { "Device" }} ${if (nextActive) "ON" else "OFF"}"
                )
            }

            is GeminiWidgetAction.OpenActionUri -> {
                val launched = runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(action.uri)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
                WidgetActionOutcome(
                    statusBadge = if (launched) "Opened ${action.label}" else "Action unavailable"
                )
            }
        }
    }

    fun playTimerCompletionTone(context: Context) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager?.ringerMode == AudioManager.RINGER_MODE_SILENT) return
        runCatching {
            val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 72)
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 320)
            Handler(Looper.getMainLooper()).postDelayed({
                runCatching { toneGen.release() }
            }, 600L)
        }
    }

    private fun dispatchSystemMediaKey(context: Context, keyCode: Int) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val now = SystemClock.uptimeMillis()
        runCatching {
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        }
    }
}
