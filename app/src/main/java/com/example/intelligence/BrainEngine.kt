package com.example.intelligence

import com.example.core.KhizrConnectivitySnapshot
import com.example.core.KhizrNetworkMonitor
import com.example.data.ai.KhizrAiRepository
import com.example.data.local.ChatMessageEntity
import com.example.model.BuilderTargetType
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.smart.AutomationPlannerResult
import com.example.smart.AutomationStep
import com.example.smart.KhizrAppCommandEngine
import kotlinx.coroutines.flow.StateFlow

enum class BrainIntentKind {
    APP_LAUNCH_DIRECT,
    AUTOMATION_DIRECT,
    APP_OR_AUTOMATION_GEMINI_CANDIDATE,
    GENERAL_CONVERSATION
}

data class BrainRoutingPreview(
    val intentKind: BrainIntentKind,
    val directAppQuery: String? = null,
    val directAutomationSteps: List<AutomationStep>? = null,
    val matchedSkillIds: List<String> = emptyList()
)

/**
 * Phase 2 — Brain Engine:
 * Centralizes Gemini-powered reasoning, intent triage, structured automation planning,
 * builder generation, and network readiness checks.
 */
class BrainEngine(
    private val aiRepository: KhizrAiRepository,
    private val networkMonitor: KhizrNetworkMonitor,
    private val skillsEngine: SkillsEngine
) {
    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
    val connectivitySnapshot: StateFlow<KhizrConnectivitySnapshot> = networkMonitor.snapshot

    suspend fun warmUp(): Boolean = aiRepository.warmUp()

    fun isNetworkOnline(): Boolean = networkMonitor.isOnline.value

    fun previewIntentRouting(prompt: String): BrainRoutingPreview {
        val clean = prompt.trim()
        val matchedSkills = skillsEngine.findMatchingSkills(clean).map { it.id }
        val directApp = KhizrAppCommandEngine.parseAppOpenCommand(clean)?.rawQuery
        if (!directApp.isNullOrBlank()) {
            return BrainRoutingPreview(
                intentKind = BrainIntentKind.APP_LAUNCH_DIRECT,
                directAppQuery = directApp,
                matchedSkillIds = matchedSkills
            )
        }
        val directPlan = KhizrAppCommandEngine.parseAutomationPlan(clean)
        if (!directPlan.isNullOrEmpty()) {
            return BrainRoutingPreview(
                intentKind = BrainIntentKind.AUTOMATION_DIRECT,
                directAutomationSteps = directPlan,
                matchedSkillIds = matchedSkills
            )
        }
        if (KhizrAppCommandEngine.hasIndirectAppOpenCue(clean) ||
            KhizrAppCommandEngine.hasIndirectAutomationCue(clean)
        ) {
            return BrainRoutingPreview(
                intentKind = BrainIntentKind.APP_OR_AUTOMATION_GEMINI_CANDIDATE,
                matchedSkillIds = matchedSkills
            )
        }
        return BrainRoutingPreview(
            intentKind = BrainIntentKind.GENERAL_CONVERSATION,
            matchedSkillIds = matchedSkills
        )
    }

    suspend fun classifyAppLaunch(prompt: String, installedAppNames: List<String>): String? {
        return aiRepository.classifyAppLaunchIntent(prompt, installedAppNames)?.appQuery
    }

    suspend fun planAutomationSteps(prompt: String, installedAppNames: List<String>): List<AutomationStep>? {
        return aiRepository.planAutomationSteps(prompt, installedAppNames)
    }

    suspend fun planAutomationWithClarification(
        prompt: String,
        installedAppNames: List<String>
    ): AutomationPlannerResult {
        return aiRepository.planAutomationStepsWithClarification(prompt, installedAppNames)
    }

    suspend fun reasonAndRespond(
        sessionId: Long?,
        history: List<ChatMessageEntity>,
        prompt: String,
        languageMode: LanguageMode,
        responseStyle: ResponseStyle,
        userDisplayName: String? = null,
        onPartialUpdate: (String) -> Unit
    ): String {
        return aiRepository.generateReply(
            sessionId = sessionId,
            history = history,
            userPrompt = prompt,
            languageMode = languageMode,
            responseStyle = responseStyle,
            userDisplayName = userDisplayName,
            onPartialUpdate = onPartialUpdate
        )
    }

    suspend fun generateProject(
        targetType: BuilderTargetType,
        prompt: String,
        languageMode: LanguageMode,
        onPartialUpdate: (String) -> Unit
    ): String {
        return aiRepository.generateBuilderProject(
            targetType = targetType,
            prompt = prompt,
            languageMode = languageMode,
            onPartialUpdate = onPartialUpdate
        )
    }

    fun resetConversationCache() {
        aiRepository.resetChatSession()
    }
}
