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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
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
import androidx.compose.material.icons.rounded.VolumeUp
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
import com.example.ui.theme.ArcBlue
import com.example.ui.theme.BrightGold
import com.example.ui.theme.BrushedSilver
import com.example.ui.theme.CyanBorderBright
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.GlassNavy
import com.example.ui.theme.GoldBorderBright
import com.example.ui.theme.IceCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.SilverChrome
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TelemetrySlate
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
    onConfirmAutomationStep: (Boolean) -> Unit = {},
    onDismissActionClarification: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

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
            containerColor = DeepNavy,
            titleContentColor = SilverChrome,
            textContentColor = BrushedSilver,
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
                        border = BorderStroke(1.dp, CyanBorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("picker_pick_photo_button")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = ElectricCyan)
                        Spacer(Modifier.width(8.dp))
                        Text("Pick Photo (Vision / Edit)", color = IceCyan)
                    }
                    OutlinedButton(
                        onClick = {
                            videoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        border = BorderStroke(1.dp, BrightGold.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("picker_pick_video_button")
                    ) {
                        Icon(Icons.Rounded.MovieCreation, contentDescription = null, tint = BrightGold)
                        Spacer(Modifier.width(8.dp))
                        Text("Upload Video (Analyze • max 18 MB)", color = BrightGold)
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
                        border = BorderStroke(1.dp, PulseEmerald.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("picker_pick_document_button")
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = PulseEmerald)
                        Spacer(Modifier.width(8.dp))
                        Text("Upload Document (PDF / TXT / CSV)", color = PulseEmerald)
                    }
                    if (uiState.selectedSourceBitmap != null) {
                        Image(
                            bitmap = uiState.selectedSourceBitmap.asImageBitmap(),
                            contentDescription = "Selected photo preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .clip(RoundedCornerShape(12.dp))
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
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = CyanBorderSubtle,
                            focusedTextColor = FrostWhite,
                            unfocusedTextColor = FrostWhite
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
                            colors = ButtonDefaults.buttonColors(containerColor = BrightGold, contentColor = ObsidianVoid),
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
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid)
                ) {
                    Text(if (uiState.selectedSourceBitmap != null) "Edit & Send" else "Generate Image")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMediaSheet = false }) {
                    Text(stringResource(R.string.action_cancel), color = BrushedSilver)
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
            // Header matching Reference Image 1 AI Chat Panel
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
                            .clip(RoundedCornerShape(14.dp))
                            .background(TacticalNavy.copy(alpha = 0.78f))
                            .border(1.dp, CyanBorderSubtle, RoundedCornerShape(14.dp))
                            .testTag("chat_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back_desc),
                            tint = SilverChrome
                        )
                    }

                    Image(
                        painter = painterResource(id = R.drawable.img_khizr_avatar),
                        contentDescription = stringResource(R.string.brand_title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, GoldBorderBright, CircleShape)
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.chat_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = SilverChrome,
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
                                    .background(PulseEmerald)
                            )
                            Text(
                                text = "Online • ${uiState.preferences.responseStyle.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PulseEmerald,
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
                            .background(TacticalNavy.copy(alpha = 0.78f))
                            .border(1.dp, CyanBorderSubtle, CircleShape)
                            .testTag("chat_voice_mode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Open Voice Assistant",
                            tint = ElectricCyan
                        )
                    }

                    IconButton(
                        onClick = onNewSession,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(TacticalNavy.copy(alpha = 0.78f))
                            .border(1.dp, CyanBorderSubtle, CircleShape)
                            .testTag("chat_new_session_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddComment,
                            contentDescription = stringResource(R.string.voice_new_session),
                            tint = BrightGold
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
                    color = DeepNavy.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, GoldBorderBright),
                    shape = RoundedCornerShape(14.dp),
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
                                color = BrightGold
                            )
                            IconButton(
                                onClick = onDismissSharedText,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss shared text", tint = BrushedSilver)
                            }
                        }
                        Text(
                            text = sharedText,
                            style = MaterialTheme.typography.bodySmall,
                            color = FrostWhite,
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
                                label = { Text("Summarize", color = IceCyan) },
                                border = BorderStroke(1.dp, CyanBorderSubtle),
                                colors = AssistChipDefaults.assistChipColors(containerColor = TacticalNavy)
                            )
                            AssistChip(
                                onClick = { onRunSharedTextAction("Translate and explain this shared text in natural Urdu script (اردو):") },
                                label = { Text("Urdu", color = IceCyan) },
                                border = BorderStroke(1.dp, CyanBorderSubtle),
                                colors = AssistChipDefaults.assistChipColors(containerColor = TacticalNavy)
                            )
                            AssistChip(
                                onClick = { onRunSharedTextAction("Translate and explain this shared text in clear English:") },
                                label = { Text("English", color = IceCyan) },
                                border = BorderStroke(1.dp, CyanBorderSubtle),
                                colors = AssistChipDefaults.assistChipColors(containerColor = TacticalNavy)
                            )
                            AssistChip(
                                onClick = onSaveSharedTextAsNote,
                                leadingIcon = { Icon(Icons.Rounded.EditNote, contentDescription = null, tint = BrightGold, modifier = Modifier.size(16.dp)) },
                                label = { Text("Save Note", color = BrightGold) },
                                border = BorderStroke(1.dp, GoldBorderBright.copy(alpha = 0.6f)),
                                colors = AssistChipDefaults.assistChipColors(containerColor = TacticalNavy)
                            )
                            AssistChip(
                                onClick = { onSpeakMessage(sharedText) },
                                leadingIcon = { Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = PulseEmerald, modifier = Modifier.size(16.dp)) },
                                label = { Text("Speak", color = PulseEmerald) },
                                border = BorderStroke(1.dp, PulseEmerald.copy(alpha = 0.5f)),
                                colors = AssistChipDefaults.assistChipColors(containerColor = TacticalNavy)
                            )
                        }
                    }
                }
            }

            if (uiState.imageState is KhizrImageState.Loading) {
                Surface(
                    color = DeepNavy.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, GoldBorderBright),
                    shape = RoundedCornerShape(12.dp),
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
                            color = BrightGold,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Synthesizing image with Gemini Nano Banana 2.1 (30–60s)…",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrightGold
                        )
                    }
                }
            } else if (uiState.imageState is KhizrImageState.Error) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = uiState.imageState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = FrostWhite,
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
                                    .border(1.5.dp, GoldBorderBright, CircleShape)
                            )
                            Text(
                                text = stringResource(R.string.chat_empty_title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = SilverChrome
                            )
                            Text(
                                text = stringResource(R.string.chat_empty_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TelemetrySlate
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            KhizrDefaults.quickPrompts.take(3).forEachIndexed { idx, prompt ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = DeepNavy.copy(alpha = 0.85f),
                                    border = BorderStroke(1.dp, CyanBorderSubtle),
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
                                            color = FrostWhite,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = prompt.tag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BrightGold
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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(items = uiState.messages, key = { it.id }) { message ->
                        val isThisSpeaking = uiState.isSpeaking && uiState.speakingText == message.content
                        val isThisPreparing = uiState.isPreparingSpeech && uiState.speakingText == message.content
                        ChatBubbleItem(
                            message = message,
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
                            StreamingAssistantBubble(text = uiState.streamingReply)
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
                    color = PulseEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, PulseEmerald.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = liveText,
                        style = MaterialTheme.typography.bodySmall,
                        color = PulseEmerald,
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
                        onDismissClarification = onDismissActionClarification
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
                            border = BorderStroke(1.dp, BrightGold.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("disambiguate_${candidate.packageName}")
                        ) {
                            Text(
                                text = candidate.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = BrightGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            uiState.pendingAttachment?.let { attachment ->
                Surface(
                    color = DeepNavy.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, CyanBorderBright),
                    shape = RoundedCornerShape(14.dp),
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
                                        .border(1.dp, GoldBorderBright, RoundedCornerShape(8.dp))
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
                                            .border(1.dp, GoldBorderBright, RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(BrightGold.copy(alpha = 0.16f))
                                            .border(1.dp, GoldBorderBright, RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.MovieCreation, contentDescription = null, tint = BrightGold)
                                    }
                                }
                            }
                            is KhizrPendingAttachment.Document -> {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(PulseEmerald.copy(alpha = 0.16f))
                                        .border(1.dp, PulseEmerald.copy(alpha = 0.6f), RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (attachment.isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = PulseEmerald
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
                                color = IceCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.labelSmall,
                                color = BrushedSilver,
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
                                Text("Analyze", color = ElectricCyan)
                            }
                        }
                        TextButton(onClick = onClearAttachment) {
                            Text("Clear", color = BrightGold)
                        }
                    }
                }
            }

            // Bottom Composer Dock matching Reference Image 1 AI Chat
            Surface(
                color = DeepNavy.copy(alpha = 0.95f),
                border = BorderStroke(1.dp, CyanBorderSubtle),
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
                            .background(TacticalNavy)
                            .border(1.dp, CyanBorderSubtle, CircleShape)
                            .testTag("chat_attach_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AttachFile,
                            contentDescription = stringResource(R.string.chat_attach_desc),
                            tint = BrushedSilver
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
                                color = TelemetrySlate
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = FrostWhite),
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
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = CyanBorderSubtle,
                            focusedContainerColor = ObsidianVoid.copy(alpha = 0.72f),
                            unfocusedContainerColor = ObsidianVoid.copy(alpha = 0.56f),
                            cursorColor = ElectricCyan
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
                                if (uiState.isListening) PulseEmerald.copy(alpha = 0.25f)
                                else PulseEmerald.copy(alpha = 0.14f)
                            )
                            .border(1.dp, PulseEmerald.copy(alpha = 0.65f), CircleShape)
                            .testTag("chat_mic_button")
                    ) {
                        Icon(
                            imageVector = if (uiState.isListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                            contentDescription = stringResource(R.string.chat_mic_desc),
                            tint = PulseEmerald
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
                            .background(if (canSend) ArcBlue else TacticalNavy.copy(alpha = 0.5f))
                            .testTag("chat_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.chat_send_desc),
                            tint = if (canSend) FrostWhite else TelemetrySlate
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleItem(
    message: ChatMessageEntity,
    isSpeaking: Boolean,
    isPreparingSpeech: Boolean,
    onSpeak: () -> Unit,
    onCopy: () -> Unit
) {
    val isUser = message.isUser
    val bubbleShape = if (isUser) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 6.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else {
        RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    }

    val decodedBitmap = remember(message.imagePath) {
        message.imagePath?.let { path ->
            val file = File(path)
            if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        }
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
                    .clip(CircleShape)
                    .border(1.dp, CyanBorderSubtle, CircleShape)
            )
        }

        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(bubbleShape)
                .background(
                    if (isUser) {
                        Brush.linearGradient(
                            colors = listOf(ArcBlue.copy(alpha = 0.72f), GlassNavy.copy(alpha = 0.94f))
                        )
                    } else {
                        Brush.linearGradient(
                            colors = listOf(TacticalNavy.copy(alpha = 0.92f), DeepNavy.copy(alpha = 0.96f))
                        )
                    }
                )
                .border(
                    width = 1.dp,
                    color = if (isUser) CyanBorderBright else CyanBorderSubtle,
                    shape = bubbleShape
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            UrduAwareText(
                text = message.content,
                style = MaterialTheme.typography.bodyLarge,
                color = FrostWhite
            )

            if (decodedBitmap != null) {
                Image(
                    bitmap = decodedBitmap.asImageBitmap(),
                    contentDescription = "Generated or edited image",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 240.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, GoldBorderBright.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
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
                    color = BrushedSilver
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
                                    color = ElectricCyan,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                    contentDescription = stringResource(
                                        if (isSpeaking) R.string.chat_stop_reply_desc else R.string.chat_speak_reply_desc
                                    ),
                                    tint = ElectricCyan,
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
                                tint = BrushedSilver,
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
private fun StreamingAssistantBubble(text: String) {
    val shape = RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(shape)
                .background(TacticalNavy.copy(alpha = 0.90f))
                .border(1.dp, CyanBorderBright, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = ElectricCyan,
                    strokeWidth = 2.dp
                )
                Text(
                    text = "KHIZR • STREAMING",
                    style = MaterialTheme.typography.labelSmall,
                    color = IceCyan
                )
            }
            if (text.isNotBlank()) {
                UrduAwareText(
                    text = "$text ▍",
                    style = MaterialTheme.typography.bodyLarge,
                    color = FrostWhite
                )
            } else {
                Text(
                    text = stringResource(R.string.voice_processing_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TelemetrySlate
                )
            }
        }
    }
}

private fun formatClockTime(timestamp: Long): String {
    return SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(timestamp))
}
