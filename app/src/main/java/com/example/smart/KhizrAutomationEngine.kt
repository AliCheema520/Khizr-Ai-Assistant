package com.example.smart

import android.accessibilityservice.AccessibilityService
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
    val capturedScreenText: String? = null,
    val requestedNotificationSummary: Boolean = false
)

/**
 * Phase 5 sequential automation & device-action executor.
 * Features:
 * - Step-by-step live state tracking for UI progress cards
 * - Explicit user confirmation suspension before sensitive steps
 * - Immediate cancellation via active Job/CompletableDeferred stop hook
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
        onTorchStateChanged: (Boolean) -> Unit
    ): AutomationRunSummary {
        cancelledByUser = false
        val workingSteps = initialSteps.toMutableList()
        val outputs = mutableListOf<String>()
        var capturedScreenText: String? = null
        var requestedNotifSummary = false
        var stoppedEarly = false

        _state.value = AutomationExecutionState(
            isRunning = true,
            currentGoal = goal,
            steps = workingSteps.toList(),
            currentStepIndex = 0,
            statusNote = "Starting ${workingSteps.size}-step assistant task…"
        )

        try {
            for (index in workingSteps.indices) {
                if (cancelledByUser) {
                    stoppedEarly = true
                    break
                }

                var step = workingSteps[index]

                // Safety Confirmation Gate for sensitive steps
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
                            statusNote = "Cancelled before executing sensitive action: ${step.description}."
                        )
                        outputs.add("Stopped before \"${step.description}\" per your cancellation.")
                        stoppedEarly = true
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
                    onTorchStateChanged = onTorchStateChanged
                )

                if (outcome.capturedScreen != null) {
                    capturedScreenText = outcome.capturedScreen
                }
                if (outcome.notifSummaryRequested) {
                    requestedNotifSummary = true
                }

                if (outcome.success) {
                    workingSteps[index] = step.copy(status = AutomationStepStatus.COMPLETED)
                    outputs.add(outcome.message)
                    _state.value = _state.value.copy(steps = workingSteps.toList())

                    // Give launched app time to settle in foreground before subsequent accessibility steps
                    if (step.type == AutomationActionType.OPEN_APP && index < workingSteps.lastIndex) {
                        waitForAppForeground(outcome.launchedPackage)
                    } else if (index < workingSteps.lastIndex) {
                        delay(350L)
                    }
                } else {
                    workingSteps[index] = step.copy(status = AutomationStepStatus.FAILED)
                    outputs.add(outcome.message)
                    stoppedEarly = true
                    _state.value = _state.value.copy(
                        steps = workingSteps.toList(),
                        statusNote = outcome.message
                    )
                    break
                }
            }
        } catch (e: CancellationException) {
            stoppedEarly = true
            throw e
        } finally {
            val completedCount = workingSteps.count { it.status == AutomationStepStatus.COMPLETED }
            _state.value = _state.value.copy(
                isRunning = false,
                pendingConfirmationStep = null,
                statusNote = if (stoppedEarly) {
                    "Finished $completedCount of ${workingSteps.size} steps."
                } else {
                    "Completed all ${workingSteps.size} steps."
                }
            )
        }

        val completed = workingSteps.count { it.status == AutomationStepStatus.COMPLETED }
        return AutomationRunSummary(
            completedSteps = completed,
            totalSteps = workingSteps.size,
            outputMessages = outputs,
            stoppedEarly = stoppedEarly,
            capturedScreenText = capturedScreenText,
            requestedNotificationSummary = requestedNotifSummary
        )
    }

    private suspend fun waitForAppForeground(expectedPackage: String?) {
        val target = expectedPackage?.takeIf { it.isNotBlank() }
        repeat(10) {
            if (cancelledByUser) return
            val currentPkg = KhizrAccessibilityBridge.state.value.activePackage
            if (target != null && currentPkg == target) {
                delay(450L)
                return
            }
            delay(250L)
        }
    }

    private data class StepOutcome(
        val success: Boolean,
        val message: String,
        val launchedPackage: String? = null,
        val capturedScreen: String? = null,
        val notifSummaryRequested: Boolean = false
    )

    private fun executeSingleStep(
        step: AutomationStep,
        installedApps: List<InstalledAppInfo>,
        onTorchStateChanged: (Boolean) -> Unit
    ): StepOutcome {
        return when (step.type) {
            AutomationActionType.OPEN_APP -> {
                val query = step.argument
                when (val res = KhizrAppCommandEngine.resolveAppMatch(query, installedApps)) {
                    is AppMatchResolution.ExactMatch -> {
                        val launched = KhizrSmartActionsHelper.launchApp(context, res.app.packageName)
                        launched.fold(
                            onSuccess = {
                                StepOutcome(
                                    success = true,
                                    message = "Opened ${res.app.label}.",
                                    launchedPackage = res.app.packageName
                                )
                            },
                            onFailure = { err ->
                                StepOutcome(
                                    success = false,
                                    message = "Failed to open ${res.app.label}: ${err.localizedMessage ?: "Launch error"}"
                                )
                            }
                        )
                    }
                    is AppMatchResolution.Ambiguous -> {
                        val names = res.candidates.take(3).joinToString(", ") { it.label }
                        StepOutcome(
                            success = false,
                            message = "Multiple apps match \"$query\" ($names). Please clarify which app to open."
                        )
                    }
                    is AppMatchResolution.NotFound -> StepOutcome(
                        success = false,
                        message = "Could not find an installed launchable app matching \"$query\"."
                    )
                }
            }

            AutomationActionType.SEARCH_IN_APP -> {
                val res = KhizrAccessibilityBridge.executeIfPermitted {
                    it.performInputAndSearch(step.argument, submitSearch = true)
                }
                mapAccessibilityOutcome(res)
            }

            AutomationActionType.SCROLL_DOWN -> {
                val res = KhizrAccessibilityBridge.executeIfPermitted { it.performScroll(forward = true) }
                mapAccessibilityOutcome(res)
            }

            AutomationActionType.SCROLL_UP -> {
                val res = KhizrAccessibilityBridge.executeIfPermitted { it.performScroll(forward = false) }
                mapAccessibilityOutcome(res)
            }

            AutomationActionType.CLICK_TARGET -> {
                val res = KhizrAccessibilityBridge.executeIfPermitted { it.performClickByText(step.argument) }
                mapAccessibilityOutcome(res)
            }

            AutomationActionType.NAVIGATE_BACK -> {
                val res = KhizrAccessibilityBridge.executeIfPermitted {
                    it.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_BACK)
                }
                mapAccessibilityOutcome(res)
            }

            AutomationActionType.NAVIGATE_HOME -> {
                val res = KhizrAccessibilityBridge.executeIfPermitted {
                    it.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_HOME)
                }
                mapAccessibilityOutcome(res)
            }

            AutomationActionType.NAVIGATE_RECENTS -> {
                val res = KhizrAccessibilityBridge.executeIfPermitted {
                    it.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_RECENTS)
                }
                mapAccessibilityOutcome(res)
            }

            AutomationActionType.READ_SCREEN -> {
                when (val res = KhizrAccessibilityBridge.executeIfPermitted { it.readVisibleScreenSummary() }) {
                    is AccessibilityActionResult.Success -> StepOutcome(
                        success = true,
                        message = "Captured visible non-sensitive screen content.",
                        capturedScreen = res.detail
                    )
                    is AccessibilityActionResult.BlockedProtectedWindow -> StepOutcome(
                        success = false,
                        message = res.reason
                    )
                    is AccessibilityActionResult.Failure -> StepOutcome(
                        success = false,
                        message = res.reason
                    )
                }
            }

            AutomationActionType.READ_NOTIFICATIONS -> StepOutcome(
                success = true,
                message = "Checked notification access.",
                notifSummaryRequested = true
            )

            AutomationActionType.SET_VOLUME -> {
                val arg = step.numericArg ?: 50
                val telemetry = when (arg) {
                    -15 -> KhizrSmartActionsHelper.adjustMediaVolumeByDelta(context, +15)
                    -16 -> KhizrSmartActionsHelper.adjustMediaVolumeByDelta(context, -15)
                    else -> KhizrSmartActionsHelper.setMediaVolumePercent(context, arg)
                }
                StepOutcome(
                    success = true,
                    message = "Media volume set to ${telemetry.mediaVolumePercent}%."
                )
            }

            AutomationActionType.SET_BRIGHTNESS -> {
                val pct = (step.numericArg ?: 50).coerceIn(5, 100)
                val res = KhizrSmartActionsHelper.setSystemBrightnessPercent(context, pct)
                res.fold(
                    onSuccess = { t ->
                        StepOutcome(true, "Screen brightness set to ${t.brightnessPercent}%.")
                    },
                    onFailure = { err ->
                        StepOutcome(false, err.localizedMessage ?: "Modify System Settings permission is required for brightness.")
                    }
                )
            }

            AutomationActionType.SET_DND -> {
                val enable = step.boolArg ?: true
                val res = KhizrSmartActionsHelper.setDoNotDisturbEnabled(context, enable)
                res.fold(
                    onSuccess = {
                        StepOutcome(
                            true,
                            if (enable) "Do Not Disturb enabled." else "Do Not Disturb disabled."
                        )
                    },
                    onFailure = { err ->
                        StepOutcome(false, err.localizedMessage ?: "Allow Do Not Disturb access in Settings first.")
                    }
                )
            }

            AutomationActionType.SET_TORCH -> {
                val enable = step.boolArg ?: true
                val res = KhizrSmartActionsHelper.setTorchEnabled(context, enable)
                res.fold(
                    onSuccess = { isOn ->
                        onTorchStateChanged(isOn)
                        StepOutcome(true, if (isOn) "Flashlight turned ON." else "Flashlight turned OFF.")
                    },
                    onFailure = { err ->
                        StepOutcome(false, err.localizedMessage ?: "Unable to toggle flashlight.")
                    }
                )
            }

            AutomationActionType.OPEN_WIFI_PANEL -> {
                val res = KhizrSmartActionsHelper.openWifiPanel(context)
                res.fold(
                    onSuccess = {
                        StepOutcome(
                            true,
                            "Opened Android's Wi-Fi Quick Panel (Android 10+ requires manual toggle inside the system panel)."
                        )
                    },
                    onFailure = { err ->
                        StepOutcome(false, err.localizedMessage ?: "Unable to open Wi-Fi panel.")
                    }
                )
            }

            AutomationActionType.OPEN_BLUETOOTH_SETTINGS -> {
                val res = KhizrSmartActionsHelper.openBluetoothSettings(context)
                res.fold(
                    onSuccess = {
                        StepOutcome(true, "Opened Android Bluetooth Settings.")
                    },
                    onFailure = { err ->
                        StepOutcome(false, err.localizedMessage ?: "Unable to open Bluetooth settings.")
                    }
                )
            }
        }
    }

    private fun mapAccessibilityOutcome(result: AccessibilityActionResult): StepOutcome {
        return when (result) {
            is AccessibilityActionResult.Success -> StepOutcome(true, result.detail)
            is AccessibilityActionResult.BlockedProtectedWindow -> StepOutcome(false, result.reason)
            is AccessibilityActionResult.Failure -> StepOutcome(false, result.reason)
        }
    }
}
