package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.model.KhizrDefaults
import com.example.model.LanguageMode
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.LanguageModeSelectorRow
import com.example.ui.components.StatusTelemetryPill
import com.example.ui.theme.ArcBlue
import com.example.ui.theme.CyanBorderBright
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.GlassNavy
import com.example.ui.theme.IceCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TelemetrySlate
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
    onBackToVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackToVoice)

    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copiedToast = stringResource(R.string.chat_copied_toast)

    // Smoothly animate scroll when new messages arrive; snap smoothly during rapid token streaming
    val itemCount = uiState.messages.size + if (uiState.isGenerating) 1 else 0
    LaunchedEffect(itemCount) {
        if (itemCount > 0) {
            listState.animateScrollToItem(itemCount - 1)
        }
    }
    LaunchedEffect(uiState.streamingReply.length) {
        if (uiState.isGenerating && uiState.streamingReply.isNotEmpty() && itemCount > 0) {
            listState.scrollToItem(itemCount - 1)
        }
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
            // Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.chat_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = IceCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Gemini 3.8 Flash • Multilingual",
                            style = MaterialTheme.typography.labelSmall,
                            color = TelemetrySlate,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusTelemetryPill(status = uiState.status)
                        IconButton(
                            onClick = onNewSession,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(TacticalNavy.copy(alpha = 0.78f))
                                .border(1.dp, CyanBorderSubtle, RoundedCornerShape(14.dp))
                                .testTag("chat_new_session_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddComment,
                                contentDescription = stringResource(R.string.voice_new_session),
                                tint = ElectricCyan
                            )
                        }
                    }
                }

                LanguageModeSelectorRow(
                    selectedMode = uiState.preferences.languageMode,
                    onSelectMode = onSelectLanguage
                )
            }

            // Messages Stream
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
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(ElectricCyan.copy(alpha = 0.14f))
                                    .border(1.5.dp, ElectricCyan, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = IceCyan,
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            Text(
                                text = stringResource(R.string.chat_empty_title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = IceCyan
                            )
                            Text(
                                text = stringResource(R.string.chat_empty_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TelemetrySlate
                            )

                            Spacer(modifier = Modifier.height(4.dp))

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
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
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
                                            color = ElectricCyan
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
                    items(
                        items = uiState.messages,
                        key = { it.id }
                    ) { message ->
                        val isThisMessageSpeaking = uiState.isSpeaking && uiState.speakingText == message.content
                        val isThisMessagePreparing = uiState.isPreparingSpeech && uiState.speakingText == message.content
                        ChatBubbleItem(
                            message = message,
                            isSpeaking = isThisMessageSpeaking,
                            isPreparingSpeech = isThisMessagePreparing,
                            onSpeak = {
                                if (isThisMessageSpeaking || isThisMessagePreparing) {
                                    onStopSpeaking()
                                } else {
                                    onSpeakMessage(message.content)
                                }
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

            // Live Voice Capture Strip (when mic or transcription is active on chat screen)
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

            // Bottom Composer Bar
            Surface(
                color = DeepNavy.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, CyanBorderSubtle),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onMicClick,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (uiState.isListening) PulseEmerald.copy(alpha = 0.22f)
                                else TacticalNavy
                            )
                            .border(
                                1.dp,
                                if (uiState.isListening) PulseEmerald else CyanBorderSubtle,
                                CircleShape
                            )
                            .testTag("chat_mic_button")
                    ) {
                        Icon(
                            imageVector = if (uiState.isListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                            contentDescription = stringResource(R.string.chat_mic_desc),
                            tint = if (uiState.isListening) PulseEmerald else ElectricCyan
                        )
                    }

                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.chat_input_placeholder),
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
                                if (draft.isNotBlank() && !uiState.isGenerating) {
                                    val toSend = draft
                                    draft = ""
                                    onSendMessage(toSend)
                                }
                            }
                        ),
                        shape = RoundedCornerShape(16.dp),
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

                    val canSend = draft.isNotBlank() && !uiState.isGenerating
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
                            .background(
                                if (canSend) ElectricCyan else TacticalNavy.copy(alpha = 0.5f)
                            )
                            .testTag("chat_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.chat_send_desc),
                            tint = if (canSend) ObsidianVoid else TelemetrySlate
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

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .clip(bubbleShape)
                .background(
                    if (isUser) {
                        Brush.linearGradient(
                            colors = listOf(
                                ArcBlue.copy(alpha = 0.34f),
                                GlassNavy.copy(alpha = 0.92f)
                            )
                        )
                    } else {
                        Brush.linearGradient(
                            colors = listOf(
                                TacticalNavy.copy(alpha = 0.90f),
                                DeepNavy.copy(alpha = 0.95f)
                            )
                        )
                    }
                )
                .border(
                    width = 1.dp,
                    color = if (isUser) CyanBorderBright else CyanBorderSubtle,
                    shape = bubbleShape
                )
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isUser) "YOU" else "KHIZR",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUser) IceCyan else ElectricCyan
                )
                Text(
                    text = formatClockTime(message.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = TelemetrySlate
                )
            }

            UrduAwareText(
                text = message.content,
                style = MaterialTheme.typography.bodyLarge,
                color = FrostWhite
            )

            if (!isUser) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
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
                            tint = TelemetrySlate,
                            modifier = Modifier.size(18.dp)
                        )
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
                .widthIn(max = 340.dp)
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
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
}
