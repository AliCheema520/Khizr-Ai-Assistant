package com.example.smart

/**
 * Intent-based & hardware-API Smart Automation step and live execution models.
 * Zero AccessibilityService or NotificationListenerService dependencies.
 */
enum class AutomationStepStatus {
    PENDING,
    RUNNING,
    WAITING_CONFIRMATION,
    COMPLETED,
    FAILED,
    CANCELLED
}

enum class AutomationActionType {
    OPEN_APP,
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
    val currentGoal: String = "",
    val steps: List<AutomationStep> = emptyList(),
    val currentStepIndex: Int = -1,
    val pendingConfirmationStep: AutomationStep? = null,
    val statusNote: String = ""
)
