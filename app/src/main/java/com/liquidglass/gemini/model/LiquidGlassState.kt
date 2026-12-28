package com.liquidglass.gemini.model

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import com.liquidglass.gemini.live.AudioSpectrumAnalyzer
import com.liquidglass.gemini.system.AmbientTintPalette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class OverlayMode {
    /** Reference 1: Compact water-droplet orb hugging the camera island with rainbow caustic streak. */
    COMPACT_DROPLET,
    /** Reference 2 & 3: Wide smoked-top, crystal-refractive-bottom "Search or Ask" glass pill with mic. */
    ASK_BAR,
    /** Full expanded Gemini response card with streaming text + nested frosted sub-card pill. */
    EXPANDED_CARD,
    /** Half-screen smoked Liquid Glass assistant sheet with warm ambient rim & translucent Ask dock. */
    HALF_SHEET,
    /** Pull-down full-page OLED Liquid Glass conversation sheet with bottom blurred dock & Ask bar. */
    FULL_PAGE
}

enum class VoiceSessionState {
    IDLE,
    CONNECTING,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

enum class DemoBackdropTheme {
    HOME_WEATHER,
    TITANIUM_LOCKSCREEN,
    PRISM_HOMESCREEN,
    MESSAGES_THREAD,
    MAPS_MANHATTAN
}

enum class AiEngineMode {
    /** Direct Gemini 2.5 Flash & Live WebSocket API with in-overlay streaming answers. */
    GEMINI_API,
    /** Native Google Gemini Intelligence backend paired with the Siri AGSL animation overlay. */
    GEMINI_INTELLIGENCE
}

enum class GeminiCoexistenceMode(
    val label: String,
    val description: String
) {
    AUTO_HIDE(
        label = "Auto-Hide (Recommended)",
        description = "Smoothly hides LiquidGlassGemini whenever Google Gemini or the native Gemini sheet is open so two AI bars never clash."
    ),
    REPLACE_ASSISTANT_SHEET(
        label = "Replace Assistant Sheet",
        description = "Skins Google's Assistant sheet while auto-hiding when you open the standalone Google Gemini app."
    )
}

enum class VoiceAccent(
    val displayName: String,
    val bcp47Tag: String
) {
    AMERICAN("American", "en-US"),
    BRITISH("British", "en-GB"),
    AUSTRALIAN("Australian", "en-AU"),
    INDIAN("Indian", "en-IN"),
    IRISH("Irish", "en-IE"),
    CANADIAN("Canadian", "en-CA")
}

@Immutable
data class VoicePreset(
    val index: Int,
    val label: String,
    val geminiVoiceName: String,
    val swatchArgb: Long,
    val basePitch: Float
)

object VoicePresets {
    val all: List<VoicePreset> = listOf(
        VoicePreset(1, "Breeze", "Aoede", 0xFF78D62AL, 1.06f),
        VoicePreset(2, "Solstice", "Puck", 0xFFF5A623L, 1.02f),
        VoicePreset(3, "Ember", "Kore", 0xFFFF6B2BL, 1.08f),
        VoicePreset(4, "Crimson", "Fenrir", 0xFFEA2846L, 0.92f),
        VoicePreset(5, "Iris", "Leda", 0xFFB829BAL, 1.12f),
        VoicePreset(6, "Indigo", "Zephyr", 0xFF5B50F0L, 1.00f),
        VoicePreset(7, "Cobalt", "Charon", 0xFF0A95EBL, 0.88f)
    )

    fun byIndex(index: Int): VoicePreset =
        all.firstOrNull { it.index == index } ?: all[5]
}

enum class VoiceEqPreset(
    val displayName: String,
    val defaultGainsDb: List<Float>
) {
    FLAT("Flat", listOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f)),
    BASS_BOOST("Bass Boost", listOf(6.0f, 4.0f, -0.5f, 0.5f, 1.5f)),
    VOCAL_CLARITY("Vocal Clarity", listOf(-2.5f, 1.5f, 4.5f, 5.5f, 2.0f)),
    CINEMATIC("Cinematic", listOf(5.0f, 2.5f, -1.5f, 3.0f, 5.5f)),
    WARM_STUDIO("Warm Studio", listOf(3.0f, 2.5f, 1.5f, -1.5f, -3.5f)),
    CUSTOM("Custom", listOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

    companion object {
        val BAND_FREQUENCIES_HZ: List<Int> = listOf(120, 380, 1000, 2800, 6500)
        val BAND_SHORT_LABELS: List<String> = listOf("120", "380", "1k", "2.8k", "6.5k")
        val selectablePresets: List<VoiceEqPreset> = listOf(
            FLAT, BASS_BOOST, VOCAL_CLARITY, CINEMATIC, WARM_STUDIO, CUSTOM
        )
    }
}

enum class HapticPatternStyle(
    val displayName: String,
    val cooldownMs: Long
) {
    ORB_HARMONIC("Orb Harmonic", 68L),
    LIQUID_PULSE("Liquid Pulse", 112L),
    CRYSTAL_CADENCE("Crystal Cadence", 54L),
    OFF("Off", 0L);

    companion object {
        val selectableStyles: List<HapticPatternStyle> = listOf(
            ORB_HARMONIC, LIQUID_PULSE, CRYSTAL_CADENCE, OFF
        )
    }
}

@Immutable
data class VoiceCustomizationConfig(
    val accent: VoiceAccent = VoiceAccent.AMERICAN,
    val voiceIndex: Int = 6,
    val pace: Float = 1.0f,              // 0.65x .. 1.45x
    val expressivity: Float = 0.50f,     // 0.00 .. 1.00
    val playbackSpeed: Float = 1.0f,     // 0.50x .. 2.00x real-time DSP rate
    val pitchSemitones: Float = 0.0f,    // -6.0 .. +6.0 st
    val resonanceFreqHz: Float = 1100f,  // 280 .. 3600 Hz
    val spatialSurround3d: Boolean = false,
    val eqPreset: VoiceEqPreset = VoiceEqPreset.FLAT,
    val eqBandGainsDb: List<Float> = VoiceEqPreset.FLAT.defaultGainsDb,
    val hapticSyncEnabled: Boolean = false,
    val hapticPattern: HapticPatternStyle = HapticPatternStyle.OFF,
    val hapticIntensity: Float = 0.0f
)

@Immutable
data class OverlayGeometryConfig(
    val offsetX: Float = 0f,              // dp horizontal offset from top-center (-24..24)
    val offsetY: Float = 0f,              // dp vertical offset from physical screen top (-24..48)
    val scale: Float = 1.0f,              // droplet scale factor (0.75..1.35)
    val showQuickOrb: Boolean = false,
    val refractionIndex: Float = 1.46f,   // optical IOR (1.00..2.20)
    val dispersionIntensity: Float = 1.0f,// chromatic aberration intensity (0.00..3.00)
    val frostBlurIntensity: Float = 0.36f,// frosted glass blur intensity (0.00..1.00)
    val gaussianScatter: Float = 4.5f,    // gaussian scattering kernel radius in px (0.0..18.0)
    val specularIntensity: Float = 1.05f, // metallic & glass specular highlights (0.00..2.00)
    val envReflectionIntensity: Float = 0.90f, // 3D cubemap environment lighting & reflections (0.00..2.00)
    val parallaxDepth: Float = 1.00f,     // gyroscope-driven refraction depth parallax (0.00..2.00)
    val refractionIntensity: Float = 1.00f, // master AGSL optical refraction intensity multiplier (0.00..2.50)
    val audioRefractionMultiplier: Float = 1.00f, // voice-activity AGSL refraction & wave multiplier (0.00..2.50)
    val waveFrequency: Float = 0.042f,    // spatial frequency of liquid surface waves (0.00..0.25)
    val waveSpeed: Float = 1.65f,         // temporal wave propagation speed (0.00..8.00)
    val waveAmplitude: Float = 0.032f,    // normal ripple amplitude (0.00..0.25)
    val orbSizeDp: Float = 112f,          // camera-covering Orb width in dp (80..140, default 112dp)
    val orbCrownHeightDp: Float = 6f,     // top pill crown extension in dp (0..24 -> 112x118dp default)
    val pillWidthDp: Float = 88f,         // top jet-black camera pill width in dp (64..112, default 88dp)
    val pillHeightDp: Float = 36f,        // top jet-black camera pill height in dp (24..48, default 36dp)
    val orbTopOffsetDp: Float = 0f,       // vertical Y offset from physical top edge (-24..48, default 0dp)
    val causticPosition: Float = 0.0f,    // arched horizon caustic vertical shift (-0.25..0.25)
    val causticStrength: Float = 1.0f,    // arched horizon caustic brightness multiplier (0.00..2.00)
    val topMaskOpacity: Float = 0.98f,    // jet-black inner pill mask opacity (0.75..1.00)
    val lowerScrimDarkness: Float = 0.36f,// lower translucent glass scrim darkness (0.12..0.78)
    val offsetBelowCutoutDp: Float = 0f   // legacy alias synced with orbTopOffsetDp
)

enum class GeminiWidgetType {
    SPORTS,
    WEATHER,
    FLIGHT,
    CALENDAR,
    TIMER,
    MEDIA,
    STOCK,
    NAVIGATION,
    PHOTO_RECALL,
    SMART_HOME,
    TRANSLATION,
    ACTION_RESULT,
    GENERIC_DUAL;

