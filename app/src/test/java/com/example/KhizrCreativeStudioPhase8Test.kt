package com.example

import com.example.creative.CreativeAspectPreset
import com.example.creative.CreativePipelineStageStatus
import com.example.creative.CreativeStudioState
import com.example.creative.CreativeStylePreset
import com.example.creative.CreativeTextFormat
import com.example.creative.KhizrCreativeStudioEngine
import com.example.model.AiToolId
import com.example.model.KhizrDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KhizrCreativeStudioPhase8Test {

    @Test
    fun `buildStyledImagePrompt enriches prompt with style, framing, and clean guardrails`() {
        assertEquals("", KhizrCreativeStudioEngine.buildStyledImagePrompt("   "))
        val enriched = KhizrCreativeStudioEngine.buildStyledImagePrompt(
            rawPrompt = "Futuristic watch on obsidian stone",
            style = CreativeStylePreset.CINEMATIC,
            aspect = CreativeAspectPreset.PORTRAIT_9_16
        )
        assertTrue(enriched.contains("Futuristic watch on obsidian stone"))
        assertTrue(enriched.contains("cinematic film still"))
        assertTrue(enriched.contains("9:16"))
        assertTrue(enriched.contains("no watermarks"))
    }

    @Test
    fun `buildTextGenerationPrompt includes format directive, language preference, and brief`() {
        val prompt = KhizrCreativeStudioEngine.buildTextGenerationPrompt(
            topic = "Artisan coffee launch in Islamabad",
            format = CreativeTextFormat.TRILINGUAL,
            languageLabel = "Urdu script (اردو)"
        )
        assertTrue(prompt.contains("EN / UR / Roman"))
        assertTrue(prompt.contains("English, Roman Urdu, and Urdu script"))
        assertTrue(prompt.contains("Urdu script (اردو)"))
        assertTrue(prompt.contains("Artisan coffee launch in Islamabad"))
    }

    @Test
    fun `buildVideoWorkflowPrompt scales scenes with duration and requires extractable visual prompts`() {
        val shortPrompt = KhizrCreativeStudioEngine.buildVideoWorkflowPrompt(
            concept = "Product teaser",
            durationSeconds = 15,
            aspect = CreativeAspectPreset.PORTRAIT_9_16,
            languageLabel = "Roman Urdu"
        )
        assertTrue(shortPrompt.contains("3 clear scenes"))
        assertTrue(shortPrompt.contains("9:16"))
        assertTrue(shortPrompt.contains("VISUAL PROMPT:"))
        assertTrue(shortPrompt.contains("Roman Urdu"))

        val longPrompt = KhizrCreativeStudioEngine.buildVideoWorkflowPrompt(
            concept = "Brand documentary",
            durationSeconds = 90,
            aspect = CreativeAspectPreset.LANDSCAPE_16_9,
            languageLabel = "English"
        )
        assertTrue(longPrompt.contains("5 clear scenes"))
        assertTrue(longPrompt.contains("16:9"))
    }

    @Test
    fun `parseScenePromptsFromStoryboard extracts clean distinct shot prompts and skips short noise`() {
        val storyboard = """
            Scene 1 (0s-7s) — Hook
            VISUAL PROMPT: "Macro shot of rain hitting warm asphalt under neon cyan streetlights"
            VOICEOVER: Night moves fast.
            EDIT NOTE: Hard cut on beat.

            Scene 2 (7s-15s) — Reveal
            **Shot Prompt:** Low angle wide shot of sleek silver electric bike parked near glowing skyline
            VOICEOVER: Meet the future.

            Scene 3 (15s-22s) — Duplicate
            VISUAL PROMPT: Macro shot of rain hitting warm asphalt under neon cyan streetlights
            KEYFRAME PROMPT: tiny
        """.trimIndent()

        val scenes = KhizrCreativeStudioEngine.parseScenePromptsFromStoryboard(storyboard)
        assertEquals(2, scenes.size)
        assertEquals("Macro shot of rain hitting warm asphalt under neon cyan streetlights", scenes[0])
        assertEquals("Low angle wide shot of sleek silver electric bike parked near glowing skyline", scenes[1])
    }

    @Test
    fun `buildVoiceoverReadout removes markdown and technical edit notes for clean TTS playback`() {
        val raw = """
            # Scene 1
            **VISUAL PROMPT:** Wide desert sunrise drone shot
            VOICEOVER: Har nayi subah ek naya mauka laati hai.
            ON-SCREEN TEXT: Start Today
            EDIT NOTE: Crossfade 0.5s with ambient oud
            ```
            code ignored
            ```
        """.trimIndent()

        val readout = KhizrCreativeStudioEngine.buildVoiceoverReadout(raw)
        assertFalse(readout.contains("VISUAL PROMPT"))
        assertFalse(readout.contains("EDIT NOTE"))
        assertFalse(readout.contains("**"))
        assertFalse(readout.contains("code ignored"))
        assertTrue(readout.contains("Har nayi subah ek naya mauka laati hai"))
        assertTrue(readout.contains("Start Today"))
    }

    @Test
    fun `buildAutomatedPipelineStages orders enabled stages sequentially`() {
        val full = KhizrCreativeStudioEngine.buildAutomatedPipelineStages(
            includeText = true,
            includeVideoPlan = true,
            includeImage = true,
            includeVoiceover = true
        )
        assertEquals(listOf("copy", "video_plan", "keyframe", "voiceover"), full.map { it.id })
        assertEquals(listOf(1, 2, 3, 4), full.map { it.index })
        assertTrue(full.all { it.status == CreativePipelineStageStatus.PENDING })

        val partial = KhizrCreativeStudioEngine.buildAutomatedPipelineStages(
            includeText = false,
            includeVideoPlan = true,
            includeImage = false,
            includeVoiceover = true
        )
        assertEquals(listOf("video_plan", "voiceover"), partial.map { it.id })
        assertEquals(listOf(1, 2), partial.map { it.index })
    }

    @Test
    fun `exportCreativeBundleText includes populated sections and honest video workflow metadata`() {
        val bundle = KhizrCreativeStudioEngine.exportCreativeBundleText(
            title = "Summer Launch",
            textOutput = "Hook line here",
            videoPlan = "Scene 1...",
            imagePrompt = "Minimal studio bottle"
        )
        assertTrue(bundle.contains("# Summer Launch"))
        assertTrue(bundle.contains("## Hero Image Prompt"))
        assertTrue(bundle.contains("## Generated Copy"))
        assertTrue(bundle.contains("## AI Video Production Workflow"))

        val videoTool = KhizrDefaults.aiTools.first { it.id == AiToolId.AI_VIDEO_GEN }
        assertTrue(videoTool.isSupported)
        assertEquals("WORKFLOW LIVE", videoTool.statusBadge)
        assertTrue(videoTool.limitationNote.contains("MP4", ignoreCase = true))

        val defaults = CreativeStudioState()
        assertFalse(defaults.isGeneratingText)
        assertFalse(defaults.isGeneratingVideoWorkflow)
        assertFalse(defaults.isRunningPipeline)
        assertTrue(defaults.pipelineStages.isEmpty())
    }
}
