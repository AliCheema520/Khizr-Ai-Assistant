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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.model.VoiceInputEngine
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
import com.example.ui.theme.BrightGold
import com.example.ui.theme.BrushedSilver
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.GoldBorderBright
import com.example.ui.theme.IceCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.SilverChrome
import com.example.ui.theme.SolarOrange
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TelemetrySlate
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
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            KhizrTopBar(
                title = stringResource(R.string.settings_title),
                subtitle = "Voice profile, speed, pitch, response style & languages",
                onBack = onBackToVoice
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Assistant Voice Card matching Reference Image 1 Voice Settings
                Text(
                    text = stringResource(R.string.settings_section_voice),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = SilverChrome
                )
                KhizrGlassCard(
                    highlighted = true,
                    accentGold = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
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
                                    .background(SolarOrange.copy(alpha = 0.2f))
                                    .border(1.5.dp, GoldBorderBright, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = BrightGold
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Algenib (Male)",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = FrostWhite
                                )
                                Text(
                                    text = "Deep • Cinematic • Natural (${uiState.activeVoiceName})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrushedSilver
                                )
                            }
                            IconButton(
                                onClick = { if (isVoiceBusy) onStopVoice() else onTestVoice() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(ElectricCyan)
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
                                        imageVector = if (isVoiceBusy) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = stringResource(
                                            if (isVoiceBusy) R.string.settings_stop_voice
                                            else R.string.settings_test_voice
                                        ),
                                        tint = ObsidianVoid
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = CyanBorderSubtle)

                        // Voice Speed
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
                                    text = String.format(Locale.US, "%.1fx", sliderRate),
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

                        // Voice Pitch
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
                                    text = when {
                                        sliderPitch < 0.80f -> String.format(Locale.US, "Deep (%.2fx)", sliderPitch)
                                        sliderPitch > 1.05f -> String.format(Locale.US, "Bright (%.2fx)", sliderPitch)
                                        else -> String.format(Locale.US, "Normal (%.2fx)", sliderPitch)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BrightGold
                                )
                            }
                            Slider(
                                value = sliderPitch,
                                onValueChange = { sliderPitch = it },
                                onValueChangeFinished = { onVoicePitchChange(sliderPitch) },
                                valueRange = 0.55f..1.20f,
                                colors = SliderDefaults.colors(
                                    thumbColor = BrightGold,
                                    activeTrackColor = ElectricCyan,
                                    inactiveTrackColor = TacticalNavy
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
                                    color = FrostWhite
                                )
                                Text(
                                    text = stringResource(R.string.settings_auto_speak_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TelemetrySlate
                                )
                            }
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
                    }
                }

                // Response Style Radio Selection matching Reference Image 1
                Text(
                    text = stringResource(R.string.settings_section_style),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = SilverChrome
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
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) PulseEmerald.copy(alpha = 0.12f)
                                        else DeepNavy.copy(alpha = 0.55f)
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) PulseEmerald else CyanBorderSubtle,
                                        RoundedCornerShape(12.dp)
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
                                        color = if (selected) FrostWhite else SilverChrome
                                    )
                                    Text(
                                        text = style.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TelemetrySlate
                                    )
                                }
                                Icon(
                                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = style.displayName,
                                    tint = if (selected) PulseEmerald else TelemetrySlate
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
                    Icon(Icons.Rounded.Translate, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.settings_section_language),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = SilverChrome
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
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) ElectricCyan.copy(alpha = 0.14f)
                                        else DeepNavy.copy(alpha = 0.55f)
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) ElectricCyan else CyanBorderSubtle,
                                        RoundedCornerShape(12.dp)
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
                                        color = if (selected) IceCyan else FrostWhite
                                    )
                                    Text(
                                        text = "Locale: ${mode.speechLocaleTag}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TelemetrySlate
                                    )
                                }
                                if (selected) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = ElectricCyan)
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
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = BrightGold, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Voice Input Engine",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = SilverChrome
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
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) ElectricCyan.copy(alpha = 0.14f)
                                        else DeepNavy.copy(alpha = 0.55f)
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) ElectricCyan else CyanBorderSubtle,
                                        RoundedCornerShape(12.dp)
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
                                        color = if (selected) IceCyan else FrostWhite
                                    )
                                    Text(
                                        text = engine.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TelemetrySlate
                                    )
                                }
                                if (selected) {
                                    Spacer(Modifier.width(8.dp))
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = ElectricCyan)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
