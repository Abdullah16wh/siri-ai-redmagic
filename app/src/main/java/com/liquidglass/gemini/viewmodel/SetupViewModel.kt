package com.liquidglass.gemini.viewmodel

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.liquidglass.gemini.live.AudioSpectrumAnalyzer
import com.liquidglass.gemini.live.AudioStreamMetrics
import com.liquidglass.gemini.live.GeminiLiveClient
import com.liquidglass.gemini.live.GeminiLiveVoiceSession
import com.liquidglass.gemini.live.GeminiRestClient
import com.liquidglass.gemini.live.LocalMicPlaceholderLiveSession
import com.liquidglass.gemini.model.AiEngineMode
import com.liquidglass.gemini.model.ConversationStore
import com.liquidglass.gemini.model.ConversationThread
import com.liquidglass.gemini.model.ConversationThreadHelper
import com.liquidglass.gemini.model.DemoBackdropTheme
import com.liquidglass.gemini.model.DemoWidgets
import com.liquidglass.gemini.model.GeminiCoexistenceMode
import com.liquidglass.gemini.model.GeminiWidgetAction
import com.liquidglass.gemini.model.GeminiWidgetType
import com.liquidglass.gemini.model.HapticPatternStyle
import com.liquidglass.gemini.model.MessageCitationData
import com.liquidglass.gemini.model.OverlayGeometryConfig
import com.liquidglass.gemini.model.OverlayMode
import com.liquidglass.gemini.model.OverlayPreferences
import com.liquidglass.gemini.model.OverlayResponseRouter
import com.liquidglass.gemini.model.OverlayRuntimeBus
import com.liquidglass.gemini.model.OverlayUiState
import com.liquidglass.gemini.model.ReaderArticleData
import com.liquidglass.gemini.model.RichWidgetData
import com.liquidglass.gemini.model.ThreadFilter
import com.liquidglass.gemini.model.VoiceAccent
import com.liquidglass.gemini.model.VoiceCustomizationConfig
import com.liquidglass.gemini.model.VoiceEqPreset
import com.liquidglass.gemini.model.VoiceSessionState
import com.liquidglass.gemini.photos.PhotoEmbeddingIndexer
import com.liquidglass.gemini.photos.PhotoEmbeddingStats
import com.liquidglass.gemini.service.LiquidGlassOverlayService
import com.liquidglass.gemini.service.ScreenContextCaptureService
import com.liquidglass.gemini.shader.LiquidGlassShader
import com.liquidglass.gemini.system.AmbientTintPalette
import com.liquidglass.gemini.system.AmbientWallpaperTracker
import com.liquidglass.gemini.system.GeminiCoexistencePolicy
import com.liquidglass.gemini.system.GoogleIntelligenceLauncher
import com.liquidglass.gemini.system.GraphicsQualityTier
import com.liquidglass.gemini.system.OrbHapticEngine
import com.liquidglass.gemini.system.OverlayDiagnostics
import com.liquidglass.gemini.system.OverlayDiagnosticsSnapshot
import com.liquidglass.gemini.system.RenderPerfProfile
import com.liquidglass.gemini.system.ScreenCaptureMode
import com.liquidglass.gemini.system.ScreenCaptureRuntimeBus
import com.liquidglass.gemini.system.ScreenCaptureSessionState
import com.liquidglass.gemini.system.ScreenContextExtractor
import com.liquidglass.gemini.system.VisualSemanticsAnalyzer
import com.liquidglass.gemini.tools.GeminiWidgetActionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Immutable
data class PermissionSnapshot(
    val recordAudio: Boolean = false,
    val readMediaImages: Boolean = false,
    val accessMediaLocation: Boolean = false,
    val readCalendar: Boolean = false
) {
    val allGranted: Boolean
        get() = recordAudio && readMediaImages && accessMediaLocation && readCalendar

    val grantedCount: Int
        get() = listOf(recordAudio, readMediaImages, accessMediaLocation, readCalendar).count { it }
}

@Immutable
data class SetupUiState(
    val apiKeyInput: String = "",
    val engineMode: AiEngineMode = AiEngineMode.GEMINI_API,
    val isApiKeyConfigured: Boolean = false,
    val isTestingGemini: Boolean = false,
    val geminiStatusMessage: String? = null,
    val isGeminiVerified: Boolean = false,
    val geometry: OverlayGeometryConfig = OverlayGeometryConfig(),
    val voiceConfig: VoiceCustomizationConfig = VoiceCustomizationConfig(),
    val isVoiceStudioOpen: Boolean = false,
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    val isAccessibilityEnabled: Boolean = false,
    val isDemoStageOpen: Boolean = false,
    val demoOverlayState: OverlayUiState = OverlayUiState(),
    val demoBackdropTheme: DemoBackdropTheme = DemoBackdropTheme.TITANIUM_LOCKSCREEN,
    val demoWidgetIndex: Int = 0,
    val isVoicePulseActive: Boolean = false,
    val liveVoiceState: VoiceSessionState = VoiceSessionState.IDLE,
    val liveAudioLevel: Float = 0f,
    val liveAudioSpectrum: List<Float> = AudioSpectrumAnalyzer.EMPTY_SPECTRUM,
    val systemAmbientPalette: AmbientTintPalette = AmbientTintPalette(),
    val autoScreenContextEnabled: Boolean = true,
    val detectedScreenApp: String = "",
    val photoCrossRefEnabled: Boolean = true,
    val photoEmbeddingStats: PhotoEmbeddingStats = PhotoEmbeddingStats(),
    val threads: List<ConversationThread> = emptyList(),
    val activeThreadId: String? = null,
    val isNewThreadDraftOpen: Boolean = false,
    val isSendingThreadReply: Boolean = false,
    val threadSearchQuery: String = "",
    val threadFilter: ThreadFilter = ThreadFilter.ALL,
    val isGeminiAppInstalled: Boolean = false,
    val isPinShortcutSupported: Boolean = false,
    val screenCaptureState: ScreenCaptureSessionState = ScreenCaptureSessionState(),
    val isSharingScreenToGemini: Boolean = false,
    val liveAudioMetrics: AudioStreamMetrics = AudioStreamMetrics(),
    val onlyShowOnGeminiActivation: Boolean = false,
    val isGeminiIntelligenceActive: Boolean = false,
    val graphicsQualityTier: GraphicsQualityTier = GraphicsQualityTier.AUTO,
    val geminiCoexistenceMode: GeminiCoexistenceMode = GeminiCoexistenceMode.AUTO_HIDE,
    val safeGlassMode: Boolean = false,
    val overlayMasterEnabled: Boolean = true,
    val selectedGeminiModel: String = "gemini-2.5-flash",
    val demoModeEnabled: Boolean = false,
    val canDrawOverlays: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isBatteryUnrestricted: Boolean = false,
    val diagnostics: OverlayDiagnosticsSnapshot = OverlayDiagnosticsSnapshot()
)

class SetupViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = OverlayPreferences(application)
    private val geminiRestClient = GeminiRestClient(application)
    private val photoIndexer = PhotoEmbeddingIndexer(application)
    private val conversationStore = ConversationStore.getInstance(application)
    private val demoSpectrumAnalyzer = AudioSpectrumAnalyzer()
    private val orbHapticEngine = OrbHapticEngine(application)
    private var voiceSimulationJob: Job? = null
    private var photoIndexingJob: Job? = null
    private var activeLiveSession: GeminiLiveVoiceSession? = null
    private var liveOutputTranscriptBuffer = StringBuilder()
    private var liveInputTranscriptBuffer = StringBuilder()
    @Volatile
    private var liveSessionStartNanos: Long = System.nanoTime()

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<SetupUiState> = _uiState.asStateFlow()

    private val ambientTracker = AmbientWallpaperTracker(application) { palette ->
        _uiState.update { state ->
            state.copy(systemAmbientPalette = palette)
        }
        OverlayRuntimeBus.update { busState ->
            if (busState.backdropBitmap == null || !busState.isServiceActive) {
                busState.copy(
                    ambientPrimaryArgb = palette.primaryArgb,
                    ambientAccentArgb = palette.accentArgb
                )
            } else {
                busState
            }
        }
    }

    private data class BusSnapshot(
        val isServiceActive: Boolean,
        val voiceState: VoiceSessionState,
        val audioLevel: Float,
        val audioSpectrum: List<Float>,
        val screenContextApp: String,
        val isGeminiIntelligenceActive: Boolean
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            ambientTracker.start()
            LiquidGlassShader.getOrLoadSharedRefPhoto(getApplication())
        }
        viewModelScope.launch {
            OverlayRuntimeBus.state
                .map {
                    BusSnapshot(
                        it.isServiceActive,
                        it.voiceState,
                        it.audioLevel,
                        it.audioSpectrum,
                        it.screenContextApp,
                        it.isGeminiIntelligenceActive
                    )
                }
                .distinctUntilChanged()
                .collect { snap ->
                    _uiState.update { state ->
                        state.copy(
                            isAccessibilityEnabled = state.isAccessibilityEnabled || snap.isServiceActive,
                            isGeminiIntelligenceActive = snap.isGeminiIntelligenceActive,
                            liveVoiceState = snap.voiceState,
                            liveAudioLevel = snap.audioLevel,
                            liveAudioSpectrum = snap.audioSpectrum,
                            detectedScreenApp = if (state.autoScreenContextEnabled) {
                                snap.screenContextApp.ifBlank { state.detectedScreenApp }
                            } else {
                                ""
                            }
                        )
                    }
                }
        }
        viewModelScope.launch {
            photoIndexer.stats.collect { embStats ->
                OverlayRuntimeBus.updatePhotoIndexStats(indexedCount = embStats.indexedCount)
                _uiState.update { state ->
                    state.copy(
                        photoEmbeddingStats = embStats,
                        demoOverlayState = state.demoOverlayState.copy(indexedPhotoCount = embStats.indexedCount)
                    )
                }
            }
        }
        viewModelScope.launch {
            conversationStore.threads.collect { threadList ->
                _uiState.update { state ->
                    val stillExists = state.activeThreadId == null ||
                        threadList.any { it.id == state.activeThreadId }
                    state.copy(
                        threads = threadList,
                        activeThreadId = if (stillExists) state.activeThreadId else null
                    )
                }
            }
        }
        viewModelScope.launch {
            ScreenCaptureRuntimeBus.state.collect { captureSnap ->
                _uiState.update { state ->
                    state.copy(screenCaptureState = captureSnap)
                }
            }
        }
        viewModelScope.launch {
            OverlayDiagnostics.snapshot.collect { diag ->
                _uiState.update { state ->
                    state.copy(diagnostics = diag)
                }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val currentWidget = _uiState.value.demoOverlayState.richWidget
                if (currentWidget?.type == GeminiWidgetType.TIMER && currentWidget.isActive) {
                    val ticked = GeminiWidgetActionHandler.tickTimerWidgetOneSecond(currentWidget)
                    if (ticked != null) {
                        val justFinished = ticked.durationSeconds == 0 && !ticked.isActive
                        if (justFinished) {
                            GeminiWidgetActionHandler.playTimerCompletionTone(getApplication())
                            val cfg = _uiState.value.voiceConfig
                            if (cfg.hapticSyncEnabled && cfg.hapticPattern != HapticPatternStyle.OFF) {
                                orbHapticEngine.previewPattern(HapticPatternStyle.CRYSTAL_CADENCE, cfg.hapticIntensity)
                            }
                        }
                        _uiState.update { state ->
                            val latest = state.demoOverlayState.richWidget
                            if (latest?.type == GeminiWidgetType.TIMER && latest.isActive) {
                                state.copy(
                                    demoOverlayState = state.demoOverlayState.copy(
                                        richWidget = ticked,
                                        statusBadge = if (justFinished) "Timer Complete" else state.demoOverlayState.statusBadge
                                    )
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

    private fun loadInitialState(): SetupUiState {
        val savedKey = preferences.getApiKey()
        val engineMode = preferences.getEngineMode()
        val geometry = preferences.getGeometry()
        val voiceConfig = preferences.getVoiceConfig()
        val autoContextEnabled = preferences.isAutoScreenContextEnabled()
        val photoCrossRefEnabled = preferences.isPhotoCrossRefEnabled()
        val rawOnlyOnGemini = preferences.isOnlyShowOnGeminiActivation()
        val graphicsQualityTier = preferences.getGraphicsQualityTier()
        val rawCoexistenceMode = preferences.getGeminiCoexistenceMode()
        val (onlyOnGeminiActivation, coexistenceMode) = GeminiCoexistencePolicy.resolveSafeActivationSettings(
            onlyShowOnGeminiActivation = rawOnlyOnGemini,
            coexistenceMode = rawCoexistenceMode
        )
        if (onlyOnGeminiActivation != rawOnlyOnGemini) {
            preferences.saveOnlyShowOnGeminiActivation(onlyOnGeminiActivation)
        }
        RenderPerfProfile.setUserGraphicsQuality(graphicsQualityTier)
        val initialStats = photoIndexer.stats.value
        val safeGlassMode = preferences.isSafeGlassMode()
        val overlayMasterEnabled = preferences.isOverlayMasterEnabled()
        val selectedGeminiModel = preferences.getSelectedGeminiModel()
        val demoModeEnabled = preferences.isDemoModeEnabled()
        OverlayRuntimeBus.updateGeometry(geometry)
        OverlayRuntimeBus.updateEngineMode(engineMode)
        OverlayRuntimeBus.updateVoiceConfig(voiceConfig)
        OverlayRuntimeBus.setSafeGlassMode(safeGlassMode)
        OverlayRuntimeBus.setOverlayMasterEnabled(overlayMasterEnabled)
        OverlayRuntimeBus.setOnlyShowOnGeminiActivation(onlyOnGeminiActivation)
        OverlayRuntimeBus.setGeminiCoexistenceMode(coexistenceMode)
        OverlayRuntimeBus.setAutoScreenContextEnabled(autoContextEnabled)
        OverlayRuntimeBus.setPhotoCrossRefEnabled(photoCrossRefEnabled)
        OverlayRuntimeBus.updatePhotoIndexStats(initialStats.indexedCount)
        val initialDemo = DemoWidgets.all.first()
        return SetupUiState(
            apiKeyInput = savedKey,
            engineMode = engineMode,
            isApiKeyConfigured = savedKey.isNotBlank(),
            geometry = geometry,
            voiceConfig = voiceConfig,
            autoScreenContextEnabled = autoContextEnabled,
            photoCrossRefEnabled = photoCrossRefEnabled,
            onlyShowOnGeminiActivation = onlyOnGeminiActivation,
            isGeminiIntelligenceActive = OverlayRuntimeBus.state.value.isGeminiIntelligenceActive,
            graphicsQualityTier = graphicsQualityTier,
            geminiCoexistenceMode = coexistenceMode,
            safeGlassMode = safeGlassMode,
            overlayMasterEnabled = overlayMasterEnabled,
            selectedGeminiModel = selectedGeminiModel,
            demoModeEnabled = demoModeEnabled,
            canDrawOverlays = checkCanDrawOverlays(),
            hasNotificationPermission = checkNotificationPermission(),
            isBatteryUnrestricted = checkBatteryUnrestricted(),
            diagnostics = OverlayDiagnostics.snapshot.value,
            photoEmbeddingStats = initialStats,
            permissions = readPermissionSnapshot(),
            isAccessibilityEnabled = checkAccessibilityServiceEnabled(),
            threads = conversationStore.threads.value,
            isGeminiAppInstalled = GoogleIntelligenceLauncher.isGeminiAppInstalled(getApplication()),
            isPinShortcutSupported = GoogleIntelligenceLauncher.isPinShortcutSupported(getApplication()),
            screenCaptureState = ScreenCaptureRuntimeBus.state.value,
            demoOverlayState = OverlayUiState(
                mode = OverlayMode.COMPACT_DROPLET,
                engineMode = engineMode,
                voiceState = VoiceSessionState.IDLE,
                transcriptText = initialDemo.first,
                statusBadge = if (engineMode == AiEngineMode.GEMINI_INTELLIGENCE) {
                    "Gemini Intelligence"
                } else {
                    "Gemini Glass · 144Hz"
                },
                audioLevel = 0.06f,
                richWidget = initialDemo.second,
                geometry = geometry,
                voiceConfig = voiceConfig,
                autoScreenContextEnabled = autoContextEnabled,
                photoCrossRefEnabled = photoCrossRefEnabled,
                indexedPhotoCount = initialStats.indexedCount,
                onlyShowOnGeminiActivation = onlyOnGeminiActivation,
                safeGlassMode = safeGlassMode
            )
        )
    }

    fun setSafeGlassMode(enabled: Boolean) {
        preferences.saveSafeGlassMode(enabled)
        OverlayRuntimeBus.setSafeGlassMode(enabled)
        OverlayDiagnostics.recordBackdropBackend(
            if (enabled) "Safe Glass Fallback"
            else if (ScreenCaptureRuntimeBus.state.value.isCapturing) "MediaProjection Active"
            else "Safe Glass Fallback"
        )
        if (enabled && ScreenCaptureRuntimeBus.state.value.isCapturing) {
            stopScreenContextCapture()
        }
        _uiState.update { state ->
            state.copy(
                safeGlassMode = enabled,
                demoOverlayState = state.demoOverlayState.copy(safeGlassMode = enabled)
            )
        }
    }

    fun setOverlayMasterEnabled(enabled: Boolean) {
        preferences.saveOverlayMasterEnabled(enabled)
        OverlayRuntimeBus.setOverlayMasterEnabled(enabled)
        _uiState.update { state ->
            state.copy(
                overlayMasterEnabled = enabled,
                demoOverlayState = state.demoOverlayState.copy(overlayMasterEnabled = enabled)
            )
        }
    }

    fun setSelectedGeminiModel(model: String) {
        val clean = model.trim().ifBlank { "gemini-2.5-flash" }
        preferences.saveSelectedGeminiModel(clean)
        _uiState.update { it.copy(selectedGeminiModel = clean) }
    }

    fun setDemoModeEnabled(enabled: Boolean) {
        preferences.saveDemoModeEnabled(enabled)
        _uiState.update { it.copy(demoModeEnabled = enabled) }
    }

    fun forceResetOrbToSafeDefaults() {
        stopLiveVoiceSession()
        val safeDefaults = OverlayGeometryConfig(
            offsetX = 0f,
            offsetY = OverlayDiagnostics.DEFAULT_ORB_TOP_OFFSET_DP,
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
        preferences.saveGeometry(safeDefaults)
        preferences.saveOverlayMasterEnabled(true)
        OverlayDiagnostics.clearLastException()
        OverlayRuntimeBus.requestForceResetOrb()
        _uiState.update { state ->
            state.copy(
                overlayMasterEnabled = true,
                geometry = safeDefaults,
                demoOverlayState = state.demoOverlayState.copy(
                    mode = OverlayMode.COMPACT_DROPLET,
                    voiceState = VoiceSessionState.IDLE,
                    audioLevel = 0f,
                    overlayMasterEnabled = true,
                    geometry = safeDefaults
                )
            )
        }
    }

    fun setOnlyShowOnGeminiActivation(enabled: Boolean) {
        val currentCoexistence = _uiState.value.geminiCoexistenceMode
        val nextCoexistence = if (enabled && currentCoexistence == GeminiCoexistenceMode.AUTO_HIDE) {
            GeminiCoexistenceMode.REPLACE_ASSISTANT_SHEET
        } else {
            currentCoexistence
        }
        preferences.saveOnlyShowOnGeminiActivation(enabled)
        OverlayRuntimeBus.setOnlyShowOnGeminiActivation(enabled)
        if (nextCoexistence != currentCoexistence) {
            preferences.saveGeminiCoexistenceMode(nextCoexistence)
            OverlayRuntimeBus.setGeminiCoexistenceMode(nextCoexistence)
        }
        _uiState.update { state ->
            state.copy(
                onlyShowOnGeminiActivation = enabled,
                geminiCoexistenceMode = nextCoexistence,
                demoOverlayState = state.demoOverlayState.copy(
                    onlyShowOnGeminiActivation = enabled,
                    geminiCoexistenceMode = nextCoexistence
                )
            )
        }
    }

    fun setGraphicsQualityTier(tier: GraphicsQualityTier) {
        preferences.saveGraphicsQualityTier(tier)
        RenderPerfProfile.setUserGraphicsQuality(tier)
        _uiState.update { state ->
            state.copy(graphicsQualityTier = tier)
        }
    }

    fun setGeminiCoexistenceMode(mode: GeminiCoexistenceMode) {
        val nextOnlyOnGemini = if (mode == GeminiCoexistenceMode.AUTO_HIDE) {
            false
        } else {
            _uiState.value.onlyShowOnGeminiActivation
        }
        preferences.saveGeminiCoexistenceMode(mode)
        OverlayRuntimeBus.setGeminiCoexistenceMode(mode)
        if (nextOnlyOnGemini != _uiState.value.onlyShowOnGeminiActivation) {
            preferences.saveOnlyShowOnGeminiActivation(nextOnlyOnGemini)
            OverlayRuntimeBus.setOnlyShowOnGeminiActivation(nextOnlyOnGemini)
        }
        _uiState.update { state ->
            state.copy(
                geminiCoexistenceMode = mode,
                onlyShowOnGeminiActivation = nextOnlyOnGemini,
                demoOverlayState = state.demoOverlayState.copy(
                    geminiCoexistenceMode = mode,
                    onlyShowOnGeminiActivation = nextOnlyOnGemini
                )
            )
        }
    }

    fun pinAskLiquidGlassShortcut(): Boolean {
        return com.liquidglass.gemini.ui.LaunchOverlayActivity.requestPinHomeShortcut(getApplication())
    }

    fun activateGeminiIntelligenceOverlay() {
        val ctx = getApplication<Application>()
        if (!checkAccessibilityServiceEnabled()) {
            val intent = android.content.Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { ctx.startActivity(intent) }
            return
        }
        // Preview the Liquid Glass visual overlay without opening Google App or replacing Google's engine
        openDemoStage(OverlayMode.COMPACT_DROPLET)
    }

    fun setAutoScreenContextEnabled(enabled: Boolean) {
        preferences.saveAutoScreenContextEnabled(enabled)
        OverlayRuntimeBus.setAutoScreenContextEnabled(enabled)
        if (!enabled) {
            OverlayRuntimeBus.updateScreenContext("", "")
        }
        _uiState.update { state ->
            state.copy(
                autoScreenContextEnabled = enabled,
                detectedScreenApp = if (enabled) state.detectedScreenApp else "",
                demoOverlayState = state.demoOverlayState.copy(
                    autoScreenContextEnabled = enabled,
                    screenContextApp = if (enabled) state.demoOverlayState.screenContextApp else "",
                    screenContextSummary = if (enabled) state.demoOverlayState.screenContextSummary else ""
                )
            )
        }
    }

    fun setPhotoCrossRefEnabled(enabled: Boolean) {
        preferences.savePhotoCrossRefEnabled(enabled)
        OverlayRuntimeBus.setPhotoCrossRefEnabled(enabled)
        _uiState.update { state ->
            state.copy(
                photoCrossRefEnabled = enabled,
                demoOverlayState = state.demoOverlayState.copy(photoCrossRefEnabled = enabled)
            )
        }
    }

    fun indexGalleryPhotos() {
        if (_uiState.value.photoEmbeddingStats.isIndexing) return
        photoIndexingJob?.cancel()
        photoIndexingJob = viewModelScope.launch {
            photoIndexer.indexFromMediaStore(
                apiKey = preferences.getApiKey(),
                maxPhotos = 36,
                daysBack = 365
            )
        }
    }

    fun indexPickedPhotos(uris: List<Uri>) {
        if (uris.isEmpty() || _uiState.value.photoEmbeddingStats.isIndexing) return
        photoIndexingJob?.cancel()
        photoIndexingJob = viewModelScope.launch {
            photoIndexer.indexPickedUris(
                uris = uris,
                apiKey = preferences.getApiKey()
            )
        }
    }

    fun clearPhotoEmbeddingIndex() {
        photoIndexingJob?.cancel()
        photoIndexer.clearIndex()
    }

    fun setEngineMode(mode: AiEngineMode) {
        preferences.saveEngineMode(mode)
        OverlayRuntimeBus.updateEngineMode(mode)
        _uiState.update { state ->
            state.copy(
                engineMode = mode,
                demoOverlayState = state.demoOverlayState.copy(
                    engineMode = mode,
                    statusBadge = if (mode == AiEngineMode.GEMINI_INTELLIGENCE) {
                        "Gemini Intelligence"
                    } else {
                        "Gemini Glass · 144Hz"
                    }
                )
            )
        }
    }

    fun openVoiceStudio() {
        _uiState.update { it.copy(isVoiceStudioOpen = true) }
    }

    fun closeVoiceStudio() {
        _uiState.update { it.copy(isVoiceStudioOpen = false) }
    }

    fun updateVoiceAccent(accent: VoiceAccent) = updateVoiceConfig { it.copy(accent = accent) }

    fun updateVoiceIndex(voiceIndex: Int) =
        updateVoiceConfig { it.copy(voiceIndex = voiceIndex.coerceIn(1, 7)) }

    fun updateVoicePace(pace: Float) =
        updateVoiceConfig { it.copy(pace = pace.coerceIn(0.65f, 1.45f)) }

    fun updateVoiceExpressivity(expressivity: Float) =
        updateVoiceConfig { it.copy(expressivity = expressivity.coerceIn(0f, 1f)) }

    fun updateVoicePlaybackSpeed(speed: Float) =
        updateVoiceConfig { it.copy(playbackSpeed = speed.coerceIn(0.50f, 2.00f)) }

    fun updateVoicePitch(pitchSemitones: Float) =
        updateVoiceConfig { it.copy(pitchSemitones = pitchSemitones.coerceIn(-6.0f, 6.0f)) }

    fun updateVoiceResonance(resonanceFreqHz: Float) =
        updateVoiceConfig { it.copy(resonanceFreqHz = resonanceFreqHz.coerceIn(280f, 3600f)) }

    fun updateSpatialSurround3d(enabled: Boolean) =
        updateVoiceConfig { it.copy(spatialSurround3d = enabled) }

    fun selectVoiceEqPreset(preset: VoiceEqPreset) =
        updateVoiceConfig { current ->
            val nextBands = if (preset == VoiceEqPreset.CUSTOM) {
                current.eqBandGainsDb
            } else {
                preset.defaultGainsDb
            }
            current.copy(eqPreset = preset, eqBandGainsDb = nextBands)
        }

    fun updateVoiceEqBand(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0..4) return
        updateVoiceConfig { current ->
            val updatedBands = List(5) { idx ->
                if (idx == bandIndex) {
                    val snapped = if (kotlin.math.abs(gainDb) < 0.35f) 0.0f else gainDb
                    snapped.coerceIn(-8.0f, 8.0f)
                } else {
                    (current.eqBandGainsDb.getOrNull(idx) ?: 0.0f).coerceIn(-8.0f, 8.0f)
                }
            }
            current.copy(
                eqPreset = VoiceEqPreset.CUSTOM,
                eqBandGainsDb = updatedBands
            )
        }
    }

    fun updateHapticSyncEnabled(enabled: Boolean) {
        updateVoiceConfig { it.copy(hapticSyncEnabled = enabled) }
        val cfg = _uiState.value.voiceConfig
        if (enabled && cfg.hapticPattern != HapticPatternStyle.OFF) {
            orbHapticEngine.previewPattern(cfg.hapticPattern, cfg.hapticIntensity)
        } else {
            orbHapticEngine.cancelAll()
        }
    }

    fun selectHapticPattern(pattern: HapticPatternStyle) {
        updateVoiceConfig {
            it.copy(
                hapticPattern = pattern,
                hapticSyncEnabled = pattern != HapticPatternStyle.OFF
            )
        }
        if (pattern != HapticPatternStyle.OFF) {
            orbHapticEngine.previewPattern(pattern, _uiState.value.voiceConfig.hapticIntensity)
        } else {
            orbHapticEngine.cancelAll()
        }
    }

    fun updateHapticIntensity(intensity: Float) =
        updateVoiceConfig { it.copy(hapticIntensity = intensity.coerceIn(0.15f, 1.00f)) }

    fun previewHapticSync() {
        val cfg = _uiState.value.voiceConfig
        if (cfg.hapticSyncEnabled && cfg.hapticPattern != HapticPatternStyle.OFF) {
            orbHapticEngine.previewPattern(cfg.hapticPattern, cfg.hapticIntensity)
        }
    }

    fun resetVoiceDsp() =
        updateVoiceConfig {
            it.copy(
                playbackSpeed = 1.0f,
                pitchSemitones = 0.0f,
                resonanceFreqHz = 1100f,
                eqPreset = VoiceEqPreset.FLAT,
                eqBandGainsDb = VoiceEqPreset.FLAT.defaultGainsDb
            )
        }

    private fun updateVoiceConfig(
        transform: (VoiceCustomizationConfig) -> VoiceCustomizationConfig
    ) {
        val updated = transform(_uiState.value.voiceConfig)
        preferences.saveVoiceConfig(updated)
        OverlayRuntimeBus.updateVoiceConfig(updated)
        _uiState.update { state ->
            state.copy(
                voiceConfig = updated,
                demoOverlayState = state.demoOverlayState.copy(voiceConfig = updated)
            )
        }
    }

    fun refreshSystemStatus() {
        val ctx = getApplication<Application>()
        _uiState.update {
            it.copy(
                permissions = readPermissionSnapshot(),
                isAccessibilityEnabled = checkAccessibilityServiceEnabled(),
                canDrawOverlays = checkCanDrawOverlays(),
                hasNotificationPermission = checkNotificationPermission(),
                isBatteryUnrestricted = checkBatteryUnrestricted(),
                isGeminiAppInstalled = GoogleIntelligenceLauncher.isGeminiAppInstalled(ctx),
                isPinShortcutSupported = GoogleIntelligenceLauncher.isPinShortcutSupported(ctx)
            )
        }
    }

    fun onApiKeyChanged(value: String) {
        _uiState.update {
            it.copy(
                apiKeyInput = value,
                geminiStatusMessage = null,
                isGeminiVerified = false
            )
        }
    }

    fun saveAndVerifyApiKey() {
        val trimmed = _uiState.value.apiKeyInput.trim()
        preferences.saveApiKey(trimmed)
        if (trimmed.isBlank()) {
            _uiState.update {
                it.copy(
                    apiKeyInput = "",
                    isApiKeyConfigured = false,
                    isTestingGemini = false,
                    isGeminiVerified = false,
                    geminiStatusMessage = "Key cleared · System Gemini fallback active"
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                apiKeyInput = trimmed,
                isApiKeyConfigured = true,
                isTestingGemini = true,
                isGeminiVerified = false,
                geminiStatusMessage = "Verifying Gemini 2.5 Flash…"
            )
        }

        viewModelScope.launch {
            val result = geminiRestClient.verifyApiKey(trimmed)
            _uiState.update { state ->
                if (result.isSuccess) {
                    state.copy(
                        isTestingGemini = false,
                        isGeminiVerified = true,
                        geminiStatusMessage = result.getOrNull() ?: "Verified · Gemini 2.5 Flash"
                    )
                } else {
                    state.copy(
                        isTestingGemini = false,
                        isGeminiVerified = false,
                        geminiStatusMessage = result.exceptionOrNull()?.message ?: "Invalid Gemini key"
                    )
                }
            }
        }
    }

    fun updateOffsetX(value: Float) =
        updateGeometry {
            it.copy(
                offsetX = value.coerceIn(
                    OverlayDiagnostics.MIN_ORB_OFFSET_X_DP,
                    OverlayDiagnostics.MAX_ORB_OFFSET_X_DP
                )
            )
        }

    fun updateOffsetY(value: Float) = updateOrbTopOffsetDp(value)

    fun updateOrbSizeDp(value: Float) =
        updateGeometry {
            it.copy(
                orbSizeDp = value.coerceIn(
                    OverlayDiagnostics.MIN_ORB_DIAMETER_DP,
                    OverlayDiagnostics.MAX_ORB_DIAMETER_DP
                )
            )
        }

    fun updateOrbCrownHeightDp(value: Float) =
        updateGeometry {
            it.copy(
                orbCrownHeightDp = value.coerceIn(
                    OverlayDiagnostics.MIN_ORB_CROWN_HEIGHT_DP,
                    OverlayDiagnostics.MAX_ORB_CROWN_HEIGHT_DP
                )
            )
        }

    fun updateOrbTopOffsetDp(value: Float) {
        val clamped = value.coerceIn(
            OverlayDiagnostics.MIN_ORB_TOP_OFFSET_DP,
            OverlayDiagnostics.MAX_ORB_TOP_OFFSET_DP
        )
        updateGeometry {
            it.copy(
                orbTopOffsetDp = clamped,
                offsetY = clamped,
                offsetBelowCutoutDp = clamped
            )
        }
    }

    fun updatePillWidthDp(value: Float) =
        updateGeometry { it.copy(pillWidthDp = value.coerceIn(64f, 112f)) }

    fun updatePillHeightDp(value: Float) =
        updateGeometry { it.copy(pillHeightDp = value.coerceIn(24f, 48f)) }

    fun updateCausticPosition(value: Float) =
        updateGeometry { it.copy(causticPosition = value.coerceIn(-0.25f, 0.25f)) }

    fun updateCausticStrength(value: Float) =
        updateGeometry { it.copy(causticStrength = value.coerceIn(0.0f, 2.0f)) }

    fun updateTopMaskOpacity(value: Float) =
        updateGeometry { it.copy(topMaskOpacity = value.coerceIn(0.75f, 1.00f)) }

    fun updateLowerScrimDarkness(value: Float) =
        updateGeometry { it.copy(lowerScrimDarkness = value.coerceIn(0.12f, 0.78f)) }

    fun updateScale(value: Float) = updateGeometry { it.copy(scale = value) }

    fun updateRefractionIndex(value: Float) =
        updateGeometry { it.copy(refractionIndex = value.coerceIn(1.0f, 2.2f)) }

    fun updateDispersionIntensity(value: Float) =
        updateGeometry { it.copy(dispersionIntensity = value.coerceIn(0f, 3.0f)) }

    fun updateFrostBlurIntensity(value: Float) =
        updateGeometry { it.copy(frostBlurIntensity = value.coerceIn(0f, 1.0f)) }

    fun updateGaussianScatter(value: Float) =
        updateGeometry { it.copy(gaussianScatter = value.coerceIn(0f, 18.0f)) }

    fun updateSpecularIntensity(value: Float) =
        updateGeometry { it.copy(specularIntensity = value.coerceIn(0f, 2.0f)) }

    fun updateEnvReflectionIntensity(value: Float) =
        updateGeometry { it.copy(envReflectionIntensity = value.coerceIn(0f, 2.0f)) }

    fun updateParallaxDepth(value: Float) =
        updateGeometry { it.copy(parallaxDepth = value.coerceIn(0f, 2.0f)) }

    fun updateRefractionIntensity(value: Float) {
        val snapped = if (kotlin.math.abs(value - 1.0f) < 0.03f) 1.0f else value
        updateGeometry { it.copy(refractionIntensity = snapped.coerceIn(0f, 2.5f)) }
    }

    fun updateAudioRefractionMultiplier(value: Float) {
        val snapped = if (kotlin.math.abs(value - 1.0f) < 0.03f) 1.0f else value
        updateGeometry { it.copy(audioRefractionMultiplier = snapped.coerceIn(0f, 2.5f)) }
    }

    fun updateWaveFrequency(value: Float) =
        updateGeometry { it.copy(waveFrequency = value.coerceIn(0f, 0.25f)) }

    fun updateWaveSpeed(value: Float) =
        updateGeometry { it.copy(waveSpeed = value.coerceIn(0f, 8.0f)) }

    fun updateWaveAmplitude(value: Float) =
        updateGeometry { it.copy(waveAmplitude = value.coerceIn(0f, 0.25f)) }

    fun resetAudioSettings() {
        updateVoiceConfig {
            it.copy(
                playbackSpeed = 1.0f,
                pitchSemitones = 0.0f
            )
        }
        updateGeometry {
            it.copy(
                refractionIntensity = 1.00f,
                audioRefractionMultiplier = 1.00f
            )
        }
    }

    fun resetOptics() = updateGeometry {
        it.copy(
            offsetX = 0f,
            offsetY = OverlayDiagnostics.DEFAULT_ORB_TOP_OFFSET_DP,
            orbSizeDp = OverlayDiagnostics.DEFAULT_ORB_DIAMETER_DP,
            orbCrownHeightDp = OverlayDiagnostics.DEFAULT_ORB_CROWN_HEIGHT_DP,
            pillWidthDp = 88f,
            pillHeightDp = 36f,
            orbTopOffsetDp = OverlayDiagnostics.DEFAULT_ORB_TOP_OFFSET_DP,
            offsetBelowCutoutDp = OverlayDiagnostics.DEFAULT_ORB_TOP_OFFSET_DP,
            refractionIndex = 1.46f,
            dispersionIntensity = 1.0f,
            frostBlurIntensity = 0.36f,
            gaussianScatter = 4.5f,
            specularIntensity = 1.05f,
            envReflectionIntensity = 0.90f,
            parallaxDepth = 1.00f,
            refractionIntensity = 1.00f,
            audioRefractionMultiplier = 1.00f,
            waveFrequency = 0.042f,
            waveSpeed = 1.65f,
            waveAmplitude = 0.032f,
            causticPosition = 0.0f,
            causticStrength = 1.0f,
            topMaskOpacity = 0.98f,
            lowerScrimDarkness = 0.36f
        )
    }

    fun toggleQuickOrb(enabled: Boolean) = updateGeometry { it.copy(showQuickOrb = enabled) }

    fun resetGeometry() = updateGeometry { OverlayGeometryConfig(showQuickOrb = it.showQuickOrb) }

    fun applyRedMagic10ProPreset() = updateGeometry {
        it.copy(offsetX = 0f, offsetY = 4f, scale = 1.0f)
    }

    private fun updateGeometry(transform: (OverlayGeometryConfig) -> OverlayGeometryConfig) {
        val updated = transform(_uiState.value.geometry)
        preferences.saveGeometry(updated)
        OverlayRuntimeBus.updateGeometry(updated)
        _uiState.update { state ->
            state.copy(
                geometry = updated,
                demoOverlayState = state.demoOverlayState.copy(geometry = updated)
            )
        }
    }

    fun openDemoStage(initialMode: OverlayMode = _uiState.value.demoOverlayState.mode) {
        _uiState.update { state ->
            state.copy(
                isDemoStageOpen = true,
                demoOverlayState = state.demoOverlayState.copy(
                    mode = initialMode,
                    geometry = state.geometry
                )
            )
        }
    }

    fun closeDemoStage() {
        stopVoicePulseSimulation()
        _uiState.update { it.copy(isDemoStageOpen = false) }
    }

    fun setDemoMode(mode: OverlayMode) {
        when (mode) {
            OverlayMode.HALF_SHEET -> {
                pullDownExpandToHalfSheet()
                return
            }
            OverlayMode.FULL_PAGE -> {
                pullDownExpandToFullPage()
                return
            }
            else -> Unit
        }
        _uiState.update { state ->
            state.copy(
                demoOverlayState = state.demoOverlayState.copy(mode = mode)
            )
        }
        orbHapticEngine.onOverlayModeChanged(mode, _uiState.value.voiceConfig)
    }

    fun pullDownExpandToHalfSheet() {
        triggerDemoScreenCaptureFeedback()
        _uiState.update { state ->
            val current = state.demoOverlayState
            val initialDemoText = DemoWidgets.all.first().first
            val shouldSeedHalfDemo = current.lastUserPrompt.isBlank() &&
                (current.transcriptText.isBlank() || current.transcriptText == initialDemoText) &&
                current.activeThreadId == null &&
                current.richWidget == null
            state.copy(
                demoOverlayState = if (shouldSeedHalfDemo) {
                    current.copy(
                        mode = OverlayMode.HALF_SHEET,
                        lastUserPrompt = "",
                        transcriptText = DemoWidgets.AGA_CALATHEA_RESPONSE,
                        followUpPrompt = "",
                        messageCitation = DemoWidgets.agaCalatheaCitation,
                        richWidget = null,
                        statusBadge = "Half-Sheet Glass"
                    )
                } else {
                    current.copy(
                        mode = OverlayMode.HALF_SHEET,
                        statusBadge = "Half-Sheet Glass"
                    )
                }
            )
        }
        orbHapticEngine.onOverlayModeChanged(OverlayMode.HALF_SHEET, _uiState.value.voiceConfig)
    }

    fun pullDownExpandToFullPage() {
        triggerDemoScreenCaptureFeedback()
        _uiState.update { state ->
            val current = state.demoOverlayState
            val initialDemoText = DemoWidgets.all.first().first
            val shouldSeedShowcase = current.lastUserPrompt.isBlank() &&
                (current.transcriptText.isBlank() || current.transcriptText == initialDemoText) &&
                current.activeThreadId == null &&
                current.readerArticle == null
            state.copy(
                demoOverlayState = if (shouldSeedShowcase) {
                    current.copy(
                        mode = OverlayMode.FULL_PAGE,
                        lastUserPrompt = "",
                        transcriptText = DemoWidgets.chapultepecReader.leadParagraph,
                        followUpPrompt = DemoWidgets.chapultepecReader.followUpBubble,
                        messageCitation = null,
                        readerArticle = DemoWidgets.chapultepecReader,
                        richWidget = null,
                        statusBadge = "Reader Glass"
                    )
                } else {
                    current.copy(
                        mode = OverlayMode.FULL_PAGE,
                        statusBadge = "Reader Glass"
                    )
                }
            )
        }
        orbHapticEngine.onOverlayModeChanged(OverlayMode.FULL_PAGE, _uiState.value.voiceConfig)
    }

    fun collapseFromFullPage(dismissCompletely: Boolean = false) {
        var nextMode = OverlayMode.EXPANDED_CARD
        _uiState.update { state ->
            val currentMode = state.demoOverlayState.mode
            nextMode = if (!dismissCompletely && currentMode == OverlayMode.FULL_PAGE) {
                OverlayMode.HALF_SHEET
            } else {
                OverlayMode.EXPANDED_CARD
            }
            state.copy(
                demoOverlayState = state.demoOverlayState.copy(
                    mode = nextMode,
                    isInputFocused = false
                )
            )
        }
        orbHapticEngine.onOverlayModeChanged(nextMode, _uiState.value.voiceConfig)
    }

    fun startNewOverlaySession() {
        _uiState.update { state ->
            state.copy(
                demoOverlayState = state.demoOverlayState.copy(
                    searchQuery = "",
                    lastUserPrompt = "",
                    transcriptText = "",
                    followUpPrompt = "",
                    messageCitation = null,
                    readerArticle = null,
                    richWidget = null,
                    activeThreadId = null,
                    statusBadge = "New Session"
                )
            )
        }
    }

    fun toggleDemoCardMode() {
        var switchedMode = OverlayMode.COMPACT_DROPLET
        _uiState.update { state ->
            val nextMode = when (state.demoOverlayState.mode) {
                OverlayMode.COMPACT_DROPLET -> OverlayMode.ASK_BAR
                OverlayMode.ASK_BAR -> OverlayMode.EXPANDED_CARD
                OverlayMode.EXPANDED_CARD, OverlayMode.HALF_SHEET, OverlayMode.FULL_PAGE -> OverlayMode.COMPACT_DROPLET
            }
            switchedMode = nextMode
            state.copy(
                demoOverlayState = state.demoOverlayState.copy(mode = nextMode)
            )
        }
        orbHapticEngine.onOverlayModeChanged(switchedMode, _uiState.value.voiceConfig)
    }

    fun onDemoSearchQueryChanged(query: String) {
        _uiState.update { state ->
            state.copy(
                demoOverlayState = state.demoOverlayState.copy(searchQuery = query)
            )
        }
    }

    /**
     * If a Gemini API key is configured, runs a REAL Gemini 2.5 Flash request (with tool calls)
     * right inside the glass overlay preview; otherwise displays an instant local preview response.
     */
    fun submitDemoSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val currentEngine = _uiState.value.engineMode
        val targetDisplayMode = when (_uiState.value.demoOverlayState.mode) {
            OverlayMode.HALF_SHEET -> OverlayMode.HALF_SHEET
            OverlayMode.FULL_PAGE -> OverlayMode.FULL_PAGE
            else -> OverlayMode.EXPANDED_CARD
        }

        if (currentEngine == AiEngineMode.GEMINI_INTELLIGENCE || _uiState.value.demoModeEnabled) {
            startVoicePulseSimulation()
            val lower = trimmed.lowercase()
            val reply = when {
                lower.contains("golden gate") || lower.contains("bridge") || lower.contains("orange") ->
                    DemoPreviewReply(DemoWidgets.all[0].first)
                lower.contains("charger") || lower.contains("cowboy") || lower.contains("score") || lower.contains("game") ->
                    DemoPreviewReply(DemoWidgets.all[1].first, widget = DemoWidgets.sportsScore)
                lower.contains("rico") || lower.contains("rhyme") || lower.contains("hedgehog") || lower.contains("message") ->
                    DemoPreviewReply(DemoWidgets.all[2].first)
                lower.contains("park") || lower.contains("bryant") || lower.contains("island") || lower.contains("new york") || lower.contains("map") ->
                    DemoPreviewReply(DemoWidgets.all[3].first)
                lower.contains("chapultepec") || lower.contains("archeolog") || lower.contains("mexico") ->
                    DemoPreviewReply(DemoWidgets.chapultepecReader.leadParagraph, article = DemoWidgets.chapultepecReader)
                lower.contains("weather") ->
                    DemoPreviewReply(DemoWidgets.all[4].first, widget = DemoWidgets.weatherWidget)
                lower.contains("flight") ->
                    DemoPreviewReply(DemoWidgets.all[5].first, widget = DemoWidgets.flightStatus)
                lower.contains("maria") || lower.contains("cookie") || lower.contains("dessert") ->
                    DemoPreviewReply(DemoWidgets.MARIA_DESSERT_RESPONSE, citation = DemoWidgets.mariaDessertCitation)
                else -> {
                    val demoPair = DemoWidgets.all[_uiState.value.demoWidgetIndex]
                    DemoPreviewReply(
                        text = "Visual preview for \"$trimmed\". Activate Google Gemini Intelligence natively or add your Gemini API key for live cloud answers.",
                        widget = demoPair.second
                    )
                }
            }
            val routedMode = OverlayResponseRouter.resolveTargetOverlayMode(
                currentMode = _uiState.value.demoOverlayState.mode,
                prompt = trimmed,
                responseText = reply.text,
                hasRichWidget = reply.widget != null,
                hasReaderArticle = reply.article != null
            )
            _uiState.update { state ->
                state.copy(
                    demoOverlayState = state.demoOverlayState.copy(
                        mode = routedMode,
                        searchQuery = "",
                        lastUserPrompt = trimmed,
                        followUpPrompt = reply.article?.followUpBubble.orEmpty(),
                        messageCitation = reply.citation,
                        readerArticle = reply.article,
                        transcriptText = reply.text,
                        statusBadge = "Visual Preview",
                        richWidget = reply.widget
                    )
                )
            }
            return
        }

        val runningLive = activeLiveSession
        if (runningLive != null && runningLive.isActive()) {
            val captureSnap = ScreenCaptureRuntimeBus.state.value
            val projectedJpeg = if (captureSnap.isCapturing) captureSnap.latestJpegBytes else null
            liveOutputTranscriptBuffer.clear()
            liveInputTranscriptBuffer.clear()
            _uiState.update { state ->
                state.copy(
                    demoOverlayState = state.demoOverlayState.copy(
                        mode = targetDisplayMode,
                        searchQuery = "",
                        lastUserPrompt = trimmed,
                        liveInputTranscript = trimmed
                    )
                )
            }
            runningLive.sendTextTurn(
                apiKey = preferences.getApiKey(),
                prompt = trimmed,
                screenJpeg = projectedJpeg,
                screenContext = _uiState.value.demoOverlayState.screenContextSummary.takeIf { it.isNotBlank() }
            )
            return
        }

        val apiKey = preferences.getApiKey()
        if (apiKey.isBlank()) {
            val demoPair = DemoWidgets.all[_uiState.value.demoWidgetIndex]
            _uiState.update { state ->
                state.copy(
                    demoOverlayState = state.demoOverlayState.copy(
                        mode = targetDisplayMode,
                        searchQuery = "",
                        lastUserPrompt = trimmed,
                        followUpPrompt = "",
                        messageCitation = null,
                        transcriptText = "Add your Gemini API key in Setup for Gemini API mode, or switch the Engine toggle to Gemini Intelligence.",
                        statusBadge = "Preview Mode",
                        richWidget = demoPair.second
                    )
                )
            }
            return
        }

        val currentSnapshot = if (_uiState.value.autoScreenContextEnabled) {
            ScreenContextExtractor.extractForDemoStage(
                context = getApplication(),
                backdropTheme = _uiState.value.demoBackdropTheme,
                overlayState = _uiState.value.demoOverlayState
            )
        } else {
            null
        }

        _uiState.update { state ->
            state.copy(
                detectedScreenApp = currentSnapshot?.windowTitle ?: state.detectedScreenApp,
                demoOverlayState = state.demoOverlayState.copy(
                    mode = targetDisplayMode,
                    searchQuery = "",
                    lastUserPrompt = trimmed,
                    followUpPrompt = "",
                    messageCitation = null,
                    voiceState = VoiceSessionState.THINKING,
                    screenContextApp = currentSnapshot?.appLabel.orEmpty(),
                    screenContextSummary = currentSnapshot?.summaryPromptBlock.orEmpty(),
                    transcriptText = "Asking Gemini 2.5 Flash…",
                    statusBadge = if (currentSnapshot != null) "Gemini + UI Context" else "Gemini 2.5 Flash"
                )
            )
        }

        val photoHint = if (_uiState.value.photoCrossRefEnabled) {
            photoIndexer.buildFastLocalScreenMatchHint(
                screenContextSummary = currentSnapshot?.summaryPromptBlock,
                queryText = trimmed
            )
        } else {
            ""
        }

        val captureState = ScreenCaptureRuntimeBus.state.value
        val projectedJpeg = if (captureState.isCapturing) captureState.latestJpegBytes else null
        val mergedContextSummary = VisualSemanticsAnalyzer.mergeAccessibilityAndVisualContext(
            accessibilitySummary = currentSnapshot?.summaryPromptBlock,
            visualReport = if (captureState.isCapturing) captureState.latestSemantics else null,
            captureMode = captureState.captureMode
        ).takeIf { it.isNotBlank() }

        viewModelScope.launch {
            val response = geminiRestClient.askGemini(
                apiKey = apiKey,
                prompt = trimmed,
                screenJpeg = projectedJpeg,
                screenContextSummary = mergedContextSummary,
                photoCrossRefContext = photoHint
            )
            var savedId = _uiState.value.demoOverlayState.activeThreadId
            if (!response.isError) {
                val savedThread = conversationStore.recordTurn(
                    threadId = savedId,
                    userPrompt = trimmed,
                    geminiResponse = response.text,
                    widget = response.widget,
                    sourceAppLabel = currentSnapshot?.appLabel.orEmpty()
                )
                savedId = savedThread.id
            }
            _uiState.update { state ->
                val resolvedMode = com.liquidglass.gemini.model.OverlayResponseRouter.resolveTargetOverlayMode(
                    currentMode = state.demoOverlayState.mode,
                    prompt = trimmed,
                    responseText = response.text,
                    hasRichWidget = response.widget != null
                )
                state.copy(
                    demoOverlayState = state.demoOverlayState.copy(
                        mode = resolvedMode,
                        voiceState = if (response.isError) VoiceSessionState.ERROR else VoiceSessionState.IDLE,
                        transcriptText = response.text,
                        readerArticle = null,
                        richWidget = response.widget ?: state.demoOverlayState.richWidget,
                        activeThreadId = savedId,
                        statusBadge = if (response.isError) "Gemini Error" else "Gemini 2.5 Flash"
                    )
                )
            }
        }
    }

    fun onThreadSearchQueryChange(query: String) {
        _uiState.update { it.copy(threadSearchQuery = query) }
    }

    fun onSelectThreadFilter(filter: ThreadFilter) {
        _uiState.update { it.copy(threadFilter = filter) }
    }

    fun openThreadDetail(threadId: String) {
        _uiState.update { it.copy(activeThreadId = threadId, isNewThreadDraftOpen = false) }
    }

    fun startNewThreadDraft() {
        _uiState.update { it.copy(activeThreadId = null, isNewThreadDraftOpen = true) }
    }

    fun closeThreadDetail() {
        _uiState.update { it.copy(activeThreadId = null, isNewThreadDraftOpen = false) }
    }

    fun togglePinThread(threadId: String) {
        conversationStore.togglePin(threadId)
    }

    fun deleteThread(threadId: String) {
        conversationStore.deleteThread(threadId)
        _uiState.update { state ->
            if (state.activeThreadId == threadId) {
                state.copy(activeThreadId = null, isNewThreadDraftOpen = false)
            } else {
                state
            }
        }
    }

    fun sendThreadReply(threadId: String?, prompt: String) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty() || _uiState.value.isSendingThreadReply) return

        val existingThread = conversationStore.getThreadById(threadId)
        val apiKey = preferences.getApiKey()
        if (apiKey.isBlank()) {
            val saved = conversationStore.recordTurn(
                threadId = existingThread?.id,
                userPrompt = cleanPrompt,
                geminiResponse = "Saved \"$cleanPrompt\". Activate Google Gemini Intelligence natively on your device to answer with Google's engine inside the Liquid Glass visual overlay."
            )
            _uiState.update {
                it.copy(activeThreadId = saved.id, isNewThreadDraftOpen = false)
            }
            return
        }

        _uiState.update { it.copy(isSendingThreadReply = true) }
        val composedPrompt = if (existingThread != null) {
            ConversationThreadHelper.buildContinuationPrompt(existingThread, cleanPrompt)
        } else {
            cleanPrompt
        }

        val captureState = ScreenCaptureRuntimeBus.state.value
        val projectedJpeg = if (captureState.isCapturing) captureState.latestJpegBytes else null
        val threadScreenContext = VisualSemanticsAnalyzer.mergeAccessibilityAndVisualContext(
            accessibilitySummary = existingThread?.sourceAppLabel
                ?.takeIf { it.isNotBlank() }
                ?.let { "Previous conversation context app: $it" }
                ?: OverlayRuntimeBus.state.value.screenContextSummary.takeIf { it.isNotBlank() },
            visualReport = if (captureState.isCapturing) captureState.latestSemantics else null,
            captureMode = captureState.captureMode
        ).takeIf { it.isNotBlank() }

        viewModelScope.launch {
            val response = geminiRestClient.askGemini(
                apiKey = apiKey,
                prompt = composedPrompt,
                screenJpeg = projectedJpeg,
                screenContextSummary = threadScreenContext
            )
            val saved = conversationStore.recordTurn(
                threadId = existingThread?.id,
                userPrompt = cleanPrompt,
                geminiResponse = response.text,
                widget = response.widget,
                sourceAppLabel = existingThread?.sourceAppLabel.orEmpty()
            )
            _uiState.update {
                it.copy(
                    activeThreadId = saved.id,
                    isNewThreadDraftOpen = false,
                    isSendingThreadReply = false
                )
            }
        }
    }

    fun onThreadWidgetAction(threadId: String, action: GeminiWidgetAction) {
        val thread = conversationStore.getThreadById(threadId) ?: return
        val currentWidget = thread.latestWidget ?: return
        GeminiWidgetActionHandler.applyAction(
            context = getApplication(),
            currentWidget = currentWidget,
            action = action
        )
    }

    fun resumeThreadInOverlay(threadId: String) {
        val thread = conversationStore.getThreadById(threadId) ?: return
        val displayAnswer = thread.latestGeminiMessage?.text ?: thread.previewText
        val attachedWidget = thread.latestWidget
        val badge = "Resumed · ${thread.title.take(18)}"

        OverlayRuntimeBus.update { busState ->
            busState.copy(
                mode = OverlayMode.EXPANDED_CARD,
                transcriptText = displayAnswer,
                richWidget = attachedWidget ?: busState.richWidget,
                activeThreadId = thread.id,
                statusBadge = badge
            )
        }

        _uiState.update { state ->
            state.copy(
                activeThreadId = null,
                isNewThreadDraftOpen = false,
                isDemoStageOpen = true,
                demoOverlayState = state.demoOverlayState.copy(
                    mode = OverlayMode.EXPANDED_CARD,
                    transcriptText = displayAnswer,
                    richWidget = attachedWidget ?: state.demoOverlayState.richWidget,
                    activeThreadId = thread.id,
                    statusBadge = badge
                )
            )
        }
    }

    fun overlayGeminiApp() {
        val ctx = getApplication<Application>()
        if (!checkAccessibilityServiceEnabled()) {
            val intent = android.content.Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
            return
        }

        OverlayRuntimeBus.summonOverlay(
            initialMode = OverlayMode.ASK_BAR,
            badge = "Overlay on Gemini"
        )

        if (!GoogleIntelligenceLauncher.openGeminiApp(ctx)) {
            GoogleIntelligenceLauncher.openGeminiPlayStore(ctx)
        }
    }

    fun downloadGeminiApp() {
        GoogleIntelligenceLauncher.openGeminiPlayStore(getApplication())
    }

    fun pinThreadsShortcut() {
        GoogleIntelligenceLauncher.pinThreadsShortcut(getApplication())
    }

    fun startScreenContextCapture(resultCode: Int, resultData: android.content.Intent) {
        val mode = _uiState.value.screenCaptureState.captureMode
        ScreenContextCaptureService.start(
            context = getApplication(),
            resultCode = resultCode,
            resultData = resultData,
            mode = mode
        )
    }

    fun stopScreenContextCapture() {
        ScreenContextCaptureService.stop(getApplication())
    }

    fun setScreenCaptureMode(mode: ScreenCaptureMode) {
        ScreenContextCaptureService.updateMode(getApplication(), mode)
    }

    fun triggerManualScreenCapture() {
        ScreenContextCaptureService.requestImmediateCapture(getApplication())
    }

    fun shareCurrentVisualStateWithGemini(
        prompt: String = "Analyze the captured screen visual state and UI semantics. Summarize what is visible and suggest the most helpful next action."
    ) {
        if (_uiState.value.isSharingScreenToGemini) return
        val captureState = ScreenCaptureRuntimeBus.state.value
        val apiKey = preferences.getApiKey()
        if (apiKey.isBlank()) {
            _uiState.update {
                it.copy(
                    geminiStatusMessage = "Add your Gemini API key above to analyze captured screen frames."
                )
            }
            return
        }

        ScreenContextCaptureService.requestImmediateCapture(getApplication())
        val accessibilityContext = OverlayRuntimeBus.state.value.screenContextSummary
        val mergedContext = VisualSemanticsAnalyzer.mergeAccessibilityAndVisualContext(
            accessibilitySummary = accessibilityContext,
            visualReport = captureState.latestSemantics,
            captureMode = captureState.captureMode
        ).takeIf { it.isNotBlank() }

        _uiState.update {
            it.copy(
                isSharingScreenToGemini = true,
                demoOverlayState = it.demoOverlayState.copy(
                    mode = OverlayMode.EXPANDED_CARD,
                    voiceState = VoiceSessionState.THINKING,
                    transcriptText = "Sharing MediaProjection frame & UI semantics with Gemini…",
                    statusBadge = "MediaProjection → Gemini"
                )
            )
        }

        viewModelScope.launch {
            val response = geminiRestClient.askGemini(
                apiKey = apiKey,
                prompt = prompt,
                screenJpeg = captureState.latestJpegBytes,
                screenContextSummary = mergedContext
            )
            val savedThread = if (!response.isError) {
                conversationStore.recordTurn(
                    threadId = null,
                    userPrompt = "Screen Context Analysis",
                    geminiResponse = response.text,
                    widget = response.widget,
                    sourceAppLabel = OverlayRuntimeBus.state.value.screenContextApp
                        .ifBlank { "MediaProjection" }
                )
            } else {
                null
            }

            OverlayRuntimeBus.update { busState ->
                busState.copy(
                    mode = OverlayMode.EXPANDED_CARD,
                    transcriptText = response.text,
                    richWidget = response.widget ?: busState.richWidget,
                    activeThreadId = savedThread?.id ?: busState.activeThreadId,
                    statusBadge = if (response.isError) "Gemini Error" else "Screen State Shared"
                )
            }

            _uiState.update { state ->
                state.copy(
                    isSharingScreenToGemini = false,
                    isDemoStageOpen = true,
                    demoOverlayState = state.demoOverlayState.copy(
                        mode = OverlayMode.EXPANDED_CARD,
                        voiceState = if (response.isError) VoiceSessionState.ERROR else VoiceSessionState.IDLE,
                        transcriptText = response.text,
                        richWidget = response.widget ?: state.demoOverlayState.richWidget,
                        activeThreadId = savedThread?.id ?: state.demoOverlayState.activeThreadId,
                        statusBadge = if (response.isError) "Gemini Error" else "Screen State Shared"
                    )
                )
            }
        }
    }

    fun selectDemoBackdropTheme(theme: DemoBackdropTheme) {
        _uiState.update { state ->
            val palette = paletteForTheme(theme)
            val updatedOverlay = when (theme) {
                DemoBackdropTheme.MESSAGES_THREAD -> state.demoOverlayState.copy(
                    ambientPrimaryArgb = palette.primaryArgb,
                    ambientAccentArgb = palette.accentArgb,
                    transcriptText = DemoWidgets.all[2].first,
                    richWidget = null,
                    readerArticle = null
                )
                DemoBackdropTheme.MAPS_MANHATTAN -> state.demoOverlayState.copy(
                    ambientPrimaryArgb = palette.primaryArgb,
                    ambientAccentArgb = palette.accentArgb,
                    transcriptText = DemoWidgets.all[3].first,
                    richWidget = null,
                    readerArticle = null
                )
                DemoBackdropTheme.PRISM_HOMESCREEN -> state.demoOverlayState.copy(
                    ambientPrimaryArgb = palette.primaryArgb,
                    ambientAccentArgb = palette.accentArgb,
                    transcriptText = DemoWidgets.all[1].first,
                    richWidget = DemoWidgets.sportsScore,
                    readerArticle = null
                )
                else -> state.demoOverlayState.copy(
                    ambientPrimaryArgb = palette.primaryArgb,
                    ambientAccentArgb = palette.accentArgb,
                    transcriptText = DemoWidgets.all[0].first,
                    richWidget = null,
                    readerArticle = null
                )
            }
            state.copy(
                demoBackdropTheme = theme,
                demoOverlayState = updatedOverlay
            )
        }
    }

    fun toggleDemoBackdropTheme() {
        val next = when (_uiState.value.demoBackdropTheme) {
            DemoBackdropTheme.TITANIUM_LOCKSCREEN -> DemoBackdropTheme.MESSAGES_THREAD
            DemoBackdropTheme.MESSAGES_THREAD -> DemoBackdropTheme.MAPS_MANHATTAN
            DemoBackdropTheme.MAPS_MANHATTAN -> DemoBackdropTheme.PRISM_HOMESCREEN
            DemoBackdropTheme.PRISM_HOMESCREEN -> DemoBackdropTheme.HOME_WEATHER
            DemoBackdropTheme.HOME_WEATHER -> DemoBackdropTheme.TITANIUM_LOCKSCREEN
        }
        selectDemoBackdropTheme(next)
    }

    fun updateDemoAmbientPalette(primaryArgb: Int, accentArgb: Int) {
        _uiState.update { state ->
            if (state.demoOverlayState.ambientPrimaryArgb == primaryArgb &&
                state.demoOverlayState.ambientAccentArgb == accentArgb
            ) {
                state
            } else {
                state.copy(
                    demoOverlayState = state.demoOverlayState.copy(
                        ambientPrimaryArgb = primaryArgb,
                        ambientAccentArgb = accentArgb
                    )
                )
            }
        }
    }

    private fun paletteForTheme(theme: DemoBackdropTheme): AmbientTintPalette = when (theme) {
        DemoBackdropTheme.HOME_WEATHER -> AmbientTintPalette(
            primaryArgb = 0xFF4F8FEF.toInt(),
            accentArgb = 0xFFD8AF82.toInt()
        )
        DemoBackdropTheme.TITANIUM_LOCKSCREEN -> AmbientTintPalette(
            primaryArgb = 0xFFD8AF82.toInt(),
            accentArgb = 0xFF3CE4FF.toInt()
        )
        DemoBackdropTheme.PRISM_HOMESCREEN -> AmbientTintPalette(
            primaryArgb = 0xFF38BDF8.toInt(),
            accentArgb = 0xFFA855F7.toInt()
        )
        DemoBackdropTheme.MESSAGES_THREAD -> AmbientTintPalette(
            primaryArgb = 0xFF60A5FA.toInt(),
            accentArgb = 0xFF34D399.toInt()
        )
        DemoBackdropTheme.MAPS_MANHATTAN -> AmbientTintPalette(
            primaryArgb = 0xFF38BDF8.toInt(),
            accentArgb = 0xFF4ADE80.toInt()
        )
    }

    fun cycleDemoWidget() {
        _uiState.update { state ->
            val nextIdx = (state.demoWidgetIndex + 1) % DemoWidgets.all.size
            val nextPair = DemoWidgets.all[nextIdx]
            val targetMode = when (state.demoOverlayState.mode) {
                OverlayMode.HALF_SHEET -> OverlayMode.HALF_SHEET
                OverlayMode.FULL_PAGE -> OverlayMode.FULL_PAGE
                else -> OverlayMode.EXPANDED_CARD
            }
            state.copy(
                demoWidgetIndex = nextIdx,
                demoOverlayState = state.demoOverlayState.copy(
                    mode = targetMode,
                    lastUserPrompt = "",
                    followUpPrompt = "",
                    messageCitation = null,
                    readerArticle = null,
                    transcriptText = nextPair.first,
                    richWidget = nextPair.second,
                    statusBadge = "Widget #${nextIdx + 1} · Gemini"
                )
            )
        }
    }

    fun openDefaultAssistantSettings() {
        val ctx = getApplication<Application>()
        val intent = android.content.Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(intent) }.onFailure {
            val fallback = android.content.Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { ctx.startActivity(fallback) }
        }
    }

    private data class DemoPreviewReply(
        val text: String,
        val widget: RichWidgetData? = null,
        val article: ReaderArticleData? = null,
        val citation: MessageCitationData? = null
    )

    fun onDemoWidgetAction(action: GeminiWidgetAction) {
        val current = _uiState.value.demoOverlayState
        val outcome = GeminiWidgetActionHandler.applyAction(
            context = getApplication(),
            currentWidget = current.richWidget,
            action = action
        )
        _uiState.update { state ->
            state.copy(
                demoOverlayState = state.demoOverlayState.copy(
                    richWidget = outcome.updatedWidget ?: state.demoOverlayState.richWidget,
                    statusBadge = outcome.statusBadge ?: state.demoOverlayState.statusBadge
                )
            )
        }
    }

    fun triggerDemoScreenCaptureFeedback() {
        val snapshot = if (_uiState.value.autoScreenContextEnabled) {
            ScreenContextExtractor.extractForDemoStage(
                context = getApplication(),
                backdropTheme = _uiState.value.demoBackdropTheme,
                overlayState = _uiState.value.demoOverlayState
            )
        } else {
            null
        }
        _uiState.update { state ->
            state.copy(
                detectedScreenApp = snapshot?.windowTitle ?: state.detectedScreenApp,
                demoOverlayState = state.demoOverlayState.copy(
                    screenContextApp = snapshot?.appLabel.orEmpty(),
                    screenContextSummary = snapshot?.summaryPromptBlock.orEmpty(),
                    statusBadge = if (snapshot != null) "Screen + UI (${snapshot.structuredNodes.size} nodes)" else "Screen refracted",
                    lastCaptureTimestamp = System.currentTimeMillis()
                )
            )
        }
        val runningSession = activeLiveSession
        if (runningSession != null && runningSession.isActive()) {
            val captureSnap = ScreenCaptureRuntimeBus.state.value
            if (captureSnap.isCapturing) {
                captureSnap.latestJpegBytes?.let { runningSession.sendScreenSnapshot(it) }
            }
            snapshot?.summaryPromptBlock?.takeIf { it.isNotBlank() }?.let {
                runningSession.sendScreenContext(it)
            }
        }
    }

    fun onHostPaused() {
        stopLiveVoiceSession()
        if (_uiState.value.isVoicePulseActive) {
            stopVoicePulseSimulation()
        } else {
            orbHapticEngine.cancelAll()
        }
    }

    fun toggleDemoVoicePulse() {
        toggleLiveVoiceSession()
    }

    fun toggleLiveVoiceSession() {
        if (activeLiveSession?.isActive() == true) {
            stopLiveVoiceSession()
        } else {
            startLiveVoiceSession()
        }
    }

    fun toggleLiveMicMute() {
        val session = activeLiveSession ?: return
        if (!session.isActive()) return
        session.setMuted(!session.isMuted())
    }

    fun interruptLiveVoicePlayback() {
        activeLiveSession?.interruptPlayback()
    }

    fun stopLiveVoiceSession() {
        activeLiveSession?.stopSession()
        activeLiveSession = null
        liveOutputTranscriptBuffer.clear()
        liveInputTranscriptBuffer.clear()
        voiceSimulationJob?.cancel()
        voiceSimulationJob = null
        orbHapticEngine.onVoiceStateTransition(VoiceSessionState.IDLE, _uiState.value.voiceConfig)
        _uiState.update { state ->
            state.copy(
                isVoicePulseActive = false,
                liveAudioMetrics = AudioStreamMetrics(),
                demoOverlayState = state.demoOverlayState.copy(
                    voiceState = VoiceSessionState.IDLE,
                    isMicMuted = false,
                    isVoicePlaceholderMode = false,
                    liveInputTranscript = "",
                    audioLevel = 0.06f,
                    audioSpectrum = AudioSpectrumAnalyzer.EMPTY_SPECTRUM,
                    statusBadge = "Gemini Glass · 144Hz"
                )
            )
        }
    }

    private fun startLiveVoiceSession() {
        voiceSimulationJob?.cancel()
        voiceSimulationJob = null
        activeLiveSession?.stopSession()
        liveOutputTranscriptBuffer.clear()
        liveInputTranscriptBuffer.clear()
        liveSessionStartNanos = System.nanoTime()

        val ctx = getApplication<Application>()
        val hasMicPerm = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasMicPerm) {
            _uiState.update { state ->
                state.copy(
                    isVoicePulseActive = false,
                    demoOverlayState = state.demoOverlayState.copy(
                        voiceState = VoiceSessionState.ERROR,
                        statusBadge = "Mic Permission Needed",
                        transcriptText = "Grant Microphone permission to start real-time Gemini Live voice streaming."
                    )
                )
            }
            return
        }

        val apiKey = preferences.getApiKey().trim()
        val usePlaceholder = apiKey.isBlank()

        val currentSnapshot = if (_uiState.value.autoScreenContextEnabled) {
            ScreenContextExtractor.extractForDemoStage(
                context = ctx,
                backdropTheme = _uiState.value.demoBackdropTheme,
                overlayState = _uiState.value.demoOverlayState
            )
        } else {
            null
        }
        val captureSnap = ScreenCaptureRuntimeBus.state.value
        val projectedJpeg = if (captureSnap.isCapturing) captureSnap.latestJpegBytes else null
        val mergedContext = VisualSemanticsAnalyzer.mergeAccessibilityAndVisualContext(
            accessibilitySummary = currentSnapshot?.summaryPromptBlock,
            visualReport = if (captureSnap.isCapturing) captureSnap.latestSemantics else null,
            captureMode = captureSnap.captureMode
        ).takeIf { it.isNotBlank() }

        val onStateChanged: (VoiceSessionState, String?) -> Unit = { voiceState, badge ->
            if (voiceState == VoiceSessionState.CONNECTING || voiceState == VoiceSessionState.LISTENING) {
                liveSessionStartNanos = System.nanoTime()
            }
            orbHapticEngine.onVoiceStateTransition(voiceState, _uiState.value.voiceConfig)
            val sessionStillActive = voiceState != VoiceSessionState.IDLE && voiceState != VoiceSessionState.ERROR
            _uiState.update { state ->
                state.copy(
                    isVoicePulseActive = sessionStillActive,
                    demoOverlayState = state.demoOverlayState.copy(
                        mode = when {
                            !sessionStillActive -> state.demoOverlayState.mode
                            state.demoOverlayState.mode == OverlayMode.HALF_SHEET -> OverlayMode.HALF_SHEET
                            state.demoOverlayState.mode == OverlayMode.FULL_PAGE -> OverlayMode.FULL_PAGE
                            else -> OverlayMode.EXPANDED_CARD
                        },
                        voiceState = voiceState,
                        isVoicePlaceholderMode = if (sessionStillActive) usePlaceholder else false,
                        statusBadge = badge ?: if (sessionStillActive) "Gemini Live" else "Gemini Glass · 144Hz",
                        transcriptText = if (voiceState == VoiceSessionState.ERROR && !badge.isNullOrBlank()) {
                            badge
                        } else {
                            state.demoOverlayState.transcriptText
                        }
                    )
                )
            }
        }

        val onUserTranscriptDelta: (String) -> Unit = { delta ->
            if (delta.isNotEmpty()) {
                liveInputTranscriptBuffer.append(delta)
                val spoken = liveInputTranscriptBuffer.toString().trim()
                _uiState.update { state ->
                    state.copy(
                        demoOverlayState = state.demoOverlayState.copy(
                            liveInputTranscript = spoken,
                            lastUserPrompt = spoken
                        )
                    )
                }
            }
        }

        val onTranscriptDelta: (String, Boolean) -> Unit = { delta, turnDone ->
            if (delta.isNotEmpty()) {
                liveOutputTranscriptBuffer.append(delta)
                val outputText = liveOutputTranscriptBuffer.toString().trim()
                _uiState.update { state ->
                    state.copy(
                        demoOverlayState = state.demoOverlayState.copy(
                            mode = when (state.demoOverlayState.mode) {
                                OverlayMode.HALF_SHEET -> OverlayMode.HALF_SHEET
                                OverlayMode.FULL_PAGE -> OverlayMode.FULL_PAGE
                                else -> OverlayMode.EXPANDED_CARD
                            },
                            transcriptText = outputText
                        )
                    )
                }
            }
            if (turnDone) {
                val finalAnswer = liveOutputTranscriptBuffer.toString().trim()
                val finalUserSpeech = liveInputTranscriptBuffer.toString().trim()
                if (finalAnswer.isNotEmpty() && !usePlaceholder) {
                    val saved = conversationStore.recordTurn(
                        threadId = _uiState.value.demoOverlayState.activeThreadId,
                        userPrompt = finalUserSpeech,
                        geminiResponse = finalAnswer,
                        widget = _uiState.value.demoOverlayState.richWidget,
                        sourceAppLabel = currentSnapshot?.appLabel.orEmpty().ifBlank { "Gemini Live" }
                    )
                    _uiState.update { state ->
                        state.copy(
                            demoOverlayState = state.demoOverlayState.copy(activeThreadId = saved.id)
                        )
                    }
                }
                liveOutputTranscriptBuffer.clear()
                liveInputTranscriptBuffer.clear()
            }
        }

        val onAudioFrame: (Float, List<Float>) -> Unit = { level, spectrum ->
            val wavePhaseRad = ((System.nanoTime() - liveSessionStartNanos) / 1_000_000_000f) * 1.65f
            val currentVoiceState = _uiState.value.demoOverlayState.voiceState
            orbHapticEngine.onOrbWaveFrame(
                voiceState = currentVoiceState,
                audioLevel = level,
                spectrumBands = spectrum,
                wavePhaseRad = wavePhaseRad,
                config = _uiState.value.voiceConfig
            )
            _uiState.update { state ->
                state.copy(
                    demoOverlayState = state.demoOverlayState.copy(
                        audioLevel = level,
                        audioSpectrum = spectrum
                    )
                )
            }
        }

        val onMuteStateChanged: (Boolean) -> Unit = { muted ->
            _uiState.update { state ->
                state.copy(
                    demoOverlayState = state.demoOverlayState.copy(isMicMuted = muted)
                )
            }
        }

        val onMetricsChanged: (AudioStreamMetrics) -> Unit = { metrics ->
            _uiState.update { state ->
                state.copy(liveAudioMetrics = metrics)
            }
        }

        val session: GeminiLiveVoiceSession = if (usePlaceholder) {
            LocalMicPlaceholderLiveSession(
                context = ctx,
                onStateChanged = onStateChanged,
                onUserTranscriptDelta = onUserTranscriptDelta,
                onTranscriptDelta = onTranscriptDelta,
                onAudioFrame = onAudioFrame,
                onMuteStateChanged = onMuteStateChanged,
                onMetricsChanged = onMetricsChanged
            )
        } else {
            GeminiLiveClient(
                context = ctx,
                onStateChanged = onStateChanged,
                onTranscriptDelta = onTranscriptDelta,
                onAudioFrame = onAudioFrame,
                onRichWidget = { widget ->
                    _uiState.update { state ->
                        state.copy(
                            demoOverlayState = state.demoOverlayState.copy(richWidget = widget)
                        )
                    }
                },
                onUserTranscriptDelta = onUserTranscriptDelta,
                onMuteStateChanged = onMuteStateChanged,
                onMetricsChanged = onMetricsChanged
            )
        }

        activeLiveSession = session
        _uiState.update { state ->
            state.copy(
                isVoicePulseActive = true,
                demoOverlayState = state.demoOverlayState.copy(
                    mode = when (state.demoOverlayState.mode) {
                        OverlayMode.HALF_SHEET -> OverlayMode.HALF_SHEET
                        OverlayMode.FULL_PAGE -> OverlayMode.FULL_PAGE
                        else -> OverlayMode.EXPANDED_CARD
                    },
                    isMicMuted = false,
                    isVoicePlaceholderMode = usePlaceholder,
                    liveInputTranscript = "",
                    transcriptText = if (usePlaceholder) "" else "Connecting real-time audio stream…"
                )
            )
        }

        session.startSession(
            apiKey = apiKey,
            initialScreenJpeg = projectedJpeg,
            initialScreenContext = mergedContext,
            voiceConfig = _uiState.value.voiceConfig
        )
    }

    private fun startVoicePulseSimulation() {
        voiceSimulationJob?.cancel()
        orbHapticEngine.onVoiceStateTransition(VoiceSessionState.SPEAKING, _uiState.value.voiceConfig)
        _uiState.update { state ->
            state.copy(
                isVoicePulseActive = true,
                demoOverlayState = state.demoOverlayState.copy(
                    voiceState = VoiceSessionState.SPEAKING,
                    statusBadge = "Gemini Live · Voice"
                )
            )
        }
        voiceSimulationJob = viewModelScope.launch(Dispatchers.Default) {
            var phaseSec = 0f
            while (isActive) {
                phaseSec += 0.036f
                val pcm = AudioSpectrumAnalyzer.buildSimulatedVoicePcm(phaseSec = phaseSec)
                val analysis = demoSpectrumAnalyzer.analyzePcm16(
                    bytes = pcm,
                    length = pcm.size,
                    sampleRate = 16000,
                    amplification = 1.15f
                )
                orbHapticEngine.onOrbWaveFrame(
                    voiceState = VoiceSessionState.SPEAKING,
                    audioLevel = analysis.rmsLevel,
                    spectrumBands = analysis.bands,
                    wavePhaseRad = phaseSec * 1.65f,
                    config = _uiState.value.voiceConfig
                )
                _uiState.update { state ->
                    state.copy(
                        demoOverlayState = state.demoOverlayState.copy(
                            audioLevel = analysis.rmsLevel,
                            audioSpectrum = analysis.bands
                        )
                    )
                }
                delay(36L)
            }
        }
    }

    private fun stopVoicePulseSimulation() {
        voiceSimulationJob?.cancel()
        voiceSimulationJob = null
        orbHapticEngine.onVoiceStateTransition(VoiceSessionState.IDLE, _uiState.value.voiceConfig)
        _uiState.update { state ->
            state.copy(
                isVoicePulseActive = false,
                demoOverlayState = state.demoOverlayState.copy(
                    voiceState = VoiceSessionState.IDLE,
                    audioLevel = 0.06f,
                    audioSpectrum = AudioSpectrumAnalyzer.EMPTY_SPECTRUM,
                    statusBadge = "Gemini Glass · 144Hz"
                )
            )
        }
    }

    private fun readPermissionSnapshot(): PermissionSnapshot {
        val ctx = getApplication<Application>()
        fun granted(perm: String): Boolean =
            ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED

        return PermissionSnapshot(
            recordAudio = granted(Manifest.permission.RECORD_AUDIO),
            readMediaImages = granted(Manifest.permission.READ_MEDIA_IMAGES),
            accessMediaLocation = granted(Manifest.permission.ACCESS_MEDIA_LOCATION),
            readCalendar = granted(Manifest.permission.READ_CALENDAR)
        )
    }

    private fun checkCanDrawOverlays(): Boolean {
        val ctx = getApplication<Application>()
        return runCatching { Settings.canDrawOverlays(ctx) }.getOrDefault(false)
    }

    private fun checkNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        val ctx = getApplication<Application>()
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun checkBatteryUnrestricted(): Boolean {
        val ctx = getApplication<Application>()
        val pm = ctx.getSystemService(PowerManager::class.java) ?: return false
        return runCatching { pm.isIgnoringBatteryOptimizations(ctx.packageName) }.getOrDefault(false)
    }

    private fun checkAccessibilityServiceEnabled(): Boolean {
        if (OverlayRuntimeBus.state.value.isServiceActive) return true
        val ctx = getApplication<Application>()
        val expectedComponent = ComponentName(ctx, LiquidGlassOverlayService::class.java)
        val enabledServices = Settings.Secure.getString(
            ctx.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(':').any { entry ->
            ComponentName.unflattenFromString(entry) == expectedComponent ||
                entry.contains(LiquidGlassOverlayService::class.java.simpleName)
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeLiveSession?.stopSession()
        activeLiveSession = null
        orbHapticEngine.cancelAll()
        ambientTracker.stop()
        voiceSimulationJob?.cancel()
        photoIndexingJob?.cancel()
    }

    companion object {
        val REQUIRED_PERMISSIONS: Array<String> = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.ACCESS_MEDIA_LOCATION,
            Manifest.permission.READ_CALENDAR
        )
    }
}
