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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.IntegrationState
import com.example.model.KhizrDefaults
import com.example.model.LanguageMode
import com.example.model.SystemModuleInfo
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.AmberTelemetry
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.IceCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TelemetrySlate
import java.util.Locale

@Composable
fun SettingsScreen(
    uiState: KhizrUiState,
    onSelectLanguage: (LanguageMode) -> Unit,
    onSelectVoiceEngine: (com.example.model.VoiceInputEngine) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onVoicePitchChange: (Float) -> Unit,
    onVoiceRateChange: (Float) -> Unit,
    onTestVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onBackToVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackToVoice)

    val prefs = uiState.preferences
    var sliderPitch by remember(prefs.voicePitch) { mutableFloatStateOf(prefs.voicePitch) }
    var sliderRate by remember(prefs.voiceRate) { mutableFloatStateOf(prefs.voiceRate) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = IceCyan
                )
                Text(
                    text = "Voice calibration, language matrix & module diagnostics",
                    style = MaterialTheme.typography.labelSmall,
                    color = TelemetrySlate
                )
            }

            // 1. Language Matrix
            SettingsSectionHeader(
                icon = Icons.Rounded.Translate,
                title = stringResource(R.string.settings_section_language)
            )
            KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LanguageMode.entries.forEach { mode ->
                        val selected = mode == prefs.languageMode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) ElectricCyan.copy(alpha = 0.14f)
                                    else DeepNavy.copy(alpha = 0.55f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) ElectricCyan else CyanBorderSubtle,
                                    shape = RoundedCornerShape(12.dp)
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
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (selected) IceCyan else FrostWhite
                                )
                                Text(
                                    text = "Speech locale: ${mode.speechLocaleTag}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TelemetrySlate
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 1b. Voice Recognition Engine
            SettingsSectionHeader(
                icon = Icons.Rounded.GraphicEq,
                title = "Voice Detection Engine"
            )
            KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.example.model.VoiceInputEngine.entries.forEach { engine ->
                        val selected = engine == prefs.voiceInputEngine
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) ElectricCyan.copy(alpha = 0.14f)
                                    else DeepNavy.copy(alpha = 0.55f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) ElectricCyan else CyanBorderSubtle,
                                    shape = RoundedCornerShape(12.dp)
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
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (selected) IceCyan else FrostWhite
                                )
                                Text(
                                    text = engine.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TelemetrySlate
                                )
                            }
                            if (selected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 2. Cinematic Deep Male Voice Engine
            SettingsSectionHeader(
                icon = Icons.Rounded.RecordVoiceOver,
                title = stringResource(R.string.settings_section_voice)
            )
            KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_auto_speak),
                                style = MaterialTheme.typography.titleMedium,
                                color = FrostWhite
                            )
                            Text(
                                text = stringResource(R.string.settings_auto_speak_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = TelemetrySlate
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = prefs.autoSpeak,
                            onCheckedChange = onToggleAutoSpeak,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ObsidianVoid,
                                checkedTrackColor = ElectricCyan,
                                uncheckedThumbColor = TelemetrySlate,
                                uncheckedTrackColor = TacticalNavy
                            ),
                            modifier = Modifier.testTag("auto_speak_switch")
                        )
                    }

                    HorizontalDivider(color = CyanBorderSubtle)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Active Voice Profile",
                            style = MaterialTheme.typography.bodySmall,
                            color = TelemetrySlate
                        )
                        Text(
                            text = uiState.activeVoiceName,
                            style = MaterialTheme.typography.labelMedium,
                            color = IceCyan
                        )
                    }

                    // Pitch Control (lower = deeper cinematic male tone)
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.settings_voice_pitch),
                                style = MaterialTheme.typography.bodyMedium,
                                color = FrostWhite
                            )
                            Text(
                                text = String.format(Locale.US, "%.2fx", sliderPitch),
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan
                            )
                        }
                        Slider(
                            value = sliderPitch,
                            onValueChange = { sliderPitch = it },
                            onValueChangeFinished = { onVoicePitchChange(sliderPitch) },
                            valueRange = 0.55f..1.20f,
                            colors = SliderDefaults.colors(
                                thumbColor = IceCyan,
                                activeTrackColor = ElectricCyan,
                                inactiveTrackColor = TacticalNavy
                            ),
                            modifier = Modifier.testTag("voice_pitch_slider")
                        )
                    }

                    // Rate Control
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.settings_voice_rate),
                                style = MaterialTheme.typography.bodyMedium,
                                color = FrostWhite
                            )
                            Text(
                                text = String.format(Locale.US, "%.2fx", sliderRate),
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan
                            )
                        }
                        Slider(
                            value = sliderRate,
                            onValueChange = { sliderRate = it },
                            onValueChangeFinished = { onVoiceRateChange(sliderRate) },
                            valueRange = 0.70f..1.30f,
                            colors = SliderDefaults.colors(
                                thumbColor = IceCyan,
                                activeTrackColor = ElectricCyan,
                                inactiveTrackColor = TacticalNavy
                            ),
                            modifier = Modifier.testTag("voice_rate_slider")
                        )
                    }

                    val isVoiceBusy = uiState.isSpeaking || uiState.isPreparingSpeech
                    Button(
                        onClick = { if (isVoiceBusy) onStopVoice() else onTestVoice() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = ObsidianVoid
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_voice_button")
                    ) {
                        if (uiState.isPreparingSpeech) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = ObsidianVoid,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = if (uiState.isSpeaking) Icons.Rounded.Stop else Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (isVoiceBusy) R.string.settings_stop_voice
                                else R.string.settings_test_voice
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // 3. Permissions & Hardware
            SettingsSectionHeader(
                icon = Icons.Rounded.Mic,
                title = stringResource(R.string.settings_section_permissions)
            )
            KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Microphone (RECORD_AUDIO)",
                                style = MaterialTheme.typography.titleMedium,
                                color = FrostWhite
                            )
                            Text(
                                text = if (uiState.isSpeechAvailable) {
                                    "Direct AudioRecord ready • SpeechRecognizer detected"
                                } else {
                                    "Direct AudioRecord ready (Neural Audio active)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TelemetrySlate
                            )
                        }

                        val permColor = if (uiState.hasMicPermission) PulseEmerald else AlertCoral
                        Surface(
                            color = permColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, permColor.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (uiState.hasMicPermission) R.string.mic_permission_granted_label
                                    else R.string.mic_permission_denied_label
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = permColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!uiState.hasMicPermission) {
                            Button(
                                onClick = onRequestMicPermission,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = ObsidianVoid
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_grant_mic_button")
                            ) {
                                Text(stringResource(R.string.mic_permission_grant))
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenAppSettings,
                            border = BorderStroke(1.dp, CyanBorderSubtle),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_open_android_settings_button")
                        ) {
                            Text(
                                text = stringResource(R.string.mic_permission_settings),
                                color = IceCyan
                            )
                        }
                    }
                }
            }

            // 4. Module & API Integration Status Roadmap
            SettingsSectionHeader(
                icon = Icons.Rounded.Tune,
                title = stringResource(R.string.settings_section_integrations)
            )
            KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KhizrDefaults.systemModules.forEachIndexed { index, module ->
                        SystemModuleRow(module = module)
                        if (index < KhizrDefaults.systemModules.lastIndex) {
                            HorizontalDivider(color = CyanBorderSubtle.copy(alpha = 0.5f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SettingsSectionHeader(
    icon: ImageVector,
    title: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(ElectricCyan.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = title.uppercase(Locale.ROOT),
            style = MaterialTheme.typography.titleSmall,
            color = IceCyan
        )
    }
}

@Composable
private fun SystemModuleRow(module: SystemModuleInfo) {
    val badgeColor = when (module.state) {
        IntegrationState.ACTIVE -> PulseEmerald
        IntegrationState.ON_DEVICE -> ElectricCyan
        IntegrationState.READY_FOR_API -> AmberTelemetry
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = module.title,
                style = MaterialTheme.typography.titleMedium,
                color = FrostWhite
            )
            Text(
                text = module.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TelemetrySlate
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Surface(
            color = badgeColor.copy(alpha = 0.15f),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = module.badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
