package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.creative.CreativeAspectPreset
import com.example.creative.CreativeStylePreset
import com.example.creative.CreativeTextFormat
import com.example.data.ai.KhizrImageState
import com.example.model.AiToolId
import com.example.model.AiToolSpec
import com.example.model.KhizrDefaults
import com.example.model.KhizrDestination
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
import com.example.ui.theme.LocalKhizrTheme

@Composable
fun AiToolsScreen(
    uiState: KhizrUiState,
    initialSelectedTool: AiToolId? = null,
    onGenerateImage: (String, Boolean) -> Unit,
    onPickPhotoUri: (Uri) -> Unit,
    onClearPickedPhoto: () -> Unit,
    onEditPickedPhoto: (String, Boolean) -> Unit,
    onAskVisionPhoto: (String) -> Unit = {},
    onAttachVideoAndOpenChat: (Uri) -> Unit = {},
    onAttachDocumentAndOpenChat: (Uri) -> Unit = {},
    onSpeakText: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onSelectCreativeStyle: (CreativeStylePreset) -> Unit = {},
    onSelectCreativeAspect: (CreativeAspectPreset) -> Unit = {},
    onSelectCreativeDuration: (Int) -> Unit = {},
    onSelectCreativeTextFormat: (CreativeTextFormat) -> Unit = {},
    onGenerateStyledImage: (String, CreativeStylePreset, CreativeAspectPreset, Boolean) -> Unit = { p, _, _, c -> onGenerateImage(p, c) },
    onGenerateCreativeText: (String, CreativeTextFormat) -> Unit = { _, _ -> },
    onGenerateVideoWorkflow: (String, Int, CreativeAspectPreset) -> Unit = { _, _, _ -> },
    onSpeakCreativeContent: (String) -> Unit = onSpeakText,
    onRunCreativePipeline: (String, Boolean, Boolean, Boolean, Boolean) -> Unit = { _, _, _, _, _ -> },
    onCancelCreativePipeline: () -> Unit = {},
    onClearCreativeStudio: () -> Unit = {},
    onNavigate: (KhizrDestination) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val theme = LocalKhizrTheme.current

    var activeStudioTool by remember(initialSelectedTool) {
        mutableStateOf(
            when (initialSelectedTool) {
                AiToolId.AI_VIDEO_GEN, AiToolId.AI_IMAGE_GEN, AiToolId.PHOTO_EDITING, AiToolId.VOICE_GEN, AiToolId.TEXT_TO_SPEECH -> initialSelectedTool
                else -> AiToolId.AI_IMAGE_GEN
            }
        )
    }
    var unavailableToolDialog by remember(initialSelectedTool) {
        mutableStateOf(
            KhizrDefaults.aiTools.firstOrNull { it.id == initialSelectedTool && !it.isSupported }
        )
    }
    var imagePrompt by rememberSaveable { mutableStateOf("") }
    var photoEditInstruction by rememberSaveable { mutableStateOf("") }
    var ttsPrompt by rememberSaveable { mutableStateOf("") }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickPhotoUri(uri)
            activeStudioTool = AiToolId.PHOTO_EDITING
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachVideoAndOpenChat(uri)
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onAttachDocumentAndOpenChat(uri)
        }
    }

    if (unavailableToolDialog != null) {
        val tool = unavailableToolDialog!!
        AlertDialog(
            onDismissRequest = { unavailableToolDialog = null },
            containerColor = theme.surfaceElevated,
            titleContentColor = theme.secondaryAccent,
            textContentColor = theme.textSecondary,
            title = { Text("${tool.title} • ${tool.statusBadge}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tool.limitationNote, style = MaterialTheme.typography.bodyMedium)
                    if (tool.id == AiToolId.BG_REMOVER) {
                        Text(
                            text = "Tip: You can use Photo Editing with Gemini Nano Banana 2.1 and type \"Remove the background\" on a picked photo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.primaryAccent
                        )
                    }
                }
            },
            confirmButton = {
                if (tool.id == AiToolId.BG_REMOVER) {
                    Button(
                        onClick = {
                            unavailableToolDialog = null
                            activeStudioTool = AiToolId.PHOTO_EDITING
                            photoEditInstruction = "Cleanly remove the background and place subject on solid dark obsidian"
                        },
                        shape = theme.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent, contentColor = theme.onPrimaryAccent)
                    ) {
                        Text("Try Photo Edit")
                    }
                } else {
                    TextButton(onClick = { unavailableToolDialog = null }) {
                        Text("Understood", color = theme.primaryAccent)
                    }
                }
            },
            dismissButton = {
                if (tool.id == AiToolId.BG_REMOVER) {
                    TextButton(onClick = { unavailableToolDialog = null }) {
                        Text(stringResource(R.string.action_cancel), color = theme.textSecondary)
                    }
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            KhizrTopBar(
                title = "KHIZR Creative Studio",
                subtitle = "Images, Video Workflow, Voice & Copy",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 3x3 Tool Grid matching Reference Image 1 Bottom 2nd panel
                KhizrDefaults.aiTools.chunked(3).forEach { rowTools ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowTools.forEach { tool ->
                            val isSelected = tool.id == activeStudioTool
                            AiToolGridCard(
                                tool = tool,
                                selected = isSelected,
                                onClick = {
                                    when {
                                        tool.id == AiToolId.MORE_TOOLS -> onNavigate(KhizrDestination.SMART_FEATURES)
                                        !tool.isSupported -> unavailableToolDialog = tool
                                        else -> activeStudioTool = tool.id
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_tool_${tool.id.name.lowercase()}")
                            )
                        }
                    }
                }

                // Active Working Studio Panel (No Fake Features!)
                KhizrGlassCard(
                    highlighted = true,
                    accentGold = activeStudioTool == AiToolId.AI_IMAGE_GEN || activeStudioTool == AiToolId.PHOTO_EDITING,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (activeStudioTool) {
                            AiToolId.AI_VIDEO_GEN -> {
                                CreativeVideoWorkflowPanel(
                                    creativeState = uiState.creativeState,
                                    isImageLoading = uiState.imageState is KhizrImageState.Loading,
                                    isSpeakingBusy = uiState.isSpeaking || uiState.isPreparingSpeech,
                                    onSelectDuration = onSelectCreativeDuration,
                                    onSelectAspect = onSelectCreativeAspect,
                                    onGenerateVideoWorkflow = onGenerateVideoWorkflow,
                                    onGenerateKeyframeImage = { scenePrompt ->
                                        onGenerateStyledImage(
                                            scenePrompt,
                                            uiState.creativeState.selectedStyle,
                                            uiState.creativeState.selectedAspect,
                                            false
                                        )
                                    },
                                    onSpeakNarration = onSpeakCreativeContent,
                                    onStopSpeaking = onStopSpeaking,
                                    onCancelJob = onCancelCreativePipeline
                                )
                            }

                            AiToolId.AI_IMAGE_GEN -> {
                                Text(
                                    text = "AI Image Generation • Gemini Nano Banana 2.1",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = theme.secondaryAccent
                                )
                                Text(
                                    text = "Creates live images via Firebase AI Logic (takes ~30–60s; requires active Firebase Blaze quota).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textSecondary
                                )
                                CreativeStyleAspectControls(
                                    selectedStyle = uiState.creativeState.selectedStyle,
                                    selectedAspect = uiState.creativeState.selectedAspect,
                                    onSelectStyle = onSelectCreativeStyle,
                                    onSelectAspect = onSelectCreativeAspect
                                )
                                OutlinedTextField(
                                    value = imagePrompt,
                                    onValueChange = { imagePrompt = it },
                                    placeholder = { Text("e.g., Futuristic Mars base at sunset, photorealistic") },
                                    maxLines = 3,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = theme.textPrimary),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = theme.secondaryAccent,
                                        unfocusedBorderColor = theme.borderSubtle
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tools_image_prompt_input")
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = {
                                            onGenerateStyledImage(
                                                imagePrompt,
                                                uiState.creativeState.selectedStyle,
                                                uiState.creativeState.selectedAspect,
                                                false
                                            )
                                        },
                                        enabled = imagePrompt.isNotBlank() && uiState.imageState !is KhizrImageState.Loading,
                                        shape = theme.buttonShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = theme.secondaryAccent, contentColor = theme.onSecondaryAccent),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("tools_generate_image_button")
                                    ) {
                                        Text("Generate Image")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onGenerateStyledImage(
                                                imagePrompt,
                                                uiState.creativeState.selectedStyle,
                                                uiState.creativeState.selectedAspect,
                                                true
                                            )
                                            onNavigate(KhizrDestination.AI_CHAT)
                                        },
                                        enabled = imagePrompt.isNotBlank() && uiState.imageState !is KhizrImageState.Loading,
                                        shape = theme.buttonShape,
                                        border = BorderStroke(1.dp, theme.borderSubtle),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Send to Chat", color = theme.primaryAccent)
                                    }
                                }
                            }

                            AiToolId.PHOTO_EDITING -> {
                                Text(
                                    text = "Photo Vision Q&A & AI Editing • Gemini",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = theme.primaryAccent
                                )
                                Text(
                                    text = "Select a photo or document privately via Android Photo Picker (no storage permissions requested) to ask Gemini Vision questions or transform the image.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        shape = theme.buttonShape,
                                        border = BorderStroke(1.dp, theme.primaryAccent.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("tools_pick_photo_button")
                                    ) {
                                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = theme.primaryAccent)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            if (uiState.selectedSourceBitmap == null) "Pick Photo" else "Change Photo",
                                            color = theme.primaryAccent
                                        )
                                    }
                                    if (uiState.selectedSourceBitmap != null) {
                                        TextButton(onClick = onClearPickedPhoto) {
                                            Text("Clear", color = theme.textMuted)
                                        }
                                    }
                                }
                                if (uiState.selectedSourceBitmap != null) {
                                    Image(
                                        bitmap = uiState.selectedSourceBitmap.asImageBitmap(),
                                        contentDescription = "Source photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(150.dp)
                                            .clip(theme.tileShape)
                                    )
                                }
                                OutlinedTextField(
                                    value = photoEditInstruction,
                                    onValueChange = { photoEditInstruction = it },
                                    placeholder = { Text("Ask a question OR enter edit prompt (e.g., Translate this receipt / Golden hour lighting)") },
                                    maxLines = 3,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = theme.textPrimary),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = theme.primaryAccent,
                                        unfocusedBorderColor = theme.borderSubtle
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tools_photo_edit_input")
                                )
                                Button(
                                    onClick = { onEditPickedPhoto(photoEditInstruction, false) },
                                    enabled = uiState.selectedSourceBitmap != null &&
                                        photoEditInstruction.isNotBlank() &&
                                        uiState.imageState !is KhizrImageState.Loading,
                                    shape = theme.buttonShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent, contentColor = theme.onPrimaryAccent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tools_apply_photo_edit_button")
                                ) {
                                    Text("Apply Gemini Photo Edit")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val q = photoEditInstruction.trim().ifBlank {
                                            "Analyze this image or document and explain its key details clearly."
                                        }
                                        onAskVisionPhoto(q)
                                    },
                                    enabled = uiState.selectedSourceBitmap != null && !uiState.isGenerating,
                                    shape = theme.buttonShape,
                                    border = BorderStroke(1.dp, theme.borderBright),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tools_ask_vision_button")
                                ) {
                                    Text("Ask KHIZR About Photo (Vision Q&A)", color = theme.secondaryAccent)
                                }
                            }

                            AiToolId.VOICE_GEN, AiToolId.TEXT_TO_SPEECH -> {
                                Text(
                                    text = "KHIZR Voice Studio • ${uiState.activeVoiceName}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = theme.primaryAccent
                                )
                                Text(
                                    text = "Type any English, Roman Urdu, or Urdu script line to synthesize live audio using ${uiState.selectedVoiceOption.labelWithGender} (or gender-matched offline fallback).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textSecondary
                                )
                                OutlinedTextField(
                                    value = ttsPrompt,
                                    onValueChange = { ttsPrompt = it },
                                    placeholder = { Text("Type text for KHIZR to speak…") },
                                    maxLines = 4,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = theme.textPrimary),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = theme.primaryAccent,
                                        unfocusedBorderColor = theme.borderSubtle
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tools_tts_input")
                                )
                                val busy = uiState.isSpeaking || uiState.isPreparingSpeech
                                Button(
                                    onClick = { if (busy) onStopSpeaking() else onSpeakText(ttsPrompt) },
                                    enabled = busy || ttsPrompt.isNotBlank(),
                                    shape = theme.buttonShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent, contentColor = theme.onPrimaryAccent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tools_tts_speak_button")
                                ) {
                                    if (uiState.isPreparingSpeech) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = theme.onPrimaryAccent, strokeWidth = 2.dp)
                                    } else {
                                        Icon(if (busy) Icons.Rounded.Stop else Icons.Rounded.GraphicEq, contentDescription = null)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (busy) "Stop Audio" else "Generate & Speak")
                                }
                            }

                            else -> Unit
                        }

                        // Real Image Generation / Editing Output Renderer (Strict No-Mock Policy)
                        when (val imgState = uiState.imageState) {
                            is KhizrImageState.Loading -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(theme.tileShape)
                                        .background(theme.surfaceContainer.copy(alpha = 0.85f))
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = theme.secondaryAccent, strokeWidth = 2.dp)
                                    Text("Generating image with Gemini (30–60s)…", style = MaterialTheme.typography.bodySmall, color = theme.secondaryAccent)
                                }
                            }
                            is KhizrImageState.Success -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Image(
                                        bitmap = imgState.bitmap.asImageBitmap(),
                                        contentDescription = imgState.caption,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 180.dp, max = 300.dp)
                                            .clip(theme.tileShape)
                                            .border(1.dp, theme.borderBright, theme.tileShape)
                                    )
                                    Text(
                                        text = "Saved locally: ${imgState.caption}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = theme.successColor
                                    )
                                }
                            }
                            is KhizrImageState.Error -> {
                                Surface(
                                    color = theme.errorContainerColor,
                                    shape = theme.tileShape,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = imgState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = theme.textPrimary,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                            KhizrImageState.Idle -> Unit
                        }
                    }
                }

                // Phase 8: AI Text & Copy Studio
                CreativeTextStudioCard(
                    creativeState = uiState.creativeState,
                    isSpeakingBusy = uiState.isSpeaking || uiState.isPreparingSpeech,
                    onSelectFormat = onSelectCreativeTextFormat,
                    onGenerateText = onGenerateCreativeText,
                    onSpeakText = onSpeakCreativeContent,
                    onStopSpeaking = onStopSpeaking,
                    onCancelJob = onCancelCreativePipeline
                )

                // Phase 8: Editing Workflow Automation Pipeline
                CreativeAutomationPipelineCard(
                    creativeState = uiState.creativeState,
                    onRunPipeline = onRunCreativePipeline,
                    onCancelPipeline = onCancelCreativePipeline,
                    onClearWorkspace = onClearCreativeStudio
                )

                // Video & Document AI Analyzer Card (Zero-Permission Pickers)
                KhizrGlassCard(
                    highlighted = true,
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
                            text = "Video & Document AI Analyzer",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.primaryAccent
                        )
                        Text(
                            text = "Upload any video clip (< 18 MB) or PDF / TXT / CSV / JSON document via Play-safe Android pickers and ask KHIZR questions in Chat.",
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.textSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    videoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, theme.secondaryAccent.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tools_upload_video_button")
                            ) {
                                Icon(Icons.Rounded.MovieCreation, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Analyze Video", color = theme.secondaryAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    documentPickerLauncher.launch(
                                        arrayOf("application/pdf", "text/*", "application/json", "application/xml")
                                    )
                                },
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, theme.successColor.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tools_upload_document_button")
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = theme.successColor, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Analyze Doc", color = theme.successColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // App, Game & Website Builder Studio Banner
                KhizrGlassCard(
                    highlighted = true,
                    accentGold = true,
                    cornerRadius = theme.cardCornerRadius,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(KhizrDestination.BUILDER_STUDIO) }
                        .testTag("tools_open_builder_studio")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        theme.surfacePrimary,
                                        theme.primaryAccent.copy(alpha = 0.14f),
                                        theme.secondaryAccent.copy(alpha = 0.16f)
                                    )
                                )
                            )
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(theme.tileShape)
                                .background(theme.secondaryAccent.copy(alpha = 0.16f))
                                .border(1.dp, theme.borderBright, theme.tileShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Code, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(22.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "App, Game & Website Builder",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = theme.textPrimary
                            )
                            Text(
                                text = "Build websites, playable HTML5 games & Kotlin Compose screens",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.primaryAccent
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = theme.secondaryAccent)
                    }
                }

                // Bottom Glowing Pill Banner matching Reference Image 1
                KhizrGlassCard(
                    highlighted = true,
                    accentGold = true,
                    cornerRadius = 50.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(KhizrDestination.SMART_FEATURES) }
                        .testTag("tools_bottom_explore_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        theme.surfacePrimary,
                                        theme.surfaceContainer,
                                        theme.tertiaryAccent.copy(alpha = 0.18f)
                                    )
                                )
                            )
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Create • Edit • Generate",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = theme.textPrimary
                            )
                            Text(
                                text = "Explore Smart Features & Voice Tools",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.secondaryAccent
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = theme.secondaryAccent)
                    }
                }
            }
        }
    }
}

