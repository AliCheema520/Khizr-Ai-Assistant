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
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Star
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
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.BrightGold
import com.example.ui.theme.BrushedSilver
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.GoldBorderBright
import com.example.ui.theme.GoldBorderSubtle
import com.example.ui.theme.IceCyan
import com.example.ui.theme.MetallicGold
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.SilverChrome
import com.example.ui.theme.TacticalNavy

@Composable
fun KhizrNavigationDrawerContent(
    uiState: KhizrUiState,
    onNavigate: (KhizrDestination) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onSignOut: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    ModalDrawerSheet(
        drawerContainerColor = DeepNavy,
        drawerContentColor = FrostWhite,
        modifier = modifier.width(304.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(ObsidianVoid, DeepNavy, ObsidianVoid)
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
                    .clip(RoundedCornerShape(16.dp))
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
                    borderColor = GoldBorderBright
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.preferences.userName,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = FrostWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val emailText = uiState.activeProfile?.email?.takeIf { it.isNotBlank() }
                    if (emailText != null) {
                        Text(
                            text = emailText,
                            style = MaterialTheme.typography.labelSmall,
                            color = IceCyan,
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
                            tint = BrightGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Voice: ${uiState.selectedVoiceOption.labelWithGender}",
                            style = MaterialTheme.typography.labelMedium,
                            color = BrightGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = CyanBorderSubtle, modifier = Modifier.padding(vertical = 6.dp))

            DrawerNavRow(
                label = stringResource(R.string.nav_dashboard),
                icon = Icons.Rounded.Dashboard,
                selected = uiState.currentDestination == KhizrDestination.DASHBOARD,
                onClick = { onNavigate(KhizrDestination.DASHBOARD) },
                testTag = "drawer_dashboard"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_edit_profile),
                icon = Icons.Rounded.Edit,
                selected = uiState.currentDestination == KhizrDestination.PROFILE_EDIT,
                onClick = { onNavigate(KhizrDestination.PROFILE_EDIT) },
                testTag = "drawer_edit_profile"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_chat),
                icon = Icons.AutoMirrored.Rounded.Chat,
                selected = uiState.currentDestination == KhizrDestination.AI_CHAT,
                onClick = { onNavigate(KhizrDestination.AI_CHAT) },
                testTag = "drawer_ai_chat"
            )
            DrawerNavRow(
                label = "Voice Assistant",
                icon = Icons.Rounded.GraphicEq,
                selected = uiState.currentDestination == KhizrDestination.VOICE_ASSISTANT,
                onClick = { onNavigate(KhizrDestination.VOICE_ASSISTANT) },
                testTag = "drawer_voice_assistant"
            )
            DrawerNavRow(
                label = "AI Tools",
                icon = Icons.Rounded.GridView,
                selected = uiState.currentDestination == KhizrDestination.AI_TOOLS,
                onClick = { onNavigate(KhizrDestination.AI_TOOLS) },
                testTag = "drawer_ai_tools"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_builder_studio),
                icon = Icons.Rounded.Code,
                selected = uiState.currentDestination == KhizrDestination.BUILDER_STUDIO,
                onClick = { onNavigate(KhizrDestination.BUILDER_STUDIO) },
                testTag = "drawer_builder_studio"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_voice_language),
                icon = Icons.Rounded.RecordVoiceOver,
                selected = uiState.currentDestination == KhizrDestination.VOICE_SETTINGS,
                onClick = { onNavigate(KhizrDestination.VOICE_SETTINGS) },
                testTag = "drawer_voice_settings"
            )

            // Wake Word Toggle Item matching Reference Image 1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (uiState.currentDestination == KhizrDestination.WAKE_WORD) {
                            MetallicGold.copy(alpha = 0.16f)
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
                    tint = BrightGold,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.nav_wake_word),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SilverChrome,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = uiState.isWakeServiceRunning,
                    onCheckedChange = onToggleWakeWord,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = FrostWhite,
                        checkedTrackColor = PulseEmerald,
                        uncheckedThumbColor = BrushedSilver,
                        uncheckedTrackColor = TacticalNavy
                    ),
                    modifier = Modifier.testTag("drawer_wake_switch")
                )
            }

            DrawerNavRow(
                label = stringResource(R.string.nav_smart_features),
                icon = Icons.Rounded.AutoAwesome,
                selected = uiState.currentDestination == KhizrDestination.SMART_FEATURES,
                onClick = { onNavigate(KhizrDestination.SMART_FEATURES) },
                testTag = "drawer_smart_features"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_smart_actions),
                icon = Icons.Rounded.Bolt,
                selected = uiState.currentDestination == KhizrDestination.SMART_ACTIONS,
                onClick = { onNavigate(KhizrDestination.SMART_ACTIONS) },
                testTag = "drawer_smart_actions"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_integrations),
                icon = Icons.Rounded.Hub,
                selected = uiState.currentDestination == KhizrDestination.INTEGRATIONS,
                onClick = { onNavigate(KhizrDestination.INTEGRATIONS) },
                testTag = "drawer_integrations"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_notes_todo),
                icon = Icons.Rounded.Checklist,
                selected = uiState.currentDestination == KhizrDestination.NOTES,
                onClick = { onNavigate(KhizrDestination.NOTES) },
                testTag = "drawer_notes_todo"
            )
            DrawerNavRow(
                label = "Memory Archive",
                icon = Icons.Rounded.History,
                selected = uiState.currentDestination == KhizrDestination.HISTORY,
                onClick = { onNavigate(KhizrDestination.HISTORY) },
                testTag = "drawer_history"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_privacy_security),
                icon = Icons.Rounded.Security,
                selected = uiState.currentDestination == KhizrDestination.PRIVACY_SECURITY,
                onClick = { onNavigate(KhizrDestination.PRIVACY_SECURITY) },
                testTag = "drawer_privacy"
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_about),
                icon = Icons.Rounded.Info,
                selected = uiState.currentDestination == KhizrDestination.ABOUT,
                onClick = { onNavigate(KhizrDestination.ABOUT) },
                testTag = "drawer_about"
            )

            if (onSignOut != null) {
                HorizontalDivider(color = CyanBorderSubtle, modifier = Modifier.padding(vertical = 6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onSignOut)
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                        .testTag("drawer_sign_out"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        tint = AlertCoral,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.action_sign_out),
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = AlertCoral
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
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) {
                    Brush.horizontalGradient(
                        colors = listOf(
                            MetallicGold.copy(alpha = 0.24f),
                            ElectricCyan.copy(alpha = 0.10f)
                        )
                    )
                } else {
                    Brush.horizontalGradient(colors = listOf(Color.Transparent, Color.Transparent))
                }
            )
            .then(
                if (selected) Modifier.border(1.dp, GoldBorderSubtle, RoundedCornerShape(14.dp))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) BrightGold else BrushedSilver,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (selected) FrostWhite else SilverChrome
        )
    }
}
