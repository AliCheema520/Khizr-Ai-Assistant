package com.example

import com.example.data.ai.KhizrAiRepository
import com.example.data.local.ChatMessageEntity
import com.example.voice.KhizrAudioRecorder
import com.google.firebase.ai.type.TextPart
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class KhizrCoreUnitTest {

    @Test
    fun `sanitizeHistory replaces unanswered user turn so model reply stays aligned`() {
        val repo = KhizrAiRepository()
        val raw = listOf(
            ChatMessageEntity(id = 1, sessionId = 1, role = ChatMessageEntity.ROLE_USER, content = "Failed prompt"),
            ChatMessageEntity(id = 2, sessionId = 1, role = ChatMessageEntity.ROLE_USER, content = "What is 2+2?"),
            ChatMessageEntity(id = 3, sessionId = 1, role = ChatMessageEntity.ROLE_MODEL, content = "4"),
            ChatMessageEntity(id = 4, sessionId = 1, role = ChatMessageEntity.ROLE_USER, content = "Trailing unanswered")
        )

        val sanitized = repo.sanitizeHistory(raw)
        assertEquals(2, sanitized.size)
        assertEquals("user", sanitized[0].role)
        assertEquals("What is 2+2?", (sanitized[0].parts.first() as TextPart).text)
        assertEquals("model", sanitized[1].role)
        assertEquals("4", (sanitized[1].parts.first() as TextPart).text)
    }

    @Test
    fun `encodePcmToWav produces valid RIFF WAVE header and payload`() {
        val recorder = KhizrAudioRecorder()
        val pcm = ByteArray(640) { (it % 127).toByte() }
        val wav = recorder.encodePcmToWav(pcm, sampleRate = 16_000, channels = 1, bitsPerSample = 16)

        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))

        val dataSize = ByteBuffer.wrap(wav, 40, 4).order(ByteOrder.LITTLE_ENDIAN).int
        assertEquals(pcm.size, dataSize)
    }

    @Test
    fun `normalizePcmIfQuiet boosts quiet speech and leaves silence untouched`() {
        val recorder = KhizrAudioRecorder()

        // Pure silence should remain untouched
        val silence = ByteArray(20)
        assertArrayEquals(silence, recorder.normalizePcmIfQuiet(silence))

        // Quiet signal with peak 1000 should be boosted (capped at 8x -> 8000)
        val quietPcm = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(1000)
            .putShort(-500)
            .array()
        val boosted = recorder.normalizePcmIfQuiet(quietPcm)
        val boostedBuf = ByteBuffer.wrap(boosted).order(ByteOrder.LITTLE_ENDIAN)
        val firstSample = boostedBuf.short.toInt()
        val secondSample = boostedBuf.short.toInt()

        assertTrue("Expected quiet speech to be amplified, got $firstSample", firstSample >= 7500)
        assertTrue("Expected negative sample polarity preserved, got $secondSample", secondSample <= -3500)
    }

    @Test
    fun `parsePcmSampleRate extracts rate from mimeType and defaults to 24000`() {
        val fallback = com.example.voice.KhizrNeuralTtsFallback()
        assertEquals(24_000, fallback.parsePcmSampleRate(null))
        assertEquals(24_000, fallback.parsePcmSampleRate("audio/pcm"))
        assertEquals(24_000, fallback.parsePcmSampleRate("audio/L16;codec=pcm;rate=24000"))
        assertEquals(16_000, fallback.parsePcmSampleRate("audio/pcm;rate=16000"))
        assertEquals(48_000, fallback.parsePcmSampleRate("audio/pcm;rate=96000"))
    }

    @Test
    fun `computePeakDbfs converts normalized RMS accurately`() {
        val recorder = KhizrAudioRecorder()
        assertEquals(-100, recorder.computePeakDbfs(0f))
        assertEquals(-100, recorder.computePeakDbfs(-0.5f))
        assertEquals(-40, recorder.computePeakDbfs(0.01f))
        assertEquals(0, recorder.computePeakDbfs(1.0f))
    }

    @Test
    fun `speech recognizer maps locales and diagnostic errors cleanly`() {
        assertEquals("en-US", com.example.voice.KhizrSpeechRecognizer.resolveLocaleTag(com.example.model.LanguageMode.ENGLISH))
        assertEquals("en-US", com.example.voice.KhizrSpeechRecognizer.resolveLocaleTag(com.example.model.LanguageMode.ROMAN_URDU))
        assertEquals("ur-PK", com.example.voice.KhizrSpeechRecognizer.resolveLocaleTag(com.example.model.LanguageMode.URDU))

        val noMatch = com.example.voice.KhizrSpeechRecognizer.mapSpeechError(
            android.speech.SpeechRecognizer.ERROR_NO_MATCH,
            "ur-PK"
        )
        assertTrue(noMatch.contains("ERROR_NO_MATCH"))
        assertTrue(noMatch.contains("ur-PK"))

        val timeout = com.example.voice.KhizrSpeechRecognizer.mapSpeechError(
            android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            "en-US"
        )
        assertTrue(timeout.contains("ERROR_SPEECH_TIMEOUT"))

        val audioErr = com.example.voice.KhizrSpeechRecognizer.mapSpeechError(
            android.speech.SpeechRecognizer.ERROR_AUDIO,
            "en-US"
        )
        assertTrue(audioErr.contains("ERROR_AUDIO"))

        val langUnavailable = com.example.voice.KhizrSpeechRecognizer.mapSpeechError(13, "ur-PK")
        assertTrue(langUnavailable.contains("ERROR_LANGUAGE_UNAVAILABLE"))
        assertTrue(langUnavailable.contains("ur-PK"))
    }

    @Test
    fun `parseTranscriptionJson handles valid transcript, Urdu unicode, null fields, fenced JSON, and malformed payloads`() {
        val repo = KhizrAiRepository()

        val ok = repo.parseTranscriptionJson(
            """{"transcript":"Mera schedule batao","detectedLanguage":"Roman Urdu","diagnosticReason":""}"""
        )
        assertEquals("Mera schedule batao", ok.transcript)
        assertEquals("Roman Urdu", ok.detectedLanguage)
        assertEquals("", ok.diagnosticReason)

        val urdu = repo.parseTranscriptionJson(
            "```json\n{\"transcript\":\"\\u0633\\u0644\\u0627\\u0645\",\"detectedLanguage\":\"Urdu\",\"diagnosticReason\":null}\n```"
        )
        assertEquals("سلام", urdu.transcript)
        assertEquals("Urdu", urdu.detectedLanguage)
        assertEquals("", urdu.diagnosticReason)

        val empty = repo.parseTranscriptionJson(
            """{"transcript":"","detectedLanguage":"","diagnosticReason":"Audio contained only silence"}"""
        )
        assertEquals("", empty.transcript)
        assertEquals("Audio contained only silence", empty.diagnosticReason)

        val malformed = repo.parseTranscriptionJson("not-json-at-all")
        assertEquals("", malformed.transcript)
        assertTrue(malformed.diagnosticReason.isNotBlank())
    }

    @Test
    fun `gemini neural tts uses Algenib voice and strips WAV RIFF header cleanly`() {
        assertEquals("Algenib", com.example.voice.KhizrNeuralTtsFallback.PRIMARY_VOICE_NAME)
        assertEquals("gemini-3.8-flash-tts", com.example.voice.KhizrNeuralTtsFallback.PRIMARY_TTS_MODEL)
        assertEquals("gemini-3.8-flash-lite-tts", com.example.voice.KhizrNeuralTtsFallback.FALLBACK_TTS_MODEL)
        assertEquals("Gemini Algenib", com.example.voice.KhizrTtsEngine.LABEL_GEMINI_ALGENIB)

        val engine = com.example.voice.KhizrNeuralTtsFallback()
        val pcmPayload = byteArrayOf(0x11, 0x22, 0x33, 0x44)
        val wavBytes = KhizrAudioRecorder().encodePcmToWav(pcmPayload, sampleRate = 24_000, channels = 1, bitsPerSample = 16)

        val stripped = engine.stripWavHeaderIfPresent(wavBytes, "audio/wav")
        assertArrayEquals(pcmPayload, stripped)

        val rawPcm = engine.stripWavHeaderIfPresent(pcmPayload, "audio/l16")
        assertArrayEquals(pcmPayload, rawPcm)
    }

    @Test
    fun `pronunciation guidance formats KHIZR accurately for greetings and replies across English, Urdu, and Roman Urdu`() {
        // 1. English spoken greeting & reply (Gemini Algenib)
        val enGreeting = com.example.voice.KhizrPronunciation.formatForGeminiTts(
            text = "Good day. I am KHIZR, your personal AI assistant.",
            languageMode = com.example.model.LanguageMode.ENGLISH
        )
        assertEquals("Good day. I am Khizr, your personal AI assistant.", enGreeting.transcript)
        assertTrue(enGreeting.style.contains("خِضر"))
        assertTrue(enGreeting.style.contains("never 'Khezer'"))

        val enReply = com.example.voice.KhizrPronunciation.formatForGeminiTts(
            text = "KHIZR has scheduled your briefing for 9 AM.",
            languageMode = com.example.model.LanguageMode.ENGLISH
        )
        assertEquals("Khizr has scheduled your briefing for 9 AM.", enReply.transcript)

        // 2. Roman Urdu greeting & reply (Gemini Algenib)
        val romGreeting = com.example.voice.KhizrPronunciation.formatForGeminiTts(
            text = "Assalam-o-Alaikum. Main KHIZR hoon, aap ka assistant.",
            languageMode = com.example.model.LanguageMode.ROMAN_URDU
        )
        assertEquals("Assalam-o-Alaikum. Main Khizr hoon, aap ka assistant.", romGreeting.transcript)
        assertTrue(romGreeting.style.contains("Roman Urdu"))
        assertTrue(romGreeting.style.contains("خِضر"))

        // 3. Urdu greeting & reply normalizes خضر -> خِضر without duplicating kasrah
        val urGreeting = com.example.voice.KhizrPronunciation.formatForGeminiTts(
            text = "السلام علیکم، میں خضر ہوں۔ خِضر آپ کی مدد کے لیے تیار ہے۔",
            languageMode = com.example.model.LanguageMode.URDU
        )
        assertEquals("السلام علیکم، میں خِضر ہوں۔ خِضر آپ کی مدد کے لیے تیار ہے۔", urGreeting.transcript)
        assertTrue(urGreeting.style.contains("خِضر"))

        // 4. Android fallback TTS formats English/Roman Urdu without Khezer mispronunciation and preserves Urdu خِضر
        val enFallback = com.example.voice.KhizrPronunciation.formatForAndroidFallbackTts(
            text = "I am KHIZR. Aap Khizr se baat kar rahe hain.",
            languageMode = com.example.model.LanguageMode.AUTO,
            forUrduVoice = false
        )
        assertEquals("I am Khizzr. Aap Khizzr se baat kar rahe hain.", enFallback)

        val urFallback = com.example.voice.KhizrPronunciation.formatForAndroidFallbackTts(
            text = "السلام علیکم، میں خضر ہوں اور KHIZR حاضر ہے۔",
            languageMode = com.example.model.LanguageMode.URDU,
            forUrduVoice = true
        )
        assertEquals("السلام علیکم، میں خِضر ہوں اور خِضر حاضر ہے۔", urFallback)
    }

    @Test
    fun `speech recognizer normalizes KHIZR greeting homophones without breaking genuine kidhar questions`() {
        assertEquals(
            "hello KHIZR kya haal hai",
            com.example.voice.KhizrSpeechRecognizer.normalizeRecognizedTranscript(
                "hello kidhar kya haal hai",
                com.example.model.LanguageMode.AUTO
            )
        )
        assertEquals(
            "Assalam o Alaikum KHIZR",
            com.example.voice.KhizrSpeechRecognizer.normalizeRecognizedTranscript(
                "Assalam o Alaikum khizer",
                com.example.model.LanguageMode.ROMAN_URDU
            )
        )
        assertEquals(
            "aap kidhar ja rahe hain",
            com.example.voice.KhizrSpeechRecognizer.normalizeRecognizedTranscript(
                "aap kidhar ja rahe hain",
                com.example.model.LanguageMode.ROMAN_URDU
            )
        )
    }

    @Test
    fun `wake word matcher detects Hey KHIZR variations and extracts trailing command`() {
        val plain = com.example.voice.WakeWordMatcher.match("Hey KHIZR")
        assertTrue(plain.triggered)
        assertEquals("", plain.trailingCommand)

        val withCommand = com.example.voice.WakeWordMatcher.match("Hey Khizar, tell me about Mars mission")
        assertTrue(withCommand.triggered)
        assertEquals("tell me about Mars mission", withCommand.trailingCommand)

        val homophone = com.example.voice.WakeWordMatcher.match("hey kidhar plan my day")
        assertTrue(homophone.triggered)
        assertEquals("plan my day", homophone.trailingCommand)

        val negative = com.example.voice.WakeWordMatcher.match("aaj ka weather kaisa hai")
        assertTrue(!negative.triggered)
        assertEquals("", negative.trailingCommand)
    }

    @Test
    fun `all 22 required destinations, response styles, and honest AI tool flags are configured`() {
        assertEquals(22, com.example.model.KhizrDestination.entries.size)
        assertTrue(com.example.model.KhizrDestination.THEME_CUSTOMIZER in com.example.model.KhizrDestination.entries)
        assertTrue(com.example.model.KhizrDestination.WEATHER in com.example.model.KhizrDestination.entries)
        assertTrue(com.example.model.KhizrDestination.SUBSCRIPTION in com.example.model.KhizrDestination.entries)
        assertTrue(com.example.model.KhizrDestination.LIVE_INTERACTION in com.example.model.KhizrDestination.entries)
        assertEquals(4, com.example.model.ResponseStyle.entries.size)
        assertEquals(
            com.example.model.ResponseStyle.PROFESSIONAL,
            com.example.model.ResponseStyle.fromCode("PROFESSIONAL")
        )
        assertEquals(9, com.example.model.KhizrDefaults.aiTools.size)

        val liveToolIds = com.example.model.KhizrDefaults.aiTools
            .filter { it.isSupported }
            .map { it.id }
            .toSet()
        assertTrue(com.example.model.AiToolId.AI_VIDEO_GEN in liveToolIds)
        assertTrue(com.example.model.AiToolId.AI_IMAGE_GEN in liveToolIds)
        assertTrue(com.example.model.AiToolId.PHOTO_EDITING in liveToolIds)
        assertTrue(com.example.model.AiToolId.VOICE_GEN in liveToolIds)
        assertTrue(com.example.model.AiToolId.TEXT_TO_SPEECH in liveToolIds)

        val unsupportedToolIds = com.example.model.KhizrDefaults.aiTools
            .filter { !it.isSupported }
            .map { it.id }
            .toSet()
        assertTrue(com.example.model.AiToolId.VIDEO_EDITING in unsupportedToolIds)
        assertTrue(com.example.model.AiToolId.VIDEO_EFFECTS in unsupportedToolIds)
        assertTrue(com.example.model.AiToolId.BG_REMOVER in unsupportedToolIds)
    }

    @Test
    fun `AUTO locale under en-PK normalizes to en-US and optimized timeouts are configured`() {
        val prev = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("en-PK"))
            assertEquals(
                "en-US",
                com.example.voice.KhizrSpeechRecognizer.resolveLocaleTag(com.example.model.LanguageMode.AUTO)
            )
        } finally {
            java.util.Locale.setDefault(prev)
        }

        assertEquals("gemini-4-hydrogen", KhizrAiRepository.PRIMARY_CHAT_MODEL)
        assertEquals("gemini-3.5-flash-lite", KhizrAiRepository.FALLBACK_CHAT_MODEL)
        assertEquals(3_000L, com.example.voice.KhizrSpeechRecognizer.READY_TIMEOUT_MS)
        assertEquals(1_900L, com.example.voice.KhizrSpeechRecognizer.END_OF_SPEECH_WATCHDOG_MS)
        assertEquals(3_200L, com.example.voice.KhizrSpeechRecognizer.END_OF_SPEECH_FRAGMENT_WATCHDOG_MS)
        assertEquals(10_000L, com.example.voice.KhizrNeuralTtsFallback.FIRST_AUDIO_TIMEOUT_PRIMARY_MS)
        assertEquals(12_000L, com.example.voice.KhizrNeuralTtsFallback.FIRST_AUDIO_TIMEOUT_FALLBACK_MS)
    }

    @Test
    fun `latency tracker records all 7 voice and AI pipeline stages`() {
        com.example.core.KhizrLatencyTracker.clearMarks()
        com.example.core.LatencyStage.entries.forEachIndexed { idx, stage ->
            com.example.core.KhizrLatencyTracker.record(stage, (idx + 1) * 15L)
        }
        val snap = com.example.core.KhizrLatencyTracker.snapshot.value
        assertEquals(15L, snap.wakeWordDetectionMs)
        assertEquals(30L, snap.micInitMs)
        assertEquals(45L, snap.speechRecognitionMs)
        assertEquals(60L, snap.commandSubmissionMs)
        assertEquals(75L, snap.geminiFirstTokenMs)
        assertEquals(90L, snap.geminiCompleteMs)
        assertEquals(105L, snap.ttsPlaybackStartMs)
        assertTrue(snap.formatCompactSummary().contains("Wake: 15ms"))
        assertTrue(snap.formatCompactSummary().contains("TTS: 105ms"))
    }

    @Test
    fun `app command parser handles English, Roman Urdu, and Urdu single-step open commands`() {
        val parse = com.example.smart.KhizrAppCommandEngine::parseAppOpenCommand

        assertEquals("YouTube", parse("KHIZR, YouTube kholo.")?.rawQuery)
        assertEquals("WhatsApp", parse("WhatsApp open karo.")?.rawQuery)
        assertEquals("Settings", parse("Settings kholo.")?.rawQuery)
        assertEquals("Camera", parse("Camera launch karo.")?.rawQuery)
        assertEquals("Chrome", parse("Hey Khizr, please open Chrome")?.rawQuery)
        assertEquals("یوٹیوب", parse("یوٹیوب کھولو")?.rawQuery)
        assertEquals("کیمرہ", parse("کیمرہ لانچ کرو")?.rawQuery)

        // General AI questions and multi-step commands must NOT be hijacked by Phase 1 parser
        assertEquals(null, parse("What is the weather in Lahore?"))
        assertEquals(null, parse("KHIZR, YouTube kholo aur video search karo"))
        assertEquals(null, parse("Open WhatsApp and send a message"))
    }

    @Test
    fun `app resolver handles exact match, Urdu aliases, ambiguity, clarification replies, and not found`() {
        val sampleApps = listOf(
            com.example.smart.InstalledAppInfo("YouTube", "com.google.android.youtube"),
            com.example.smart.InstalledAppInfo("YouTube Music", "com.google.android.apps.youtube.music"),
            com.example.smart.InstalledAppInfo("WhatsApp", "com.whatsapp"),
            com.example.smart.InstalledAppInfo("WhatsApp Business", "com.whatsapp.w4b"),
            com.example.smart.InstalledAppInfo("Settings", "com.android.settings"),
            com.example.smart.InstalledAppInfo("Open Camera", "net.sourceforge.opencamera"),
            com.example.smart.InstalledAppInfo("HD Camera", "com.example.hdcamera")
        )

        val ytRes = com.example.smart.KhizrAppCommandEngine.resolveAppMatch("YouTube", sampleApps)
        assertTrue(ytRes is com.example.smart.AppMatchResolution.ExactMatch)
        assertEquals("com.google.android.youtube", (ytRes as com.example.smart.AppMatchResolution.ExactMatch).app.packageName)

        val urduWaRes = com.example.smart.KhizrAppCommandEngine.resolveAppMatch("واٹس ایپ", sampleApps)
        assertTrue(urduWaRes is com.example.smart.AppMatchResolution.ExactMatch)
        assertEquals("com.whatsapp", (urduWaRes as com.example.smart.AppMatchResolution.ExactMatch).app.packageName)

        val ambiguousCam = com.example.smart.KhizrAppCommandEngine.resolveAppMatch("کیمرہ", sampleApps)
        assertTrue(ambiguousCam is com.example.smart.AppMatchResolution.Ambiguous)
        val candidates = (ambiguousCam as com.example.smart.AppMatchResolution.Ambiguous).candidates
        assertEquals(2, candidates.size)

        // Clarification follow-up in Urdu/Roman Urdu/English
        assertEquals(
            candidates[0],
            com.example.smart.KhizrAppCommandEngine.parseClarificationSelection("pehli", candidates)
        )
        assertEquals(
            candidates[1],
            com.example.smart.KhizrAppCommandEngine.parseClarificationSelection("2", candidates)
        )
        assertEquals(
            "com.example.hdcamera",
            com.example.smart.KhizrAppCommandEngine.parseClarificationSelection("HD Camera", candidates)?.packageName
        )
        assertEquals(
            "net.sourceforge.opencamera",
            com.example.smart.KhizrAppCommandEngine.parseClarificationSelection("Open Camera", candidates)?.packageName
        )

        val missing = com.example.smart.KhizrAppCommandEngine.resolveAppMatch("NonExistentAppXYZ", sampleApps)
        assertTrue(missing is com.example.smart.AppMatchResolution.NotFound)
    }

    @Test
    fun `structured app intent parser validates Gemini JSON responses cleanly`() {
        val repo = KhizrAiRepository()

        val openRes = repo.parseStructuredAppIntentJson(
            """{"action":"OPEN_APP","appQuery":"YouTube"}"""
        )
        assertEquals("OPEN_APP", openRes?.action)
        assertEquals("YouTube", openRes?.appQuery)

        val fencedOpen = repo.parseStructuredAppIntentJson(
            "```json\n{\"action\":\"OPEN_APP\",\"appQuery\":\"Settings\"}\n```"
        )
        assertEquals("OPEN_APP", fencedOpen?.action)
        assertEquals("Settings", fencedOpen?.appQuery)

        val fencedNone = repo.parseStructuredAppIntentJson(
            "```json\n{\"action\":\"NONE\",\"appQuery\":\"\"}\n```"
        )
        assertEquals(null, fencedNone)

        assertEquals(null, repo.parseStructuredAppIntentJson("invalid-payload"))
    }

    @Test
    fun `intent automation parser handles YouTube, Maps, Play Store, Web, WhatsApp draft, Dialer draft, device controls, and skips chat`() {
        val parse: (String) -> List<com.example.smart.AutomationStep>? = { cmd ->
            com.example.smart.KhizrAppCommandEngine.parseAutomationPlan(cmd)
        }

        // Combined YouTube open + search collapses cleanly to direct Intent YouTube Search
        val ytCombo = parse("KHIZR, YouTube kholo aur Naat search karo")
        assertEquals(1, ytCombo?.size)
        assertEquals(com.example.smart.AutomationActionType.SEARCH_YOUTUBE, ytCombo?.get(0)?.type)
        assertEquals("Naat", ytCombo?.get(0)?.argument)

        // Direct YouTube search in English / Roman Urdu / Urdu script
        val directYt = parse("Search Quran tilawat on YouTube")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SEARCH_YOUTUBE, directYt?.type)
        assertEquals("Quran tilawat", directYt?.argument)

        val urduYt = parse("یوٹیوب پر نعت سرچ کرو")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SEARCH_YOUTUBE, urduYt?.type)
        assertEquals("نعت", urduYt?.argument)

        // Maps search (works manually without requiring location permission)
        val mapsSearch = parse("Maps par Faisal Mosque search karo")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SEARCH_MAPS, mapsSearch?.type)
        assertEquals("Faisal Mosque", mapsSearch?.argument)

        // Play Store search
        val playSearch = parse("Play Store par Telegram search karo")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SEARCH_PLAY_STORE, playSearch?.type)
        assertEquals("Telegram", playSearch?.argument)

        // Web search
        val webSearch = parse("Google par Lahore weather search karo")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SEARCH_WEB, webSearch?.type)
        assertEquals("Lahore weather", webSearch?.argument)

        // Multi-step hardware + Intent search
        val torchAndYt = parse("Flashlight on karo aur YouTube par Naat search karo")
        assertEquals(2, torchAndYt?.size)
        assertEquals(com.example.smart.AutomationActionType.SET_TORCH, torchAndYt?.get(0)?.type)
        assertEquals(true, torchAndYt?.get(0)?.boolArg)
        assertEquals(com.example.smart.AutomationActionType.SEARCH_YOUTUBE, torchAndYt?.get(1)?.type)
        assertEquals("Naat", torchAndYt?.get(1)?.argument)

        // Multi-step app launch + flashlight
        val ytAndTorch = parse("YouTube kholo aur flashlight on karo")
        assertEquals(2, ytAndTorch?.size)
        assertEquals(com.example.smart.AutomationActionType.OPEN_APP, ytAndTorch?.get(0)?.type)
        assertEquals(com.example.smart.AutomationActionType.SET_TORCH, ytAndTorch?.get(1)?.type)

        // Hardware device controls
        val torchOn = parse("Flashlight on karo")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SET_TORCH, torchOn?.type)
        assertEquals(true, torchOn?.boolArg)

        val dndOff = parse("DND band karo")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SET_DND, dndOff?.type)
        assertEquals(false, dndOff?.boolArg)

        val vol = parse("Set volume to 65%")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SET_VOLUME, vol?.type)
        assertEquals(65, vol?.numericArg)

        val bright = parse("Set brightness to 40%")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SET_BRIGHTNESS, bright?.type)
        assertEquals(40, bright?.numericArg)

        assertEquals(
            com.example.smart.AutomationActionType.OPEN_WIFI_PANEL,
            parse("Open WiFi panel")?.singleOrNull()?.type
        )

        // WhatsApp draft & Dialer draft require explicit confirmation before launching external Intent
        val waDraft = parse("WhatsApp par Assalam o Alaikum message likho")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.COMPOSE_WHATSAPP, waDraft?.type)
        assertEquals("Assalam o Alaikum", waDraft?.argument)
        assertEquals(true, waDraft?.requiresConfirmation)

        val dialDraft = parse("03001234567 dial karo")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.DIAL_NUMBER_DRAFT, dialDraft?.type)
        assertEquals("03001234567", dialDraft?.argument)
        assertEquals(true, dialDraft?.requiresConfirmation)

        // Conversational prompts with 'and' must NOT trigger automation
        assertEquals(null, parse("Explain gravity and relativity in simple words"))
    }

    @Test
    fun `structured automation JSON planner validates Play-safe Intent actions and confirmation flags`() {
        val repo = KhizrAiRepository()
        val json = """
            ```json
            {
              "shouldAutomate": true,
              "steps": [
                {"type": "SEARCH_YOUTUBE", "argument": "Naat", "numericArg": 0, "boolArg": false},
                {"type": "SEARCH_MAPS", "argument": "Faisal Mosque", "numericArg": 0, "boolArg": false},
                {"type": "COMPOSE_WHATSAPP", "argument": "Assalam-o-Alaikum", "numericArg": 0, "boolArg": false},
                {"type": "SET_TORCH", "argument": "", "numericArg": 0, "boolArg": true}
              ]
            }
            ```
        """.trimIndent()
        val steps = repo.parseStructuredAutomationJson(json)
        assertEquals(4, steps?.size)
        assertEquals(com.example.smart.AutomationActionType.SEARCH_YOUTUBE, steps?.get(0)?.type)
        assertEquals(false, steps?.get(0)?.requiresConfirmation)
        assertEquals(com.example.smart.AutomationActionType.SEARCH_MAPS, steps?.get(1)?.type)
        assertEquals(com.example.smart.AutomationActionType.COMPOSE_WHATSAPP, steps?.get(2)?.type)
        assertEquals(true, steps?.get(2)?.requiresConfirmation)
        assertEquals(com.example.smart.AutomationActionType.SET_TORCH, steps?.get(3)?.type)
        assertEquals(true, steps?.get(3)?.boolArg)

        val disabledJson = """{"shouldAutomate": false, "steps": []}"""
        assertEquals(null, repo.parseStructuredAutomationJson(disabledJson))

        assertTrue(com.example.smart.KhizrAppCommandEngine.hasIndirectAutomationCue("Play Naat on YouTube please"))
        assertTrue(!com.example.smart.KhizrAppCommandEngine.hasIndirectAutomationCue("Tell me about Islamic history"))
    }

    @Test
    fun `new Play-safe parsers handle alarm, timer, calendar, notes, todo, spotify, email, sms, and device health`() {
        val parse: (String) -> List<com.example.smart.AutomationStep>? = { cmd ->
            com.example.smart.KhizrAppCommandEngine.parseAutomationPlan(cmd)
        }

        // Alarm with morning/evening cues
        val morningAlarm = parse("Subah 6:30 AM ka alarm lagao")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SET_ALARM, morningAlarm?.type)
        assertEquals(630, morningAlarm?.numericArg)

        val nightAlarm = parse("Raat 9:15 alarm lagao")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SET_ALARM, nightAlarm?.type)
        assertEquals(2115, nightAlarm?.numericArg)

        // Countdown timer in seconds
        val timer5m = parse("5 minute ka timer lagao")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SET_TIMER, timer5m?.type)
        assertEquals(300, timer5m?.numericArg)

        // Calendar reminder
        val calStep = parse("Project review ka reminder calendar mein add karo")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.ADD_CALENDAR_EVENT, calStep?.type)
        assertEquals("Project review", calStep?.argument)

        // Notes & To-Do
        val todoStep = parse("To-do add karo Pay electricity bill")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SAVE_TODO, todoStep?.type)
        assertEquals("Pay electricity bill", todoStep?.argument)

        val noteStep = parse("Note save karo Meeting at 4 PM")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SAVE_NOTE, noteStep?.type)
        assertEquals("Meeting at 4 PM", noteStep?.argument)

        // Spotify / music search
        val musicStep = parse("Spotify par Coke Studio search karo")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SEARCH_MUSIC, musicStep?.type)
        assertEquals("Coke Studio", musicStep?.argument)

        // Email & SMS drafts must require explicit confirmation
        val emailStep = parse("Email likho Assalam o Alaikum, report attached")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.COMPOSE_EMAIL, emailStep?.type)
        assertEquals(true, emailStep?.requiresConfirmation)

        val smsStep = parse("SMS likho Reaching in 10 mins")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.COMPOSE_SMS, smsStep?.type)
        assertEquals(true, smsStep?.requiresConfirmation)

        // Battery / storage telemetry status check
        val statusStep = parse("Battery aur storage check karo")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.CHECK_DEVICE_STATUS, statusStep?.type)

        // Battery troubleshooting questions must go to Gemini chat, NOT automation
        assertEquals(null, parse("Why is my battery draining fast?"))
    }

    @Test
    fun `structured JSON planner handles new Play-safe action types and confirmation gates`() {
        val repo = KhizrAiRepository()
        val json = """
            {
              "shouldAutomate": true,
              "steps": [
                {"type": "SET_ALARM", "argument": "Fajr", "numericArg": 515, "boolArg": false},
                {"type": "SET_TIMER", "argument": "Tea", "numericArg": 300, "boolArg": false},
                {"type": "SEARCH_MUSIC", "argument": "Coke Studio", "numericArg": 0, "boolArg": false},
                {"type": "SAVE_TODO", "argument": "Submit assignment", "numericArg": 0, "boolArg": false},
                {"type": "COMPOSE_EMAIL", "argument": "team@example.com|Update|Done", "numericArg": 0, "boolArg": false},
                {"type": "COMPOSE_SMS", "argument": "03001234567|On my way", "numericArg": 0, "boolArg": false}
              ]
            }
        """.trimIndent()

        val steps = repo.parseStructuredAutomationJson(json)
        assertEquals(6, steps?.size)
        assertEquals(com.example.smart.AutomationActionType.SET_ALARM, steps?.get(0)?.type)
        assertEquals(false, steps?.get(0)?.requiresConfirmation)
        assertEquals(com.example.smart.AutomationActionType.SET_TIMER, steps?.get(1)?.type)
        assertEquals(com.example.smart.AutomationActionType.SEARCH_MUSIC, steps?.get(2)?.type)
        assertEquals(com.example.smart.AutomationActionType.SAVE_TODO, steps?.get(3)?.type)
        assertEquals(com.example.smart.AutomationActionType.COMPOSE_EMAIL, steps?.get(4)?.type)
        assertEquals(true, steps?.get(4)?.requiresConfirmation)
        assertEquals(com.example.smart.AutomationActionType.COMPOSE_SMS, steps?.get(5)?.type)
        assertEquals(true, steps?.get(5)?.requiresConfirmation)
    }

    @Test
    fun `system health summary formatting and Room MIGRATION_2_3 are properly defined`() {
        val telemetry = com.example.smart.DeviceTelemetryState(
            batteryPercent = 82,
            isBatteryCharging = true,
            batteryTempCelsius = 31.5f,
            freeStorageGb = 24.4,
            totalStorageGb = 128.0,
            networkStatusLabel = "Wi-Fi (Online)"
        )
        val summary = com.example.smart.KhizrSmartActionsHelper.formatSystemHealthSummary(telemetry)
        assertTrue(summary.contains("82%"))
        assertTrue(summary.contains("Charging"))
        assertTrue(summary.contains("31.5°C"))
        assertTrue(summary.contains("24.4 GB free of 128.0 GB"))
        assertTrue(summary.contains("Wi-Fi (Online)"))

        assertEquals(2, com.example.data.local.KhizrDatabase.MIGRATION_2_3.startVersion)
        assertEquals(3, com.example.data.local.KhizrDatabase.MIGRATION_2_3.endVersion)
    }

    @Test
    fun `document, video, and builder helpers validate MIME types, file sizes, durations, and strip markdown fences`() {
        val helper = com.example.data.ai.KhizrMediaDocumentHelper

        assertTrue(helper.isPdfDocument("report.pdf", "application/pdf"))
        assertTrue(helper.isPdfDocument("INVOICE.PDF", null))
        assertTrue(!helper.isPdfDocument("notes.txt", "text/plain"))

        assertTrue(helper.isSupportedTextDocument("notes.txt", "text/plain"))
        assertTrue(helper.isSupportedTextDocument("data.csv", "application/octet-stream"))
        assertTrue(helper.isSupportedTextDocument("config.json", "application/json"))
        assertTrue(!helper.isSupportedTextDocument("archive.zip", "application/zip"))

        assertEquals("512 B", helper.formatFileSize(512L))
        assertEquals("4 KB", helper.formatFileSize(4096L))
        assertEquals("2.5 MB", helper.formatFileSize((2.5 * 1024 * 1024).toLong()))

        assertEquals("0:45", helper.formatDurationMs(45_000L))
        assertEquals("2:05", helper.formatDurationMs(125_000L))

        val fencedHtml = """
            ```html
            <!DOCTYPE html>
            <html><body><h1>KHIZR</h1></body></html>
            ```
        """.trimIndent()
        assertEquals(
            "<!DOCTYPE html>\n<html><body><h1>KHIZR</h1></body></html>",
            helper.stripMarkdownCodeFences(fencedHtml)
        )

        assertEquals(3, com.example.model.BuilderTargetType.entries.size)
        assertTrue(com.example.model.BuilderTargetType.WEBSITE.supportsLivePreview)
        assertTrue(com.example.model.BuilderTargetType.GAME.supportsLivePreview)
        assertTrue(!com.example.model.BuilderTargetType.ANDROID_APP.supportsLivePreview)
        assertTrue(com.example.model.KhizrDefaults.builderTemplates.size >= 6)
    }
}

