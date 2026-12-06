package com.example.data.ai

import android.util.Log
import com.example.core.KhizrLatencyTracker
import com.example.core.LatencyStage
import com.example.data.local.ChatMessageEntity
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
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
    suspend fun warmUp() = withContext(Dispatchers.IO) {
        runCatching {
            primaryModel
            fastFallbackModel
        }.onFailure { err ->
            Log.d(TAG, "AI warmUp deferred until App Check/Firebase init: ${err.message}")
        }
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
        onPartialUpdate: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val formattedPrompt = buildPromptWithLanguageDirective(userPrompt, languageMode, responseStyle)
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

    internal fun parseTranscriptionJson(rawJson: String): AudioTranscriptionResult {
        val cleaned = rawJson
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val fields = parseFlatJsonObject(cleaned)
        if (fields == null) {
            runCatching { Log.w(TAG, "Unexpected non-JSON transcription output: $rawJson") }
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

    private fun buildPromptWithLanguageDirective(
        userPrompt: String,
        languageMode: LanguageMode,
        responseStyle: ResponseStyle = ResponseStyle.GENERAL
    ): String {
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
        val combined = listOf(langPart, stylePart).filter { it.isNotBlank() }.joinToString(" ")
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
