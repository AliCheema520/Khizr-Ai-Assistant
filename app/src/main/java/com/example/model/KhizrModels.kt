package com.example.model

enum class KhizrTab(val route: String) {
    VOICE("voice_core"),
    CHAT("neural_chat"),
    HISTORY("memory_archive"),
    SETTINGS("system_config")
}

enum class KhizrDestination(val route: String) {
    SPLASH("splash"),
    DASHBOARD("dashboard"),
    AI_CHAT("ai_chat"),
    VOICE_ASSISTANT("voice_assistant"),
    LISTENING("listening"),
    AI_TOOLS("ai_tools"),
    VOICE_SETTINGS("voice_settings"),
    WAKE_WORD("wake_word"),
    SMART_FEATURES("smart_features"),
    SMART_ACTIONS("smart_actions"),
    INTEGRATIONS("integrations"),
    PRIVACY_SECURITY("privacy_security"),
    ABOUT("about"),
    HISTORY("history"),
    NOTES("notes"),
    BUILDER_STUDIO("builder_studio"),
    PROFILE_SETUP("profile_setup"),
    PROFILE_EDIT("profile_edit"),
    THEME_CUSTOMIZER("theme_customizer"),
    WEATHER("weather"),
    SUBSCRIPTION("subscription"),
    LIVE_INTERACTION("live_interaction")
}

enum class BuilderTargetType(
    val code: String,
    val displayName: String,
    val badge: String,
    val subtitle: String,
    val supportsLivePreview: Boolean
) {
    WEBSITE(
        code = "WEBSITE",
        displayName = "Website",
        badge = "HTML • CSS • JS",
        subtitle = "Responsive single-file web app with live interactive preview",
        supportsLivePreview = true
    ),
    GAME(
        code = "GAME",
        displayName = "HTML5 Game",
        badge = "PLAYABLE CANVAS",
        subtitle = "Touch-friendly browser mini-game playable right inside KHIZR",
        supportsLivePreview = true
    ),
    ANDROID_APP(
        code = "ANDROID_APP",
        displayName = "Android App",
        badge = "KOTLIN • COMPOSE",
        subtitle = "Clean Kotlin + Jetpack Compose source code to copy & share",
        supportsLivePreview = false
    );

    companion object {
        fun fromCode(code: String?): BuilderTargetType {
            return entries.firstOrNull { it.code == code } ?: WEBSITE
        }
    }
}

data class BuilderStudioState(
    val targetType: BuilderTargetType = BuilderTargetType.WEBSITE,
    val prompt: String = "",
    val isGenerating: Boolean = false,
    val generatedTitle: String = "",
    val generatedCode: String = "",
    val error: String? = null
)

data class BuilderStarterTemplate(
    val targetType: BuilderTargetType,
    val label: String,
    val prompt: String
)

enum class ResponseStyle(
    val code: String,
    val displayName: String,
    val subtitle: String,
    val promptDirective: String
) {
    GENERAL(
        code = "GENERAL",
        displayName = "General",
        subtitle = "Balanced, composed & concise executive replies",
        promptDirective = "Keep your tone balanced, concise, and immediately helpful."
    ),
    PROFESSIONAL(
        code = "PROFESSIONAL",
        displayName = "Professional",
        subtitle = "Formal, structured, crisp analytical phrasing",
        promptDirective = "Use a formal, crisp, executive-grade professional tone with clear structure."
    ),
    FRIENDLY(
        code = "FRIENDLY",
        displayName = "Friendly",
        subtitle = "Warm, conversational, encouraging companion style",
        promptDirective = "Use a warm, approachable, conversational tone while staying helpful and respectful."
    ),
    CREATIVE(
        code = "CREATIVE",
        displayName = "Creative",
        subtitle = "Imaginative, vivid storytelling & brainstorming",
        promptDirective = "Use an imaginative, expressive, and creative tone suited for brainstorming and ideas."
    );

    companion object {
        fun fromCode(code: String?): ResponseStyle {
            return entries.firstOrNull { it.code == code } ?: GENERAL
        }
    }
}