    companion object {
        fun fromWireName(raw: String?): GeminiWidgetType? {
            val norm = raw?.trim()?.uppercase()?.replace('-', '_')?.replace(' ', '_') ?: return null
            if (norm.isEmpty()) return null
            return when (norm) {
                "SPORTS", "SCORE", "SCOREBOARD" -> SPORTS
                "WEATHER", "FORECAST" -> WEATHER
                "FLIGHT", "BOARDING_PASS", "TRAVEL" -> FLIGHT
                "CALENDAR", "EVENT", "SCHEDULE", "MEETING" -> CALENDAR
                "TIMER", "ALARM", "STOPWATCH", "COUNTDOWN" -> TIMER
                "MEDIA", "MUSIC", "NOW_PLAYING", "PODCAST", "AUDIO" -> MEDIA
                "STOCK", "FINANCE", "CRYPTO", "MARKET" -> STOCK
                "NAVIGATION", "MAPS", "DIRECTIONS", "PLACE", "ROUTE" -> NAVIGATION
                "PHOTO", "PHOTO_RECALL", "PHOTOS", "MEMORY" -> PHOTO_RECALL
                "SMART_HOME", "HOME", "DEVICE", "THERMOSTAT", "LIGHT" -> SMART_HOME
                "TRANSLATION", "TRANSLATE", "DICTIONARY" -> TRANSLATION
                "ACTION", "ACTION_RESULT", "CALCULATOR", "CONVERSION", "SYSTEM" -> ACTION_RESULT
                "GENERIC", "GENERIC_DUAL", "DUAL" -> GENERIC_DUAL
                else -> entries.firstOrNull { it.name == norm }
            }
        }

        fun inferFromLegacyFields(
            leftCode: String,
            centerLabel: String,
            centerSubLabel: String
        ): GeminiWidgetType {
            val codeUpper = leftCode.uppercase()
            val labelUpper = centerLabel.uppercase()
            val subLower = centerSubLabel.lowercase()
            return when {
                codeUpper == "IMG" || subLower.contains("photo") -> PHOTO_RECALL
                codeUpper == "TMR" || labelUpper == "ACTIVE" || labelUpper == "PAUSED" -> TIMER
                subLower.contains("gate") || subLower.contains("ua ") ||
                    labelUpper.contains("ON TIME") || labelUpper.contains("BOARD") -> FLIGHT
                codeUpper == "WTH" || subLower.contains("°") || labelUpper.contains("FORECAST") -> WEATHER
                codeUpper == "CAL" -> CALENDAR
                codeUpper == "MAP" || codeUpper == "NAV" -> NAVIGATION
                codeUpper == "MUS" || codeUpper == "PLY" -> MEDIA
                else -> SPORTS
            }
        }
    }
}

sealed interface GeminiWidgetAction {
    data object ToggleTimerPlayPause : GeminiWidgetAction
    data object ResetTimer : GeminiWidgetAction
    data object AddTimerMinute : GeminiWidgetAction
    data object MediaPlayPause : GeminiWidgetAction
    data object MediaNext : GeminiWidgetAction
    data object ToggleSmartDevice : GeminiWidgetAction
    data class OpenActionUri(val uri: String, val label: String) : GeminiWidgetAction
}

@Immutable
data class RichWidgetData(
    val leftCode: String = "",
    val leftScore: String = "",
    val centerLabel: String = "",
    val centerSubLabel: String = "",
    val rightCode: String = "",
    val rightScore: String = "",
    val type: GeminiWidgetType = GeminiWidgetType.inferFromLegacyFields(leftCode, centerLabel, centerSubLabel),
    val title: String = "",
    val subtitle: String = "",
    val badge: String = "",
    val primaryValue: String = "",
    val secondaryValue: String = "",
    val isPositive: Boolean? = null,
    val progress: Float? = null,
    val durationSeconds: Int = 0,
    val isActive: Boolean = false,
    val sparkline: List<Float> = emptyList(),
    val actionLabel: String = "",
    val actionUri: String = ""
)

@Immutable
data class MessageCitationData(
    val senderName: String,
    val dateLabel: String,
    val messageSnippet: String,
    val sourceApp: String = "Messages",
    val avatarInitials: String = senderName.take(1).uppercase()
)

@Immutable
data class SourceChipData(
    val label: String,
    val url: String
)

@Immutable
data class ReaderArticleData(
    val title: String,
    val leadParagraph: String,
    val bulletFacts: List<String> = emptyList(),
    val sourceChips: List<SourceChipData> = emptyList(),
    val followUpBubble: String = ""
)

@Immutable
data class OverlayUiState(
    val mode: OverlayMode = OverlayMode.COMPACT_DROPLET,
    val engineMode: AiEngineMode = AiEngineMode.GEMINI_INTELLIGENCE,
    val voiceState: VoiceSessionState = VoiceSessionState.IDLE,
    val searchQuery: String = "",
    val isInputFocused: Boolean = false,
    val lastUserPrompt: String = "",
    val transcriptText: String = "",
    val followUpPrompt: String = "",
    val statusBadge: String = "",
    val audioLevel: Float = 0f,
    val audioSpectrum: List<Float> = AudioSpectrumAnalyzer.EMPTY_SPECTRUM,
    val ambientPrimaryArgb: Int = AmbientTintPalette.DEFAULT_PRIMARY_ARGB,
    val ambientAccentArgb: Int = AmbientTintPalette.DEFAULT_ACCENT_ARGB,
    val richWidget: RichWidgetData? = null,
    val messageCitation: MessageCitationData? = null,
    val readerArticle: ReaderArticleData? = null,
    val geometry: OverlayGeometryConfig = OverlayGeometryConfig(),
    val voiceConfig: VoiceCustomizationConfig = VoiceCustomizationConfig(),
    val lastCaptureTimestamp: Long = 0L,
    val backdropBitmap: Bitmap? = null,
    val autoScreenContextEnabled: Boolean = true,
    val screenContextApp: String = "",
    val screenContextSummary: String = "",
    val photoCrossRefEnabled: Boolean = true,
    val indexedPhotoCount: Int = 0,
    val lastCrossRefSummary: String = "",
    val activeThreadId: String? = null,
    val isServiceActive: Boolean = false,
    val isHostAppForeground: Boolean = false,
    val isMicMuted: Boolean = false,
    val liveInputTranscript: String = "",
    val isVoicePlaceholderMode: Boolean = false,
    val onlyShowOnGeminiActivation: Boolean = false,
    val isGeminiIntelligenceActive: Boolean = false,
    val isGeminiLiveSession: Boolean = false,
    val isOverlaySummoned: Boolean = false,
    val geminiCoexistenceMode: GeminiCoexistenceMode = GeminiCoexistenceMode.AUTO_HIDE,
    val isSuppressedByForegroundGemini: Boolean = false,
    val safeGlassMode: Boolean = false,
    val overlayMasterEnabled: Boolean = true,
    val cutoutBottomDp: Float = 36f
)

object DemoWidgets {
    val sportsScore = RichWidgetData(
        leftCode = "LAC",
        leftScore = "34",
        centerLabel = "Final",
        centerSubLabel = "Dec 21,\n2025",
        rightCode = "DAL",
        rightScore = "17",
        type = GeminiWidgetType.SPORTS
    )

