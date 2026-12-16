package com.example.intelligence

import com.example.data.local.KhizrNotesRepository
import com.example.smart.AutomationExecutionState
import com.example.smart.AutomationRunSummary
import com.example.smart.AutomationStep
import com.example.smart.InstalledAppInfo
import com.example.smart.KhizrAutomationEngine
import kotlinx.coroutines.flow.StateFlow

/**
 * Phase 2 — Task Engine:
 * Coordinates multi-step automation plans, reminder/to-do persistence, live step progress,
 * explicit user confirmations, and security audit logging.
 */
class TaskEngine(
    private val automationEngine: KhizrAutomationEngine,
    private val notesRepository: KhizrNotesRepository,
    private val securityEngine: SecurityEngine
) {
    val executionState: StateFlow<AutomationExecutionState> = automationEngine.state

    suspend fun executeTaskPlan(
        goal: String,
        steps: List<AutomationStep>,
        installedApps: List<InstalledAppInfo>,
        ownerUid: String = "",
        onTorchStateChanged: (Boolean) -> Unit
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
            }
        )

        securityEngine.recordAction(
            category = "TASK_PLAN",
            actionName = goal.take(64),
            outcome = if (summary.stoppedEarly) SecurityActionOutcome.FAILED else SecurityActionOutcome.EXECUTED,
            detail = "Completed ${summary.completedSteps}/${summary.totalSteps} step(s)"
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
