package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.creative.CreativeAspectPreset
import com.example.creative.CreativePipelineStage
import com.example.creative.CreativePipelineStageStatus
import com.example.creative.CreativeStudioState
import com.example.creative.CreativeStylePreset
import com.example.creative.CreativeTextFormat
import com.example.creative.KhizrCreativeStudioEngine
import com.example.ui.components.KhizrGlassCard
import com.example.ui.theme.LocalKhizrTheme

@Composable
fun CreativeStyleAspectControls(
    selectedStyle: CreativeStylePreset,
    selectedAspect: CreativeAspectPreset,
    onSelectStyle: (CreativeStylePreset) -> Unit,
    onSelectAspect: (CreativeAspectPreset) -> Unit
) {
    val theme = LocalKhizrTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Style Preset",
            style = MaterialTheme.typography.labelSmall,
            color = theme.textSecondary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CreativeStylePreset.entries.forEach { preset ->
                FilterChip(
                    selected = selectedStyle == preset,
                    onClick = { onSelectStyle(preset) },
                    label = { Text(preset.label, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = theme.secondaryAccent.copy(alpha = 0.22f),
                        selectedLabelColor = theme.secondaryAccent
                    ),
                    modifier = Modifier.testTag("creative_style_${preset.name.lowercase()}")
                )
            }
        }
        Text(
            text = "Frame Ratio",
            style = MaterialTheme.typography.labelSmall,
            color = theme.textSecondary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CreativeAspectPreset.entries.forEach { aspect ->
                FilterChip(
                    selected = selectedAspect == aspect,
                    onClick = { onSelectAspect(aspect) },
                    label = { Text(aspect.label, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = theme.primaryAccent.copy(alpha = 0.22f),
                        selectedLabelColor = theme.primaryAccent
                    ),
                    modifier = Modifier.testTag("creative_aspect_${aspect.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
fun CreativeVideoWorkflowPanel(
    creativeState: CreativeStudioState,
    isImageLoading: Boolean,
    isSpeakingBusy: Boolean,
    onSelectDuration: (Int) -> Unit,
    onSelectAspect: (CreativeAspectPreset) -> Unit,
    onGenerateVideoWorkflow: (String, Int, CreativeAspectPreset) -> Unit,
    onGenerateKeyframeImage: (String) -> Unit,
    onSpeakNarration: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onCancelJob: () -> Unit
) {
    val theme = LocalKhizrTheme.current
    var concept by rememberSaveable { mutableStateOf("") }
    val durations = remember { listOf(15, 30, 60) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "AI Video Workflow • Storyboard & Keyframes",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = theme.tertiaryAccent
        )
        Text(
            text = "Builds timed scenes, voiceover scripts, edit notes, and Gemini keyframe images. Direct cloud MP4 rendering (e.g., Veo) requires a separate paid API.",
            style = MaterialTheme.typography.bodySmall,
            color = theme.textSecondary
        )

        OutlinedTextField(
            value = concept,
            onValueChange = { concept = it },
            placeholder = { Text("e.g., 30s launch reel for a sleek titanium smartwatch in Karachi night lights") },
            maxLines = 3,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = theme.textPrimary),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = theme.tertiaryAccent,
                unfocusedBorderColor = theme.borderSubtle
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("creative_video_concept_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            durations.forEach { sec ->
                FilterChip(
                    selected = creativeState.selectedDurationSec == sec,
                    onClick = { onSelectDuration(sec) },
                    label = { Text("${sec}s") },
                    modifier = Modifier.testTag("creative_video_duration_$sec")
                )
            }
            CreativeAspectPreset.entries.forEach { aspect ->
                FilterChip(
                    selected = creativeState.selectedAspect == aspect,
                    onClick = { onSelectAspect(aspect) },
                    label = { Text(aspect.ratioToken) },
                    modifier = Modifier.testTag("creative_video_ratio_${aspect.name.lowercase()}")
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    onGenerateVideoWorkflow(
                        concept,
                        creativeState.selectedDurationSec,
                        creativeState.selectedAspect
                    )
                },
                enabled = concept.isNotBlank() && !creativeState.isGeneratingVideoWorkflow && !creativeState.isRunningPipeline,
                shape = theme.buttonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = theme.tertiaryAccent,
                    contentColor = theme.onPrimaryAccent
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("creative_generate_video_workflow_button")
            ) {
                Icon(Icons.Rounded.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Build Workflow", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (creativeState.isGeneratingVideoWorkflow) {
                OutlinedButton(
                    onClick = onCancelJob,
                    shape = theme.buttonShape,
                    modifier = Modifier.testTag("creative_cancel_video_button")
                ) {
                    Text("Cancel", color = theme.textPrimary)
                }
            }
        }

        if (creativeState.isGeneratingVideoWorkflow) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = theme.tertiaryAccent)
        }

        creativeState.videoWorkflowError?.let { err ->
            Surface(color = theme.errorContainerColor, shape = theme.tileShape, modifier = Modifier.fillMaxWidth()) {
                Text(err, style = MaterialTheme.typography.bodySmall, color = theme.textPrimary, modifier = Modifier.padding(10.dp))
            }
        }

        if (creativeState.videoWorkflowPlan.isNotBlank()) {
            Surface(
                color = theme.surfaceContainer.copy(alpha = 0.72f),
                shape = theme.tileShape,
                border = BorderStroke(1.dp, theme.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = creativeState.videoWorkflowPlan,
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (isSpeakingBusy) onStopSpeaking()
                                else onSpeakNarration(creativeState.videoWorkflowPlan)
                            },
                            shape = theme.buttonShape,
                            modifier = Modifier.testTag("creative_video_speak_button")
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSpeakingBusy) "Stop" else "Speak Script")
                        }
                    }
                }
            }

            if (creativeState.extractedScenePrompts.isNotEmpty()) {
                Text(
                    text = "Extracted Scene Keyframes (${creativeState.extractedScenePrompts.size})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.secondaryAccent
                )
                creativeState.extractedScenePrompts.forEachIndexed { idx, prompt ->
                    Surface(
                        color = theme.surfaceElevated,
                        shape = theme.tileShape,
                        border = BorderStroke(1.dp, theme.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Scene ${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = theme.primaryAccent
                                )
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { onGenerateKeyframeImage(prompt) },
                                enabled = !isImageLoading,
                                shape = theme.buttonShape,
                                modifier = Modifier.testTag("creative_scene_keyframe_$idx")
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Render", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreativeTextStudioCard(
    creativeState: CreativeStudioState,
    isSpeakingBusy: Boolean,
    onSelectFormat: (CreativeTextFormat) -> Unit,
    onGenerateText: (String, CreativeTextFormat) -> Unit,
    onSpeakText: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onCancelJob: () -> Unit
) {
    val theme = LocalKhizrTheme.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var topic by rememberSaveable { mutableStateOf("") }
    var copiedNotice by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val bundle = KhizrCreativeStudioEngine.exportCreativeBundleText(
                    title = KhizrCreativeStudioEngine.extractHeadline(
                        topic.ifBlank { creativeState.generatedText },
                        "KHIZR Creative Brief"
                    ),
                    textOutput = creativeState.generatedText,
                    videoPlan = creativeState.videoWorkflowPlan,
                    imagePrompt = creativeState.lastImagePrompt
                )
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(bundle.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    KhizrGlassCard(
        highlighted = creativeState.generatedText.isNotBlank(),
        cornerRadius = theme.cardCornerRadius,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "AI Text & Copy Studio",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = theme.primaryAccent
            )
            Text(
                text = "Generate hooks, captions, video scripts, product copy, emails, or trilingual EN / Roman Urdu / Urdu drafts using your active language preference.",
                style = MaterialTheme.typography.bodySmall,
                color = theme.textSecondary
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CreativeTextFormat.entries.forEach { format ->
                    FilterChip(
                        selected = creativeState.activeTextFormat == format,
                        onClick = { onSelectFormat(format) },
                        label = { Text(format.label, maxLines = 1) },
                        modifier = Modifier.testTag("creative_text_format_${format.name.lowercase()}")
                    )
                }
            }

            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it; copiedNotice = false },
                placeholder = { Text("e.g., Launching handmade leather wallets in Lahore") },
                maxLines = 3,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = theme.textPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = theme.primaryAccent,
                    unfocusedBorderColor = theme.borderSubtle
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("creative_text_brief_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onGenerateText(topic, creativeState.activeTextFormat) },
                    enabled = topic.isNotBlank() && !creativeState.isGeneratingText && !creativeState.isRunningPipeline,
                    shape = theme.buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.primaryAccent,
                        contentColor = theme.onPrimaryAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("creative_generate_text_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Generate Copy")
                }
                if (creativeState.isGeneratingText) {
                    OutlinedButton(onClick = onCancelJob, shape = theme.buttonShape) {
                        Text("Cancel", color = theme.textPrimary)
                    }
                }
            }

            if (creativeState.isGeneratingText) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = theme.primaryAccent)
            }

            creativeState.textError?.let { err ->
                Surface(color = theme.errorContainerColor, shape = theme.tileShape, modifier = Modifier.fillMaxWidth()) {
                    Text(err, style = MaterialTheme.typography.bodySmall, color = theme.textPrimary, modifier = Modifier.padding(10.dp))
                }
            }

            if (creativeState.generatedText.isNotBlank()) {
                Surface(
                    color = theme.surfaceContainer.copy(alpha = 0.72f),
                    shape = theme.tileShape,
                    border = BorderStroke(1.dp, theme.borderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = creativeState.generatedText,
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textPrimary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(creativeState.generatedText))
                            copiedNotice = true
                        },
                        shape = theme.buttonShape,
                        modifier = Modifier.testTag("creative_copy_text_button")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (copiedNotice) "Copied" else "Copy")
                    }
                    OutlinedButton(
                        onClick = {
                            if (isSpeakingBusy) onStopSpeaking()
                            else onSpeakText(creativeState.generatedText)
                        },
                        shape = theme.buttonShape,
                        modifier = Modifier.testTag("creative_speak_text_button")
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSpeakingBusy) "Stop" else "Speak")
                    }
                    OutlinedButton(
                        onClick = { exportLauncher.launch("khizr_creative_brief.md") },
                        shape = theme.buttonShape,
                        modifier = Modifier.testTag("creative_export_brief_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export Brief")
                    }
                }
            }
        }
    }
}