    val flightStatus = RichWidgetData(
        leftCode = "SFO",
        leftScore = "08:45",
        centerLabel = "On Time",
        centerSubLabel = "UA 875 · Gate G14",
        rightCode = "HND",
        rightScore = "13:10",
        type = GeminiWidgetType.FLIGHT,
        progress = 0.62f
    )

    val weatherWidget = RichWidgetData(
        leftCode = "SAN",
        leftScore = "71°",
        centerLabel = "Partly Sunny",
        centerSubLabel = "H 74° · L 61° · Wind 8 mph",
        rightCode = "UV",
        rightScore = "4",
        type = GeminiWidgetType.WEATHER,
        title = "San Francisco",
        subtitle = "Clear coastal breeze · Humidity 62%",
        badge = "Partly Sunny",
        primaryValue = "71°F",
        secondaryValue = "H 74° · L 61°"
    )

    val calendarWidget = RichWidgetData(
        leftCode = "CAL",
        leftScore = "14:30",
        centerLabel = "In 25m",
        centerSubLabel = "Design Sync · Studio B",
        rightCode = "DUR",
        rightScore = "45m",
        type = GeminiWidgetType.CALENDAR,
        title = "Liquid Glass Design Sync",
        subtitle = "2:30 PM – 3:15 PM · Studio B",
        badge = "In 25m",
        primaryValue = "2:30 PM",
        actionLabel = "Calendar",
        actionUri = "content://com.android.calendar/time"
    )

    val timerWidget = RichWidgetData(
        leftCode = "TMR",
        leftScore = "04:22",
        centerLabel = "Active",
        centerSubLabel = "Pour-Over Bloom",
        rightCode = "SET",
        rightScore = "05:00",
        type = GeminiWidgetType.TIMER,
        title = "Pour-Over Bloom",
        badge = "Running",
        primaryValue = "04:22",
        secondaryValue = "05:00 total",
        durationSeconds = 262,
        isActive = true,
        progress = 0.87f
    )

    val stockWidget = RichWidgetData(
        leftCode = "GOOG",
        leftScore = "198.40",
        centerLabel = "+2.84%",
        centerSubLabel = "Alphabet Inc. · NASDAQ",
        rightCode = "DAY",
        rightScore = "+5.48",
        type = GeminiWidgetType.STOCK,
        title = "Alphabet Inc.",
        subtitle = "NASDAQ · Live Quote",
        badge = "+2.84%",
        primaryValue = "$198.40",
        secondaryValue = "+$5.48 today",
        isPositive = true,
        sparkline = listOf(191.2f, 192.8f, 192.1f, 194.5f, 195.0f, 194.2f, 196.7f, 197.9f, 198.4f)
    )

    val mediaWidget = RichWidgetData(
        leftCode = "PLY",
        leftScore = "02:14",
        centerLabel = "Playing",
        centerSubLabel = "Midnight City · M83",
        rightCode = "END",
        rightScore = "04:03",
        type = GeminiWidgetType.MEDIA,
        title = "Midnight City",
        subtitle = "M83 · Hurry Up, We're Dreaming",
        badge = "Playing",
        isActive = true,
        progress = 0.55f
    )

