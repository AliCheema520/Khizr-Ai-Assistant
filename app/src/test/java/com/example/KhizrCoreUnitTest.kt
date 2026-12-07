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
    fun `all 13 required destinations, response styles, and honest AI tool flags are configured`() {
        assertEquals(14, com.example.model.KhizrDestination.entries.size)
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
        assertTrue(com.example.model.AiToolId.AI_IMAGE_GEN in liveToolIds)
        assertTrue(com.example.model.AiToolId.PHOTO_EDITING in liveToolIds)
        assertTrue(com.example.model.AiToolId.VOICE_GEN in liveToolIds)
        assertTrue(com.example.model.AiToolId.TEXT_TO_SPEECH in liveToolIds)

        val unsupportedToolIds = com.example.model.KhizrDefaults.aiTools
            .filter { !it.isSupported }
            .map { it.id }
            .toSet()
        assertTrue(com.example.model.AiToolId.AI_VIDEO_GEN in unsupportedToolIds)
        assertTrue(com.example.model.AiToolId.VIDEO_EDITING in unsupportedToolIds)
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
        assertEquals(2_500L, com.example.voice.KhizrSpeechRecognizer.END_OF_SPEECH_WATCHDOG_MS)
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
    fun `automation parser handles Phase 2-5 multi-step, screen, notifications, device controls, and skips chat`() {
        val parse: (String) -> List<com.example.smart.AutomationStep>? = { cmd ->
            com.example.smart.KhizrAppCommandEngine.parseAutomationPlan(cmd)
        }

        val ytSearch = parse("KHIZR, YouTube kholo aur Naat search karo")
        assertEquals(2, ytSearch?.size)
        assertEquals(com.example.smart.AutomationActionType.OPEN_APP, ytSearch?.get(0)?.type)
        assertEquals("YouTube", ytSearch?.get(0)?.argument)
        assertEquals(com.example.smart.AutomationActionType.SEARCH_IN_APP, ytSearch?.get(1)?.type)
        assertEquals("Naat", ytSearch?.get(1)?.argument)

        val settingsScroll = parse("Settings kholo aur niche scroll karo")
        assertEquals(2, settingsScroll?.size)
        assertEquals(com.example.smart.AutomationActionType.OPEN_APP, settingsScroll?.get(0)?.type)
        assertEquals(com.example.smart.AutomationActionType.SCROLL_DOWN, settingsScroll?.get(1)?.type)

        assertEquals(
            com.example.smart.AutomationActionType.READ_SCREEN,
            parse("اسکرین پڑھ کر سناؤ")?.singleOrNull()?.type
        )
        assertEquals(
            com.example.smart.AutomationActionType.READ_NOTIFICATIONS,
            parse("meri notifications parho")?.singleOrNull()?.type
        )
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

        // Sensitive click requires confirmation; benign click does not
        val sensitiveClick = parse("click Send Payment")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.CLICK_TARGET, sensitiveClick?.type)
        assertEquals(true, sensitiveClick?.requiresConfirmation)

        val normalClick = parse("click Subscribe")?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.CLICK_TARGET, normalClick?.type)
        assertEquals(false, normalClick?.requiresConfirmation)

        // Conversational prompts with 'and' must NOT trigger automation
        assertEquals(null, parse("Explain gravity and relativity in simple words"))
    }

    @Test
    fun `notification bridge strictly filters notifications by user-selected allowed packages`() {
        val waItem = com.example.smart.KhizrNotificationItem(
            key = "k1",
            packageName = "com.whatsapp",
            appName = "WhatsApp",
            title = "Ali",
            text = "Assalam-o-Alaikum",
            timestampMs = 1000L,
            canReply = true
        )
        val igItem = com.example.smart.KhizrNotificationItem(
            key = "k2",
            packageName = "com.instagram.android",
            appName = "Instagram",
            title = "User",
            text = "Liked your post",
            timestampMs = 2000L,
            canReply = false
        )

        com.example.smart.KhizrNotificationBridge.updateAllowedPackages(setOf("com.whatsapp"))
        com.example.smart.KhizrNotificationBridge.replaceFilteredNotifications(
            listOf(waItem, igItem),
            emptyMap()
        )
        val filtered = com.example.smart.KhizrNotificationBridge.notifications.value
        assertEquals(1, filtered.size)
        assertEquals("com.whatsapp", filtered.first().packageName)

        // Clearing allowed packages immediately purges stored notifications
        com.example.smart.KhizrNotificationBridge.updateAllowedPackages(emptySet())
        assertEquals(0, com.example.smart.KhizrNotificationBridge.notifications.value.size)
    }

    @Test
    fun `accessibility bridge enforces pause, protected window blocking, and emergency stop`() {
        val fakeDelegate = object : com.example.smart.KhizrAccessibilityDelegate {
            var stopped = false
            override fun performScroll(forward: Boolean) = com.example.smart.AccessibilityActionResult.Success("ok")
            override fun performClickByText(targetText: String) = com.example.smart.AccessibilityActionResult.Success("ok")
            override fun performInputAndSearch(query: String, submitSearch: Boolean) = com.example.smart.AccessibilityActionResult.Success("ok")
            override fun performGlobalNavigation(globalAction: Int) = com.example.smart.AccessibilityActionResult.Success("ok")
            override fun readVisibleScreenSummary() = com.example.smart.AccessibilityActionResult.Success("text")
            override fun stopServiceFromApp() {
                stopped = true
                com.example.smart.KhizrAccessibilityBridge.detachService("Stopped")
            }
        }

        com.example.smart.KhizrAccessibilityBridge.attachService(fakeDelegate, "com.whatsapp", isProtected = false)
        assertTrue(com.example.smart.KhizrAccessibilityBridge.state.value.isReadyForInteraction)

        // Protected window blocks actions
        com.example.smart.KhizrAccessibilityBridge.updateForegroundWindow("com.android.systemui", isProtected = true)
        val blocked = com.example.smart.KhizrAccessibilityBridge.executeIfPermitted { it.readVisibleScreenSummary() }
        assertTrue(blocked is com.example.smart.AccessibilityActionResult.BlockedProtectedWindow)

        // User pause blocks actions even on non-protected windows
        com.example.smart.KhizrAccessibilityBridge.updateForegroundWindow("com.google.android.youtube", isProtected = false)
        com.example.smart.KhizrAccessibilityBridge.setPausedByUser(true)
        val paused = com.example.smart.KhizrAccessibilityBridge.executeIfPermitted { it.performScroll(true) }
        assertTrue(paused is com.example.smart.AccessibilityActionResult.Failure)

        // Emergency stop invokes service stop & detaches
        com.example.smart.KhizrAccessibilityBridge.stopImmediately()
        assertTrue(fakeDelegate.stopped)
        assertTrue(!com.example.smart.KhizrAccessibilityBridge.state.value.isServiceConnected)
    }

    @Test
    fun `structured automation JSON planner validates multi-step actions and sensitive confirmation flags`() {
        val repo = KhizrAiRepository()
        val json = """
            ```json
            {
              "shouldAutomate": true,
              "steps": [
                {"type": "OPEN_APP", "argument": "YouTube", "numericArg": 0, "boolArg": false},
                {"type": "SEARCH_IN_APP", "argument": "Naat", "numericArg": 0, "boolArg": false},
                {"type": "CLICK_TARGET", "argument": "Pay Now", "numericArg": 0, "boolArg": false}
              ]
            }
            ```
        """.trimIndent()
        val steps = repo.parseStructuredAutomationJson(json)
        assertEquals(3, steps?.size)
        assertEquals(com.example.smart.AutomationActionType.OPEN_APP, steps?.get(0)?.type)
        assertEquals(com.example.smart.AutomationActionType.SEARCH_IN_APP, steps?.get(1)?.type)
        assertEquals(true, steps?.get(2)?.requiresConfirmation)

        val disabledJson = """{"shouldAutomate": false, "steps": []}"""
        assertEquals(null, repo.parseStructuredAutomationJson(disabledJson))
    }

    @Test
    fun `release mode excludes Phase 2 Accessibility and Phase 3 Notification actions while preserving Phase 1 and 4`() {
        // Phase 2 & 3 actions blocked when allowPersonalDeviceAccess = false
        assertEquals(null, com.example.smart.KhizrAppCommandEngine.parseAutomationPlan("اسکرین پڑھ کر سناؤ", allowPersonalDeviceAccess = false))
        assertEquals(null, com.example.smart.KhizrAppCommandEngine.parseAutomationPlan("meri notifications parho", allowPersonalDeviceAccess = false))
        assertEquals(null, com.example.smart.KhizrAppCommandEngine.parseAutomationPlan("click Subscribe", allowPersonalDeviceAccess = false))

        // Multi-step command containing Phase 2 SEARCH_IN_APP is excluded in release mode; Phase 1+4 multi-step still succeeds
        assertEquals(null, com.example.smart.KhizrAppCommandEngine.parseAutomationPlan("KHIZR, YouTube kholo aur Naat search karo", allowPersonalDeviceAccess = false))
        val ytAndTorchRelease = com.example.smart.KhizrAppCommandEngine.parseAutomationPlan("YouTube kholo aur flashlight on karo", allowPersonalDeviceAccess = false)
        assertEquals(2, ytAndTorchRelease?.size)
        assertEquals(com.example.smart.AutomationActionType.OPEN_APP, ytAndTorchRelease?.get(0)?.type)
        assertEquals(com.example.smart.AutomationActionType.SET_TORCH, ytAndTorchRelease?.get(1)?.type)

        // Phase 4 device controls continue working in release mode
        val torchRelease = com.example.smart.KhizrAppCommandEngine.parseAutomationPlan("Flashlight on karo", allowPersonalDeviceAccess = false)?.singleOrNull()
        assertEquals(com.example.smart.AutomationActionType.SET_TORCH, torchRelease?.type)
        assertEquals(true, torchRelease?.boolArg)

        // Indirect cues follow the same variant boundary
        assertTrue(!com.example.smart.KhizrAppCommandEngine.hasIndirectAutomationCue("Read my notifications", allowPersonalDeviceAccess = false))
        assertTrue(com.example.smart.KhizrAppCommandEngine.hasIndirectAutomationCue("Turn on flashlight", allowPersonalDeviceAccess = false))

        // Gemini structured JSON strips restricted actions in release mode
        val repo = KhizrAiRepository()
        val json = """
            {
              "shouldAutomate": true,
              "steps": [
                {"type": "OPEN_APP", "argument": "YouTube", "numericArg": 0, "boolArg": false},
                {"type": "SEARCH_IN_APP", "argument": "Naat", "numericArg": 0, "boolArg": false},
                {"type": "READ_NOTIFICATIONS", "argument": "", "numericArg": 0, "boolArg": false},
                {"type": "SET_TORCH", "argument": "", "numericArg": 0, "boolArg": true}
              ]
            }
        """.trimIndent()
        val releaseSteps = repo.parseStructuredAutomationJson(json, allowPersonalDeviceAccess = false)
        assertEquals(2, releaseSteps?.size)
        assertEquals(com.example.smart.AutomationActionType.OPEN_APP, releaseSteps?.get(0)?.type)
        assertEquals(com.example.smart.AutomationActionType.SET_TORCH, releaseSteps?.get(1)?.type)
    }

    @Test
    fun `notification bridge filters OTP, verification code, PIN, CVV, and password reset notifications`() {
        assertTrue(com.example.smart.KhizrNotificationBridge.isSensitiveCredentialOrOtp("Bank Alert", "Your OTP is 482910. Do not share."))
        assertTrue(com.example.smart.KhizrNotificationBridge.isSensitiveCredentialOrOtp("Google", "Your verification code is 991204"))
        assertTrue(com.example.smart.KhizrNotificationBridge.isSensitiveCredentialOrOtp("Security", "Use PIN 4321 for card transaction"))
        assertTrue(!com.example.smart.KhizrNotificationBridge.isSensitiveCredentialOrOtp("Maps", "Drop a map pin at Clifton"))
        assertTrue(!com.example.smart.KhizrNotificationBridge.isSensitiveCredentialOrOtp("Ali", "Assalam-o-Alaikum, meeting at 5 PM"))

        val safeItem = com.example.smart.KhizrNotificationItem(
            key = "safe-1",
            packageName = "com.whatsapp",
            appName = "WhatsApp",
            title = "Ali",
            text = "Assalam-o-Alaikum, meeting at 5 PM",
            timestampMs = 1000L,
            canReply = true
        )
        val otpItem = com.example.smart.KhizrNotificationItem(
            key = "otp-1",
            packageName = "com.whatsapp",
            appName = "WhatsApp",
            title = "Bank OTP",
            text = "482910 is your one-time password",
            timestampMs = 2000L,
            canReply = false
        )

        com.example.smart.KhizrNotificationBridge.updateAllowedPackages(setOf("com.whatsapp"))
        com.example.smart.KhizrNotificationBridge.replaceFilteredNotifications(
            listOf(safeItem, otpItem),
            emptyMap()
        )
        val retained = com.example.smart.KhizrNotificationBridge.notifications.value
        assertEquals(1, retained.size)
        assertEquals("safe-1", retained.first().key)
        com.example.smart.KhizrNotificationBridge.updateAllowedPackages(emptySet())
    }
}

