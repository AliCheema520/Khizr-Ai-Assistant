package com.example.smart

import android.content.Context
import com.example.voice.KhizrNotificationReaderService
import com.example.voice.KhizrNotificationStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AutomationRunSummary(
    val completedSteps: Int,
    val totalSteps: Int,
    val outputMessages: List<String>,
    val stoppedEarly: Boolean,
    val failedStepDescription: String? = null,
    val failureReason: String? = null,
    val cancelledByUser: Boolean = false,
    val pausedForDisambiguation: Boolean = false,
    val skippedStepsCount: Int = 0,
    val failedStepErrors: List<String> = emptyList(),
    val retriedStepsCount: Int = 0
)

data class AutomationStepOutcome(
    val success: Boolean,
    val message: String,
    val pausedForDisambiguation: Boolean = false
)

/**
 * Sequential Intent-based Smart Automation, Contact/Notification/Screen/Weather & Task Manager engine.
 * Features:
 * - Step-by-step live state tracking for UI Task Manager cards & history
 * - Pause / Resume controls between steps with deadlock-safe cancellation
 * - Error recovery: safe retries for transient read-only failures & continue-on-error for multi-step routines
 * - Pre-confirmation contact resolution & disambiguation
 * - Explicit user confirmation suspension before dialer/messaging actions
 * - Immediate cancellation via Stop button
 */