@Composable
fun CreativeAutomationPipelineCard(
    creativeState: CreativeStudioState,
    onRunPipeline: (String, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onCancelPipeline: () -> Unit,
    onClearWorkspace: () -> Unit
) {
    val theme = LocalKhizrTheme.current
    var concept by rememberSaveable { mutableStateOf("") }
    var includeCopy by rememberSaveable { mutableStateOf(true) }
    var includeVideoPlan by rememberSaveable { mutableStateOf(true) }
    var includeImage by rememberSaveable { mutableStateOf(false) }
    var includeVoiceover by rememberSaveable { mutableStateOf(false) }

    KhizrGlassCard(
        highlighted = creativeState.isRunningPipeline || creativeState.pipelineStages.isNotEmpty(),
        accentGold = true,
        cornerRadius = theme.cardCornerRadius,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Editing Workflow Automation",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.secondaryAccent
                )
                if (creativeState.pipelineStages.isNotEmpty() && !creativeState.isRunningPipeline) {
                    TextButton(onClick = onClearWorkspace) {
                        Text("Clear", color = theme.textMuted)
                    }
                }
            }
            Text(
                text = "Run one creative brief sequentially across copy drafting, video workflow planning, optional Gemini keyframe image rendering, and voiceover playback.",
                style = MaterialTheme.typography.bodySmall,
                color = theme.textSecondary
            )

            OutlinedTextField(
                value = concept,
                onValueChange = { concept = it },
                placeholder = { Text("One brief for the full campaign / reel…") },
                maxLines = 2,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = theme.textPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = theme.secondaryAccent,
                    unfocusedBorderColor = theme.borderSubtle
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("creative_pipeline_concept_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = includeCopy,
                    onClick = { includeCopy = !includeCopy },
                    label = { Text("Copy") },
                    modifier = Modifier.testTag("creative_pipeline_toggle_copy")
                )
                FilterChip(
                    selected = includeVideoPlan,
                    onClick = { includeVideoPlan = !includeVideoPlan },
                    label = { Text("Video Plan") },
                    modifier = Modifier.testTag("creative_pipeline_toggle_video")
                )
                FilterChip(
                    selected = includeImage,
                    onClick = { includeImage = !includeImage },
                    label = { Text("Keyframe") },
                    modifier = Modifier.testTag("creative_pipeline_toggle_image")
                )
                FilterChip(
                    selected = includeVoiceover,
                    onClick = { includeVoiceover = !includeVoiceover },
                    label = { Text("Voiceover") },
                    modifier = Modifier.testTag("creative_pipeline_toggle_voice")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onRunPipeline(concept, includeCopy, includeVideoPlan, includeImage, includeVoiceover)
                    },
                    enabled = concept.isNotBlank() &&
                        !creativeState.isRunningPipeline &&
                        (includeCopy || includeVideoPlan || includeImage || includeVoiceover),
                    shape = theme.buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.secondaryAccent,
                        contentColor = theme.onSecondaryAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("creative_run_pipeline_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Run Workflow")
                }
                if (creativeState.isRunningPipeline) {
                    OutlinedButton(
                        onClick = onCancelPipeline,
                        shape = theme.buttonShape,
                        modifier = Modifier.testTag("creative_cancel_pipeline_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop", color = theme.textPrimary)
                    }
                }
            }

            creativeState.pipelineError?.let { err ->
                Surface(color = theme.errorContainerColor, shape = theme.tileShape, modifier = Modifier.fillMaxWidth()) {
                    Text(err, style = MaterialTheme.typography.bodySmall, color = theme.textPrimary, modifier = Modifier.padding(10.dp))
                }
            }

            if (creativeState.pipelineStages.isNotEmpty()) {
                val doneCount = creativeState.pipelineStages.count {
                    it.status == CreativePipelineStageStatus.DONE || it.status == CreativePipelineStageStatus.SKIPPED
                }
                val progress = doneCount.toFloat() / creativeState.pipelineStages.size.coerceAtLeast(1).toFloat()
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = theme.secondaryAccent
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    creativeState.pipelineStages.forEach { stage ->
                        PipelineStageRow(stage)
                    }
                }
                creativeState.pipelineSummary?.let { summary ->
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = theme.successColor
                    )
                }
            }
        }
    }
}

