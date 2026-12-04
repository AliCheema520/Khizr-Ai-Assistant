package com.example.model

enum class KhizrTab(val route: String) {
    VOICE("voice_core"),
    CHAT("neural_chat"),
    HISTORY("memory_archive"),
    SETTINGS("system_config")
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

data class SystemModuleInfo(
    val id: String,
    val title: String,
    val subtitle: String,
    val state: IntegrationState,
    val badgeLabel: String
)

data class KhizrUserPreferences(
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val voiceInputEngine: VoiceInputEngine = VoiceInputEngine.ANDROID_SPEECH,
    val autoSpeak: Boolean = true,
    val voicePitch: Float = 0.72f,
    val voiceRate: Float = 0.94f
)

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
            label = "Brief status check",
            prompt = "KHIZR, introduce yourself and explain how you can assist me.",
            tag = "EN"
        )
    )

    val systemModules = listOf(
        SystemModuleInfo(
            id = "gemini_core",
            title = "AI Conversation & Neural Voice Core",
            subtitle = "Connected via Firebase AI Logic (Gemini 3.8 Flash + 3.5 Flash-Lite) with native Urdu, Roman Urdu & English text and audio understanding.",
            state = IntegrationState.ACTIVE,
            badgeLabel = "LIVE"
        ),
        SystemModuleInfo(
            id = "speech_input",
            title = "Direct Mic & Speech Recognition",
            subtitle = "Direct Android AudioRecord capture with live waveform metering & silence auto-stop, plus Android SpeechRecognizer option.",
            state = IntegrationState.ON_DEVICE,
            badgeLabel = "ANDROID SDK"
        ),
        SystemModuleInfo(
            id = "baritone_tts",
            title = "Gemini Algenib Voice Engine",
            subtitle = "Primary Gemini Algenib voice via Firebase AI Logic (gemini-3.8-flash-tts / 3.8-flash-lite-tts) with on-device Android TextToSpeech as offline fallback.",
            state = IntegrationState.ACTIVE,
            badgeLabel = "ALGENIB LIVE"
        ),
        SystemModuleInfo(
            id = "local_history",
            title = "Conversation Archive",
            subtitle = "Persisted locally using Room SQLite database with instant search and session resume.",
            state = IntegrationState.ON_DEVICE,
            badgeLabel = "LOCAL DB"
        ),
        SystemModuleInfo(
            id = "studio_voice_api",
            title = "Ultra-Realistic Studio Voice API",
            subtitle = "Optional future integration (e.g., ElevenLabs or Gemini Live Audio) for film-grade Urdu/English neural audio.",
            state = IntegrationState.READY_FOR_API,
            badgeLabel = "NEEDS API"
        ),
        SystemModuleInfo(
            id = "wake_word_api",
            title = "Always-On \"Hey KHIZR\" Wake Word",
            subtitle = "Optional future integration (e.g., Porcupine / on-device keyword spotting) for hands-free hotword trigger.",
            state = IntegrationState.READY_FOR_API,
            badgeLabel = "NEEDS API"
        ),
        SystemModuleInfo(
            id = "external_tools_api",
            title = "Live Weather, Calendar & Smart Home",
            subtitle = "Optional future REST/OAuth integrations for real-time weather telemetry, calendar reminders, and IoT controls.",
            state = IntegrationState.READY_FOR_API,
            badgeLabel = "NEEDS API"
        )
    )
}
