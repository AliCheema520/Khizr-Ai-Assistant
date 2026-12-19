package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.KhizrDestination
import com.example.ui.KhizrUiState
import com.example.ui.theme.KhizrThemeSpec
import com.example.ui.theme.LocalKhizrTheme

@Composable
fun KhizrNavigationDrawerContent(
    uiState: KhizrUiState,
    onNavigate: (KhizrDestination) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onSignOut: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val theme = LocalKhizrTheme.current

    ModalDrawerSheet(
        drawerContainerColor = theme.surfacePrimary,
        drawerContentColor = theme.textPrimary,
        modifier = modifier.width(304.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(theme.voidBackground, theme.surfacePrimary, theme.voidBackground)
                    )
                )
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Dynamic Personal Profile Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(theme.tileShape)
                    .clickable { onNavigate(KhizrDestination.PROFILE_EDIT) }
                    .padding(horizontal = 6.dp, vertical = 8.dp)
                    .testTag("drawer_profile_header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KhizrAvatarImage(
                    profilePictureData = uiState.preferences.profilePictureData,
                    displayName = uiState.preferences.userName,
                    size = 54.dp,
                    borderColor = theme.secondaryAccent
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.preferences.userName,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = theme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val emailText = uiState.activeProfile?.email?.takeIf { it.isNotBlank() }
                    if (emailText != null) {
                        Text(
                            text = emailText,
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.primaryAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = theme.secondaryAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Voice: ${uiState.selectedVoiceOption.labelWithGender}",
                            style = MaterialTheme.typography.labelMedium,
                            color = theme.secondaryAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = theme.borderSubtle, modifier = Modifier.padding(vertical = 6.dp))

            DrawerNavRow(
                label = stringResource(R.string.nav_dashboard),
                icon = Icons.Rounded.Dashboard,
                selected = uiState.currentDestination == KhizrDestination.DASHBOARD,
                theme = theme,
                onClick = { onNavigate(KhizrDestination.DASHBOARD) },
                testTag = "drawer_dashboard"
            )
            DrawerNavRow(
                label = "Theme Studio (9 Themes)",
                icon = Icons.Rounded.Palette,
                selected = uiState.currentDestination == KhizrDestination.THEME_CUSTOMIZER,
                subtitle = "${theme.displayName} • ${theme.tier.badgeLabel}",
                theme = theme,
                onClick = { onNavigate(KhizrDestination.THEME_CUSTOMIZER) },
                testTag = "drawer_themes"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_edit_profile),
                icon = Icons.Rounded.Edit,
                selected = uiState.currentDestination == KhizrDestination.PROFILE_EDIT,
                theme = theme,
                onClick = { onNavigate(KhizrDestination.PROFILE_EDIT) },
                testTag = "drawer_edit_profile"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_chat),
                icon = Icons.AutoMirrored.Rounded.Chat,
                selected = uiState.currentDestination == KhizrDestination.AI_CHAT,
                theme = theme,
                onClick = { onNavigate(KhizrDestination.AI_CHAT) },
                testTag = "drawer_ai_chat"
            )
            DrawerNavRow(
                label = "Voice Assistant",
                icon = Icons.Rounded.GraphicEq,
                selected = uiState.currentDestination == KhizrDestination.VOICE_ASSISTANT,
                theme = theme,
                onClick = { onNavigate(KhizrDestination.VOICE_ASSISTANT) },
                testTag = "drawer_voice_assistant"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_live_interaction),
                icon = Icons.Rounded.Visibility,
                selected = uiState.currentDestination == KhizrDestination.LIVE_INTERACTION,
                subtitle = "Screen + Voice Agent",
                theme = theme,
                onClick = { onNavigate(KhizrDestination.LIVE_INTERACTION) },
                testTag = "drawer_live_interaction"
            )
            DrawerNavRow(
                label = "AI Tools",
                icon = Icons.Rounded.GridView,
                selected = uiState.currentDestination == KhizrDestination.AI_TOOLS,
                theme = theme,
                onClick = { onNavigate(KhizrDestination.AI_TOOLS) },
                testTag = "drawer_ai_tools"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_builder_studio),
                icon = Icons.Rounded.Code,
                selected = uiState.currentDestination == KhizrDestination.BUILDER_STUDIO,
                theme = theme,
                onClick = { onNavigate(KhizrDestination.BUILDER_STUDIO) },
                testTag = "drawer_builder_studio"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_voice_language),
                icon = Icons.Rounded.RecordVoiceOver,
                selected = uiState.currentDestination == KhizrDestination.VOICE_SETTINGS,
                theme = theme,
                onClick = { onNavigate(KhizrDestination.VOICE_SETTINGS) },
                testTag = "drawer_voice_settings"
            )

            // Wake Word Toggle Item
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(theme.tileShape)
                    .background(
                        if (uiState.currentDestination == KhizrDestination.WAKE_WORD) {
                            theme.secondaryAccent.copy(alpha = 0.16f)
                        } else {
                            Color.Transparent
                        }
                    )
                    .clickable { onNavigate(KhizrDestination.WAKE_WORD) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("drawer_wake_word"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = theme.secondaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.nav_wake_word),
                    style = MaterialTheme.typography.bodyMedium,
                    color = theme.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = uiState.isWakeServiceRunning,
                    onCheckedChange = onToggleWakeWord,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = theme.onPrimaryAccent,
                        checkedTrackColor = theme.successColor,
                        uncheckedThumbColor = theme.textSecondary,
                        uncheckedTrackColor = theme.surfaceContainer
                    ),
                    modifier = Modifier.testTag("drawer_wake_switch")
                )
            }

            DrawerNavRow(
                label = stringResource(R.string.nav_smart_features),
                icon = Icons.Rounded.AutoAwesome,
                selected = uiState.currentDestination == KhizrDestination.SMART_FEATURES,
                theme = theme,
                onClick = { onNavigate(KhizrDestination.SMART_FEATURES) },
                testTag = "drawer_smart_features"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_smart_actions),
                icon = Icons.Rounded.Bolt,
                selected = uiState.currentDestination == KhizrDestination.SMART_ACTIONS,
                theme = theme,
                onClick = { onNavigate(KhizrDestination.SMART_ACTIONS) },
                testTag = "drawer_smart_actions"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_weather),
                icon = Icons.Rounded.WbSunny,
                selected = uiState.currentDestination == KhizrDestination.WEATHER,
                subtitle = uiState.weatherState.report?.let { "${it.location.name} • ${it.currentTempC.toInt()}°C" },
                theme = theme,
                onClick = { onNavigate(KhizrDestination.WEATHER) },
                testTag = "drawer_weather"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_subscription),
                icon = Icons.Rounded.WorkspacePremium,
                selected = uiState.currentDestination == KhizrDestination.SUBSCRIPTION,
                subtitle = "Plan: ${uiState.entitlementState.planCode} (${uiState.entitlementState.status})",
                theme = theme,
                onClick = { onNavigate(KhizrDestination.SUBSCRIPTION) },
                testTag = "drawer_subscription"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_integrations),
                icon = Icons.Rounded.Hub,
                selected = uiState.currentDestination == KhizrDestination.INTEGRATIONS,
                theme = theme,
                onClick = { onNavigate(KhizrDestination.INTEGRATIONS) },
                testTag = "drawer_integrations"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_notes_todo),
                icon = Icons.Rounded.Checklist,
                selected = uiState.currentDestination == KhizrDestination.NOTES,
                theme = theme,
                onClick = { onNavigate(KhizrDestination.NOTES) },
                testTag = "drawer_notes_todo"
            )
            DrawerNavRow(
                label = "Memory Archive",
                icon = Icons.Rounded.History,
                selected = uiState.currentDestination == KhizrDestination.HISTORY,
                theme = theme,
                onClick = { onNavigate(KhizrDestination.HISTORY) },
                testTag = "drawer_history"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_privacy_security),
                icon = Icons.Rounded.Security,
                selected = uiState.currentDestination == KhizrDestination.PRIVACY_SECURITY,
                theme = theme,
                onClick = { onNavigate(KhizrDestination.PRIVACY_SECURITY) },
                testTag = "drawer_privacy"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_about),
                icon = Icons.Rounded.Info,
                selected = uiState.currentDestination == KhizrDestination.ABOUT,
                theme = theme,
                onClick = { onNavigate(KhizrDestination.ABOUT) },
                testTag = "drawer_about"
            )

            if (onSignOut != null) {
                HorizontalDivider(color = theme.borderSubtle, modifier = Modifier.padding(vertical = 6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(theme.tileShape)
                        .clickable(onClick = onSignOut)
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                        .testTag("drawer_sign_out"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        tint = theme.errorColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.action_sign_out),
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = theme.errorColor
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerNavRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    theme: KhizrThemeSpec,
    onClick: () -> Unit,
    testTag: String,
    subtitle: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(theme.tileShape)
            .background(
                if (selected) {
                    Brush.horizontalGradient(
                        colors = listOf(
                            theme.secondaryAccent.copy(alpha = 0.22f),
                            theme.primaryAccent.copy(alpha = 0.12f)
                        )
                    )
                } else {
                    Brush.horizontalGradient(colors = listOf(Color.Transparent, Color.Transparent))
                }
            )
            .then(
                if (selected) Modifier.border(1.dp, theme.borderBright.copy(alpha = 0.6f), theme.tileShape)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) theme.secondaryAccent else theme.textSecondary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (selected) theme.textPrimary else theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.primaryAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
