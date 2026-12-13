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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import com.liquidglass.gemini.live.AudioSpectrumAnalyzer
import com.liquidglass.gemini.model.AiEngineMode
import com.liquidglass.gemini.model.GeminiWidgetAction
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
import com.liquidglass.gemini.system.RenderPerfProfile
import com.liquidglass.gemini.system.rememberEnvironmentTiltState
import com.liquidglass.gemini.ui.ConversationsHubSection
import com.liquidglass.gemini.ui.DemoStageOverlay
import com.liquidglass.gemini.ui.FullPageAssistantSheet
import com.liquidglass.gemini.ui.LiquidGlassAmbientCanvas
import com.liquidglass.gemini.ui.LiquidGlassButton
import com.liquidglass.gemini.ui.LiquidGlassOverlayUI
import com.liquidglass.gemini.ui.LiquidGlassPanel
import com.liquidglass.gemini.ui.LiquidMetalOrbIcon
import com.liquidglass.gemini.ui.ScreenContextCaptureCard
import com.liquidglass.gemini.ui.ThreadDetailOverlay
import com.liquidglass.gemini.ui.liquidGlassSurface
import com.liquidglass.gemini.ui.liquidGlassWell
import com.liquidglass.gemini.ui.renderTitaniumReferenceLockscreen
import com.liquidglass.gemini.viewmodel.PermissionSnapshot
import com.liquidglass.gemini.viewmodel.SetupViewModel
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
        launchScreenCaptureConsent()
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
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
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

                // 1. Minimal Top Bar
                CompactConsoleHeader(
                    isServiceEnabled = uiState.isAccessibilityEnabled,
                    isGeminiActive = uiState.isGeminiIntelligenceActive,
                    onlyOnGeminiActivation = uiState.onlyShowOnGeminiActivation,
                    isVoiceLive = headerLiveActive,
                    audioLevel = headerAudioLevel,
                    audioSpectrum = headerSpectrum,
                    ambientPrimary = sysAmbPrimary,
                    ambientAccent = sysAmbAccent,
                    maxRefreshHz = maxRefreshHz,
                    animateOrb = animateMainPreview,
                    onOrbClick = { viewModel.openDemoStage() }
                )

                // 2. Live Interactive Liquid Glass Preview Bezel
                LiveRefractionPreviewCard(
                    overlayState = uiState.demoOverlayState,
                    ambientPrimary = sysAmbPrimary,
                    ambientAccent = sysAmbAccent,
                    animateClock = animateMainPreview,
                    forceLiveOverlay = false,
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

                // 3. Primary 2-Pill Liquid Glass Action Bar
                PrimaryActionBar(
                    isAccessibilityEnabled = uiState.isAccessibilityEnabled,
                    onOpenAccessibility = {
                        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    },
                    onLaunchGemini = {
                        viewModel.activateGeminiIntelligenceOverlay()
                    }
                )

                // 4. Clean 2-Tab Switcher (Gemini | Threads)
                ConsoleTabSwitcher(
                    selectedTab = selectedTab.coerceIn(0, 1),
                    onSelectTab = { selectedTab = it }
                )

                // 5. Focused Active Tab Panel (zero customization clutter)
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
                                    apiKeyInput = uiState.apiKeyInput,
                                    isApiKeyConfigured = uiState.isApiKeyConfigured,
                                    isTestingGemini = uiState.isTestingGemini,
                                    isGeminiVerified = uiState.isGeminiVerified,
                                    geminiStatusMessage = uiState.geminiStatusMessage,
                                    onEngineModeSelected = viewModel::setEngineMode,
                                    onToggleOnlyOnGeminiActivation = viewModel::setOnlyShowOnGeminiActivation,
                                    onApiKeyChanged = viewModel::onApiKeyChanged,
                                    onSaveAndVerify = viewModel::saveAndVerifyApiKey,
                                    onOpenAssistSettings = {
                                        val assistIntent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        runCatching { context.startActivity(assistIntent) }
                                            .onFailure {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }
                                    },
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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LiquidMetalOrbIcon(
                size = 42.dp,
                audioLevel = audioLevel,
                spectrumBands = audioSpectrum,
                isActive = isServiceEnabled || isVoiceLive,
                showSpectrum = isVoiceLive,
                animateClock = animateOrb,
                ambientPrimary = ambientPrimary,
                ambientAccent = ambientAccent,
                contentDescriptionText = stringResource(R.string.cd_chrome_orb),
                testTagName = "hero_liquid_metal_orb",
                onClick = onOrbClick
            )
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                Text(
                    text = "Gemini Intelligence Overlay · ${maxRefreshHz}Hz",
                    fontSize = 12.sp,
                    color = ChromeMuted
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
    ambientPrimary: Color,
    ambientAccent: Color,
    animateClock: Boolean,
    forceLiveOverlay: Boolean,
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
    val showAnimatedPhoto = !forceLiveOverlay && overlayState.mode == OverlayMode.COMPACT_DROPLET

    val previewHeight by animateDpAsState(
        targetValue = when {
            overlayState.mode == OverlayMode.EXPANDED_CARD -> 418.dp
            showAnimatedPhoto -> 236.dp
            else -> 284.dp
        },
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 400f),
        label = "preview_card_height"
    )
    var stageOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    val smoothPhotoSpectrum = remember { FloatArray(AudioSpectrumAnalyzer.BAND_COUNT) }
    val latestPhotoSpectrum = rememberUpdatedState(overlayState.audioSpectrum)
    if (!animateClock || !showAnimatedPhoto) {
        for (i in 0 until AudioSpectrumAnalyzer.BAND_COUNT) {
            smoothPhotoSpectrum[i] = overlayState.audioSpectrum.getOrElse(i) { 0f }.coerceIn(0f, 1f)
        }
    }

    val photoBlendAlpha by animateFloatAsState(
        targetValue = if (showAnimatedPhoto) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 460f),
        label = "photo_wave_blend"
    )
    var isBackdropRippleActive by remember { mutableStateOf(false) }
    val isPhotoCardActivelyAnimating = overlayState.voiceState != VoiceSessionState.IDLE ||
        overlayState.audioLevel > 0.03f ||
        isBackdropRippleActive ||
        photoBlendAlpha in 0.01f..0.99f

    var waveTime by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animateClock && showAnimatedPhoto, isPhotoCardActivelyAnimating) {
        if (!animateClock || !showAnimatedPhoto || !RenderPerfProfile.shouldRunContinuousClock(isPhotoCardActivelyAnimating)) {
            return@LaunchedEffect
        }
        var startNanos = 0L
        var prevNanos = 0L
        var lastAdvanceNanos = 0L
        while (true) {
            val delayMs = RenderPerfProfile.frameDelayMillis(isPhotoCardActivelyAnimating)
            if (delayMs > 0L) delay(delayMs)
            withFrameNanos { frameNanos ->
                if (startNanos == 0L) {
                    startNanos = frameNanos
                    prevNanos = frameNanos
                }
                if (RenderPerfProfile.shouldAdvanceFrame(lastAdvanceNanos, frameNanos, isPhotoCardActivelyAnimating)) {
                    val dt = (frameNanos - prevNanos) / 1_000_000_000f
                    prevNanos = frameNanos
                    lastAdvanceNanos = frameNanos
                    waveTime = (frameNanos - startNanos) / 1_000_000_000f
                    AudioSpectrumAnalyzer.smoothSpectrumStep(
                        current = smoothPhotoSpectrum,
                        target = latestPhotoSpectrum.value,
                        dtSeconds = dt
                    )
                }
            }
        }
    }

    val rippleController = remember { TouchRippleController() }
    val envTiltState = rememberEnvironmentTiltState(enabled = animateClock)
    val backdropRippleController = remember { BackdropRippleShader.Controller() }
    val backdropRippleBrush = remember(backdropRippleController) {
        ShaderBrush(backdropRippleController.runtimeShader)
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

        val refPhotoBitmap by produceState<android.graphics.Bitmap?>(
            initialValue = LiquidGlassShader.peekSharedRefPhoto(),
            context
        ) {
            if (value == null) {
                value = withContext(Dispatchers.IO) {
                    LiquidGlassShader.getOrLoadSharedRefPhoto(context)
                }
            }
        }
        val photoWaveController = remember { LiquidGlassShader.PhotoWaveController() }
        val photoWaveBrush = remember(photoWaveController) {
            ShaderBrush(photoWaveController.runtimeShader)
        }

        var hasShownLiveOverlay by remember { mutableStateOf(false) }
        if (photoBlendAlpha < 0.99f) {
            hasShownLiveOverlay = true
        }

        val lockscreenBackdrop by produceState<android.graphics.Bitmap?>(
            initialValue = null,
            hasShownLiveOverlay,
            widthPx,
            heightPx
        ) {
            if (hasShownLiveOverlay) {
                val targetScale = if (RenderPerfProfile.isEmulator) 0.55f else 1f
                value = withContext(Dispatchers.Default) {
                    renderTitaniumReferenceLockscreen(
                        width = (widthPx * targetScale).toInt().coerceAtLeast(180),
                        height = (heightPx * targetScale).toInt().coerceAtLeast(240),
                        statusBarTopPx = 0f,
                        density = density.density * targetScale
                    )
                }
            }
        }

        val liveState = remember(overlayState, lockscreenBackdrop) {
            overlayState.copy(
                backdropBitmap = lockscreenBackdrop,
                geometry = overlayState.geometry.copy(
                    offsetY = overlayState.geometry.offsetY.coerceIn(0f, 18f)
                )
            )
        }

        // Underlying Interactive Lockscreen + Live AGSL 3-Stage Morphing Overlay (kept warm after first reveal)
        if (hasShownLiveOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = (1f - photoBlendAlpha).coerceIn(0f, 1f) }
            ) {
                lockscreenBackdrop?.let { bmp ->
                    if (isBackdropRippleActive) {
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
                        animateClock = animateClock && photoBlendAlpha < 0.99f,
                        rippleController = rippleController,
                        captureLocalTaps = false
                    )
                }
            }
        }

        // Exact Copy-Pasted Reference Photo Layer with 144Hz Animated AGSL Rainbow Waves + Touch Ripples
        val photoBitmap = refPhotoBitmap
        if (photoBitmap != null && photoBlendAlpha > 0.01f) {
            val photoHostView = LocalView.current
            val photoVelocityTracker = remember { VelocityTracker() }
            var photoDragDy by remember { mutableFloatStateOf(0f) }
            val photoGestureModifier = Modifier
                .fillMaxSize()
                .pointerInput(onTapToggle, onLongPressVoice) {
                    detectTapGestures(
                        onTap = { onTapToggle() },
                        onLongPress = { onLongPressVoice() }
                    )
                }
                .pointerInput(overlayState.mode, onSwipeDownCapture, onPullDownHalf, onPullDownExpand) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            photoDragDy = 0f
                            photoVelocityTracker.resetTracking()
                        },
                        onVerticalDrag = { change, dragAmount ->
                            photoVelocityTracker.addPosition(change.uptimeMillis, change.position)
                            photoDragDy = (photoDragDy + dragAmount).coerceAtLeast(0f)
                        },
                        onDragEnd = {
                            val velocityY = photoVelocityTracker.calculateVelocity().y
                            val containerHeightPx = photoHostView.rootView.height.toFloat().takeIf { it > 100f } ?: 2200f
                            when (
                                com.liquidglass.gemini.ui.FullPageAssistantFormatter.resolvePullDownPhysicsTarget(
                                    currentMode = overlayState.mode,
                                    accumulatedDyPx = photoDragDy,
                                    velocityYPxPerSec = velocityY,
                                    containerHeightPx = containerHeightPx
                                )
                            ) {
                                OverlayMode.HALF_SHEET -> {
                                    onSwipeDownCapture()
                                    onPullDownHalf()
                                }
                                OverlayMode.FULL_PAGE -> {
                                    onSwipeDownCapture()
                                    onPullDownExpand()
                                }
                                else -> Unit
                            }
                            photoDragDy = 0f
                        },
                        onDragCancel = {
                            photoDragDy = 0f
                            photoVelocityTracker.resetTracking()
                        }
                    )
                }

            if (RenderPerfProfile.isEmulator && !isPhotoCardActivelyAnimating) {
                Image(
                    bitmap = photoBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    alpha = photoBlendAlpha,
                    modifier = photoGestureModifier
                )
            } else {
                Canvas(modifier = photoGestureModifier) {
                    val imgW = photoBitmap.width.toFloat().coerceAtLeast(1f)
                    val imgH = photoBitmap.height.toFloat().coerceAtLeast(1f)
                    val coverScale = max(size.width / imgW, size.height / imgH)
                    val drawW = imgW * coverScale
                    val drawH = imgH * coverScale
                    val drawLeft = (size.width - drawW) * 0.5f
                    val drawTop = 0f

                    val rippleNow = rippleTickNanos.let { if (it != 0L) it else System.nanoTime() }
                    val (r0, r1) = rippleController.sampleSlots(nowNanos = rippleNow)

                    photoWaveController.updateUniforms(
                        canvasSize = size,
                        photo = photoBitmap,
                        drawLeft = drawLeft,
                        drawTop = drawTop,
                        drawWidth = drawW,
                        drawHeight = drawH,
                        time = waveTime,
                        audioLevel = overlayState.audioLevel,
                        opacity = photoBlendAlpha,
                        ambientPrimaryR = ambientPrimary.red,
                        ambientPrimaryG = ambientPrimary.green,
                        ambientPrimaryB = ambientPrimary.blue,
                        ambientAccentR = ambientAccent.red,
                        ambientAccentG = ambientAccent.green,
                        ambientAccentB = ambientAccent.blue,
                        refractionIndex = overlayState.geometry.refractionIndex,
                        dispersionIntensity = overlayState.geometry.dispersionIntensity,
                        frostBlurIntensity = overlayState.geometry.frostBlurIntensity,
                        gaussianScatter = overlayState.geometry.gaussianScatter,
                        specularIntensity = overlayState.geometry.specularIntensity,
                        envReflectionIntensity = overlayState.geometry.envReflectionIntensity,
                        envTilt = envTiltState.value,
                        parallaxDepth = overlayState.geometry.parallaxDepth,
                        refractionIntensity = overlayState.geometry.refractionIntensity,
                        audioRefractionMultiplier = overlayState.geometry.audioRefractionMultiplier,
                        ripple0 = r0,
                        ripple1 = r1,
                        spectrumBands = smoothPhotoSpectrum
                    )
                    drawRect(brush = photoWaveBrush)
                }
            }
        }

        // Bottom Minimal Liquid Glass Preview Pill Bar
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .liquidGlassWell(cornerRadius = 50.dp)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                MiniStageChip(
                    label = "Droplet",
                    selected = overlayState.mode == OverlayMode.COMPACT_DROPLET,
                    onClick = { onSelectMode(OverlayMode.COMPACT_DROPLET) },
                    testTag = "preview_chip_droplet"
                )
                MiniStageChip(
                    label = "Ask",
                    selected = overlayState.mode == OverlayMode.ASK_BAR,
                    onClick = { onSelectMode(OverlayMode.ASK_BAR) },
                    testTag = "preview_chip_ask"
                )
                MiniStageChip(
                    label = "Card",
                    selected = overlayState.mode == OverlayMode.EXPANDED_CARD,
                    onClick = { onSelectMode(OverlayMode.EXPANDED_CARD) },
                    testTag = "preview_chip_card"
                )
                MiniStageChip(
                    label = stringResource(R.string.half_sheet_stage_label),
                    selected = overlayState.mode == OverlayMode.HALF_SHEET,
                    onClick = onPullDownHalf,
                    testTag = "preview_chip_half"
                )
                MiniStageChip(
                    label = stringResource(R.string.full_page_stage_label),
                    selected = overlayState.mode == OverlayMode.FULL_PAGE,
                    onClick = onPullDownExpand,
                    testTag = "preview_chip_full"
                )
            }

            Box(
                modifier = Modifier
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
        }
    }
}

