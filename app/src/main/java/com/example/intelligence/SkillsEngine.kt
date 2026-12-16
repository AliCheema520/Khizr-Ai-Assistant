package com.example.intelligence

import java.util.Locale

enum class SkillCategory(val displayName: String) {
    VOICE("Voice & Always Active"),
    ANDROID_CONTROL("Android Control & Intents"),
    VISION_MEDIA("Vision & Documents"),
    CREATOR_STUDIO("App, Game & Web Builder"),
    PRODUCTIVITY("Memory, Notes & Planning")
}

data class KhizrSkillDescriptor(
    val id: String,
    val title: String,
    val category: SkillCategory,
    val description: String,
    val requiresNetwork: Boolean,
    val requiresUserConfirmation: Boolean,
    val triggerKeywords: Set<String>
)

/**
 * Phase 2 — Skills Engine:
 * Expandable registry of KHIZR capabilities and tool descriptors so Brain & Task engines
 * can inspect supported integrations, match user requests to verified tools, and register
 * new Play-safe skills dynamically.
 */
class SkillsEngine {

    private val lock = Any()
    private val registeredSkills = mutableMapOf<String, KhizrSkillDescriptor>()

    init {
        defaultSkills().forEach { skill ->
            registeredSkills[skill.id] = skill
        }
    }

    fun listSkills(): List<KhizrSkillDescriptor> {
        synchronized(lock) {
            return registeredSkills.values.toList()
        }
    }

    fun registerSkill(descriptor: KhizrSkillDescriptor) {
        synchronized(lock) {
            registeredSkills[descriptor.id] = descriptor
        }
    }

    fun findMatchingSkills(query: String, limit: Int = 3): List<KhizrSkillDescriptor> {
        val clean = query.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return emptyList()
        val tokens = clean.split(Regex("[\\s,.;:!?]+")).filter { it.length >= 2 }

        synchronized(lock) {
            return registeredSkills.values
                .mapNotNull { skill ->
                    val score = skill.triggerKeywords.count { kw ->
                        clean.contains(kw) || tokens.any { t -> kw.contains(t) || t == kw }
                    }
                    if (score > 0) skill to score else null
                }
                .sortedByDescending { it.second }
                .take(limit)
                .map { it.first }
        }
    }

    companion object {
        fun defaultSkills(): List<KhizrSkillDescriptor> = listOf(
            KhizrSkillDescriptor(
                id = "skill_app_launch",
                title = "Launch Installed Apps",
                category = SkillCategory.ANDROID_CONTROL,
                description = "Resolves and opens user-installed Android apps using Play-safe PackageManager queries.",
                requiresNetwork = false,
                requiresUserConfirmation = false,
                triggerKeywords = setOf("open", "launch", "start", "kholo", "chalao", "app")
            ),
            KhizrSkillDescriptor(
                id = "skill_smart_intents",
                title = "Search, Alarm, Timer & Calendar Intents",
                category = SkillCategory.ANDROID_CONTROL,
                description = "Executes official Android Intents for YouTube, Maps, Play Store, Web, Clock alarms/timers, and Calendar events.",
                requiresNetwork = false,
                requiresUserConfirmation = false,
                triggerKeywords = setOf("youtube", "maps", "alarm", "timer", "calendar", "search", "music", "spotify")
            ),
            KhizrSkillDescriptor(
                id = "skill_comms_drafts",
                title = "Confirmed Message & Dialer Drafts",
                category = SkillCategory.ANDROID_CONTROL,
                description = "Prepares WhatsApp, Email, SMS, and Dialer drafts only after explicit user confirmation.",
                requiresNetwork = false,
                requiresUserConfirmation = true,
                triggerKeywords = setOf("whatsapp", "email", "sms", "message", "call", "dial", "bhejo")
            ),
            KhizrSkillDescriptor(
                id = "skill_device_hardware",
                title = "Device Telemetry & Hardware Controls",
                category = SkillCategory.ANDROID_CONTROL,
                description = "Reads battery/storage/network and adjusts media volume, brightness, flashlight, or DND via official APIs.",
                requiresNetwork = false,
                requiresUserConfirmation = false,
                triggerKeywords = setOf("battery", "storage", "volume", "brightness", "flashlight", "torch", "dnd", "wifi", "bluetooth")
            ),
            KhizrSkillDescriptor(
                id = "skill_vision_multimodal",
                title = "Explicit Photo, Video & Document Analysis",
                category = SkillCategory.VISION_MEDIA,
                description = "Analyzes explicitly picked photos, videos, PDFs, or text documents via Gemini.",
                requiresNetwork = true,
                requiresUserConfirmation = false,
                triggerKeywords = setOf("photo", "image", "video", "pdf", "document", "scan", "analyze")
            ),
            KhizrSkillDescriptor(
                id = "skill_image_studio",
                title = "Gemini Image Generation & Editing",
                category = SkillCategory.VISION_MEDIA,
                description = "Generates artwork and edits picked photos via Gemini Nano Banana.",
                requiresNetwork = true,
                requiresUserConfirmation = false,
                triggerKeywords = setOf("generate image", "draw", "edit photo", "create picture")
            ),
            KhizrSkillDescriptor(
                id = "skill_builder_studio",
                title = "Website, Game & Compose App Builder",
                category = SkillCategory.CREATOR_STUDIO,
                description = "Builds live-previewable HTML5 websites, touch Canvas games, and Jetpack Compose code.",
                requiresNetwork = true,
                requiresUserConfirmation = false,
                triggerKeywords = setOf("website", "game", "html", "compose", "build app", "create app")
            ),
            KhizrSkillDescriptor(
                id = "skill_notes_memory",
                title = "Notes, To-Do & Conversation Memory",
                category = SkillCategory.PRODUCTIVITY,
                description = "Saves notes, tasks, and searchable conversation history in local Room SQLite storage.",
                requiresNetwork = false,
                requiresUserConfirmation = false,
                triggerKeywords = setOf("note", "todo", "to-do", "remember", "remind", "schedule", "yad")
            )
        )
    }
}