    val navigationWidget = RichWidgetData(
        leftCode = "NAV",
        leftScore = "14m",
        centerLabel = "4.2 mi",
        centerSubLabel = "Little Island · Hudson River",
        rightCode = "ETA",
        rightScore = "10:12",
        type = GeminiWidgetType.NAVIGATION,
        title = "Little Island, Pier 55",
        subtitle = "14 min via West St · Light traffic",
        badge = "Fastest",
        primaryValue = "14 min",
        secondaryValue = "4.2 mi",
        actionLabel = "Go",
        actionUri = "geo:0,0?q=Little+Island+NYC"
    )

    val smartHomeWidget = RichWidgetData(
        leftCode = "HOME",
        leftScore = "70°",
        centerLabel = "Eco Heat",
        centerSubLabel = "Living Room Thermostat",
        rightCode = "FAN",
        rightScore = "Auto",
        type = GeminiWidgetType.SMART_HOME,
        title = "Living Room",
        subtitle = "Eco Heat · Target 70°F",
        badge = "ON",
        primaryValue = "70°F",
        isActive = true
    )

    val photoRecall = RichWidgetData(
        leftCode = "IMG",
        leftScore = "14",
        centerLabel = "Kyoto",
        centerSubLabel = "Nov 18 · Fushimi Inari",
        rightCode = "GPS",
        rightScore = "34.9°N",
        type = GeminiWidgetType.PHOTO_RECALL,
        title = "Fushimi Inari Taisha",
        subtitle = "14 photos · Nov 18 · Kyoto, Japan",
        badge = "96% Match"
    )

    val translationWidget = RichWidgetData(
        leftCode = "EN",
        leftScore = "Hello",
        centerLabel = "Translate",
        centerSubLabel = "Kon-ni-chi-wa",
        rightCode = "JA",
        rightScore = "こんにちは",
        type = GeminiWidgetType.TRANSLATION,
        title = "こんにちは",
        subtitle = "Kon-ni-chi-wa · Japanese",
        badge = "EN → JA"
    )

    val all: List<Pair<String, RichWidgetData?>> = listOf(
        "The Golden Gate Bridge is painted in a color officially known as **International Orange**." to null,
        "Based on your photos, you attended the Los Angeles Chargers at Dallas Cowboys game on December 21, 2025. The Chargers won the game with a final score of 34 to 17." to sportsScore,
        "Based on this conversation, it looks like his previous name was Rico and there's a suggestion to choose a name that rhymes so he doesn't get confused.\n\nHere are a few rhyming options you could consider:\n• Nico\n• Chico\n• Pico\n\nWould you like to suggest one of these to the group?" to null,
        "I've put together a plan to visit your pinned parks in New York, starting in Midtown and heading south through Manhattan and Brooklyn:\n1. Bryant Park: Start your day in Midtown Manhattan at this iconic park between 40th and 42nd Streets. It's open from 7:00 AM to 10:00 PM.\n2. Little Island: Head southwest to the Meatpacking District to see this unique floating park on the Hudson River, open until 11:00 PM." to null,
        "Right now in San Francisco it's 71°F and partly sunny with a light coastal breeze. High of 74° and low of 61° tonight." to weatherWidget,
        "Your United flight UA 875 to Tokyo Haneda is on schedule at Gate G14. Boarding starts in 32 minutes." to flightStatus,
        "Your next event is Liquid Glass Design Sync at 2:30 PM in Studio B, starting in 25 minutes." to calendarWidget,
        "Pour-Over Bloom timer is running with 4 minutes and 22 seconds remaining." to timerWidget,
        "Alphabet (GOOG) is trading at $198.40, up 2.84% (+$5.48) on the day." to stockWidget,
        "Now playing Midnight City by M83. Tap play/pause or skip right from the glass card." to mediaWidget,
        "Little Island at Pier 55 is 14 minutes away (4.2 miles) with light traffic along West Street." to navigationWidget,
        "Living Room thermostat is set to Eco Heat at 70°F with fan on Auto." to smartHomeWidget,
        "Based on your photos from November 18, you visited Fushimi Inari Taisha in Kyoto and captured 14 shots near 34.96°N." to photoRecall,
        "\"Hello\" in Japanese is こんにちは (Kon-ni-chi-wa)." to translationWidget
    )

    val mariaDessertCitation = MessageCitationData(
        senderName = "Maria",
        dateLabel = "5/12/26",
        messageSnippet = "Have you had those coconut cookies everyone's making rn? Th...",
        sourceApp = "Messages",
        avatarInitials = "M"
    )

    const val MARIA_DESSERT_PROMPT: String = "What was that dessert Maria mentioned recently"
    const val MARIA_DESSERT_RESPONSE: String =
        "Maria recently sent you a message about **coconut cookies**. She mentioned they look really good, seem super easy to make with just a few ingredients, and asked if you could make them together."
    const val MARIA_DESSERT_FOLLOW_UP: String =
        "Would you like me to search for a coconut cookie recipe, or perhaps send a reply to Maria?"

    val agaCalatheaCitation = MessageCitationData(
        senderName = "Aga",
        dateLabel = "9:14 AM",
        messageSnippet = "Have you heard of Calathea? It's a patterned tropical houseplant...",
        sourceApp = "Messages",
        avatarInitials = "A"
    )

    const val AGA_CALATHEA_RESPONSE: String =
        "Aga sent you a message about **Calathea**. She described it as a patterned tropical houseplant."

