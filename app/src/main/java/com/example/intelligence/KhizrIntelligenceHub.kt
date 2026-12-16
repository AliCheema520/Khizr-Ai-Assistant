package com.example.intelligence

import android.content.Context
import com.example.core.KhizrNetworkMonitor
import com.example.data.ai.KhizrAiRepository
import com.example.data.ai.KhizrImageRepository
import com.example.data.local.KhizrHistoryRepository
import com.example.data.local.KhizrNotesRepository
import com.example.data.local.KhizrPreferencesRepository
import com.example.smart.KhizrAutomationEngine
import com.example.voice.KhizrAudioRecorder
import com.example.voice.KhizrSpeechRecognizer
import com.example.voice.KhizrTtsEngine

/**
 * Phase 2 — KHIZR Intelligence Hub:
 * Unifies the 8 modular JARVIS-style engines around KHIZR's existing repositories & runtime
 * without duplicating singletons or breaking existing UI/Voice/Firebase flows:
 * 1. BrainEngine
 * 2. VoiceEngine
 * 3. MemoryEngine
 * 4. TaskEngine
 * 5. AndroidControlEngine
 * 6. VisionEngine
 * 7. SkillsEngine
 * 8. SecurityEngine
 */
class KhizrIntelligenceHub(
    context: Context,
    aiRepository: KhizrAiRepository,
    imageRepository: KhizrImageRepository,
    networkMonitor: KhizrNetworkMonitor,
    historyRepository: KhizrHistoryRepository,
    notesRepository: KhizrNotesRepository,
    preferencesRepository: KhizrPreferencesRepository,
    speechRecognizer: KhizrSpeechRecognizer,
    audioRecorder: KhizrAudioRecorder,
    ttsEngine: KhizrTtsEngine,
    automationEngine: KhizrAutomationEngine
) {
    val security: SecurityEngine = SecurityEngine(context)
    val skills: SkillsEngine = SkillsEngine()
    val brain: BrainEngine = BrainEngine(aiRepository, networkMonitor, skills)
    val voice: VoiceEngine = VoiceEngine(speechRecognizer, audioRecorder, ttsEngine)
    val memory: MemoryEngine = MemoryEngine(historyRepository, notesRepository, preferencesRepository)
    val tasks: TaskEngine = TaskEngine(automationEngine, notesRepository, security)
    val androidControl: AndroidControlEngine = AndroidControlEngine(context, security)
    val vision: VisionEngine = VisionEngine(context, aiRepository, imageRepository, security)
}
