package com.example.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.KhizrImageState
import com.example.data.ai.KhizrMediaDocumentHelper
import com.example.data.ai.KhizrPendingAttachment
import com.example.data.local.ChatMessageEntity
import com.example.model.KhizrDefaults
import com.example.model.LanguageMode
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.LanguageModeSelectorRow
import com.example.ui.theme.ChatBubbleStyle
import com.example.ui.theme.KhizrThemeSpec
import com.example.ui.theme.LocalKhizrTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    uiState: KhizrUiState,
    onSendMessage: (String) -> Unit,
    onMicClick: () -> Unit,
    onSelectLanguage: (LanguageMode) -> Unit,
    onNewSession: () -> Unit,
    onSpeakMessage: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onGenerateImageInChat: (String) -> Unit,
    onPickPhotoUri: (Uri) -> Unit,
    onEditPhotoInChat: (String) -> Unit,
    onAttachVisionPhotoUri: (Uri) -> Unit = onPickPhotoUri,
    onAttachVideoUri: (Uri) -> Unit = {},
    onAttachDocumentUri: (Uri) -> Unit = {},
    onClearAttachment: () -> Unit = {},
    onClearVisionPhoto: () -> Unit = onClearAttachment,
    onAskAboutAttachedPhoto: (String) -> Unit = {},
    onAnalyzeAttachment: (String) -> Unit = onAskAboutAttachedPhoto,
    onRunSharedTextAction: (String) -> Unit = {},
    onSaveSharedTextAsNote: () -> Unit = {},
    onDismissSharedText: () -> Unit = {},
    onOpenVoiceAssistant: () -> Unit,
    onSelectDisambiguationApp: (com.example.smart.InstalledAppInfo) -> Unit = {},
    onStopAutomation: () -> Unit = {},
    onPauseAutomation: () -> Unit = {},
    onResumeAutomation: () -> Unit = {},
    onConfirmAutomationStep: (Boolean) -> Unit = {},
    onDismissActionClarification: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val theme = LocalKhizrTheme.current
    var draft by rememberSaveable { mutableStateOf("") }
    var showMediaSheet by remember { mutableStateOf(false) }
    var imagePromptDraft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copiedToast = stringResource(R.string.chat_copied_toast)

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachVisionPhotoUri(uri)
            showMediaSheet = true
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachVideoUri(uri)
            showMediaSheet = false
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onAttachDocumentUri(uri)
            showMediaSheet = false
        }
    }

    val itemCount = uiState.messages.size + if (uiState.isGenerating) 1 else 0
    LaunchedEffect(itemCount) {
        if (itemCount > 0) listState.animateScrollToItem(itemCount - 1)
    }
    LaunchedEffect(uiState.streamingReply.length) {
        if (uiState.isGenerating && uiState.streamingReply.isNotEmpty() && itemCount > 0) {
            listState.scrollToItem(itemCount - 1)
        }
    }

    if (showMediaSheet) {
        AlertDialog(
            onDismissRequest = { showMediaSheet = false },
            containerColor = theme.surfacePrimary,
            titleContentColor = theme.textPrimary,
            textContentColor = theme.textSecondary,
            title = { Text("KHIZR Media & Document Picker") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Upload a Photo, Video, or Document (PDF/TXT/CSV/JSON) privately with zero storage permissions to analyze with Gemini — or generate/edit images below.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        border = BorderStroke(1.dp, theme.borderSubtle),
                        shape = theme.buttonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("picker_pick_photo_button")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = theme.primaryAccent)
                        Spacer(Modifier.width(8.dp))
                        Text("Pick Photo (Vision / Edit)", color = theme.primaryAccent)
                    }
                    OutlinedButton(
                        onClick = {
                            videoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        border = BorderStroke(1.dp, theme.secondaryAccent.copy(alpha = 0.65f)),
                        shape = theme.buttonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("picker_pick_video_button")
                    ) {
                        Icon(Icons.Rounded.MovieCreation, contentDescription = null, tint = theme.secondaryAccent)
                        Spacer(Modifier.width(8.dp))
                        Text("Upload Video (Analyze • max 18 MB)", color = theme.secondaryAccent)
                    }
                    OutlinedButton(
                        onClick = {
                            documentPickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/*",
                                    "application/json",
                                    "application/xml"
                                )
                            )
                        },
                        border = BorderStroke(1.dp, theme.successColor.copy(alpha = 0.65f)),
                        shape = theme.buttonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("picker_pick_document_button")
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = theme.successColor)
                        Spacer(Modifier.width(8.dp))
                        Text("Upload Document (PDF / TXT / CSV)", color = theme.successColor)
                    }
                    if (uiState.selectedSourceBitmap != null) {
                        Image(
                            bitmap = uiState.selectedSourceBitmap.asImageBitmap(),
                            contentDescription = "Selected photo preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .clip(theme.tileShape)
                        )
                    }
                    OutlinedTextField(
                        value = imagePromptDraft,
                        onValueChange = { imagePromptDraft = it },
                        placeholder = {
                            Text(
                                if (uiState.selectedSourceBitmap != null) "Question about photo, or edit instruction…"
                                else "Or describe an image to generate…"
                            )
                        },
                        singleLine = false,
                        maxLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = theme.primaryAccent,
                            unfocusedBorderColor = theme.borderSubtle,
                            focusedTextColor = theme.textPrimary,
                            unfocusedTextColor = theme.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (uiState.selectedSourceBitmap != null) {
                        Button(
                            onClick = {
                                val question = imagePromptDraft.trim()
                                imagePromptDraft = ""
                                showMediaSheet = false
                                onAskAboutAttachedPhoto(question)
                            },
                            shape = theme.buttonShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.secondaryAccent,
                                contentColor = theme.onSecondaryAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chat_vision_qa_button")
                        ) {
                            Icon(Icons.Rounded.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (imagePromptDraft.isBlank()) "Analyze Photo in Chat"
                                else "Ask KHIZR About Photo"
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val prompt = imagePromptDraft.trim()
                        if (prompt.isNotEmpty()) {
                            if (uiState.selectedSourceBitmap != null) {
                                onEditPhotoInChat(prompt)
                            } else {
                                onGenerateImageInChat(prompt)
                            }
                            imagePromptDraft = ""
                            showMediaSheet = false
                        }
                    },
                    enabled = imagePromptDraft.isNotBlank() && uiState.imageState !is KhizrImageState.Loading,
                    shape = theme.buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.primaryAccent,
                        contentColor = theme.onPrimaryAccent
                    )
                ) {
                    Text(if (uiState.selectedSourceBitmap != null) "Edit & Send" else "Generate Image")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMediaSheet = false }) {
                    Text(stringResource(R.string.action_cancel), color = theme.textSecondary)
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
                .widthIn(max = 760.dp)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(theme.tileShape)
                            .background(theme.surfaceElevated.copy(alpha = 0.80f))
                            .border(1.dp, theme.borderSubtle, theme.tileShape)
                            .testTag("chat_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back_desc),
                            tint = theme.textPrimary
                        )
                    }

                    Image(
                        painter = painterResource(id = R.drawable.img_khizr_avatar),
                        contentDescription = stringResource(R.string.brand_title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, theme.secondaryAccent, CircleShape)
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.chat_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = theme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(theme.successColor)
                            )
                            Text(
                                text = "Online • ${uiState.preferences.responseStyle.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.successColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenVoiceAssistant,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(theme.surfaceElevated.copy(alpha = 0.80f))
                            .border(1.dp, theme.borderSubtle, CircleShape)
                            .testTag("chat_voice_mode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Open Voice Assistant",
                            tint = theme.primaryAccent
                        )
                    }

                    IconButton(
                        onClick = onNewSession,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(theme.surfaceElevated.copy(alpha = 0.80f))
                            .border(1.dp, theme.borderSubtle, CircleShape)
                            .testTag("chat_new_session_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddComment,
                            contentDescription = stringResource(R.string.voice_new_session),
                            tint = theme.secondaryAccent
                        )
                    }
                }

                LanguageModeSelectorRow(
                    selectedMode = uiState.preferences.languageMode,
                    onSelectMode = onSelectLanguage
                )
            }

            uiState.sharedIncomingText?.let { sharedText ->
                Surface(
                    color = theme.surfacePrimary.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, theme.secondaryAccent),
                    shape = theme.tileShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("chat_shared_text_banner")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Shared to KHIZR",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = theme.secondaryAccent
                            )
                            IconButton(
                                onClick = onDismissSharedText,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss shared text", tint = theme.textSecondary)
                            }
                        }
                        Text(
                            text = sharedText,
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.textPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AssistChip(
                                onClick = { onRunSharedTextAction("Summarize the following shared text clearly:") },
                                label = { Text("Summarize", color = theme.primaryAccent) },
                                border = BorderStroke(1.dp, theme.borderSubtle),
                                colors = AssistChipDefaults.assistChipColors(containerColor = theme.surfaceContainer)
                            )
                            AssistChip(
                                onClick = { onRunSharedTextAction("Translate and explain this shared text in natural Urdu script (اردو):") },
                                label = { Text("Urdu", color = theme.primaryAccent) },
                                border = BorderStroke(1.dp, theme.borderSubtle),
                                colors = AssistChipDefaults.assistChipColors(containerColor = theme.surfaceContainer)
                            )
                            AssistChip(
                                onClick = { onRunSharedTextAction("Translate and explain this shared text in clear English:") },
                                label = { Text("English", color = theme.primaryAccent) },
                                border = BorderStroke(1.dp, theme.borderSubtle),
                                colors = AssistChipDefaults.assistChipColors(containerColor = theme.surfaceContainer)
                            )
                            AssistChip(
                                onClick = onSaveSharedTextAsNote,
                                leadingIcon = { Icon(Icons.Rounded.EditNote, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(16.dp)) },
                                label = { Text("Save Note", color = theme.secondaryAccent) },
                                border = BorderStroke(1.dp, theme.secondaryAccent.copy(alpha = 0.6f)),
                                colors = AssistChipDefaults.assistChipColors(containerColor = theme.surfaceContainer)
                            )
                            AssistChip(
                                onClick = { onSpeakMessage(sharedText) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = theme.successColor, modifier = Modifier.size(16.dp)) },
                                label = { Text("Speak", color = theme.successColor) },
                                border = BorderStroke(1.dp, theme.successColor.copy(alpha = 0.5f)),
                                colors = AssistChipDefaults.assistChipColors(containerColor = theme.surfaceContainer)
                            )
                        }
                    }
                }
            }

            if (uiState.imageState is KhizrImageState.Loading) {
                Surface(
                    color = theme.surfacePrimary.copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, theme.secondaryAccent),
                    shape = theme.tileShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = theme.secondaryAccent,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Synthesizing image with Gemini Nano Banana 2.1 (30–60s)…",
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.secondaryAccent
                        )
                    }
                }
            } else if (uiState.imageState is KhizrImageState.Error) {
                Surface(
                    color = theme.errorContainerColor,
                    shape = theme.tileShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = uiState.imageState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (uiState.messages.isEmpty() && !uiState.isGenerating) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    KhizrGlassCard(
                        highlighted = true,
                        accentGold = true,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_launcher_emblem),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, theme.secondaryAccent, CircleShape)
                            )
                            Text(
                                text = stringResource(R.string.chat_empty_title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = theme.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.chat_empty_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = theme.textSecondary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            KhizrDefaults.quickPrompts.take(3).forEachIndexed { idx, prompt ->
                                Surface(
                                    shape = theme.tileShape,
                                    color = theme.surfacePrimary.copy(alpha = 0.85f),
                                    border = BorderStroke(1.dp, theme.borderSubtle),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSendMessage(prompt.prompt) }
                                        .testTag("chat_starter_$idx")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        UrduAwareText(
                                            text = prompt.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = theme.textPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = prompt.tag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = theme.secondaryAccent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(theme.sectionGap * 0.85f)
                ) {
                    items(items = uiState.messages, key = { it.id }) { message ->
                        val isThisSpeaking = uiState.isSpeaking && uiState.speakingText == message.content
                        val isThisPreparing = uiState.isPreparingSpeech && uiState.speakingText == message.content
                        ChatBubbleItem(
                            message = message,
                            theme = theme,
                            isSpeaking = isThisSpeaking,
                            isPreparingSpeech = isThisPreparing,
                            onSpeak = {
                                if (isThisSpeaking || isThisPreparing) onStopSpeaking()
                                else onSpeakMessage(message.content)
                            },
                            onCopy = {
                                clipboard.setText(AnnotatedString(message.content))
                                Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
                            }
                        )
                    }

                    if (uiState.isGenerating) {
                        item(key = "streaming_assistant_bubble") {
                            StreamingAssistantBubble(
                                text = uiState.streamingReply,
                                theme = theme
                            )
                        }
                    }
                }
            }

            if (uiState.isListening || uiState.isTranscribing) {
                val liveText = when {
                    uiState.isTranscribing -> "Transcribing recorded speech…"
                    uiState.partialTranscript.isNotBlank() -> "Recognized: ${uiState.partialTranscript}"
                    uiState.recognitionStatusText.isNotBlank() -> uiState.recognitionStatusText
                    else -> "Listening… Speak clearly (tap mic to finish)"
                }
                Surface(
                    color = theme.successColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, theme.successColor.copy(alpha = 0.45f)),
                    shape = theme.tileShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = liveText,
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.successColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (uiState.automationState.isRunning ||
                uiState.automationState.pendingConfirmationStep != null ||
                uiState.pendingActionClarification != null
            ) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    AutomationLiveBannerCard(
                        uiState = uiState,
                        onStopAutomation = onStopAutomation,
                        onConfirmStep = onConfirmAutomationStep,
                        onDismissClarification = onDismissActionClarification,
                        onPauseAutomation = onPauseAutomation,
                        onResumeAutomation = onResumeAutomation
                    )
                }
            }

            if (uiState.pendingAppDisambiguation.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.pendingAppDisambiguation.take(3).forEach { candidate ->
                        OutlinedButton(
                            onClick = { onSelectDisambiguationApp(candidate) },
                            border = BorderStroke(1.dp, theme.secondaryAccent.copy(alpha = 0.65f)),
                            shape = theme.buttonShape,
                            modifier = Modifier.testTag("disambiguate_${candidate.packageName}")
                        ) {
                            Text(
                                text = candidate.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = theme.secondaryAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            uiState.pendingAttachment?.let { attachment ->
                Surface(
                    color = theme.surfacePrimary.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, theme.borderBright),
                    shape = theme.tileShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("chat_vision_attachment_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (attachment) {
                            is KhizrPendingAttachment.Photo -> {
                                Image(
                                    bitmap = attachment.bitmap.asImageBitmap(),
                                    contentDescription = "Attached photo for Vision Q&A",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(1.dp, theme.secondaryAccent, RoundedCornerShape(8.dp))
                                )
                            }
                            is KhizrPendingAttachment.Video -> {
                                if (attachment.thumbnail != null) {
                                    Image(
                                        bitmap = attachment.thumbnail.asImageBitmap(),
                                        contentDescription = "Attached video thumbnail",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, theme.secondaryAccent, RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(theme.secondaryAccent.copy(alpha = 0.16f))
                                            .border(1.dp, theme.secondaryAccent, RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.MovieCreation, contentDescription = null, tint = theme.secondaryAccent)
                                    }
                                }
                            }
                            is KhizrPendingAttachment.Document -> {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(theme.successColor.copy(alpha = 0.16f))
                                        .border(1.dp, theme.successColor.copy(alpha = 0.6f), RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (attachment.isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = theme.successColor
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            val titleText = when (attachment) {
                                is KhizrPendingAttachment.Photo -> "Photo attached for Vision Q&A"
                                is KhizrPendingAttachment.Video -> "Video: ${attachment.fileName}"
                                is KhizrPendingAttachment.Document -> "Document: ${attachment.fileName}"
                            }
                            val subtitleText = when (attachment) {
                                is KhizrPendingAttachment.Photo -> "Type a question or tap Send to analyze"
                                is KhizrPendingAttachment.Video -> {
                                    val dur = KhizrMediaDocumentHelper.formatDurationMs(attachment.durationMs)
                                    val size = KhizrMediaDocumentHelper.formatFileSize(attachment.sizeBytes)
                                    listOf(dur, size, "Ready to analyze").filter { it.isNotBlank() }.joinToString(" • ")
                                }
                                is KhizrPendingAttachment.Document -> {
                                    val size = KhizrMediaDocumentHelper.formatFileSize(attachment.sizeBytes)
                                    val kind = if (attachment.isPdf) "PDF" else "Text"
                                    "$kind • $size • Ready to analyze"
                                }
                            }
                            Text(
                                text = titleText,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = theme.primaryAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (attachment !is KhizrPendingAttachment.Photo && !uiState.isGenerating) {
                            TextButton(
                                onClick = {
                                    val q = draft.trim()
                                    draft = ""
                                    onAnalyzeAttachment(q)
                                }
                            ) {
                                Text("Analyze", color = theme.primaryAccent)
                            }
                        }
                        TextButton(onClick = onClearAttachment) {
                            Text("Clear", color = theme.secondaryAccent)
                        }
                    }
                }
            }

            // Bottom Composer Dock styled cleanly to active theme
            Surface(
                color = theme.surfacePrimary.copy(alpha = 0.95f),
                border = BorderStroke(1.dp, theme.borderSubtle),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { showMediaSheet = true },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(theme.surfaceContainer)
                            .border(1.dp, theme.borderSubtle, CircleShape)
                            .testTag("chat_attach_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AttachFile,
                            contentDescription = stringResource(R.string.chat_attach_desc),
                            tint = theme.textSecondary
                        )
                    }

                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = {
                            Text(
                                text = when (uiState.pendingAttachment) {
                                    is KhizrPendingAttachment.Video -> "Ask anything about this video…"
                                    is KhizrPendingAttachment.Document -> "Ask anything about this document…"
                                    is KhizrPendingAttachment.Photo -> "Ask anything about this photo…"
                                    null -> stringResource(R.string.chat_input_placeholder)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = theme.textMuted
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = theme.textPrimary),
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if ((draft.isNotBlank() || uiState.pendingAttachment != null) && !uiState.isGenerating) {
                                    val toSend = draft
                                    draft = ""
                                    onSendMessage(toSend)
                                }
                            }
                        ),
                        shape = theme.buttonShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = theme.primaryAccent,
                            unfocusedBorderColor = theme.borderSubtle,
                            focusedContainerColor = theme.voidBackground.copy(alpha = 0.72f),
                            unfocusedContainerColor = theme.voidBackground.copy(alpha = 0.56f),
                            cursorColor = theme.primaryAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_text_input")
                    )

                    IconButton(
                        onClick = onMicClick,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (uiState.isListening) theme.successColor.copy(alpha = 0.25f)
                                else theme.successColor.copy(alpha = 0.14f)
                            )
                            .border(1.dp, theme.successColor.copy(alpha = 0.65f), CircleShape)
                            .testTag("chat_mic_button")
                    ) {
                        Icon(
                            imageVector = if (uiState.isListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                            contentDescription = stringResource(R.string.chat_mic_desc),
                            tint = theme.successColor
                        )
                    }

                    val canSend = (draft.isNotBlank() || uiState.pendingAttachment != null) && !uiState.isGenerating
                    IconButton(
                        onClick = {
                            if (canSend) {
                                val toSend = draft
                                draft = ""
                                onSendMessage(toSend)
                            }
                        },
                        enabled = canSend,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (canSend) theme.primaryAccent else theme.surfaceContainer.copy(alpha = 0.55f))
                            .testTag("chat_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.chat_send_desc),
                            tint = if (canSend) theme.onPrimaryAccent else theme.textMuted
                        )
                    }
                }
            }
        }
    }
}

private fun bubbleShapeForStyle(style: ChatBubbleStyle, isUser: Boolean): Shape {
    return when (style) {
        ChatBubbleStyle.TECH_CUT -> if (isUser) {
            CutCornerShape(topStart = 14.dp, topEnd = 2.dp, bottomStart = 14.dp, bottomEnd = 10.dp)
        } else {
            CutCornerShape(topStart = 2.dp, topEnd = 14.dp, bottomStart = 10.dp, bottomEnd = 14.dp)
        }
        ChatBubbleStyle.GLASS_PILL -> if (isUser) {
            RoundedCornerShape(topStart = 22.dp, topEnd = 8.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
        } else {
            RoundedCornerShape(topStart = 8.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
        }
        ChatBubbleStyle.MINIMAL_LINE -> RoundedCornerShape(10.dp)
        ChatBubbleStyle.ROYAL_FRAME -> if (isUser) {
            RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 12.dp)
        } else {
            RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 12.dp, bottomEnd = 16.dp)
        }
    }
}

@Composable
private fun ChatBubbleItem(
    message: ChatMessageEntity,
    theme: KhizrThemeSpec,
    isSpeaking: Boolean,
    isPreparingSpeech: Boolean,
    onSpeak: () -> Unit,
    onCopy: () -> Unit
) {
    val isUser = message.isUser
    val bubbleStyle = theme.bubbleStyle
    val bubbleShape = bubbleShapeForStyle(bubbleStyle, isUser)

    val decodedBitmap = remember(message.imagePath) {
        message.imagePath?.let { path ->
            val file = File(path)
            if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        }
    }

    val bubbleBrush = when (bubbleStyle) {
        ChatBubbleStyle.TECH_CUT -> if (isUser) {
            Brush.linearGradient(listOf(theme.primaryAccent.copy(alpha = 0.28f), theme.surfaceElevated.copy(alpha = 0.94f)))
        } else {
            Brush.linearGradient(listOf(theme.surfaceContainer.copy(alpha = 0.94f), theme.surfacePrimary.copy(alpha = 0.96f)))
        }
        ChatBubbleStyle.GLASS_PILL -> if (isUser) {
            Brush.linearGradient(listOf(theme.primaryAccent.copy(alpha = 0.30f), theme.secondaryAccent.copy(alpha = 0.14f)))
        } else {
            Brush.linearGradient(listOf(theme.surfaceElevated.copy(alpha = 0.72f), theme.surfaceContainer.copy(alpha = 0.62f)))
        }
        ChatBubbleStyle.MINIMAL_LINE -> if (isUser) {
            Brush.linearGradient(listOf(theme.primaryAccent.copy(alpha = 0.15f), theme.surfaceContainer.copy(alpha = 0.85f)))
        } else {
            Brush.linearGradient(listOf(theme.surfacePrimary.copy(alpha = 0.92f), theme.surfacePrimary.copy(alpha = 0.92f)))
        }
        ChatBubbleStyle.ROYAL_FRAME -> if (isUser) {
            Brush.linearGradient(listOf(theme.secondaryAccent.copy(alpha = 0.22f), theme.surfaceElevated.copy(alpha = 0.95f)))
        } else {
            Brush.linearGradient(listOf(theme.surfaceElevated.copy(alpha = 0.95f), theme.surfacePrimary.copy(alpha = 0.96f)))
        }
    }

    val borderColor = when (bubbleStyle) {
        ChatBubbleStyle.ROYAL_FRAME -> if (isUser) theme.secondaryAccent else theme.secondaryAccent.copy(alpha = 0.65f)
        ChatBubbleStyle.MINIMAL_LINE -> theme.borderSubtle.copy(alpha = 0.65f)
        ChatBubbleStyle.GLASS_PILL -> if (isUser) theme.borderBright.copy(alpha = 0.85f) else theme.borderSubtle.copy(alpha = 0.8f)
        ChatBubbleStyle.TECH_CUT -> if (isUser) theme.borderBright else theme.borderSubtle
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isUser) {
            Image(
                painter = painterResource(id = R.drawable.img_khizr_avatar),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .padding(top = 4.dp, end = 8.dp)
                    .size(30.dp)
                    .clip(if (bubbleStyle == ChatBubbleStyle.TECH_CUT) CutCornerShape(6.dp) else CircleShape)
                    .border(
                        1.dp,
                        if (bubbleStyle == ChatBubbleStyle.ROYAL_FRAME) theme.secondaryAccent else theme.borderSubtle,
                        if (bubbleStyle == ChatBubbleStyle.TECH_CUT) CutCornerShape(6.dp) else CircleShape
                    )
            )
        }

        val royalInnerStroke = bubbleStyle == ChatBubbleStyle.ROYAL_FRAME
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(bubbleShape)
                .background(bubbleBrush)
                .border(
                    width = if (royalInnerStroke) 1.5.dp else 1.dp,
                    color = borderColor,
                    shape = bubbleShape
                )
                .then(
                    if (royalInnerStroke) {
                        Modifier
                            .padding(3.dp)
                            .border(0.75.dp, theme.primaryAccent.copy(alpha = 0.35f), bubbleShape)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (bubbleStyle == ChatBubbleStyle.MINIMAL_LINE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .heightIn(min = 24.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (isUser) theme.primaryAccent else theme.secondaryAccent)
                    )
                    UrduAwareText(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = theme.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                UrduAwareText(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = theme.textPrimary
                )
            }

            if (decodedBitmap != null) {
                Image(
                    bitmap = decodedBitmap.asImageBitmap(),
                    contentDescription = "Generated or edited image",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 240.dp)
                        .clip(theme.tileShape)
                        .border(1.dp, theme.secondaryAccent.copy(alpha = 0.45f), theme.tileShape)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatClockTime(message.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.textSecondary
                )
                if (!isUser) {
                    Row {
                        IconButton(
                            onClick = onSpeak,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_speak_button_${message.id}")
                        ) {
                            if (isPreparingSpeech) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = theme.primaryAccent,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = stringResource(
                                        if (isSpeaking) R.string.chat_stop_reply_desc else R.string.chat_speak_reply_desc
                                    ),
                                    tint = theme.primaryAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_copy_button_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.chat_copy_reply_desc),
                                tint = theme.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingAssistantBubble(
    text: String,
    theme: KhizrThemeSpec
) {
    val shape = bubbleShapeForStyle(theme.bubbleStyle, isUser = false)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(shape)
                .background(theme.surfaceContainer.copy(alpha = 0.92f))
                .border(1.dp, theme.borderBright, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = theme.primaryAccent,
                    strokeWidth = 2.dp
                )
                Text(
                    text = "KHIZR • STREAMING",
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.primaryAccent
                )
            }
            if (text.isNotBlank()) {
                UrduAwareText(
                    text = "$text ▍",
                    style = MaterialTheme.typography.bodyLarge,
                    color = theme.textPrimary
                )
            } else {
                Text(
                    text = stringResource(R.string.voice_processing_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = theme.textMuted
                )
            }
        }
    }
}

private fun formatClockTime(timestamp: Long): String {
    return SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(timestamp))
}
