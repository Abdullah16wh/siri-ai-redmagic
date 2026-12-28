package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Assistant
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.ChromeMuted
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.LiquidGlassGeminiTheme
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PrismAmber
import com.example.ui.theme.PrismCyan
import com.liquidglass.gemini.live.AudioSpectrumAnalyzer
import com.liquidglass.gemini.model.AiEngineMode
import com.liquidglass.gemini.model.DemoBackdropTheme
import com.liquidglass.gemini.model.GeminiCoexistenceMode
import com.liquidglass.gemini.model.GeminiWidgetAction
import com.liquidglass.gemini.model.OverlayGeometryConfig
import com.liquidglass.gemini.model.OverlayMode
import com.liquidglass.gemini.model.OverlayRuntimeBus
import com.liquidglass.gemini.model.OverlayUiState
import com.liquidglass.gemini.model.VoiceSessionState
import com.liquidglass.gemini.photos.PhotoEmbeddingStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.liquidglass.gemini.shader.BackdropRippleShader
import com.liquidglass.gemini.shader.LiquidGlassShader
import com.liquidglass.gemini.shader.TouchRippleController
import com.liquidglass.gemini.system.DisplayRefreshHelper
import com.liquidglass.gemini.system.GoogleIntelligenceLauncher
import com.liquidglass.gemini.system.GraphicsQualityTier
import com.liquidglass.gemini.system.RenderPerfProfile
import com.liquidglass.gemini.system.ResolvedGraphicsQuality
import com.liquidglass.gemini.system.rememberEnvironmentTiltState
import com.liquidglass.gemini.ui.ConversationsHubSection
import com.liquidglass.gemini.ui.DemoStageOverlay
import com.liquidglass.gemini.ui.FullPageAssistantSheet
import com.liquidglass.gemini.ui.LiquidGlassAmbientCanvas
import com.liquidglass.gemini.ui.LiquidGlassButton
import com.liquidglass.gemini.ui.LiquidGlassOverlayUI
import com.liquidglass.gemini.ui.LiquidGlassPanel
import com.liquidglass.gemini.ui.LiquidMetalOrbIcon
import com.liquidglass.gemini.ui.OverlayHealthRecoveryCard
import com.liquidglass.gemini.ui.ScreenContextCaptureCard
import com.liquidglass.gemini.ui.ThreadDetailOverlay
import com.liquidglass.gemini.ui.liquidGlassSurface
import com.liquidglass.gemini.ui.liquidGlassWell
import com.liquidglass.gemini.ui.renderHomeWeatherBackdrop
import com.liquidglass.gemini.ui.renderMapsManhattanBackdrop
import com.liquidglass.gemini.ui.renderMessagesThreadBackdrop
import com.liquidglass.gemini.ui.renderPrismHomescreenBackdrop
import com.liquidglass.gemini.ui.renderTitaniumReferenceLockscreen
import com.liquidglass.gemini.ui.toOrbStateMode
import com.liquidglass.gemini.viewmodel.PermissionSnapshot
import com.liquidglass.gemini.viewmodel.SetupViewModel
import java.util.Locale
import kotlin.math.max

class MainActivity : ComponentActivity() {
    private val requestedTabState = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        applyRequestedTabFromIntent(intent)
        val activeDisplay = DisplayRefreshHelper.resolveDefaultDisplay(this)
        val maxRefreshHz = DisplayRefreshHelper.getMaxRefreshRateHz(activeDisplay)
        setContent {
            LiquidGlassGeminiTheme {
                LiquidGlassConsole(
                    maxRefreshHz = maxRefreshHz,
                    requestedTab = requestedTabState.intValue
                )
            }
        }
        window.decorView.post {
            DisplayRefreshHelper.applyUltraSmoothWindowParams(window, activeDisplay)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyRequestedTabFromIntent(intent)
    }

    private fun applyRequestedTabFromIntent(intent: Intent?) {
        if (intent?.getStringExtra(GoogleIntelligenceLauncher.EXTRA_START_TAB) == GoogleIntelligenceLauncher.TAB_THREADS) {
            requestedTabState.intValue = 1
        }
    }
}