enum class VoiceInputEngine(
    val code: String,
    val displayName: String,
    val subtitle: String
) {
    ANDROID_SPEECH(
        code = "ANDROID_SPEECH",
        displayName = "Android SpeechRecognizer (Recommended)",
        subtitle = "Native Android live dictation showing real-time words for English (en-US), Urdu (ur-PK), and Roman Urdu on installed Android devices."
    ),
    GEMINI_AUDIO(
        code = "GEMINI_AUDIO",
        displayName = "Gemini Audio Transcription",
        subtitle = "Direct AudioRecord capture transcribed by Gemini before sending to chat — useful when device speech packs are missing."
    );

    companion object {
        fun fromCode(code: String?): VoiceInputEngine {
            return entries.firstOrNull { it.code == code } ?: ANDROID_SPEECH
        }
    }
}

enum class LanguageMode(
    val code: String,
    val displayName: String,
    val shortCode: String,
    val speechLocaleTag: String,
    val ttsLocaleTag: String
) {
    AUTO(
        code = "AUTO",
        displayName = "Auto (EN / UR / Roman)",
        shortCode = "AUTO",
        speechLocaleTag = "en-US",
        ttsLocaleTag = "en-GB"
    ),
    ENGLISH(
        code = "ENGLISH",
        displayName = "English",
        shortCode = "EN",
        speechLocaleTag = "en-US",
        ttsLocaleTag = "en-GB"
    ),
    ROMAN_URDU(
        code = "ROMAN_URDU",
        displayName = "Roman Urdu",
        shortCode = "ROM-UR",
        speechLocaleTag = "en-US",
        ttsLocaleTag = "en-GB"
    ),
    URDU(
        code = "URDU",
        displayName = "اردو (Urdu)",
        shortCode = "اردو",
        speechLocaleTag = "ur-PK",
        ttsLocaleTag = "ur-PK"
    );

    companion object {
        fun fromCode(code: String?): LanguageMode {
            return entries.firstOrNull { it.code == code } ?: AUTO
        }
    }
}

enum class AssistantStatus {
    STANDBY,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

enum class IntegrationState {
    ACTIVE,
    ON_DEVICE,
    READY_FOR_API
}

enum class AiToolId {
    AI_VIDEO_GEN,
    AI_IMAGE_GEN,
    VIDEO_EDITING,
    PHOTO_EDITING,
    VOICE_GEN,
    TEXT_TO_SPEECH,
    BG_REMOVER,
    VIDEO_EFFECTS,
    MORE_TOOLS
}

data class AiToolSpec(
    val id: AiToolId,
    val title: String,
    val subtitle: String,
    val isSupported: Boolean,
    val statusBadge: String,
    val limitationNote: String
)

data class SystemModuleInfo(
    val id: String,
    val title: String,
    val subtitle: String,
    val state: IntegrationState,
    val badgeLabel: String
)

data class KhizrUserPreferences(
    val activeUserId: String = "",
    val fullName: String = "",
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val voiceInputEngine: VoiceInputEngine = VoiceInputEngine.ANDROID_SPEECH,
    val responseStyle: ResponseStyle = ResponseStyle.GENERAL,
    val userName: String = "Friend",
    val profilePictureData: String? = null,
    val preferredVoiceId: String = KhizrVoiceCatalog.DEFAULT_VOICE_ID,
    val preferredVoiceGender: VoiceGender = VoiceGender.MALE,
    val profileCompleted: Boolean = false,
    val autoSpeak: Boolean = true,
    val voicePitch: Float = 0.72f,
    val voiceRate: Float = 0.94f,
    val wakeWordEnabled: Boolean = false,
    val alwaysActiveEnabled: Boolean = false,
    val alwaysActiveGreetingEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStartHour: Int = 22,
    val quietHoursEndHour: Int = 7,
    val allowedNotificationPackages: Set<String> = emptySet(),
    val themeCustomization: com.example.ui.theme.KhizrThemeCustomization = com.example.ui.theme.KhizrThemeCustomization()
) {
    val selectedVoice: KhizrVoiceOption
        get() = KhizrVoiceCatalog.resolveOrDefault(preferredVoiceId)
}

data class QuickPromptSuggestion(
    val label: String,
    val prompt: String,
    val tag: String
)

object KhizrDefaults {
    val quickPrompts = listOf(
        QuickPromptSuggestion(
            label = "Plan my day",
            prompt = "Good day KHIZR, help me organize my top 3 priorities for today.",
            tag = "EN"
        ),
        QuickPromptSuggestion(
            label = "Aaj ka plan banayein",
            prompt = "Assalam-o-Alaikum KHIZR, aaj ke din ke liye aik productive schedule bana dein.",
            tag = "ROM-UR"
        ),
        QuickPromptSuggestion(
            label = "آج کی منصوبہ بندی",
            prompt = "السلام علیکم خِضر، آج کے دن کو بہتر اور منظم بنانے کے لیے رہنمائی کریں۔",
            tag = "اردو"
        ),
        QuickPromptSuggestion(
            label = "Mars mission brief",
            prompt = "KHIZR, tell me about the Mars mission in brief clear points.",
            tag = "EN"
        )
    )

