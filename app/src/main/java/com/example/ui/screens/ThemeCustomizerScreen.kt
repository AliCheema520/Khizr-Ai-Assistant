package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AssistantStatus
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrHorizontalWaveform
import com.example.ui.components.KhizrTopBar
import com.example.ui.components.KhizrVoiceCore
import com.example.ui.theme.AccentOverride
import com.example.ui.theme.ChatBubbleStyle
import com.example.ui.theme.InterfaceDensity
import com.example.ui.theme.KhizrThemeCatalog
import com.example.ui.theme.KhizrThemeCustomization
import com.example.ui.theme.KhizrThemeId
import com.example.ui.theme.KhizrThemeSpec
import com.example.ui.theme.LocalKhizrTheme
import com.example.ui.theme.VisualizerStyle
import com.example.ui.theme.WallpaperOverride
import kotlin.math.roundToInt

@Composable
fun ThemeCustomizerScreen(
    uiState: KhizrUiState,
    onPreviewCustomization: (KhizrThemeCustomization) -> Unit,
    onCancelPreview: () -> Unit,
    onApplyCustomization: (KhizrThemeCustomization) -> Unit,
    onResetToDefaults: () -> Unit,
    onRefreshEntitlement: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        if (uiState.isPreviewingTheme) onCancelPreview() else onBack()
    }

    val theme = LocalKhizrTheme.current
    val draft = uiState.effectiveThemeCustomization
    val saved = uiState.preferences.themeCustomization
    val entitlement = uiState.entitlementState
    val isDraftUnlocked = entitlement.isThemeUnlocked(draft.themeId)
    val selectedBaseSpec = KhizrThemeCatalog.resolveSpec(draft)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(theme.sectionGap)
        ) {
            KhizrTopBar(
                title = "Theme Studio",
                subtitle = "9 distinct architectures • Live preview & customization",
                onBack = {
                    if (uiState.isPreviewingTheme) onCancelPreview() else onBack()
                },
                trailingContent = {
                    IconButton(
                        onClick = onRefreshEntitlement,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(theme.tileShape)
                            .background(theme.surfaceContainer)
                            .border(1.dp, theme.borderSubtle, theme.tileShape)
                            .testTag("theme_refresh_entitlement_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh server entitlement",
                            tint = theme.primaryAccent
                        )
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(theme.sectionGap)
            ) {
                // Server Entitlement Status Card (no fake purchases)
                KhizrGlassCard(
                    highlighted = true,
                    accentGold = entitlement.premiumThemesUnlocked,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(theme.cardPad),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (entitlement.premiumThemesUnlocked) Icons.Rounded.AutoAwesome else Icons.Rounded.Palette,
                                    contentDescription = null,
                                    tint = theme.secondaryAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Account Tier: ${entitlement.tier}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = theme.textPrimary
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = (if (entitlement.premiumThemesUnlocked) theme.successColor else theme.secondaryAccent).copy(alpha = 0.16f),
                                border = BorderStroke(
                                    1.dp,
                                    (if (entitlement.premiumThemesUnlocked) theme.successColor else theme.secondaryAccent).copy(alpha = 0.55f)
                                )
                            ) {
                                Text(
                                    text = when {
                                        entitlement.isOwner -> "OWNER ACCESS"
                                        entitlement.premiumThemesUnlocked -> "ALL 9 UNLOCKED"
                                        entitlement.isExpired -> "EXPIRED"
                                        else -> "3 FREE + PREVIEW"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        entitlement.isOwner || entitlement.premiumThemesUnlocked -> theme.successColor
                                        entitlement.isExpired -> theme.errorColor
                                        else -> theme.secondaryAccent
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = when {
                                entitlement.isOwner -> {
                                    "Permanent owner license verified via Firebase server entitlements. All 9 themes are unlocked with no subscription required."
                                }
                                entitlement.premiumThemesUnlocked -> {
                                    "Verified via Firebase server entitlements. All 3 Free and 6 Premium themes can be applied & synced across devices."
                                }
                                entitlement.isExpired -> {
                                    "Your previous premium subscription is expired or inactive. Free themes remain unlocked; renew to apply Premium themes again."
                                }
                                else -> {
                                    "Free themes apply immediately. All 6 Premium themes support live interactive preview here; saving a Premium theme requires a verified server entitlement."
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.textSecondary
                        )
                    }
                }

                // Live Preview Stage showing active core + waveform + typography
                KhizrGlassCard(
                    highlighted = uiState.isPreviewingTheme,
                    accentGold = !isDraftUnlocked,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("theme_live_stage_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(theme.cardPad),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uiState.isPreviewingTheme) {
                                        "Live Preview: ${selectedBaseSpec.displayName}"
                                    } else {
                                        "Active Theme: ${selectedBaseSpec.displayName}"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = theme.textPrimary
                                )
                                Text(
                                    text = "${selectedBaseSpec.coreStyle.name} • ${selectedBaseSpec.layoutMode.name}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = theme.primaryAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (uiState.isPreviewingTheme) {
                                TextButton(
                                    onClick = onCancelPreview,
                                    modifier = Modifier.testTag("theme_cancel_preview_button")
                                ) {
                                    Text("Cancel Preview", color = theme.errorColor)
                                }
                            }
                        }

                        KhizrVoiceCore(
                            status = AssistantStatus.STANDBY,
                            rmsLevel = 0.45f,
                            onMicClick = {},
                            minSize = 136.dp,
                            maxSize = 148.dp,
                            buttonSize = 58.dp
                        )

                        KhizrHorizontalWaveform(
                            active = true,
                            rmsLevel = 0.52f,
                            barHeight = 24.dp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onApplyCustomization(draft) },
                                enabled = isDraftUnlocked,
                                shape = theme.buttonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = theme.primaryAccent,
                                    contentColor = theme.onPrimaryAccent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("theme_apply_button")
                            ) {
                                Text(
                                    text = if (isDraftUnlocked) {
                                        if (draft == saved) "Applied" else "Apply & Sync"
                                    } else {
                                        "Premium Locked"
                                    }
                                )
                            }

                            OutlinedButton(
                                onClick = onResetToDefaults,
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, theme.borderSubtle),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("theme_reset_button")
                            ) {
                                Icon(
                                    Icons.Rounded.RestartAlt,
                                    contentDescription = null,
                                    tint = theme.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Reset", color = theme.textSecondary)
                            }
                        }
                    }
                }

                // Free Themes (3)
                SectionHeading(
                    title = "Free Themes (3)",
                    subtitle = "Available immediately for all accounts",
                    theme = theme
                )
                KhizrThemeId.freeThemes.forEach { themeId ->
                    ThemeGalleryCard(
                        spec = KhizrThemeCatalog.baseSpecFor(themeId, draft.preferLightSurface),
                        isSelected = draft.themeId == themeId,
                        isApplied = saved.themeId == themeId,
                        unlocked = true,
                        onPreview = {
                            onPreviewCustomization(
                                draft.copy(
                                    themeId = themeId,
                                    accentOverride = AccentOverride.THEME_DEFAULT,
                                    wallpaperOverride = WallpaperOverride.THEME_DEFAULT,
                                    bubbleStyleOverride = null,
                                    visualizerStyleOverride = null,
                                    preferLightSurface = draft.preferLightSurface && themeId.supportsLightMode
                                )
                            )
                        },
                        onApply = {
                            onApplyCustomization(
                                draft.copy(
                                    themeId = themeId,
                                    accentOverride = AccentOverride.THEME_DEFAULT,
                                    wallpaperOverride = WallpaperOverride.THEME_DEFAULT,
                                    bubbleStyleOverride = null,
                                    visualizerStyleOverride = null,
                                    preferLightSurface = draft.preferLightSurface && themeId.supportsLightMode
                                )
                            )
                        }
                    )
                }

                // Premium Themes (6)
                SectionHeading(
                    title = "Premium Themes (6)",
                    subtitle = "Preview live anytime • Unlock verified server-side",
                    theme = theme
                )
                KhizrThemeId.premiumThemes.forEach { themeId ->
                    val unlocked = entitlement.isThemeUnlocked(themeId)
                    ThemeGalleryCard(
                        spec = KhizrThemeCatalog.baseSpecFor(themeId, draft.preferLightSurface),
                        isSelected = draft.themeId == themeId,
                        isApplied = saved.themeId == themeId,
                        unlocked = unlocked,
                        onPreview = {
                            onPreviewCustomization(
                                draft.copy(
                                    themeId = themeId,
                                    accentOverride = AccentOverride.THEME_DEFAULT,
                                    wallpaperOverride = WallpaperOverride.THEME_DEFAULT,
                                    bubbleStyleOverride = null,
                                    visualizerStyleOverride = null,
                                    preferLightSurface = draft.preferLightSurface && themeId.supportsLightMode
                                )
                            )
                        },
                        onApply = {
                            onApplyCustomization(
                                draft.copy(
                                    themeId = themeId,
                                    accentOverride = AccentOverride.THEME_DEFAULT,
                                    wallpaperOverride = WallpaperOverride.THEME_DEFAULT,
                                    bubbleStyleOverride = null,
                                    visualizerStyleOverride = null,
                                    preferLightSurface = draft.preferLightSurface && themeId.supportsLightMode
                                )
                            )
                        }
                    )
                }

                // Granular Customization Panel
                SectionHeading(
                    title = "Customize Look & Ergonomics",
                    subtitle = "Tailor wallpaper, accent, bubbles, typography & motion",
                    theme = theme
                )
                KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(theme.cardPad),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Light/Dark Mode toggle (when theme supports light surface)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (draft.preferLightSurface && draft.themeId.supportsLightMode) {
                                        Icons.Rounded.LightMode
                                    } else {
                                        Icons.Rounded.DarkMode
                                    },
                                    contentDescription = null,
                                    tint = theme.secondaryAccent
                                )
                                Column {
                                    Text(
                                        text = "Light Surface Mode",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = theme.textPrimary
                                    )
                                    Text(
                                        text = if (draft.themeId.supportsLightMode) {
                                            "Supported on ${draft.themeId.displayName}"
                                        } else {
                                            "${draft.themeId.displayName} is crafted for dark mode"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = theme.textSecondary
                                    )
                                }
                            }
                            Switch(
                                checked = draft.preferLightSurface && draft.themeId.supportsLightMode,
                                enabled = draft.themeId.supportsLightMode,
                                onCheckedChange = { light ->
                                    onPreviewCustomization(draft.copy(preferLightSurface = light))
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = theme.onPrimaryAccent,
                                    checkedTrackColor = theme.primaryAccent
                                ),
                                modifier = Modifier.testTag("customizer_light_mode_switch")
                            )
                        }

                        // Reduced Motion toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Reduced Motion & Battery Saver",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = theme.textPrimary
                                )
                                Text(
                                    text = "Stops continuous orbital core & waveform motion",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textSecondary
                                )
                            }
                            Switch(
                                checked = draft.reducedMotion,
                                onCheckedChange = { reduced ->
                                    onPreviewCustomization(draft.copy(reducedMotion = reduced))
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = theme.onPrimaryAccent,
                                    checkedTrackColor = theme.primaryAccent
                                ),
                                modifier = Modifier.testTag("customizer_reduced_motion_switch")
                            )
                        }

                        // Accent Color Swatches
                        Text(
                            text = "Accent Color Override",
                            style = MaterialTheme.typography.labelLarge,
                            color = theme.textPrimary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AccentOverride.entries.forEach { accent ->
                                val selected = draft.accentOverride == accent
                                val swatchColor = accent.primaryColor ?: KhizrThemeCatalog.baseSpecFor(draft.themeId, draft.preferLightSurface).primaryAccent
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) swatchColor.copy(alpha = 0.20f) else theme.surfacePrimary,
                                    border = BorderStroke(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) swatchColor else theme.borderSubtle
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            onPreviewCustomization(draft.copy(accentOverride = accent))
                                        }
                                        .testTag("accent_chip_${accent.code.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(swatchColor)
                                        )
                                        Text(
                                            text = accent.displayName,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = theme.textPrimary
                                        )
                                    }
                                }
                            }
                        }

                        // Wallpaper selector
                        Text(
                            text = "Wallpaper Style",
                            style = MaterialTheme.typography.labelLarge,
                            color = theme.textPrimary
                        )
                        OptionChipStrip(
                            items = WallpaperOverride.entries,
                            selected = draft.wallpaperOverride,
                            labelFor = { it.displayName },
                            tagPrefix = "wallpaper",
                            theme = theme,
                            onSelect = { wp -> onPreviewCustomization(draft.copy(wallpaperOverride = wp)) }
                        )

                        // Chat Bubble Style selector
                        val activeBubble = draft.bubbleStyleOverride ?: selectedBaseSpec.bubbleStyle
                        Text(
                            text = "Chat Bubble Geometry",
                            style = MaterialTheme.typography.labelLarge,
                            color = theme.textPrimary
                        )
                        OptionChipStrip(
                            items = ChatBubbleStyle.entries,
                            selected = activeBubble,
                            labelFor = { it.displayName },
                            tagPrefix = "bubble",
                            theme = theme,
                            onSelect = { bubble -> onPreviewCustomization(draft.copy(bubbleStyleOverride = bubble)) }
                        )

                        // Visualizer Style selector
                        val activeVis = draft.visualizerStyleOverride ?: selectedBaseSpec.visualizerStyle
                        Text(
                            text = "Voice Visualizer Style",
                            style = MaterialTheme.typography.labelLarge,
                            color = theme.textPrimary
                        )
                        OptionChipStrip(
                            items = VisualizerStyle.entries,
                            selected = activeVis,
                            labelFor = { it.displayName },
                            tagPrefix = "visualizer",
                            theme = theme,
                            onSelect = { vis -> onPreviewCustomization(draft.copy(visualizerStyleOverride = vis)) }
                        )

                        // Font Size Scale
                        val pct = (draft.fontScale * 100f).roundToInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Typography Scale",
                                style = MaterialTheme.typography.labelLarge,
                                color = theme.textPrimary
                            )
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelMedium,
                                color = theme.primaryAccent
                            )
                        }
                        Slider(
                            value = draft.fontScale,
                            onValueChange = { scale ->
                                onPreviewCustomization(draft.copy(fontScale = scale.coerceIn(0.85f, 1.25f)))
                            },
                            valueRange = 0.85f..1.25f,
                            colors = SliderDefaults.colors(
                                thumbColor = theme.secondaryAccent,
                                activeTrackColor = theme.primaryAccent
                            ),
                            modifier = Modifier.testTag("customizer_font_scale_slider")
                        )

                        // Interface Density selector
                        Text(
                            text = "Interface Density",
                            style = MaterialTheme.typography.labelLarge,
                            color = theme.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            InterfaceDensity.entries.forEach { density ->
                                val selected = draft.density == density
                                Surface(
                                    shape = theme.buttonShape,
                                    color = if (selected) theme.primaryAccent.copy(alpha = 0.2f) else theme.surfacePrimary,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) theme.primaryAccent else theme.borderSubtle
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            onPreviewCustomization(draft.copy(density = density))
                                        }
                                        .testTag("density_${density.code.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(8.dp)) {
                                        Text(
                                            text = density.displayName,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) theme.primaryAccent else theme.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(
    title: String,
    subtitle: String,
    theme: KhizrThemeSpec
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = theme.textSecondary
        )
    }
}

