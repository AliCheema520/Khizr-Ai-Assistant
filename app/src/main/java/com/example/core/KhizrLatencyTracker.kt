package com.example.core

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "KhizrLatency"

enum class LatencyStage(val label: String) {
    WAKE_WORD_DETECTION("Wake-word detection"),
    MIC_INITIALIZATION("Microphone initialization"),
    SPEECH_RECOGNITION("Speech recognition"),
    COMMAND_SUBMISSION("Command submission"),
    GEMINI_FIRST_TOKEN("Gemini first-token"),
    GEMINI_COMPLETE("Complete AI response"),
    TTS_PLAYBACK_START("Text-to-speech playback")
}

data class KhizrLatencySnapshot(
    val wakeWordDetectionMs: Long? = null,
    val micInitMs: Long? = null,
    val speechRecognitionMs: Long? = null,
    val commandSubmissionMs: Long? = null,
    val geminiFirstTokenMs: Long? = null,
    val geminiCompleteMs: Long? = null,
    val ttsPlaybackStartMs: Long? = null
) {
    fun formatCompactSummary(): String = buildString {
        append("Wake: ${fmt(wakeWordDetectionMs)}")
        append(" • Mic: ${fmt(micInitMs)}")
        append(" • STT: ${fmt(speechRecognitionMs)}")
        append(" • Submit: ${fmt(commandSubmissionMs)}")
        append(" • 1st Token: ${fmt(geminiFirstTokenMs)}")
        append(" • Complete: ${fmt(geminiCompleteMs)}")
        append(" • TTS: ${fmt(ttsPlaybackStartMs)}")
    }

    private fun fmt(ms: Long?): String = if (ms == null) "—" else "${ms}ms"
}

/**
 * Lightweight, allocation-minimal monotonic timer for all 7 stages of KHIZR's voice & AI pipeline.
 */
object KhizrLatencyTracker {

    private val stageStartsNs = ConcurrentHashMap<LatencyStage, Long>()

    private val _snapshot = MutableStateFlow(KhizrLatencySnapshot())
    val snapshot: StateFlow<KhizrLatencySnapshot> = _snapshot.asStateFlow()

    fun markStart(stage: LatencyStage) {
        stageStartsNs[stage] = System.nanoTime()
    }

    fun markEnd(stage: LatencyStage): Long? {
        val startNs = stageStartsNs.remove(stage) ?: return null
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
        record(stage, elapsedMs)
        return elapsedMs
    }

    fun record(stage: LatencyStage, elapsedMs: Long) {
        val safeMs = elapsedMs.coerceAtLeast(0L)
        _snapshot.update { cur ->
            when (stage) {
                LatencyStage.WAKE_WORD_DETECTION -> cur.copy(wakeWordDetectionMs = safeMs)
                LatencyStage.MIC_INITIALIZATION -> cur.copy(micInitMs = safeMs)
                LatencyStage.SPEECH_RECOGNITION -> cur.copy(speechRecognitionMs = safeMs)
                LatencyStage.COMMAND_SUBMISSION -> cur.copy(commandSubmissionMs = safeMs)
                LatencyStage.GEMINI_FIRST_TOKEN -> cur.copy(geminiFirstTokenMs = safeMs)
                LatencyStage.GEMINI_COMPLETE -> cur.copy(geminiCompleteMs = safeMs)
                LatencyStage.TTS_PLAYBACK_START -> cur.copy(ttsPlaybackStartMs = safeMs)
            }
        }
        runCatching { Log.i(TAG, "${stage.label}: ${safeMs}ms") }
    }

    fun clearMarks() {
        stageStartsNs.clear()
    }
}
