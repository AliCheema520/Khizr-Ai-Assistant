package com.example.data.ai

import android.util.Log
import com.example.data.local.ChatMessageEntity
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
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
 * Firebase AI Logic (Gemini 3.8 Flash with automatic fast fallback to Gemini 3.5 Flash-Lite).
 */
class KhizrAiRepository {

    private val systemPrompt: Content by lazy {
        content {
            text(
                """
                You are KHIZR (written خِضر in Urdu script), a refined, intelligent, respectful, and calm personal AI assistant inspired by JARVIS.
                Core personality:
                - Address the user with dignified respect and warmth (like a composed executive AI aide).
                - Be concise, articulate, and immediately helpful — your replies are displayed in a sleek HUD and often spoken aloud via voice synthesis.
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

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                temperature = 0.7f
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            requestOptions = RequestOptions(timeoutInMillis = 30_000L),
            systemInstruction = systemPrompt
        )
    }

    private val fastFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                temperature = 0.7f
                maxOutputTokens = 2048
            },
            requestOptions = RequestOptions(timeoutInMillis = 25_000L),
            systemInstruction = systemPrompt
        )
    }

    /**
     * Dedicated transcription-only model (temperature 0.0, no conversational persona or history)
     * so audio recognition stays accurate and returns a clean transcript BEFORE sending to Gemini chat.
     */
    private val primaryTranscriptionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                temperature = 0.0f
                maxOutputTokens = 1024
                responseMimeType = "application/json"
                responseSchema = transcriptionSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            requestOptions = RequestOptions(timeoutInMillis = 30_000L)
        )
    }

    private val fallbackTranscriptionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                temperature = 0.0f
                maxOutputTokens = 1024
                responseMimeType = "application/json"
                responseSchema = transcriptionSchema
            },
            requestOptions = RequestOptions(timeoutInMillis = 25_000L)
        )
    }

    /**
     * Generates a multi-turn text response on Dispatchers.IO using sanitized alternating history.
     * Streams tokens via [onPartialUpdate], and automatically falls back to gemini-3.5-flash-lite
     * if the primary stream times out or fails before emitting any tokens.
     */
    suspend fun generateReply(
        history: List<ChatMessageEntity>,
        userPrompt: String,
        languageMode: LanguageMode,
        responseStyle: ResponseStyle = ResponseStyle.GENERAL,
        onPartialUpdate: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val sanitizedHistory = sanitizeHistory(history)
        val formattedPrompt = buildPromptWithLanguageDirective(userPrompt, languageMode, responseStyle)
        val accumulated = StringBuilder()

        var primaryFailure: Exception? = null

        try {
            val chat = primaryModel.startChat(history = sanitizedHistory)
            withTimeout(30_000L) {
                chat.sendMessageStream(formattedPrompt).collect { chunk ->
                    val chunkText = chunk.text.orEmpty()
                    if (chunkText.isNotEmpty()) {
                        accumulated.append(chunkText)
                        onPartialUpdate(accumulated.toString())
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            if (accumulated.isNotEmpty()) {
                Log.w(TAG, "Primary stream timed out after partial output; keeping received text.", e)
                return@withContext accumulated.toString().trim()
            }
            Log.w(TAG, "Primary stream timed out before first token; retrying with fallback model.", e)
            primaryFailure = e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (accumulated.isNotEmpty()) {
                Log.w(TAG, "Primary stream interrupted after partial output; keeping received text.", e)
                return@withContext accumulated.toString().trim()
            }
            Log.e(TAG, "Primary model failed before first token; retrying with fallback model.", e)
            primaryFailure = e
        }

        if (primaryFailure != null || accumulated.isBlank()) {
            try {
                val fallbackResponse = withTimeout(25_000L) {
                    val fallbackChat = fastFallbackModel.startChat(history = sanitizedHistory)
                    fallbackChat.sendMessage(formattedPrompt)
                }
                val fallbackText = fallbackResponse.text.orEmpty().trim()
                if (fallbackText.isNotEmpty()) {
                    onPartialUpdate(fallbackText)
                    return@withContext fallbackText
                }
            } catch (e: TimeoutCancellationException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (fallbackEx: Exception) {
                Log.e(TAG, "Fallback model also failed.", fallbackEx)
                throw primaryFailure ?: fallbackEx
            }
        }

        accumulated.toString().trim()
    }

    /**
     * Step 1 of the Gemini Audio STT pipeline: transcribes raw WAV audio into text ONLY,
     * returning the exact recognized transcript (or a factual diagnosticReason if no speech was found).
     * Never mixes assistant replies into the transcription step so the UI can display
     * the recognized transcript on screen before sending it to Gemini chat.
     */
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
            withTimeout(30_000L) {
                primaryTranscriptionModel.generateContent(audioContent).text
            }
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Primary audio transcription timed out; retrying with fallback model.", e)
            withTimeout(25_000L) {
                fallbackTranscriptionModel.generateContent(audioContent).text
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Primary audio transcription failed; retrying with fallback model.", e)
            withTimeout(25_000L) {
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

    /**
     * Lightweight, dependency-free JSON object parser for flat string/null response payloads.
     * Supports standard JSON escapes including Unicode (\uXXXX) for Urdu script and runs
     * identically on Android runtime and pure JVM unit tests.
     */
    private fun parseFlatJsonObject(input: String): Map<String, String?>? {
        var idx = 0
        val n = input.length

        fun skipWs() {
            while (idx < n && input[idx].isWhitespace()) idx++
        }

        fun readJsonString(): String? {
            if (idx >= n || input[idx] != '"') return null
            idx++ // opening quote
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
        idx++ // opening brace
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
            idx++ // colon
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

    /**
     * Ensures chat history strictly alternates user -> model, starts with user,
     * and ends with model so unanswered turns from prior failures never misalign or break startChat().
     */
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
