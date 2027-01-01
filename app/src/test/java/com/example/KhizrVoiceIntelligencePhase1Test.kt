package com.example

import com.example.data.ai.KhizrAiRepository
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.voice.KhizrAlwaysActivePolicy
import com.example.voice.KhizrSpeechRecognizer
import com.example.voice.TrailingCommandCompleteness
import com.example.voice.VoiceConfirmationDecision
import com.example.voice.VoiceConfirmationMatcher
import com.example.voice.WakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KhizrVoiceIntelligencePhase1Test {

    @Test
    fun selectBestRecognitionMatch_prefersUrduScriptInUrduMode() {
        val best = KhizrSpeechRecognizer.selectBestRecognitionMatch(
            matches = listOf("open whatsapp", "واٹس ایپ کھولو"),
            languageMode = LanguageMode.URDU
        )
        assertEquals("واٹس ایپ کھولو", best)
    }

    @Test
    fun selectBestRecognitionMatch_prefersLatinScriptInEnglishAndRomanUrduModes() {
        val englishBest = KhizrSpeechRecognizer.selectBestRecognitionMatch(
            matches = listOf("میرا نام علی ہے", "my name is ali"),
            languageMode = LanguageMode.ENGLISH
        )
        val romanBest = KhizrSpeechRecognizer.selectBestRecognitionMatch(
            matches = listOf("واٹس ایپ کھولو", "whatsapp kholo"),
            languageMode = LanguageMode.ROMAN_URDU
        )
        assertEquals("my name is ali", englishBest)
        assertEquals("whatsapp kholo", romanBest)
    }

    @Test
    fun selectBestRecognitionMatch_prefersRicherPhraseAndBrandWord() {
        val richer = KhizrSpeechRecognizer.selectBestRecognitionMatch(
            matches = listOf("hi", "open youtube and search quran recitation"),
            languageMode = LanguageMode.ENGLISH
        )
        assertEquals("open youtube and search quran recitation", richer)

        val brand = KhizrSpeechRecognizer.selectBestRecognitionMatch(
            matches = listOf("hey there", "hey khizr"),
            languageMode = LanguageMode.ENGLISH
        )
        assertEquals("hey khizr", brand)
    }

    @Test
    fun selectBestRecognitionMatch_handlesEmptyAndSingleCandidate() {
        assertEquals("", KhizrSpeechRecognizer.selectBestRecognitionMatch(emptyList(), LanguageMode.AUTO))
        assertEquals("", KhizrSpeechRecognizer.selectBestRecognitionMatch(listOf("   "), LanguageMode.AUTO))
        assertEquals("open camera", KhizrSpeechRecognizer.selectBestRecognitionMatch(listOf("open camera"), LanguageMode.AUTO))
    }

    @Test
    fun normalizeRecognizedTranscript_fixesNewHomophonesAndWhitespace() {
        assertEquals(
            "Hey KHIZR open maps",
            KhizrSpeechRecognizer.normalizeRecognizedTranscript("  Hey   khezr   open maps  ", LanguageMode.ENGLISH)
        )
        assertEquals(
            "KHIZR what is the weather",
            KhizrSpeechRecognizer.normalizeRecognizedTranscript("khedar what is the weather", LanguageMode.ENGLISH)
        )
        assertEquals("KHIZR help", KhizrSpeechRecognizer.normalizeRecognizedTranscript("kizar help", LanguageMode.ROMAN_URDU))
        assertEquals("KHIZR help", KhizrSpeechRecognizer.normalizeRecognizedTranscript("khijar help", LanguageMode.ROMAN_URDU))
        assertEquals(
            "suno KHIZR time kya hai",
            KhizrSpeechRecognizer.normalizeRecognizedTranscript("suno kidhar time kya hai", LanguageMode.ROMAN_URDU)
        )
        assertEquals(
            "bhai KHIZR call ali",
            KhizrSpeechRecognizer.normalizeRecognizedTranscript("bhai kidhar call ali", LanguageMode.ROMAN_URDU)
        )
        assertEquals(
            "اے خِضر وقت بتائیں",
            KhizrSpeechRecognizer.normalizeRecognizedTranscript("اے khezr وقت بتائیں", LanguageMode.URDU)
        )
    }

    @Test
    fun watchdogConstants_giveIncompleteFragmentsMoreTimeThanCompleteSpeech() {
        assertTrue(
            KhizrSpeechRecognizer.END_OF_SPEECH_WATCHDOG_MS <
                KhizrSpeechRecognizer.END_OF_SPEECH_FRAGMENT_WATCHDOG_MS
        )
    }

    @Test
    fun evaluateTrailingCommand_detectsNewFragmentsAndConnectors() {
        val incompleteSamples = listOf(
            "remind me",
            "send message",
            "set alarm for",
            "set timer for",
            "whatsapp par",
            "youtube par",
            "ali ko",
            "email to",
            "search for",
            "میسج",
            "کال",
            "سرچ",
            "علی کو"
        )
        for (sample in incompleteSamples) {
            assertEquals(
                "Expected INCOMPLETE_FRAGMENT for '$sample'",
                TrailingCommandCompleteness.INCOMPLETE_FRAGMENT,
                KhizrAlwaysActivePolicy.evaluateTrailingCommand(sample)
            )
        }

        val completeSamples = listOf(
            "open whatsapp and message ali hello",
            "set alarm for 7 am tomorrow",
            "youtube par naat chalao",
            "واٹس ایپ کھولو"
        )
        for (sample in completeSamples) {
            assertEquals(
                "Expected COMPLETE for '$sample'",
                TrailingCommandCompleteness.COMPLETE,
                KhizrAlwaysActivePolicy.evaluateTrailingCommand(sample)
            )
        }
    }

    @Test
    fun voiceConfirmationMatcher_handlesNewRomanUrduAndUrduPhrases() {
        val approvals = listOf("kar dein", "ji han", "ji haan", "bilkul karo", "کر دیں", "ٹھیک ہے")
        for (phrase in approvals) {
            assertEquals(
                "Expected APPROVED for '$phrase'",
                VoiceConfirmationDecision.APPROVED,
                VoiceConfirmationMatcher.evaluate(phrase)
            )
        }

        val rejections = listOf("cancel kar do", "rehne dein", "chor do", "رہنے دو", "رہنے دیں")
        for (phrase in rejections) {
            assertEquals(
                "Expected REJECTED for '$phrase'",
                VoiceConfirmationDecision.REJECTED,
                VoiceConfirmationMatcher.evaluate(phrase)
            )
        }
    }

    @Test
    fun wakeWordMatcher_matchesNewVariantsWithoutBareFalsePositives() {
        val positives = mapOf(
            "hey khezr open camera" to "open camera",
            "khizr ji time kya hai" to "time kya hai",
            "اے خِضر موسم بتائیں" to "موسم بتائیں",
            "ہیلو خِضر" to "",
            "سنو خِضر یوٹیوب کھولو" to "یوٹیوب کھولو"
        )
        for ((input, expectedTrailing) in positives) {
            val result = WakeWordMatcher.match(input)
            assertTrue("Expected triggered for '$input'", result.triggered)
            assertEquals(expectedTrailing, result.trailingCommand)
        }

        assertFalse(WakeWordMatcher.match("caesar salad recipe").triggered)
        assertFalse(WakeWordMatcher.match("hand me the scissor").triggered)
    }

    @Test
    fun buildSystemInstruction_appendsVoiceHintOnlyForVoiceTurns() {
        val repo = KhizrAiRepository()
        val textMode = repo.buildSystemInstruction(
            languageMode = LanguageMode.ENGLISH,
            responseStyle = ResponseStyle.GENERAL,
            userDisplayName = "Ali",
            isVoiceTurn = false
        )
        val voiceMode = repo.buildSystemInstruction(
            languageMode = LanguageMode.ENGLISH,
            responseStyle = ResponseStyle.GENERAL,
            userDisplayName = "Ali",
            isVoiceTurn = true
        )
        assertFalse(textMode.contains("live spoken voice conversation"))
        assertTrue(voiceMode.contains("live spoken voice conversation"))
        assertTrue(voiceMode.contains("no markdown"))
    }
}
