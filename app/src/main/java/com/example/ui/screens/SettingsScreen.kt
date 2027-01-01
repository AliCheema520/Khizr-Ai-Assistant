package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.KhizrVoiceCatalog
import com.example.model.KhizrVoiceOption
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.model.VoiceGender
import com.example.model.VoiceInputEngine
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
import com.example.ui.theme.LocalKhizrTheme
import java.util.Locale

@Composable
fun SettingsScreen(
    uiState: KhizrUiState,
    onSelectLanguage: (LanguageMode) -> Unit,
    onSelectVoiceEngine: (VoiceInputEngine) -> Unit,
    onSelectResponseStyle: (ResponseStyle) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onVoicePitchChange: (Float) -> Unit,
    onVoiceRateChange: (Float) -> Unit,
    onTestVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onBackToVoice: () -> Unit,
    onPreviewVoice: (KhizrVoiceOption) -> Unit = { onTestVoice() },
    onSaveVoicePreference: (KhizrVoiceOption) -> Unit = {},
    onOpenEditProfile: (() -> Unit)? = null,
    onOpenThemeCustomizer: (() -> Unit)? = null,
    onToggleContinuousVoice: (Boolean) -> Unit = {},
    onToggleAlwaysActiveGreeting: (Boolean) -> Unit = {},
    onToggleQuietHours: (Boolean) -> Unit = {},
    onAdjustQuietStartHour: (Int) -> Unit = {},
    onAdjustQuietEndHour: (Int) -> Unit = {},
    onToggleOptInReminders: (Boolean) -> Unit = {},
    onAdjustReminderHour: (Int) -> Unit = {},
    onAdjustReminderMinute: (Int) -> Unit = {},
    onSaveReminderLabel: (String) -> Unit = {},
    onDismissTodayReminder: () -> Unit = {},
    onOpenPermissions: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackToVoice)

    val theme = LocalKhizrTheme.current
    val prefs = uiState.preferences
    val savedVoice = uiState.selectedVoiceOption
    var activeGenderTab by remember(savedVoice.gender) { mutableStateOf(savedVoice.gender) }
    var draftVoice by remember(savedVoice.id) { mutableStateOf(savedVoice) }
    var sliderPitch by remember(prefs.voicePitch) { mutableFloatStateOf(prefs.voicePitch) }
    var sliderRate by remember(prefs.voiceRate) { mutableFloatStateOf(prefs.voiceRate) }
    var savedBannerMessage by remember(savedVoice.id) { mutableStateOf<String?>(null) }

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
            verticalArrangement = Arrangement.spacedBy(theme.sectionGap)
        ) {
            KhizrTopBar(
                title = stringResource(R.string.settings_title),
                subtitle = "Male & Female genuine voices, speed, pitch, themes & languages",
                onBack = onBackToVoice
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(theme.sectionGap)
            ) {
                if (onOpenEditProfile != null) {
                    KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(theme.cardPad),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Account: ${prefs.userName}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = theme.textPrimary
                                )
                                Text(
                                    text = "Update full name, display name & profile photo",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textSecondary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = onOpenEditProfile,
                                border = BorderStroke(1.dp, theme.secondaryAccent.copy(alpha = 0.7f)),
                                shape = theme.buttonShape,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_edit_profile_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    tint = theme.secondaryAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Edit Profile", color = theme.secondaryAccent)
                            }
                        }
                    }
                }

                if (onOpenThemeCustomizer != null) {
                    KhizrGlassCard(
                        highlighted = true,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(theme.cardPad),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(theme.tileShape)
                                        .background(theme.primaryAccent.copy(alpha = 0.16f))
                                        .border(1.dp, theme.primaryAccent.copy(alpha = 0.55f), theme.tileShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Palette,
                                        contentDescription = null,
                                        tint = theme.primaryAccent
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Theme Studio: ${theme.displayName}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = theme.textPrimary
                                    )
                                    Text(
                                        text = "${theme.tier.badgeLabel} • 3 Free + 6 Premium HUDs, AI Cores & Light Mode",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = theme.textSecondary
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = onOpenThemeCustomizer,
                                shape = theme.buttonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = theme.primaryAccent,
                                    contentColor = theme.onPrimaryAccent
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_open_themes_button")
                            ) {
                                Text("Customize")
                            }
                        }
                    }
                }

                // Dual Male / Female Voice Selection Card
                Text(
                    text = stringResource(R.string.settings_section_voice),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.textPrimary
                )
                KhizrGlassCard(
                    highlighted = true,
                    accentGold = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(theme.cardPad),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val isVoiceBusy = uiState.isSpeaking || uiState.isPreparingSpeech
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(theme.secondaryAccent.copy(alpha = 0.2f))
                                    .border(1.5.dp, theme.secondaryAccent, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = theme.secondaryAccent
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = savedVoice.labelWithGender,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = theme.textPrimary
                                )
                                Text(
                                    text = "${savedVoice.subtitle} • Active: ${uiState.activeVoiceName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textSecondary
                                )
                            }
                            IconButton(
                                onClick = { if (isVoiceBusy) onStopVoice() else onTestVoice() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(theme.primaryAccent)
                                    .testTag("test_voice_button")
                            ) {
                                if (uiState.isPreparingSpeech) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = theme.onPrimaryAccent,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isVoiceBusy) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = stringResource(
                                            if (isVoiceBusy) R.string.settings_stop_voice
                                            else R.string.settings_test_voice
                                        ),
                                        tint = theme.onPrimaryAccent
                                    )
                                }
                            }
                        }

                        if (!uiState.errorMessage.isNullOrBlank()) {
                            Surface(
                                color = theme.errorContainerColor.copy(alpha = 0.90f),
                                border = BorderStroke(1.dp, theme.errorColor),
                                shape = theme.tileShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = uiState.errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        // Male / Female Category Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VoiceGender.entries.forEach { gender ->
                                val selected = gender == activeGenderTab
                                Surface(
                                    shape = theme.tileShape,
                                    color = if (selected) theme.secondaryAccent.copy(alpha = 0.22f) else theme.surfacePrimary.copy(alpha = 0.65f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) theme.secondaryAccent else theme.borderSubtle
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(theme.tileShape)
                                        .clickable {
                                            activeGenderTab = gender
                                            savedBannerMessage = null
                                            if (draftVoice.gender != gender) {
                                                draftVoice = KhizrVoiceCatalog.voicesFor(gender).first()
                                            }
                                        }
                                        .testTag("voice_gender_${gender.code.lowercase()}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                    ) {
                                        Text(
                                            text = "${gender.displayName} Voices",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (selected) theme.secondaryAccent else theme.textPrimary
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = if (activeGenderTab == VoiceGender.FEMALE) {
                                "Genuine Female Neural Voices • Supports English, Roman Urdu & Urdu without pitch distortion"
                            } else {
                                "Genuine Male Neural Voices • Includes Deep Cinematic Algenib & natural executive voices"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.primaryAccent
                        )

                        val categoryVoices = KhizrVoiceCatalog.voicesFor(activeGenderTab)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            categoryVoices.forEach { voice ->
                                val isDraftSelected = voice.id == draftVoice.id
                                val isSavedVoice = voice.id == savedVoice.id
                                val isThisPreviewing = isVoiceBusy &&
                                    (uiState.voicePreviewId == voice.id || (uiState.voicePreviewId == null && isSavedVoice))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 60.dp)
                                        .clip(theme.tileShape)
                                        .background(
                                            if (isDraftSelected) theme.successColor.copy(alpha = 0.14f)
                                            else theme.surfacePrimary.copy(alpha = 0.60f)
                                        )
                                        .border(
                                            1.dp,
                                            if (isDraftSelected) theme.successColor else theme.borderSubtle,
                                            theme.tileShape
                                        )
                                        .clickable {
                                            draftVoice = voice
                                            savedBannerMessage = null
                                        }
                                        .testTag("voice_option_${voice.id.lowercase()}")
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isDraftSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = voice.displayName,
                                        tint = if (isDraftSelected) theme.successColor else theme.textMuted
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = voice.labelWithGender,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = theme.textPrimary
                                            )
                                            if (isSavedVoice) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = theme.successColor.copy(alpha = 0.18f),
                                                    border = BorderStroke(1.dp, theme.successColor.copy(alpha = 0.6f))
                                                ) {
                                                    Text(
                                                        text = "ACTIVE",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = theme.successColor,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = voice.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = theme.textSecondary
                                        )
                                        Text(
                                            text = voice.supportedLanguagesSummary,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = theme.textMuted
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            if (isThisPreviewing) onStopVoice() else onPreviewVoice(voice)
                                        },
                                        border = BorderStroke(1.dp, theme.primaryAccent.copy(alpha = 0.7f)),
                                        shape = theme.buttonShape,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("preview_voice_${voice.id.lowercase()}")
                                    ) {
                                        Icon(
                                            imageVector = if (isThisPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                            contentDescription = "Preview ${voice.displayName}",
                                            tint = theme.primaryAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (isThisPreviewing) "Stop" else "Preview",
                                            color = theme.primaryAccent
                                        )
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = {
                                onSaveVoicePreference(draftVoice)
                                savedBannerMessage = "${draftVoice.labelWithGender} saved for ${prefs.userName}."
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.secondaryAccent,
                                contentColor = theme.onSecondaryAccent
                            ),
                            shape = theme.buttonShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("save_voice_preference_button")
                        ) {
                            Text(
                                text = if (draftVoice.id == savedVoice.id) {
                                    "Saved: ${draftVoice.labelWithGender}"
                                } else {
                                    "Save Voice Preference (${draftVoice.labelWithGender})"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        if (!savedBannerMessage.isNullOrBlank()) {
                            Text(
                                text = savedBannerMessage.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.successColor
                            )
                        }

                        HorizontalDivider(color = theme.borderSubtle)

                        // Voice Speed
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_voice_rate),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = theme.textPrimary
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1fx", sliderRate),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = theme.primaryAccent
                                )
                            }
                            Slider(
                                value = sliderRate,
                                onValueChange = { sliderRate = it },
                                onValueChangeFinished = { onVoiceRateChange(sliderRate) },
                                valueRange = 0.70f..1.30f,
                                colors = SliderDefaults.colors(
                                    thumbColor = theme.primaryAccent,
                                    activeTrackColor = theme.primaryAccent,
                                    inactiveTrackColor = theme.surfaceContainer
                                ),
                                modifier = Modifier.testTag("voice_rate_slider")
                            )
                        }

                        // Voice Pitch (Offline Male Fallback tuning)
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_voice_pitch),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = theme.textPrimary
                                )
                                Text(
                                    text = if (savedVoice.gender == VoiceGender.FEMALE) {
                                        "Natural 1.00x (Female)"
                                    } else {
                                        when {
                                            sliderPitch < 0.80f -> String.format(Locale.US, "Deep (%.2fx)", sliderPitch)
                                            sliderPitch > 1.05f -> String.format(Locale.US, "Bright (%.2fx)", sliderPitch)
                                            else -> String.format(Locale.US, "Normal (%.2fx)", sliderPitch)
                                        }
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = theme.secondaryAccent
                                )
                            }
                            Slider(
                                value = sliderPitch,
                                onValueChange = { sliderPitch = it },
                                onValueChangeFinished = { onVoicePitchChange(sliderPitch) },
                                valueRange = 0.55f..1.20f,
                                enabled = savedVoice.gender == VoiceGender.MALE,
                                colors = SliderDefaults.colors(
                                    thumbColor = theme.secondaryAccent,
                                    activeTrackColor = theme.primaryAccent,
                                    inactiveTrackColor = theme.surfaceContainer
                                ),
                                modifier = Modifier.testTag("voice_pitch_slider")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_auto_speak),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = theme.textPrimary
                                )
                                Text(
                                    text = stringResource(R.string.settings_auto_speak_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textMuted
                                )
                            }
                            Switch(
                                checked = prefs.autoSpeak,
                                onCheckedChange = onToggleAutoSpeak,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = theme.onPrimaryAccent,
                                    checkedTrackColor = theme.primaryAccent,
                                    uncheckedThumbColor = theme.textMuted,
                                    uncheckedTrackColor = theme.surfaceContainer
                                ),
                                modifier = Modifier.testTag("auto_speak_switch")
                            )
                        }
                    }
                }

                // Response Style Radio Selection
                Text(
                    text = stringResource(R.string.settings_section_style),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.textPrimary
                )
                KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ResponseStyle.entries.forEach { style ->
                            val selected = style == prefs.responseStyle
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(theme.tileShape)
                                    .background(
                                        if (selected) theme.successColor.copy(alpha = 0.14f)
                                        else theme.surfacePrimary.copy(alpha = 0.58f)
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) theme.successColor else theme.borderSubtle,
                                        theme.tileShape
                                    )
                                    .clickable { onSelectResponseStyle(style) }
                                    .testTag("response_style_${style.code.lowercase()}")
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = style.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = theme.textPrimary
                                    )
                                    Text(
                                        text = style.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = theme.textSecondary
                                    )
                                }
                                Icon(
                                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = style.displayName,
                                    tint = if (selected) theme.successColor else theme.textMuted
                                )
                            }
                        }
                    }
                }

                // Language Selection
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Translate, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.settings_section_language),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = theme.textPrimary
                    )
                }
                KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LanguageMode.entries.forEach { mode ->
                            val selected = mode == prefs.languageMode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(theme.tileShape)
                                    .background(
                                        if (selected) theme.primaryAccent.copy(alpha = 0.14f)
                                        else theme.surfacePrimary.copy(alpha = 0.58f)
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) theme.primaryAccent else theme.borderSubtle,
                                        theme.tileShape
                                    )
                                    .clickable { onSelectLanguage(mode) }
                                    .testTag("settings_lang_${mode.code.lowercase()}")
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = mode.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) theme.primaryAccent else theme.textPrimary
                                    )
                                    Text(
                                        text = "Locale: ${mode.speechLocaleTag}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = theme.textMuted
                                    )
                                }
                                if (selected) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = theme.primaryAccent)
                                }
                            }
                        }
                    }
                }

                // Voice Input Recognition Engine
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Voice Input Engine",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = theme.textPrimary
                    )
                }
                KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VoiceInputEngine.entries.forEach { engine ->
                            val selected = engine == prefs.voiceInputEngine
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(theme.tileShape)
                                    .background(
                                        if (selected) theme.primaryAccent.copy(alpha = 0.14f)
                                        else theme.surfacePrimary.copy(alpha = 0.58f)
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) theme.primaryAccent else theme.borderSubtle,
                                        theme.tileShape
                                    )
                                    .clickable { onSelectVoiceEngine(engine) }
                                    .testTag("settings_engine_${engine.code.lowercase()}")
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = engine.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) theme.primaryAccent else theme.textPrimary
                                    )
                                    Text(
                                        text = engine.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = theme.textMuted
                                    )
                                }
                                if (selected) {
                                    Spacer(Modifier.width(8.dp))
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = theme.primaryAccent)
                                }
                            }
                        }
                    }
                }

                // Phase 9: Assistant Behaviour & Quiet Hours
                AssistantBehaviourCard(
                    uiState = uiState,
                    onToggleContinuousVoice = onToggleContinuousVoice,
                    onToggleAlwaysActiveGreeting = onToggleAlwaysActiveGreeting,
                    onToggleQuietHours = onToggleQuietHours,
                    onAdjustQuietStartHour = onAdjustQuietStartHour,
                    onAdjustQuietEndHour = onAdjustQuietEndHour
                )

                // Phase 9: Strictly Opt-In Daily Reminders
                OptInRemindersCard(
                    uiState = uiState,
                    onToggleOptInReminders = onToggleOptInReminders,
                    onAdjustReminderHour = onAdjustReminderHour,
                    onAdjustReminderMinute = onAdjustReminderMinute,
                    onSaveReminderLabel = onSaveReminderLabel,
                    onDismissTodayReminder = onDismissTodayReminder
                )

                // Phase 9: Permission Management Shortcut
                if (onOpenPermissions != null) {
                    PermissionsShortcutCard(
                        uiState = uiState,
                        onOpenPermissions = onOpenPermissions
                    )
                }
            }
        }
    }
}
