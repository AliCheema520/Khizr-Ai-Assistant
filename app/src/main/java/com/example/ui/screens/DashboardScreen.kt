package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WorkspacePremium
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
import com.example.smart.InstalledAppInfo
import com.example.smart.ResolvedContact
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrHorizontalWaveform
import com.example.ui.components.KhizrVoiceCore
import com.example.ui.components.LanguageModeSelectorRow
import com.example.ui.components.PendingContactDisambiguationCard
import com.example.ui.components.ScreenSharingHudBanner
import com.example.ui.components.StatusTelemetryPill
import com.example.ui.components.TaskManagerSection
import com.example.ui.theme.DashboardLayoutMode
import com.example.ui.theme.KhizrThemeSpec
import com.example.ui.theme.LocalKhizrTheme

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
    onSelectDisambiguationApp: (InstalledAppInfo) -> Unit = {},
    onStopAutomation: () -> Unit = {},
    onPauseAutomation: () -> Unit = {},
    onResumeAutomation: () -> Unit = {},
    onConfirmAutomationStep: (Boolean) -> Unit = {},
    onSelectContactDisambiguation: (ResolvedContact) -> Unit = {},
    onDismissContactDisambiguation: () -> Unit = {},
    onRequestScreenUnderstanding: () -> Unit = {},
    onStopScreenSharing: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val theme = LocalKhizrTheme.current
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
            DashboardTopBar(
                theme = theme,
                onOpenDrawer = onOpenDrawer,
                onOpenThemes = { onNavigate(KhizrDestination.THEME_CUSTOMIZER) },
                onOpenNotificationsOrIntegrations = onOpenNotificationsOrIntegrations
            )

            Spacer(modifier = Modifier.height(theme.sectionGap * 0.65f))

            DashboardHeroSection(
                uiState = uiState,
                theme = theme,
                onCentralMicClick = onCentralMicClick,
                onNavigate = onNavigate
            )

            Spacer(modifier = Modifier.height(theme.sectionGap * 0.8f))

            LanguageModeSelectorRow(
                selectedMode = uiState.preferences.languageMode,
                onSelectMode = onSelectLanguage
            )

            if (uiState.screenCaptureState.isSessionActive || uiState.screenCaptureState.isCapturingFrame) {
                Spacer(modifier = Modifier.height(theme.sectionGap))
                ScreenSharingHudBanner(
                    screenState = uiState.screenCaptureState,
                    onAnalyzeNow = onRequestScreenUnderstanding,
                    onStopSharing = onStopScreenSharing
                )
            }

            uiState.pendingContactDisambiguation?.let { pendingContact ->
                Spacer(modifier = Modifier.height(theme.sectionGap))
                PendingContactDisambiguationCard(
                    pending = pendingContact,
                    onSelect = onSelectContactDisambiguation,
                    onDismiss = onDismissContactDisambiguation
                )
            }

            val showLiveCard = uiState.isListening ||
                uiState.isTranscribing ||
                uiState.isGenerating ||
                uiState.isPreparingSpeech ||
                uiState.isSpeaking ||
                uiState.streamingReply.isNotBlank() ||
                uiState.latestAssistantReply.isNotBlank() ||
                uiState.pendingAppDisambiguation.isNotEmpty()

            if (showLiveCard) {
                Spacer(modifier = Modifier.height(theme.sectionGap))
                DashboardLiveStatusCard(
                    uiState = uiState,
                    theme = theme,
                    onStopOrCancel = onCentralMicClick,
                    onOpenChat = { onNavigate(KhizrDestination.AI_CHAT) },
                    onSelectDisambiguationApp = onSelectDisambiguationApp
                )
            }

            if (uiState.automationState.isRunning || uiState.automationState.pendingConfirmationStep != null) {
                Spacer(modifier = Modifier.height(theme.sectionGap))
                AutomationLiveBannerCard(
                    uiState = uiState,
                    onStopAutomation = onStopAutomation,
                    onConfirmStep = onConfirmAutomationStep,
                    onPauseAutomation = onPauseAutomation,
                    onResumeAutomation = onResumeAutomation
                )
            } else if (uiState.taskHistory.isNotEmpty()) {
                Spacer(modifier = Modifier.height(theme.sectionGap))
                TaskManagerSection(
                    automationState = uiState.automationState,
                    taskHistory = uiState.taskHistory,
                    onStopTask = onStopAutomation,
                    onConfirmStep = onConfirmAutomationStep,
                    onPauseTask = onPauseAutomation,
                    onResumeTask = onResumeAutomation
                )
            }

            Spacer(modifier = Modifier.height(theme.sectionGap))

            DashboardPrimaryHubSection(
                theme = theme,
                onNavigate = onNavigate
            )

            Spacer(modifier = Modifier.height(theme.sectionGap * 1.1f))

            DashboardQuickActionsSection(
                theme = theme,
                uiState = uiState,
                onNavigate = onNavigate,
                onOpenQuickTool = onOpenQuickTool,
                onRequestScreenUnderstanding = onRequestScreenUnderstanding
            )

            Spacer(modifier = Modifier.height(theme.sectionGap))

            HeyKhizrDock(
                uiState = uiState,
                theme = theme,
                onClick = onHeyKhizrClick
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DashboardTopBar(
    theme: KhizrThemeSpec,
    onOpenDrawer: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenNotificationsOrIntegrations: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onOpenDrawer,
            modifier = Modifier
                .size(48.dp)
                .clip(theme.tileShape)
                .background(theme.surfaceContainer.copy(alpha = 0.85f))
                .border(1.dp, theme.borderSubtle, theme.tileShape)
                .testTag("dashboard_menu_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Menu,
                contentDescription = stringResource(R.string.nav_menu_desc),
                tint = theme.textPrimary
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(id = R.drawable.img_launcher_emblem),
                contentDescription = stringResource(R.string.brand_title),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(if (theme.layoutMode == DashboardLayoutMode.MINIMAL_ZEN) 34.dp else 42.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, theme.borderBright, CircleShape)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.brand_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary
            )
            Text(
                text = "${theme.displayName.uppercase()} • AI",
                style = MaterialTheme.typography.labelSmall,
                color = theme.secondaryAccent
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(
                onClick = onOpenThemes,
                modifier = Modifier
                    .size(48.dp)
                    .clip(theme.tileShape)
                    .background(theme.surfaceContainer.copy(alpha = 0.85f))
                    .border(1.dp, theme.primaryAccent.copy(alpha = 0.55f), theme.tileShape)
                    .testTag("dashboard_themes_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = "Theme Studio",
                    tint = theme.primaryAccent
                )
            }
            IconButton(
                onClick = onOpenNotificationsOrIntegrations,
                modifier = Modifier
                    .size(48.dp)
                    .clip(theme.tileShape)
                    .background(theme.surfaceContainer.copy(alpha = 0.85f))
                    .border(1.dp, theme.borderBright.copy(alpha = 0.6f), theme.tileShape)
                    .testTag("dashboard_alerts_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Notifications,
                    contentDescription = stringResource(R.string.nav_alerts_desc),
                    tint = theme.secondaryAccent
                )
            }
        }
    }
}