@Composable
private fun AiToolGridCard(
    tool: AiToolSpec,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalKhizrTheme.current
    val (icon, tint) = toolIconAndTint(tool.id)
    KhizrGlassCard(
        highlighted = selected,
        accentGold = selected && tool.isSupported,
        cornerRadius = theme.tileCornerRadius,
        modifier = modifier
            .height(126.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(theme.tileShape)
                    .background(tint.copy(alpha = 0.16f))
                    .border(1.dp, tint.copy(alpha = 0.45f), theme.tileShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = tool.title, tint = tint, modifier = Modifier.size(22.dp))
            }

            Text(
                text = tool.title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = theme.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            val badgeTint = if (tool.isSupported) theme.successColor else theme.warningColor
            Surface(
                shape = RoundedCornerShape(50),
                color = badgeTint.copy(alpha = 0.14f)
            ) {
                Text(
                    text = tool.statusBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun toolIconAndTint(id: AiToolId): Pair<ImageVector, Color> {
    val theme = LocalKhizrTheme.current
    return when (id) {
        AiToolId.AI_VIDEO_GEN -> Icons.Rounded.MovieCreation to theme.tertiaryAccent
        AiToolId.AI_IMAGE_GEN -> Icons.Rounded.Image to theme.successColor
        AiToolId.VIDEO_EDITING -> Icons.Rounded.VideoCall to theme.primaryAccent
        AiToolId.PHOTO_EDITING -> Icons.Rounded.AutoFixHigh to theme.primaryAccent
        AiToolId.VOICE_GEN -> Icons.Rounded.Mic to theme.warningColor
        AiToolId.TEXT_TO_SPEECH -> Icons.Rounded.RecordVoiceOver to theme.primaryAccent
        AiToolId.BG_REMOVER -> Icons.Rounded.ContentCut to theme.secondaryAccent
        AiToolId.VIDEO_EFFECTS -> Icons.Rounded.AutoAwesome to theme.secondaryAccent
        AiToolId.MORE_TOOLS -> Icons.Rounded.GridView to theme.primaryAccent
    }
}