    val aiTools = listOf(
        AiToolSpec(
            id = AiToolId.AI_VIDEO_GEN,
            title = "AI Video Generation",
            subtitle = "Text-to-video synthesis",
            isSupported = false,
            statusBadge = "API REQUIRED",
            limitationNote = "Cloud video synthesis (such as Veo / Vertex AI video endpoint) is not yet enabled in the Android Firebase client SDK without a dedicated backend API."
        ),
        AiToolSpec(
            id = AiToolId.AI_IMAGE_GEN,
            title = "AI Image Generation",
            subtitle = "Gemini Nano Banana 2.1",
            isSupported = true,
            statusBadge = "LIVE GEMINI",
            limitationNote = "Powered live via Firebase AI Logic (gemini-nano-banana-2.1). Requires active Firebase Blaze billing/quota on your project."
        ),
        AiToolSpec(
            id = AiToolId.VIDEO_EDITING,
            title = "Video Editing",
            subtitle = "Clip trim & timeline",
            isSupported = false,
            statusBadge = "ROADMAP",
            limitationNote = "On-device Media3 Transformer video editing pipeline is not yet configured in this release."
        ),
        AiToolSpec(
            id = AiToolId.PHOTO_EDITING,
            title = "Photo Editing",
            subtitle = "AI restyle & photo edit",
            isSupported = true,
            statusBadge = "LIVE GEMINI",
            limitationNote = "Uses Android Photo Picker (zero storage permissions) and Gemini Nano Banana image-to-image editing."
        ),
        AiToolSpec(
            id = AiToolId.VOICE_GEN,
            title = "Voice Generation",
            subtitle = "Male & Female Neural Voices",
            isSupported = true,
            statusBadge = "DUAL VOICE LIVE",
            limitationNote = "Synthesizes genuine Male and Female voices (Algenib, Charon, Orus, Puck, Aoede, Kore, Zephyr, Despina) via Gemini TTS."
        ),
        AiToolSpec(
            id = AiToolId.TEXT_TO_SPEECH,
            title = "Text to Speech",
            subtitle = "Multilingual readout",
            isSupported = true,
            statusBadge = "LIVE",
            limitationNote = "Type any English, Roman Urdu, or Urdu script message and play it immediately in your selected KHIZR voice."
        ),
        AiToolSpec(
            id = AiToolId.BG_REMOVER,
            title = "Background Remover",
            subtitle = "Subject segmentation",
            isSupported = false,
            statusBadge = "ROADMAP",
            limitationNote = "Dedicated subject segmentation (ML Kit Selfie/Subject Segmentation or photo-cutout prompt) is planned; use Photo Editing with a background-removal prompt via Gemini."
        ),
        AiToolSpec(
            id = AiToolId.VIDEO_EFFECTS,
            title = "Video Effects",
            subtitle = "Filters & LUT shaders",
            isSupported = false,
            statusBadge = "ROADMAP",
            limitationNote = "Real-time GPU video shader effects require CameraX/Media3 Effects integration in a future update."
        ),
        AiToolSpec(
            id = AiToolId.MORE_TOOLS,
            title = "More AI Tools",
            subtitle = "Integrations & Smart Suite",
            isSupported = true,
            statusBadge = "EXPLORE",
            limitationNote = "Opens KHIZR Smart Features, Smart Actions, and System Integrations."
        )
    )