class KhizrAutomationEngine(
    private val context: Context
) {
    private val _state = MutableStateFlow(AutomationExecutionState())
    val state: StateFlow<AutomationExecutionState> = _state.asStateFlow()

    private val _taskHistory = MutableStateFlow<List<AutomationTaskRecord>>(emptyList())
    val taskHistory: StateFlow<List<AutomationTaskRecord>> = _taskHistory.asStateFlow()

    @Volatile
    private var confirmationDeferred: CompletableDeferred<Boolean>? = null

    @Volatile
    private var resumeDeferred: CompletableDeferred<Unit>? = null

    @Volatile
    private var pauseRequested: Boolean = false

    @Volatile
    private var cancelledByUser: Boolean = false

    fun resolveConfirmation(approved: Boolean) {
        confirmationDeferred?.complete(approved)
    }

    fun isPaused(): Boolean = _state.value.isPaused

    fun pause() {
        val cur = _state.value
        if (!cur.isRunning || cur.isPaused || cancelledByUser) return
        pauseRequested = true
        val stepLabel = (cur.currentStepIndex + 1).coerceAtLeast(1)
        val total = cur.steps.size.coerceAtLeast(1)
        _state.value = cur.copy(
            isPaused = true,
            statusNote = "Paused at step $stepLabel/$total — tap Resume to continue or Stop to cancel."
        )
    }

    fun resume() {
        pauseRequested = false
        val cur = _state.value
        if (!cur.isPaused) {
            resumeDeferred?.complete(Unit)
            return
        }
        val restoredSteps = cur.steps.map { step ->
            if (step.status == AutomationStepStatus.PAUSED) {
                step.copy(status = AutomationStepStatus.PENDING)
            } else {
                step
            }
        }
        _state.value = cur.copy(
            isPaused = false,
            steps = restoredSteps,
            statusNote = "Resuming multi-action task…"
        )
        resumeDeferred?.complete(Unit)
    }

    fun cancelImmediately() {
        cancelledByUser = true
        pauseRequested = false
        confirmationDeferred?.complete(false)
        resumeDeferred?.complete(Unit)
        val cur = _state.value
        if (cur.isRunning || cur.isPaused || cur.pendingConfirmationStep != null) {
            val updatedSteps = cur.steps.map { step ->
                if (step.status == AutomationStepStatus.RUNNING ||
                    step.status == AutomationStepStatus.PAUSED ||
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
                isPaused = false,
                steps = updatedSteps,
                pendingConfirmationStep = null,
                statusNote = "Automation stopped immediately by user."
            )
        }
    }

    private suspend fun awaitIfPaused(workingSteps: MutableList<AutomationStep>, nextIndex: Int) {
        while (pauseRequested && !cancelledByUser) {
            if (nextIndex in workingSteps.indices && workingSteps[nextIndex].status == AutomationStepStatus.PENDING) {
                workingSteps[nextIndex] = workingSteps[nextIndex].copy(status = AutomationStepStatus.PAUSED)
            }
            _state.value = _state.value.copy(
                isPaused = true,
                steps = workingSteps.toList(),
                currentStepIndex = nextIndex.coerceIn(0, (workingSteps.size - 1).coerceAtLeast(0)),
                statusNote = "Paused at step ${nextIndex + 1}/${workingSteps.size} — tap Resume to continue or Stop to cancel."
            )
            val deferred = CompletableDeferred<Unit>()
            resumeDeferred = deferred
            if (!pauseRequested || cancelledByUser) {
                resumeDeferred = null
                break
            }
            deferred.await()
            resumeDeferred = null
        }
        if (cancelledByUser) {
            for (i in workingSteps.indices) {
                if (workingSteps[i].status in setOf(
                        AutomationStepStatus.PENDING,
                        AutomationStepStatus.PAUSED,
                        AutomationStepStatus.RUNNING,
                        AutomationStepStatus.WAITING_CONFIRMATION
                    )
                ) {
                    workingSteps[i] = workingSteps[i].copy(status = AutomationStepStatus.CANCELLED)
                }
            }
            return
        }
        if (nextIndex in workingSteps.indices && workingSteps[nextIndex].status == AutomationStepStatus.PAUSED) {
            workingSteps[nextIndex] = workingSteps[nextIndex].copy(status = AutomationStepStatus.PENDING)
            _state.value = _state.value.copy(isPaused = false, steps = workingSteps.toList())
        }
    }

    suspend fun executePlan(
        goal: String,
        initialSteps: List<AutomationStep>,
        installedApps: List<InstalledAppInfo>,
        onTorchStateChanged: (Boolean) -> Unit,
        onSaveNote: suspend (title: String, content: String, isTodo: Boolean) -> Unit = { _, _, _ -> },
        onResolveContact: (String) -> ContactResolution = { KhizrContactResolver.lookupAndResolve(context, it) },
        onAmbiguousContact: suspend (PendingContactDisambiguation) -> Unit = {},
        onConfirmationPromptReady: (AutomationStep) -> Unit = {},
        onReadLatestMessage: suspend (filter: String) -> AutomationStepOutcome = { filter ->
            defaultReadLatestMessage(filter)
        },
        onUnderstandScreen: suspend (question: String) -> AutomationStepOutcome = {
            AutomationStepOutcome(false, "Live screen understanding requires active Screen Sharing permission.")
        },
        onWeatherQuery: suspend (rawQuery: String) -> AutomationStepOutcome = {
            AutomationStepOutcome(false, "Weather service is not connected in this context.")
        },
        onWeatherCompare: suspend (firstCity: String, secondCity: String) -> AutomationStepOutcome = { _, _ ->
            AutomationStepOutcome(false, "Weather comparison service is not connected in this context.")
        },
        continueOnStepError: Boolean = true,
        maxTransientRetries: Int = 1
    ): AutomationRunSummary {
        cancelledByUser = false
        pauseRequested = false
        val workingSteps = initialSteps.toMutableList()
        val outputs = mutableListOf<String>()
        val failedStepErrors = mutableListOf<String>()
        var stoppedEarly = false
        var failedStepDesc: String? = null
        var failureReason: String? = null
        var stoppedDueToCancel = false
        var pausedForDisambig = false
        var retriedStepsCount = 0

        _state.value = AutomationExecutionState(
            isRunning = true,
            isPaused = false,
            currentGoal = goal,
            steps = workingSteps.toList(),
            currentStepIndex = 0,
            statusNote = "Starting ${workingSteps.size}-step smart action…"
        )

        try {
            for (index in workingSteps.indices) {
                awaitIfPaused(workingSteps, index)
                if (cancelledByUser) {
                    stoppedEarly = true
                    stoppedDueToCancel = true
                    break
                }

                var step = workingSteps[index]

                // Pre-confirmation resolution so confirmation dialogs display exact contact + number or reply channel
                if (step.type == AutomationActionType.CALL_CONTACT ||
                    step.type == AutomationActionType.PREPARE_CONTACT_REPLY
                ) {
                    val prep = prepareContactSensitiveStep(
                        step = step,
                        remainingSteps = workingSteps.drop(index + 1),
                        goal = goal,
                        onResolveContact = onResolveContact,
                        onAmbiguousContact = onAmbiguousContact
                    )
                    if (prep.pausedForDisambiguation) {
                        workingSteps[index] = step.copy(status = AutomationStepStatus.WAITING_CONFIRMATION)
                        outputs.add(prep.message)
                        pausedForDisambig = true
                        stoppedEarly = true
                        _state.value = _state.value.copy(
                            steps = workingSteps.toList(),
                            currentStepIndex = index,
                            statusNote = prep.message
                        )
                        break
                    }
                    if (!prep.success) {
                        workingSteps[index] = step.copy(status = AutomationStepStatus.FAILED)
                        outputs.add(prep.message)
                        failedStepErrors.add("${step.description}: ${prep.message}")
                        stoppedEarly = true
                        failedStepDesc = step.description
                        failureReason = prep.message
                        _state.value = _state.value.copy(
                            steps = workingSteps.toList(),
                            currentStepIndex = index,
                            statusNote = prep.message
                        )
                        break
                    }
                    if (prep.updatedStep != null) {
                        step = prep.updatedStep
                        workingSteps[index] = step
                    }
                }

                if (step.requiresConfirmation) {
                    step = step.copy(status = AutomationStepStatus.WAITING_CONFIRMATION)
                    workingSteps[index] = step
                    _state.value = _state.value.copy(
                        steps = workingSteps.toList(),
                        currentStepIndex = index,
                        pendingConfirmationStep = step,
                        statusNote = "Awaiting your confirmation: ${step.description}"
                    )
                    onConfirmationPromptReady(step)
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

                var outcome = executeSingleStep(
                    step = step,
                    remainingSteps = workingSteps.drop(index + 1),
                    goal = goal,
                    installedApps = installedApps,
                    onTorchStateChanged = onTorchStateChanged,
                    onSaveNote = onSaveNote,
                    onResolveContact = onResolveContact,
                    onAmbiguousContact = onAmbiguousContact,
                    onReadLatestMessage = onReadLatestMessage,
                    onUnderstandScreen = onUnderstandScreen,
                    onWeatherQuery = onWeatherQuery,
                    onWeatherCompare = onWeatherCompare
                )

                var attempt = 0
                while (!outcome.success &&
                    !outcome.pausedForDisambiguation &&
                    !cancelledByUser &&
                    attempt < maxTransientRetries &&
                    isRetryableTransientFailure(step, outcome.message)
                ) {
                    attempt++
                    retriedStepsCount++
                    _state.value = _state.value.copy(
                        statusNote = "Retrying step ${index + 1}/${workingSteps.size}: ${step.description}…"
                    )
                    delay(180L)
                    if (cancelledByUser) break
                    outcome = executeSingleStep(
                        step = step,
                        remainingSteps = workingSteps.drop(index + 1),
                        goal = goal,
                        installedApps = installedApps,
                        onTorchStateChanged = onTorchStateChanged,
                        onSaveNote = onSaveNote,
                        onResolveContact = onResolveContact,
                        onAmbiguousContact = onAmbiguousContact,
                        onReadLatestMessage = onReadLatestMessage,
                        onUnderstandScreen = onUnderstandScreen,
                        onWeatherQuery = onWeatherQuery,
                        onWeatherCompare = onWeatherCompare
                    )
                }

                if (cancelledByUser) {
                    stoppedEarly = true
                    stoppedDueToCancel = true
                    break
                }

                if (outcome.pausedForDisambiguation) {
                    workingSteps[index] = step.copy(status = AutomationStepStatus.WAITING_CONFIRMATION)
                    outputs.add(outcome.message)
                    pausedForDisambig = true
                    stoppedEarly = true
                    _state.value = _state.value.copy(
                        steps = workingSteps.toList(),
                        currentStepIndex = index,
                        statusNote = outcome.message
                    )
                    break
                } else if (outcome.success) {
                    workingSteps[index] = step.copy(status = AutomationStepStatus.COMPLETED)
                    outputs.add(outcome.message)
                    _state.value = _state.value.copy(steps = workingSteps.toList())
                    if (index < workingSteps.lastIndex) {
                        delay(260L)
                    }
                } else {
                    workingSteps[index] = step.copy(status = AutomationStepStatus.FAILED)
                    outputs.add(outcome.message)
                    failedStepErrors.add("${step.description}: ${outcome.message}")
                    if (failedStepDesc == null) {
                        failedStepDesc = step.description
                        failureReason = outcome.message
                    }
                    val canContinue = continueOnStepError &&
                        index < workingSteps.lastIndex &&
                        canRecoverAndContinueAfter(step)
                    _state.value = _state.value.copy(
                        steps = workingSteps.toList(),
                        statusNote = if (canContinue) {
                            "Step ${index + 1} failed (${outcome.message}) — continuing remaining steps."
                        } else {
                            outcome.message
                        }
                    )
                    if (!canContinue) {
                        stoppedEarly = true
                        break
                    }
                    delay(200L)
                }
            }
        } catch (e: CancellationException) {
            stoppedEarly = true
            stoppedDueToCancel = true
            throw e
        } finally {
            pauseRequested = false
            resumeDeferred = null
            if (stoppedDueToCancel || cancelledByUser) {
                for (i in workingSteps.indices) {
                    if (workingSteps[i].status in setOf(
                            AutomationStepStatus.PENDING,
                            AutomationStepStatus.PAUSED,
                            AutomationStepStatus.RUNNING,
                            AutomationStepStatus.WAITING_CONFIRMATION
                        )
                    ) {
                        workingSteps[i] = workingSteps[i].copy(status = AutomationStepStatus.CANCELLED)
                    }
                }
            }
            val completedCount = workingSteps.count { it.status == AutomationStepStatus.COMPLETED }
            val failedCount = workingSteps.count { it.status == AutomationStepStatus.FAILED }
            val skippedCount = workingSteps.count {
                it.status == AutomationStepStatus.PENDING || it.status == AutomationStepStatus.SKIPPED
            }
            val statusLabel = when {
                pausedForDisambig -> "Waiting for contact selection ($completedCount/${workingSteps.size})"
                stoppedDueToCancel -> "Cancelled ($completedCount/${workingSteps.size} completed)"
                failedCount > 0 && completedCount > 0 && !stoppedEarly ->
                    "Completed with errors ($completedCount/${workingSteps.size})"
                failedCount > 0 -> "Failed at step"
                else -> "Completed (${workingSteps.size}/${workingSteps.size})"
            }
            _state.value = _state.value.copy(
                isRunning = false,
                isPaused = false,
                pendingConfirmationStep = null,
                statusNote = when {
                    pausedForDisambig -> outputs.lastOrNull() ?: "Select which contact to continue."
                    stoppedDueToCancel -> "Cancelled ($completedCount of ${workingSteps.size} steps completed)."
                    failedCount > 0 && completedCount > 0 && !stoppedEarly ->
                        "Finished $completedCount of ${workingSteps.size} steps ($failedCount failed)."
                    failedStepDesc != null -> "Failed at: $failedStepDesc ($failureReason)"
                    else -> "Completed all ${workingSteps.size} steps."
                }
            )
            val record = AutomationTaskRecord(
                id = System.nanoTime(),
                goal = goal.ifBlank { workingSteps.firstOrNull()?.description ?: "Smart Action" },
                steps = workingSteps.toList(),
                completedSteps = completedCount,
                totalSteps = workingSteps.size,
                statusLabel = statusLabel,
                errorReason = failureReason,
                timestampMillis = System.currentTimeMillis(),
                failedSteps = failedCount,
                skippedSteps = skippedCount
            )
            _taskHistory.value = (listOf(record) + _taskHistory.value).take(15)
        }

        val completed = workingSteps.count { it.status == AutomationStepStatus.COMPLETED }
        val skipped = workingSteps.count {
            it.status == AutomationStepStatus.PENDING || it.status == AutomationStepStatus.SKIPPED
        }
        return AutomationRunSummary(
            completedSteps = completed,
            totalSteps = workingSteps.size,
            outputMessages = outputs,
            stoppedEarly = stoppedEarly,
            failedStepDescription = failedStepDesc,
            failureReason = failureReason,
            cancelledByUser = stoppedDueToCancel,
            pausedForDisambiguation = pausedForDisambig,
            skippedStepsCount = skipped,
            failedStepErrors = failedStepErrors,
            retriedStepsCount = retriedStepsCount
        )
    }

    internal companion object {
        private val RETRYABLE_STEP_TYPES = setOf(
            AutomationActionType.WEATHER_QUERY,
            AutomationActionType.WEATHER_COMPARE,
            AutomationActionType.UNDERSTAND_SCREEN,
            AutomationActionType.READ_LATEST_MESSAGE,
            AutomationActionType.CHECK_DEVICE_STATUS
        )

        private val NON_RETRYABLE_ERROR_MARKERS = listOf(
            "permission", "disabled", "not active", "not found", "missing",
            "allow ", "enable ", "offline", "not connected", "unavailable"
        )

        private val NON_RECOVERABLE_BLOCKING_TYPES = setOf(
            AutomationActionType.CALL_CONTACT,
            AutomationActionType.PREPARE_CONTACT_REPLY
        )

        fun isRetryableTransientFailure(step: AutomationStep, errorMessage: String): Boolean {
            if (step.type !in RETRYABLE_STEP_TYPES || step.requiresConfirmation) return false
            val lower = errorMessage.lowercase(Locale.ROOT)
            return NON_RETRYABLE_ERROR_MARKERS.none { lower.contains(it) }
        }

        fun canRecoverAndContinueAfter(step: AutomationStep): Boolean {
            return step.type !in NON_RECOVERABLE_BLOCKING_TYPES
        }
    }

    private data class PreparedStepResult(
        val success: Boolean,
        val pausedForDisambiguation: Boolean = false,
        val message: String = "",
        val updatedStep: AutomationStep? = null
    )

    private suspend fun prepareContactSensitiveStep(
        step: AutomationStep,
        remainingSteps: List<AutomationStep>,
        goal: String,
        onResolveContact: (String) -> ContactResolution,
        onAmbiguousContact: suspend (PendingContactDisambiguation) -> Unit
    ): PreparedStepResult {
        if (step.type == AutomationActionType.CALL_CONTACT) {
            val raw = step.argument.trim()
            if (raw.contains("|")) {
                return PreparedStepResult(success = true, updatedStep = step)
            }
            if (raw.count { it.isDigit() } >= 4 && raw.none { it.isLetter() }) {
                return PreparedStepResult(
                    success = true,
                    updatedStep = step.copy(
                        description = "Open Android Dialer for $raw",
                        argument = "$raw|$raw"
                    )
                )
            }
            return when (val res = onResolveContact(raw)) {
                is ContactResolution.ExactMatch -> {
                    val c = res.contact
                    PreparedStepResult(
                        success = true,
                        updatedStep = step.copy(
                            description = "Call ${c.displayName} (${c.phoneNumber}) via Android Dialer",
                            argument = "${c.displayName}|${c.phoneNumber}"
                        )
                    )
                }
                is ContactResolution.Ambiguous -> {
                    onAmbiguousContact(
                        PendingContactDisambiguation(
                            query = raw,
                            candidates = res.candidates,
                            purpose = ContactDisambiguationPurpose.CALL_CONTACT,
                            remainingSteps = remainingSteps,
                            originalGoal = goal
                        )
                    )
                    PreparedStepResult(
                        success = false,
                        pausedForDisambiguation = true,
                        message = "Multiple contacts match \"$raw\": ${res.candidates.mapIndexed { i, c -> "${i + 1}. ${c.displayName} (${c.phoneNumber})" }.joinToString(", ")}. Please choose one."
                    )
                }
                is ContactResolution.NotFound -> PreparedStepResult(
                    success = false,
                    message = "Could not find a contact matching \"$raw\"."
                )
                is ContactResolution.PermissionMissing -> PreparedStepResult(
                    success = false,
                    message = "Contacts permission is needed to find \"$raw\". Please allow Contacts access when prompted or in Privacy & Security."
                )
            }
        }

        // PREPARE_CONTACT_REPLY
        val rawArg = step.argument
        if (rawArg.startsWith("NOTIF|") || rawArg.startsWith("WA|")) {
            return PreparedStepResult(success = true, updatedStep = step)
        }
        val recipientQuery = rawArg.substringBefore("|", "").trim()
        val body = rawArg.substringAfter("|", "").trim()
        if (body.isBlank()) {
            return PreparedStepResult(
                success = false,
                message = "Please specify the reply message text before drafting a reply."
            )
        }

        val matchingNotif = KhizrNotificationStore.findLatestMessage(
            senderFilter = recipientQuery.takeIf { it.isNotBlank() }
        )
        if (matchingNotif != null && matchingNotif.hasDirectReply && !matchingNotif.isHiddenOrSummaryOnly) {
            return PreparedStepResult(
                success = true,
                updatedStep = step.copy(
                    description = "Reply via ${matchingNotif.appLabel} to ${matchingNotif.senderTitle}: \"$body\"",
                    argument = "NOTIF|${matchingNotif.key}|${matchingNotif.senderTitle}|$body"
                )
            )
        }

        if (recipientQuery.isBlank()) {
            return PreparedStepResult(
                success = false,
                message = if (!KhizrNotificationReaderService.isListenerEnabled(context)) {
                    "Enable Notification Reader access or tell me the contact name (for example: \"Ali ko reply likho: ...\")."
                } else {
                    "No recent replyable notification was found. Specify the contact name to draft on WhatsApp."
                }
            )
        }

        return when (val res = onResolveContact(recipientQuery)) {
            is ContactResolution.ExactMatch -> {
                val c = res.contact
                PreparedStepResult(
                    success = true,
                    updatedStep = step.copy(
                        description = "Prepare WhatsApp reply to ${c.displayName} (${c.phoneNumber}): \"$body\"",
                        argument = "WA|${c.displayName}|${c.phoneNumber}|$body"
                    )
                )
            }
            is ContactResolution.Ambiguous -> {
                onAmbiguousContact(
                    PendingContactDisambiguation(
                        query = recipientQuery,
                        candidates = res.candidates,
                        purpose = ContactDisambiguationPurpose.PREPARE_WHATSAPP_REPLY,
                        draftMessage = body,
                        remainingSteps = remainingSteps,
                        originalGoal = goal
                    )
                )
                PreparedStepResult(
                    success = false,
                    pausedForDisambiguation = true,
                    message = "Multiple contacts match \"$recipientQuery\": ${res.candidates.mapIndexed { i, c -> "${i + 1}. ${c.displayName} (${c.phoneNumber})" }.joinToString(", ")}. Please choose who should receive the reply."
                )
            }
            is ContactResolution.NotFound -> PreparedStepResult(
                success = false,
                message = "Could not find contact or recent replyable notification matching \"$recipientQuery\"."
            )
            is ContactResolution.PermissionMissing -> PreparedStepResult(
                success = false,
                message = "Contacts permission (or an active replyable notification) is needed to reply to \"$recipientQuery\"."
            )
        }
    }

    private suspend fun executeSingleStep(
        step: AutomationStep,
        remainingSteps: List<AutomationStep>,
        goal: String,
        installedApps: List<InstalledAppInfo>,
        onTorchStateChanged: (Boolean) -> Unit,
        onSaveNote: suspend (title: String, content: String, isTodo: Boolean) -> Unit,
        onResolveContact: (String) -> ContactResolution,
        onAmbiguousContact: suspend (PendingContactDisambiguation) -> Unit,
        onReadLatestMessage: suspend (filter: String) -> AutomationStepOutcome,
        onUnderstandScreen: suspend (question: String) -> AutomationStepOutcome,
        onWeatherQuery: suspend (rawQuery: String) -> AutomationStepOutcome,
        onWeatherCompare: suspend (firstCity: String, secondCity: String) -> AutomationStepOutcome
    ): AutomationStepOutcome {
        return when (step.type) {
            AutomationActionType.OPEN_APP -> {
                val query = step.argument
                when (val res = KhizrAppCommandEngine.resolveAppMatch(query, installedApps)) {
                    is AppMatchResolution.ExactMatch -> {
                        KhizrSmartActionsHelper.launchApp(context, res.app.packageName).fold(
                            onSuccess = { AutomationStepOutcome(true, "Opened ${res.app.label}.") },
                            onFailure = { err ->
                                AutomationStepOutcome(false, "Failed to open ${res.app.label}: ${err.localizedMessage ?: "Launch error"}")
                            }
                        )
                    }
                    is AppMatchResolution.Ambiguous -> {
                        val names = res.candidates.take(3).joinToString(", ") { it.label }
                        AutomationStepOutcome(false, "Multiple apps match \"$query\" ($names). Please clarify which app to open.")
                    }
                    is AppMatchResolution.NotFound -> AutomationStepOutcome(
                        success = false,
                        message = "Could not find an installed launchable app matching \"$query\"."
                    )
                }
            }

            AutomationActionType.OPEN_CONTACT_WHATSAPP -> {
                val arg = step.argument.trim()
                if (arg.contains("|")) {
                    val name = arg.substringBefore("|").trim()
                    val phone = arg.substringAfter("|").trim()
                    KhizrSmartActionsHelper.openWhatsAppChatForContact(context, phone).fold(
                        onSuccess = { AutomationStepOutcome(true, "Opened WhatsApp chat with $name ($phone).") },
                        onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to open WhatsApp chat.") }
                    )
                } else {
                    when (val res = onResolveContact(arg)) {
                        is ContactResolution.ExactMatch -> {
                            val c = res.contact
                            KhizrSmartActionsHelper.openWhatsAppChatForContact(context, c.phoneNumber).fold(
                                onSuccess = {
                                    AutomationStepOutcome(true, "Opened WhatsApp chat with ${c.displayName} (${c.phoneNumber}).")
                                },
                                onFailure = { err ->
                                    AutomationStepOutcome(false, err.localizedMessage ?: "Unable to open WhatsApp chat.")
                                }
                            )
                        }
                        is ContactResolution.Ambiguous -> {
                            onAmbiguousContact(
                                PendingContactDisambiguation(
                                    query = arg,
                                    candidates = res.candidates,
                                    purpose = ContactDisambiguationPurpose.OPEN_WHATSAPP_CHAT,
                                    remainingSteps = remainingSteps,
                                    originalGoal = goal
                                )
                            )
                            AutomationStepOutcome(
                                success = false,
                                pausedForDisambiguation = true,
                                message = "Multiple contacts match \"$arg\": ${res.candidates.mapIndexed { i, c -> "${i + 1}. ${c.displayName} (${c.phoneNumber})" }.joinToString(", ")}. Which contact should I open in WhatsApp?"
                            )
                        }
                        is ContactResolution.NotFound -> AutomationStepOutcome(
                            success = false,
                            message = "No saved contact found matching \"$arg\"."
                        )
                        is ContactResolution.PermissionMissing -> AutomationStepOutcome(
                            success = false,
                            message = "Contacts permission is needed to find \"$arg\". Please allow Contacts access."
                        )
                    }
                }
            }

            AutomationActionType.READ_LATEST_MESSAGE -> onReadLatestMessage(step.argument)

            AutomationActionType.PREPARE_CONTACT_REPLY -> {
                val arg = step.argument
                when {
                    arg.startsWith("NOTIF|") -> {
                        val parts = arg.split("|", limit = 4)
                        val key = parts.getOrNull(1).orEmpty()
                        val sender = parts.getOrNull(2).orEmpty()
                        val body = parts.getOrNull(3).orEmpty()
                        KhizrNotificationStore.sendConfirmedDirectReply(context, key, body).fold(
                            onSuccess = {
                                AutomationStepOutcome(true, "Sent reply to $sender: \"$body\".")
                            },
                            onFailure = { err ->
                                AutomationStepOutcome(false, err.localizedMessage ?: "Unable to send inline notification reply.")
                            }
                        )
                    }
                    arg.startsWith("WA|") -> {
                        val parts = arg.split("|", limit = 4)
                        val name = parts.getOrNull(1).orEmpty()
                        val phone = parts.getOrNull(2).orEmpty()
                        val body = parts.getOrNull(3).orEmpty()
                        KhizrSmartActionsHelper.openWhatsAppChatForContact(context, phone, body).fold(
                            onSuccess = {
                                AutomationStepOutcome(true, "Opened WhatsApp chat with $name with your drafted reply ready to send: \"$body\".")
                            },
                            onFailure = { err ->
                                AutomationStepOutcome(false, err.localizedMessage ?: "Unable to open WhatsApp draft.")
                            }
                        )
                    }
                    else -> {
                        val body = arg.substringAfter("|", arg).trim()
                        KhizrSmartActionsHelper.openWhatsAppDraft(context, body).fold(
                            onSuccess = { AutomationStepOutcome(true, "Opened WhatsApp draft: \"$body\".") },
                            onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to open WhatsApp draft.") }
                        )
                    }
                }
            }

            AutomationActionType.CALL_CONTACT -> {
                val parts = step.argument.split("|", limit = 2)
                val label = parts.getOrNull(0).orEmpty()
                val phone = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: label
                KhizrSmartActionsHelper.openDialerDraft(context, phone).fold(
                    onSuccess = {
                        AutomationStepOutcome(true, "Opened Android Dialer for $label ($phone).")
                    },
                    onFailure = { err ->
                        AutomationStepOutcome(false, err.localizedMessage ?: "Unable to open Android Dialer.")
                    }
                )
            }

            AutomationActionType.UNDERSTAND_SCREEN -> onUnderstandScreen(step.argument)

            AutomationActionType.WEATHER_QUERY -> onWeatherQuery(step.argument)

            AutomationActionType.WEATHER_COMPARE -> {
                val first = step.argument.substringBefore("|").trim()
                val second = step.argument.substringAfter("|", "").trim()
                onWeatherCompare(first, second)
            }

            AutomationActionType.SEARCH_YOUTUBE -> {
                KhizrSmartActionsHelper.openYouTubeSearch(context, step.argument).fold(
                    onSuccess = { AutomationStepOutcome(true, "Opened YouTube search for \"${step.argument}\".") },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to search YouTube.") }
                )
            }

            AutomationActionType.SEARCH_MAPS -> {
                KhizrSmartActionsHelper.openMapsLocation(context, step.argument).fold(
                    onSuccess = { AutomationStepOutcome(true, "Opened Maps for \"${step.argument}\".") },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to open Maps search.") }
                )
            }

            AutomationActionType.SEARCH_WEB -> {
                KhizrSmartActionsHelper.openWebSearch(context, step.argument).fold(
                    onSuccess = { AutomationStepOutcome(true, "Opened web search for \"${step.argument}\".") },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to launch web search.") }
                )
            }

            AutomationActionType.SEARCH_PLAY_STORE -> {
                KhizrSmartActionsHelper.openPlayStoreSearch(context, step.argument).fold(
                    onSuccess = { AutomationStepOutcome(true, "Opened Play Store search for \"${step.argument}\".") },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to open Play Store search.") }
                )
            }

            AutomationActionType.SEARCH_MUSIC -> {
                KhizrSmartActionsHelper.openMusicSearch(context, step.argument).fold(
                    onSuccess = { AutomationStepOutcome(true, "Opened music search for \"${step.argument}\".") },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to search music.") }
                )
            }

            AutomationActionType.COMPOSE_WHATSAPP -> {
                KhizrSmartActionsHelper.openWhatsAppDraft(context, step.argument).fold(
                    onSuccess = { AutomationStepOutcome(true, "Prepared message draft in WhatsApp/Share sheet (tap Send manually).") },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to open WhatsApp message draft.") }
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
                    onSuccess = { AutomationStepOutcome(true, "Opened Email composer with your draft ready to review and send.") },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "No email app found on device.") }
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
                    onSuccess = { AutomationStepOutcome(true, "Opened Messages app with your SMS draft ready to review and send.") },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "No SMS messaging app found.") }
                )
            }

            AutomationActionType.DIAL_NUMBER_DRAFT -> {
                KhizrSmartActionsHelper.openDialerDraft(context, step.argument).fold(
                    onSuccess = { AutomationStepOutcome(true, "Opened Android Dialer pre-filled with ${step.argument}.") },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to open dialer draft.") }
                )
            }

            AutomationActionType.SET_ALARM -> {
                val encoded = step.numericArg ?: 700
                val hour = (encoded / 100).coerceIn(0, 23)
                val minute = (encoded % 100).coerceIn(0, 59)
                val label = step.argument.ifBlank { "KHIZR Alarm" }
                KhizrSmartActionsHelper.setAlarm(context, hour, minute, label).fold(
                    onSuccess = {
                        AutomationStepOutcome(
                            true,
                            String.format(Locale.US, "Opened Clock to set alarm for %02d:%02d (%s).", hour, minute, label)
                        )
                    },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to open Clock alarm.") }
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
                        AutomationStepOutcome(true, "Opened Clock to start $durLabel timer ($label).")
                    },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to open Clock timer.") }
                )
            }

            AutomationActionType.ADD_CALENDAR_EVENT -> {
                val title = step.argument.trim().ifBlank { "KHIZR Reminder" }
                KhizrSmartActionsHelper.openCalendarReminder(context, title).fold(
                    onSuccess = { AutomationStepOutcome(true, "Opened Calendar to save reminder: \"$title\".") },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to open Calendar app.") }
                )
            }

            AutomationActionType.SAVE_NOTE -> {
                val text = step.argument.trim()
                if (text.isBlank()) {
                    AutomationStepOutcome(false, "Please provide some text to save in your note.")
                } else {
                    onSaveNote(text.take(48), text, false)
                    AutomationStepOutcome(true, "Saved note locally: \"$text\".")
                }
            }

            AutomationActionType.SAVE_TODO -> {
                val text = step.argument.trim()
                if (text.isBlank()) {
                    AutomationStepOutcome(false, "Please provide a task to add to your To-Do list.")
                } else {
                    onSaveNote(text.take(48), text, true)
                    AutomationStepOutcome(true, "Added to To-Do list: \"$text\".")
                }
            }

            AutomationActionType.CHECK_DEVICE_STATUS -> {
                val telemetry = KhizrSmartActionsHelper.readDeviceTelemetry(context)
                AutomationStepOutcome(true, KhizrSmartActionsHelper.formatSystemHealthSummary(telemetry))
            }

            AutomationActionType.SET_VOLUME -> {
                val arg = step.numericArg ?: 50
                val telemetry = when (arg) {
                    -15 -> KhizrSmartActionsHelper.adjustMediaVolumeByDelta(context, +15)
                    -16 -> KhizrSmartActionsHelper.adjustMediaVolumeByDelta(context, -15)
                    else -> KhizrSmartActionsHelper.setMediaVolumePercent(context, arg)
                }
                AutomationStepOutcome(true, "Media volume set to ${telemetry.mediaVolumePercent}%.")
            }

            AutomationActionType.SET_BRIGHTNESS -> {
                val pct = (step.numericArg ?: 50).coerceIn(5, 100)
                KhizrSmartActionsHelper.setSystemBrightnessPercent(context, pct).fold(
                    onSuccess = { t -> AutomationStepOutcome(true, "Screen brightness set to ${t.brightnessPercent}%.") },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Modify System Settings permission is required for brightness.") }
                )
            }

            AutomationActionType.SET_DND -> {
                val enable = step.boolArg ?: true
                KhizrSmartActionsHelper.setDoNotDisturbEnabled(context, enable).fold(
                    onSuccess = { AutomationStepOutcome(true, if (enable) "Do Not Disturb enabled." else "Do Not Disturb disabled.") },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Allow Do Not Disturb access in Settings first.") }
                )
            }

            AutomationActionType.SET_TORCH -> {
                val enable = step.boolArg ?: true
                KhizrSmartActionsHelper.setTorchEnabled(context, enable).fold(
                    onSuccess = { isOn ->
                        onTorchStateChanged(isOn)
                        AutomationStepOutcome(true, if (isOn) "Flashlight turned ON." else "Flashlight turned OFF.")
                    },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to toggle flashlight.") }
                )
            }

            AutomationActionType.OPEN_WIFI_PANEL -> {
                KhizrSmartActionsHelper.openWifiPanel(context).fold(
                    onSuccess = {
                        AutomationStepOutcome(true, "Opened Android's Wi-Fi Quick Panel (Android 10+ requires manual toggle inside the system panel).")
                    },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to open Wi-Fi panel.") }
                )
            }

            AutomationActionType.OPEN_BLUETOOTH_SETTINGS -> {
                KhizrSmartActionsHelper.openBluetoothSettings(context).fold(
                    onSuccess = { AutomationStepOutcome(true, "Opened Android Bluetooth Settings.") },
                    onFailure = { err -> AutomationStepOutcome(false, err.localizedMessage ?: "Unable to open Bluetooth settings.") }
                )
            }
        }
    }

    private fun defaultReadLatestMessage(filter: String): AutomationStepOutcome {
        if (!KhizrNotificationReaderService.isListenerEnabled(context)) {
            return AutomationStepOutcome(
                success = false,
                message = "Notification Reader access is disabled. Open Privacy & Security or Android Settings -> Notification Access to enable KHIZR Notification Reader."
            )
        }
        val latest = KhizrNotificationStore.findLatestMessage(senderFilter = filter.takeIf { it.isNotBlank() })
            ?: return AutomationStepOutcome(
                success = true,
                message = if (filter.isNotBlank()) {
                    "No recent notifications from \"$filter\" have arrived while KHIZR Notification Reader was active."
                } else {
                    "No recent incoming message notifications have arrived while KHIZR Notification Reader was active."
                }
            )
        val timeLabel = runCatching {
            SimpleDateFormat("h:mm a", Locale.US).format(Date(latest.timestampMillis))
        }.getOrDefault("")
        return if (latest.isHiddenOrSummaryOnly) {
            AutomationStepOutcome(
                success = true,
                message = "Latest notification in ${latest.appLabel} from ${latest.senderTitle} ($timeLabel) only shows a protected summary: \"${latest.messageBody}\"."
            )
        } else {
            AutomationStepOutcome(
                success = true,
                message = "Latest ${latest.appLabel} message from ${latest.senderTitle} ($timeLabel): \"${latest.messageBody}\""
            )
        }
    }
}
