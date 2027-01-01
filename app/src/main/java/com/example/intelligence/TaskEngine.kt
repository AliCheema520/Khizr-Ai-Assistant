package com.example.intelligence

import com.example.data.local.KhizrNotesRepository
import com.example.smart.AutomationExecutionState
import com.example.smart.AutomationRunSummary
import com.example.smart.AutomationStep
import com.example.smart.AutomationStepOutcome
import com.example.smart.AutomationTaskRecord
import com.example.smart.ContactResolution
import com.example.smart.InstalledAppInfo
import com.example.smart.KhizrAutomationEngine
import com.example.smart.PendingContactDisambiguation
import kotlinx.coroutines.flow.StateFlow

/**
 * Phase 2 — Task Engine:
 * Coordinates multi-step automation plans, reminder/to-do persistence, live step progress,
 * task execution history, contact/notification/screen/weather delegates, explicit confirmations,
 * and security audit logging.
 */
class TaskEngine(
    private val automationEngine: KhizrAutomationEngine,
    private val notesRepository: KhizrNotesRepository,
    private val securityEngine: SecurityEngine
) {
    val executionState: StateFlow<AutomationExecutionState> = automationEngine.state
    val taskHistory: StateFlow<List<AutomationTaskRecord>> = automationEngine.taskHistory

    suspend fun executeTaskPlan(
        goal: String,
        steps: List<AutomationStep>,
        installedApps: List<InstalledAppInfo>,
        ownerUid: String = "",
        onTorchStateChanged: (Boolean) -> Unit,
        onResolveContact: ((String) -> ContactResolution)? = null,
        onAmbiguousContact: suspend (PendingContactDisambiguation) -> Unit = {},
        onConfirmationPromptReady: (AutomationStep) -> Unit = {},
        onReadLatestMessage: (suspend (filter: String) -> AutomationStepOutcome)? = null,
        onUnderstandScreen: (suspend (question: String) -> AutomationStepOutcome)? = null,
        onWeatherQuery: (suspend (rawQuery: String) -> AutomationStepOutcome)? = null,
        onWeatherCompare: (suspend (firstCity: String, secondCity: String) -> AutomationStepOutcome)? = null,
        continueOnStepError: Boolean = true,
        maxTransientRetries: Int = 1
    ): AutomationRunSummary {
        val guardedSteps = steps.map { step ->
            if (securityEngine.requiresConfirmation(step.type)) {
                step.copy(requiresConfirmation = true)
            } else {
                step
            }
        }

        val summary = automationEngine.executePlan(
            goal = goal,
            initialSteps = guardedSteps,
            installedApps = installedApps,
            onTorchStateChanged = onTorchStateChanged,
            onSaveNote = { title, content, isTodo ->
                notesRepository.addNote(title, content, isTodo, ownerUid = ownerUid)
            },
            onResolveContact = onResolveContact ?: { com.example.smart.ContactResolution.PermissionMissing },
            onAmbiguousContact = onAmbiguousContact,
            onConfirmationPromptReady = onConfirmationPromptReady,
            onReadLatestMessage = onReadLatestMessage ?: {
                AutomationStepOutcome(false, "Notification reader handler unavailable.")
            },
            onUnderstandScreen = onUnderstandScreen ?: {
                AutomationStepOutcome(false, "Screen understanding requires Screen Sharing permission.")
            },
            onWeatherQuery = onWeatherQuery ?: {
                AutomationStepOutcome(false, "Weather query handler unavailable.")
            },
            onWeatherCompare = onWeatherCompare ?: { _, _ ->
                AutomationStepOutcome(false, "Weather comparison handler unavailable.")
            },
            continueOnStepError = continueOnStepError,
            maxTransientRetries = maxTransientRetries
        )

        securityEngine.recordAction(
            category = "TASK_PLAN",
            actionName = goal.take(64),
            outcome = when {
                summary.pausedForDisambiguation -> SecurityActionOutcome.AWAITING_CONFIRMATION
                summary.cancelledByUser -> SecurityActionOutcome.REJECTED_BY_USER
                summary.stoppedEarly || (summary.completedSteps == 0 && summary.failedStepErrors.isNotEmpty()) ->
                    SecurityActionOutcome.FAILED
                else -> SecurityActionOutcome.EXECUTED
            },
            detail = "Completed ${summary.completedSteps}/${summary.totalSteps} step(s)" +
                if (summary.failedStepErrors.isNotEmpty()) " (${summary.failedStepErrors.size} failed)" else ""
        )
        return summary
    }

    suspend fun addReminderOrTodo(
        title: String,
        content: String,
        isTodo: Boolean,
        ownerUid: String = ""
    ) {
        notesRepository.addNote(title = title, content = content, isTodo = isTodo, ownerUid = ownerUid)
        securityEngine.recordAction(
            category = "TASK_MEMORY",
            actionName = if (isTodo) "SAVE_TODO" else "SAVE_NOTE",
            outcome = SecurityActionOutcome.EXECUTED,
            detail = title.ifBlank { content.take(48) }
        )
    }

    fun resolveConfirmation(approved: Boolean) {
        val pending = automationEngine.state.value.pendingConfirmationStep
        if (pending != null) {
            securityEngine.recordAction(
                category = "CONFIRMATION",
                actionName = pending.type.name,
                outcome = if (approved) SecurityActionOutcome.EXECUTED else SecurityActionOutcome.REJECTED_BY_USER,
                detail = pending.description
            )
        }
        automationEngine.resolveConfirmation(approved)
    }

    fun pauseActivePlan() {
        automationEngine.pause()
        securityEngine.recordAction(
            category = "TASK_PLAN",
            actionName = "PAUSE_PLAN",
            outcome = SecurityActionOutcome.AWAITING_CONFIRMATION,
            detail = "User paused active multi-action plan"
        )
    }

    fun resumeActivePlan() {
        automationEngine.resume()
        securityEngine.recordAction(
            category = "TASK_PLAN",
            actionName = "RESUME_PLAN",
            outcome = SecurityActionOutcome.EXECUTED,
            detail = "User resumed paused multi-action plan"
        )
    }

    fun stopImmediately() {
        automationEngine.cancelImmediately()
        securityEngine.recordAction(
            category = "TASK_PLAN",
            actionName = "STOP_IMMEDIATELY",
            outcome = SecurityActionOutcome.REJECTED_BY_USER,
            detail = "User cancelled active automation plan"
        )
    }
}