    val chapultepecReader = ReaderArticleData(
        title = "Bosque de Chapultepec",
        leadParagraph = "Bosque de Chapultepec is one of the **largest city parks in the Western Hemisphere**, spanning nearly 1,700 acres in the heart of Mexico City. Once a sacred retreat for Aztec rulers, it now anchors the city's cultural and ecological core.",
        bulletFacts = listOf(
            "**Chapultepec Castle**: Perched atop Chapultepec Hill, the only royal castle in North America to house sovereigns, now home to the National Museum of History.",
            "**National Museum of Anthropology**: Houses the iconic Aztec Sun Stone and world-renowned Mesoamerican artifacts.",
            "**Ecological Lungs**: Over 100,000 trees, botanical gardens, lakes, and the centuries-old Montezuma cypress grove."
        ),
        sourceChips = listOf(
            SourceChipData(label = "wikipedia.org +6", url = "https://en.wikipedia.org/wiki/Chapultepec"),
            SourceChipData(label = "chapultepec.org.mx", url = "https://www.chapultepec.org.mx/")
        ),
        followUpBubble = "What archeological discoveries were made here?"
    )
}

/**
 * Pure dynamic response router mapping query/answer structure to the optimal Liquid Glass state:
 * - Short facts or rich data widgets -> [OverlayMode.EXPANDED_CARD]
 * - Contextual bulleted/numbered lists & itineraries -> [OverlayMode.HALF_SHEET]
 * - Long-form research articles & multi-turn reading -> [OverlayMode.FULL_PAGE]
 */
object OverlayResponseRouter {
    fun resolveTargetOverlayMode(
        currentMode: OverlayMode,
        prompt: String,
        responseText: String,
        hasRichWidget: Boolean,
        hasReaderArticle: Boolean = false
    ): OverlayMode {
        if (currentMode == OverlayMode.FULL_PAGE || hasReaderArticle) {
            return OverlayMode.FULL_PAGE
        }
        val lowerPrompt = prompt.lowercase()
        val trimmed = responseText.trim()
        if (hasRichWidget) {
            return OverlayMode.EXPANDED_CARD
        }
        val asksDeepResearch = lowerPrompt.contains("history") ||
            lowerPrompt.contains("article") ||
            lowerPrompt.contains("explain in detail") ||
            lowerPrompt.contains("chapultepec") ||
            lowerPrompt.contains("archeolog") ||
            lowerPrompt.contains("research")
        if (asksDeepResearch || trimmed.length > 460) {
            return OverlayMode.FULL_PAGE
        }
        val hasListItems = trimmed.lines().count { line ->
            val t = line.trim()
            t.startsWith("•") || t.startsWith("- ") || Regex("""^\d+[.)]\s+""").containsMatchIn(t)
        } >= 2
        if (hasListItems || currentMode == OverlayMode.HALF_SHEET) {
            return OverlayMode.HALF_SHEET
        }
        return OverlayMode.EXPANDED_CARD
    }
}

/**
 * Shared reactive bridge between MainActivity and LiquidGlassOverlayService.
 */
object OverlayRuntimeBus {
    private val _state = MutableStateFlow(OverlayUiState())
    val state: StateFlow<OverlayUiState> = _state.asStateFlow()

    private val _forceResetEpoch = MutableStateFlow(0L)
    val forceResetEpoch: StateFlow<Long> = _forceResetEpoch.asStateFlow()

    fun update(transform: (OverlayUiState) -> OverlayUiState) {
        _state.update(transform)
    }

    fun setSafeGlassMode(enabled: Boolean) {
        _state.update { current ->
            current.copy(
                safeGlassMode = enabled,
                backdropBitmap = if (enabled) null else current.backdropBitmap
            )
        }
    }

    fun setOverlayMasterEnabled(enabled: Boolean) {
        _state.update { it.copy(overlayMasterEnabled = enabled) }
    }

    fun setCutoutBottomDp(cutoutBottomDp: Float) {
        _state.update { current ->
            if (current.cutoutBottomDp == cutoutBottomDp) current
            else current.copy(cutoutBottomDp = cutoutBottomDp.coerceIn(0f, 96f))
        }
    }

    fun requestForceResetOrb() {
        _state.update { current ->
            current.copy(
                mode = OverlayMode.COMPACT_DROPLET,
                voiceState = VoiceSessionState.IDLE,
                audioLevel = 0f,
                audioSpectrum = AudioSpectrumAnalyzer.EMPTY_SPECTRUM,
                isInputFocused = false,
                isSuppressedByForegroundGemini = false,
                isOverlaySummoned = false,
                overlayMasterEnabled = true,
                geometry = current.geometry.copy(
                    offsetX = 0f,
                    offsetY = 0f,
                    scale = 1.0f,
                    orbSizeDp = 112f,
                    orbCrownHeightDp = 6f,
                    pillWidthDp = 88f,
                    pillHeightDp = 36f,
                    orbTopOffsetDp = 0f,
                    offsetBelowCutoutDp = 0f,
                    causticPosition = 0.0f,
                    causticStrength = 1.0f,
                    topMaskOpacity = 0.98f,
                    lowerScrimDarkness = 0.36f
                )
            )
        }
        _forceResetEpoch.update { it + 1L }
    }

    fun setServiceActive(active: Boolean) {
        _state.update { it.copy(isServiceActive = active) }
    }

    fun updateGeometry(config: OverlayGeometryConfig) {
        _state.update { it.copy(geometry = config) }
    }

    fun updateEngineMode(mode: AiEngineMode) {
        _state.update { it.copy(engineMode = mode) }
    }

    fun updateVoiceConfig(config: VoiceCustomizationConfig) {
        _state.update { it.copy(voiceConfig = config) }
    }

    fun setAutoScreenContextEnabled(enabled: Boolean) {
        _state.update { it.copy(autoScreenContextEnabled = enabled) }
    }

    fun updateScreenContext(appLabel: String, summary: String) {
        _state.update {
            it.copy(
                screenContextApp = appLabel,
                screenContextSummary = summary
            )
        }
    }

    fun setPhotoCrossRefEnabled(enabled: Boolean) {
        _state.update { it.copy(photoCrossRefEnabled = enabled) }
    }

    fun updatePhotoIndexStats(indexedCount: Int, crossRefSummary: String? = null) {
        _state.update { current ->
            current.copy(
                indexedPhotoCount = indexedCount,
                lastCrossRefSummary = crossRefSummary ?: current.lastCrossRefSummary
            )
        }
    }

    fun setHostAppForeground(foreground: Boolean) {
        _state.update { it.copy(isHostAppForeground = foreground) }
    }

    fun setOnlyShowOnGeminiActivation(enabled: Boolean) {
        _state.update { it.copy(onlyShowOnGeminiActivation = enabled) }
    }

    fun setGeminiCoexistenceMode(mode: GeminiCoexistenceMode) {
        _state.update { it.copy(geminiCoexistenceMode = mode) }
    }

    fun setSuppressedByForegroundGemini(suppressed: Boolean) {
        _state.update { current ->
            if (current.isSuppressedByForegroundGemini == suppressed) {
                current
            } else {
                current.copy(
                    isSuppressedByForegroundGemini = suppressed,
                    mode = if (suppressed) OverlayMode.COMPACT_DROPLET else current.mode,
                    isInputFocused = if (suppressed) false else current.isInputFocused
                )
            }
        }
    }

    fun setGeminiIntelligenceActive(active: Boolean) {
        _state.update {
            it.copy(
                isGeminiIntelligenceActive = active,
                isGeminiLiveSession = if (active) it.isGeminiLiveSession else false
            )
        }
    }