@Composable
private fun ThemeGalleryCard(
    spec: KhizrThemeSpec,
    isSelected: Boolean,
    isApplied: Boolean,
    unlocked: Boolean,
    onPreview: () -> Unit,
    onApply: () -> Unit
) {
    val activeTheme = LocalKhizrTheme.current
    Surface(
        shape = spec.cardShape,
        color = spec.surfaceContainer,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) spec.primaryAccent else spec.borderSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPreview)
            .testTag("theme_card_${spec.themeId.code.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Signature Dual-Color Swatch Crest
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(spec.tileShape)
                        .background(spec.voidBackground)
                        .border(2.dp, spec.primaryAccent, spec.tileShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(spec.secondaryAccent)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = spec.displayName,
                            style = spec.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = spec.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = (if (spec.tier.code == "FREE") spec.successColor else spec.secondaryAccent).copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = when {
                                    isApplied -> "ACTIVE"
                                    !unlocked -> "LOCKED"
                                    else -> spec.tier.badgeLabel
                                },
                                style = spec.typography.labelSmall,
                                color = if (isApplied) spec.successColor else if (unlocked) spec.primaryAccent else spec.secondaryAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = spec.tagline,
                        style = spec.typography.bodySmall,
                        color = spec.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = when {
                        isApplied -> Icons.Rounded.CheckCircle
                        !unlocked -> Icons.Rounded.Lock
                        else -> Icons.Rounded.Visibility
                    },
                    contentDescription = spec.displayName,
                    tint = if (isApplied) spec.successColor else if (unlocked) spec.primaryAccent else spec.secondaryAccent
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPreview,
                    shape = spec.buttonShape,
                    border = BorderStroke(1.dp, spec.primaryAccent.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("theme_preview_${spec.themeId.code.lowercase()}")
                ) {
                    Text(
                        text = if (isSelected) "Previewing" else "Preview",
                        color = spec.primaryAccent
                    )
                }
                Button(
                    onClick = onApply,
                    enabled = unlocked,
                    shape = spec.buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = spec.primaryAccent,
                        contentColor = spec.onPrimaryAccent,
                        disabledContainerColor = spec.surfaceElevated.copy(alpha = 0.6f),
                        disabledContentColor = spec.textMuted
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("theme_apply_${spec.themeId.code.lowercase()}")
                ) {
                    Text(
                        text = when {
                            isApplied -> "Active"
                            unlocked -> "Apply"
                            else -> "Entitlement Needed"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (unlocked) spec.onPrimaryAccent else activeTheme.textMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun <T> OptionChipStrip(
    items: List<T>,
    selected: T,
    labelFor: (T) -> String,
    tagPrefix: String,
    theme: KhizrThemeSpec,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEachIndexed { idx, item ->
            val isSelected = item == selected
            Surface(
                shape = theme.buttonShape,
                color = if (isSelected) theme.primaryAccent.copy(alpha = 0.20f) else theme.surfacePrimary,
                border = BorderStroke(
                    1.dp,
                    if (isSelected) theme.primaryAccent else theme.borderSubtle
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable { onSelect(item) }
                    .testTag("${tagPrefix}_chip_$idx")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = labelFor(item),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) theme.primaryAccent else theme.textSecondary
                    )
                }
            }
        }
    }
}