@Composable
private fun PipelineStageRow(stage: CreativePipelineStage) {
    val theme = LocalKhizrTheme.current
    val tint = when (stage.status) {
        CreativePipelineStageStatus.DONE -> theme.successColor
        CreativePipelineStageStatus.RUNNING -> theme.secondaryAccent
        CreativePipelineStageStatus.ERROR -> theme.warningColor
        CreativePipelineStageStatus.SKIPPED -> theme.textMuted
        CreativePipelineStageStatus.PENDING -> theme.textSecondary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(theme.tileShape)
            .background(theme.surfaceContainer.copy(alpha = 0.65f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (stage.status) {
            CreativePipelineStageStatus.RUNNING -> CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                color = tint,
                strokeWidth = 2.dp
            )
            CreativePipelineStageStatus.DONE -> Icon(Icons.Rounded.CheckCircle, contentDescription = "Done", tint = tint, modifier = Modifier.size(16.dp))
            CreativePipelineStageStatus.ERROR -> Icon(Icons.Rounded.ErrorOutline, contentDescription = "Error", tint = tint, modifier = Modifier.size(16.dp))
            else -> Icon(Icons.Rounded.Schedule, contentDescription = "Pending", tint = tint, modifier = Modifier.size(16.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${stage.index}. ${stage.title}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = theme.textPrimary
            )
            Text(
                text = stage.detail,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