@Composable
private fun DashboardHeroSection(
    uiState: KhizrUiState,
    theme: KhizrThemeSpec,
    onCentralMicClick: () -> Unit,
    onNavigate: (KhizrDestination) -> Unit
) {
    when (theme.layoutMode) {
        DashboardLayoutMode.CYBER_COMMAND_SPLIT -> {
            KhizrGlassCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(theme.cardPad),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusTelemetryPill(status = uiState.status)
                        Text(
                            text = "Hello ${uiState.preferences.userName}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = theme.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Cyber command ready",
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.secondaryAccent
                        )
                        if (uiState.isWakeServiceRunning) {
                            WakeActiveChip(theme) { onNavigate(KhizrDestination.WAKE_WORD) }
                        }
                    }
                    KhizrVoiceCore(
                        status = uiState.status,
                        rmsLevel = uiState.rmsLevel,
                        onMicClick = onCentralMicClick,
                        minSize = 152.dp,
                        maxSize = 166.dp,
                        buttonSize = 70.dp
                    )
                }
            }
        }

        DashboardLayoutMode.MINIMAL_ZEN -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Hello ${uiState.preferences.userName}",
                    style = MaterialTheme.typography.displaySmall,
                    color = theme.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "How can I assist you?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = theme.textSecondary
                )
                KhizrVoiceCore(
                    status = uiState.status,
                    rmsLevel = uiState.rmsLevel,
                    onMicClick = onCentralMicClick,
                    minSize = 180.dp,
                    maxSize = 204.dp,
                    buttonSize = 78.dp
                )
                StatusTelemetryPill(status = uiState.status)
            }
        }

        DashboardLayoutMode.ROYAL_PAVILION,
        DashboardLayoutMode.PRISM_FLOATING_DECK,
        DashboardLayoutMode.TACTICAL_BATTLE_HUD -> {
            KhizrGlassCard(
                highlighted = true,
                accentGold = theme.layoutMode == DashboardLayoutMode.ROYAL_PAVILION,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(theme.cardPad),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KhizrVoiceCore(
                        status = uiState.status,
                        rmsLevel = uiState.rmsLevel,
                        onMicClick = onCentralMicClick,
                        minSize = 184.dp,
                        maxSize = 212.dp,
                        buttonSize = 80.dp
                    )
                    Text(
                        text = "Hello ${uiState.preferences.userName}!",
                        style = MaterialTheme.typography.headlineMedium,
                        color = theme.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = theme.tagline,
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusTelemetryPill(status = uiState.status)
                        if (uiState.isWakeServiceRunning) {
                            WakeActiveChip(theme) { onNavigate(KhizrDestination.WAKE_WORD) }
                        }
                    }
                }
            }
        }

        else -> {
            // CLASSIC_CENTER_HUD, BOTANIC_BENTO, AURORA_FLOW, COSMIC_CONSTELLATION
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KhizrVoiceCore(
                    status = uiState.status,
                    rmsLevel = uiState.rmsLevel,
                    onMicClick = onCentralMicClick,
                    minSize = 196.dp,
                    maxSize = 232.dp,
                    buttonSize = 84.dp
                )
                Text(
                    text = "Hello ${uiState.preferences.userName}!",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = theme.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "How can I help you today?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = theme.textSecondary,
                    textAlign = TextAlign.Center
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusTelemetryPill(status = uiState.status)
                    if (uiState.isWakeServiceRunning) {
                        WakeActiveChip(theme) { onNavigate(KhizrDestination.WAKE_WORD) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WakeActiveChip(theme: KhizrThemeSpec, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = theme.successColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, theme.successColor.copy(alpha = 0.55f)),
        modifier = Modifier
            .heightIn(min = 34.dp)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = "HEY KHIZR ON",
            style = MaterialTheme.typography.labelSmall,
            color = theme.successColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun DashboardPrimaryHubSection(
    theme: KhizrThemeSpec,
    onNavigate: (KhizrDestination) -> Unit
) {
    val chatTile = Triple("Chat", Icons.AutoMirrored.Rounded.Chat, theme.primaryAccent)
    val voiceTile = Triple("Voice", Icons.Rounded.Mic, theme.secondaryAccent)
    val toolsTile = Triple("Tools", Icons.Rounded.GridView, theme.tertiaryAccent)
    val exploreTile = Triple("Explore", Icons.Rounded.Explore, theme.secondaryAccent)

    when (theme.layoutMode) {
        DashboardLayoutMode.CLASSIC_CENTER_HUD,
        DashboardLayoutMode.TACTICAL_BATTLE_HUD -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryHubTile(chatTile.first, chatTile.second, chatTile.third, theme, { onNavigate(KhizrDestination.AI_CHAT) }, Modifier.weight(1f).testTag("dashboard_tile_chat"))
                PrimaryHubTile(voiceTile.first, voiceTile.second, voiceTile.third, theme, { onNavigate(KhizrDestination.VOICE_ASSISTANT) }, Modifier.weight(1f).testTag("dashboard_tile_voice"))
                PrimaryHubTile(toolsTile.first, toolsTile.second, toolsTile.third, theme, { onNavigate(KhizrDestination.AI_TOOLS) }, Modifier.weight(1f).testTag("dashboard_tile_tools"))
                PrimaryHubTile(exploreTile.first, exploreTile.second, exploreTile.third, theme, { onNavigate(KhizrDestination.SMART_FEATURES) }, Modifier.weight(1f).testTag("dashboard_tile_explore"))
            }
        }

        DashboardLayoutMode.PRISM_FLOATING_DECK -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryHubTile(chatTile.first, chatTile.second, chatTile.third, theme, { onNavigate(KhizrDestination.AI_CHAT) }, Modifier.width(126.dp).testTag("dashboard_tile_chat"))
                PrimaryHubTile(voiceTile.first, voiceTile.second, voiceTile.third, theme, { onNavigate(KhizrDestination.VOICE_ASSISTANT) }, Modifier.width(126.dp).testTag("dashboard_tile_voice"))
                PrimaryHubTile(toolsTile.first, toolsTile.second, toolsTile.third, theme, { onNavigate(KhizrDestination.AI_TOOLS) }, Modifier.width(126.dp).testTag("dashboard_tile_tools"))
                PrimaryHubTile(exploreTile.first, exploreTile.second, exploreTile.third, theme, { onNavigate(KhizrDestination.SMART_FEATURES) }, Modifier.width(126.dp).testTag("dashboard_tile_explore"))
            }
        }

        DashboardLayoutMode.BOTANIC_BENTO -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WideHubBentoCard(
                    title = "Neural Chat",
                    subtitle = "Text, Docs & Vision",
                    icon = chatTile.second,
                    accentColor = chatTile.third,
                    theme = theme,
                    onClick = { onNavigate(KhizrDestination.AI_CHAT) },
                    modifier = Modifier
                        .weight(1.2f)
                        .fillMaxHeight()
                        .testTag("dashboard_tile_chat")
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PrimaryHubTile(voiceTile.first, voiceTile.second, voiceTile.third, theme, { onNavigate(KhizrDestination.VOICE_ASSISTANT) }, Modifier.fillMaxWidth().testTag("dashboard_tile_voice"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryHubTile(toolsTile.first, toolsTile.second, toolsTile.third, theme, { onNavigate(KhizrDestination.AI_TOOLS) }, Modifier.weight(1f).testTag("dashboard_tile_tools"))
                        PrimaryHubTile(exploreTile.first, exploreTile.second, exploreTile.third, theme, { onNavigate(KhizrDestination.SMART_FEATURES) }, Modifier.weight(1f).testTag("dashboard_tile_explore"))
                    }
                }
            }
        }

        else -> {
            // MINIMAL_ZEN, CYBER_COMMAND_SPLIT, ROYAL_PAVILION, AURORA_FLOW, COSMIC_CONSTELLATION: 2x2 Matrix
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WideHubRowTile("AI Chat", chatTile.second, chatTile.third, theme, { onNavigate(KhizrDestination.AI_CHAT) }, Modifier.weight(1f).testTag("dashboard_tile_chat"))
                    WideHubRowTile("Voice Mode", voiceTile.second, voiceTile.third, theme, { onNavigate(KhizrDestination.VOICE_ASSISTANT) }, Modifier.weight(1f).testTag("dashboard_tile_voice"))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WideHubRowTile("AI Tools", toolsTile.second, toolsTile.third, theme, { onNavigate(KhizrDestination.AI_TOOLS) }, Modifier.weight(1f).testTag("dashboard_tile_tools"))
                    WideHubRowTile("Explore", exploreTile.second, exploreTile.third, theme, { onNavigate(KhizrDestination.SMART_FEATURES) }, Modifier.weight(1f).testTag("dashboard_tile_explore"))
                }
            }
        }
    }
}

