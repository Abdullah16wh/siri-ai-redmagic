package com.liquidglass.gemini.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.ui.theme.LiquidGlassGeminiTheme
import com.liquidglass.gemini.live.AudioSpectrumAnalyzer
import com.liquidglass.gemini.live.GeminiLiveClient
import com.liquidglass.gemini.live.GeminiRestClient
import com.liquidglass.gemini.model.AiEngineMode
import com.liquidglass.gemini.model.ConversationStore
import com.liquidglass.gemini.model.GeminiCoexistenceMode
import com.liquidglass.gemini.model.GeminiWidgetAction
import com.liquidglass.gemini.model.GeminiWidgetType
import com.liquidglass.gemini.model.HapticPatternStyle
import com.liquidglass.gemini.model.OverlayGeometryConfig
import com.liquidglass.gemini.model.OverlayMode
import com.liquidglass.gemini.model.OverlayPreferences
import com.liquidglass.gemini.model.OverlayRuntimeBus
import com.liquidglass.gemini.model.VoiceSessionState
import com.liquidglass.gemini.photos.PhotoEmbeddingIndexStore
import com.liquidglass.gemini.photos.PhotoEmbeddingIndexer
import com.liquidglass.gemini.shader.BackdropBlurProcessor
import com.liquidglass.gemini.shader.TouchRippleController
import com.liquidglass.gemini.system.AmbientWallpaperTracker
import com.liquidglass.gemini.system.DisplayRefreshHelper
import com.liquidglass.gemini.system.GeminiCoexistencePolicy
import com.liquidglass.gemini.system.GeminiIntelligenceBridge
import com.liquidglass.gemini.system.GeminiIntelligenceSnapshot
import com.liquidglass.gemini.system.OrbHapticEngine
import com.liquidglass.gemini.system.OverlayDiagnostics
import com.liquidglass.gemini.system.OverlayServiceHealth
import com.liquidglass.gemini.system.RenderPerfProfile
import com.liquidglass.gemini.system.ScreenCaptureMode
import com.liquidglass.gemini.system.ScreenCaptureRuntimeBus
import com.liquidglass.gemini.system.ScreenContextExtractor
import com.liquidglass.gemini.system.ScreenContextSnapshot
import com.liquidglass.gemini.system.VisualSemanticsAnalyzer
import com.liquidglass.gemini.tools.GeminiWidgetActionHandler
import com.liquidglass.gemini.ui.FullPageAssistantSheet
import com.liquidglass.gemini.ui.GeminiEdgeMaskView
import com.liquidglass.gemini.ui.GeminiMaskCoverageMode
import com.liquidglass.gemini.ui.LiquidGlassOverlayUI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * AccessibilityService hosting the 3-stage AGSL Liquid Glass overlay via
 * `WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY`:
 *   - Compact Droplet (tap -> captures silent screen refraction & morphs into "Search or Ask" pill)
 *   - "Search or Ask" Pill (type text or tap mic -> queries Gemini Live with screen context)
 *   - Expanded Gemini Glass Card (streaming answer + nested frosted sub-card pill)
 */