    fun summonOverlay(
        initialMode: OverlayMode = OverlayMode.COMPACT_DROPLET,
        badge: String = "Gemini Intelligence"
    ) {
        _state.update {
            it.copy(
                mode = initialMode,
                isHostAppForeground = false,
                isSuppressedByForegroundGemini = false,
                isOverlaySummoned = true,
                statusBadge = badge
            )
        }
    }

    fun dismissOverlay() {
        _state.update {
            it.copy(
                mode = OverlayMode.COMPACT_DROPLET,
                isInputFocused = false,
                isOverlaySummoned = false,
                isGeminiIntelligenceActive = false,
                isGeminiLiveSession = false,
                backdropBitmap = null
            )
        }
    }
}

/**
 * Local SharedPreferences storage for API key, AI engine mode, voice customization, and calibration.
 */
class OverlayPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getApiKey(): String = prefs.getString(KEY_GEMINI_API_KEY, "") ?: ""

    fun saveApiKey(apiKey: String) {
        prefs.edit().putString(KEY_GEMINI_API_KEY, apiKey.trim()).apply()
    }

    fun getEngineMode(): AiEngineMode {
        val stored = prefs.getString(KEY_ENGINE_MODE, null)
        if (stored != null) {
            return runCatching { AiEngineMode.valueOf(stored) }.getOrDefault(AiEngineMode.GEMINI_INTELLIGENCE)
        }
        return if (getApiKey().isNotBlank()) AiEngineMode.GEMINI_API else AiEngineMode.GEMINI_INTELLIGENCE
    }

    fun saveEngineMode(mode: AiEngineMode) {
        prefs.edit().putString(KEY_ENGINE_MODE, mode.name).apply()
    }

    fun isOnlyShowOnGeminiActivation(): Boolean =
        prefs.getBoolean(KEY_ONLY_SHOW_ON_GEMINI_ACTIVATION, false)