@Composable
private fun DashboardQuickActionsSection(
    theme: KhizrThemeSpec,
    uiState: KhizrUiState,
    onNavigate: (KhizrDestination) -> Unit,
    onOpenQuickTool: (AiToolId) -> Unit,
    onRequestScreenUnderstanding: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Quick Actions",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = theme.textPrimary
        )
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(theme.buttonShape)
                .clickable { onNavigate(KhizrDestination.AI_TOOLS) }
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .testTag("dashboard_view_all_tools"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "View All",
                style = MaterialTheme.typography.labelMedium,
                color = theme.textSecondary
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = theme.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        QuickActionTile("Weather", Icons.Rounded.WbSunny, theme.primaryAccent, true, theme, { onNavigate(KhizrDestination.WEATHER) }, Modifier.weight(1f).testTag("quick_action_weather"))
        QuickActionTile("Screen AI", Icons.Rounded.ScreenShare, if (uiState.screenCaptureState.isSessionActive) theme.successColor else theme.secondaryAccent, true, theme, onRequestScreenUnderstanding, Modifier.weight(1f).testTag("quick_action_screen_ai"))
        QuickActionTile("AI Image", Icons.Rounded.Image, theme.successColor, true, theme, { onOpenQuickTool(AiToolId.AI_IMAGE_GEN) }, Modifier.weight(1f).testTag("quick_action_ai_image"))
        QuickActionTile("My Plan", Icons.Rounded.WorkspacePremium, theme.secondaryAccent, true, theme, { onNavigate(KhizrDestination.SUBSCRIPTION) }, Modifier.weight(1f).testTag("quick_action_subscription"))
    }
}

