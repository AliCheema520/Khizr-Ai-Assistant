package com.example.live

import android.graphics.Bitmap
import com.example.data.ai.KhizrAiRepository
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import org.json.JSONObject
import java.util.Locale

/**
 * Multimodal Gemini live screen analyzer using Firebase AI Logic (zero hardcoded API keys).
 * Uses [KhizrAiRepository.PRIMARY_CHAT_MODEL] with automatic fallback to
 * [KhizrAiRepository.FALLBACK_CHAT_MODEL], returning structured screen summaries,
 * visual annotations (pointer/circle/arrow/step/error), and safety-annotated action plans.
 */
class KhizrLiveVisionAnalyzer {

    private fun createModel(modelName: String, level: ThinkingLevel, timeoutMs: Long) =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.2f
                maxOutputTokens = 1024
                responseMimeType = "application/json"
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            requestOptions = RequestOptions(timeoutInMillis = timeoutMs)
        )

    private val primaryModel by lazy {
        createModel(KhizrAiRepository.PRIMARY_CHAT_MODEL, ThinkingLevel.LOW, 20_000L)
    }

    private val fallbackModel by lazy {
        createModel(KhizrAiRepository.FALLBACK_CHAT_MODEL, ThinkingLevel.MINIMAL, 25_000L)
    }

    suspend fun analyzeFrame(
        bitmap: Bitmap,
        userInstruction: String,
        activePackage: String,
        visibleElements: List<LiveUiElement>,
        previousSummary: String,
        recentActions: List<String>,
        languageMode: LanguageMode,
        responseStyle: ResponseStyle,
        userDisplayName: String? = null
    ): Result<LiveScreenAnalysisResult> {
        return runCatching {
            val prompt = buildLivePrompt(
                userInstruction = userInstruction,
                activePackage = activePackage,
                visibleElements = visibleElements,
                previousSummary = previousSummary,
                recentActions = recentActions,
                languageMode = languageMode,
                responseStyle = responseStyle,
                userDisplayName = userDisplayName
            )
            val multimodalContent = content {
                image(bitmap)
                text(prompt)
            }
            val response = try {
                primaryModel.generateContent(multimodalContent)
            } catch (primaryErr: Exception) {
                if (primaryErr is kotlinx.coroutines.CancellationException) throw primaryErr
                fallbackModel.generateContent(multimodalContent)
            }
            val raw = response.text?.trim().orEmpty()
            if (raw.isEmpty()) {
                throw IllegalStateException("Gemini returned an empty live screen response.")
            }
            parseLiveAnalysisJson(raw, activePackage, visibleElements)
        }
    }

    companion object {
        const val PRIMARY_MODEL_NAME = KhizrAiRepository.PRIMARY_CHAT_MODEL
        const val FALLBACK_MODEL_NAME = KhizrAiRepository.FALLBACK_CHAT_MODEL

        internal fun buildLivePrompt(
            userInstruction: String,
            activePackage: String,
            visibleElements: List<LiveUiElement>,
            previousSummary: String,
            recentActions: List<String>,
            languageMode: LanguageMode,
            responseStyle: ResponseStyle,
            userDisplayName: String?
        ): String {
            val langHint = when (languageMode) {
                LanguageMode.URDU -> "Write spokenReply in Urdu script (اردو)."
                LanguageMode.ROMAN_URDU -> "Write spokenReply in polite Roman Urdu."
                LanguageMode.ENGLISH -> "Write spokenReply in clear English."
                LanguageMode.AUTO -> "Match the user's language (English, Roman Urdu, or Urdu)."
            }
            val elemLines = visibleElements.take(20).joinToString("\n") { el ->
                "- [${el.role}] \"${el.label}\" bounds=(${"%.2f".format(Locale.US, el.bounds.left)},${"%.2f".format(Locale.US, el.bounds.top)},${"%.2f".format(Locale.US, el.bounds.right)},${"%.2f".format(Locale.US, el.bounds.bottom)}) clickable=${el.isClickable} editable=${el.isEditable} password=${el.isPasswordField}"
            }
            val actionsText = recentActions.takeLast(5).joinToString("; ").ifBlank { "None" }
            val nameNote = userDisplayName?.takeIf { it.isNotBlank() && !it.equals("Friend", true) }
                ?.let { "User name: $it. " }.orEmpty()

            val elemSummary = if (visibleElements.isEmpty()) {
                "None available (rely on visual screenshot text & UI layout)"
            } else {
                "Detected ${visibleElements.size} UI controls (showing up to 20):\n$elemLines"
            }

            return """
                You are KHIZR Live Screen Assistant. ${nameNote}Style: ${responseStyle.displayName}. $langHint
                Analyze the attached live Android screenshot together with the user instruction.
                Active package: ${activePackage.ifBlank { "Unknown" }}
                Previous screen summary: ${previousSummary.ifBlank { "None" }}
                Recent completed actions: $actionsText
                User instruction: ${userInstruction.ifBlank { "Observe the screen and concisely report anything important (loading, errors, or requested UI element)." }}
                Accessible UI elements (if enabled):
                $elemSummary

                Return ONLY valid JSON with this exact schema:
                {
                  "screenSummary": "concise factual description of visible screen",
                  "spokenReply": "concise natural spoken reply with no markdown, asterisks, or bullet lists",
                  "activeAppName": "human-readable app name",
                  "isLoading": false,
                  "isErrorVisible": false,
                  "screenChangedFromPrevious": true,
                  "annotations": [
                    {
                      "type": "POINTER|CIRCLE|ARROW|STEP_BADGE|ERROR_HIGHLIGHT|TEXT_LABEL",
                      "label": "short label",
                      "left": 0.1, "top": 0.2, "right": 0.5, "bottom": 0.3,
                      "stepNumber": 1
                    }
                  ],
                  "plannedAction": {
                    "type": "TAP|TYPE_TEXT|SCROLL_DOWN|SCROLL_UP|NAVIGATE_BACK|OPEN_APP|WAIT|GUIDE_ONLY|STOP",
                    "targetLabel": "visible label or empty",
                    "targetX": 0.5,
                    "targetY": 0.5,
                    "textInput": "",
                    "appName": "",
                    "safetyRisk": "SAFE|NEEDS_CONFIRMATION|BLOCKED_RESTRICTED",
                    "safetyReason": "",
                    "stepDescription": "short action description"
                  }
                }
                Guidance & safety rules:
                - Read exact visible text, warnings, and error messages accurately when explaining the screen.
                - Keep spokenReply concise and clear for voice playback (no markdown symbols).
                - Never interact with passwords, OTPs, CAPTCHAs, or authentication bypasses (use BLOCKED_RESTRICTED).
                - Mark sending messages, calls, purchases, deletes, or account setting changes as NEEDS_CONFIRMATION.
                - Use GUIDE_ONLY if the user only asked where something is or to explain the screen.
            """.trimIndent()
        }

        internal fun parseLiveAnalysisJson(
            rawJson: String,
            fallbackPackage: String = "",
            fallbackElements: List<LiveUiElement> = emptyList()
        ): LiveScreenAnalysisResult {
            val cleaned = rawJson.trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val obj = JSONObject(cleaned)

            val summary = obj.optString("screenSummary", "").trim()
            val spoken = obj.optString("spokenReply", summary).trim()
            val appName = obj.optString("activeAppName", fallbackPackage.substringAfterLast('.')).trim()
            val isLoading = obj.optBoolean("isLoading", false)
            val isError = obj.optBoolean("isErrorVisible", false)
            val changed = obj.optBoolean("screenChangedFromPrevious", true)

            val annotations = mutableListOf<VisualAnnotation>()
            val annArr = obj.optJSONArray("annotations")
            if (annArr != null) {
                for (i in 0 until minOf(annArr.length(), 8)) {
                    val a = annArr.optJSONObject(i) ?: continue
                    val type = runCatching {
                        VisualAnnotationType.valueOf(a.optString("type", "POINTER").uppercase(Locale.ROOT))
                    }.getOrDefault(VisualAnnotationType.POINTER)
                    val l = a.optDouble("left", 0.35).toFloat().coerceIn(0f, 0.98f)
                    val t = a.optDouble("top", 0.35).toFloat().coerceIn(0f, 0.98f)
                    val r = a.optDouble("right", (l + 0.25f).coerceAtMost(1f).toDouble()).toFloat().coerceIn(l + 0.02f, 1f)
                    val b = a.optDouble("bottom", (t + 0.08f).coerceAtMost(1f).toDouble()).toFloat().coerceIn(t + 0.02f, 1f)
                    annotations.add(
                        VisualAnnotation(
                            id = "ann_$i",
                            type = type,
                            label = a.optString("label", "").trim().take(48),
                            bounds = NormalizedBounds(l, t, r, b),
                            stepNumber = if (a.has("stepNumber") && !a.isNull("stepNumber")) a.optInt("stepNumber") else null
                        )
                    )
                }
            }

            val actionObj = obj.optJSONObject("plannedAction")
            val plannedAction = if (actionObj != null) {
                val actionType = runCatching {
                    LiveScreenActionType.valueOf(actionObj.optString("type", "GUIDE_ONLY").uppercase(Locale.ROOT))
                }.getOrDefault(LiveScreenActionType.GUIDE_ONLY)
                val risk = runCatching {
                    LiveSafetyRisk.valueOf(actionObj.optString("safetyRisk", "SAFE").uppercase(Locale.ROOT))
                }.getOrDefault(LiveSafetyRisk.SAFE)
                val tx = if (actionObj.has("targetX") && !actionObj.isNull("targetX")) {
                    actionObj.optDouble("targetX").toFloat().coerceIn(0f, 1f)
                } else null
                val ty = if (actionObj.has("targetY") && !actionObj.isNull("targetY")) {
                    actionObj.optDouble("targetY").toFloat().coerceIn(0f, 1f)
                } else null
                PlannedScreenAction(
                    type = actionType,
                    targetLabel = actionObj.optString("targetLabel", "").trim(),
                    targetX = tx,
                    targetY = ty,
                    textInput = actionObj.optString("textInput", ""),
                    appName = actionObj.optString("appName", "").trim(),
                    safetyRisk = risk,
                    safetyReason = actionObj.optString("safetyReason", "").trim(),
                    stepDescription = actionObj.optString("stepDescription", "").trim()
                )
            } else {
                null
            }

            return LiveScreenAnalysisResult(
                screenSummary = summary.ifBlank { "Live screen inspected." },
                spokenReply = spoken.ifBlank { summary.ifBlank { "I checked the current screen." } },
                activeAppName = appName,
                isLoading = isLoading,
                isErrorVisible = isError,
                screenChangedFromPrevious = changed,
                elements = fallbackElements,
                annotations = annotations,
                plannedAction = plannedAction
            )
        }
    }
}
