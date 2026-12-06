package com.example

import com.example.data.ai.KhizrAiRepository
import com.example.data.local.ChatMessageEntity
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.voice.KhizrAudioRecorder
import com.example.voice.KhizrNeuralTtsFallback
import com.example.voice.KhizrPronunciation
import com.example.voice.KhizrSpeechRecognizer
import com.example.voice.WakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class KhizrPerformanceBenchmarkTest {

    @Test
    fun `benchmark current pipeline stages and configuration budgets`() {
        // 1. Wake-word detection matcher throughput (1,000 samples)
        val wakeSamples = listOf(
            "Hey KHIZR, aaj ka weather kaisa hai",
            "hey kidhar plan my day",
            "اے خضر میرا شیڈول بتاؤ",
            "random ambient conversation"
        )
        val wakeStartNs = System.nanoTime()
        var wakeHits = 0
        repeat(250) {
            for (sample in wakeSamples) {
                if (WakeWordMatcher.match(sample).triggered) wakeHits++
            }
        }
        val wake1000Ms = (System.nanoTime() - wakeStartNs) / 1_000_000.0
        assertEquals(750, wakeHits)

        // 2. Speech recognition locale resolution under en-PK system locale
        val originalLocale = Locale.getDefault()
        val resolvedAutoUnderEnPk: String
        try {
            Locale.setDefault(Locale.forLanguageTag("en-PK"))
            resolvedAutoUnderEnPk = KhizrSpeechRecognizer.resolveLocaleTag(LanguageMode.AUTO)
        } finally {
            Locale.setDefault(originalLocale)
        }

        // 3. Mic / AudioRecord WAV + quiet normalization latency (1.5s 16kHz PCM buffer)
        val recorder = KhizrAudioRecorder()
        val pcm1500ms = ByteArray(16_000 * 2 * 3 / 2) { (it % 95).toByte() }
        val audioStartNs = System.nanoTime()
        repeat(20) {
            val normalized = recorder.normalizePcmIfQuiet(pcm1500ms)
            recorder.encodePcmToWav(normalized, 16_000, 1, 16)
        }
        val audioEncode20xMs = (System.nanoTime() - audioStartNs) / 1_000_000.0

        // 4. AI repository history sanitization (20-turn memory, 500 runs)
        val aiRepo = KhizrAiRepository()
        val sampleHistory = (1..20).map { idx ->
            ChatMessageEntity(
                id = idx.toLong(),
                sessionId = 1L,
                role = if (idx % 2 == 1) ChatMessageEntity.ROLE_USER else ChatMessageEntity.ROLE_MODEL,
                content = "Sample turn $idx: Assalam-o-Alaikum KHIZR, organize my priorities."
            )
        }
        val sanitizeStartNs = System.nanoTime()
        repeat(500) {
            val sanitized = aiRepo.sanitizeHistory(sampleHistory)
            assertTrue(sanitized.isNotEmpty())
        }
        val aiSanitize500Ms = (System.nanoTime() - sanitizeStartNs) / 1_000_000.0

        // 5. TTS text formatting & WAV stripping throughput (500 runs)
        val ttsFallback = KhizrNeuralTtsFallback()
        val ttsPcm = ByteArray(24_000 * 2) { (it % 100).toByte() }
        val ttsWav = recorder.encodePcmToWav(ttsPcm, 24_000, 1, 16)
        val ttsStartNs = System.nanoTime()
        repeat(500) {
            KhizrPronunciation.formatForGeminiTts(
                "Assalam-o-Alaikum KHIZR, aap ka schedule tayyar hai. Style: ${ResponseStyle.GENERAL.displayName}",
                LanguageMode.ROMAN_URDU
            )
            ttsFallback.stripWavHeaderIfPresent(ttsWav, "audio/wav")
        }
        val ttsPrep500Ms = (System.nanoTime() - ttsStartNs) / 1_000_000.0

        // 6. Latency tracker 7-stage update throughput (1,000 updates)
        val trackerStartNs = System.nanoTime()
        repeat(1000) { iter ->
            val stage = com.example.core.LatencyStage.entries[iter % com.example.core.LatencyStage.entries.size]
            com.example.core.KhizrLatencyTracker.record(stage, iter.toLong())
        }
        val tracker1000Ms = (System.nanoTime() - trackerStartNs) / 1_000_000.0

        assertEquals("en-US", resolvedAutoUnderEnPk)

        println(
            "KHIZR_BENCHMARK | wake1000Ms=${"%.2f".format(wake1000Ms)} | " +
                "autoLocaleUnderEnPk=$resolvedAutoUnderEnPk | " +
                "audioEncode20xMs=${"%.2f".format(audioEncode20xMs)} | " +
                "aiSanitize500Ms=${"%.2f".format(aiSanitize500Ms)} | " +
                "ttsPrep500Ms=${"%.2f".format(ttsPrep500Ms)} | " +
                "tracker1000Ms=${"%.2f".format(tracker1000Ms)}"
        )
    }
}
