package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AssistantStatus
import com.example.model.KhizrDefaults
import com.example.model.LanguageMode
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrHorizontalWaveform
import com.example.ui.components.KhizrTopBar
import com.example.ui.components.KhizrVoiceCore
import com.example.ui.components.LanguageModeSelectorRow
import com.example.ui.components.StatusTelemetryPill
import com.example.ui.theme.AmberTelemetry
import com.example.ui.theme.BrightGold
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.IceCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TelemetrySlate

@Composable
fun VoiceDashboardScreen(
    uiState: KhizrUiState,
    onCentralMicClick: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onSelectLanguage: (LanguageMode) -> Unit,
    onQuickPromptClick: (String) -> Unit,
    onOpenChat: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onNewSession: () -> Unit,
    onSpeakText: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val scrollState = rememberScrollState()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(scrollState)
                .padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            KhizrTopBar(
                title = "Voice Assistant",
                subtitle = "${uiState.activeVoiceName} • ${uiState.preferences.responseStyle.displayName}",
                onBack = onBack,
                trailingContent = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = onOpenHistory,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(TacticalNavy.copy(alpha = 0.75f))
                                .border(1.dp, CyanBorderSubtle, RoundedCornerShape(14.dp))
                                .testTag("voice_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = stringResource(R.string.nav_history),
                                tint = BrightGold
                            )
                        }
                        IconButton(
                            onClick = onOpenVoiceSettings,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(TacticalNavy.copy(alpha = 0.75f))
                                .border(1.dp, CyanBorderSubtle, RoundedCornerShape(14.dp))
                                .testTag("voice_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.nav_settings),
                                tint = ElectricCyan
                            )
                        }
                        IconButton(
                            onClick = onNewSession,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(TacticalNavy.copy(alpha = 0.75f))
                                .border(1.dp, CyanBorderSubtle, RoundedCornerShape(14.dp))
                                .testTag("dashboard_new_session_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddComment,
                                contentDescription = stringResource(R.string.voice_new_session),
                                tint = ElectricCyan
                            )
                        }
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LanguageModeSelectorRow(
                        selectedMode = uiState.preferences.languageMode,
                        onSelectMode = onSelectLanguage,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    StatusTelemetryPill(status = uiState.status)
                }

                AnimatedVisibility(
                    visible = !uiState.hasMicPermission,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    KhizrGlassCard(
                        accentGold = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MicOff,
                                contentDescription = null,
                                tint = AmberTelemetry,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.mic_permission_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = FrostWhite
                                )
                                Text(
                                    text = stringResource(R.string.mic_permission_rationale),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TelemetrySlate
                                )
                            }
                            Button(
                                onClick = onRequestMicPermission,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = ObsidianVoid
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("grant_mic_permission_button")
                            ) {
                                Text("Allow", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                KhizrVoiceCore(
                    status = uiState.status,
                    rmsLevel = uiState.rmsLevel,
                    onMicClick = onCentralMicClick
                )

                Spacer(modifier = Modifier.height(8.dp))

                KhizrHorizontalWaveform(
                    active = uiState.isListening || uiState.isSpeaking,
                    rmsLevel = uiState.rmsLevel,
                    barHeight = 24.dp,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                val hintText = when (uiState.status) {
                    AssistantStatus.LISTENING -> uiState.recognitionStatusText.ifBlank {
                        stringResource(R.string.voice_tap_to_stop_listening)
                    }
                    AssistantStatus.THINKING -> when {
                        uiState.isTranscribing -> "Transcribing recorded speech…"
                        uiState.streamingReply.isNotBlank() -> "Streaming response from Gemini…"
                        else -> "Connecting to Gemini Neural Core…"
                    }
                    AssistantStatus.SPEAKING -> if (uiState.isPreparingSpeech) {
                        "Preparing ${uiState.activeVoiceName} voice…"
                    } else {
                        stringResource(R.string.voice_tap_to_stop_speaking)
                    }
                    AssistantStatus.STANDBY, AssistantStatus.ERROR ->
                        stringResource(R.string.voice_tap_to_speak)
                }

                Text(
                    text = hintText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (uiState.status == AssistantStatus.LISTENING &&
                        (uiState.partialTranscript.isNotBlank() || uiState.micSignalActive)
                    ) ElectricCyan else TelemetrySlate,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                Spacer(modifier = Modifier.height(14.dp))

                val latestReply = uiState.latestAssistantReply
                val activeTranscript = uiState.partialTranscript.ifBlank { uiState.lastUserUtterance }

                KhizrGlassCard(
                    highlighted = uiState.status == AssistantStatus.LISTENING ||
                        uiState.status == AssistantStatus.THINKING ||
                        uiState.status == AssistantStatus.SPEAKING,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_hud_output_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (activeTranscript.isNotBlank()) {
                            Text(
                                text = "YOU",
                                style = MaterialTheme.typography.labelSmall,
                                color = BrightGold
                            )
                            UrduAwareText(
                                text = activeTranscript,
                                style = MaterialTheme.typography.bodyMedium,
                                color = FrostWhite
                            )
                        }

                        if (latestReply.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "KHIZR",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = IceCyan
                                )
                                val isLatestSpeaking = uiState.isSpeaking && uiState.speakingText == latestReply
                                val isLatestPreparing = uiState.isPreparingSpeech && uiState.speakingText == latestReply
                                IconButton(
                                    onClick = {
                                        if (isLatestSpeaking || isLatestPreparing) onStopSpeaking()
                                        else onSpeakText(latestReply)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("dashboard_speak_toggle_button")
                                ) {
                                    if (isLatestPreparing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = ElectricCyan,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isLatestSpeaking) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                            contentDescription = stringResource(
                                                if (isLatestSpeaking) R.string.chat_stop_reply_desc
                                                else R.string.chat_speak_reply_desc
                                            ),
                                            tint = ElectricCyan
                                        )
                                    }
                                }
                            }
                            UrduAwareText(
                                text = latestReply,
                                style = MaterialTheme.typography.bodyLarge,
                                color = FrostWhite,
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else if (activeTranscript.isBlank()) {
                            Text(
                                text = stringResource(R.string.chat_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = IceCyan
                            )
                            Text(
                                text = stringResource(R.string.chat_empty_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TelemetrySlate
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(
                                onClick = onOpenChat,
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("open_chat_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Chat,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.voice_open_chat),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = IceCyan
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "QUICK COMMANDS",
                        style = MaterialTheme.typography.labelSmall,
                        color = TelemetrySlate
                    )
                    Text(
                        text = uiState.activeVoiceName,
                        style = MaterialTheme.typography.labelSmall,
                        color = BrightGold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KhizrDefaults.quickPrompts.forEachIndexed { index, suggestion ->
                        Column(
                            modifier = Modifier
                                .widthIn(min = 148.dp, max = 210.dp)
                                .heightIn(min = 60.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(TacticalNavy.copy(alpha = 0.78f))
                                .border(1.dp, CyanBorderSubtle, RoundedCornerShape(14.dp))
                                .clickable(enabled = !uiState.isGenerating) {
                                    onQuickPromptClick(suggestion.prompt)
                                }
                                .testTag("quick_prompt_$index")
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = suggestion.tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                            UrduAwareText(
                                text = suggestion.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = FrostWhite,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UrduAwareText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val hasUrduScript = text.any { ch -> ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' }
    val direction = if (hasUrduScript) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            modifier = if (hasUrduScript) modifier.fillMaxWidth() else modifier
        )
    }
}