    val systemModules = listOf(
        SystemModuleInfo(
            id = "gemini_core",
            title = "AI Conversation & Neural Core",
            subtitle = "Connected via Firebase AI Logic (Gemini 3.8 Flash + 3.5 Flash-Lite) with English, Urdu & Roman Urdu support plus Response Style presets.",
            state = IntegrationState.ACTIVE,
            badgeLabel = "LIVE"
        ),
        SystemModuleInfo(
            id = "gemini_image",
            title = "Gemini Image Generation & Photo Editing",
            subtitle = "Connected via Firebase AI Logic (gemini-nano-banana-2.1) and Android Photo Picker. Requires Firebase Blaze plan quota.",
            state = IntegrationState.ACTIVE,
            badgeLabel = "NANO BANANA"
        ),
        SystemModuleInfo(
            id = "speech_input",
            title = "Speech Recognition & Audio Capture",
            subtitle = "Native Android SpeechRecognizer (en-US, ur-PK) plus AudioRecord + Gemini Audio transcription.",
            state = IntegrationState.ON_DEVICE,
            badgeLabel = "ANDROID SDK"
        ),
        SystemModuleInfo(
            id = "baritone_tts",
            title = "Dual Male & Female Voice Engine",
            subtitle = "Primary Gemini voices (Algenib, Charon, Orus, Puck, Aoede, Kore, Zephyr, Despina) via Firebase AI Logic (gemini-3.8-flash-tts / lite-tts) with gender-matched offline fallback.",
            state = IntegrationState.ACTIVE,
            badgeLabel = "DUAL VOICE"
        ),
        SystemModuleInfo(
            id = "wake_word_service",
            title = "Optional \"Hey KHIZR\" Foreground Service",
            subtitle = "User-controlled microphone ForegroundService with persistent notification and SpeechRecognizer wake-phrase detection.",
            state = IntegrationState.ON_DEVICE,
            badgeLabel = "OPT-IN SERVICE"
        ),
        SystemModuleInfo(
            id = "smart_intents",
            title = "Intent-Based Smart Automation & Device Control",
            subtitle = "Mobile App Manager (<queries>), Alarm/Timer/Calendar Intents, YouTube/Maps/Play/Spotify/Web search, Email/SMS/WhatsApp/Dialer drafts, and Hardware/Battery/Storage controls — zero Accessibility or Notification Listener permissions.",
            state = IntegrationState.ON_DEVICE,
            badgeLabel = "PLAY-SAFE"
        ),
        SystemModuleInfo(
            id = "local_history",
            title = "Conversation Archive, Notes & To-Do",
            subtitle = "Persisted locally using Room SQLite database (non-destructive v3 migration) with instant search, session resume, and voice-saved Notes & To-Do items.",
            state = IntegrationState.ON_DEVICE,
            badgeLabel = "LOCAL DB"
        ),
        SystemModuleInfo(
            id = "external_video_weather",
            title = "AI Video & Live Weather Telemetry APIs",
            subtitle = "Dedicated Video Generation/Editing and live Weather API feeds require external provider keys or backend endpoints (never simulated).",
            state = IntegrationState.READY_FOR_API,
            badgeLabel = "NEEDS API"
        )
    )

