package com.example.smart

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AutomationRunSummary(
    val completedSteps: Int,
    val totalSteps: Int,
    val outputMessages: List<String>,
    val stoppedEarly: Boolean,
    val failedStepDescription: String? = null,
    val failureReason: String? = null,
    val cancelledByUser: Boolean = false,
    val skippedStepsCount: Int = 0
)

/**
 * Sequential Intent-based Smart Automation & Device Control executor.
 * Features:
 * - Step-by-step live state tracking for UI progress cards
 * - Explicit user confirmation suspension before draft communication/dialer intents
 * - Immediate cancellation via Stop button
 * - Zero AccessibilityService or NotificationListenerService access
 */
class KhizrAutomationEngine(
    private val context: Context
) {
    private val _state = MutableStateFlow(AutomationExecutionState())
    val state: StateFlow<AutomationExecutionState> = _state.asStateFlow()

    @Volatile
    private var confirmationDeferred: CompletableDeferred<Boolean>? = null

    @Volatile
    private var cancelledByUser: Boolean = false

    fun resolveConfirmation(approved: Boolean) {
        confirmationDeferred?.complete(approved)
    }

    fun cancelImmediately() {
        cancelledByUser = true
        confirmationDeferred?.complete(false)
        val cur = _state.value
        if (cur.isRunning || cur.pendingConfirmationStep != null) {
            val updatedSteps = cur.steps.map { step ->
                if (step.status == AutomationStepStatus.RUNNING ||
                    step.status == AutomationStepStatus.WAITING_CONFIRMATION ||
                    step.status == AutomationStepStatus.PENDING
                ) {
                    step.copy(status = AutomationStepStatus.CANCELLED)
                } else {
                    step
                }
            }
            _state.value = cur.copy(
                isRunning = false,
                steps = updatedSteps,
                pendingConfirmationStep = null,
                statusNote = "Automation stopped immediately by user."
            )
        }
    }

    suspend fun executePlan(
        goal: String,
        initialSteps: List<AutomationStep>,
        installedApps: List<InstalledAppInfo>,
        onTorchStateChanged: (Boolean) -> Unit,
        onSaveNote: suspend (title: String, content: String, isTodo: Boolean) -> Unit = { _, _, _ -> }
    ): AutomationRunSummary {
        cancelledByUser = false
        val workingSteps = initialSteps.toMutableList()
        val outputs = mutableListOf<String>()
        var stoppedEarly = false
        var failedStepDesc: String? = null
        var failureReason: String? = null
        var stoppedDueToCancel = false

        _state.value = AutomationExecutionState(
            isRunning = true,
            currentGoal = goal,
            steps = workingSteps.toList(),
            currentStepIndex = 0,
            statusNote = "Starting ${workingSteps.size}-step smart action…"
        )

        try {
            for (index in workingSteps.indices) {
                if (cancelledByUser) {
                    stoppedEarly = true
                    stoppedDueToCancel = true
                    break
                }

                var step = workingSteps[index]

                if (step.requiresConfirmation) {
                    step = step.copy(status = AutomationStepStatus.WAITING_CONFIRMATION)
                    workingSteps[index] = step
                    _state.value = _state.value.copy(
                        steps = workingSteps.toList(),
                        currentStepIndex = index,
                        pendingConfirmationStep = step,
                        statusNote = "Awaiting your confirmation: ${step.description}"
                    )
                    val deferred = CompletableDeferred<Boolean>()
                    confirmationDeferred = deferred
                    val approved = deferred.await()
                    confirmationDeferred = null
                    if (!approved || cancelledByUser) {
                        workingSteps[index] = step.copy(status = AutomationStepStatus.CANCELLED)
                        _state.value = _state.value.copy(
                            steps = workingSteps.toList(),
                            pendingConfirmationStep = null,
                            statusNote = "Cancelled before: ${step.description}."
                        )
                        outputs.add("Cancelled before \"${step.description}\".")
                        stoppedEarly = true
                        stoppedDueToCancel = true
                        break
                    }
                }

                workingSteps[index] = step.copy(status = AutomationStepStatus.RUNNING)
                _state.value = _state.value.copy(
                    steps = workingSteps.toList(),
                    currentStepIndex = index,
                    pendingConfirmationStep = null,
                    statusNote = "Step ${index + 1}/${workingSteps.size}: ${step.description}"
                )

                val outcome = executeSingleStep(
                    step = step,
                    installedApps = installedApps,
                    onTorchStateChanged = onTorchStateChanged,
                    onSaveNote = onSaveNote
                )

                if (outcome.success) {
                    workingSteps[index] = step.copy(status = AutomationStepStatus.COMPLETED)
                    outputs.add(outcome.message)
                    _state.value = _state.value.copy(steps = workingSteps.toList())
                    if (index < workingSteps.lastIndex) {
                        delay(300L)
                    }
                } else {
                    workingSteps[index] = step.copy(status = AutomationStepStatus.FAILED)
                    outputs.add(outcome.message)
                    stoppedEarly = true
                    failedStepDesc = step.description
                    failureReason = outcome.message
                    _state.value = _state.value.copy(
                        steps = workingSteps.toList(),
                        statusNote = outcome.message
                    )
                    break
                }
            }
        } catch (e: CancellationException) {
            stoppedEarly = true
            stoppedDueToCancel = true
            throw e
        } finally {
            val completedCount = workingSteps.count { it.status == AutomationStepStatus.COMPLETED }
            _state.value = _state.value.copy(
                isRunning = false,
                pendingConfirmationStep = null,
                statusNote = when {
                    stoppedDueToCancel -> "Cancelled ($completedCount of ${workingSteps.size} steps completed)."
                    failedStepDesc != null -> "Failed at: $failedStepDesc ($failureReason)"
                    else -> "Completed all ${workingSteps.size} steps."
                }
            )
        }

        val completed = workingSteps.count { it.status == AutomationStepStatus.COMPLETED }
        val skipped = workingSteps.count { it.status == AutomationStepStatus.PENDING }
        return AutomationRunSummary(
            completedSteps = completed,
            totalSteps = workingSteps.size,
            outputMessages = outputs,
            stoppedEarly = stoppedEarly,
            failedStepDescription = failedStepDesc,
            failureReason = failureReason,
            cancelledByUser = stoppedDueToCancel,
            skippedStepsCount = skipped
        )
    }

    private data class StepOutcome(
        val success: Boolean,
        val message: String
    )

    private suspend fun executeSingleStep(
        step: AutomationStep,
        installedApps: List<InstalledAppInfo>,
        onTorchStateChanged: (Boolean) -> Unit,
        onSaveNote: suspend (title: String, content: String, isTodo: Boolean) -> Unit
    ): StepOutcome {
        return when (step.type) {
            AutomationActionType.OPEN_APP -> {
                val query = step.argument
                when (val res = KhizrAppCommandEngine.resolveAppMatch(query, installedApps)) {
                    is AppMatchResolution.ExactMatch -> {
                        KhizrSmartActionsHelper.launchApp(context, res.app.packageName).fold(
                            onSuccess = { StepOutcome(true, "Opened ${res.app.label}.") },
                            onFailure = { err ->
                                StepOutcome(false, "Failed to open ${res.app.label}: ${err.localizedMessage ?: "Launch error"}")
                            }
                        )
                    }
                    is AppMatchResolution.Ambiguous -> {
                        val names = res.candidates.take(3).joinToString(", ") { it.label }
                        StepOutcome(false, "Multiple apps match \"$query\" ($names). Please clarify which app to open.")
                    }
                    is AppMatchResolution.NotFound -> StepOutcome(
                        success = false,
                        message = "Could not find an installed launchable app matching \"$query\"."
                    )
                }
            }

            AutomationActionType.SEARCH_YOUTUBE -> {
                KhizrSmartActionsHelper.openYouTubeSearch(context, step.argument).fold(
                    onSuccess = { StepOutcome(true, "Opened YouTube search for \"${step.argument}\".") },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Unable to search YouTube.") }
                )
            }

            AutomationActionType.SEARCH_MAPS -> {
                KhizrSmartActionsHelper.openMapsLocation(context, step.argument).fold(
                    onSuccess = { StepOutcome(true, "Opened Maps for \"${step.argument}\".") },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Unable to open Maps search.") }
                )
            }

            AutomationActionType.SEARCH_WEB -> {
                KhizrSmartActionsHelper.openWebSearch(context, step.argument).fold(
                    onSuccess = { StepOutcome(true, "Opened web search for \"${step.argument}\".") },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Unable to launch web search.") }
                )
            }

            AutomationActionType.SEARCH_PLAY_STORE -> {
                KhizrSmartActionsHelper.openPlayStoreSearch(context, step.argument).fold(
                    onSuccess = { StepOutcome(true, "Opened Play Store search for \"${step.argument}\".") },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Unable to open Play Store search.") }
                )
            }

            AutomationActionType.SEARCH_MUSIC -> {
                KhizrSmartActionsHelper.openMusicSearch(context, step.argument).fold(
                    onSuccess = { StepOutcome(true, "Opened music search for \"${step.argument}\".") },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Unable to search music.") }
                )
            }

            AutomationActionType.COMPOSE_WHATSAPP -> {
                KhizrSmartActionsHelper.openWhatsAppDraft(context, step.argument).fold(
                    onSuccess = { StepOutcome(true, "Prepared message draft in WhatsApp/Share sheet (tap Send manually).") },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Unable to open WhatsApp message draft.") }
                )
            }

            AutomationActionType.COMPOSE_EMAIL -> {
                val parts = step.argument.split("|", limit = 3)
                val (recipient, subject, body) = when (parts.size) {
                    3 -> Triple(parts[0].trim(), parts[1].trim(), parts[2].trim())
                    2 -> Triple("", parts[0].trim(), parts[1].trim())
                    else -> Triple("", "Message from KHIZR", step.argument.trim())
                }
                KhizrSmartActionsHelper.openEmailDraft(context, recipient, subject, body).fold(
                    onSuccess = { StepOutcome(true, "Opened Email composer with your draft ready to review and send.") },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "No email app found on device.") }
                )
            }

            AutomationActionType.COMPOSE_SMS -> {
                val parts = step.argument.split("|", limit = 2)
                val (number, body) = if (parts.size == 2) {
                    parts[0].trim() to parts[1].trim()
                } else {
                    "" to step.argument.trim()
                }
                KhizrSmartActionsHelper.openSmsDraft(context, number, body).fold(
                    onSuccess = { StepOutcome(true, "Opened Messages app with your SMS draft ready to review and send.") },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "No SMS messaging app found.") }
                )
            }

            AutomationActionType.DIAL_NUMBER_DRAFT -> {
                KhizrSmartActionsHelper.openDialerDraft(context, step.argument).fold(
                    onSuccess = { StepOutcome(true, "Opened Android Dialer pre-filled with ${step.argument}.") },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Unable to open dialer draft.") }
                )
            }

            AutomationActionType.SET_ALARM -> {
                val encoded = step.numericArg ?: 700
                val hour = (encoded / 100).coerceIn(0, 23)
                val minute = (encoded % 100).coerceIn(0, 59)
                val label = step.argument.ifBlank { "KHIZR Alarm" }
                KhizrSmartActionsHelper.setAlarm(context, hour, minute, label).fold(
                    onSuccess = {
                        StepOutcome(
                            true,
                            String.format(java.util.Locale.US, "Opened Clock to set alarm for %02d:%02d (%s).", hour, minute, label)
                        )
                    },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Unable to open Clock alarm.") }
                )
            }

            AutomationActionType.SET_TIMER -> {
                val seconds = (step.numericArg ?: 300).coerceIn(1, 86_400)
                val label = step.argument.ifBlank { "KHIZR Timer" }
                KhizrSmartActionsHelper.setTimer(context, seconds, label).fold(
                    onSuccess = {
                        val mins = seconds / 60
                        val remSec = seconds % 60
                        val durLabel = if (mins > 0 && remSec == 0) "$mins min" else if (mins > 0) "${mins}m ${remSec}s" else "${seconds}s"
                        StepOutcome(true, "Opened Clock to start $durLabel timer ($label).")
                    },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Unable to open Clock timer.") }
                )
            }

            AutomationActionType.ADD_CALENDAR_EVENT -> {
                val title = step.argument.trim().ifBlank { "KHIZR Reminder" }
                KhizrSmartActionsHelper.openCalendarReminder(context, title).fold(
                    onSuccess = { StepOutcome(true, "Opened Calendar to save reminder: \"$title\".") },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Unable to open Calendar app.") }
                )
            }

            AutomationActionType.SAVE_NOTE -> {
                val text = step.argument.trim()
                if (text.isBlank()) {
                    StepOutcome(false, "Please provide some text to save in your note.")
                } else {
                    onSaveNote(text.take(48), text, false)
                    StepOutcome(true, "Saved note locally: \"$text\".")
                }
            }

            AutomationActionType.SAVE_TODO -> {
                val text = step.argument.trim()
                if (text.isBlank()) {
                    StepOutcome(false, "Please provide a task to add to your To-Do list.")
                } else {
                    onSaveNote(text.take(48), text, true)
                    StepOutcome(true, "Added to To-Do list: \"$text\".")
                }
            }

            AutomationActionType.CHECK_DEVICE_STATUS -> {
                val telemetry = KhizrSmartActionsHelper.readDeviceTelemetry(context)
                StepOutcome(true, KhizrSmartActionsHelper.formatSystemHealthSummary(telemetry))
            }

            AutomationActionType.SET_VOLUME -> {
                val arg = step.numericArg ?: 50
                val telemetry = when (arg) {
                    -15 -> KhizrSmartActionsHelper.adjustMediaVolumeByDelta(context, +15)
                    -16 -> KhizrSmartActionsHelper.adjustMediaVolumeByDelta(context, -15)
                    else -> KhizrSmartActionsHelper.setMediaVolumePercent(context, arg)
                }
                StepOutcome(true, "Media volume set to ${telemetry.mediaVolumePercent}%.")
            }

            AutomationActionType.SET_BRIGHTNESS -> {
                val pct = (step.numericArg ?: 50).coerceIn(5, 100)
                KhizrSmartActionsHelper.setSystemBrightnessPercent(context, pct).fold(
                    onSuccess = { t -> StepOutcome(true, "Screen brightness set to ${t.brightnessPercent}%.") },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Modify System Settings permission is required for brightness.") }
                )
            }

            AutomationActionType.SET_DND -> {
                val enable = step.boolArg ?: true
                KhizrSmartActionsHelper.setDoNotDisturbEnabled(context, enable).fold(
                    onSuccess = { StepOutcome(true, if (enable) "Do Not Disturb enabled." else "Do Not Disturb disabled.") },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Allow Do Not Disturb access in Settings first.") }
                )
            }

            AutomationActionType.SET_TORCH -> {
                val enable = step.boolArg ?: true
                KhizrSmartActionsHelper.setTorchEnabled(context, enable).fold(
                    onSuccess = { isOn ->
                        onTorchStateChanged(isOn)
                        StepOutcome(true, if (isOn) "Flashlight turned ON." else "Flashlight turned OFF.")
                    },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Unable to toggle flashlight.") }
                )
            }

            AutomationActionType.OPEN_WIFI_PANEL -> {
                KhizrSmartActionsHelper.openWifiPanel(context).fold(
                    onSuccess = {
                        StepOutcome(true, "Opened Android's Wi-Fi Quick Panel (Android 10+ requires manual toggle inside the system panel).")
                    },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Unable to open Wi-Fi panel.") }
                )
            }

            AutomationActionType.OPEN_BLUETOOTH_SETTINGS -> {
                KhizrSmartActionsHelper.openBluetoothSettings(context).fold(
                    onSuccess = { StepOutcome(true, "Opened Android Bluetooth Settings.") },
                    onFailure = { err -> StepOutcome(false, err.localizedMessage ?: "Unable to open Bluetooth settings.") }
                )
            }
        }
    }
}
