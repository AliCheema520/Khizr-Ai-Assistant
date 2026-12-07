package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiToolId
import com.example.model.KhizrDestination
import com.example.model.LanguageMode
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrHorizontalWaveform
import com.example.ui.components.KhizrVoiceCore
import com.example.ui.components.LanguageModeSelectorRow
import com.example.ui.components.StatusTelemetryPill
import com.example.ui.theme.ArcBlue
import com.example.ui.theme.BrightGold
import com.example.ui.theme.BrushedSilver
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.GoldBorderBright
import com.example.ui.theme.GoldBorderSubtle
import com.example.ui.theme.MetallicGold
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.SilverChrome
import com.example.ui.theme.SolarOrange
import com.example.ui.theme.TacticalNavy

@Composable
fun DashboardScreen(
    uiState: KhizrUiState,
    onOpenDrawer: () -> Unit,
    onOpenNotificationsOrIntegrations: () -> Unit,
    onCentralMicClick: () -> Unit,
    onHeyKhizrClick: () -> Unit,
    onSelectLanguage: (LanguageMode) -> Unit,
    onNavigate: (KhizrDestination) -> Unit,
    onOpenQuickTool: (AiToolId) -> Unit,
    onSelectDisambiguationApp: (com.example.smart.InstalledAppInfo) -> Unit = {},
    onStopAutomation: () -> Unit = {},
    onConfirmAutomationStep: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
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
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar with Menu, Centered Crowned K Brand, and Alerts/Status icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(TacticalNavy.copy(alpha = 0.72f))
                        .border(1.dp, CyanBorderSubtle, CircleShape)
                        .testTag("dashboard_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = stringResource(R.string.nav_menu_desc),
                        tint = SilverChrome
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_launcher_emblem),
                        contentDescription = stringResource(R.string.brand_title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, GoldBorderBright, CircleShape)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.brand_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = SilverChrome
                    )
                    Text(
                        text = stringResource(R.string.brand_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MetallicGold
                    )
                }

                IconButton(
                    onClick = onOpenNotificationsOrIntegrations,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(TacticalNavy.copy(alpha = 0.72f))
                        .border(1.dp, GoldBorderSubtle, CircleShape)
                        .testTag("dashboard_alerts_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Notifications,
                        contentDescription = stringResource(R.string.nav_alerts_desc),
                        tint = BrightGold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Dual Gold/Cyan Glowing Core
            KhizrVoiceCore(
                status = uiState.status,
                rmsLevel = uiState.rmsLevel,
                onMicClick = onCentralMicClick,
                minSize = 196.dp,
                maxSize = 236.dp,
                buttonSize = 84.dp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Hello ${uiState.preferences.userName}!",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = FrostWhite,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "How can I help you today?",
                style = MaterialTheme.typography.bodyMedium,
                color = BrushedSilver,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusTelemetryPill(status = uiState.status)
                if (uiState.isWakeServiceRunning) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PulseEmerald.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, PulseEmerald.copy(alpha = 0.55f)),
                        modifier = Modifier.clickable { onNavigate(KhizrDestination.WAKE_WORD) }
                    ) {
                        Text(
                            text = "HEY KHIZR ON",
                            style = MaterialTheme.typography.labelSmall,
                            color = PulseEmerald,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LanguageModeSelectorRow(
                selectedMode = uiState.preferences.languageMode,
                onSelectMode = onSelectLanguage
            )

            val showLiveCard = uiState.isListening ||
                uiState.isTranscribing ||
                uiState.isGenerating ||
                uiState.isPreparingSpeech ||
                uiState.isSpeaking ||
                uiState.streamingReply.isNotBlank() ||
                uiState.latestAssistantReply.isNotBlank() ||
                uiState.pendingAppDisambiguation.isNotEmpty()

            if (showLiveCard) {
                Spacer(modifier = Modifier.height(12.dp))
                DashboardLiveStatusCard(
                    uiState = uiState,
                    onStopOrCancel = onCentralMicClick,
                    onOpenChat = { onNavigate(KhizrDestination.AI_CHAT) },
                    onSelectDisambiguationApp = onSelectDisambiguationApp
                )
            }

            if (uiState.automationState.isRunning || uiState.automationState.pendingConfirmationStep != null) {
                Spacer(modifier = Modifier.height(12.dp))
                AutomationLiveBannerCard(
                    uiState = uiState,
                    onStopAutomation = onStopAutomation,
                    onConfirmStep = onConfirmAutomationStep
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 4 Primary Hub Tiles: Chat, Voice, Tools, Explore
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryHubTile(
                    title = "Chat",
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    accentColor = ElectricCyan,
                    onClick = { onNavigate(KhizrDestination.AI_CHAT) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_tile_chat")
                )
                PrimaryHubTile(
                    title = "Voice",
                    icon = Icons.Rounded.Mic,
                    accentColor = SolarOrange,
                    onClick = { onNavigate(KhizrDestination.VOICE_ASSISTANT) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_tile_voice")
                )
                PrimaryHubTile(
                    title = "Tools",
                    icon = Icons.Rounded.GridView,
                    accentColor = MetallicGold,
                    onClick = { onNavigate(KhizrDestination.AI_TOOLS) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_tile_tools")
                )
                PrimaryHubTile(
                    title = "Explore",
                    icon = Icons.Rounded.Explore,
                    accentColor = BrightGold,
                    onClick = { onNavigate(KhizrDestination.SMART_FEATURES) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_tile_explore")
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Quick Actions Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quick Actions",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = FrostWhite
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onNavigate(KhizrDestination.AI_TOOLS) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("dashboard_view_all_tools"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "View All",
                        style = MaterialTheme.typography.labelMedium,
                        color = BrushedSilver
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = BrushedSilver,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionTile(
                    title = "AI Video",
                    icon = Icons.Rounded.MovieCreation,
                    accent = SolarOrange,
                    live = false,
                    onClick = { onOpenQuickTool(AiToolId.AI_VIDEO_GEN) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_action_ai_video")
                )
                QuickActionTile(
                    title = "AI Image",
                    icon = Icons.Rounded.Image,
                    accent = PulseEmerald,
                    live = true,
                    onClick = { onOpenQuickTool(AiToolId.AI_IMAGE_GEN) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_action_ai_image")
                )
                QuickActionTile(
                    title = "AI Voice",
                    icon = Icons.Rounded.GraphicEq,
                    accent = ElectricCyan,
                    live = true,
                    onClick = { onOpenQuickTool(AiToolId.VOICE_GEN) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_action_ai_voice")
                )
                QuickActionTile(
                    title = "Edit Video",
                    icon = Icons.Rounded.VideoCall,
                    accent = ArcBlue,
                    live = false,
                    onClick = { onOpenQuickTool(AiToolId.VIDEO_EDITING) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_action_edit_video")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Hey KHIZR Activation Bar
            KhizrGlassCard(
                highlighted = true,
                accentGold = true,
                cornerRadius = 22.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onHeyKhizrClick)
                    .testTag("dashboard_hey_khizr_bar")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    SolarOrange.copy(alpha = 0.22f),
                                    DeepNavy.copy(alpha = 0.88f),
                                    ElectricCyan.copy(alpha = 0.16f)
                                )
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = BrightGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (uiState.isWakeServiceRunning) {
                                "Hey KHIZR… (Active — Tap to Speak)"
                            } else {
                                "Hey KHIZR…"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = SilverChrome
                        )
                    }

                    KhizrHorizontalWaveform(
                        active = uiState.isListening || uiState.isSpeaking || uiState.isWakeServiceRunning,
                        rmsLevel = uiState.rmsLevel,
                        barHeight = 22.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PrimaryHubTile(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    KhizrGlassCard(
        cornerRadius = 16.dp,
        modifier = modifier
            .height(78.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accentColor,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = SilverChrome,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    icon: ImageVector,
    accent: Color,
    live: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    KhizrGlassCard(
        cornerRadius = 16.dp,
        modifier = modifier
            .height(82.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = if (live) SilverChrome else BrushedSilver,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun DashboardLiveStatusCard(
    uiState: KhizrUiState,
    onStopOrCancel: () -> Unit,
    onOpenChat: () -> Unit,
    onSelectDisambiguationApp: (com.example.smart.InstalledAppInfo) -> Unit
) {
    val activeText = when {
        uiState.streamingReply.isNotBlank() -> "${uiState.streamingReply} ▍"
        uiState.latestAssistantReply.isNotBlank() && !uiState.isListening && !uiState.isTranscribing ->
            uiState.latestAssistantReply
        uiState.partialTranscript.isNotBlank() -> uiState.partialTranscript
        else -> ""
    }
    val statusHeadline = when {
        uiState.isTranscribing -> "Transcribing recorded speech…"
        uiState.isListening -> uiState.recognitionStatusText.ifBlank { "Listening… Speak clearly" }
        uiState.isGenerating && uiState.streamingReply.isNotBlank() -> "KHIZR • Streaming response"
        uiState.isGenerating -> "Connecting to Gemini Neural Core…"
        uiState.isPreparingSpeech -> "Preparing ${uiState.activeVoiceName} voice…"
        uiState.isSpeaking -> "Speaking via ${uiState.activeVoiceName}"
        else -> "Latest KHIZR response"
    }
    val showSpinner = uiState.isTranscribing || (uiState.isGenerating && uiState.streamingReply.isBlank()) || uiState.isPreparingSpeech
    val canStop = uiState.isListening || uiState.isTranscribing || uiState.isGenerating || uiState.isPreparingSpeech || uiState.isSpeaking

    KhizrGlassCard(
        highlighted = uiState.isGenerating || uiState.isListening || uiState.isSpeaking || uiState.isPreparingSpeech,
        cornerRadius = 18.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_live_response_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showSpinner) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = ElectricCyan,
                            strokeWidth = 2.dp
                        )
                    }
                    Text(
                        text = statusHeadline,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (uiState.isListening) PulseEmerald else ElectricCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canStop) {
                        IconButton(
                            onClick = onStopOrCancel,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("dashboard_live_stop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_cancel),
                                tint = BrightGold,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    TextButton(onClick = onOpenChat) {
                        Text(
                            text = "Open Chat",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan
                        )
                    }
                }
            }

            if (activeText.isNotBlank()) {
                UrduAwareText(
                    text = activeText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = FrostWhite,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (uiState.pendingAppDisambiguation.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.pendingAppDisambiguation.take(3).forEach { candidate ->
                        OutlinedButton(
                            onClick = { onSelectDisambiguationApp(candidate) },
                            border = BorderStroke(1.dp, BrightGold.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag("dashboard_disambiguate_${candidate.packageName}")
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
        }
    }
}
