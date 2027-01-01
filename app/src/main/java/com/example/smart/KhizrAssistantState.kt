package com.example.smart

/**
 * Intent-based & hardware-API Smart Automation step and live execution models.
 * Supports multi-action chains, contact resolution, opt-in notifications,
 * live screen understanding, and weather intelligence.
 */
enum class AutomationStepStatus {
    PENDING,
    RUNNING,
    PAUSED,
    WAITING_CONFIRMATION,
    COMPLETED,
    SKIPPED,
    FAILED,
    CANCELLED
}

enum class AutomationActionType {
    OPEN_APP,
    OPEN_CONTACT_WHATSAPP,
    READ_LATEST_MESSAGE,
    PREPARE_CONTACT_REPLY,
    CALL_CONTACT,
    UNDERSTAND_SCREEN,
    WEATHER_QUERY,
    WEATHER_COMPARE,
    SEARCH_YOUTUBE,
    SEARCH_MAPS,
    SEARCH_WEB,
    SEARCH_PLAY_STORE,
    SEARCH_MUSIC,
    COMPOSE_WHATSAPP,
    COMPOSE_EMAIL,
    COMPOSE_SMS,
    DIAL_NUMBER_DRAFT,
    SET_ALARM,
    SET_TIMER,
    ADD_CALENDAR_EVENT,
    SAVE_NOTE,
    SAVE_TODO,
    CHECK_DEVICE_STATUS,
    SET_VOLUME,
    SET_BRIGHTNESS,
    SET_DND,
    SET_TORCH,
    OPEN_WIFI_PANEL,
    OPEN_BLUETOOTH_SETTINGS
}

data class AutomationStep(
    val id: Int,
    val type: AutomationActionType,
    val description: String,
    val argument: String = "",
    val numericArg: Int? = null,
    val boolArg: Boolean? = null,
    val requiresConfirmation: Boolean = false,
    val status: AutomationStepStatus = AutomationStepStatus.PENDING
)

data class AutomationExecutionState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val currentGoal: String = "",
    val steps: List<AutomationStep> = emptyList(),
    val currentStepIndex: Int = -1,
    val pendingConfirmationStep: AutomationStep? = null,
    val statusNote: String = ""
)

data class AutomationTaskRecord(
    val id: Long,
    val goal: String,
    val steps: List<AutomationStep>,
    val completedSteps: Int,
    val totalSteps: Int,
    val statusLabel: String,
    val errorReason: String? = null,
    val timestampMillis: Long,
    val failedSteps: Int = 0,
    val skippedSteps: Int = 0
)

data class VoiceActionHistoryEntry(
    val id: Long,
    val commandText: String,
    val actionSummary: String,
    val status: String,
    val timestampMillis: Long
)

enum class ContactDisambiguationPurpose {
    OPEN_WHATSAPP_CHAT,
    CALL_CONTACT,
    PREPARE_WHATSAPP_REPLY
}

data class PendingContactDisambiguation(
    val query: String,
    val candidates: List<ResolvedContact>,
    val purpose: ContactDisambiguationPurpose,
    val draftMessage: String = "",
    val remainingSteps: List<AutomationStep> = emptyList(),
    val originalGoal: String = ""
)