    val builderTemplates = listOf(
        BuilderStarterTemplate(
            targetType = BuilderTargetType.WEBSITE,
            label = "Portfolio Website",
            prompt = "Build a sleek dark-navy & gold personal portfolio website for a software creator with hero section, skills grid, interactive project filter, and contact form."
        ),
        BuilderStarterTemplate(
            targetType = BuilderTargetType.WEBSITE,
            label = "To-Do Web App",
            prompt = "Create an interactive single-page To-Do & Daily Planner web app with categories, completion toggle, progress bar, and localStorage saving."
        ),
        BuilderStarterTemplate(
            targetType = BuilderTargetType.WEBSITE,
            label = "Calculator App",
            prompt = "Create a modern scientific & dark-glass calculator web app with history tape and clean touch buttons."
        ),
        BuilderStarterTemplate(
            targetType = BuilderTargetType.GAME,
            label = "Neon Space Dodge",
            prompt = "Build a touch-playable HTML5 Canvas neon space dodge arcade game where you swipe/drag a ship to dodge falling meteors, collect stars, track high score, and restart cleanly."
        ),
        BuilderStarterTemplate(
            targetType = BuilderTargetType.GAME,
            label = "Tic-Tac-Toe AI",
            prompt = "Build a neon Tic-Tac-Toe game with glowing X/O animations, smart AI opponent, score counter, and one-tap Play Again."
        ),
        BuilderStarterTemplate(
            targetType = BuilderTargetType.GAME,
            label = "Memory Match Cards",
            prompt = "Build a colorful touch-friendly Memory Card Match HTML5 game with flip animations, move counter, timer, and victory celebration."
        ),
        BuilderStarterTemplate(
            targetType = BuilderTargetType.ANDROID_APP,
            label = "Compose Expense Tracker",
            prompt = "Write a clean single-file Jetpack Compose Material 3 Expense Tracker screen with category chips, add expense dialog, and total balance card."
        ),
        BuilderStarterTemplate(
            targetType = BuilderTargetType.ANDROID_APP,
            label = "Compose Pomodoro Timer",
            prompt = "Write a clean Jetpack Compose Material 3 Pomodoro Focus Timer screen with circular progress ring, Start/Pause/Reset controls, and session counter."
        )
    )
}

data class SubscriptionPlanSpec(
    val code: String,
    val title: String,
    val priceUsdLabel: String,
    val billingCycleLabel: String,
    val badge: String?,
    val maxDevices: Int,
    val monthlyCredits: Int,
    val highlights: List<String>
)

object KhizrSubscriptionCatalog {
    const val CHEEMAAITECH_PRICING_URL = "https://cheemaaitech.com/khizr/pricing"

    val plans: List<SubscriptionPlanSpec> = listOf(
        SubscriptionPlanSpec(
            code = "FREE",
            title = "Free Core",
            priceUsdLabel = "$0",
            billingCycleLabel = "Always Free",
            badge = null,
            maxDevices = 1,
            monthlyCredits = 100,
            highlights = listOf(
                "3 Core HUD Themes (Classic Blue, Midnight Black, Neon Purple)",
                "Dual Male & Female Neural Voices + Offline Fallback",
                "Smart Device Intents, Weather Dashboard & Notes",
                "1 Signed-in Android Device"
            )
        ),
        SubscriptionPlanSpec(
            code = "MONTHLY",
            title = "KHIZR Pro Monthly",
            priceUsdLabel = "$10",
            billingCycleLabel = "per month",
            badge = "FLEXIBLE",
            maxDevices = 2,
            monthlyCredits = 2_500,
            highlights = listOf(
                "All 9 Premium & Classic HUD Themes Unlocked",
                "2,500 Monthly Cloud AI & Vision Credits",
                "Up to 2 Synced Devices + Priority Support",
                "Automatic CheemaAiTech Account Sync"
            )
        ),
        SubscriptionPlanSpec(
            code = "YEARLY",
            title = "KHIZR Pro Yearly",
            priceUsdLabel = "$70",
            billingCycleLabel = "per year (Save 42%)",
            badge = "POPULAR",
            maxDevices = 3,
            monthlyCredits = 2_500,
            highlights = listOf(
                "All 9 Premium & Classic HUD Themes Unlocked",
                "2,500 Monthly Cloud AI & Vision Credits",
                "Up to 3 Synced Devices + Early Feature Access",
                "Automatic CheemaAiTech Account Sync"
            )
        ),
        SubscriptionPlanSpec(
            code = "LIFETIME",
            title = "KHIZR Founder Lifetime",
            priceUsdLabel = "$350",
            billingCycleLabel = "One-time purchase • Never expires",
            badge = "BEST VALUE",
            maxDevices = 5,
            monthlyCredits = 10_000,
            highlights = listOf(
                "Permanent Access — Immune to Monthly/Yearly Expiry",
                "All 9 Themes + All Future Premium HUDs",
                "10,000 Monthly Priority AI & Screen Vision Credits",
                "Up to 5 Synced Devices Across Android & Web"
            )
        )
    )
}

