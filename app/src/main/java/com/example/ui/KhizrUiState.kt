package com.example.ui

import android.graphics.Bitmap
import com.example.data.ai.KhizrImageState
import com.example.data.ai.KhizrPendingAttachment
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.KhizrNoteEntity
import com.example.intelligence.SecurityActionAuditEntry
import com.example.model.AssistantStatus
import com.example.model.BuilderStudioState
import com.example.model.KhizrDestination
import com.example.model.KhizrTab
import com.example.model.KhizrUserPreferences
import com.example.model.KhizrUserProfile
import com.example.model.KhizrVoiceOption
import com.example.smart.AutomationExecutionState
import com.example.smart.AutomationTaskRecord
import com.example.smart.DeviceTelemetryState
import com.example.smart.InstalledAppInfo
import com.example.smart.PendingActionClarification
import com.example.smart.PendingContactDisambiguation
import com.example.smart.VoiceActionHistoryEntry
import com.example.ui.theme.KhizrEntitlementState
import com.example.ui.theme.KhizrThemeCatalog
import com.example.ui.theme.KhizrThemeCustomization
import com.example.ui.theme.KhizrThemeSpec
import com.example.vision.ScreenUnderstandingUiState
import com.example.voice.AlwaysActivePhase
import com.example.voice.BatteryOemReadinessState
import com.example.voice.KhizrTtsEngine
import com.example.weather.WeatherUiState

data class KhizrUiState(
    val currentDestination: KhizrDestination = KhizrDestination.SPLASH,
    val selectedTab: KhizrTab = KhizrTab.VOICE,
    val status: AssistantStatus = AssistantStatus.STANDBY,
    val rmsLevel: Float = 0f,
    val micSignalActive: Boolean = false,
    val recordingSeconds: Int = 0,
    val recognitionStatusText: String = "",
    val partialTranscript: String = "",
    val lastUserUtterance: String = "",
    val streamingReply: String = "",
    val activeSessionId: Long? = null,
    val messages: List<ChatMessageEntity> = emptyList(),
    val sessions: List<ConversationSessionEntity> = emptyList(),
    val notes: List<KhizrNoteEntity> = emptyList(),
    val sharedIncomingText: String? = null,
    val preferences: KhizrUserPreferences = KhizrUserPreferences(),
    val activeProfile: KhizrUserProfile? = null,
    val isProfileLoading: Boolean = false,
    val isSavingProfile: Boolean = false,
    val profileSaveError: String? = null,
    val voicePreviewId: String? = null,
    val entitlementState: KhizrEntitlementState = KhizrEntitlementState(),
    val previewThemeCustomization: KhizrThemeCustomization? = null,
    val activeVoiceName: String = KhizrTtsEngine.LABEL_GEMINI_ALGENIB,
    val isListening: Boolean = false,
    val isTranscribing: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPreparingSpeech: Boolean = false,
    val speakingText: String? = null,
    val isGenerating: Boolean = false,
    val hasMicPermission: Boolean = false,
    val isSpeechAvailable: Boolean = true,
    val isWakeServiceRunning: Boolean = false,
    val wakeStatusNote: String = "Manual microphone mode active (Wake service off).",
    val wakeLastHeard: String = "",
    val isOnline: Boolean = true,
    val networkLabel: String = "Checking…",
    val isGeminiConnected: Boolean = false,
    val alwaysActivePhase: AlwaysActivePhase = AlwaysActivePhase.STOPPED,
    val isAlwaysActivePaused: Boolean = false,
    val batteryOemReadiness: BatteryOemReadinessState = BatteryOemReadinessState(),
    val continuousVoiceMode: Boolean = false,
    val voiceActionHistory: List<VoiceActionHistoryEntry> = emptyList(),
    val imageState: KhizrImageState = KhizrImageState.Idle,
    val selectedSourceBitmap: Bitmap? = null,
    val pendingAttachment: KhizrPendingAttachment? = null,
    val builderState: BuilderStudioState = BuilderStudioState(),
    val creativeState: com.example.creative.CreativeStudioState = com.example.creative.CreativeStudioState(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val deviceTelemetry: DeviceTelemetryState = DeviceTelemetryState(),
    val activeControlTask: String? = null,
    val pendingAppDisambiguation: List<InstalledAppInfo> = emptyList(),
    val pendingContactDisambiguation: PendingContactDisambiguation? = null,
    val pendingActionClarification: PendingActionClarification? = null,
    val recentActionHistory: List<SecurityActionAuditEntry> = emptyList(),
    val automationState: AutomationExecutionState = AutomationExecutionState(),
    val taskHistory: List<AutomationTaskRecord> = emptyList(),
    val weatherState: WeatherUiState = WeatherUiState(),
    val screenCaptureState: ScreenUnderstandingUiState = ScreenUnderstandingUiState(),
    val pendingScreenConsentQuestion: String? = null,
    val pendingContactsPermissionPrompt: String? = null,
    val hasContactsPermission: Boolean = false,
    val isNotificationReaderEnabled: Boolean = false,
    val isTorchOn: Boolean = false,
    val errorMessage: String? = null
) {
    val selectedVoiceOption: KhizrVoiceOption
        get() = preferences.selectedVoice

    val isPreviewingTheme: Boolean
        get() = previewThemeCustomization != null

    val effectiveThemeCustomization: KhizrThemeCustomization
        get() {
            val preview = previewThemeCustomization
            if (preview != null) return preview
            val saved = preferences.themeCustomization
            val safeId = entitlementState.resolvedActiveTheme(saved.themeId)
            return if (safeId == saved.themeId) saved else saved.copy(themeId = safeId, preferLightSurface = false)
        }

    val resolvedThemeSpec: KhizrThemeSpec
        get() = KhizrThemeCatalog.resolveSpec(effectiveThemeCustomization)

    val pendingVisionBitmap: Bitmap?
        get() = (pendingAttachment as? KhizrPendingAttachment.Photo)?.bitmap

    val latestAssistantReply: String
        get() = streamingReply.ifBlank {
            messages.lastOrNull { !it.isUser }?.content.orEmpty()
        }
}
