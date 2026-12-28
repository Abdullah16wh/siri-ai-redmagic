package com.liquidglass.gemini.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.liquidglass.gemini.model.OverlayRuntimeBus
import com.liquidglass.gemini.shader.BackdropBlurProcessor
import com.liquidglass.gemini.system.AmbientWallpaperTracker
import com.liquidglass.gemini.system.CapturedVisualFrame
import com.liquidglass.gemini.system.RenderPerfProfile
import com.liquidglass.gemini.system.ScreenCaptureMode
import com.liquidglass.gemini.system.ScreenCaptureRuntimeBus
import com.liquidglass.gemini.system.VisualSemanticsAnalyzer
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Android 14/15 compliant `mediaProjection` Foreground Service that captures the live display
 * (or single shared app window) into an [ImageReader] surface, extracts visual UI semantics via
 * [VisualSemanticsAnalyzer], merges them with live Accessibility UI semantics, and publishes
 * frames & structured context to [ScreenCaptureRuntimeBus] for the Gemini assistant.
 */
class ScreenContextCaptureService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private val isProcessingFrame = AtomicBoolean(false)
    private val forceNextCapture = AtomicBoolean(true)

    @Volatile
    private var captureMode: ScreenCaptureMode = ScreenCaptureMode.CONTINUOUS_LIVE
    @Volatile
    private var lastPublishMs: Long = 0L
    @Volatile
    private var previousLumaGrid: FloatArray? = null
    @Volatile
    private var currentCaptureWidth: Int = 720
    @Volatile
    private var currentCaptureHeight: Int = 1280
    @Volatile
    private var currentDensityDpi: Int = 320
    @Volatile
    private var isScreenInteractive: Boolean = true
    private var screenStateReceiverRegistered: Boolean = false

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    forceNextCapture.set(false)
                    captureHandler?.removeCallbacksAndMessages(null)
                    Log.d(TAG, "Display turned off; pausing MediaProjection frame sampling")
                }
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                }
            }
        }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.d(TAG, "MediaProjection stopped by user or system")
            stopProjectionAndSelf("Screen sharing stopped")
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width <= 0 || height <= 0) return
            val (scaledW, scaledH) = scaleToCaptureBounds(width, height)
            if (scaledW == currentCaptureWidth && scaledH == currentCaptureHeight) return
            Log.d(TAG, "Captured content resized: ${width}x${height} -> ${scaledW}x${scaledH}")
            captureHandler?.post {
                resizeProjectionSurface(scaledW, scaledH)
            }
        }

        override fun onCapturedContentVisibilityChanged(isVisible: Boolean) {
            ScreenCaptureRuntimeBus.onContentVisibilityChanged(isVisible)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val modeName = intent.getStringExtra(EXTRA_CAPTURE_MODE)
                captureMode = modeName
                    ?.let { runCatching { ScreenCaptureMode.valueOf(it) }.getOrNull() }
                    ?: ScreenCaptureMode.CONTINUOUS_LIVE

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    ScreenCaptureRuntimeBus.onSessionError("Screen capture permission was not granted.")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startProjectionSession(resultCode, resultData)
            }

            ACTION_CAPTURE_NOW -> {
                forceNextCapture.set(true)
                captureHandler?.post {
                    drainLatestImageIfAvailable()
                }
            }

            ACTION_SET_MODE -> {
                val modeName = intent.getStringExtra(EXTRA_CAPTURE_MODE)
                val parsed = modeName?.let { runCatching { ScreenCaptureMode.valueOf(it) }.getOrNull() }
                if (parsed != null) {
                    captureMode = parsed
                    ScreenCaptureRuntimeBus.updateCaptureMode(parsed)
                    if (parsed == ScreenCaptureMode.CONTINUOUS_LIVE) {
                        forceNextCapture.set(true)
                        captureHandler?.post { drainLatestImageIfAvailable() }
                    }
                }
            }

            ACTION_STOP -> {
                stopProjectionAndSelf("Screen context capture stopped")
            }

            else -> {
                if (mediaProjection == null) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        val powerManager = getSystemService(PowerManager::class.java)
        isScreenInteractive = powerManager?.isInteractive != false
        registerScreenStateReceiver()
    }

    override fun onDestroy() {
        unregisterScreenStateReceiver()
        releaseResources()
        super.onDestroy()
    }

    private fun registerScreenStateReceiver() {
        if (screenStateReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenStateReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenStateReceiver, filter)
            }
            screenStateReceiverRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to register screen state receiver", e)
        }
    }

    private fun unregisterScreenStateReceiver() {
        if (!screenStateReceiverRegistered) return
        screenStateReceiverRegistered = false
        try {
            unregisterReceiver(screenStateReceiver)
        } catch (_: Exception) {
        }
    }

    private fun startProjectionSession(resultCode: Int, resultData: Intent) {
        try {
            ensureNotificationChannel()
            val notification = buildForegroundNotification()
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } catch (e: Exception) {
            Log.e(TAG, "Unable to enter mediaProjection foreground state", e)
            ScreenCaptureRuntimeBus.onSessionError("Foreground screen capture could not start: ${e.localizedMessage}")
            stopSelf()
            return
        }

        releaseResources()

        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        val projection = try {
            projectionManager?.getMediaProjection(resultCode, resultData)
        } catch (e: Exception) {
            Log.e(TAG, "getMediaProjection failed", e)
            null
        }

        if (projection == null) {
            ScreenCaptureRuntimeBus.onSessionError("MediaProjection token expired. Tap Start Capture again.")
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val thread = HandlerThread("ScreenContextProjection").apply { start() }
        val handler = Handler(thread.looper)
        captureThread = thread
        captureHandler = handler
        mediaProjection = projection
        previousLumaGrid = null
        lastPublishMs = 0L
        forceNextCapture.set(true)

        // Android 14+ requires registering MediaProjection.Callback BEFORE createVirtualDisplay()
        projection.registerCallback(projectionCallback, handler)

        val (rawWidth, rawHeight, densityDpi) = resolveDisplayBounds()
        val (scaledW, scaledH) = scaleToCaptureBounds(rawWidth, rawHeight)
        currentCaptureWidth = scaledW
        currentCaptureHeight = scaledH
        currentDensityDpi = densityDpi

        try {
            val reader = createImageReader(scaledW, scaledH, handler)
            imageReader = reader
            virtualDisplay = projection.createVirtualDisplay(
                VIRTUAL_DISPLAY_NAME,
                scaledW,
                scaledH,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
            ScreenCaptureRuntimeBus.onSessionStarted(scaledW, scaledH, captureMode)
        } catch (e: Exception) {
            Log.e(TAG, "createVirtualDisplay failed", e)
            ScreenCaptureRuntimeBus.onSessionError("Failed to start virtual display: ${e.localizedMessage}")
            stopProjectionAndSelf("Screen capture failed to start")
        }
    }

    private fun createImageReader(width: Int, height: Int, handler: Handler): ImageReader {
        return ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2).apply {
            setOnImageAvailableListener({ reader ->
                handleImageAvailable(reader)
            }, handler)
        }
    }

    private fun resizeProjectionSurface(newWidth: Int, newHeight: Int) {
        val display = virtualDisplay ?: return
        val handler = captureHandler ?: return
        try {
            val oldReader = imageReader
            val newReader = createImageReader(newWidth, newHeight, handler)
            imageReader = newReader
            currentCaptureWidth = newWidth
            currentCaptureHeight = newHeight
            display.resize(newWidth, newHeight, currentDensityDpi)
            display.surface = newReader.surface
            oldReader?.setOnImageAvailableListener(null, null)
            oldReader?.close()
            forceNextCapture.set(true)
            ScreenCaptureRuntimeBus.onSessionResized(newWidth, newHeight)
        } catch (e: Exception) {
            Log.w(TAG, "Failed resizing MediaProjection surface", e)
        }
    }

    private fun drainLatestImageIfAvailable() {
        val reader = imageReader ?: return
        handleImageAvailable(reader)
    }

    private fun handleImageAvailable(reader: ImageReader) {
        val image = try {
            reader.acquireLatestImage()
        } catch (_: Exception) {
            null
        } ?: return

        val forced = forceNextCapture.get()
        val now = System.currentTimeMillis()

        // Pause backdrop sampling completely when the display is off (critical for S21 FE / Mali-G78 battery)
        val powerManager = getSystemService(PowerManager::class.java)
        if (!isScreenInteractive || (powerManager != null && !powerManager.isInteractive)) {
            image.close()
            return
        }

        // In ON_DEMAND mode, discard unrequested frames quickly to stay zero-overhead
        if (captureMode == ScreenCaptureMode.ON_DEMAND && !forced) {
            image.close()
            return
        }

        // Enforce a hard <=15 Hz ceiling (66ms) even on forced captures and gentle throttling on continuous scans
        val minInterval = if (forced) MIN_FORCED_INTERVAL_MS else CONTINUOUS_MIN_INTERVAL_MS
        if ((now - lastPublishMs) < minInterval) {
            image.close()
            return
        }

        if (!isProcessingFrame.compareAndSet(false, true)) {
            image.close()
            return
        }

        try {
            val bitmap = imageToBitmap(image) ?: return
            try {
                val (report, lumaGrid) = VisualSemanticsAnalyzer.analyzeBitmap(
                    bitmap = bitmap,
                    previousLumaGrid = previousLumaGrid,
                    capturedAtMs = now
                )
                val shouldPublish = VisualSemanticsAnalyzer.shouldPublishFrame(
                    visualDelta = report.visualDelta,
                    elapsedSinceLastPublishMs = now - lastPublishMs,
                    force = forced,
                    minIntervalMs = CONTINUOUS_MIN_INTERVAL_MS
                )
                if (!shouldPublish) {
                    return
                }

                forceNextCapture.set(false)
                previousLumaGrid = lumaGrid
                lastPublishMs = now

                val jpegBytes = compressBitmapToJpeg(bitmap)
                val palette = AmbientWallpaperTracker.extractFromBitmap(bitmap)
                val previewBitmap = createPreviewCopy(bitmap)
                val accessibilitySummary = OverlayRuntimeBus.state.value.screenContextSummary
                val mergedContext = VisualSemanticsAnalyzer.mergeAccessibilityAndVisualContext(
                    accessibilitySummary = accessibilitySummary,
                    visualReport = report,
                    captureMode = captureMode
                )

                ScreenCaptureRuntimeBus.publishFrame(
                    CapturedVisualFrame(
                        jpegBytes = jpegBytes,
                        previewBitmap = previewBitmap,
                        semantics = report,
                        combinedContextPrompt = mergedContext,
                        ambientPrimaryArgb = palette.primaryArgb,
                        ambientAccentArgb = palette.accentArgb,
                        capturedAtMs = now
                    )
                )
            } finally {
                bitmap.recycle()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error processing MediaProjection frame", e)
        } finally {
            try {
                image.close()
            } catch (_: Exception) {
            }
            isProcessingFrame.set(false)
        }
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer ?: return null
        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0) return null

        val pixelStride = plane.pixelStride.coerceAtLeast(4)
        val rowStride = plane.rowStride
        val rowPadding = (rowStride - pixelStride * width).coerceAtLeast(0)
        val paddedWidth = width + rowPadding / pixelStride

        val rawBitmap = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
        rawBitmap.copyPixelsFromBuffer(buffer)
        return if (paddedWidth == width) {
            rawBitmap
        } else {
            val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, width, height)
            rawBitmap.recycle()
            cropped
        }
    }

    private fun compressBitmapToJpeg(source: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        source.compress(Bitmap.CompressFormat.JPEG, 74, out)
        return out.toByteArray()
    }

    private fun createPreviewCopy(source: Bitmap): Bitmap {
        // source is already downscaled to ~0.25x-0.35x display size by scaleToCaptureBounds;
        // apply fast 2-pass frosted blur and return an immutable ARGB_8888 bitmap for BitmapShader.
        return BackdropBlurProcessor.prepareGlassBackdrop(
            source = source,
            targetScale = 1.0f,
            blurRadiusPx = BackdropBlurProcessor.DEFAULT_BLUR_RADIUS_PX,
            maxDim = 540
        )
    }

    private fun resolveDisplayBounds(): Triple<Int, Int, Int> {
        val wm = getSystemService(WindowManager::class.java)
        val bounds = wm?.maximumWindowMetrics?.bounds
        val width = bounds?.width()?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels.coerceAtLeast(720)
        val height = bounds?.height()?.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels.coerceAtLeast(1280)
        val dpi = resources.displayMetrics.densityDpi.coerceAtLeast(160)
        return Triple(width, height, dpi)
    }

    private fun scaleToCaptureBounds(width: Int, height: Int): Pair<Int, Int> {
        val hwCap = if (RenderPerfProfile.useLightweightShaderPath) {
            540
        } else {
            MAX_CAPTURE_DIMENSION
        }
        val scale = minOf(0.5f, hwCap.toFloat() / max(width, height).coerceAtLeast(1))
        val w = ((width * scale).roundToInt().coerceAtLeast(64) / 2) * 2
        val h = ((height * scale).roundToInt().coerceAtLeast(64) / 2) * 2
        return w.coerceAtLeast(64) to h.coerceAtLeast(64)
    }

    private fun stopProjectionAndSelf(reason: String) {
        releaseResources()
        ScreenCaptureRuntimeBus.onSessionStopped(reason)
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        stopSelf()
    }

    private fun releaseResources() {
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null

        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (_: Exception) {
        }
        imageReader = null

        val proj = mediaProjection
        mediaProjection = null
        if (proj != null) {
            try {
                proj.unregisterCallback(projectionCallback)
            } catch (_: Exception) {
            }
            try {
                proj.stop()
            } catch (_: Exception) {
            }
        }

        captureHandler?.removeCallbacksAndMessages(null)
        captureHandler = null
        try {
            captureThread?.quitSafely()
        } catch (_: Exception) {
        }
        captureThread = null
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.screen_capture_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.screen_capture_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildForegroundNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val openPending = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ScreenContextCaptureService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            101,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val captureNowIntent = Intent(this, ScreenContextCaptureService::class.java).apply {
            action = ACTION_CAPTURE_NOW
        }
        val captureNowPending = PendingIntent.getService(
            this,
            102,
            captureNowIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.screen_capture_notif_title))
            .setContentText(getString(R.string.screen_capture_notif_body))
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.screen_capture_action_capture), captureNowPending)
            .addAction(0, getString(R.string.screen_capture_action_stop), stopPending)
            .build()
    }

    companion object {
        private const val TAG = "ScreenContextCapture"
        private const val CHANNEL_ID = "screen_context_capture_channel"
        private const val NOTIFICATION_ID = 4401
        private const val VIRTUAL_DISPLAY_NAME = "LiquidGlassScreenSemantics"
        private const val MAX_CAPTURE_DIMENSION = 768
        private const val MIN_FORCED_INTERVAL_MS = 66L
        private const val CONTINUOUS_MIN_INTERVAL_MS = 1400L

        const val ACTION_START = "com.liquidglass.gemini.action.START_SCREEN_CAPTURE"
        const val ACTION_STOP = "com.liquidglass.gemini.action.STOP_SCREEN_CAPTURE"
        const val ACTION_CAPTURE_NOW = "com.liquidglass.gemini.action.CAPTURE_SCREEN_NOW"
        const val ACTION_SET_MODE = "com.liquidglass.gemini.action.SET_SCREEN_CAPTURE_MODE"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_CAPTURE_MODE = "extra_capture_mode"

        fun start(
            context: Context,
            resultCode: Int,
            resultData: Intent,
            mode: ScreenCaptureMode = ScreenCaptureMode.CONTINUOUS_LIVE
        ) {
            val intent = Intent(context, ScreenContextCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
                putExtra(EXTRA_CAPTURE_MODE, mode.name)
            }
            context.startForegroundService(intent)
        }

        fun requestImmediateCapture(context: Context) {
            if (!ScreenCaptureRuntimeBus.state.value.isCapturing) return
            val intent = Intent(context, ScreenContextCaptureService::class.java).apply {
                action = ACTION_CAPTURE_NOW
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun updateMode(context: Context, mode: ScreenCaptureMode) {
            ScreenCaptureRuntimeBus.updateCaptureMode(mode)
            if (!ScreenCaptureRuntimeBus.state.value.isCapturing) return
            val intent = Intent(context, ScreenContextCaptureService::class.java).apply {
                action = ACTION_SET_MODE
                putExtra(EXTRA_CAPTURE_MODE, mode.name)
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenContextCaptureService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                ScreenCaptureRuntimeBus.onSessionStopped("Screen context capture stopped")
            }
        }
    }
}