@Composable
private fun HeyKhizrDock(
    uiState: KhizrUiState,
    theme: KhizrThemeSpec,
    onClick: () -> Unit
) {
    KhizrGlassCard(
        highlighted = true,
        accentGold = true,
        cornerRadius = theme.cardCornerRadius + 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("dashboard_hey_khizr_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            theme.secondaryAccent.copy(alpha = 0.18f),
                            theme.surfacePrimary.copy(alpha = 0.90f),
                            theme.primaryAccent.copy(alpha = 0.16f)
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
                    tint = theme.secondaryAccent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (uiState.isWakeServiceRunning) {
                        "Hey KHIZR… (Active — Tap to Speak)"
                    } else {
                        "Hey KHIZR…"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.textPrimary
                )
            }

            KhizrHorizontalWaveform(
                active = uiState.isListening || uiState.isSpeaking || uiState.isWakeServiceRunning,
                rmsLevel = uiState.rmsLevel,
                barHeight = 22.dp
            )
        }
    }
}

@Composable
private fun PrimaryHubTile(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    theme: KhizrThemeSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    KhizrGlassCard(
        cornerRadius = theme.tileCornerRadius,
        modifier = modifier
            .height((78f * theme.density.paddingScale).dp)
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
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WideHubRowTile(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    theme: KhizrThemeSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    KhizrGlassCard(
        cornerRadius = theme.tileCornerRadius,
        modifier = modifier
            .height((62f * theme.density.paddingScale).dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(theme.buttonShape)
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = accentColor, modifier = Modifier.size(20.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WideHubBentoCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    theme: KhizrThemeSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    KhizrGlassCard(
        highlighted = true,
        cornerRadius = theme.cardCornerRadius,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(icon, contentDescription = title, tint = accentColor, modifier = Modifier.size(28.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = theme.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = theme.textSecondary)
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    icon: ImageVector,
    accent: Color,
    live: Boolean,
    theme: KhizrThemeSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    KhizrGlassCard(
        cornerRadius = theme.tileCornerRadius,
        modifier = modifier
            .height((82f * theme.density.paddingScale).dp)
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
                    .clip(theme.buttonShape)
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.dp, accent.copy(alpha = 0.45f), theme.buttonShape),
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
                color = if (live) theme.textPrimary else theme.textSecondary,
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
    theme: KhizrThemeSpec,
    onStopOrCancel: () -> Unit,
    onOpenChat: () -> Unit,
    onSelectDisambiguationApp: (InstalledAppInfo) -> Unit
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
        cornerRadius = theme.cardCornerRadius,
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
                            color = theme.primaryAccent,
                            strokeWidth = 2.dp
                        )
                    }
                    Text(
                        text = statusHeadline,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (uiState.isListening) theme.successColor else theme.primaryAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canStop) {
                        IconButton(
                            onClick = onStopOrCancel,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("dashboard_live_stop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_cancel),
                                tint = theme.secondaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    TextButton(onClick = onOpenChat) {
                        Text(
                            text = "Open Chat",
                            style = MaterialTheme.typography.labelMedium,
                            color = theme.primaryAccent
                        )
                    }
                }
            }

            if (activeText.isNotBlank()) {
                UrduAwareText(
                    text = activeText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = theme.textPrimary,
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
                            border = BorderStroke(1.dp, theme.secondaryAccent.copy(alpha = 0.65f)),
                            shape = theme.buttonShape,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag("dashboard_disambiguate_${candidate.packageName}")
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
        }
    }
}