@Composable
private fun LiquidGlassConsole(
    maxRefreshHz: Int = 144,
    requestedTab: Int = 0,
    viewModel: SetupViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedTab by rememberSaveable { mutableIntStateOf(requestedTab.coerceIn(0, 1)) } // 0 = Gemini, 1 = Threads

    LaunchedEffect(requestedTab) {
        if (requestedTab == 1) {
            selectedTab = 1
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshSystemStatus()
    }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(24)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.indexPickedPhotos(uris)
        }
    }
    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.startScreenContextCapture(result.resultCode, data)
        }
    }
    val launchScreenCaptureConsent: () -> Unit = {
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        if (manager != null) {
            mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
        }
    }
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemStatus()
        launchScreenCaptureConsent()
    }
    val checklistNotifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemStatus()
    }
    val requestStartScreenCapture: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchScreenCaptureConsent()
        }
    }
    val recordAudioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshSystemStatus()
        if (granted) {
            viewModel.toggleLiveVoiceSession()
        }
    }
    val requestToggleLiveVoice: () -> Unit = {
        if (uiState.isVoicePulseActive) {
            viewModel.stopLiveVoiceSession()
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.toggleLiveVoiceSession()
        } else {
            recordAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    var isHostResumed by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isHostResumed = true
                    OverlayRuntimeBus.setHostAppForeground(true)
                    viewModel.refreshSystemStatus()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isHostResumed = false
                    OverlayRuntimeBus.setHostAppForeground(false)
                    viewModel.onHostPaused()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            isHostResumed = false
            OverlayRuntimeBus.setHostAppForeground(false)
            viewModel.onHostPaused()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val isThreadOverlayOpen = uiState.activeThreadId != null || uiState.isNewThreadDraftOpen
    val isAssistantSheetOpen = uiState.demoOverlayState.mode == OverlayMode.HALF_SHEET ||
        uiState.demoOverlayState.mode == OverlayMode.FULL_PAGE
    val animateMainPreview = isHostResumed &&
        !uiState.isDemoStageOpen &&
        !isThreadOverlayOpen &&
        !isAssistantSheetOpen
    val sysAmbPrimary = Color(uiState.systemAmbientPalette.primaryArgb)
    val sysAmbAccent = Color(uiState.systemAmbientPalette.accentArgb)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        LiquidGlassAmbientCanvas(
            primaryTint = sysAmbPrimary,
            accentTint = sysAmbAccent,
            animateTilt = animateMainPreview
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val headerLiveActive = uiState.liveVoiceState == VoiceSessionState.LISTENING ||
                    uiState.liveVoiceState == VoiceSessionState.SPEAKING ||
                    uiState.liveVoiceState == VoiceSessionState.CONNECTING ||
                    uiState.liveVoiceState == VoiceSessionState.THINKING ||
                    uiState.isVoicePulseActive
                val headerAudioLevel = when {
                    uiState.liveVoiceState == VoiceSessionState.LISTENING ||
                        uiState.liveVoiceState == VoiceSessionState.SPEAKING -> uiState.liveAudioLevel
                    uiState.isVoicePulseActive -> uiState.demoOverlayState.audioLevel
                    uiState.isAccessibilityEnabled -> 0.22f
                    else -> 0.06f
                }
                val headerSpectrum = when {
                    uiState.liveVoiceState == VoiceSessionState.LISTENING ||
                        uiState.liveVoiceState == VoiceSessionState.SPEAKING ||
                        uiState.liveVoiceState == VoiceSessionState.CONNECTING ||
                        uiState.liveVoiceState == VoiceSessionState.THINKING -> uiState.liveAudioSpectrum
                    uiState.isVoicePulseActive -> uiState.demoOverlayState.audioSpectrum
                    else -> emptyList()
                }

                // 1. Non-overlapping Inset-Safe Top Bar
                CompactConsoleHeader(
                    isServiceEnabled = uiState.isAccessibilityEnabled,
                    isGeminiActive = uiState.isGeminiIntelligenceActive,
                    onlyOnGeminiActivation = uiState.onlyShowOnGeminiActivation,
                    isVoiceLive = headerLiveActive,
                    voiceState = if (headerLiveActive) uiState.liveVoiceState else VoiceSessionState.IDLE,
                    audioLevel = headerAudioLevel,
                    audioSpectrum = headerSpectrum,
                    ambientPrimary = sysAmbPrimary,
                    ambientAccent = sysAmbAccent,
                    maxRefreshHz = maxRefreshHz,
                    animateOrb = animateMainPreview,
                    onOrbClick = { viewModel.openDemoStage() }
                )

                // 2. Live Interactive Liquid Glass Preview Bezel (Live AGSL in all 5 states + 4-scene Backdrop Switcher)
                LiveRefractionPreviewCard(
                    overlayState = uiState.demoOverlayState,
                    backdropTheme = uiState.demoBackdropTheme,
                    ambientPrimary = sysAmbPrimary,
                    ambientAccent = sysAmbAccent,
                    animateClock = animateMainPreview,
                    onSelectBackdrop = viewModel::selectDemoBackdropTheme,
                    onSelectMode = viewModel::setDemoMode,
                    onTapToggle = viewModel::toggleDemoCardMode,
                    onLongPressVoice = requestToggleLiveVoice,
                    onSwipeDownCapture = viewModel::triggerDemoScreenCaptureFeedback,
                    onPullDownHalf = viewModel::pullDownExpandToHalfSheet,
                    onPullDownExpand = viewModel::pullDownExpandToFullPage,
                    onSearchQueryChange = viewModel::onDemoSearchQueryChanged,
                    onSubmitQuery = viewModel::submitDemoSearchQuery,
                    onWidgetAction = viewModel::onDemoWidgetAction,
                    onOpenFullScreen = { viewModel.openDemoStage() }
                )

                // 3. Health & Recovery Dashboard (live telemetry, Reset Orb Defaults, Overlay Active, Safe Glass Mode, permissions)
                OverlayHealthRecoveryCard(
                    diagnostics = uiState.diagnostics,
                    overlayMasterEnabled = uiState.overlayMasterEnabled,
                    safeGlassMode = uiState.safeGlassMode,
                    coexistenceMode = uiState.geminiCoexistenceMode,
                    canDrawOverlays = uiState.canDrawOverlays,
                    isAccessibilityEnabled = uiState.isAccessibilityEnabled,
                    hasMicPermission = uiState.permissions.recordAudio,
                    hasNotificationPermission = uiState.hasNotificationPermission,
                    isBatteryUnrestricted = uiState.isBatteryUnrestricted,
                    onToggleOverlayMaster = viewModel::setOverlayMasterEnabled,
                    onForceResetOrb = viewModel::forceResetOrbToSafeDefaults,
                    onToggleSafeGlassMode = viewModel::setSafeGlassMode,
                    onToggleAutoHideGemini = { autoHide ->
                        viewModel.setGeminiCoexistenceMode(
                            if (autoHide) GeminiCoexistenceMode.AUTO_HIDE
                            else GeminiCoexistenceMode.REPLACE_ASSISTANT_SHEET
                        )
                    },
                    onRequestMicPermission = {
                        recordAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !uiState.hasNotificationPermission
                        ) {
                            checklistNotifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(intent) }
                        }
                    },
                    onOpenAssistSettings = viewModel::openDefaultAssistantSettings
                )

                // 4. Primary 2-Pill Liquid Glass Action Bar
                PrimaryActionBar(
                    isAccessibilityEnabled = uiState.isAccessibilityEnabled,
                    onOpenAccessibility = {
                        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(intent) }
                    },
                    onLaunchGemini = {
                        viewModel.openDemoStage(OverlayMode.COMPACT_DROPLET)
                    }
                )

                // 5. Clean 2-Tab Switcher (Gemini | Threads)
                ConsoleTabSwitcher(
                    selectedTab = selectedTab.coerceIn(0, 1),
                    onSelectTab = { selectedTab = it }
                )

                // 5. Focused Active Tab Panel
                AnimatedContent(
                    targetState = selectedTab.coerceIn(0, 1),
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "console_tab_content"
                ) { tab ->
                    when (tab) {
                        0 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                GeminiEngineCard(
                                    engineMode = uiState.engineMode,
                                    onlyShowOnGeminiActivation = uiState.onlyShowOnGeminiActivation,
                                    graphicsQualityTier = uiState.graphicsQualityTier,
                                    geminiCoexistenceMode = uiState.geminiCoexistenceMode,
                                    geometry = uiState.geometry,
                                    apiKeyInput = uiState.apiKeyInput,
                                    selectedGeminiModel = uiState.selectedGeminiModel,
                                    demoModeEnabled = uiState.demoModeEnabled,
                                    isApiKeyConfigured = uiState.isApiKeyConfigured,
                                    isTestingGemini = uiState.isTestingGemini,
                                    isGeminiVerified = uiState.isGeminiVerified,
                                    geminiStatusMessage = uiState.geminiStatusMessage,
                                    onEngineModeSelected = viewModel::setEngineMode,
                                    onToggleOnlyOnGeminiActivation = viewModel::setOnlyShowOnGeminiActivation,
                                    onSelectGraphicsQuality = viewModel::setGraphicsQualityTier,
                                    onSelectCoexistenceMode = viewModel::setGeminiCoexistenceMode,
                                    onPinAskShortcut = { viewModel.pinAskLiquidGlassShortcut() },
                                    onOrbSizeChange = viewModel::updateOrbSizeDp,
                                    onOrbCrownHeightChange = viewModel::updateOrbCrownHeightDp,
                                    onPillWidthChange = viewModel::updatePillWidthDp,
                                    onPillHeightChange = viewModel::updatePillHeightDp,
                                    onOrbTopOffsetChange = viewModel::updateOrbTopOffsetDp,
                                    onOffsetXChange = viewModel::updateOffsetX,
                                    onRefractionIndexChange = viewModel::updateRefractionIndex,
                                    onDispersionIntensityChange = viewModel::updateDispersionIntensity,
                                    onCausticPositionChange = viewModel::updateCausticPosition,
                                    onCausticStrengthChange = viewModel::updateCausticStrength,
                                    onFrostBlurIntensityChange = viewModel::updateFrostBlurIntensity,
                                    onTopMaskOpacityChange = viewModel::updateTopMaskOpacity,
                                    onLowerScrimDarknessChange = viewModel::updateLowerScrimDarkness,
                                    onResetOptics = viewModel::resetOptics,
                                    onApiKeyChanged = viewModel::onApiKeyChanged,
                                    onSelectGeminiModel = viewModel::setSelectedGeminiModel,
                                    onToggleDemoMode = viewModel::setDemoModeEnabled,
                                    onSaveAndVerify = viewModel::saveAndVerifyApiKey,
                                    onOpenAssistSettings = viewModel::openDefaultAssistantSettings,
                                    onPreviewSiriOverlay = {
                                        viewModel.openDemoStage(OverlayMode.COMPACT_DROPLET)
                                        if (!uiState.isVoicePulseActive) {
                                            requestToggleLiveVoice()
                                        }
                                    }
                                )
                                ScreenContextCaptureCard(
                                    captureState = uiState.screenCaptureState,
                                    isSharingToGemini = uiState.isSharingScreenToGemini,
                                    detectedScreenApp = uiState.detectedScreenApp,
                                    onStartCapture = requestStartScreenCapture,
                                    onStopCapture = viewModel::stopScreenContextCapture,
                                    onSelectMode = viewModel::setScreenCaptureMode,
                                    onCaptureNow = viewModel::triggerManualScreenCapture,
                                    onShareWithGemini = {
                                        viewModel.shareCurrentVisualStateWithGemini()
                                    }
                                )
                                CompactPermissionsCard(
                                    permissions = uiState.permissions,
                                    autoScreenContextEnabled = uiState.autoScreenContextEnabled,
                                    detectedScreenApp = uiState.detectedScreenApp,
                                    photoCrossRefEnabled = uiState.photoCrossRefEnabled,
                                    photoEmbeddingStats = uiState.photoEmbeddingStats,
                                    onToggleAutoScreenContext = viewModel::setAutoScreenContextEnabled,
                                    onTogglePhotoCrossRef = viewModel::setPhotoCrossRefEnabled,
                                    onIndexGallery = {
                                        if (uiState.permissions.readMediaImages) {
                                            viewModel.indexGalleryPhotos()
                                        } else {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                    },
                                    onPickPhotosToIndex = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onClearPhotoIndex = viewModel::clearPhotoEmbeddingIndex,
                                    onRequestAll = {
                                        permissionLauncher.launch(SetupViewModel.REQUIRED_PERMISSIONS)
                                    }
                                )
                            }
                        }

                        else -> {
                            ConversationsHubSection(
                                threads = uiState.threads,
                                searchQuery = uiState.threadSearchQuery,
                                activeFilter = uiState.threadFilter,
                                isGeminiAppInstalled = uiState.isGeminiAppInstalled,
                                isAccessibilityEnabled = uiState.isAccessibilityEnabled,
                                isPinShortcutSupported = uiState.isPinShortcutSupported,
                                ambientPrimary = sysAmbPrimary,
                                ambientAccent = sysAmbAccent,
                                onSearchQueryChange = viewModel::onThreadSearchQueryChange,
                                onSelectFilter = viewModel::onSelectThreadFilter,
                                onOpenThread = viewModel::openThreadDetail,
                                onStartNewChat = viewModel::startNewThreadDraft,
                                onQuickStarterPrompt = { starter ->
                                    viewModel.startNewThreadDraft()
                                    viewModel.sendThreadReply(null, starter)
                                },
                                onOverlayGeminiApp = viewModel::overlayGeminiApp,
                                onDownloadGeminiApp = viewModel::downloadGeminiApp,
                                onPinThreadsShortcut = viewModel::pinThreadsShortcut
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        // Full-Screen Optical Refraction Stage
        AnimatedVisibility(
            visible = uiState.isDemoStageOpen,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val activeDemoThread = remember(uiState.threads, uiState.demoOverlayState.activeThreadId) {
                uiState.threads.firstOrNull { it.id == uiState.demoOverlayState.activeThreadId }
            }
            DemoStageOverlay(
                overlayState = uiState.demoOverlayState,
                backdropTheme = uiState.demoBackdropTheme,
                isVoicePulsing = uiState.isVoicePulseActive,
                onSelectMode = viewModel::setDemoMode,
                onTapToggle = viewModel::toggleDemoCardMode,
                onLongPressVoice = requestToggleLiveVoice,
                onToggleMute = viewModel::toggleLiveMicMute,
                onStopLiveVoice = viewModel::stopLiveVoiceSession,
                onSwipeDownCapture = viewModel::triggerDemoScreenCaptureFeedback,
                onPullDownHalf = viewModel::pullDownExpandToHalfSheet,
                onPullDownExpand = viewModel::pullDownExpandToFullPage,
                onCollapseFullPage = { viewModel.collapseFromFullPage(dismissCompletely = false) },
                onDismissSheet = { viewModel.collapseFromFullPage(dismissCompletely = true) },
                onNewChat = viewModel::startNewOverlaySession,
                threadMessages = activeDemoThread?.messages.orEmpty(),
                onSearchQueryChange = viewModel::onDemoSearchQueryChanged,
                onSubmitQuery = viewModel::submitDemoSearchQuery,
                onToggleBackdrop = viewModel::toggleDemoBackdropTheme,
                onCycleWidget = viewModel::cycleDemoWidget,
                onBackdropPaletteExtracted = viewModel::updateDemoAmbientPalette,
                onWidgetAction = viewModel::onDemoWidgetAction,
                onClose = viewModel::closeDemoStage
            )
        }

        // Pulled-down Half-Sheet & Full-Page Liquid Glass Sheet from Home Preview Card
        AnimatedVisibility(
            visible = (uiState.demoOverlayState.mode == OverlayMode.HALF_SHEET ||
                uiState.demoOverlayState.mode == OverlayMode.FULL_PAGE) &&
                !uiState.isDemoStageOpen &&
                !isThreadOverlayOpen,
            enter = fadeIn() + slideInVertically { -it / 5 },
            exit = fadeOut() + slideOutVertically { -it / 5 }
        ) {
            val activeHomeThread = remember(uiState.threads, uiState.demoOverlayState.activeThreadId) {
                uiState.threads.firstOrNull { it.id == uiState.demoOverlayState.activeThreadId }
            }
            FullPageAssistantSheet(
                state = uiState.demoOverlayState.copy(
                    ambientPrimaryArgb = uiState.systemAmbientPalette.primaryArgb,
                    ambientAccentArgb = uiState.systemAmbientPalette.accentArgb
                ),
                threadMessages = activeHomeThread?.messages.orEmpty(),
                animateClock = isHostResumed,
                onCollapse = { viewModel.collapseFromFullPage(dismissCompletely = false) },
                onExpandToFull = viewModel::pullDownExpandToFullPage,
                onDismissSheet = { viewModel.collapseFromFullPage(dismissCompletely = true) },
                onQueryChange = viewModel::onDemoSearchQueryChanged,
                onSubmitQuery = viewModel::submitDemoSearchQuery,
                onMicClick = requestToggleLiveVoice,
                onToggleMute = viewModel::toggleLiveMicMute,
                onStopLiveVoice = viewModel::stopLiveVoiceSession,
                onCaptureScreen = viewModel::triggerDemoScreenCaptureFeedback,
                onPickPhoto = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onNewChat = viewModel::startNewOverlaySession,
                onWidgetAction = viewModel::onDemoWidgetAction
            )
        }

        // Full-Screen Masonry Thread Continuation & Overlay Handoff View
        AnimatedVisibility(
            visible = isThreadOverlayOpen,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val activeThread = remember(uiState.threads, uiState.activeThreadId) {
                uiState.threads.firstOrNull { it.id == uiState.activeThreadId }
            }
            ThreadDetailOverlay(
                thread = activeThread,
                isNewDraft = uiState.isNewThreadDraftOpen,
                isSendingReply = uiState.isSendingThreadReply,
                isGeminiAppInstalled = uiState.isGeminiAppInstalled,
                ambientPrimary = sysAmbPrimary,
                ambientAccent = sysAmbAccent,
                onSendMessage = viewModel::sendThreadReply,
                onResumeInOverlay = viewModel::resumeThreadInOverlay,
                onOverlayGeminiApp = viewModel::overlayGeminiApp,
                onTogglePin = viewModel::togglePinThread,
                onDeleteThread = viewModel::deleteThread,
                onWidgetAction = viewModel::onThreadWidgetAction,
                onClose = viewModel::closeThreadDetail
            )
        }
    }
}

@Composable
private fun CompactConsoleHeader(
    isServiceEnabled: Boolean,
    isGeminiActive: Boolean,
    onlyOnGeminiActivation: Boolean,
    isVoiceLive: Boolean,
    voiceState: VoiceSessionState,
    audioLevel: Float,
    audioSpectrum: List<Float>,
    ambientPrimary: Color,
    ambientAccent: Color,
    maxRefreshHz: Int,
    animateOrb: Boolean,
    onOrbClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .liquidGlassSurface(
                        cornerRadius = 50.dp,
                        tint = if (isVoiceLive || isGeminiActive) ambientAccent else Color.Transparent,
                        elevated = true,
                        meniscusStrength = 1.2f,
                        rimStrength = 1.15f
                    )
                    .padding(horizontal = 5.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                LiquidMetalOrbIcon(
                    size = 38.dp,
                    audioLevel = audioLevel,
                    spectrumBands = audioSpectrum,
                    isActive = isVoiceLive || isGeminiActive,
                    showSpectrum = isVoiceLive,
                    stateMode = if (isVoiceLive) voiceState.toOrbStateMode() else if (isGeminiActive) 1f else 0f,
                    animateClock = animateOrb,
                    ambientPrimary = ambientPrimary,
                    ambientAccent = ambientAccent,
                    contentDescriptionText = stringResource(R.string.cd_chrome_orb),
                    testTagName = "hero_liquid_glass_badge",
                    onClick = onOrbClick
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val hwLabel = RenderPerfProfile.hardwareBadgeLabel
                Text(
                    text = if (hwLabel.isNotBlank()) {
                        "Visual Overlay · $hwLabel"
                    } else {
                        "Visual Overlay · ${maxRefreshHz}Hz"
                    },
                    fontSize = 11.5.sp,
                    color = ChromeMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .liquidGlassSurface(
                        cornerRadius = 50.dp,
                        tint = Color.Transparent,
                        elevated = true
                    )
                    .padding(horizontal = 13.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                val statusDotColor = if (isServiceEnabled) EmeraldLive else PrismAmber
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .drawBehind {
                            drawCircle(
                                color = statusDotColor.copy(alpha = 0.42f),
                                radius = size.minDimension * 0.95f
                            )
                        }
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                val statusText = when {
                    isGeminiActive -> "Gemini On"
                    isServiceEnabled && onlyOnGeminiActivation -> "Armed"
                    isServiceEnabled -> "Active"
                    else -> "Setup"
                }
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ChromeSilver
                )
            }
        }
    }
}

@Composable
private fun LiveRefractionPreviewCard(
    overlayState: OverlayUiState,
    backdropTheme: DemoBackdropTheme,
    ambientPrimary: Color,
    ambientAccent: Color,
    animateClock: Boolean,
    onSelectBackdrop: (DemoBackdropTheme) -> Unit,
    onSelectMode: (OverlayMode) -> Unit,
    onTapToggle: () -> Unit,
    onLongPressVoice: () -> Unit,
    onSwipeDownCapture: () -> Unit,
    onPullDownHalf: () -> Unit,
    onPullDownExpand: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onWidgetAction: (GeminiWidgetAction) -> Unit = {},
    onOpenFullScreen: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    val previewHeight by animateDpAsState(
        targetValue = when (overlayState.mode) {
            OverlayMode.EXPANDED_CARD -> 446.dp
            OverlayMode.COMPACT_DROPLET -> 296.dp
            else -> 316.dp
        },
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 400f),
        label = "preview_card_height"
    )
    var stageOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var isBackdropRippleActive by remember { mutableStateOf(false) }

    val rippleController = remember { TouchRippleController() }
    val backdropRippleController = remember { BackdropRippleShader.Controller() }
    val backdropRippleBrush = remember(backdropRippleController) {
        backdropRippleController.runtimeShader?.let { ShaderBrush(it) }
    }
    var rippleTickNanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(rippleController, rippleController.rippleEpoch) {
        var now = System.nanoTime()
        if (!rippleController.hasActiveRipples(now)) {
            isBackdropRippleActive = false
            return@LaunchedEffect
        }
        isBackdropRippleActive = true
        rippleTickNanos = now
        try {
            while (rippleController.hasActiveRipples(now)) {
                val delayMs = RenderPerfProfile.frameDelayMillis(isActivelyAnimating = true)
                if (delayMs > 0L) delay(delayMs)
                withFrameNanos {
                    now = System.nanoTime()
                    rippleTickNanos = now
                }
            }
        } finally {
            isBackdropRippleActive = false
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(previewHeight)
            .clip(RoundedCornerShape(32.dp))
            .background(Color.Black)
            .border(
                width = 1.15.dp,
                brush = Brush.linearGradient(
                    0.00f to Color.White.copy(alpha = 0.46f),
                    0.26f to ambientAccent.copy(alpha = 0.34f),
                    0.55f to Color.White.copy(alpha = 0.08f),
                    1.00f to Color.White.copy(alpha = 0.28f)
                ),
                shape = RoundedCornerShape(32.dp)
            )
            .onGloballyPositioned { coords ->
                stageOriginInRoot = coords.positionInRoot()
            }
            .pointerInput(rippleController) {
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial
                    )
                    rippleController.trigger(down.position.x, down.position.y)
                }
            }
            .testTag("live_refraction_preview_card")
    ) {
        val widthPx = with(density) { maxWidth.toPx().toInt().coerceAtLeast(320) }
        val heightPx = with(density) { 430.dp.toPx().toInt().coerceAtLeast(420) }

        val previewBackdrop by produceState<android.graphics.Bitmap?>(
            initialValue = null,
            backdropTheme,
            widthPx,
            heightPx
        ) {
            val targetScale = RenderPerfProfile.backdropRenderScale
            val targetW = (widthPx * targetScale).toInt().coerceAtLeast(180)
            val targetH = (heightPx * targetScale).toInt().coerceAtLeast(240)
            val scaledDensity = density.density * targetScale
            value = withContext(Dispatchers.Default) {
                when (backdropTheme) {
                    DemoBackdropTheme.TITANIUM_LOCKSCREEN ->
                        renderTitaniumReferenceLockscreen(targetW, targetH, 0f, scaledDensity)
                    DemoBackdropTheme.MESSAGES_THREAD ->
                        renderMessagesThreadBackdrop(targetW, targetH, 0f, scaledDensity)
                    DemoBackdropTheme.MAPS_MANHATTAN ->
                        renderMapsManhattanBackdrop(targetW, targetH, 0f, scaledDensity)
                    DemoBackdropTheme.PRISM_HOMESCREEN ->
                        renderPrismHomescreenBackdrop(context, targetW, targetH, 0f, scaledDensity)
                    DemoBackdropTheme.HOME_WEATHER ->
                        renderHomeWeatherBackdrop(targetW, targetH, 0f, scaledDensity)
                }
            }
        }

        val liveState = remember(overlayState, previewBackdrop) {
            overlayState.copy(
                backdropBitmap = previewBackdrop
            )
        }

        // Live Backdrop + Simulated S21 FE Punch-Hole Camera + Real AGSL Refraction Overlay across ALL 5 modes
        Box(modifier = Modifier.fillMaxSize()) {
            previewBackdrop?.let { bmp ->
                if (isBackdropRippleActive && backdropRippleBrush != null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val frameNow = rippleTickNanos.let { if (it != 0L) it else System.nanoTime() }
                        val (r0, r1) = rippleController.sampleSlots(nowNanos = frameNow)
                        val ready = backdropRippleController.updateUniforms(
                            canvasSize = size,
                            backdrop = bmp,
                            ripple0 = r0,
                            ripple1 = r1,
                            refractionIndex = liveState.geometry.refractionIndex,
                            dispersionIntensity = liveState.geometry.dispersionIntensity,
                            refractionIntensity = liveState.geometry.refractionIntensity,
                            cropTopCenter = true
                        )
                        if (ready) {
                            drawRect(brush = backdropRippleBrush)
                        }
                    }
                } else {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                // Simulated S21 FE physical punch-hole camera cutout directly beneath the dark glass crown
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF04060A))
                        .border(1.dp, Color(0xFF2B3A54).copy(alpha = 0.72f), CircleShape)
                        .testTag("simulated_punch_hole_camera")
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF15294A))
                    )
                }

                LiquidGlassOverlayUI(
                    state = liveState,
                    onTapToggle = onTapToggle,
                    onLongPressVoice = onLongPressVoice,
                    onSwipeDownCapture = onSwipeDownCapture,
                    onPullDownHalf = onPullDownHalf,
                    onPullDownExpand = onPullDownExpand,
                    onSearchQueryChange = onSearchQueryChange,
                    onSubmitQuery = onSubmitQuery,
                    onWidgetAction = onWidgetAction,
                    stageOriginInRoot = stageOriginInRoot,
                    applyGeometryOffsets = true,
                    animateClock = animateClock,
                    rippleController = rippleController,
                    captureLocalTaps = false
                )
            }
        }

        // Top-right Fullscreen expand button (48dp accessible touch target)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = 8.dp)
                .size(48.dp)
                .clip(CircleShape)
                .liquidGlassSurface(
                    cornerRadius = 24.dp,
                    elevated = true,
                    meniscusStrength = 1.15f
                )
                .clickable(onClick = onOpenFullScreen)
                .testTag("test_demo_card_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Fullscreen,
                contentDescription = "Open full screen preview",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }

        // Bottom Controls Stack: 4-Scene Backdrop Switcher + Centered Non-Clipping 5-Mode Pill Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Compact 4-Scene Preview Backdrop Switcher (9:41 | Messages | Maps | Home)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .liquidGlassWell(cornerRadius = 50.dp)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val scenes = listOf(
                    DemoBackdropTheme.TITANIUM_LOCKSCREEN to "9:41",
                    DemoBackdropTheme.MESSAGES_THREAD to "Messages",
                    DemoBackdropTheme.MAPS_MANHATTAN to "Maps",
                    DemoBackdropTheme.PRISM_HOMESCREEN to "Home"
                )
                scenes.forEach { (scene, label) ->
                    val active = backdropTheme == scene ||
                        (scene == DemoBackdropTheme.PRISM_HOMESCREEN && backdropTheme == DemoBackdropTheme.HOME_WEATHER)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .then(
                                if (active) {
                                    Modifier.background(Color.White.copy(alpha = 0.22f))
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onSelectBackdrop(scene) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("preview_backdrop_${scene.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 10.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) Color.White else Color.White.copy(alpha = 0.70f),
                            maxLines = 1
                        )
                    }
                }
            }

            // Centered 5-Mode Selector (Orb | Ask | Card | Half | Full) — Equal weight, zero clipping, 48dp targets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .liquidGlassWell(cornerRadius = 50.dp)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MiniStageChip(
                    label = "Orb",
                    selected = overlayState.mode == OverlayMode.COMPACT_DROPLET,
                    onClick = { onSelectMode(OverlayMode.COMPACT_DROPLET) },
                    modifier = Modifier.weight(1f),
                    testTag = "preview_chip_droplet"
                )
                MiniStageChip(
                    label = "Ask",
                    selected = overlayState.mode == OverlayMode.ASK_BAR,
                    onClick = { onSelectMode(OverlayMode.ASK_BAR) },
                    modifier = Modifier.weight(1f),
                    testTag = "preview_chip_ask"
                )
                MiniStageChip(
                    label = "Card",
                    selected = overlayState.mode == OverlayMode.EXPANDED_CARD,
                    onClick = { onSelectMode(OverlayMode.EXPANDED_CARD) },
                    modifier = Modifier.weight(1f),
                    testTag = "preview_chip_card"
                )
                MiniStageChip(
                    label = stringResource(R.string.half_sheet_stage_label),
                    selected = overlayState.mode == OverlayMode.HALF_SHEET,
                    onClick = onPullDownHalf,
                    modifier = Modifier.weight(1f),
                    testTag = "preview_chip_half"
                )
                MiniStageChip(
                    label = stringResource(R.string.full_page_stage_label),
                    selected = overlayState.mode == OverlayMode.FULL_PAGE,
                    onClick = onPullDownExpand,
                    modifier = Modifier.weight(1f),
                    testTag = "preview_chip_full"
                )
            }
        }
    }
}