@Composable
private fun MiniStageChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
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
            .padding(horizontal = 13.dp, vertical = 7.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.72f)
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
            accentColor = null,
            height = 52.dp,
            modifier = Modifier
                .weight(1.15f)
                .testTag("open_accessibility_settings_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.AccessibilityNew,
                contentDescription = null,
                tint = Color.White,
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
            accentColor = null,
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
    apiKeyInput: String,
    isApiKeyConfigured: Boolean,
    isTestingGemini: Boolean,
    isGeminiVerified: Boolean,
    geminiStatusMessage: String?,
    onEngineModeSelected: (AiEngineMode) -> Unit,
    onToggleOnlyOnGeminiActivation: (Boolean) -> Unit,
    onApiKeyChanged: (String) -> Unit,
    onSaveAndVerify: () -> Unit,
    onOpenAssistSettings: () -> Unit,
    onPreviewSiriOverlay: () -> Unit
) {
    var keyVisible by rememberSaveable { mutableStateOf(false) }
    val isIntelMode = engineMode == AiEngineMode.GEMINI_INTELLIGENCE

    val badgeText = when {
        isIntelMode -> "System AI"
        isTestingGemini -> "Testing…"
        isGeminiVerified -> "Verified"
        isApiKeyConfigured -> "Saved"
        else -> "No Key"
    }
    val badgeColor = when {
        isIntelMode -> Color.White
        isGeminiVerified -> EmeraldLive
        isApiKeyConfigured -> AppleBlue
        else -> ChromeMuted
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
                    imageVector = if (isIntelMode) Icons.Rounded.AutoAwesome else Icons.Rounded.Key,
                    contentDescription = null,
                    tint = ChromeSilver,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Engine",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
            StatusPill(text = badgeText, color = badgeColor)
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .liquidGlassWell(cornerRadius = 50.dp)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            EngineOptionChip(
                label = "Gemini Intelligence",
                selected = isIntelMode,
                onClick = { onEngineModeSelected(AiEngineMode.GEMINI_INTELLIGENCE) },
                modifier = Modifier
                    .weight(1.1f)
                    .testTag("engine_option_gemini_intelligence")
            )
            EngineOptionChip(
                label = "Gemini API",
                selected = engineMode == AiEngineMode.GEMINI_API,
                onClick = { onEngineModeSelected(AiEngineMode.GEMINI_API) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("engine_option_gemini_api")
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
                    fontSize = 11.sp,
                    color = ChromeMuted,
                    lineHeight = 15.sp
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Switch(
                checked = onlyShowOnGeminiActivation,
                onCheckedChange = onToggleOnlyOnGeminiActivation,
                modifier = Modifier.testTag("toggle_only_on_gemini_activation"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color.White.copy(alpha = 0.28f),
                    uncheckedThumbColor = ChromeMuted,
                    uncheckedTrackColor = Color.White.copy(alpha = 0.08f)
                )
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        AnimatedContent(
            targetState = isIntelMode,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "engine_mode_body"
        ) { intelActive ->
            if (intelActive) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.gemini_intelligence_overlay_desc),
                        fontSize = 13.sp,
                        color = ChromeMuted,
                        lineHeight = 19.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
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
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.button_preview_overlay),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        LiquidGlassButton(
                            onClick = onOpenAssistSettings,
                            accentColor = null,
                            height = 48.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_assist_settings_button")
                        ) {
                            Text(
                                text = stringResource(R.string.button_assist_settings),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            } else {
                Column {
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = onApiKeyChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_api_key_input"),
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = "Paste Gemini API key (AIzaSy…)",
                                fontSize = 13.sp,
                                color = ChromeMuted
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = Color.White
                        ),
                        visualTransformation = if (keyVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { keyVisible = !keyVisible },
                                modifier = Modifier.testTag("toggle_api_key_visibility_button")
                            ) {
                                Icon(
                                    imageVector = if (keyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = stringResource(R.string.cd_toggle_api_visibility),
                                    tint = ChromeMuted
                                )
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AppleBlue,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                            focusedContainerColor = Color(0xFF0A0C12).copy(alpha = 0.80f),
                            unfocusedContainerColor = Color(0xFF0A0C12).copy(alpha = 0.65f)
                        )
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val statusColor = when {
                            isGeminiVerified -> EmeraldLive
                            geminiStatusMessage != null && !isTestingGemini && isApiKeyConfigured -> CrimsonAlert
                            else -> ChromeMuted
                        }
                        Text(
                            text = geminiStatusMessage ?: "Gemini 2.5 Flash + live voice",
                            fontSize = 12.sp,
                            color = statusColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        LiquidGlassButton(
                            onClick = onSaveAndVerify,
                            enabled = !isTestingGemini,
                            accentColor = null,
                            height = 48.dp,
                            modifier = Modifier.testTag("save_api_key_button")
                        ) {
                            if (isTestingGemini) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                            } else {
                                Text(
                                    text = "Save",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(40.dp)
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
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else ChromeMuted,
            maxLines = 1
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