    fun saveOnlyShowOnGeminiActivation(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ONLY_SHOW_ON_GEMINI_ACTIVATION, enabled).apply()
    }

    fun isAutoScreenContextEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_SCREEN_CONTEXT, true)

    fun saveAutoScreenContextEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SCREEN_CONTEXT, enabled).apply()
    }

    fun isPhotoCrossRefEnabled(): Boolean =
        prefs.getBoolean(KEY_PHOTO_CROSS_REF_ENABLED, true)

    fun savePhotoCrossRefEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PHOTO_CROSS_REF_ENABLED, enabled).apply()
    }

    fun getVoiceConfig(): VoiceCustomizationConfig {
        val accentName = prefs.getString(KEY_VOICE_ACCENT, VoiceAccent.AMERICAN.name)
        val accent = runCatching { VoiceAccent.valueOf(accentName ?: VoiceAccent.AMERICAN.name) }
            .getOrDefault(VoiceAccent.AMERICAN)
        val presetName = prefs.getString(KEY_VOICE_EQ_PRESET, VoiceEqPreset.FLAT.name)
        val eqPreset = runCatching { VoiceEqPreset.valueOf(presetName ?: VoiceEqPreset.FLAT.name) }
            .getOrDefault(VoiceEqPreset.FLAT)
        val storedBandsRaw = prefs.getString(KEY_VOICE_EQ_BANDS, null)
        val parsedBands = storedBandsRaw
            ?.split(",")
            ?.mapNotNull { it.toFloatOrNull()?.coerceIn(-8.0f, 8.0f) }
            ?.takeIf { it.size == 5 }
            ?: eqPreset.defaultGainsDb

        return VoiceCustomizationConfig(
            accent = accent,
            voiceIndex = prefs.getInt(KEY_VOICE_INDEX, 6).coerceIn(1, 7),
            pace = prefs.getFloat(KEY_VOICE_PACE, 1.0f).coerceIn(0.65f, 1.45f),
            expressivity = prefs.getFloat(KEY_VOICE_EXPRESSIVITY, 0.50f).coerceIn(0f, 1f),
            playbackSpeed = prefs.getFloat(KEY_VOICE_PLAYBACK_SPEED, 1.0f).coerceIn(0.50f, 2.00f),
            pitchSemitones = prefs.getFloat(KEY_VOICE_PITCH_ST, 0.0f).coerceIn(-6.0f, 6.0f),
            resonanceFreqHz = prefs.getFloat(KEY_VOICE_RESONANCE_HZ, 1100f).coerceIn(280f, 3600f),
            spatialSurround3d = prefs.getBoolean(KEY_VOICE_SPATIAL_3D, false),
            eqPreset = eqPreset,
            eqBandGainsDb = parsedBands,
            hapticSyncEnabled = false,
            hapticPattern = HapticPatternStyle.OFF,
            hapticIntensity = 0.0f
        )
    }

    fun saveVoiceConfig(config: VoiceCustomizationConfig) {
        val normalizedBands = List(5) { idx ->
            (config.eqBandGainsDb.getOrNull(idx) ?: 0.0f).coerceIn(-8.0f, 8.0f)
        }
        prefs.edit()
            .putString(KEY_VOICE_ACCENT, config.accent.name)
            .putInt(KEY_VOICE_INDEX, config.voiceIndex.coerceIn(1, 7))
            .putFloat(KEY_VOICE_PACE, config.pace.coerceIn(0.65f, 1.45f))
            .putFloat(KEY_VOICE_EXPRESSIVITY, config.expressivity.coerceIn(0f, 1f))
            .putFloat(KEY_VOICE_PLAYBACK_SPEED, config.playbackSpeed.coerceIn(0.50f, 2.00f))
            .putFloat(KEY_VOICE_PITCH_ST, config.pitchSemitones.coerceIn(-6.0f, 6.0f))
            .putFloat(KEY_VOICE_RESONANCE_HZ, config.resonanceFreqHz.coerceIn(280f, 3600f))
            .putBoolean(KEY_VOICE_SPATIAL_3D, config.spatialSurround3d)
            .putString(KEY_VOICE_EQ_PRESET, config.eqPreset.name)
            .putString(KEY_VOICE_EQ_BANDS, normalizedBands.joinToString(","))
            .putBoolean(KEY_HAPTIC_SYNC_ENABLED, config.hapticSyncEnabled)
            .putString(KEY_HAPTIC_PATTERN, config.hapticPattern.name)
            .putFloat(KEY_HAPTIC_INTENSITY, config.hapticIntensity.coerceIn(0.15f, 1.00f))
            .apply()
    }

    fun getGeometry(): OverlayGeometryConfig {
        val topOffset = prefs.getFloat(KEY_ORB_TOP_OFFSET_DP, 0f).coerceIn(-24f, 48f)
        return OverlayGeometryConfig(
            offsetX = prefs.getFloat(KEY_OFFSET_X, 0f).coerceIn(-24f, 24f),
            offsetY = prefs.getFloat(KEY_OFFSET_Y, 0f).coerceIn(-24f, 48f),
            scale = prefs.getFloat(KEY_SCALE, 1.0f),
            showQuickOrb = prefs.getBoolean(KEY_SHOW_QUICK_ORB, false),
            refractionIndex = prefs.getFloat(KEY_REFRACTION_INDEX, 1.46f).coerceIn(1.0f, 2.2f),
            dispersionIntensity = prefs.getFloat(KEY_DISPERSION_INTENSITY, 1.0f).coerceIn(0f, 3.0f),
            frostBlurIntensity = prefs.getFloat(KEY_FROST_BLUR_INTENSITY, 0.36f).coerceIn(0f, 1.0f),
            gaussianScatter = prefs.getFloat(KEY_GAUSSIAN_SCATTER, 4.5f).coerceIn(0f, 18.0f),
            specularIntensity = prefs.getFloat(KEY_SPECULAR_INTENSITY, 1.05f).coerceIn(0f, 2.0f),
            envReflectionIntensity = prefs.getFloat(KEY_ENV_REFLECTION_INTENSITY, 0.90f).coerceIn(0f, 2.0f),
            parallaxDepth = prefs.getFloat(KEY_PARALLAX_DEPTH, 1.00f).coerceIn(0f, 2.0f),
            refractionIntensity = prefs.getFloat(KEY_REFRACTION_INTENSITY, 1.00f).coerceIn(0f, 2.5f),
            audioRefractionMultiplier = prefs.getFloat(KEY_AUDIO_REFRACTION_MULTIPLIER, 1.00f).coerceIn(0f, 2.5f),
            waveFrequency = prefs.getFloat(KEY_WAVE_FREQUENCY, 0.042f).coerceIn(0f, 0.25f),
            waveSpeed = prefs.getFloat(KEY_WAVE_SPEED, 1.65f).coerceIn(0f, 8.0f),
            waveAmplitude = prefs.getFloat(KEY_WAVE_AMPLITUDE, 0.032f).coerceIn(0f, 0.25f),
            orbSizeDp = prefs.getFloat(KEY_ORB_SIZE_DP, 112f).coerceIn(80f, 140f),
            orbCrownHeightDp = prefs.getFloat(KEY_ORB_CROWN_HEIGHT_DP, 6f).coerceIn(0f, 24f),
            pillWidthDp = prefs.getFloat(KEY_PILL_WIDTH_DP, 88f).coerceIn(64f, 112f),
            pillHeightDp = prefs.getFloat(KEY_PILL_HEIGHT_DP, 36f).coerceIn(24f, 48f),
            orbTopOffsetDp = topOffset,
            causticPosition = prefs.getFloat(KEY_CAUSTIC_POSITION, 0.0f).coerceIn(-0.25f, 0.25f),
            causticStrength = prefs.getFloat(KEY_CAUSTIC_STRENGTH, 1.0f).coerceIn(0.0f, 2.0f),
            topMaskOpacity = prefs.getFloat(KEY_TOP_MASK_OPACITY, 0.98f).coerceIn(0.75f, 1.00f),
            lowerScrimDarkness = prefs.getFloat(KEY_LOWER_SCRIM_DARKNESS, 0.36f).coerceIn(0.12f, 0.78f),
            offsetBelowCutoutDp = topOffset
        )
    }

    fun saveGeometry(config: OverlayGeometryConfig) {
        val clampedTop = config.orbTopOffsetDp.coerceIn(-24f, 48f)
        prefs.edit()
            .putFloat(KEY_OFFSET_X, config.offsetX.coerceIn(-24f, 24f))
            .putFloat(KEY_OFFSET_Y, clampedTop)
            .putFloat(KEY_SCALE, config.scale)
            .putBoolean(KEY_SHOW_QUICK_ORB, config.showQuickOrb)
            .putFloat(KEY_REFRACTION_INDEX, config.refractionIndex)
            .putFloat(KEY_DISPERSION_INTENSITY, config.dispersionIntensity)
            .putFloat(KEY_FROST_BLUR_INTENSITY, config.frostBlurIntensity)
            .putFloat(KEY_GAUSSIAN_SCATTER, config.gaussianScatter)
            .putFloat(KEY_SPECULAR_INTENSITY, config.specularIntensity)
            .putFloat(KEY_ENV_REFLECTION_INTENSITY, config.envReflectionIntensity)
            .putFloat(KEY_PARALLAX_DEPTH, config.parallaxDepth)
            .putFloat(KEY_REFRACTION_INTENSITY, config.refractionIntensity)
            .putFloat(KEY_AUDIO_REFRACTION_MULTIPLIER, config.audioRefractionMultiplier)
            .putFloat(KEY_WAVE_FREQUENCY, config.waveFrequency)
            .putFloat(KEY_WAVE_SPEED, config.waveSpeed)
            .putFloat(KEY_WAVE_AMPLITUDE, config.waveAmplitude)
            .putFloat(KEY_ORB_SIZE_DP, config.orbSizeDp.coerceIn(80f, 140f))
            .putFloat(KEY_ORB_CROWN_HEIGHT_DP, config.orbCrownHeightDp.coerceIn(0f, 24f))
            .putFloat(KEY_PILL_WIDTH_DP, config.pillWidthDp.coerceIn(64f, 112f))
            .putFloat(KEY_PILL_HEIGHT_DP, config.pillHeightDp.coerceIn(24f, 48f))
            .putFloat(KEY_ORB_TOP_OFFSET_DP, clampedTop)
            .putFloat(KEY_CAUSTIC_POSITION, config.causticPosition.coerceIn(-0.25f, 0.25f))
            .putFloat(KEY_CAUSTIC_STRENGTH, config.causticStrength.coerceIn(0.0f, 2.0f))
            .putFloat(KEY_TOP_MASK_OPACITY, config.topMaskOpacity.coerceIn(0.75f, 1.00f))
            .putFloat(KEY_LOWER_SCRIM_DARKNESS, config.lowerScrimDarkness.coerceIn(0.12f, 0.78f))
            .putFloat(KEY_OFFSET_BELOW_CUTOUT_DP, clampedTop)
            .apply()
    }

    fun isSafeGlassMode(): Boolean = prefs.getBoolean(KEY_SAFE_GLASS_MODE, false)

    fun saveSafeGlassMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SAFE_GLASS_MODE, enabled).apply()
    }

    fun isOverlayMasterEnabled(): Boolean = prefs.getBoolean(KEY_OVERLAY_MASTER_ENABLED, true)

    fun saveOverlayMasterEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OVERLAY_MASTER_ENABLED, enabled).apply()
    }

    fun getSelectedGeminiModel(): String =
        prefs.getString(KEY_SELECTED_GEMINI_MODEL, "gemini-2.5-flash") ?: "gemini-2.5-flash"

    fun saveSelectedGeminiModel(model: String) {
        prefs.edit().putString(KEY_SELECTED_GEMINI_MODEL, model).apply()
    }

    fun isDemoModeEnabled(): Boolean = prefs.getBoolean(KEY_DEMO_MODE_ENABLED, false)

    fun saveDemoModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEMO_MODE_ENABLED, enabled).apply()
    }

    fun getGraphicsQualityTier(): com.liquidglass.gemini.system.GraphicsQualityTier {
        val raw = prefs.getString(KEY_GRAPHICS_QUALITY_TIER, null) ?: return com.liquidglass.gemini.system.GraphicsQualityTier.AUTO
        return runCatching {
            com.liquidglass.gemini.system.GraphicsQualityTier.valueOf(raw)
        }.getOrDefault(com.liquidglass.gemini.system.GraphicsQualityTier.AUTO)
    }

    fun saveGraphicsQualityTier(tier: com.liquidglass.gemini.system.GraphicsQualityTier) {
        prefs.edit().putString(KEY_GRAPHICS_QUALITY_TIER, tier.name).apply()
    }

    fun getGeminiCoexistenceMode(): GeminiCoexistenceMode {
        val raw = prefs.getString(KEY_GEMINI_COEXISTENCE_MODE, null)
            ?: return GeminiCoexistenceMode.AUTO_HIDE
        return runCatching { GeminiCoexistenceMode.valueOf(raw) }
            .getOrDefault(GeminiCoexistenceMode.AUTO_HIDE)
    }

    fun saveGeminiCoexistenceMode(mode: GeminiCoexistenceMode) {
        prefs.edit().putString(KEY_GEMINI_COEXISTENCE_MODE, mode.name).apply()
    }

    companion object {
        private const val PREFS_NAME = "liquid_glass_gemini_prefs"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_ENGINE_MODE = "ai_engine_mode"
        private const val KEY_VOICE_ACCENT = "voice_accent"
        private const val KEY_VOICE_INDEX = "voice_index"
        private const val KEY_VOICE_PACE = "voice_pace"
        private const val KEY_VOICE_EXPRESSIVITY = "voice_expressivity"
        private const val KEY_VOICE_PLAYBACK_SPEED = "voice_playback_speed"
        private const val KEY_VOICE_PITCH_ST = "voice_pitch_semitones"
        private const val KEY_VOICE_RESONANCE_HZ = "voice_resonance_freq_hz"
        private const val KEY_VOICE_SPATIAL_3D = "voice_spatial_surround_3d"
        private const val KEY_VOICE_EQ_PRESET = "voice_eq_preset"
        private const val KEY_VOICE_EQ_BANDS = "voice_eq_bands_db"
        private const val KEY_HAPTIC_SYNC_ENABLED = "voice_haptic_sync_enabled"
        private const val KEY_HAPTIC_PATTERN = "voice_haptic_pattern"
        private const val KEY_HAPTIC_INTENSITY = "voice_haptic_intensity"
        private const val KEY_OFFSET_X = "droplet_offset_x"
        private const val KEY_OFFSET_Y = "droplet_offset_y"
        private const val KEY_SCALE = "droplet_scale"
        private const val KEY_SHOW_QUICK_ORB = "show_quick_orb"
        private const val KEY_REFRACTION_INDEX = "optical_refraction_index"
        private const val KEY_DISPERSION_INTENSITY = "optical_dispersion_intensity"
        private const val KEY_FROST_BLUR_INTENSITY = "optical_frost_blur_intensity"
        private const val KEY_GAUSSIAN_SCATTER = "optical_gaussian_scatter"
        private const val KEY_SPECULAR_INTENSITY = "optical_specular_intensity"
        private const val KEY_ENV_REFLECTION_INTENSITY = "optical_env_reflection_intensity"
        private const val KEY_PARALLAX_DEPTH = "optical_parallax_depth"
        private const val KEY_REFRACTION_INTENSITY = "optical_refraction_intensity"
        private const val KEY_AUDIO_REFRACTION_MULTIPLIER = "optical_audio_refraction_multiplier"
        private const val KEY_WAVE_FREQUENCY = "optical_wave_frequency"
        private const val KEY_WAVE_SPEED = "optical_wave_speed"
        private const val KEY_WAVE_AMPLITUDE = "optical_wave_amplitude"
        private const val KEY_AUTO_SCREEN_CONTEXT = "auto_screen_context_enabled"
        private const val KEY_PHOTO_CROSS_REF_ENABLED = "photo_cross_ref_enabled"
        private const val KEY_ONLY_SHOW_ON_GEMINI_ACTIVATION = "only_show_on_gemini_activation"
        private const val KEY_GRAPHICS_QUALITY_TIER = "adaptive_graphics_quality_tier"
        private const val KEY_GEMINI_COEXISTENCE_MODE = "gemini_coexistence_mode"
        private const val KEY_ORB_SIZE_DP = "orb_size_dp_v2"
        private const val KEY_ORB_CROWN_HEIGHT_DP = "orb_crown_height_dp"
        private const val KEY_PILL_WIDTH_DP = "orb_pill_width_dp"
        private const val KEY_PILL_HEIGHT_DP = "orb_pill_height_dp"
        private const val KEY_ORB_TOP_OFFSET_DP = "orb_top_offset_dp"
        private const val KEY_CAUSTIC_POSITION = "optical_caustic_position"
        private const val KEY_CAUSTIC_STRENGTH = "optical_caustic_strength"
        private const val KEY_TOP_MASK_OPACITY = "optical_top_mask_opacity"
        private const val KEY_LOWER_SCRIM_DARKNESS = "optical_lower_scrim_darkness"
        private const val KEY_OFFSET_BELOW_CUTOUT_DP = "offset_below_cutout_dp"
        private const val KEY_SAFE_GLASS_MODE = "safe_glass_mode"
        private const val KEY_OVERLAY_MASTER_ENABLED = "overlay_master_enabled"
        private const val KEY_SELECTED_GEMINI_MODEL = "selected_gemini_model"
        private const val KEY_DEMO_MODE_ENABLED = "demo_mode_enabled"
    }
}
