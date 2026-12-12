package com.liquidglass.gemini.system

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Immutable
data class CapturedVisualFrame(
    val jpegBytes: ByteArray,
    val previewBitmap: Bitmap?,
    val semantics: VisualSemanticsReport,
    val combinedContextPrompt: String,
    val ambientPrimaryArgb: Int,
    val ambientAccentArgb: Int,
    val capturedAtMs: Long = System.currentTimeMillis()
)

@Immutable
data class ScreenCaptureSessionState(
    val isCapturing: Boolean = false,
    val captureMode: ScreenCaptureMode = ScreenCaptureMode.CONTINUOUS_LIVE,
    val captureWidth: Int = 0,
    val captureHeight: Int = 0,
    val capturedFrameCount: Int = 0,
    val lastCaptureAtMs: Long = 0L,
    val lastVisualDelta: Float = 0f,
    val isContentVisible: Boolean = true,
    val latestSemantics: VisualSemanticsReport? = null,
    val latestPreviewBitmap: Bitmap? = null,
    val latestJpegBytes: ByteArray? = null,
    val latestCombinedPrompt: String = "",
    val statusMessage: String = "Standby · Grant screen capture to share live visual state"
)

/**
 * Process-local reactive bridge between [com.liquidglass.gemini.service.ScreenContextCaptureService],
 * [com.liquidglass.gemini.service.LiquidGlassOverlayService], and [com.liquidglass.gemini.viewmodel.SetupViewModel].
 */
object ScreenCaptureRuntimeBus {

    private val _state = MutableStateFlow(ScreenCaptureSessionState())
    val state: StateFlow<ScreenCaptureSessionState> = _state.asStateFlow()

    private val _frames = MutableSharedFlow<CapturedVisualFrame>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val frames: SharedFlow<CapturedVisualFrame> = _frames.asSharedFlow()

    fun onSessionStarted(width: Int, height: Int, mode: ScreenCaptureMode) {
        _state.update {
            it.copy(
                isCapturing = true,
                captureMode = mode,
                captureWidth = width,
                captureHeight = height,
                isContentVisible = true,
                statusMessage = "MediaProjection active (${width}×${height}) · ${mode.displayName}"
            )
        }
    }

    fun onSessionResized(width: Int, height: Int) {
        _state.update {
            it.copy(
                captureWidth = width,
                captureHeight = height,
                statusMessage = "Projection resized (${width}×${height})"
            )
        }
    }

    fun onContentVisibilityChanged(isVisible: Boolean) {
        _state.update {
            it.copy(
                isContentVisible = isVisible,
                statusMessage = if (isVisible) {
                    "MediaProjection live · Sharing screen state"
                } else {
                    "Captured window hidden · Paused"
                }
            )
        }
    }

    fun updateCaptureMode(mode: ScreenCaptureMode) {
        _state.update {
            it.copy(
                captureMode = mode,
                statusMessage = if (it.isCapturing) {
                    "MediaProjection active · ${mode.displayName}"
                } else {
                    it.statusMessage
                }
            )
        }
    }

    fun publishFrame(frame: CapturedVisualFrame) {
        _state.update { current ->
            current.copy(
                isCapturing = true,
                capturedFrameCount = current.capturedFrameCount + 1,
                lastCaptureAtMs = frame.capturedAtMs,
                lastVisualDelta = frame.semantics.visualDelta,
                latestSemantics = frame.semantics,
                latestPreviewBitmap = frame.previewBitmap ?: current.latestPreviewBitmap,
                latestJpegBytes = frame.jpegBytes,
                latestCombinedPrompt = frame.combinedContextPrompt,
                statusMessage = "${frame.semantics.layoutArchetype} · ${frame.semantics.themePolarity}"
            )
        }
        _frames.tryEmit(frame)
    }

    fun onSessionStopped(reason: String = "Screen capture stopped") {
        _state.update {
            it.copy(
                isCapturing = false,
                isContentVisible = false,
                statusMessage = reason
            )
        }
    }

    fun onSessionError(message: String) {
        _state.update {
            it.copy(
                isCapturing = false,
                statusMessage = message
            )
        }
    }
}