class LiquidGlassOverlayService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var windowManager: WindowManager
    private lateinit var preferences: OverlayPreferences
    private lateinit var geminiLiveClient: GeminiLiveClient
    private lateinit var geminiRestClient: GeminiRestClient
    private lateinit var ambientTracker: AmbientWallpaperTracker
    private lateinit var orbHapticEngine: OrbHapticEngine
    private lateinit var photoIndexer: PhotoEmbeddingIndexer
    private lateinit var conversationStore: ConversationStore

    private var lifecycleOwner: OverlayComposeLifecycleOwner? = null
    private var geminiMaskView: GeminiEdgeMaskView? = null
    private var geminiMaskLayoutParams: WindowManager.LayoutParams? = null
    private var overlayView: ComposeView? = null
    private var overlayLayoutParams: WindowManager.LayoutParams? = null

    private var transcriptBuffer = StringBuilder()
    private val siriOverlayAnalyzer = AudioSpectrumAnalyzer()
    private var siriOverlayJob: Job? = null
    private var geminiLiveSyncJob: Job? = null
    private val isCapturingScreenshot = AtomicBoolean(false)
    private val isCapturingPreGeminiSnapshot = AtomicBoolean(false)
    private val isInspectingGemini = AtomicBoolean(false)
    private val overlayRippleController = TouchRippleController()
    @Volatile
    private var cleanPreGeminiBitmap: Bitmap? = null
    @Volatile
    private var blurredPreGeminiBitmap: Bitmap? = null
    @Volatile
    private var lastPreGeminiCaptureMs: Long = 0L
    private var wasImeVisibleInAskBar: Boolean = false
    private var backInvokedCallback: OnBackInvokedCallback? = null
    @Volatile
    private var isGeminiOverlaySheetActive: Boolean = false
    @Volatile
    private var isGeminiLiveSessionActive: Boolean = false
    @Volatile
    private var detectedGeminiLowerTopPx: Int = -1
    @Volatile
    private var orbClockStartNanos: Long = System.nanoTime()
    @Volatile
    private var latestScreenSnapshot: ScreenContextSnapshot? = null
    @Volatile
    private var lastContextExtractionMs: Long = 0L
    @Volatile
    private var lastSentLiveContextHash: Int = 0
    @Volatile
    private var lastGeminiInspectMs: Long = 0L
    @Volatile
    private var awaitingGeminiReplyAtMs: Long = 0L
    @Volatile
    private var pendingGeminiPrompt: String? = null
    @Volatile
    private var pendingGeminiPromptSetAtMs: Long = 0L
    private var geminiDismissRunnable: Runnable? = null
    private var isScreenOffReceiverRegistered: Boolean = false
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                Log.i(TAG, "ACTION_SCREEN_OFF received — releasing mic and restoring overlay alpha")
                stopListeningAndRelease("Screen turned off")
                isCapturingScreenshot.set(false)
                isCapturingPreGeminiSnapshot.set(false)
                overlayView?.alpha = 1f
                OverlayDiagnostics.recordRootAlpha(1f)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        preferences = OverlayPreferences(this)
        geminiRestClient = GeminiRestClient(this)
        orbHapticEngine = OrbHapticEngine(this)
        photoIndexer = PhotoEmbeddingIndexer(this)
        conversationStore = ConversationStore.getInstance(this)

        OverlayRuntimeBus.setServiceActive(true)
        OverlayDiagnostics.recordServiceHealth(OverlayServiceHealth.RUNNING, "Accessibility connected")
        RenderPerfProfile.setUserGraphicsQuality(preferences.getGraphicsQualityTier())
        OverlayRuntimeBus.updateGeometry(preferences.getGeometry())
        OverlayRuntimeBus.updateEngineMode(preferences.getEngineMode())
        OverlayRuntimeBus.updateVoiceConfig(preferences.getVoiceConfig())
        val safeGlassMode = preferences.isSafeGlassMode()
        OverlayRuntimeBus.setSafeGlassMode(safeGlassMode)
        OverlayRuntimeBus.setOverlayMasterEnabled(preferences.isOverlayMasterEnabled())
        OverlayRuntimeBus.setCutoutBottomDp(resolveCutoutSafeTopDp())
        OverlayDiagnostics.recordBackdropBackend(
            if (safeGlassMode) {
                "Safe Glass (blurBehind)"
            } else if (ScreenCaptureRuntimeBus.state.value.isCapturing) {
                "MediaProjection Active"
            } else {
                "Safe Glass (blurBehind)"
            }
        )
        val savedOnlyOnGemini = preferences.isOnlyShowOnGeminiActivation()
        val savedCoexistence = preferences.getGeminiCoexistenceMode()
        val (safeOnlyOnGemini, safeCoexistence) = GeminiCoexistencePolicy.resolveSafeActivationSettings(
            onlyShowOnGeminiActivation = savedOnlyOnGemini,
            coexistenceMode = savedCoexistence
        )
        if (safeOnlyOnGemini != savedOnlyOnGemini) {
            preferences.saveOnlyShowOnGeminiActivation(safeOnlyOnGemini)
        }
        OverlayRuntimeBus.setOnlyShowOnGeminiActivation(safeOnlyOnGemini)
        OverlayRuntimeBus.setGeminiCoexistenceMode(safeCoexistence)
        OverlayRuntimeBus.setAutoScreenContextEnabled(preferences.isAutoScreenContextEnabled())
        OverlayRuntimeBus.setPhotoCrossRefEnabled(preferences.isPhotoCrossRefEnabled())
        OverlayRuntimeBus.updatePhotoIndexStats(
            indexedCount = PhotoEmbeddingIndexStore.getInstance(this).getAllRecords().size
        )
        registerScreenOffReceiver()

        ambientTracker = AmbientWallpaperTracker(this) { palette ->
            OverlayRuntimeBus.update { current ->
                if (current.backdropBitmap == null || current.mode == OverlayMode.COMPACT_DROPLET) {
                    current.copy(
                        ambientPrimaryArgb = palette.primaryArgb,
                        ambientAccentArgb = palette.accentArgb
                    )
                } else {
                    current
                }
            }
        }
        serviceScope.launch(Dispatchers.IO) {
            ambientTracker.start()
        }

        geminiLiveClient = GeminiLiveClient(
            context = this,
            onStateChanged = { voiceState, badge ->
                mainHandler.post {
                    if (voiceState == VoiceSessionState.CONNECTING || voiceState == VoiceSessionState.LISTENING) {
                        orbClockStartNanos = System.nanoTime()
                    }
                    orbHapticEngine.onVoiceStateTransition(
                        nextState = voiceState,
                        config = OverlayRuntimeBus.state.value.voiceConfig
                    )
                    OverlayRuntimeBus.update { current ->
                        current.copy(
                            voiceState = voiceState,
                            statusBadge = badge.orEmpty(),
                            transcriptText = if (voiceState == VoiceSessionState.ERROR && !badge.isNullOrBlank()) {
                                badge
                            } else {
                                current.transcriptText
                            }
                        )
                    }
                }
            },
            onTranscriptDelta = { delta, turnDone ->
                mainHandler.post {
                    if (delta.isNotEmpty()) {
                        transcriptBuffer.append(delta)
                        val text = transcriptBuffer.toString().trim()
                        OverlayRuntimeBus.update {
                            it.copy(
                                mode = when (it.mode) {
                                    OverlayMode.HALF_SHEET -> OverlayMode.HALF_SHEET
                                    OverlayMode.FULL_PAGE -> OverlayMode.FULL_PAGE
                                    else -> OverlayMode.EXPANDED_CARD
                                },
                                transcriptText = text
                            )
                        }
                        syncWindowLayoutForCurrentState()
                    }
                    if (turnDone) {
                        val finalVoiceText = transcriptBuffer.toString().trim()
                        if (finalVoiceText.isNotEmpty() && ::conversationStore.isInitialized) {
                            val busSnap = OverlayRuntimeBus.state.value
                            val saved = conversationStore.recordTurn(
                                threadId = busSnap.activeThreadId,
                                userPrompt = "",
                                geminiResponse = finalVoiceText,
                                widget = busSnap.richWidget,
                                sourceAppLabel = latestScreenSnapshot?.appLabel.orEmpty()
                            )
                            OverlayRuntimeBus.update { it.copy(activeThreadId = saved.id) }
                        }
                        if (transcriptBuffer.length > 600) {
                            transcriptBuffer = StringBuilder(transcriptBuffer.takeLast(320))
                        }
                    }
                }
            },
            onAudioFrame = { level, spectrum ->
                val busSnapshot = OverlayRuntimeBus.state.value
                val wavePhaseRad = ((System.nanoTime() - orbClockStartNanos) / 1_000_000_000f) * 1.65f
                orbHapticEngine.onOrbWaveFrame(
                    voiceState = busSnapshot.voiceState,
                    audioLevel = level,
                    spectrumBands = spectrum,
                    wavePhaseRad = wavePhaseRad,
                    config = busSnapshot.voiceConfig
                )
                OverlayRuntimeBus.update { it.copy(audioLevel = level, audioSpectrum = spectrum) }
            },
            onRichWidget = { widget ->
                mainHandler.post {
                    OverlayRuntimeBus.update {
                        it.copy(
                            mode = when (it.mode) {
                                OverlayMode.HALF_SHEET -> OverlayMode.HALF_SHEET
                                OverlayMode.FULL_PAGE -> OverlayMode.FULL_PAGE
                                else -> OverlayMode.EXPANDED_CARD
                            },
                            richWidget = widget
                        )
                    }
                    syncWindowLayoutForCurrentState()
                }
            },
            onUserTranscriptDelta = { spokenDelta ->
                mainHandler.post {
                    if (spokenDelta.isNotEmpty()) {
                        OverlayRuntimeBus.update { current ->
                            val combined = (current.liveInputTranscript + spokenDelta).trim()
                            current.copy(
                                liveInputTranscript = combined,
                                lastUserPrompt = combined
                            )
                        }
                    }
                }
            },
            onMuteStateChanged = { muted ->
                mainHandler.post {
                    OverlayRuntimeBus.update { current ->
                        current.copy(isMicMuted = muted)
                    }
                }
            }
        )

        attachOverlayWindows()
        observeGeometryAndModeChanges()
        observeForceResetRequests()
        observeMediaProjectionFrames()
        startTimerTickerLoop()
    }

    private fun registerScreenOffReceiver() {
        if (isScreenOffReceiverRegistered) return
        runCatching {
            val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenOffReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenOffReceiver, filter)
            }
            isScreenOffReceiverRegistered = true
        }.onFailure { e ->
            OverlayDiagnostics.recordException("ScreenOffReceiver", e)
        }
    }

    private fun unregisterScreenOffReceiver() {
        if (!isScreenOffReceiverRegistered) return
        runCatching { unregisterReceiver(screenOffReceiver) }
        isScreenOffReceiverRegistered = false
    }

    private fun stopListeningAndRelease(reason: String) {
        stopSiriOverlayPulse()
        if (::geminiLiveClient.isInitialized) {
            geminiLiveClient.stopListeningAndRelease(reason)
        } else {
            OverlayDiagnostics.recordMicStatus(active = false, detail = reason)
        }
        if (::orbHapticEngine.isInitialized) {
            orbHapticEngine.cancelAll()
        }
        OverlayRuntimeBus.update { current ->
            current.copy(
                voiceState = VoiceSessionState.IDLE,
                audioLevel = 0f,
                audioSpectrum = AudioSpectrumAnalyzer.EMPTY_SPECTRUM,
                isMicMuted = false
            )
        }
    }

    private fun performForceResetOrb() {
        Log.i(TAG, "Force Reset Orb triggered — restoring safe S21 FE defaults")
        stopListeningAndRelease("Force Reset")
        isCapturingScreenshot.set(false)
        isCapturingPreGeminiSnapshot.set(false)
        OverlayDiagnostics.clearLastException()
        val safeDefaults = OverlayGeometryConfig(
            offsetX = 0f,
            offsetY = 0f,
            scale = 1.0f,
            orbSizeDp = OverlayDiagnostics.DEFAULT_ORB_DIAMETER_DP,
            orbCrownHeightDp = OverlayDiagnostics.DEFAULT_ORB_CROWN_HEIGHT_DP,
            pillWidthDp = 88f,
            pillHeightDp = 36f,
            orbTopOffsetDp = OverlayDiagnostics.DEFAULT_ORB_TOP_OFFSET_DP,
            offsetBelowCutoutDp = OverlayDiagnostics.DEFAULT_ORB_TOP_OFFSET_DP,
            causticPosition = 0.0f,
            causticStrength = 1.0f,
            topMaskOpacity = 0.98f,
            lowerScrimDarkness = 0.36f
        )
        if (::preferences.isInitialized) {
            preferences.saveGeometry(safeDefaults)
            preferences.saveOverlayMasterEnabled(true)
        }
        OverlayRuntimeBus.update { current ->
            current.copy(
                mode = OverlayMode.COMPACT_DROPLET,
                voiceState = VoiceSessionState.IDLE,
                audioLevel = 0f,
                audioSpectrum = AudioSpectrumAnalyzer.EMPTY_SPECTRUM,
                isInputFocused = false,
                isSuppressedByForegroundGemini = false,
                overlayMasterEnabled = true,
                geometry = safeDefaults
            )
        }
        overlayView?.let { view ->
            view.animate().cancel()
            view.alpha = 1f
            OverlayDiagnostics.recordRootAlpha(1f)
            if (!view.isAttachedToWindow) {
                detachOverlayWindows()
                attachOverlayWindows()
                return
            }
        } ?: run {
            attachOverlayWindows()
            return
        }
        syncWindowLayoutForCurrentState()
    }

    private fun observeForceResetRequests() {
        serviceScope.launch {
            OverlayRuntimeBus.forceResetEpoch
                .drop(1)
                .collect {
                    performForceResetOrb()
                }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        runCatching {
            val busState = OverlayRuntimeBus.state.value
            val eventType = event.eventType
            val pkg = event.packageName?.toString().orEmpty()
            val cls = event.className?.toString().orEmpty()

            val isWindowEvent = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
            val isContentEvent = eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            if (!isWindowEvent && !isContentEvent) return

            if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                Log.d(TAG, "WindowStateChanged pkg=$pkg cls=$cls")
            }

            // 0. Dual-UI Conflict Guard: Auto-hide smoothly whenever Google's standalone Gemini app
            // (`com.google.android.apps.bard`) or Google's native Gemini sheet owns the foreground.
            val isStandaloneBard = GeminiCoexistencePolicy.isStandaloneGoogleGeminiApp(pkg)
            val isGoogleSheetEvent = GeminiCoexistencePolicy.isGoogleAssistantOrGeminiSheet(pkg, cls)
            if (isWindowEvent) {
                if (GeminiCoexistencePolicy.shouldSuppressOverlay(
                        mode = busState.geminiCoexistenceMode,
                        foregroundPackage = pkg,
                        className = cls,
                        isGeminiWindowActive = isStandaloneBard || isGoogleSheetEvent,
                        isOverlaySheet = isGoogleSheetEvent && !isStandaloneBard
                    )
                ) {
                    if (!busState.isSuppressedByForegroundGemini) {
                        Log.d(TAG, "Auto-hiding overlay for foreground Gemini UI (pkg=$pkg, mode=${busState.geminiCoexistenceMode})")
                        suppressOverlayForForegroundGemini()
                    }
                    return
                } else if (busState.isSuppressedByForegroundGemini &&
                    !GeminiCoexistencePolicy.isTransientSystemOrImePackage(pkg) &&
                    pkg != packageName
                ) {
                    Log.d(TAG, "Restoring overlay after leaving foreground Gemini UI (pkg=$pkg)")
                    OverlayRuntimeBus.setSuppressedByForegroundGemini(false)
                    syncWindowLayoutForCurrentState()
                }
            } else if (busState.isSuppressedByForegroundGemini) {
                return
            }

            // 1. Detect Google Gemini Intelligence activation/dismissal (when REPLACE_ASSISTANT_SHEET is active)
            val now = System.currentTimeMillis()
            val isGeminiCandidateEvent = GeminiIntelligenceBridge.isEventFromGeminiCandidate(event)
            val shouldInspectGemini = isWindowEvent ||
                isGeminiCandidateEvent ||
                busState.isGeminiIntelligenceActive ||
                pendingGeminiPrompt != null

            if (shouldInspectGemini && (isWindowEvent || (now - lastGeminiInspectMs) >= 55L)) {
                lastGeminiInspectMs = now
                requestGeminiInspectionAsync(lastKnownPrompt = busState.lastUserPrompt)
                if (busState.isGeminiIntelligenceActive) {
                    // Preserve the underlying app's screen context instead of overwriting with Gemini's own UI
                    return
                }
            }

            // 2. Never run background 2.8s auto-takeScreenshot on window transitions (prevents One UI
            // privacy-dot flicker and alpha=0f stalls). Backdrop is captured strictly on explicit user tap
            // or optional active MediaProjection when Safe Glass Mode is disabled.

            // 3. Capture underlying app UI context when Gemini Intelligence is not covering the screen
            if (!busState.autoScreenContextEnabled || busState.isHostAppForeground) return
            if (pkg == packageName) return
            refreshScreenContextSnapshot(force = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
        }.onFailure { e ->
            Log.w(TAG, "Recovered from accessibility event exception", e)
            OverlayDiagnostics.recordException("AccessibilityEvent", e)
        }
    }

    private fun suppressOverlayForForegroundGemini() {
        geminiLiveSyncJob?.cancel()
        geminiLiveSyncJob = null
        awaitingGeminiReplyAtMs = 0L
        isGeminiOverlaySheetActive = false
        isGeminiLiveSessionActive = false
        detectedGeminiLowerTopPx = -1
        stopListeningAndRelease("Auto-hidden for Google Gemini")
        OverlayRuntimeBus.update { current ->
            current.copy(
                mode = OverlayMode.COMPACT_DROPLET,
                isInputFocused = false,
                isGeminiIntelligenceActive = false,
                isGeminiLiveSession = false,
                isSuppressedByForegroundGemini = true
            )
        }
        syncWindowLayoutForCurrentState()
    }

    private fun requestGeminiInspectionAsync(lastKnownPrompt: String) {
        if (!isInspectingGemini.compareAndSet(false, true)) return
        serviceScope.launch(Dispatchers.Default) {
            val snap = runCatching {
                GeminiIntelligenceBridge.inspectActiveGemini(
                    service = this@LiquidGlassOverlayService,
                    lastKnownPrompt = lastKnownPrompt
                )
            }.getOrNull()
            isInspectingGemini.set(false)
            if (snap != null) {
                mainHandler.post {
                    handleGeminiIntelligenceSnapshot(snap)
                }
            }
        }
    }

    private fun handleGeminiIntelligenceSnapshot(snapshot: GeminiIntelligenceSnapshot) {
        val current = OverlayRuntimeBus.state.value
        if (snapshot.isGeminiActive) {
            if (GeminiCoexistencePolicy.shouldSuppressOverlay(
                    mode = current.geminiCoexistenceMode,
                    foregroundPackage = snapshot.sourcePackage,
                    className = snapshot.windowClassName,
                    isGeminiWindowActive = true,
                    isOverlaySheet = snapshot.isOverlaySheet
                )
            ) {
                suppressOverlayForForegroundGemini()
                return
            }
            geminiDismissRunnable?.let { mainHandler.removeCallbacks(it) }
            geminiDismissRunnable = null
            val maskStateChanged = isGeminiOverlaySheetActive != snapshot.isOverlaySheet ||
                isGeminiLiveSessionActive != snapshot.isGeminiLiveSession ||
                (snapshot.lowerSheetTopPx > 0 && detectedGeminiLowerTopPx != snapshot.lowerSheetTopPx)
            isGeminiOverlaySheetActive = snapshot.isOverlaySheet
            isGeminiLiveSessionActive = snapshot.isGeminiLiveSession
            if (snapshot.lowerSheetTopPx > 0) {
                detectedGeminiLowerTopPx = snapshot.lowerSheetTopPx
            }

            val justActivated = !current.isGeminiIntelligenceActive
            if (justActivated || geminiLiveSyncJob?.isActive != true) {
                startGeminiLiveSyncLoop()
            }

            // Forward any prompt queued right before Gemini Intelligence opened
            val queued = pendingGeminiPrompt
            if (!queued.isNullOrBlank()) {
                val ageMs = System.currentTimeMillis() - pendingGeminiPromptSetAtMs
                if (ageMs <= 4500L) {
                    val sent = GeminiIntelligenceBridge.forwardPromptToActiveGemini(this, queued)
                    if (sent) {
                        pendingGeminiPrompt = null
                        awaitingGeminiReplyAtMs = System.currentTimeMillis()
                        scheduleGeminiSendRetries()
                    }
                } else {
                    pendingGeminiPrompt = null
                }
            }

            val mirroredAnswer = snapshot.latestResponseText.trim()
            val hasAnyAnswer = mirroredAnswer.length >= 2
            val hasNewAnswer = hasAnyAnswer && mirroredAnswer != current.transcriptText
            if (hasNewAnswer && awaitingGeminiReplyAtMs > 0L) {
                awaitingGeminiReplyAtMs = 0L
            }

            val isAwaitingReply = awaitingGeminiReplyAtMs > 0L &&
                (System.currentTimeMillis() - awaitingGeminiReplyAtMs) < 12_000L

            val nextVoiceState = when {
                geminiLiveClient.isActive() -> current.voiceState
                isAwaitingReply && !hasAnyAnswer -> VoiceSessionState.THINKING
                else -> snapshot.voiceState
            }

            val targetMode = when {
                current.mode == OverlayMode.HALF_SHEET || current.mode == OverlayMode.FULL_PAGE -> current.mode
                hasNewAnswer -> OverlayMode.EXPANDED_CARD
                justActivated -> OverlayMode.COMPACT_DROPLET
                else -> current.mode
            }

            val badge = when {
                snapshot.isGeminiLiveSession && snapshot.isLivePaused -> "Gemini Live · Paused"
                snapshot.isGeminiLiveSession && nextVoiceState == VoiceSessionState.SPEAKING -> "Speaking"
                snapshot.isGeminiLiveSession -> "Gemini Live"
                nextVoiceState == VoiceSessionState.THINKING -> "Thinking…"
                nextVoiceState == VoiceSessionState.LISTENING -> "Listening…"
                nextVoiceState == VoiceSessionState.SPEAKING -> "Speaking"
                else -> if (snapshot.isOverlaySheet) "Gemini" else "Gemini Live"
            }

            val cleanRefractionBackdrop = blurredPreGeminiBitmap?.takeIf { !it.isRecycled }
                ?: cleanPreGeminiBitmap?.takeIf { !it.isRecycled }
            val nextBackdrop = current.backdropBitmap ?: cleanRefractionBackdrop
            val nextMuted = if (geminiLiveClient.isActive()) current.isMicMuted else snapshot.isLivePaused
            val nextPrompt = snapshot.latestUserPrompt.ifBlank { current.lastUserPrompt }
            val nextTranscript = if (mirroredAnswer.isNotBlank()) mirroredAnswer else current.transcriptText

            // Only emit when a field genuinely changed to eliminate Compose recomposition jitter
            val stateChanged = justActivated ||
                current.isGeminiLiveSession != snapshot.isGeminiLiveSession ||
                current.isMicMuted != nextMuted ||
                !current.isOverlaySummoned ||
                current.mode != targetMode ||
                current.backdropBitmap !== nextBackdrop ||
                current.voiceState != nextVoiceState ||
                current.lastUserPrompt != nextPrompt ||
                current.transcriptText != nextTranscript ||
                current.statusBadge != badge

            if (stateChanged) {
                OverlayRuntimeBus.update { state ->
                    state.copy(
                        isGeminiIntelligenceActive = true,
                        isGeminiLiveSession = snapshot.isGeminiLiveSession,
                        isMicMuted = nextMuted,
                        isOverlaySummoned = true,
                        mode = targetMode,
                        backdropBitmap = nextBackdrop,
                        voiceState = nextVoiceState,
                        lastUserPrompt = nextPrompt,
                        transcriptText = nextTranscript,
                        statusBadge = badge
                    )
                }
            }

            // Ensure overlay isn't left invisible from any interrupted screenshot capture
            overlayView?.let { if (it.alpha < 1f && !isCapturingScreenshot.get()) it.alpha = 1f }

            // Drive gentle GPU/audio pulse ONLY when actually listening or speaking (never overwrite THINKING!)
            if (!geminiLiveClient.isActive()) {
                val shouldPulse = nextVoiceState == VoiceSessionState.LISTENING ||
                    nextVoiceState == VoiceSessionState.SPEAKING ||
                    (snapshot.isGeminiLiveSession && !snapshot.isLivePaused)
                if (shouldPulse && siriOverlayJob?.isActive != true) {
                    startSiriOverlayPulse(
                        badge = badge,
                        durationMs = if (snapshot.isGeminiLiveSession) 20_000L else 10_000L,
                        pulseVoiceState = nextVoiceState
                    )
                } else if (!shouldPulse && siriOverlayJob?.isActive == true) {
                    stopSiriOverlayPulse(preserveBadge = badge, preserveVoiceState = nextVoiceState)
                }
            }

            if (stateChanged || maskStateChanged) {
                syncWindowLayoutForCurrentState()
            }
        } else if (current.isGeminiIntelligenceActive) {
            scheduleGeminiDismissCheck()
        }
    }

    private fun startGeminiLiveSyncLoop() {
        geminiLiveSyncJob?.cancel()
        geminiLiveSyncJob = serviceScope.launch {
            while (isActive && OverlayRuntimeBus.state.value.isGeminiIntelligenceActive) {
                val bus = OverlayRuntimeBus.state.value
                val fastPoll = bus.voiceState == VoiceSessionState.THINKING ||
                    bus.voiceState == VoiceSessionState.LISTENING ||
                    bus.voiceState == VoiceSessionState.SPEAKING ||
                    awaitingGeminiReplyAtMs > 0L
                delay(if (fastPoll) 100L else 240L)
                val latestBus = OverlayRuntimeBus.state.value
                if (!latestBus.isGeminiIntelligenceActive) break
                requestGeminiInspectionAsync(lastKnownPrompt = latestBus.lastUserPrompt)
            }
        }
    }

    private fun scheduleGeminiSendRetries() {
        val retryDelaysMs = longArrayOf(45L, 110L, 200L)
        for (delayMs in retryDelaysMs) {
            mainHandler.postDelayed({
                val state = OverlayRuntimeBus.state.value
                if (state.isGeminiIntelligenceActive && awaitingGeminiReplyAtMs > 0L && state.transcriptText.isBlank()) {
                    GeminiIntelligenceBridge.clickSendOrSubmitInActiveGemini(this)
                }
            }, delayMs)
        }
    }

    private fun scheduleGeminiDismissCheck() {
        if (geminiDismissRunnable != null) return
        val check = Runnable {
            geminiDismissRunnable = null
            val bus = OverlayRuntimeBus.state.value
            serviceScope.launch(Dispatchers.Default) {
                val latest = runCatching {
                    GeminiIntelligenceBridge.inspectActiveGemini(
                        service = this@LiquidGlassOverlayService,
                        lastKnownPrompt = bus.lastUserPrompt
                    )
                }.getOrNull()
                mainHandler.post {
                    if (latest?.isGeminiActive == true) {
                        handleGeminiIntelligenceSnapshot(latest)
                        return@post
                    }
                    geminiLiveSyncJob?.cancel()
                    geminiLiveSyncJob = null
                    awaitingGeminiReplyAtMs = 0L
                    isGeminiOverlaySheetActive = false
                    isGeminiLiveSessionActive = false
                    detectedGeminiLowerTopPx = -1
                    OverlayRuntimeBus.setGeminiIntelligenceActive(false)
                    val cur = OverlayRuntimeBus.state.value
                    if (cur.onlyShowOnGeminiActivation && !cur.isInputFocused && !geminiLiveClient.isActive()) {
                        stopSiriOverlayPulse()
                        OverlayRuntimeBus.dismissOverlay()
                    }
                    syncWindowLayoutForCurrentState()
                }
            }
        }
        geminiDismissRunnable = check
        mainHandler.postDelayed(check, 420L)
    }

    override fun onInterrupt() {
        geminiLiveSyncJob?.cancel()
        geminiLiveSyncJob = null
        awaitingGeminiReplyAtMs = 0L
        stopListeningAndRelease("Accessibility onInterrupt")
        overlayView?.alpha = 1f
        OverlayDiagnostics.recordRootAlpha(1f)
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterScreenOffReceiver()
        geminiLiveSyncJob?.cancel()
        geminiLiveSyncJob = null
        stopListeningAndRelease("Service onDestroy")
        if (::ambientTracker.isInitialized) {
            ambientTracker.stop()
        }
        OverlayRuntimeBus.setServiceActive(false)
        OverlayDiagnostics.recordServiceHealth(OverlayServiceHealth.STOPPED, "onDestroy")
        detachOverlayWindows()
        mainHandler.removeCallbacksAndMessages(null)
        serviceScope.cancel()
    }

    private fun attachOverlayWindows() {
        val owner = OverlayComposeLifecycleOwner().also {
            it.onCreate()
        }
        lifecycleOwner = owner

        // Attach the zero-touch pre-Gemini backdrop mask FIRST so it sits directly above Google
        // Gemini Intelligence and below our interactive Liquid Glass overlay.
        val maskView = GeminiEdgeMaskView(this).apply {
            visibility = View.GONE
        }
        val maskParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        geminiMaskView = maskView
        geminiMaskLayoutParams = maskParams
        try {
            windowManager.addView(maskView, maskParams)
        } catch (e: Exception) {
            Log.e(TAG, "Failed adding Gemini edge mask window", e)
        }

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_DOWN) {
                    overlayRippleController.trigger(event.x, event.y)
                } else if (event.action == MotionEvent.ACTION_OUTSIDE) {
                    if (OverlayRuntimeBus.state.value.mode != OverlayMode.COMPACT_DROPLET) {
                        collapseToCompactDroplet()
                    }
                }
                false
            }
            // Collapse ASK_BAR -> COMPACT_DROPLET smoothly when the user dismisses the IME keyboard
            ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
                val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
                val currentState = OverlayRuntimeBus.state.value
                if (currentState.mode == OverlayMode.ASK_BAR) {
                    if (imeVisible) {
                        wasImeVisibleInAskBar = true
                    } else if (wasImeVisibleInAskBar) {
                        wasImeVisibleInAskBar = false
                        if (currentState.searchQuery.isBlank()) {
                            collapseToCompactDroplet()
                        }
                    }
                } else {
                    wasImeVisibleInAskBar = false
                }
                ViewCompat.onApplyWindowInsets(view, insets)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val callback = OnBackInvokedCallback {
                    val currentState = OverlayRuntimeBus.state.value
                    when (currentState.mode) {
                        OverlayMode.FULL_PAGE, OverlayMode.HALF_SHEET -> handleCollapseFromFullPage(dismissCompletely = false)
                        OverlayMode.ASK_BAR, OverlayMode.EXPANDED_CARD -> collapseToCompactDroplet()
                        OverlayMode.COMPACT_DROPLET -> Unit
                    }
                }
                backInvokedCallback = callback
                addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        runCatching {
                            v.findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(
                                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                                callback
                            )
                        }
                    }

                    override fun onViewDetachedFromWindow(v: View) {
                        runCatching {
                            v.findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(callback)
                        }
                    }
                })
            }
            setContent {
                LiquidGlassGeminiTheme {
                    val uiState by OverlayRuntimeBus.state.collectAsState()
                    val allThreads by conversationStore.threads.collectAsState()
                    val activeThreadMessages = allThreads
                        .firstOrNull { it.id == uiState.activeThreadId }
                        ?.messages
                        .orEmpty()

                    if (uiState.mode == OverlayMode.HALF_SHEET || uiState.mode == OverlayMode.FULL_PAGE) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            FullPageAssistantSheet(
                                state = uiState,
                                threadMessages = activeThreadMessages,
                                animateClock = !uiState.isHostAppForeground,
                                onCollapse = { handleCollapseFromFullPage(dismissCompletely = false) },
                                onExpandToFull = { handlePullDownExpand() },
                                onDismissSheet = { handleCollapseFromFullPage(dismissCompletely = true) },
                                onQueryChange = { q ->
                                    OverlayRuntimeBus.update { it.copy(searchQuery = q) }
                                },
                                onSubmitQuery = { query ->
                                    handleTextSubmit(query)
                                },
                                onMicClick = { handleLongPressVoice() },
                                onToggleMute = {
                                    if (geminiLiveClient.isActive()) {
                                        geminiLiveClient.setMuted(!geminiLiveClient.isMuted())
                                    } else if (OverlayRuntimeBus.state.value.isGeminiIntelligenceActive) {
                                        GeminiIntelligenceBridge.toggleHoldOrMuteInActiveGemini(this@LiquidGlassOverlayService)
                                    }
                                },
                                onStopLiveVoice = {
                                    if (geminiLiveClient.isActive()) {
                                        geminiLiveClient.stopSession()
                                    } else if (OverlayRuntimeBus.state.value.isGeminiIntelligenceActive) {
                                        val ended = GeminiIntelligenceBridge.endLiveInActiveGemini(this@LiquidGlassOverlayService)
                                        if (!ended) {
                                            performGlobalAction(GLOBAL_ACTION_BACK)
                                        }
                                        stopSiriOverlayPulse()
                                    }
                                },
                                onCaptureScreen = { handleSwipeDownCapture() },
                                onNewChat = {
                                    OverlayRuntimeBus.update {
                                        it.copy(
                                            searchQuery = "",
                                            lastUserPrompt = "",
                                            transcriptText = "",
                                            followUpPrompt = "",
                                            messageCitation = null,
                                            richWidget = null,
                                            activeThreadId = null
                                        )
                                    }
                                },
                                onWidgetAction = { action ->
                                    handleWidgetAction(action)
                                },
                                onInputFocusChanged = { focused ->
                                    OverlayRuntimeBus.update { it.copy(isInputFocused = focused) }
                                }
                            )
                        }
                    } else if (uiState.mode == OverlayMode.COMPACT_DROPLET) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            LiquidGlassOverlayUI(
                                state = uiState,
                                onTapToggle = { handleTapToggle() },
                                onLongPressVoice = { handleLongPressVoice() },
                                onSwipeDownCapture = { handleSwipeDownCapture() },
                                onPullDownHalf = { handlePullDownToHalf() },
                                onPullDownExpand = { handlePullDownExpand() },
                                onSearchQueryChange = { q ->
                                    OverlayRuntimeBus.update { it.copy(searchQuery = q) }
                                },
                                onSubmitQuery = { query ->
                                    handleTextSubmit(query)
                                },
                                onInputFocusChanged = { focused ->
                                    OverlayRuntimeBus.update { it.copy(isInputFocused = focused) }
                                    syncWindowLayoutForCurrentState()
                                },
                                onWidgetAction = { action ->
                                    handleWidgetAction(action)
                                },
                                applyGeometryOffsets = false,
                                animateClock = !uiState.isHostAppForeground,
                                rippleController = overlayRippleController,
                                captureLocalTaps = true
                            )
                        }
                    } else {
                        // Ask & Card anchor from physical top edge (y=0) so their dark obsidian upper
                        // backing continues covering the punch-hole camera cutout seamlessly while
                        // inner text/controls pad cleanly beneath cutoutBottomDp + 8dp.
                        val topAnchorOffset = uiState.geometry.orbTopOffsetDp.coerceAtLeast(0f).dp
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    collapseToCompactDroplet()
                                },
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = topAnchorOffset)
                                    .wrapContentSize()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        // Consume taps inside the glass panel so outside-tap dismiss does not fire
                                    },
                                contentAlignment = Alignment.TopCenter
                            ) {
                                LiquidGlassOverlayUI(
                                    state = uiState,
                                    onTapToggle = { handleTapToggle() },
                                    onLongPressVoice = { handleLongPressVoice() },
                                    onSwipeDownCapture = { handleSwipeDownCapture() },
                                    onPullDownHalf = { handlePullDownToHalf() },
                                    onPullDownExpand = { handlePullDownExpand() },
                                    onSearchQueryChange = { q ->
                                        OverlayRuntimeBus.update { it.copy(searchQuery = q) }
                                    },
                                    onSubmitQuery = { query ->
                                        handleTextSubmit(query)
                                    },
                                    onInputFocusChanged = { focused ->
                                        OverlayRuntimeBus.update { it.copy(isInputFocused = focused) }
                                        syncWindowLayoutForCurrentState()
                                    },
                                    onWidgetAction = { action ->
                                        handleWidgetAction(action)
                                    },
                                    applyGeometryOffsets = false,
                                    animateClock = !uiState.isHostAppForeground,
                                    rippleController = overlayRippleController,
                                    captureLocalTaps = true
                                )
                            }
                        }
                    }
                }
            }
        }

        val initialState = OverlayRuntimeBus.state.value
        val geometry = initialState.geometry
        val params = createOverlayLayoutParams(
            mode = OverlayMode.COMPACT_DROPLET,
            allowKeyboardFocus = false,
            geometry = geometry
        )

        overlayView = composeView
        overlayLayoutParams = params
        val initiallyVisible = shouldShowSystemOverlay(initialState)
        composeView.visibility = if (initiallyVisible) View.VISIBLE else View.GONE
        composeView.alpha = 1f
        if (initiallyVisible) {
            owner.onShow()
        } else {
            owner.onHide()
        }

        try {
            windowManager.addView(composeView, params)
            recordCurrentWindowTelemetry(initialState.mode, params, composeView.alpha)
        } catch (e: Exception) {
            Log.e(TAG, "Failed adding TYPE_ACCESSIBILITY_OVERLAY window", e)
            OverlayDiagnostics.recordException("addView", e)
            OverlayDiagnostics.recordServiceHealth(OverlayServiceHealth.CRASHED, "addView failed")
        }
    }

    private fun detachOverlayWindows() {
        overlayView?.let { view ->
            try {
                if (view.isAttachedToWindow) {
                    windowManager.removeView(view)
                }
            } catch (e: Exception) {
                OverlayDiagnostics.recordException("removeView", e)
            }
        }
        overlayView = null
        overlayLayoutParams = null

        geminiMaskView?.let { mask ->
            mask.clearBackdrop()
            try {
                if (mask.isAttachedToWindow) {
                    windowManager.removeView(mask)
                }
            } catch (_: Exception) {
            }
        }
        geminiMaskView = null
        geminiMaskLayoutParams = null
        replaceCleanPreGeminiBitmap(null)

        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
    }

    private data class WindowLayoutKey(
        val mode: OverlayMode,
        val offsetX: Float,
        val offsetY: Float,
        val orbSizeDp: Float,
        val orbCrownHeightDp: Float,
        val orbTopOffsetDp: Float,
        val safeGlassMode: Boolean,
        val overlayMasterEnabled: Boolean,
        val isInputFocused: Boolean,
        val showQuickOrb: Boolean,
        val isHostAppForeground: Boolean,
        val onlyShowOnGeminiActivation: Boolean,
        val isGeminiIntelligenceActive: Boolean,
        val isOverlaySummoned: Boolean,
        val isSuppressedByForegroundGemini: Boolean,
        val geminiCoexistenceMode: GeminiCoexistenceMode
    )

    private fun shouldShowSystemOverlay(state: com.liquidglass.gemini.model.OverlayUiState): Boolean {
        if (!state.overlayMasterEnabled) return false
        if (state.isHostAppForeground) return false
        if (state.isSuppressedByForegroundGemini) return false
        if (!state.onlyShowOnGeminiActivation) return true
        return state.isGeminiIntelligenceActive ||
            state.isOverlaySummoned ||
            geminiLiveClient.isActive() ||
            state.mode != OverlayMode.COMPACT_DROPLET
    }

    private fun observeGeometryAndModeChanges() {
        serviceScope.launch {
            OverlayRuntimeBus.state
                .map {
                    WindowLayoutKey(
                        mode = it.mode,
                        offsetX = it.geometry.offsetX,
                        offsetY = it.geometry.offsetY,
                        orbSizeDp = it.geometry.orbSizeDp,
                        orbCrownHeightDp = it.geometry.orbCrownHeightDp,
                        orbTopOffsetDp = it.geometry.orbTopOffsetDp,
                        safeGlassMode = it.safeGlassMode,
                        overlayMasterEnabled = it.overlayMasterEnabled,
                        isInputFocused = it.isInputFocused,
                        showQuickOrb = it.geometry.showQuickOrb,
                        isHostAppForeground = it.isHostAppForeground,
                        onlyShowOnGeminiActivation = it.onlyShowOnGeminiActivation,
                        isGeminiIntelligenceActive = it.isGeminiIntelligenceActive,
                        isOverlaySummoned = it.isOverlaySummoned,
                        isSuppressedByForegroundGemini = it.isSuppressedByForegroundGemini,
                        geminiCoexistenceMode = it.geminiCoexistenceMode
                    )
                }
                .distinctUntilChanged()
                .collect { key ->
                    OverlayDiagnostics.recordBackdropBackend(
                        when {
                            key.safeGlassMode -> "Safe Glass (blurBehind)"
                            ScreenCaptureRuntimeBus.state.value.isCapturing -> "MediaProjection Active"
                            else -> "Safe Glass (blurBehind)"
                        }
                    )
                    if (key.isOverlaySummoned &&
                        !key.safeGlassMode &&
                        !key.isHostAppForeground &&
                        !key.isSuppressedByForegroundGemini &&
                        key.mode != OverlayMode.COMPACT_DROPLET &&
                        OverlayRuntimeBus.state.value.backdropBitmap == null
                    ) {
                        captureSilentBackdropAndThen { _, _ -> }
                    }
                    if (key.isOverlaySummoned &&
                        !key.isHostAppForeground &&
                        !key.isSuppressedByForegroundGemini &&
                        !geminiLiveClient.isActive() &&
                        siriOverlayJob?.isActive != true &&
                        OverlayRuntimeBus.state.value.engineMode == AiEngineMode.GEMINI_INTELLIGENCE
                    ) {
                        startSiriOverlayPulse(badge = "Gemini Intelligence", durationMs = 5500L)
                    }
                    syncWindowLayoutForCurrentState()
                }
        }
    }

    private fun observeMediaProjectionFrames() {
        serviceScope.launch {
            ScreenCaptureRuntimeBus.frames.collect { frame ->
                val busState = OverlayRuntimeBus.state.value
                val projectionMode = ScreenCaptureRuntimeBus.state.value.captureMode
                val mergedContext = VisualSemanticsAnalyzer.mergeAccessibilityAndVisualContext(
                    accessibilitySummary = latestScreenSnapshot?.summaryPromptBlock
                        ?: busState.screenContextSummary,
                    visualReport = frame.semantics,
                    captureMode = projectionMode
                )

                if (geminiLiveClient.isActive() && projectionMode == ScreenCaptureMode.CONTINUOUS_LIVE) {
                    geminiLiveClient.sendScreenSnapshot(frame.jpegBytes)
                    val hash = mergedContext.hashCode()
                    if (mergedContext.isNotBlank() && hash != lastSentLiveContextHash) {
                        geminiLiveClient.sendScreenContext(mergedContext)
                        lastSentLiveContextHash = hash
                    }
                }

                OverlayRuntimeBus.update { current ->
                    current.copy(
                        ambientPrimaryArgb = if (current.mode != OverlayMode.COMPACT_DROPLET) {
                            frame.ambientPrimaryArgb
                        } else {
                            current.ambientPrimaryArgb
                        },
                        ambientAccentArgb = if (current.mode != OverlayMode.COMPACT_DROPLET) {
                            frame.ambientAccentArgb
                        } else {
                            current.ambientAccentArgb
                        },
                        lastCaptureTimestamp = frame.capturedAtMs
                    )
                }
            }
        }
    }

    private fun resolveProjectionAwareContext(accessibilitySummary: String?): String? {
        val captureState = ScreenCaptureRuntimeBus.state.value
        val merged = VisualSemanticsAnalyzer.mergeAccessibilityAndVisualContext(
            accessibilitySummary = accessibilitySummary,
            visualReport = if (captureState.isCapturing) captureState.latestSemantics else null,
            captureMode = captureState.captureMode
        )
        return merged.takeIf { it.isNotBlank() }
    }

    private fun acquireVisualFrameAndThen(onCaptured: (Bitmap?, ByteArray?) -> Unit) {
        if (OverlayRuntimeBus.state.value.safeGlassMode) {
            OverlayDiagnostics.recordBackdropBackend("Safe Glass Fallback")
            onCaptured(null, null)
            return
        }
        val captureState = ScreenCaptureRuntimeBus.state.value
        val projectedJpeg = captureState.latestJpegBytes
        if (captureState.isCapturing && projectedJpeg != null && projectedJpeg.isNotEmpty()) {
            OverlayDiagnostics.recordBackdropBackend("MediaProjection Active")
            ScreenContextCaptureService.requestImmediateCapture(this)
            val preview = captureState.latestPreviewBitmap
            OverlayRuntimeBus.update {
                it.copy(
                    backdropBitmap = preview ?: it.backdropBitmap,
                    lastCaptureTimestamp = System.currentTimeMillis()
                )
            }
            onCaptured(preview, projectedJpeg)
            return
        }
        OverlayDiagnostics.recordBackdropBackend("Safe Glass Fallback")
        captureSilentBackdropAndThen(onCaptured)
    }

    private fun resolveCutoutSafeInsetTopPx(): Int {
        return runCatching {
            val metrics = windowManager.currentWindowMetrics
            val windowInsets = metrics.windowInsets
            val displayCutout = windowInsets.displayCutout
            val topRect = displayCutout?.boundingRects?.firstOrNull { !it.isEmpty }
            if (topRect != null) {
                OverlayDiagnostics.recordDetectedCutoutRect(
                    "[${topRect.left}, ${topRect.top} - ${topRect.right}, ${topRect.bottom}] (${topRect.width()}x${topRect.height()} px)"
                )
            } else {
                OverlayDiagnostics.recordDetectedCutoutRect("None (fallback ${OverlayDiagnostics.FALLBACK_CUTOUT_TOP_INSET_DP.toInt()}dp)")
            }
            val cutoutBottom = displayCutout?.boundingRects?.maxOfOrNull { it.bottom } ?: 0
            val cutoutTop = displayCutout?.safeInsetTop ?: 0
            val statusTop = windowInsets.getInsetsIgnoringVisibility(
                android.view.WindowInsets.Type.statusBars() or
                    android.view.WindowInsets.Type.displayCutout()
            ).top
            maxOf(cutoutBottom, cutoutTop, statusTop)
        }.getOrDefault(0)
    }

    private fun resolveCutoutSafeTopDp(): Float {
        val px = maxOf(
            resolveCutoutSafeInsetTopPx(),
            dpToPx(OverlayDiagnostics.FALLBACK_CUTOUT_TOP_INSET_DP)
        )
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        return px / density
    }

    private fun computeSettledOrbSpec(geometry: OverlayGeometryConfig) =
        OverlayDiagnostics.computeOrbWindowSpec(
            orbSizeDp = geometry.orbSizeDp,
            orbCrownHeightDp = geometry.orbCrownHeightDp,
            offsetXdp = geometry.offsetX,
            orbTopOffsetDp = geometry.orbTopOffsetDp,
            safeInsetTopPx = resolveCutoutSafeInsetTopPx(),
            density = resources.displayMetrics.density,
            displayMetrics = resources.displayMetrics
        )

    private fun createOverlayLayoutParams(
        mode: OverlayMode,
        allowKeyboardFocus: Boolean,
        geometry: OverlayGeometryConfig
    ): WindowManager.LayoutParams {
        val isCompact = mode == OverlayMode.COMPACT_DROPLET
        val orbSpec = computeSettledOrbSpec(geometry)
        val useSafeBlurBehind = OverlayRuntimeBus.state.value.safeGlassMode ||
            OverlayRuntimeBus.state.value.backdropBitmap == null
        var flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (isCompact) {
            flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        }
        if (useSafeBlurBehind) {
            flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        }
        if (!allowKeyboardFocus) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        val width = if (isCompact) orbSpec.windowWidthPx else WindowManager.LayoutParams.MATCH_PARENT
        val height = if (isCompact) orbSpec.windowHeightPx else WindowManager.LayoutParams.MATCH_PARENT

        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            // LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS lets the obsidian top crown start at y = 0px
            // and seamlessly cover the physical punch-hole camera lens on S21 FE / One UI 8.0.
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            x = if (isCompact) orbSpec.xOffsetPx else 0
            y = if (isCompact) orbSpec.yOffsetPx else 0
            blurBehindRadius = if (useSafeBlurBehind) {
                (geometry.frostBlurIntensity * 34f + 10f).roundToInt().coerceIn(0, 48)
            } else {
                0
            }
            softInputMode = if (isCompact) {
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            }
            DisplayRefreshHelper.applyUltraSmoothOverlayParams(
                this,
                DisplayRefreshHelper.resolveDefaultDisplay(this@LiquidGlassOverlayService)
            )
        }
    }

    private fun safeUpdateViewLayout(
        view: View,
        params: WindowManager.LayoutParams,
        mode: OverlayMode
    ) {
        if (!view.isAttachedToWindow) {
            OverlayDiagnostics.recordEvent("Skipped updateViewLayout: view detached")
            return
        }
        try {
            windowManager.updateViewLayout(view, params)
            recordCurrentWindowTelemetry(mode, params, view.alpha)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Ignored updateViewLayout on detached window", e)
            OverlayDiagnostics.recordException("updateViewLayout", e)
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected updateViewLayout failure", e)
            OverlayDiagnostics.recordException("updateViewLayout", e)
        }
    }

    private fun recordCurrentWindowTelemetry(
        mode: OverlayMode,
        params: WindowManager.LayoutParams,
        alpha: Float
    ) {
        val displayBounds = runCatching { windowManager.currentWindowMetrics.bounds }.getOrNull()
        val resolvedW = if (params.width == WindowManager.LayoutParams.MATCH_PARENT) {
            displayBounds?.width() ?: resources.displayMetrics.widthPixels
        } else {
            params.width
        }
        val resolvedH = if (params.height == WindowManager.LayoutParams.MATCH_PARENT) {
            displayBounds?.height() ?: resources.displayMetrics.heightPixels
        } else {
            params.height
        }
        OverlayDiagnostics.recordWindowState(
            mode = mode,
            widthPx = resolvedW,
            heightPx = resolvedH,
            density = resources.displayMetrics.density,
            x = params.x,
            y = params.y,
            gravity = params.gravity,
            flags = params.flags,
            rootAlpha = alpha
        )
    }

    private fun syncWindowLayoutForCurrentState() {
        val view = overlayView ?: return
        val params = overlayLayoutParams ?: return
        val state = OverlayRuntimeBus.state.value
        val visible = shouldShowSystemOverlay(state)
        val targetVisibility = if (visible) View.VISIBLE else View.GONE
        if (view.visibility != targetVisibility) {
            view.visibility = targetVisibility
            if (visible) {
                lifecycleOwner?.onShow()
            } else {
                lifecycleOwner?.onHide()
                if (geminiLiveClient.isActive()) {
                    stopListeningAndRelease("Overlay hidden")
                }
            }
        }
        // Fail-safe guard: never leave overlay stuck invisible when no screenshot capture is running.
        if (visible && !isCapturingScreenshot.get() && !isCapturingPreGeminiSnapshot.get() && view.alpha < 0.99f) {
            view.animate().cancel()
            view.alpha = 1f
            OverlayDiagnostics.recordRootAlpha(1f)
        }

        geminiMaskView?.let { mask ->
            val shouldMaskGemini = state.isGeminiIntelligenceActive &&
                !state.safeGlassMode &&
                !state.isSuppressedByForegroundGemini &&
                state.geminiCoexistenceMode == GeminiCoexistenceMode.REPLACE_ASSISTANT_SHEET &&
                !state.isHostAppForeground &&
                state.mode != OverlayMode.FULL_PAGE
            if (shouldMaskGemini) {
                val activeBackdrop = cleanPreGeminiBitmap?.takeIf { !it.isRecycled }
                val isTypingInAskBar = state.mode == OverlayMode.ASK_BAR || state.isInputFocused
                val coverageMode = if (
                    activeBackdrop != null && (
                        isGeminiLiveSessionActive ||
                            !isGeminiOverlaySheetActive ||
                            (!isTypingInAskBar && state.mode != OverlayMode.HALF_SHEET)
                        )
                ) {
                    GeminiMaskCoverageMode.FULL_SCREEN_REPLACEMENT
                } else {
                    GeminiMaskCoverageMode.PERIMETER_AND_LOWER_SHEET
                }
                mask.updateMaskState(
                    cleanBackdrop = activeBackdrop,
                    lowerSheetTopPx = detectedGeminiLowerTopPx,
                    mode = coverageMode
                )
                if (mask.visibility != View.VISIBLE) {
                    mask.animate().cancel()
                    mask.alpha = 0f
                    mask.visibility = View.VISIBLE
                    mask.animate().alpha(1f).setDuration(140L).start()
                }
            } else if (mask.visibility != View.GONE) {
                mask.animate().cancel()
                mask.visibility = View.GONE
            }
        }

        val isCompact = state.mode == OverlayMode.COMPACT_DROPLET
        val isSheetOverlay = state.mode == OverlayMode.HALF_SHEET || state.mode == OverlayMode.FULL_PAGE
        val allowKeyboardFocus = visible && (state.isInputFocused || state.mode == OverlayMode.ASK_BAR || isSheetOverlay)
        val orbSpec = computeSettledOrbSpec(state.geometry)
        OverlayRuntimeBus.setCutoutBottomDp(resolveCutoutSafeTopDp())

        val targetWidth = if (isCompact) orbSpec.windowWidthPx else WindowManager.LayoutParams.MATCH_PARENT
        val targetHeight = if (isCompact) orbSpec.windowHeightPx else WindowManager.LayoutParams.MATCH_PARENT
        val targetX = if (isCompact) orbSpec.xOffsetPx else 0
        val targetY = if (isCompact) orbSpec.yOffsetPx else 0
        val useSafeBlurBehind = state.safeGlassMode || state.backdropBitmap == null
        val targetBlurRadius = if (useSafeBlurBehind) {
            (state.geometry.frostBlurIntensity * 34f + 10f).roundToInt().coerceIn(0, 48)
        } else {
            0
        }

        // NEVER set FLAG_NOT_TOUCHABLE on the interactive overlay window.
        var targetFlags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (isCompact) {
            targetFlags = targetFlags or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        }
        if (useSafeBlurBehind) {
            targetFlags = targetFlags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        }
        if (!allowKeyboardFocus) {
            targetFlags = targetFlags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        val targetSoftInput = if (isCompact) {
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        if (params.width != targetWidth ||
            params.height != targetHeight ||
            params.x != targetX ||
            params.y != targetY ||
            params.flags != targetFlags ||
            params.blurBehindRadius != targetBlurRadius ||
            params.softInputMode != targetSoftInput ||
            params.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        ) {
            params.width = targetWidth
            params.height = targetHeight
            params.x = targetX
            params.y = targetY
            params.flags = targetFlags
            params.blurBehindRadius = targetBlurRadius
            params.softInputMode = targetSoftInput
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            safeUpdateViewLayout(view, params, state.mode)
        } else {
            recordCurrentWindowTelemetry(state.mode, params, view.alpha)
        }
    }

    private fun collapseToCompactDroplet() {
        val sysPalette = ambientTracker.latestSystemPalette
        val current = OverlayRuntimeBus.state.value
        val wasCompact = current.mode == OverlayMode.COMPACT_DROPLET
        val shouldHideAfterCollapse = current.onlyShowOnGeminiActivation && !current.isGeminiIntelligenceActive
        val keepBackdrop = if (current.isGeminiIntelligenceActive && !current.safeGlassMode) {
            cleanPreGeminiBitmap?.takeIf { !it.isRecycled } ?: current.backdropBitmap
        } else {
            null
        }
        // Always release microphone when collapsing back to idle Orb so the green privacy dot turns off.
        if (geminiLiveClient.isActive() || current.voiceState != VoiceSessionState.IDLE) {
            stopListeningAndRelease("Collapsed to Orb")
        }
        OverlayRuntimeBus.update {
            it.copy(
                mode = OverlayMode.COMPACT_DROPLET,
                voiceState = VoiceSessionState.IDLE,
                audioLevel = 0f,
                audioSpectrum = AudioSpectrumAnalyzer.EMPTY_SPECTRUM,
                isInputFocused = false,
                isOverlaySummoned = if (shouldHideAfterCollapse) false else it.isOverlaySummoned,
                activeThreadId = null,
                backdropBitmap = keepBackdrop,
                ambientPrimaryArgb = sysPalette.primaryArgb,
                ambientAccentArgb = sysPalette.accentArgb
            )
        }
        if (shouldHideAfterCollapse) {
            stopSiriOverlayPulse()
        }
        if (!wasCompact && ::orbHapticEngine.isInitialized) {
            orbHapticEngine.onOverlayModeChanged(
                OverlayMode.COMPACT_DROPLET,
                OverlayRuntimeBus.state.value.voiceConfig
            )
        }
        syncWindowLayoutForCurrentState()
    }

    private fun handlePullDownToHalf() {
        refreshScreenContextSnapshot(force = true)
        acquireVisualFrameAndThen { _, _ ->
            OverlayRuntimeBus.update { current ->
                current.copy(
                    mode = OverlayMode.HALF_SHEET,
                    isInputFocused = false,
                    statusBadge = "Half-Sheet Glass"
                )
            }
            if (::orbHapticEngine.isInitialized) {
                orbHapticEngine.onOverlayModeChanged(
                    OverlayMode.HALF_SHEET,
                    OverlayRuntimeBus.state.value.voiceConfig
                )
            }
            syncWindowLayoutForCurrentState()
        }
    }

    private fun handlePullDownExpand() {
        refreshScreenContextSnapshot(force = true)
        acquireVisualFrameAndThen { _, _ ->
            OverlayRuntimeBus.update { current ->
                current.copy(
                    mode = OverlayMode.FULL_PAGE,
                    isInputFocused = false,
                    statusBadge = "Full-Page Glass"
                )
            }
            if (::orbHapticEngine.isInitialized) {
                orbHapticEngine.onOverlayModeChanged(
                    OverlayMode.FULL_PAGE,
                    OverlayRuntimeBus.state.value.voiceConfig
                )
            }
            syncWindowLayoutForCurrentState()
        }
    }

    private fun handleCollapseFromFullPage(dismissCompletely: Boolean = false) {
        val current = OverlayRuntimeBus.state.value
        val nextMode = when {
            !dismissCompletely && current.mode == OverlayMode.FULL_PAGE -> OverlayMode.HALF_SHEET
            dismissCompletely -> OverlayMode.COMPACT_DROPLET
            current.transcriptText.isNotBlank() || current.richWidget != null -> OverlayMode.EXPANDED_CARD
            else -> OverlayMode.COMPACT_DROPLET
        }
        val shouldHide = dismissCompletely && current.onlyShowOnGeminiActivation && !current.isGeminiIntelligenceActive
        OverlayRuntimeBus.update {
            it.copy(
                mode = nextMode,
                isInputFocused = false,
                isOverlaySummoned = if (shouldHide) false else it.isOverlaySummoned
            )
        }
        if (shouldHide) {
            stopSiriOverlayPulse()
        }
        if (::orbHapticEngine.isInitialized) {
            orbHapticEngine.onOverlayModeChanged(
                nextMode,
                OverlayRuntimeBus.state.value.voiceConfig
            )
        }
        syncWindowLayoutForCurrentState()
    }

    private fun handleTapToggle() {
        val current = OverlayRuntimeBus.state.value
        when (current.mode) {
            OverlayMode.COMPACT_DROPLET -> {
                refreshScreenContextSnapshot(force = true)
                captureSilentBackdropAndThen { _, _ ->
                    OverlayRuntimeBus.update { it.copy(mode = OverlayMode.ASK_BAR) }
                    if (::orbHapticEngine.isInitialized) {
                        orbHapticEngine.onOverlayModeChanged(
                            OverlayMode.ASK_BAR,
                            OverlayRuntimeBus.state.value.voiceConfig
                        )
                    }
                    syncWindowLayoutForCurrentState()
                }
            }
            OverlayMode.ASK_BAR, OverlayMode.EXPANDED_CARD, OverlayMode.HALF_SHEET, OverlayMode.FULL_PAGE -> {
                collapseToCompactDroplet()
            }
        }
    }

    private fun handleWidgetAction(action: GeminiWidgetAction) {
        val current = OverlayRuntimeBus.state.value
        val outcome = GeminiWidgetActionHandler.applyAction(
            context = this,
            currentWidget = current.richWidget,
            action = action
        )
        OverlayRuntimeBus.update { state ->
            state.copy(
                richWidget = outcome.updatedWidget ?: state.richWidget,
                statusBadge = outcome.statusBadge ?: state.statusBadge
            )
        }
    }

    private fun startTimerTickerLoop() {
        serviceScope.launch {
            while (isActive) {
                delay(1000L)
                val widget = OverlayRuntimeBus.state.value.richWidget
                if (widget?.type == GeminiWidgetType.TIMER && widget.isActive) {
                    val ticked = GeminiWidgetActionHandler.tickTimerWidgetOneSecond(widget)
                    if (ticked != null) {
                        val justFinished = ticked.durationSeconds == 0 && !ticked.isActive
                        if (justFinished) {
                            GeminiWidgetActionHandler.playTimerCompletionTone(this@LiquidGlassOverlayService)
                            val cfg = OverlayRuntimeBus.state.value.voiceConfig
                            if (::orbHapticEngine.isInitialized && cfg.hapticSyncEnabled && cfg.hapticPattern != HapticPatternStyle.OFF) {
                                orbHapticEngine.previewPattern(HapticPatternStyle.CRYSTAL_CADENCE, cfg.hapticIntensity)
                            }
                        }
                        OverlayRuntimeBus.update { state ->
                            if (state.richWidget?.type == GeminiWidgetType.TIMER && state.richWidget.isActive) {
                                state.copy(
                                    richWidget = ticked,
                                    statusBadge = if (justFinished) "Timer Complete" else state.statusBadge
                                )
                            } else {
                                state
                            }
                        }
                    }
                }
            }
        }
    }

    private fun handleTextSubmit(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val engineMode = preferences.getEngineMode()
        val apiKey = preferences.getApiKey()
        if (engineMode == AiEngineMode.GEMINI_INTELLIGENCE || apiKey.isBlank()) {
            val targetMode = when (OverlayRuntimeBus.state.value.mode) {
                OverlayMode.HALF_SHEET -> OverlayMode.HALF_SHEET
                OverlayMode.FULL_PAGE -> OverlayMode.FULL_PAGE
                else -> OverlayMode.EXPANDED_CARD
            }
            val forwardedDirectly = GeminiIntelligenceBridge.forwardPromptToActiveGemini(this, trimmed)
            if (forwardedDirectly) {
                pendingGeminiPrompt = null
                awaitingGeminiReplyAtMs = System.currentTimeMillis()
                scheduleGeminiSendRetries()
                startGeminiLiveSyncLoop()
            } else {
                pendingGeminiPrompt = trimmed
                pendingGeminiPromptSetAtMs = System.currentTimeMillis()
            }
            OverlayRuntimeBus.update {
                it.copy(
                    mode = targetMode,
                    engineMode = engineMode,
                    isOverlaySummoned = true,
                    searchQuery = "",
                    lastUserPrompt = trimmed,
                    isInputFocused = false,
                    voiceState = if (forwardedDirectly) VoiceSessionState.THINKING else VoiceSessionState.IDLE,
                    transcriptText = if (forwardedDirectly) {
                        ""
                    } else {
                        "Activate Google Gemini Intelligence first — LiquidGlassGemini styles its visuals over Google's live engine."
                    },
                    statusBadge = if (forwardedDirectly) "Thinking…" else "Gemini"
                )
            }
            syncWindowLayoutForCurrentState()
            if (forwardedDirectly && siriOverlayJob?.isActive == true) {
                stopSiriOverlayPulse(preserveBadge = "Thinking…", preserveVoiceState = VoiceSessionState.THINKING)
            }
            return
        }
        transcriptBuffer.clear()
        val rawScreenContext = refreshScreenContextSnapshot(force = true)?.summaryPromptBlock
        val screenContextSummary = resolveProjectionAwareContext(rawScreenContext)
        acquireVisualFrameAndThen { softBitmap, jpegBytes ->
            val photoCrossRefHint = if (OverlayRuntimeBus.state.value.photoCrossRefEnabled && ::photoIndexer.isInitialized) {
                photoIndexer.buildFastLocalScreenMatchHint(
                    screenJpeg = jpegBytes,
                    screenBitmap = softBitmap,
                    screenContextSummary = screenContextSummary,
                    queryText = query
                )
            } else {
                ""
            }
            val isProjected = ScreenCaptureRuntimeBus.state.value.isCapturing
            val targetMode = when (OverlayRuntimeBus.state.value.mode) {
                OverlayMode.HALF_SHEET -> OverlayMode.HALF_SHEET
                OverlayMode.FULL_PAGE -> OverlayMode.FULL_PAGE
                else -> OverlayMode.EXPANDED_CARD
            }
            OverlayRuntimeBus.update {
                it.copy(
                    mode = targetMode,
                    searchQuery = "",
                    lastUserPrompt = query,
                    followUpPrompt = "",
                    messageCitation = null,
                    isInputFocused = false,
                    voiceState = VoiceSessionState.THINKING,
                    transcriptText = "",
                    lastCrossRefSummary = photoCrossRefHint.ifBlank { it.lastCrossRefSummary },
                    statusBadge = when {
                        isProjected -> "Gemini + Live Screen…"
                        !screenContextSummary.isNullOrBlank() -> "Gemini + UI Context…"
                        else -> "Gemini 2.5 Flash…"
                    }
                )
            }
            syncWindowLayoutForCurrentState()
            serviceScope.launch {
                val activeId = OverlayRuntimeBus.state.value.activeThreadId
                val activeThread = if (::conversationStore.isInitialized) {
                    conversationStore.getThreadById(activeId)
                } else {
                    null
                }
                val promptWithHistory = if (activeThread != null) {
                    com.liquidglass.gemini.model.ConversationThreadHelper.buildContinuationPrompt(
                        activeThread,
                        query
                    )
                } else {
                    query
                }
                val response = geminiRestClient.askGemini(
                    apiKey = apiKey,
                    prompt = promptWithHistory,
                    screenJpeg = jpegBytes,
                    screenContextSummary = screenContextSummary,
                    photoCrossRefContext = photoCrossRefHint
                )
                var nextThreadId = activeId
                if (!response.isError && ::conversationStore.isInitialized) {
                    val saved = conversationStore.recordTurn(
                        threadId = activeId,
                        userPrompt = query,
                        geminiResponse = response.text,
                        widget = response.widget,
                        sourceAppLabel = latestScreenSnapshot?.appLabel.orEmpty()
                            .ifBlank { if (isProjected) "Screen Capture" else "" }
                    )
                    nextThreadId = saved.id
                }
                OverlayRuntimeBus.update { current ->
                    val resolvedMode = when (current.mode) {
                        OverlayMode.HALF_SHEET -> OverlayMode.HALF_SHEET
                        OverlayMode.FULL_PAGE -> OverlayMode.FULL_PAGE
                        else -> OverlayMode.EXPANDED_CARD
                    }
                    current.copy(
                        mode = resolvedMode,
                        voiceState = if (response.isError) VoiceSessionState.ERROR else VoiceSessionState.IDLE,
                        transcriptText = response.text,
                        richWidget = response.widget ?: current.richWidget,
                        activeThreadId = nextThreadId,
                        statusBadge = if (response.isError) "Gemini Error" else "Gemini 2.5 Flash"
                    )
                }
                syncWindowLayoutForCurrentState()
            }
        }
    }

    private fun handleLongPressVoice() {
        if (geminiLiveClient.isActive()) {
            geminiLiveClient.stopSession()
            return
        }
        val engineMode = preferences.getEngineMode()
        val apiKey = preferences.getApiKey()
        val currentState = OverlayRuntimeBus.state.value
        if (currentState.isGeminiIntelligenceActive || engineMode == AiEngineMode.GEMINI_INTELLIGENCE || apiKey.isBlank()) {
            if (currentState.isGeminiLiveSession) {
                val toggledHold = GeminiIntelligenceBridge.toggleHoldOrMuteInActiveGemini(this)
                if (toggledHold) {
                    val nextMuted = !currentState.isMicMuted
                    OverlayRuntimeBus.update {
                        it.copy(
                            isMicMuted = nextMuted,
                            statusBadge = if (nextMuted) "Gemini Live · Paused" else "Gemini Live"
                        )
                    }
                    if (nextMuted) {
                        stopSiriOverlayPulse(preserveBadge = "Gemini Live · Paused")
                    } else {
                        startSiriOverlayPulse(badge = "Gemini Live", durationMs = 20_000L)
                    }
                    return
                }
            }
            if (siriOverlayJob?.isActive == true && !currentState.isGeminiIntelligenceActive) {
                stopSiriOverlayPulse()
                return
            }
            val triggeredInsideGemini = GeminiIntelligenceBridge.triggerGoLiveInActiveGemini(this)
            OverlayRuntimeBus.update {
                it.copy(
                    mode = when (it.mode) {
                        OverlayMode.HALF_SHEET -> OverlayMode.HALF_SHEET
                        OverlayMode.FULL_PAGE -> OverlayMode.FULL_PAGE
                        OverlayMode.ASK_BAR -> OverlayMode.ASK_BAR
                        OverlayMode.EXPANDED_CARD -> OverlayMode.EXPANDED_CARD
                        else -> OverlayMode.COMPACT_DROPLET
                    },
                    engineMode = engineMode,
                    isOverlaySummoned = true,
                    isInputFocused = false,
                    statusBadge = if (triggeredInsideGemini) "Gemini Live" else "Liquid Glass"
                )
            }
            syncWindowLayoutForCurrentState()
            startSiriOverlayPulse(
                badge = if (triggeredInsideGemini) "Gemini Live" else "Liquid Glass",
                durationMs = if (triggeredInsideGemini) 16_000L else 4_200L
            )
            return
        }
        transcriptBuffer.clear()
        val rawScreenContext = refreshScreenContextSnapshot(force = true)?.summaryPromptBlock
        val screenContextSummary = resolveProjectionAwareContext(rawScreenContext)
        lastSentLiveContextHash = screenContextSummary?.hashCode() ?: 0
        acquireVisualFrameAndThen { softBitmap, jpegBytes ->
            val photoCrossRefHint = if (OverlayRuntimeBus.state.value.photoCrossRefEnabled && ::photoIndexer.isInitialized) {
                photoIndexer.buildFastLocalScreenMatchHint(
                    screenJpeg = jpegBytes,
                    screenBitmap = softBitmap,
                    screenContextSummary = screenContextSummary
                )
            } else {
                ""
            }
            val combinedLiveContext = listOf(screenContextSummary.orEmpty(), photoCrossRefHint)
                .filter { it.isNotBlank() }
                .joinToString("\n\n")
                .takeIf { it.isNotBlank() }

            OverlayRuntimeBus.update {
                it.copy(
                    mode = when (it.mode) {
                        OverlayMode.HALF_SHEET -> OverlayMode.HALF_SHEET
                        OverlayMode.FULL_PAGE -> OverlayMode.FULL_PAGE
                        else -> OverlayMode.EXPANDED_CARD
                    },
                    isInputFocused = false,
                    transcriptText = "",
                    lastCrossRefSummary = photoCrossRefHint.ifBlank { it.lastCrossRefSummary },
                    statusBadge = "Connecting…"
                )
            }
            syncWindowLayoutForCurrentState()
            geminiLiveClient.startSession(
                apiKey = apiKey,
                initialScreenJpeg = jpegBytes,
                initialScreenContext = combinedLiveContext,
                voiceConfig = preferences.getVoiceConfig()
            )
        }
    }

    private fun startSiriOverlayPulse(
        badge: String,
        durationMs: Long,
        pulseVoiceState: VoiceSessionState = VoiceSessionState.LISTENING
    ) {
        siriOverlayJob?.cancel()
        orbClockStartNanos = System.nanoTime()
        if (::orbHapticEngine.isInitialized) {
            orbHapticEngine.onVoiceStateTransition(
                pulseVoiceState,
                OverlayRuntimeBus.state.value.voiceConfig
            )
        }
        OverlayRuntimeBus.update {
            it.copy(
                voiceState = pulseVoiceState,
                statusBadge = badge
            )
        }
        siriOverlayJob = serviceScope.launch(Dispatchers.Default) {
            var phaseSec = 0f
            val stepMs = 50L
            val totalSteps = (durationMs / stepMs).toInt().coerceAtLeast(1)
            for (step in 0 until totalSteps) {
                if (!isActive) break
                phaseSec += stepMs / 1000f
                val pcm = AudioSpectrumAnalyzer.buildSimulatedVoicePcm(phaseSec = phaseSec)
                val analysis = siriOverlayAnalyzer.analyzePcm16(
                    bytes = pcm,
                    length = pcm.size,
                    sampleRate = 16000,
                    amplification = 1.08f
                )
                if (::orbHapticEngine.isInitialized) {
                    orbHapticEngine.onOrbWaveFrame(
                        voiceState = pulseVoiceState,
                        audioLevel = analysis.rmsLevel,
                        spectrumBands = analysis.bands,
                        wavePhaseRad = phaseSec * 1.65f,
                        config = OverlayRuntimeBus.state.value.voiceConfig
                    )
                }
                OverlayRuntimeBus.update {
                    it.copy(
                        audioLevel = analysis.rmsLevel,
                        audioSpectrum = analysis.bands
                    )
                }
                delay(stepMs)
            }
            if (isActive) {
                stopSiriOverlayPulse()
            }
        }
    }

    private fun stopSiriOverlayPulse(
        preserveBadge: String = "",
        preserveVoiceState: VoiceSessionState = VoiceSessionState.IDLE
    ) {
        siriOverlayJob?.cancel()
        siriOverlayJob = null
        if (::orbHapticEngine.isInitialized) {
            orbHapticEngine.onVoiceStateTransition(
                preserveVoiceState,
                OverlayRuntimeBus.state.value.voiceConfig
            )
        }
        OverlayRuntimeBus.update {
            it.copy(
                voiceState = preserveVoiceState,
                audioLevel = 0f,
                audioSpectrum = AudioSpectrumAnalyzer.EMPTY_SPECTRUM,
                statusBadge = preserveBadge
            )
        }
    }

    private fun handleSwipeDownCapture() {
        if (OverlayRuntimeBus.state.value.isGeminiIntelligenceActive) {
            val askedScreen = GeminiIntelligenceBridge.triggerAskAboutScreenInActiveGemini(this)
            if (askedScreen) {
                OverlayRuntimeBus.update { it.copy(statusBadge = "Gemini · Reading screen…") }
                return
            }
        }
        OverlayRuntimeBus.update { it.copy(statusBadge = "Refracting screen…") }
        val refreshedContext = refreshScreenContextSnapshot(force = true)
        val mergedVisualAndUi = resolveProjectionAwareContext(refreshedContext?.summaryPromptBlock)
        acquireVisualFrameAndThen { softBitmap, jpegBytes ->
            val crossRefHint = if (OverlayRuntimeBus.state.value.photoCrossRefEnabled && ::photoIndexer.isInitialized) {
                photoIndexer.buildFastLocalScreenMatchHint(
                    screenJpeg = jpegBytes,
                    screenBitmap = softBitmap,
                    screenContextSummary = mergedVisualAndUi
                )
            } else {
                ""
            }
            if (geminiLiveClient.isActive()) {
                if (jpegBytes != null) {
                    geminiLiveClient.sendScreenSnapshot(jpegBytes)
                }
                val combined = listOf(mergedVisualAndUi.orEmpty(), crossRefHint)
                    .filter { it.isNotBlank() }
                    .joinToString("\n\n")
                if (combined.isNotBlank()) {
                    geminiLiveClient.sendScreenContext(combined)
                    lastSentLiveContextHash = combined.hashCode()
                }
            }
            val isProjected = ScreenCaptureRuntimeBus.state.value.isCapturing
            OverlayRuntimeBus.update {
                it.copy(
                    lastCaptureTimestamp = System.currentTimeMillis(),
                    lastCrossRefSummary = crossRefHint.ifBlank { it.lastCrossRefSummary },
                    statusBadge = when {
                        geminiLiveClient.isActive() && isProjected -> "Projection + Live synced"
                        geminiLiveClient.isActive() -> "Screen + UI synced"
                        isProjected -> "MediaProjection synced"
                        crossRefHint.isNotBlank() -> "Photo Match Ready"
                        refreshedContext != null -> "Context · ${refreshedContext.appLabel}"
                        else -> "Refraction updated"
                    }
                )
            }
        }
    }

    private fun refreshScreenContextSnapshot(force: Boolean = false): ScreenContextSnapshot? {
        val busState = OverlayRuntimeBus.state.value
        if (!busState.autoScreenContextEnabled) {
            latestScreenSnapshot = null
            OverlayRuntimeBus.updateScreenContext("", "")
            return null
        }
        if (!force && busState.isHostAppForeground) {
            return latestScreenSnapshot
        }
        val now = System.currentTimeMillis()
        if (!force && (now - lastContextExtractionMs) < 2200L) {
            return latestScreenSnapshot
        }
        lastContextExtractionMs = now
        val snapshot = ScreenContextExtractor.extractFromAccessibilityService(this)
        if (snapshot != null) {
            latestScreenSnapshot = snapshot
            OverlayRuntimeBus.updateScreenContext(snapshot.appLabel, snapshot.summaryPromptBlock)
            val hash = snapshot.summaryPromptBlock.hashCode()
            if (geminiLiveClient.isActive() && hash != lastSentLiveContextHash) {
                geminiLiveClient.sendScreenContext(snapshot.summaryPromptBlock)
                lastSentLiveContextHash = hash
            }
        }
        return snapshot
    }

    private fun copyHardwareScreenshotSafely(
        hwBuffer: android.hardware.HardwareBuffer,
        colorSpace: android.graphics.ColorSpace?
    ): Bitmap? {
        return try {
            val hwBitmap = try {
                Bitmap.wrapHardwareBuffer(hwBuffer, colorSpace)
            } catch (_: Throwable) {
                // HyperOS 1 wide-gamut P3 ColorSpace can throw IllegalArgumentException on wrapHardwareBuffer
                Bitmap.wrapHardwareBuffer(hwBuffer, null)
            } ?: return null

            val softCopy = try {
                hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
            } finally {
                try {
                    hwBitmap.recycle()
                } catch (_: Throwable) {
                }
            } ?: return null

            val maxDim = RenderPerfProfile.maxScreenshotDimensionPx
            val longest = maxOf(softCopy.width, softCopy.height).coerceAtLeast(1)
            if (longest > maxDim) {
                val scale = maxDim.toFloat() / longest.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    softCopy,
                    (softCopy.width * scale).toInt().coerceAtLeast(1),
                    (softCopy.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== softCopy) {
                    try {
                        softCopy.recycle()
                    } catch (_: Throwable) {
                    }
                }
                scaled
            } else {
                softCopy
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Error copying hardware screenshot buffer", t)
            null
        } finally {
            try {
                hwBuffer.close()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Bounded, deadlock-proof screenshot capture:
     * Temporarily lowers overlay alpha inside a coroutine `try / withTimeoutOrNull(250L) / finally`
     * so `alpha = 1f` is ALWAYS restored on `Dispatchers.Main.immediate`, even if SurfaceFlinger
     * stalls or `takeScreenshot` throws/times out.
     */
    private suspend fun takeScreenshotWithSafeAlphaGuard(
        hideMaskToo: Boolean
    ): Pair<android.hardware.HardwareBuffer, android.graphics.ColorSpace>? {
        val view = overlayView
        val mask = geminiMaskView
        val maskWasVisible = hideMaskToo && mask != null && mask.visibility == View.VISIBLE
        return try {
            withContext(Dispatchers.Main.immediate) {
                view?.animate()?.cancel()
                view?.alpha = 0f
                OverlayDiagnostics.recordRootAlpha(0f)
                if (maskWasVisible) {
                    mask?.animate()?.cancel()
                    mask?.alpha = 0f
                }
            }
            delay(36L)
            withTimeoutOrNull(250L) {
                suspendCancellableCoroutine { cont ->
                    try {
                        takeScreenshot(
                            Display.DEFAULT_DISPLAY,
                            mainExecutor,
                            object : TakeScreenshotCallback {
                                override fun onSuccess(screenshot: ScreenshotResult) {
                                    if (cont.isActive) {
                                        cont.resume(screenshot.hardwareBuffer to screenshot.colorSpace)
                                    } else {
                                        runCatching { screenshot.hardwareBuffer.close() }
                                    }
                                }

                                override fun onFailure(errorCode: Int) {
                                    Log.w(TAG, "takeScreenshot failed with errorCode=$errorCode")
                                    if (cont.isActive) cont.resume(null)
                                }
                            }
                        )
                    } catch (e: Exception) {
                        Log.e(TAG, "takeScreenshot exception", e)
                        OverlayDiagnostics.recordException("takeScreenshot", e)
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        } finally {
            withContext(Dispatchers.Main.immediate) {
                view?.animate()?.cancel()
                view?.alpha = 1f
                OverlayDiagnostics.recordRootAlpha(1f)
                if (maskWasVisible && mask?.visibility == View.VISIBLE) {
                    mask.alpha = 1f
                }
            }
        }
    }

    private fun captureSilentBackdropAndThen(onCaptured: (Bitmap?, ByteArray?) -> Unit) {
        if (OverlayRuntimeBus.state.value.safeGlassMode) {
            onCaptured(null, null)
            return
        }
        if (!isCapturingScreenshot.compareAndSet(false, true)) {
            onCaptured(OverlayRuntimeBus.state.value.backdropBitmap, null)
            return
        }
        serviceScope.launch {
            try {
                val rawResult = takeScreenshotWithSafeAlphaGuard(hideMaskToo = true)
                if (rawResult == null) {
                    onCaptured(null, null)
                    return@launch
                }
                val (hwBuffer, colorSpace) = rawResult
                val processed = withContext(Dispatchers.Default) {
                    val softBitmap = copyHardwareScreenshotSafely(hwBuffer, colorSpace)
                    if (softBitmap != null) {
                        val palette = AmbientWallpaperTracker.extractFromBitmap(softBitmap)
                        val jpeg = compressForGemini(softBitmap)
                        val blurredBackdrop = BackdropBlurProcessor.prepareGlassBackdrop(softBitmap)
                        Triple(softBitmap, jpeg, Pair(blurredBackdrop, palette))
                    } else {
                        null
                    }
                }
                if (processed != null) {
                    val (softBitmap, jpeg, backdropAndPalette) = processed
                    val (blurredBackdrop, palette) = backdropAndPalette
                    val cleanRef = blurredPreGeminiBitmap?.takeIf { !it.isRecycled }
                    val displayBackdrop = if (OverlayRuntimeBus.state.value.isGeminiIntelligenceActive && cleanRef != null) {
                        cleanRef
                    } else {
                        blurredBackdrop
                    }
                    OverlayRuntimeBus.update {
                        it.copy(
                            backdropBitmap = displayBackdrop,
                            ambientPrimaryArgb = palette.primaryArgb,
                            ambientAccentArgb = palette.accentArgb,
                            lastCaptureTimestamp = System.currentTimeMillis()
                        )
                    }
                    onCaptured(softBitmap, jpeg)
                } else {
                    onCaptured(null, null)
                }
            } catch (e: Exception) {
                OverlayDiagnostics.recordException("captureSilentBackdrop", e)
                onCaptured(null, null)
            } finally {
                isCapturingScreenshot.set(false)
                overlayView?.alpha = 1f
                OverlayDiagnostics.recordRootAlpha(1f)
            }
        }
    }

    private fun compressForGemini(source: Bitmap): ByteArray {
        val maxDimension = 768
        val scale = minOf(
            1f,
            maxDimension.toFloat() / maxOf(source.width, source.height).coerceAtLeast(1)
        )
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            source
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 72, out)
        if (scaled !== source) {
            scaled.recycle()
        }
        return out.toByteArray()
    }

    /**
     * Atomically swaps pre-Gemini backdrop references without calling [Bitmap.recycle],
     * eliminating use-after-recycle glitches when Skia's render thread still holds a
     * [android.graphics.BitmapShader] reference to the prior frame.
     */
    private fun replaceCleanPreGeminiBitmap(next: Bitmap?, blurredNext: Bitmap? = null) {
        cleanPreGeminiBitmap = next
        blurredPreGeminiBitmap = blurredNext ?: next?.takeIf { !it.isRecycled }?.let {
            if (it.width <= 540 && it.height <= 540) it else null
        }
    }

    private fun capturePreGeminiSnapshotBeforeLaunch(onReady: () -> Unit) {
        if (OverlayRuntimeBus.state.value.safeGlassMode) {
            onReady()
            return
        }
        val now = System.currentTimeMillis()
        val existing = cleanPreGeminiBitmap?.takeIf { !it.isRecycled }
        if (existing != null && (now - lastPreGeminiCaptureMs) < 2200L) {
            onReady()
            return
        }
        val captureState = ScreenCaptureRuntimeBus.state.value
        val projected = captureState.latestPreviewBitmap?.takeIf { !it.isRecycled }
        if (captureState.isCapturing && projected != null) {
            lastPreGeminiCaptureMs = now
            replaceCleanPreGeminiBitmap(projected, projected)
            onReady()
            return
        }
        captureSilentPreGeminiFrame(onDone = onReady)
    }

    private fun captureSilentPreGeminiFrame(onDone: (() -> Unit)?) {
        val busState = OverlayRuntimeBus.state.value
        if (busState.safeGlassMode ||
            busState.isGeminiIntelligenceActive ||
            busState.isHostAppForeground ||
            geminiMaskView?.visibility == View.VISIBLE
        ) {
            onDone?.invoke()
            return
        }
        if (isCapturingScreenshot.get() || !isCapturingPreGeminiSnapshot.compareAndSet(false, true)) {
            onDone?.invoke()
            return
        }
        lastPreGeminiCaptureMs = System.currentTimeMillis()
        serviceScope.launch {
            try {
                val rawResult = takeScreenshotWithSafeAlphaGuard(hideMaskToo = false)
                if (rawResult != null) {
                    val (hwBuffer, colorSpace) = rawResult
                    val pair = withContext(Dispatchers.Default) {
                        val softBitmap = copyHardwareScreenshotSafely(hwBuffer, colorSpace)
                        val blurredCopy = softBitmap?.let { BackdropBlurProcessor.prepareGlassBackdrop(it) }
                        softBitmap to blurredCopy
                    }
                    val (softBitmap, blurredCopy) = pair
                    if (softBitmap != null && !OverlayRuntimeBus.state.value.isGeminiIntelligenceActive) {
                        replaceCleanPreGeminiBitmap(softBitmap, blurredCopy)
                    }
                }
            } catch (e: Exception) {
                OverlayDiagnostics.recordException("capturePreGeminiFrame", e)
            } finally {
                isCapturingPreGeminiSnapshot.set(false)
                overlayView?.alpha = 1f
                OverlayDiagnostics.recordRootAlpha(1f)
                onDone?.invoke()
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Re-sync overlay cutout/status-bar bounds cleanly across Samsung One UI rotation,
        // display density changes, and Multi-Window transitions.
        mainHandler.post {
            runCatching {
                overlayLayoutParams?.let { params ->
                    DisplayRefreshHelper.applyUltraSmoothOverlayParams(
                        params,
                        DisplayRefreshHelper.resolveDefaultDisplay(this)
                    )
                }
                syncWindowLayoutForCurrentState()
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND && !OverlayRuntimeBus.state.value.isGeminiIntelligenceActive) {
            replaceCleanPreGeminiBitmap(null)
        }
    }

    private fun dpToPx(dp: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics).roundToInt()

    companion object {
        private const val TAG = "LiquidGlassService"
    }
}

private class OverlayComposeLifecycleOwner :
    LifecycleOwner,
    SavedStateRegistryOwner,
    ViewModelStoreOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    private var isCreated = false
    private var isDestroyed = false

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    fun onCreate() {
        if (isCreated || isDestroyed) return
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        isCreated = true
    }

    fun onShow() {
        if (isDestroyed) return
        if (!isCreated) onCreate()
        when (lifecycleRegistry.currentState) {
            Lifecycle.State.CREATED -> {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
            }
            Lifecycle.State.STARTED -> {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
            }
            else -> Unit
        }
    }

    fun onHide() {
        if (isDestroyed || !isCreated) return
        when (lifecycleRegistry.currentState) {
            Lifecycle.State.RESUMED -> {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            }
            Lifecycle.State.STARTED -> {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            }
            else -> Unit
        }
    }

    fun onDestroy() {
        if (isDestroyed) return
        if (isCreated) {
            onHide()
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        store.clear()
        isDestroyed = true
    }
}
