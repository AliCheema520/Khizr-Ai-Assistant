package com.example.creative

/**
 * Pure-Kotlin domain engine for Phase 8 (AI Creative Studio).
 * Provides prompt engineering, AI video production workflow builders, scene keyframe extraction,
 * voiceover script sanitization, automated multi-stage editing workflow definitions, and
 * SAF-ready production brief export. Zero mock generation and zero new external APIs.
 */

enum class CreativeAspectPreset(val label: String, val ratioToken: String) {
    SQUARE_1_1("1:1 Square", "1:1"),
    PORTRAIT_9_16("9:16 Reel", "9:16"),
    LANDSCAPE_16_9("16:9 Wide", "16:9")
}

enum class CreativeStylePreset(val label: String, val promptSuffix: String) {
    PHOTOREALISTIC("Photo", "photorealistic photography, crisp natural depth of field, authentic textures, studio lighting"),
    CINEMATIC("Cinematic", "cinematic film still, dramatic atmospheric lighting, anamorphic lens clarity, rich color grading"),
    MINIMAL_BRAND("Minimal", "clean minimalist editorial composition, generous negative space, refined modern palette"),
    SOCIAL_REEL("Social", "vibrant high-contrast focal point, bold visual hierarchy, eye-catching modern composition"),
    EDITORIAL("Editorial", "magazine editorial illustration, balanced framing, tactile surfaces, warm directional light"),
    GEOMETRIC("Geometric", "elegant architectural geometric symmetry, refined gold and deep indigo accents, high detail")
}

enum class CreativeTextFormat(val label: String, val directive: String) {
    CAPTION_HOOK("Hooks & Captions", "Write 3 attention-grabbing opening hooks, 2 short social captions, and 5 relevant hashtags."),
    VIDEO_SCRIPT("Video Script", "Write a tight spoken video script with Hook, Body beats, and Call-to-Action, ready for voiceover."),
    PRODUCT_COPY("Product Copy", "Write a compelling headline, 3 benefit bullets, and a crisp closing call-to-action."),
    ARTICLE_OUTLINE("Article Outline", "Write a structured article outline with title ideas, section headings, and key talking points."),
    TRILINGUAL("EN / UR / Roman", "Provide the message cleanly in three labeled sections: English, Roman Urdu, and Urdu script (اردو)."),
    EMAIL_CAMPAIGN("Email Draft", "Write 2 subject line options, a concise body with clear structure, and a polite CTA.")
}

enum class CreativePipelineStageStatus {
    PENDING,
    RUNNING,
    DONE,
    ERROR,
    SKIPPED
}

data class CreativePipelineStage(
    val index: Int,
    val id: String,
    val title: String,
    val detail: String,
    val status: CreativePipelineStageStatus = CreativePipelineStageStatus.PENDING
)

data class CreativeStudioState(
    val isGeneratingText: Boolean = false,
    val generatedText: String = "",
    val activeTextFormat: CreativeTextFormat = CreativeTextFormat.CAPTION_HOOK,
    val textError: String? = null,
    val isGeneratingVideoWorkflow: Boolean = false,
    val videoWorkflowPlan: String = "",
    val extractedScenePrompts: List<String> = emptyList(),
    val videoWorkflowError: String? = null,
    val lastImagePrompt: String = "",
    val pipelineStages: List<CreativePipelineStage> = emptyList(),
    val isRunningPipeline: Boolean = false,
    val pipelineSummary: String? = null,
    val pipelineError: String? = null,
    val selectedStyle: CreativeStylePreset = CreativeStylePreset.CINEMATIC,
    val selectedAspect: CreativeAspectPreset = CreativeAspectPreset.PORTRAIT_9_16,
    val selectedDurationSec: Int = 30
)

object KhizrCreativeStudioEngine {

    private val VISUAL_PROMPT_REGEX = Regex(
        pattern = """(?im)^\s*(?:[-*]\s*)?(?:\*\*)?(?:VISUAL\s+PROMPT|SHOT\s+PROMPT|KEYFRAME\s+PROMPT)\s*(?:\*\*\s*:\s*|:\s*(?:\*\*)?\s*)(.+)$"""
    )
    private val MARKDOWN_HEADER_REGEX = Regex("""(?m)^\s*#{1,6}\s+""")
    private val MARKDOWN_DECORATION_REGEX = Regex("""[*_`]+""")
    private val MULTI_BLANK_LINE_REGEX = Regex("""\n{3,}""")

    fun buildStyledImagePrompt(
        rawPrompt: String,
        style: CreativeStylePreset = CreativeStylePreset.PHOTOREALISTIC,
        aspect: CreativeAspectPreset = CreativeAspectPreset.SQUARE_1_1
    ): String {
        val clean = rawPrompt.trim()
        if (clean.isEmpty()) return ""
        return "$clean. Style: ${style.promptSuffix}. Target framing: ${aspect.ratioToken} composition. Clean frame with no watermarks or garbled text."
    }

    fun buildTextGenerationPrompt(
        topic: String,
        format: CreativeTextFormat,
        languageLabel: String
    ): String {
        val cleanTopic = topic.trim()
        val langRule = languageLabel.trim().ifBlank { "English" }
        return buildString {
            appendLine("Create original creative copy for the following brief.")
            appendLine("Format: ${format.label} — ${format.directive}")
            appendLine("Language preference: $langRule.")
            appendLine("Brief: $cleanTopic")
            append("Keep formatting crisp, immediately usable, and free of filler intros.")
        }
    }