@Composable
private fun MiniStageChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .then(
                if (selected) {
                    Modifier.liquidGlassSurface(
                        cornerRadius = 50.dp,
                        elevated = true,
                        meniscusStrength = 1.1f
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.76f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PrimaryActionBar(
    isAccessibilityEnabled: Boolean,
    onOpenAccessibility: () -> Unit,
    onLaunchGemini: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LiquidGlassButton(
            onClick = onOpenAccessibility,
            accentColor = if (isAccessibilityEnabled) EmeraldLive else null,
            height = 52.dp,
            modifier = Modifier
                .weight(1.15f)
                .testTag("open_accessibility_settings_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.AccessibilityNew,
                contentDescription = null,
                tint = if (isAccessibilityEnabled) EmeraldLive else Color.White,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = if (isAccessibilityEnabled) {
                    stringResource(R.string.primary_overlay_armed)
                } else {
                    stringResource(R.string.primary_enable_overlay)
                },
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }

        LiquidGlassButton(
            onClick = onLaunchGemini,
            accentColor = AppleBlue,
            height = 52.dp,
            modifier = Modifier
                .weight(1f)
                .testTag("launch_google_intelligence_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = stringResource(R.string.primary_activate_gemini),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ConsoleTabSwitcher(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .liquidGlassWell(cornerRadius = 50.dp)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        TabItem(
            label = stringResource(R.string.tab_gemini),
            selected = selectedTab == 0,
            onClick = { onSelectTab(0) },
            modifier = Modifier
                .weight(1f)
                .testTag("tab_gemini_engine")
        )
        TabItem(
            label = stringResource(R.string.tab_threads),
            selected = selectedTab == 1,
            onClick = { onSelectTab(1) },
            modifier = Modifier
                .weight(1f)
                .testTag("tab_threads_hub")
        )
    }
}

@Composable
private fun TabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .then(
                if (selected) {
                    Modifier.liquidGlassSurface(
                        cornerRadius = 50.dp,
                        tint = Color.Transparent,
                        elevated = true,
                        meniscusStrength = 1.15f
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
            style = MaterialTheme.typography.labelLarge,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else ChromeMuted
        )
    }
}

@Composable
private fun GeminiEngineCard(
    engineMode: AiEngineMode,
    onlyShowOnGeminiActivation: Boolean,
    graphicsQualityTier: GraphicsQualityTier,
    geminiCoexistenceMode: GeminiCoexistenceMode,
    geometry: OverlayGeometryConfig,
    apiKeyInput: String,
    selectedGeminiModel: String,
    demoModeEnabled: Boolean,
    isApiKeyConfigured: Boolean,
    isTestingGemini: Boolean,
    isGeminiVerified: Boolean,
    geminiStatusMessage: String?,
    onEngineModeSelected: (AiEngineMode) -> Unit,
    onToggleOnlyOnGeminiActivation: (Boolean) -> Unit,
    onSelectGraphicsQuality: (GraphicsQualityTier) -> Unit,
    onSelectCoexistenceMode: (GeminiCoexistenceMode) -> Unit,
    onPinAskShortcut: () -> Unit,
    onOrbSizeChange: (Float) -> Unit,
    onOrbCrownHeightChange: (Float) -> Unit,
    onPillWidthChange: (Float) -> Unit,
    onPillHeightChange: (Float) -> Unit,
    onOrbTopOffsetChange: (Float) -> Unit,
    onOffsetXChange: (Float) -> Unit,
    onRefractionIndexChange: (Float) -> Unit,
    onDispersionIntensityChange: (Float) -> Unit,
    onCausticPositionChange: (Float) -> Unit,
    onCausticStrengthChange: (Float) -> Unit,
    onFrostBlurIntensityChange: (Float) -> Unit,
    onTopMaskOpacityChange: (Float) -> Unit,
    onLowerScrimDarknessChange: (Float) -> Unit,
    onResetOptics: () -> Unit,
    onApiKeyChanged: (String) -> Unit,
    onSelectGeminiModel: (String) -> Unit,
    onToggleDemoMode: (Boolean) -> Unit,
    onSaveAndVerify: () -> Unit,
    onOpenAssistSettings: () -> Unit,
    onPreviewSiriOverlay: () -> Unit
) {
    var showOpticsPanel by rememberSaveable { mutableStateOf(true) }
    var showApiKeyPanel by rememberSaveable { mutableStateOf(false) }
    var revealApiKey by remember { mutableStateOf(false) }
    val hwBadge = RenderPerfProfile.hardwareBadgeLabel
    val resolvedQuality = RenderPerfProfile.activeProfile.resolveGraphicsQuality(graphicsQualityTier)
    val qualitySummary = when (resolvedQuality) {
        ResolvedGraphicsQuality.HIGH_QUALITY -> stringResource(R.string.graphics_quality_high_desc)
        ResolvedGraphicsQuality.BALANCED -> stringResource(R.string.graphics_quality_balanced_desc)
        ResolvedGraphicsQuality.PERFORMANCE -> stringResource(R.string.graphics_quality_perf_desc)
    }

    SleekGlassPanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = ChromeSilver,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.visual_overlay_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
            StatusPill(
                text = hwBadge.ifBlank { stringResource(R.string.visual_only_badge) },
                color = Color.White
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Overlay Activation Trigger Toggle (default ON: appears only when Gemini Intelligence activates)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .liquidGlassWell(cornerRadius = 18.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.only_on_gemini_activation_title),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.only_on_gemini_activation_subtitle),
                    fontSize = 11.5.sp,
                    color = ChromeMuted,
                    lineHeight = 16.sp
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Switch(
                checked = onlyShowOnGeminiActivation,
                onCheckedChange = onToggleOnlyOnGeminiActivation,
                modifier = Modifier.testTag("toggle_only_on_gemini_activation"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = AppleBlue.copy(alpha = 0.65f),
                    uncheckedThumbColor = ChromeMuted,
                    uncheckedTrackColor = Color.White.copy(alpha = 0.14f)
                )
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Adaptive Graphics Quality Selector (Auto / High / Balanced / Perf)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .liquidGlassWell(cornerRadius = 18.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.graphics_quality_title),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                val resolvedBadge = when (resolvedQuality) {
                    ResolvedGraphicsQuality.HIGH_QUALITY -> "High"
                    ResolvedGraphicsQuality.BALANCED -> "Balanced"
                    ResolvedGraphicsQuality.PERFORMANCE -> "Perf"
                }
                Text(
                    text = if (graphicsQualityTier == GraphicsQualityTier.AUTO) "Auto · $resolvedBadge" else graphicsQualityTier.label,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = PrismCyan
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GraphicsQualityTier.entries.forEach { tier ->
                    val selected = graphicsQualityTier == tier
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(50))
                            .then(
                                if (selected) {
                                    Modifier.liquidGlassSurface(
                                        cornerRadius = 50.dp,
                                        tint = AppleBlue,
                                        elevated = true,
                                        meniscusStrength = 1.15f
                                    )
                                } else {
                                    Modifier.background(Color.White.copy(alpha = 0.05f))
                                }
                            )
                            .clickable { onSelectGraphicsQuality(tier) }
                            .testTag("graphics_quality_${tier.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tier.shortLabel,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) Color.White else ChromeMuted,
                            maxLines = 1
                        )
                    }
                }
            }

            Text(
                text = qualitySummary,
                fontSize = 11.5.sp,
                color = ChromeMuted,
                lineHeight = 16.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Google Gemini Coexistence Selector (prevents dual-UI collision with com.google.android.apps.bard)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .liquidGlassWell(cornerRadius = 18.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.gemini_coexistence_title),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                Text(
                    text = if (geminiCoexistenceMode == GeminiCoexistenceMode.AUTO_HIDE) {
                        stringResource(R.string.gemini_coexistence_auto_hide_short)
                    } else {
                        stringResource(R.string.gemini_coexistence_replace_short)
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = PrismCyan
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GeminiCoexistenceMode.entries.forEach { mode ->
                    val selected = geminiCoexistenceMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(50))
                            .then(
                                if (selected) {
                                    Modifier.liquidGlassSurface(
                                        cornerRadius = 50.dp,
                                        tint = AppleBlue,
                                        elevated = true,
                                        meniscusStrength = 1.1f
                                    )
                                } else {
                                    Modifier.background(Color.White.copy(alpha = 0.05f))
                                }
                            )
                            .clickable { onSelectCoexistenceMode(mode) }
                            .testTag("gemini_coexistence_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (mode == GeminiCoexistenceMode.AUTO_HIDE) {
                                stringResource(R.string.gemini_coexistence_auto_hide_short)
                            } else {
                                stringResource(R.string.gemini_coexistence_replace_short)
                            },
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) Color.White else ChromeMuted,
                            maxLines = 1
                        )
                    }
                }
            }

            Text(
                text = geminiCoexistenceMode.description,
                fontSize = 11.5.sp,
                color = ChromeMuted,
                lineHeight = 16.sp
            )

            Text(
                text = stringResource(R.string.gemini_coexistence_standalone_note),
                fontSize = 11.sp,
                color = ChromeMuted.copy(alpha = 0.85f),
                lineHeight = 15.5.sp
            )

            LiquidGlassButton(
                onClick = onPinAskShortcut,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("button_pin_ask_shortcut")
            ) {
                Text(
                    text = stringResource(R.string.button_pin_ask_shortcut),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.gemini_intelligence_overlay_desc),
            fontSize = 13.sp,
            color = ChromeMuted,
            lineHeight = 19.sp
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiquidGlassButton(
                onClick = onOpenAssistSettings,
                accentColor = AppleBlue,
                height = 48.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("set_default_assistant_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Assistant,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Default Assistant",
                    fontSize = 12.sp,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            LiquidGlassButton(
                onClick = onPreviewSiriOverlay,
                accentColor = null,
                height = 48.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("preview_siri_overlay_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.button_preview_overlay),
                    fontSize = 12.sp,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Collapsible Optical Shader Tuning & Direct Gemini API Key Toggles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiquidGlassButton(
                onClick = { showOpticsPanel = !showOpticsPanel },
                accentColor = if (showOpticsPanel) PrismCyan else null,
                height = 48.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("toggle_optics_panel_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Optical Tuning",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1
                )
            }

            LiquidGlassButton(
                onClick = { showApiKeyPanel = !showApiKeyPanel },
                accentColor = if (isGeminiVerified) EmeraldLive else if (showApiKeyPanel) AppleBlue else null,
                height = 48.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("toggle_api_key_panel_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isApiKeyConfigured) "API Connected" else "Gemini API Key",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }

        AnimatedVisibility(visible = showOpticsPanel) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .liquidGlassWell(cornerRadius = 18.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Orb Alignment & Camera Cutout Coverage",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PrismCyan
                )
                OpticalTuningSliderRow(
                    label = "Orb Size (80–140 dp)",
                    value = geometry.orbSizeDp,
                    valueRange = 80f..140f,
                    valueText = "${geometry.orbSizeDp.toInt()} dp",
                    onValueChange = onOrbSizeChange,
                    testTag = "slider_orb_size"
                )
                OpticalTuningSliderRow(
                    label = "Orb Top Crown Height",
                    value = geometry.orbCrownHeightDp,
                    valueRange = 0f..24f,
                    valueText = "+${geometry.orbCrownHeightDp.toInt()} dp",
                    onValueChange = onOrbCrownHeightChange,
                    testTag = "slider_orb_crown"
                )
                OpticalTuningSliderRow(
                    label = "Top Black Pill Width (64–112 dp)",
                    value = geometry.pillWidthDp,
                    valueRange = 64f..112f,
                    valueText = "${geometry.pillWidthDp.toInt()} dp",
                    onValueChange = onPillWidthChange,
                    testTag = "slider_pill_width"
                )
                OpticalTuningSliderRow(
                    label = "Top Black Pill Height (24–48 dp)",
                    value = geometry.pillHeightDp,
                    valueRange = 24f..48f,
                    valueText = "${geometry.pillHeightDp.toInt()} dp",
                    onValueChange = onPillHeightChange,
                    testTag = "slider_pill_height"
                )
                OpticalTuningSliderRow(
                    label = "Vertical Y Offset (Cutout Align)",
                    value = geometry.orbTopOffsetDp,
                    valueRange = -24f..48f,
                    valueText = "${if (geometry.orbTopOffsetDp >= 0f) "+" else ""}${geometry.orbTopOffsetDp.toInt()} dp",
                    onValueChange = onOrbTopOffsetChange,
                    testTag = "slider_orb_y_offset"
                )
                OpticalTuningSliderRow(
                    label = "Horizontal X Offset",
                    value = geometry.offsetX,
                    valueRange = -24f..24f,
                    valueText = "${if (geometry.offsetX >= 0f) "+" else ""}${geometry.offsetX.toInt()} dp",
                    onValueChange = onOffsetXChange,
                    testTag = "slider_orb_x_offset"
                )

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Optical Shader & Glass Clarity",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PrismCyan
                )
                OpticalTuningSliderRow(
                    label = "Refraction Strength (IOR)",
                    value = geometry.refractionIndex,
                    valueRange = 1.15f..1.95f,
                    valueText = String.format(Locale.US, "%.2f", geometry.refractionIndex),
                    onValueChange = onRefractionIndexChange,
                    testTag = "slider_ior"
                )
                OpticalTuningSliderRow(
                    label = "Chromatic Dispersion",
                    value = geometry.dispersionIntensity,
                    valueRange = 0.0f..1.6f,
                    valueText = "${(geometry.dispersionIntensity * 100).toInt()}%",
                    onValueChange = onDispersionIntensityChange,
                    testTag = "slider_dispersion"
                )
                OpticalTuningSliderRow(
                    label = "Horizon Glow Height",
                    value = geometry.causticPosition,
                    valueRange = -0.25f..0.25f,
                    valueText = String.format(Locale.US, "%+.2f", geometry.causticPosition),
                    onValueChange = onCausticPositionChange,
                    testTag = "slider_caustic_position"
                )
                OpticalTuningSliderRow(
                    label = "Horizon Glow Strength",
                    value = geometry.causticStrength,
                    valueRange = 0.0f..2.0f,
                    valueText = "${(geometry.causticStrength * 100).toInt()}%",
                    onValueChange = onCausticStrengthChange,
                    testTag = "slider_caustic_strength"
                )
                OpticalTuningSliderRow(
                    label = "Blur Radius",
                    value = geometry.frostBlurIntensity,
                    valueRange = 0.0f..1.0f,
                    valueText = "${(geometry.frostBlurIntensity * 100).toInt()}%",
                    onValueChange = onFrostBlurIntensityChange,
                    testTag = "slider_frost_blur"
                )
                OpticalTuningSliderRow(
                    label = "Top Black Mask Opacity",
                    value = geometry.topMaskOpacity,
                    valueRange = 0.75f..1.00f,
                    valueText = "${(geometry.topMaskOpacity * 100).toInt()}%",
                    onValueChange = onTopMaskOpacityChange,
                    testTag = "slider_top_mask_opacity"
                )
                OpticalTuningSliderRow(
                    label = "Lower Scrim Darkness",
                    value = geometry.lowerScrimDarkness,
                    valueRange = 0.12f..0.78f,
                    valueText = "${(geometry.lowerScrimDarkness * 100).toInt()}%",
                    onValueChange = onLowerScrimDarknessChange,
                    testTag = "slider_lower_scrim"
                )
                LiquidGlassButton(
                    onClick = onResetOptics,
                    accentColor = null,
                    height = 48.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_optics_button")
                ) {
                    Text(
                        text = "Reset Orb & Optical Calibration",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ChromeSilver
                    )
                }
            }
        }

        AnimatedVisibility(visible = showApiKeyPanel) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .liquidGlassWell(cornerRadius = 18.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Gemini Model Selector (gemini-2.5-flash / gemini-2.5-pro / gemini-2.0-flash)
                Text(
                    text = "Gemini Model",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ChromeSilver
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val models = listOf(
                        "gemini-2.5-flash" to "2.5 Flash",
                        "gemini-2.5-pro" to "2.5 Pro",
                        "gemini-2.0-flash" to "2.0 Flash"
                    )
                    models.forEach { (modelId, label) ->
                        val isSelected = selectedGeminiModel == modelId
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(50))
                                .then(
                                    if (isSelected) {
                                        Modifier.liquidGlassSurface(
                                            cornerRadius = 50.dp,
                                            tint = AppleBlue,
                                            elevated = true,
                                            meniscusStrength = 1.1f
                                        )
                                    } else {
                                        Modifier.background(Color.White.copy(alpha = 0.06f))
                                    }
                                )
                                .clickable { onSelectGeminiModel(modelId) }
                                .testTag("model_chip_${modelId.replace('.', '_').replace('-', '_')}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) Color.White else ChromeMuted,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Built-in Demo Mode toggle (allows testing all 5 overlay states without an API key)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.04f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Built-in Demo Mode",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Text(
                            text = "Use local rich widget previews without consuming API quota",
                            fontSize = 11.sp,
                            color = ChromeMuted,
                            lineHeight = 14.sp
                        )
                    }
                    Switch(
                        checked = demoModeEnabled,
                        onCheckedChange = onToggleDemoMode,
                        modifier = Modifier.testTag("demo_mode_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = PrismCyan
                        )
                    )
                }

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = onApiKeyChanged,
                    singleLine = true,
                    label = { Text("Gemini API Key (Optional Direct Mode)", color = ChromeMuted, fontSize = 12.sp) },
                    visualTransformation = if (revealApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { revealApiKey = !revealApiKey }) {
                            Icon(
                                imageVector = if (revealApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (revealApiKey) "Hide API key" else "Show API key",
                                tint = ChromeSilver
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = PrismCyan,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gemini_api_key_input")
                )

                LiquidGlassButton(
                    onClick = onSaveAndVerify,
                    enabled = !isTestingGemini,
                    accentColor = AppleBlue,
                    height = 48.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_verify_api_key_button")
                ) {
                    if (isTestingGemini) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = if (isTestingGemini) "Verifying…" else "Save & Verify Key",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }

                if (!geminiStatusMessage.isNullOrBlank()) {
                    Text(
                        text = geminiStatusMessage,
                        fontSize = 11.5.sp,
                        color = if (isGeminiVerified) EmeraldLive else ChromeMuted,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun OpticalTuningSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = ChromeSilver
            )
            Text(
                text = valueText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = PrismCyan
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = PrismCyan,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
            )
        )
    }
}

@Composable
private fun CompactPermissionsCard(
    permissions: PermissionSnapshot,
    autoScreenContextEnabled: Boolean,
    detectedScreenApp: String,
    photoCrossRefEnabled: Boolean,
    photoEmbeddingStats: PhotoEmbeddingStats,
    onToggleAutoScreenContext: (Boolean) -> Unit,
    onTogglePhotoCrossRef: (Boolean) -> Unit,
    onIndexGallery: () -> Unit,
    onPickPhotosToIndex: () -> Unit,
    onClearPhotoIndex: () -> Unit,
    onRequestAll: () -> Unit
) {
    SleekGlassPanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (permissions.allGranted) Icons.Rounded.CheckCircle else Icons.Rounded.Security,
                    contentDescription = null,
                    tint = if (permissions.allGranted) EmeraldLive else ChromeSilver,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = "Voice & Context Access",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = if (permissions.allGranted) {
                            "Microphone, photos, location, and calendar ready"
                        } else {
                            "${permissions.grantedCount} of 4 permissions enabled"
                        },
                        fontSize = 12.sp,
                        color = ChromeMuted
                    )
                }
            }

            if (permissions.allGranted) {
                StatusPill(text = "Ready", color = EmeraldLive)
            } else {
                LiquidGlassButton(
                    onClick = onRequestAll,
                    accentColor = null,
                    height = 48.dp,
                    modifier = Modifier.testTag("grant_all_permissions_button")
                ) {
                    Text(
                        text = "Allow",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .liquidGlassSurface(
                    cornerRadius = 18.dp,
                    tint = if (autoScreenContextEnabled) AppleBlue else Color.Transparent,
                    elevated = false,
                    rimStrength = 0.75f
                )
                .clickable { onToggleAutoScreenContext(!autoScreenContextEnabled) }
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("row_auto_screen_context"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.auto_screen_context_label),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                Text(
                    text = if (autoScreenContextEnabled && detectedScreenApp.isNotBlank()) {
                        "Active UI tree: $detectedScreenApp"
                    } else {
                        stringResource(R.string.auto_screen_context_subtitle)
                    },
                    fontSize = 12.sp,
                    color = if (autoScreenContextEnabled && detectedScreenApp.isNotBlank()) {
                        EmeraldLive
                    } else {
                        ChromeMuted
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = autoScreenContextEnabled,
                onCheckedChange = onToggleAutoScreenContext,
                modifier = Modifier.testTag("switch_auto_screen_context"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = AppleBlue
                )
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .liquidGlassSurface(
                    cornerRadius = 18.dp,
                    tint = if (photoCrossRefEnabled) AppleBlue else Color.Transparent,
                    elevated = false,
                    rimStrength = 0.75f
                )
                .clickable { onTogglePhotoCrossRef(!photoCrossRefEnabled) }
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("row_photo_cross_ref"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.photo_embedding_crossref_label),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                val photoSub = when {
                    photoEmbeddingStats.isIndexing ->
                        photoEmbeddingStats.indexingStatusText.ifBlank { "Indexing personal photo vectors…" }
                    photoEmbeddingStats.indexedCount > 0 ->
                        "${photoEmbeddingStats.indexedCount} photos indexed (${photoEmbeddingStats.multimodalCount} Gemini vectors)"
                    else ->
                        stringResource(R.string.photo_embedding_crossref_subtitle)
                }
                Text(
                    text = photoSub,
                    fontSize = 12.sp,
                    color = when {
                        photoEmbeddingStats.isIndexing -> AppleBlue
                        photoCrossRefEnabled && photoEmbeddingStats.indexedCount > 0 -> EmeraldLive
                        else -> ChromeMuted
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = photoCrossRefEnabled,
                onCheckedChange = onTogglePhotoCrossRef,
                modifier = Modifier.testTag("switch_photo_cross_ref"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = AppleBlue
                )
            )
        }

        if (photoEmbeddingStats.isIndexing) {
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { photoEmbeddingStats.indexingProgress.coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .testTag("photo_indexing_progress"),
                color = AppleBlue,
                trackColor = ObsidianCardElevated
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiquidGlassButton(
                onClick = onIndexGallery,
                enabled = !photoEmbeddingStats.isIndexing,
                accentColor = null,
                height = 48.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("index_gallery_photos_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.button_index_gallery),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1
                )
            }

            LiquidGlassButton(
                onClick = onPickPhotosToIndex,
                enabled = !photoEmbeddingStats.isIndexing,
                accentColor = null,
                height = 48.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("pick_photos_index_button")
            ) {
                Text(
                    text = stringResource(R.string.button_pick_photos_index),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1
                )
            }

            if (photoEmbeddingStats.indexedCount > 0 && !photoEmbeddingStats.isIndexing) {
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(50))
                        .liquidGlassWell(cornerRadius = 50.dp)
                        .clickable(onClick = onClearPhotoIndex)
                        .padding(horizontal = 14.dp)
                        .testTag("clear_photo_index_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.button_clear_photo_index),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = ChromeMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun SleekGlassPanel(
    content: @Composable () -> Unit
) {
    LiquidGlassPanel(
        cornerRadius = 26.dp,
        contentPadding = 18.dp
    ) {
        content()
    }
}

@Composable
private fun StatusPill(
    text: String,
    color: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .liquidGlassSurface(
                cornerRadius = 50.dp,
                tint = Color.Transparent,
                elevated = true
            )
            .padding(horizontal = 11.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}
