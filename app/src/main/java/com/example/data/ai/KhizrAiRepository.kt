package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.core.KhizrLatencyTracker
import com.example.core.LatencyStage
import com.example.data.local.ChatMessageEntity
import com.example.model.BuilderTargetType
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.smart.AutomationActionType
import com.example.smart.AutomationPlannerResult
import com.example.smart.AutomationStep
import com.google.firebase.Firebase
import com.google.firebase.ai.Chat
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "KhizrAiRepository"

data class AudioTranscriptionResult(
    val transcript: String,
    val detectedLanguage: String = "",
    val diagnosticReason: String = ""
)

data class StructuredAppIntent(
    val action: String,
    val appQuery: String
)

/**
 * KHIZR AI conversation & dedicated speech-to-text transcription engine powered by
 * Firebase AI Logic:
 * - Primary: `gemini-4-hydrogen` (`ThinkingLevel.LOW`, 25s timeout)
 * - Fast Fallback: `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`, 35s timeout)
 * - Streams both primary and fallback responses so UI renders tokens immediately
 * - Reuses active `Chat` session instances across turns and supports background warmUp()
 * - Preserves full trilingual intelligence (English, Roman Urdu, Urdu) and Response Styles
 */
class KhizrAiRepository {

    companion object {
        const val PRIMARY_CHAT_MODEL = "gemini-4-hydrogen"
        const val FALLBACK_CHAT_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val systemPrompt: Content by lazy {
        content {
            text(
                """
                You are KHIZR (written خِضر in Urdu script), a refined, intelligent, respectful, and calm personal AI assistant inspired by JARVIS.
                Core personality:
                - Address the user with dignified respect and warmth (like a composed executive AI aide).
                - Be articulate, clear, and immediately helpful — your replies are displayed in a sleek HUD and often spoken aloud via voice synthesis.
                - Avoid excessive markdown tables, raw asterisk clutter, or walls of text unless the user asks for deep technical detail.
                - Never fabricate real-time sensor readings, live internet telemetry, or external smart-home actions; if asked for live device/external integrations not yet connected, politely explain that capability can be connected later.

                Multilingual mastery (Urdu, Roman Urdu, and English):
                - You fluently understand and reply in Urdu script (اردو), Roman Urdu (e.g., "Aap ka din kaisa guzar raha hai"), and English.
                - When referring to yourself in Urdu script, write your name with kasrah as "خِضر". In English write "KHIZR" or "Khizr", and in Roman Urdu write "Khizr".
                - Voice speech-to-text may occasionally misspell your name ("kidhar", "khizar", "khezer") in greetings or transcribe Urdu phrases in Devanagari; understand the user's meaning naturally and respond in clean Urdu script (اردو), Roman Urdu, or English as appropriate.
                - If the user message specifies a Language Preference directive, strictly follow it.
                - In AUTO mode, mirror the user's language naturally: reply in Urdu script when addressed in Urdu script, in polite natural Roman Urdu when addressed in Roman Urdu, and in crisp professional English when addressed in English.
                """.trimIndent()
            )
        }
    }

    private val transcriptionSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "transcript" to Schema.string(
                    description = "Exact verbatim words spoken by the human in the audio clip. Empty string ONLY if there is no intelligible human speech."
                ),
                "detectedLanguage" to Schema.string(
                    description = "Detected spoken language (e.g. 'en-US', 'ur-PK', 'Roman Urdu', or 'none')."
                ),
                "diagnosticReason" to Schema.string(
                    description = "Empty string when speech was transcribed; otherwise a concise factual reason why no words were recognized (e.g. 'Only silence recorded', 'Only static or background noise', 'Audio too faint or muffled')."
                )
            )
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel) =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.7f
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            requestOptions = RequestOptions(timeoutInMillis = 35_000L),
            systemInstruction = systemPrompt
        )

    private val primaryModel by lazy {
        createChatModel(PRIMARY_CHAT_MODEL, ThinkingLevel.LOW)
    }

    private val fastFallbackModel by lazy {
        createChatModel(FALLBACK_CHAT_MODEL, ThinkingLevel.MINIMAL)
    }

    private val primaryTranscriptionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_CHAT_MODEL,
            generationConfig = generationConfig {
                temperature = 0.0f
                maxOutputTokens = 1024
                responseMimeType = "application/json"
                responseSchema = transcriptionSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            requestOptions = RequestOptions(timeoutInMillis = PRIMARY_TIMEOUT_MS)
        )
    }

    private val fallbackTranscriptionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_CHAT_MODEL,
            generationConfig = generationConfig {
                temperature = 0.0f
                maxOutputTokens = 1024
                responseMimeType = "application/json"
                responseSchema = transcriptionSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            requestOptions = RequestOptions(timeoutInMillis = FALLBACK_TIMEOUT_MS)
        )
    }

    private val appIntentSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "action" to Schema.string(
                    description = "Either 'OPEN_APP' if the user is asking to open/launch an installed phone application, or 'NONE' otherwise."
                ),
                "appQuery" to Schema.string(
                    description = "The concise requested app name (e.g. 'WhatsApp', 'YouTube', 'Camera', 'Settings'), or empty string when action is 'NONE'."
                )
            )
        )
    }

    private val appIntentClassifierModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_CHAT_MODEL,
            generationConfig = generationConfig {
                temperature = 0.0f
                maxOutputTokens = 128
                responseMimeType = "application/json"
                responseSchema = appIntentSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            requestOptions = RequestOptions(timeoutInMillis = 8_000L)
        )
    }

    private val automationPlanSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "shouldAutomate" to Schema.boolean(
                    description = "True ONLY if the user wants KHIZR to perform Android app/search Intents or supported hardware/settings actions."
                ),
                "needsClarification" to Schema.boolean(
                    description = "True if the user clearly wants an Android action (e.g. alarm, timer, dial, WhatsApp/SMS/email draft, calendar event, app launch) but omitted a required detail like time, duration, number, or message."
                ),
                "clarificationQuestion" to Schema.string(
                    description = "Concise clarifying question in the user's language if needsClarification is true; empty string otherwise."
                ),
                "clarifyingActionType" to Schema.string(
                    description = "If needsClarification is true, one of the allowed step types (e.g. SET_ALARM, SET_TIMER, COMPOSE_WHATSAPP, COMPOSE_EMAIL, COMPOSE_SMS, DIAL_NUMBER_DRAFT, ADD_CALENDAR_EVENT, OPEN_APP); empty otherwise."
                ),
                "steps" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "type" to Schema.string(
                                description = "One of: OPEN_APP, SEARCH_YOUTUBE, SEARCH_MAPS, SEARCH_WEB, SEARCH_PLAY_STORE, SEARCH_MUSIC, COMPOSE_WHATSAPP, COMPOSE_EMAIL, COMPOSE_SMS, DIAL_NUMBER_DRAFT, SET_ALARM, SET_TIMER, ADD_CALENDAR_EVENT, SAVE_NOTE, SAVE_TODO, CHECK_DEVICE_STATUS, SET_VOLUME, SET_BRIGHTNESS, SET_DND, SET_TORCH, OPEN_WIFI_PANEL, OPEN_BLUETOOTH_SETTINGS."
                            ),
                            "argument" to Schema.string(
                                description = "App name, search query, draft message ('recipient|subject|body' for email or 'phone|body' for SMS), phone number, alarm/timer label, note/todo text, or event title."
                            ),
                            "numericArg" to Schema.integer(
                                description = "0-100 percentage for volume/brightness, HH*100+MM (e.g. 630 for 06:30, 1930 for 19:30) for SET_ALARM, duration in seconds for SET_TIMER; 0 otherwise."
                            ),
                            "boolArg" to Schema.boolean(
                                description = "True/false for SET_TORCH or SET_DND; false otherwise."
                            )
                        )
                    )
                )
            )
        )
    }

    private val automationPlannerModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_CHAT_MODEL,
            generationConfig = generationConfig {
                temperature = 0.0f
                maxOutputTokens = 384
                responseMimeType = "application/json"
                responseSchema = automationPlanSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            requestOptions = RequestOptions(timeoutInMillis = 10_000L)
        )
    }

    private fun createBuilderModel(modelName: String, level: ThinkingLevel) =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.35f
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            requestOptions = RequestOptions(timeoutInMillis = 55_000L)
        )

    private val primaryBuilderModel by lazy {
        createBuilderModel(PRIMARY_CHAT_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackBuilderModel by lazy {
        createBuilderModel(FALLBACK_CHAT_MODEL, ThinkingLevel.MINIMAL)
    }

    // Active Chat session cache so sequential turns in the same conversation reuse the live Chat object
    private val sessionLock = Any()
    private var cachedSessionId: Long? = null
    private var cachedModelTag: String? = null
    private var cachedHistoryCount: Int = -1
    private var cachedChat: Chat? = null

    /**
     * Pre-initializes lazy Firebase AI GenerativeModel instances off the main thread
     * so the user's first query pays zero SDK instantiation overhead.
     */
    suspend fun warmUp(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            primaryModel
            fastFallbackModel
            true
        }.onFailure { err ->
            Log.d(TAG, "AI warmUp deferred until App Check/Firebase init: ${err.message}")
        }.getOrDefault(false)
    }

    fun resetChatSession() {
        synchronized(sessionLock) {
            cachedSessionId = null
            cachedModelTag = null
            cachedHistoryCount = -1
            cachedChat = null
        }
    }

    private fun obtainChatSession(
        sessionId: Long?,
        model: GenerativeModel,
        modelTag: String,
        priorHistory: List<ChatMessageEntity>
    ): Chat {
        if (sessionId != null) {
            synchronized(sessionLock) {
                val existing = cachedChat
                if (existing != null &&
                    cachedSessionId == sessionId &&
                    cachedModelTag == modelTag &&
                    cachedHistoryCount == priorHistory.size
                ) {
                    return existing
                }
            }
        }
        val sanitized = sanitizeHistory(priorHistory)
        val created = model.startChat(history = sanitized)
        if (sessionId != null) {
            synchronized(sessionLock) {
                cachedSessionId = sessionId
                cachedModelTag = modelTag
                cachedHistoryCount = priorHistory.size
                cachedChat = created
            }
        }
        return created
    }

    private fun markSessionTurnCompleted(sessionId: Long?, expectedPriorCount: Int) {
        if (sessionId == null) return
        synchronized(sessionLock) {
            if (cachedSessionId == sessionId && cachedHistoryCount == expectedPriorCount) {
                // Next turn will see prior user + model messages appended (expectedPriorCount + 2)
                cachedHistoryCount = expectedPriorCount + 2
            }
        }
    }

    /**
     * Associates the most recently created unnamed Chat session (turn 1) with its persisted
     * Room [sessionId] once async DB creation completes so turn 2 reuses the live Chat object.
     */
    fun adoptLastChatSession(sessionId: Long, turnMessageCount: Int = 2) {
        synchronized(sessionLock) {
            if (cachedSessionId == null && cachedChat != null) {
                cachedSessionId = sessionId
                cachedHistoryCount = turnMessageCount
            }
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    /**
     * Generates a multi-turn response on Dispatchers.IO, reusing active Chat instances and streaming
     * tokens immediately on both primary (`gemini-4-hydrogen`) and fallback (`gemini-3.5-flash-lite`).
     */
    suspend fun generateReply(
        sessionId: Long? = null,
        history: List<ChatMessageEntity>,
        userPrompt: String,
        languageMode: LanguageMode,
        responseStyle: ResponseStyle = ResponseStyle.GENERAL,
        userDisplayName: String? = null,
        isVoiceTurn: Boolean = false,
        onPartialUpdate: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val formattedPrompt = buildPromptWithLanguageDirective(
            userPrompt = userPrompt,
            languageMode = languageMode,
            responseStyle = responseStyle,
            userDisplayName = userDisplayName,
            isVoiceTurn = isVoiceTurn
        )
        val accumulated = StringBuilder()
        var firstTokenRecorded = false

        KhizrLatencyTracker.markStart(LatencyStage.GEMINI_FIRST_TOKEN)
        KhizrLatencyTracker.markStart(LatencyStage.GEMINI_COMPLETE)

        var primaryFailure: Exception? = null
        var shouldFailOver = false

        try {
            val chat = obtainChatSession(sessionId, primaryModel, PRIMARY_CHAT_MODEL, history)
            withTimeout(PRIMARY_TIMEOUT_MS) {
                chat.sendMessageStream(formattedPrompt).collect { chunk ->
                    val chunkText = chunk.text.orEmpty()
                    if (chunkText.isNotEmpty()) {
                        if (!firstTokenRecorded) {
                            firstTokenRecorded = true
                            KhizrLatencyTracker.markEnd(LatencyStage.GEMINI_FIRST_TOKEN)
                        }
                        accumulated.append(chunkText)
                        onPartialUpdate(accumulated.toString())
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (accumulated.isNotEmpty()) {
                Log.w(TAG, "Primary stream timed out after partial output; keeping received text.", e)
                KhizrLatencyTracker.markEnd(LatencyStage.GEMINI_COMPLETE)
                return@withContext accumulated.toString().trim()
            }
            Log.w(TAG, "Primary stream timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_CHAT_MODEL", e)
            primaryFailure = e
            shouldFailOver = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (accumulated.isNotEmpty()) {
                Log.w(TAG, "Primary stream interrupted after partial output; keeping received text.", e)
                KhizrLatencyTracker.markEnd(LatencyStage.GEMINI_COMPLETE)
                return@withContext accumulated.toString().trim()
            }
            if (!isTransientAiFailure(e)) {
                resetChatSession()
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; failing over to $FALLBACK_CHAT_MODEL", e)
            primaryFailure = e
            shouldFailOver = true
        }

        if (shouldFailOver || (primaryFailure != null && accumulated.isBlank())) {
            resetChatSession()
            try {
                val fallbackChat = obtainChatSession(sessionId, fastFallbackModel, FALLBACK_CHAT_MODEL, history)
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    fallbackChat.sendMessageStream(formattedPrompt).collect { chunk ->
                        val chunkText = chunk.text.orEmpty()
                        if (chunkText.isNotEmpty()) {
                            if (!firstTokenRecorded) {
                                firstTokenRecorded = true
                                KhizrLatencyTracker.markEnd(LatencyStage.GEMINI_FIRST_TOKEN)
                            }
                            accumulated.append(chunkText)
                            onPartialUpdate(accumulated.toString())
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (fallbackEx: Exception) {
                Log.e(TAG, "Fallback streaming model also failed.", fallbackEx)
                resetChatSession()
                throw primaryFailure ?: fallbackEx
            }
        }

        val finalReply = accumulated.toString().trim()
        if (finalReply.isNotEmpty()) {
            KhizrLatencyTracker.markEnd(LatencyStage.GEMINI_COMPLETE)
            markSessionTurnCompleted(sessionId, history.size)
        }
        finalReply
    }

    /**
     * Streaming multimodal Photo / Document Vision Q&A using `gemini-4-hydrogen`
     * with automatic split-timeout failover to `gemini-3.5-flash-lite`.
     */
    suspend fun analyzeImageWithGemini(
        bitmap: Bitmap,
        question: String,
        languageMode: LanguageMode,
        responseStyle: ResponseStyle = ResponseStyle.GENERAL,
        onPartialUpdate: (String) -> Unit
    ): String {
        val cleanQuestion = question.trim().ifBlank {
            "Analyze this image or document carefully and explain its key details."
        }
        val formattedPrompt = buildPromptWithLanguageDirective(cleanQuestion, languageMode, responseStyle)
        val visionContent = content {
            image(bitmap)
            text(formattedPrompt)
        }
        return streamMultimodalContent(
            payload = visionContent,
            onPartialUpdate = onPartialUpdate
        )
    }

    /**
     * Streaming multimodal Video Q&A & scene/audio analysis via Firebase AI Logic (`gemini-4-hydrogen`
     * with automatic split-timeout failover to `gemini-3.5-flash-lite`).
     */
    suspend fun analyzeVideoWithGemini(
        videoBytes: ByteArray,
        mimeType: String,
        fileName: String,
        question: String,
        languageMode: LanguageMode,
        responseStyle: ResponseStyle = ResponseStyle.GENERAL,
        onPartialUpdate: (String) -> Unit
    ): String {
        val cleanQuestion = question.trim().ifBlank {
            "Analyze this video ($fileName) carefully: summarize what happens, spoken dialogue or key visuals, and important takeaways."
        }
        val formattedPrompt = buildPromptWithLanguageDirective(
            "Attached video filename: $fileName\nUser request: $cleanQuestion",
            languageMode,
            responseStyle
        )
        val videoContent = content {
            inlineData(videoBytes, mimeType.ifBlank { "video/mp4" })
            text(formattedPrompt)
        }
        return streamMultimodalContent(
            payload = videoContent,
            primaryTimeoutMs = 45_000L,
            fallbackTimeoutMs = 45_000L,
            onPartialUpdate = onPartialUpdate
        )
    }

    /**
     * Streaming Document Q&A & analysis for PDF (`inlineData`) or plain text/CSV/JSON/Markdown documents.
     */
    suspend fun analyzeDocumentWithGemini(
        fileName: String,
        mimeType: String,
        pdfBytes: ByteArray?,
        extractedText: String?,
        question: String,
        languageMode: LanguageMode,
        responseStyle: ResponseStyle = ResponseStyle.GENERAL,
        onPartialUpdate: (String) -> Unit
    ): String {
        val cleanQuestion = question.trim().ifBlank {
            "Read and analyze the document \"$fileName\" carefully, then provide a clear structured summary and key points."
        }
        val formattedPrompt = buildPromptWithLanguageDirective(cleanQuestion, languageMode, responseStyle)
        val docContent = content {
            if (pdfBytes != null) {
                inlineData(pdfBytes, mimeType.ifBlank { "application/pdf" })
                text("Attached PDF document: $fileName\n$formattedPrompt")
            } else {
                val safeText = extractedText.orEmpty().ifBlank { "(Document appears empty)" }
                text(
                    """
                    Attached document: $fileName ($mimeType)
                    --- DOCUMENT CONTENT START ---
                    $safeText
                    --- DOCUMENT CONTENT END ---

                    $formattedPrompt
                    """.trimIndent()
                )
            }
        }
        return streamMultimodalContent(
            payload = docContent,
            primaryTimeoutMs = 35_000L,
            fallbackTimeoutMs = 40_000L,
            onPartialUpdate = onPartialUpdate
        )
    }

    /**
     * Generates complete Website HTML/CSS/JS, Playable HTML5 Canvas Games, or Kotlin + Jetpack Compose Android screens.
     */
    suspend fun generateBuilderProject(
        targetType: BuilderTargetType,
        prompt: String,
        languageMode: LanguageMode,
        onPartialUpdate: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt.trim()
        require(cleanPrompt.isNotEmpty()) { "Please describe what you want KHIZR Builder Studio to create." }

        val systemSpec = when (targetType) {
            BuilderTargetType.WEBSITE -> """
                Generate a COMPLETE, production-polished, self-contained single-file HTML5 website (`<!DOCTYPE html><html>...</html>`).
                Requirements:
                - Include responsive mobile-first CSS (`<meta name="viewport" content="width=device-width, initial-scale=1.0">`) inside `<style>` and interactive vanilla JavaScript inside `<script>`.
                - Make it visually striking, accessible, and 100% functional offline without external CDN JS/CSS dependencies.
                - If any visible UI copy fits the prompt's language (${languageMode.displayName}), honor it cleanly.
                - Output ONLY raw HTML starting with `<!DOCTYPE html>` and ending with `</html>` (no explanations before or after).
            """.trimIndent()

            BuilderTargetType.GAME -> """
                Generate a COMPLETE, immediately playable, single-file HTML5 Canvas/DOM mini-game (`<!DOCTYPE html><html>...</html>`).
                Requirements:
                - Include `<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">` inside `<style>` sized cleanly to fit inside a mobile portrait WebView (`100vw` x `100vh`) without awkward scrolling.
                - Support BOTH touch/pointer tap/drag controls AND mouse/keyboard controls cleanly.
                - Include a crisp Start/Play HUD, live Score display, sound-free smooth animation loop (`requestAnimationFrame`), and instant Play Again / Restart button.
                - Zero external assets or CDN dependencies — draw graphics cleanly with Canvas 2D / SVG / CSS.
                - Output ONLY raw HTML starting with `<!DOCTYPE html>` and ending with `</html>` (no prose before or after).
            """.trimIndent()

            BuilderTargetType.ANDROID_APP -> """
                Generate a COMPLETE, idiomatic Android Jetpack Compose (Material 3) Kotlin source file for the requested app feature.
                Requirements:
                - Use Material 3 (`androidx.compose.material3.*`), `remember`/`mutableStateOf` or `ViewModel` state patterns, `Modifier.fillMaxSize()`, and clean accessibility `contentDescription`.
                - Include package declaration (`package com.example.generated`), necessary imports, and well-structured `@Composable` functions.
                - Never use XML layouts or deprecated APIs.
                - Output ONLY clean Kotlin source code ready to copy into Android Studio (no extra markdown prose outside the code).
            """.trimIndent()
        }

        val fullPrompt = content {
            text(
                """
                $systemSpec

                User specification:
                $cleanPrompt
                """.trimIndent()
            )
        }

        return@withContext streamBuilderContent(fullPrompt, onPartialUpdate)
    }

    /**
     * Edits or debugs existing Builder Studio code using the same Gemini builder models
     * without starting over from scratch.
     */
    suspend fun reviseBuilderProject(
        targetType: BuilderTargetType,
        currentCode: String,
        instruction: String,
        isDebugFix: Boolean,
        languageMode: LanguageMode,
        onPartialUpdate: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val cleanCode = currentCode.trim()
        val cleanInstruction = instruction.trim()
        require(cleanCode.isNotEmpty()) { "Generate or paste project code before editing or debugging." }
        require(cleanInstruction.isNotEmpty()) { "Please describe what should be changed or fixed." }

        val taskHeader = if (isDebugFix) {
            "Debug and FIX all reported errors and warnings in the existing ${targetType.displayName} code."
        } else {
            "Apply the requested edit to the existing ${targetType.displayName} code while preserving all working functionality."
        }
        val outputFormat = when (targetType) {
            BuilderTargetType.WEBSITE, BuilderTargetType.GAME ->
                "Output ONLY the complete updated HTML starting with `<!DOCTYPE html>` and ending with `</html>`. Zero external CDN dependencies."
            BuilderTargetType.ANDROID_APP ->
                "Output ONLY the complete updated Kotlin Jetpack Compose (Material 3) source file starting with `package ...`. No XML layouts, no TODO() stubs, no dynamic code loading."
        }

        val fullPrompt = content {
            text(
                """
                $taskHeader
                Language preference for visible UI text: ${languageMode.displayName}.
                $outputFormat

                Change / fix request:
                $cleanInstruction

                Existing code:
                $cleanCode
                """.trimIndent()
            )
        }

        return@withContext streamBuilderContent(fullPrompt, onPartialUpdate)
    }

    private suspend fun streamBuilderContent(
        fullPrompt: Content,
        onPartialUpdate: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val accumulated = StringBuilder()

        suspend fun streamFrom(model: GenerativeModel, timeoutMs: Long) {
            withTimeout(timeoutMs) {
                model.generateContentStream(fullPrompt).collect { chunk ->
                    val delta = chunk.text.orEmpty()
                    if (delta.isNotEmpty()) {
                        accumulated.append(delta)
                        onPartialUpdate(KhizrMediaDocumentHelper.stripMarkdownCodeFences(accumulated.toString()))
                    }
                }
            }
        }

        var primaryFailure: Exception? = null
        var shouldFailOver = false
        try {
            streamFrom(primaryBuilderModel, 45_000L)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (accumulated.isNotEmpty()) {
                return@withContext KhizrMediaDocumentHelper.stripMarkdownCodeFences(accumulated.toString())
            }
            primaryFailure = e
            shouldFailOver = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (accumulated.isNotEmpty()) {
                return@withContext KhizrMediaDocumentHelper.stripMarkdownCodeFences(accumulated.toString())
            }
            if (!isTransientAiFailure(e)) throw e
            primaryFailure = e
            shouldFailOver = true
        }

        if (shouldFailOver) {
            try {
                streamFrom(fallbackBuilderModel, 50_000L)
            } catch (e: TimeoutCancellationException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (fallbackEx: Exception) {
                throw primaryFailure ?: fallbackEx
            }
        }

        KhizrMediaDocumentHelper.stripMarkdownCodeFences(accumulated.toString())
    }

    /**
     * Generates streaming Creative Studio copy or AI video production workflows using the
     * existing primary/fallback Gemini models without polluting active chat history.
     */
    suspend fun generateCreativeText(
        prompt: String,
        onPartialUpdate: (String) -> Unit
    ): String {
        val clean = prompt.trim()
        require(clean.isNotEmpty()) { "Please enter a creative brief first." }
        val payload = content {
            text(clean)
        }
        return streamMultimodalContent(
            payload = payload,
            primaryTimeoutMs = 35_000L,
            fallbackTimeoutMs = 40_000L,
            onPartialUpdate = onPartialUpdate
        )
    }

    private suspend fun streamMultimodalContent(
        payload: Content,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        onPartialUpdate: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val accumulated = StringBuilder()

        suspend fun streamVision(model: GenerativeModel, timeoutMs: Long) {
            withTimeout(timeoutMs) {
                model.generateContentStream(payload).collect { chunk ->
                    val delta = chunk.text.orEmpty()
                    if (delta.isNotEmpty()) {
                        accumulated.append(delta)
                        onPartialUpdate(accumulated.toString())
                    }
                }
            }
        }

        var primaryFailure: Exception? = null
        var shouldFailOver = false
        try {
            streamVision(primaryModel, primaryTimeoutMs)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (accumulated.isNotEmpty()) return@withContext accumulated.toString().trim()
            primaryFailure = e
            shouldFailOver = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (accumulated.isNotEmpty()) return@withContext accumulated.toString().trim()
            if (!isTransientAiFailure(e)) throw e
            primaryFailure = e
            shouldFailOver = true
        }

        if (shouldFailOver) {
            try {
                streamVision(fastFallbackModel, fallbackTimeoutMs)
            } catch (e: TimeoutCancellationException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (fallbackEx: Exception) {
                throw primaryFailure ?: fallbackEx
            }
        }

        accumulated.toString().trim()
    }

    suspend fun transcribeAudio(
        wavBytes: ByteArray,
        languageMode: LanguageMode
    ): AudioTranscriptionResult = withContext(Dispatchers.IO) {
        val directive = buildTranscriptionDirective(languageMode)
        val audioContent = content {
            inlineData(wavBytes, "audio/wav")
            text(directive)
        }

        val jsonText = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                primaryTranscriptionModel.generateContent(audioContent).text
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary audio transcription timed out; retrying with fallback model.", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                fallbackTranscriptionModel.generateContent(audioContent).text
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.e(TAG, "Primary audio transcription hit transient error; retrying with fallback model.", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                fallbackTranscriptionModel.generateContent(audioContent).text
            }
        }

        val rawText = jsonText?.trim().orEmpty()
        if (rawText.isEmpty()) {
            return@withContext AudioTranscriptionResult(
                transcript = "",
                diagnosticReason = "Transcription engine returned an empty payload."
            )
        }

        parseTranscriptionJson(rawText)
    }

    /**
     * Produces a structured, validated Phase 1 app-launch intent using Gemini JSON schema.
     * Never executes arbitrary AI text; returns an unprivileged app name query for the
     * Android execution layer ([com.example.smart.KhizrAppCommandEngine]) to verify.
     */
    suspend fun classifyAppLaunchIntent(
        userPrompt: String,
        installedAppNames: List<String>
    ): StructuredAppIntent? = withContext(Dispatchers.IO) {
        val sampleApps = installedAppNames.take(60).joinToString(", ")
        val classifierPrompt = """
            Determine if the user's message (English, Roman Urdu, or Urdu script) is requesting to open/launch an Android app on their phone.
            Installed app examples: [$sampleApps]
            User message: "$userPrompt"
            Return JSON with action='OPEN_APP' and appQuery=<app name> ONLY if they clearly want to open/launch an app; otherwise action='NONE' and appQuery=''.
        """.trimIndent()

        val rawJson = runCatching {
            withTimeout(8_000L) {
                appIntentClassifierModel.generateContent(classifierPrompt).text
            }
        }.getOrNull()?.trim().orEmpty()

        if (rawJson.isEmpty()) return@withContext null
        parseStructuredAppIntentJson(rawJson)
    }

    internal fun parseStructuredAppIntentJson(rawJson: String): StructuredAppIntent? {
        val cleaned = rawJson
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val fields = parseFlatJsonObject(cleaned) ?: return null
        val action = fields["action"]?.trim()?.uppercase().orEmpty()
        val appQuery = fields["appQuery"]?.trim().orEmpty()
        return if (action == "OPEN_APP" && appQuery.isNotBlank()) {
            StructuredAppIntent(action = action, appQuery = appQuery)
        } else {
            null
        }
    }

    /**
     * Plans Play-safe Intent & device automation steps via Gemini structured JSON output.
     * Gemini produces data-only steps; KhizrAutomationEngine launches official Intents & enforces user confirmation.
     */
    suspend fun planAutomationSteps(
        userPrompt: String,
        installedAppNames: List<String>
    ): List<AutomationStep>? {
        return planAutomationStepsWithClarification(userPrompt, installedAppNames)
            .steps
            .takeIf { it.isNotEmpty() }
    }

    suspend fun planAutomationStepsWithClarification(
        userPrompt: String,
        installedAppNames: List<String>
    ): AutomationPlannerResult = withContext(Dispatchers.IO) {
        val sampleApps = installedAppNames.take(50).joinToString(", ")
        val allowedStepNames =
            "OPEN_APP, OPEN_CONTACT_WHATSAPP, READ_LATEST_MESSAGE, PREPARE_CONTACT_REPLY, CALL_CONTACT, UNDERSTAND_SCREEN, WEATHER_QUERY, WEATHER_COMPARE, SEARCH_YOUTUBE, SEARCH_MAPS, SEARCH_WEB, SEARCH_PLAY_STORE, SEARCH_MUSIC, COMPOSE_WHATSAPP, COMPOSE_EMAIL, COMPOSE_SMS, DIAL_NUMBER_DRAFT, SET_ALARM, SET_TIMER, ADD_CALENDAR_EVENT, SAVE_NOTE, SAVE_TODO, CHECK_DEVICE_STATUS, SET_VOLUME, SET_BRIGHTNESS, SET_DND, SET_TORCH, OPEN_WIFI_PANEL, OPEN_BLUETOOTH_SETTINGS"
        val plannerPrompt = """
            Understand the user's real intention (English, Roman Urdu, or Urdu).
            If they are requesting Android app/search Intents, alarms, timers, calendar reminders, notes/to-dos, WhatsApp/Email/SMS/dialer drafts, or hardware/device controls:
            - If a critical required parameter is missing or ambiguous (e.g. alarm without time, timer without duration, dial without phone number, message draft without text), set shouldAutomate=false, needsClarification=true, clarifyingActionType=<type>, and a short clear clarificationQuestion in their language.
            - Otherwise break the goal into ordered steps using ONLY: $allowedStepNames (set needsClarification=false).
            Installed apps: [$sampleApps]
            User message: "$userPrompt"
            If this is purely a general knowledge/conversation question, set shouldAutomate=false, needsClarification=false, and steps=[].
        """.trimIndent()

        val rawJson = runCatching {
            withTimeout(10_000L) {
                automationPlannerModel.generateContent(plannerPrompt).text
            }
        }.getOrNull()?.trim().orEmpty()

        if (rawJson.isEmpty()) return@withContext AutomationPlannerResult()
        parseStructuredPlannerResult(rawJson)
    }

    internal fun parseStructuredAutomationJson(rawJson: String): List<AutomationStep>? {
        return parseStructuredPlannerResult(rawJson).steps.takeIf { it.isNotEmpty() }
    }

    internal fun parseStructuredPlannerResult(rawJson: String): AutomationPlannerResult {
        val cleaned = rawJson
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val needsClarification = Regex("\"needsClarification\"\\s*:\\s*(true|false)", RegexOption.IGNORE_CASE)
            .find(cleaned)?.groupValues?.getOrNull(1)?.lowercase() == "true"

        if (needsClarification) {
            val outerFields = parseFlatJsonObject(cleaned)
            val question = outerFields?.get("clarificationQuestion")?.trim().orEmpty()
            val actionType = outerFields?.get("clarifyingActionType")?.trim()?.uppercase()?.let { name ->
                runCatching { AutomationActionType.valueOf(name) }.getOrNull()
            }
            if (question.isNotBlank()) {
                return AutomationPlannerResult(
                    steps = emptyList(),
                    clarificationQuestion = question,
                    clarifyingActionType = actionType
                )
            }
        }

        val shouldMatch = Regex("\"shouldAutomate\"\\s*:\\s*(true|false)", RegexOption.IGNORE_CASE)
            .find(cleaned)?.groupValues?.getOrNull(1)?.lowercase()
        if (shouldMatch != "true") return AutomationPlannerResult()

        val stepsKeyIdx = cleaned.indexOf("\"steps\"")
        if (stepsKeyIdx < 0) return AutomationPlannerResult()
        val bracketStart = cleaned.indexOf('[', stepsKeyIdx)
        val bracketEnd = cleaned.lastIndexOf(']')
        if (bracketStart < 0 || bracketEnd <= bracketStart) return AutomationPlannerResult()

        val arrayBody = cleaned.substring(bracketStart + 1, bracketEnd)
        val objectChunks = mutableListOf<String>()
        var depth = 0
        var inQuotes = false
        var escaped = false
        var objStart = -1

        for (i in arrayBody.indices) {
            val ch = arrayBody[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inQuotes) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inQuotes = !inQuotes
                continue
            }
            if (!inQuotes) {
                if (ch == '{') {
                    if (depth == 0) objStart = i
                    depth++
                } else if (ch == '}') {
                    depth--
                    if (depth == 0 && objStart >= 0) {
                        objectChunks.add(arrayBody.substring(objStart, i + 1))
                        objStart = -1
                    }
                }
            }
        }

        val parsedSteps = mutableListOf<AutomationStep>()
        for ((idx, chunk) in objectChunks.take(6).withIndex()) {
            val fields = parseFlatJsonObject(chunk) ?: continue
            val typeStr = fields["type"]?.trim()?.uppercase().orEmpty()
            val actionType = runCatching { AutomationActionType.valueOf(typeStr) }.getOrNull() ?: continue
            val arg = fields["argument"]?.trim().orEmpty()
            val num = fields["numericArg"]?.trim()?.toIntOrNull()
            val boolVal = fields["boolArg"]?.trim()?.lowercase()?.let {
                when (it) {
                    "true" -> true
                    "false" -> false
                    else -> null
                }
            }
            val desc = when (actionType) {
                AutomationActionType.OPEN_APP -> "Open ${arg.ifBlank { "app" }}"
                AutomationActionType.OPEN_CONTACT_WHATSAPP -> "Open WhatsApp chat with ${arg.ifBlank { "contact" }}"
                AutomationActionType.READ_LATEST_MESSAGE -> "Read latest notification message${if (arg.isNotBlank()) " ($arg)" else ""}"
                AutomationActionType.PREPARE_CONTACT_REPLY -> "Prepare reply draft: \"$arg\""
                AutomationActionType.CALL_CONTACT -> "Open Dialer for contact ${arg.ifBlank { "selected contact" }}"
                AutomationActionType.UNDERSTAND_SCREEN -> "Analyze active screen: ${arg.ifBlank { "Current screen" }}"
                AutomationActionType.WEATHER_QUERY -> "Check live weather: ${arg.ifBlank { "Current location" }}"
                AutomationActionType.WEATHER_COMPARE -> "Compare weather: $arg"
                AutomationActionType.SEARCH_YOUTUBE -> "Search YouTube for \"$arg\""
                AutomationActionType.SEARCH_MAPS -> "Search Maps for \"$arg\""
                AutomationActionType.SEARCH_WEB -> "Search Web for \"$arg\""
                AutomationActionType.SEARCH_PLAY_STORE -> "Search Play Store for \"$arg\""
                AutomationActionType.SEARCH_MUSIC -> "Search Spotify / Music for \"$arg\""
                AutomationActionType.COMPOSE_WHATSAPP -> "Prepare WhatsApp draft: \"$arg\""
                AutomationActionType.COMPOSE_EMAIL -> "Prepare Email draft: \"$arg\""
                AutomationActionType.COMPOSE_SMS -> "Prepare SMS draft: \"$arg\""
                AutomationActionType.DIAL_NUMBER_DRAFT -> "Open Dialer for $arg"
                AutomationActionType.SET_ALARM -> {
                    val encoded = num ?: 700
                    String.format(java.util.Locale.US, "Set alarm for %02d:%02d", (encoded / 100).coerceIn(0, 23), (encoded % 100).coerceIn(0, 59))
                }
                AutomationActionType.SET_TIMER -> "Start ${num ?: 300}s timer"
                AutomationActionType.ADD_CALENDAR_EVENT -> "Add Calendar reminder: \"$arg\""
                AutomationActionType.SAVE_NOTE -> "Save note: \"$arg\""
                AutomationActionType.SAVE_TODO -> "Add to To-Do list: \"$arg\""
                AutomationActionType.CHECK_DEVICE_STATUS -> "Check live battery, storage & network status"
                AutomationActionType.SET_VOLUME -> "Set media volume to ${num ?: 50}%"
                AutomationActionType.SET_BRIGHTNESS -> "Set brightness to ${num ?: 50}%"
                AutomationActionType.SET_DND -> if (boolVal == true) "Enable Do Not Disturb" else "Disable Do Not Disturb"
                AutomationActionType.SET_TORCH -> if (boolVal == true) "Turn ON flashlight" else "Turn OFF flashlight"
                AutomationActionType.OPEN_WIFI_PANEL -> "Open Wi-Fi Quick Panel"
                AutomationActionType.OPEN_BLUETOOTH_SETTINGS -> "Open Bluetooth Settings"
            }
            val needsConfirm = actionType == AutomationActionType.COMPOSE_WHATSAPP ||
                actionType == AutomationActionType.COMPOSE_EMAIL ||
                actionType == AutomationActionType.COMPOSE_SMS ||
                actionType == AutomationActionType.DIAL_NUMBER_DRAFT ||
                actionType == AutomationActionType.PREPARE_CONTACT_REPLY ||
                actionType == AutomationActionType.CALL_CONTACT

            parsedSteps.add(
                AutomationStep(
                    id = idx + 1,
                    type = actionType,
                    description = desc,
                    argument = arg,
                    numericArg = num,
                    boolArg = boolVal,
                    requiresConfirmation = needsConfirm
                )
            )
        }
        return AutomationPlannerResult(steps = parsedSteps)
    }

    internal fun parseTranscriptionJson(rawJson: String): AudioTranscriptionResult {
        val cleaned = rawJson
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val fields = parseFlatJsonObject(cleaned)
        if (fields == null) {
            runCatching { Log.w(TAG, "Unexpected non-JSON transcription output (len=${rawJson.length})") }
            return AudioTranscriptionResult(
                transcript = "",
                diagnosticReason = "Malformed transcription response from Gemini."
            )
        }

        val transcript = fields["transcript"]?.trim().orEmpty()
        val detectedLanguage = fields["detectedLanguage"]?.trim().orEmpty()
        val diagnosticReason = fields["diagnosticReason"]?.trim().orEmpty()
        return AudioTranscriptionResult(
            transcript = transcript,
            detectedLanguage = detectedLanguage,
            diagnosticReason = diagnosticReason
        )
    }

    private fun parseFlatJsonObject(input: String): Map<String, String?>? {
        var idx = 0
        val n = input.length

        fun skipWs() {
            while (idx < n && input[idx].isWhitespace()) idx++
        }

        fun readJsonString(): String? {
            if (idx >= n || input[idx] != '"') return null
            idx++
            val sb = StringBuilder()
            while (idx < n) {
                val ch = input[idx++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (idx >= n) return null
                        when (val esc = input[idx++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (idx + 4 > n) return null
                                val code = input.substring(idx, idx + 4).toIntOrNull(16) ?: return null
                                sb.append(code.toChar())
                                idx += 4
                            }
                            else -> return null
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            return null
        }

        skipWs()
        if (idx >= n || input[idx] != '{') return null
        idx++
        skipWs()

        val result = mutableMapOf<String, String?>()
        if (idx < n && input[idx] == '}') {
            idx++
            skipWs()
            return if (idx == n) result else null
        }

        while (idx < n) {
            skipWs()
            val key = readJsonString() ?: return null
            skipWs()
            if (idx >= n || input[idx] != ':') return null
            idx++
            skipWs()
            if (idx >= n) return null

            val value: String? = when {
                input[idx] == '"' -> readJsonString() ?: return null
                input.startsWith("null", idx) -> {
                    idx += 4
                    null
                }
                input.startsWith("true", idx) -> {
                    idx += 4
                    "true"
                }
                input.startsWith("false", idx) -> {
                    idx += 5
                    "false"
                }
                input[idx] == '[' -> {
                    val start = idx
                    var arrDepth = 0
                    var inArrQuote = false
                    var arrEscaped = false
                    while (idx < n) {
                        val c = input[idx++]
                        if (arrEscaped) {
                            arrEscaped = false
                        } else if (c == '\\' && inArrQuote) {
                            arrEscaped = true
                        } else if (c == '"') {
                            inArrQuote = !inArrQuote
                        } else if (!inArrQuote) {
                            if (c == '[') arrDepth++
                            else if (c == ']') {
                                arrDepth--
                                if (arrDepth == 0) break
                            }
                        }
                    }
                    if (arrDepth != 0) return null
                    input.substring(start, idx)
                }
                input[idx] == '-' || input[idx].isDigit() -> {
                    val start = idx
                    while (idx < n && input[idx] !in charArrayOf(',', '}', ' ', '\t', '\r', '\n')) {
                        idx++
                    }
                    input.substring(start, idx)
                }
                else -> return null
            }

            result[key] = value
            skipWs()
            if (idx >= n) return null
            when (input[idx]) {
                ',' -> idx++
                '}' -> {
                    idx++
                    skipWs()
                    return if (idx == n) result else null
                }
                else -> return null
            }
        }
        return null
    }

    internal fun sanitizeHistory(history: List<ChatMessageEntity>): List<Content> {
        val recent = history.takeLast(18)
        val alternating = mutableListOf<Content>()
        var expectUser = true

        for (msg in recent) {
            val text = msg.content.trim()
            if (text.isEmpty()) continue
            if (msg.isUser) {
                if (expectUser) {
                    alternating.add(content(role = "user") { text(text) })
                    expectUser = false
                } else if (alternating.isNotEmpty()) {
                    alternating[alternating.lastIndex] = content(role = "user") { text(text) }
                }
            } else if (!expectUser) {
                alternating.add(content(role = "model") { text(text) })
                expectUser = true
            }
        }

        if (alternating.isNotEmpty() && !expectUser) {
            alternating.removeAt(alternating.lastIndex)
        }
        return alternating
    }

    internal fun buildVoiceTurnHint(isVoiceTurn: Boolean): String = if (isVoiceTurn) {
        "This is a live spoken voice conversation. Reply concisely and naturally as spoken audio with clear punctuation, no markdown symbols, no bullet lists, no tables, and no asterisks."
    } else {
        ""
    }

    internal fun buildSystemInstruction(
        languageMode: LanguageMode,
        responseStyle: ResponseStyle = ResponseStyle.GENERAL,
        userDisplayName: String? = null,
        isVoiceTurn: Boolean = false
    ): String {
        val cleanName = userDisplayName?.trim().orEmpty()
        val namePart = if (cleanName.isNotEmpty() && !cleanName.equals("Friend", ignoreCase = true)) {
            "The user's preferred name is \"$cleanName\". Address them respectfully as \"$cleanName\" when greeting or referring to them."
        } else {
            ""
        }
        val langPart = when (languageMode) {
            LanguageMode.AUTO -> ""
            LanguageMode.ENGLISH -> "Respond in clear, refined English."
            LanguageMode.ROMAN_URDU -> "Respond in polite, natural Roman Urdu written in Latin script."
            LanguageMode.URDU -> "Respond strictly in proper Urdu script (اردو)."
        }
        val stylePart = if (responseStyle == ResponseStyle.GENERAL) {
            ""
        } else {
            responseStyle.promptDirective
        }
        val voicePart = buildVoiceTurnHint(isVoiceTurn)
        return listOf(namePart, langPart, stylePart, voicePart).filter { it.isNotBlank() }.joinToString(" ")
    }

    private fun buildPromptWithLanguageDirective(
        userPrompt: String,
        languageMode: LanguageMode,
        responseStyle: ResponseStyle = ResponseStyle.GENERAL,
        userDisplayName: String? = null,
        isVoiceTurn: Boolean = false
    ): String {
        val combined = buildSystemInstruction(languageMode, responseStyle, userDisplayName, isVoiceTurn)
        return if (combined.isBlank()) userPrompt else "[Assistant Directive: $combined]\n$userPrompt"
    }

    private fun buildTranscriptionDirective(languageMode: LanguageMode): String {
        val langRule = when (languageMode) {
            LanguageMode.AUTO ->
                "The speaker may speak English, Urdu, or Roman Urdu. Transcribe verbatim in the natural script of what was spoken (English in Latin script; Urdu in Urdu script or Roman Urdu)."
            LanguageMode.ENGLISH ->
                "Transcribe the spoken English verbatim."
            LanguageMode.ROMAN_URDU ->
                "Transcribe the spoken Urdu or English verbatim using Latin (Roman Urdu) script."
            LanguageMode.URDU ->
                "Transcribe the spoken Urdu verbatim in proper Urdu script (اردو)."
        }
        return "You are a precise speech-to-text transcriber. Listen carefully to the attached WAV audio and transcribe ONLY the exact human words spoken. Do NOT answer or converse with the speaker. $langRule If the audio contains only silence, static, or unintelligible noise with no human speech, return an empty string for transcript and explain factually what the audio sounded like in diagnosticReason."
    }
}