    fun buildVideoWorkflowPrompt(
        concept: String,
        durationSeconds: Int,
        aspect: CreativeAspectPreset,
        languageLabel: String
    ): String {
        val safeDuration = durationSeconds.coerceIn(10, 120)
        val sceneCount = when {
            safeDuration <= 15 -> 3
            safeDuration <= 30 -> 4
            else -> 5
        }
        val langRule = languageLabel.trim().ifBlank { "English" }
        return buildString {
            appendLine("You are a senior video director creating a production-ready AI Video Workflow pack.")
            appendLine("Concept: ${concept.trim()}")
            appendLine("Total duration: ${safeDuration}s across $sceneCount clear scenes.")
            appendLine("Frame ratio: ${aspect.ratioToken} (${aspect.label}).")
            appendLine("Voiceover & caption language: $langRule.")
            appendLine()
            appendLine("Use this exact structure for EVERY scene so our keyframe generator can extract shot prompts:")
            appendLine("Scene 1 (0s-Xs) — Title")
            appendLine("VISUAL PROMPT: <one crisp, self-contained image generation prompt describing subject, setting, lighting, camera angle>")
            appendLine("VOICEOVER: <short spoken narration line>")
            appendLine("ON-SCREEN TEXT: <concise subtitle/caption>")
            appendLine("EDIT NOTE: <transition, pacing, or music cue>")
            appendLine()
            append("End with a concise 2-line Editing Checklist covering pacing, audio levels, and export format.")
        }
    }

    fun parseScenePromptsFromStoryboard(storyboard: String): List<String> {
        if (storyboard.isBlank()) return emptyList()
        return VISUAL_PROMPT_REGEX.findAll(storyboard)
            .map { match ->
                match.groupValues[1]
                    .trim()
                    .trim('"', '\'', '`', '*')
                    .replace(Regex("""\s+"""), " ")
            }
            .filter { it.length >= 8 }
            .distinct()
            .take(6)
            .toList()
    }

    fun buildVoiceoverReadout(rawText: String, maxChars: Int = 900): String {
        if (rawText.isBlank()) return ""
        val cleaned = rawText
            .replace(Regex("""```[\s\S]*?```"""), " ")
            .replace(MARKDOWN_HEADER_REGEX, "")
            .replace(MARKDOWN_DECORATION_REGEX, "")
            .replace(Regex("""(?im)\b(?:VISUAL\s+PROMPT|SHOT\s+PROMPT|KEYFRAME\s+PROMPT|EDIT\s+NOTE)\s*:.*$"""), "")
            .replace(Regex("""(?im)\b(?:VOICEOVER|ON-SCREEN\s+TEXT)\s*:\s*"""), "")
            .replace(MULTI_BLANK_LINE_REGEX, "\n\n")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(". ")
            .replace(Regex("""\.\s*\."""), ".")
            .trim()
        return if (cleaned.length <= maxChars) cleaned else cleaned.take(maxChars).trimEnd() + "…"
    }

    fun buildAutomatedPipelineStages(
        includeText: Boolean,
        includeVideoPlan: Boolean,
        includeImage: Boolean,
        includeVoiceover: Boolean
    ): List<CreativePipelineStage> {
        val stages = mutableListOf<CreativePipelineStage>()
        var idx = 1
        if (includeText) {
            stages.add(
                CreativePipelineStage(
                    index = idx++,
                    id = "copy",
                    title = "Generate Creative Copy",
                    detail = "Drafts hooks, captions, and CTA via Gemini"
                )
            )
        }
        if (includeVideoPlan) {
            stages.add(
                CreativePipelineStage(
                    index = idx++,
                    id = "video_plan",
                    title = "Build Video Workflow",
                    detail = "Creates timed scenes, shot prompts & edit cues"
                )
            )
        }
        if (includeImage) {
            stages.add(
                CreativePipelineStage(
                    index = idx++,
                    id = "keyframe",
                    title = "Render Keyframe Image",
                    detail = "Generates hero frame via Gemini Nano Banana 2.1"
                )
            )
        }
        if (includeVoiceover) {
            stages.add(
                CreativePipelineStage(
                    index = idx,
                    id = "voiceover",
                    title = "Synthesize Voiceover",
                    detail = "Reads narration aloud with active KHIZR voice"
                )
            )
        }
        return stages
    }

    fun extractHeadline(rawText: String, fallback: String = "KHIZR Creative Brief"): String {
        val firstLine = rawText.lineSequence()
            .map { it.replace(MARKDOWN_HEADER_REGEX, "").replace(MARKDOWN_DECORATION_REGEX, "").trim() }
            .firstOrNull { it.length >= 4 }
        return (firstLine ?: fallback).take(60)
    }

    fun exportCreativeBundleText(
        title: String,
        textOutput: String,
        videoPlan: String,
        imagePrompt: String
    ): String {
        val safeTitle = title.trim().ifBlank { "KHIZR Creative Studio Export" }
        return buildString {
            appendLine("# $safeTitle")
            appendLine("# Exported from KHIZR AI Creative Studio")
            appendLine()
            if (imagePrompt.isNotBlank()) {
                appendLine("## Hero Image Prompt")
                appendLine(imagePrompt.trim())
                appendLine()
            }
            if (textOutput.isNotBlank()) {
                appendLine("## Generated Copy")
                appendLine(textOutput.trim())
                appendLine()
            }
            if (videoPlan.isNotBlank()) {
                appendLine("## AI Video Production Workflow")
                appendLine(videoPlan.trim())
                appendLine()
            }
        }.trimEnd()
    }
}
