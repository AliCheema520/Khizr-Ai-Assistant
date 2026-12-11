package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.BuilderTargetType
import com.example.model.KhizrDefaults
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ArcBlue
import com.example.ui.theme.BrightGold
import com.example.ui.theme.BrushedSilver
import com.example.ui.theme.CyanBorderBright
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

@Composable
fun BuilderStudioScreen(
    uiState: KhizrUiState,
    onSelectTarget: (BuilderTargetType) -> Unit,
    onPromptChange: (String) -> Unit,
    onGenerate: (BuilderTargetType, String) -> Unit,
    onStopGenerating: () -> Unit,
    onClearProject: () -> Unit,
    onSaveToNotes: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val builder = uiState.builderState
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var showPreviewTab by remember { mutableStateOf(builder.targetType.supportsLivePreview) }
    var fullscreenPreview by remember { mutableStateOf(false) }
    var webReloadNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(builder.targetType) {
        showPreviewTab = builder.targetType.supportsLivePreview
    }
    LaunchedEffect(builder.isGenerating, builder.generatedCode.isNotEmpty(), builder.targetType) {
        if (!builder.isGenerating && builder.generatedCode.isNotEmpty() && builder.targetType.supportsLivePreview) {
            showPreviewTab = true
            webReloadNonce++
        } else if (!builder.targetType.supportsLivePreview) {
            showPreviewTab = false
        }
    }

    if (fullscreenPreview && builder.targetType.supportsLivePreview && builder.generatedCode.isNotBlank()) {
        Dialog(
            onDismissRequest = { fullscreenPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = ObsidianVoid,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DeepNavy)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = builder.generatedTitle.ifBlank { builder.targetType.displayName },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = SilverChrome,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Sandboxed Interactive Preview",
                                style = MaterialTheme.typography.labelSmall,
                                color = PulseEmerald
                            )
                        }
                        IconButton(onClick = { webReloadNonce++ }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reload preview", tint = ElectricCyan)
                        }
                        TextButton(onClick = { fullscreenPreview = false }) {
                            Text("Close", color = BrightGold)
                        }
                    }
                    SandboxedBuilderWebView(
                        html = builder.generatedCode,
                        reloadNonce = webReloadNonce,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }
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
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            KhizrTopBar(
                title = "App, Game & Web Studio",
                subtitle = "Generate interactive websites, HTML5 games & Compose code",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Target Type Selector Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BuilderTargetType.entries.forEach { target ->
                        val selected = builder.targetType == target
                        val accent = targetAccent(target)
                        KhizrGlassCard(
                            highlighted = selected,
                            accentGold = selected && target == BuilderTargetType.GAME,
                            cornerRadius = 16.dp,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectTarget(target) }
                                .testTag("builder_mode_${target.code.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = targetIcon(target),
                                    contentDescription = target.displayName,
                                    tint = if (selected) accent else BrushedSilver,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = target.displayName,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) FrostWhite else BrushedSilver,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = target.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Starter Templates + Prompt Composer
                KhizrGlassCard(
                    highlighted = true,
                    cornerRadius = 18.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = builder.targetType.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = IceCyan
                        )

                        val filteredTemplates = KhizrDefaults.builderTemplates.filter {
                            it.targetType == builder.targetType
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            filteredTemplates.forEachIndexed { idx, tpl ->
                                AssistChip(
                                    onClick = { onPromptChange(tpl.prompt) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = BrightGold,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(tpl.label, color = SilverChrome) },
                                    border = BorderStroke(1.dp, CyanBorderSubtle),
                                    colors = AssistChipDefaults.assistChipColors(containerColor = DeepNavy),
                                    modifier = Modifier.testTag("builder_template_${builder.targetType.code.lowercase()}_$idx")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = builder.prompt,
                            onValueChange = onPromptChange,
                            placeholder = {
                                Text(
                                    when (builder.targetType) {
                                        BuilderTargetType.WEBSITE -> "Describe the website you want (e.g., Restaurant landing page with menu & booking)…"
                                        BuilderTargetType.GAME -> "Describe your game (e.g., Flappy rocket game with score & obstacles)…"
                                        BuilderTargetType.ANDROID_APP -> "Describe your Android Jetpack Compose screen (e.g., Habit tracker with streaks)…"
                                    },
                                    color = TelemetrySlate
                                )
                            },
                            minLines = 3,
                            maxLines = 5,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = FrostWhite),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = CyanBorderSubtle,
                                focusedContainerColor = ObsidianVoid.copy(alpha = 0.65f),
                                unfocusedContainerColor = ObsidianVoid.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("builder_prompt_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (builder.isGenerating) {
                                        onStopGenerating()
                                    } else {
                                        onGenerate(builder.targetType, builder.prompt)
                                    }
                                },
                                enabled = builder.isGenerating || builder.prompt.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (builder.isGenerating) AlertCoral else ElectricCyan,
                                    contentColor = ObsidianVoid
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("builder_generate_button")
                            ) {
                                if (builder.isGenerating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = ObsidianVoid,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Stop")
                                } else {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Build ${builder.targetType.displayName}")
                                }
                            }
                            if (builder.generatedCode.isNotEmpty() && !builder.isGenerating) {
                                OutlinedButton(
                                    onClick = onClearProject,
                                    border = BorderStroke(1.dp, CyanBorderSubtle)
                                ) {
                                    Text("Clear", color = BrushedSilver)
                                }
                            }
                        }

                        if (!builder.error.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = builder.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FrostWhite,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }

                // Live Preview & Source Output Area
                if (builder.generatedCode.isNotEmpty() || builder.isGenerating) {
                    KhizrGlassCard(
                        highlighted = true,
                        accentGold = showPreviewTab,
                        cornerRadius = 18.dp,
                        modifier = Modifier.fillMaxWidth()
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
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (builder.isGenerating) "Building code live…" else "Generated Output",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (builder.isGenerating) BrightGold else PulseEmerald
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (builder.targetType.supportsLivePreview) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (showPreviewTab) ElectricCyan else TacticalNavy,
                                            border = BorderStroke(1.dp, CyanBorderSubtle),
                                            modifier = Modifier
                                                .clickable {
                                                    showPreviewTab = true
                                                    webReloadNonce++
                                                }
                                                .testTag("builder_tab_preview")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.PlayArrow,
                                                    contentDescription = null,
                                                    tint = if (showPreviewTab) ObsidianVoid else IceCyan,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "Live",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = if (showPreviewTab) ObsidianVoid else IceCyan
                                                )
                                            }
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (!showPreviewTab) ElectricCyan else TacticalNavy,
                                        border = BorderStroke(1.dp, CyanBorderSubtle),
                                        modifier = Modifier
                                            .clickable { showPreviewTab = false }
                                            .testTag("builder_tab_code")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Code,
                                                contentDescription = null,
                                                tint = if (!showPreviewTab) ObsidianVoid else IceCyan,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Code",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (!showPreviewTab) ObsidianVoid else IceCyan
                                            )
                                        }
                                    }
                                }
                            }

                            if (!builder.targetType.supportsLivePreview) {
                                Text(
                                    text = "Android Kotlin / Jetpack Compose code is generated cleanly for export to Android Studio (Play Protect safe: KHIZR never runs dynamic native APK/DEX code).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BrushedSilver
                                )
                            }

                            if (showPreviewTab && builder.targetType.supportsLivePreview) {
                                if (builder.isGenerating) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(220.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(ObsidianVoid)
                                            .border(1.dp, CyanBorderSubtle, RoundedCornerShape(14.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            CircularProgressIndicator(color = BrightGold)
                                            Text(
                                                text = "Writing ${builder.targetType.displayName}… Live preview unlocks when finished",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = BrightGold
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = { webReloadNonce++ }) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Reload", color = ElectricCyan)
                                        }
                                        TextButton(onClick = { fullscreenPreview = true }) {
                                            Icon(Icons.Rounded.Fullscreen, contentDescription = null, tint = BrightGold, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Fullscreen", color = BrightGold)
                                        }
                                    }
                                    SandboxedBuilderWebView(
                                        html = builder.generatedCode,
                                        reloadNonce = webReloadNonce,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 380.dp, max = 500.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .border(1.dp, GoldBorderBright, RoundedCornerShape(14.dp))
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 180.dp, max = 380.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ObsidianVoid)
                                        .border(1.dp, CyanBorderBright.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                        .verticalScroll(rememberScrollState())
                                        .horizontalScroll(rememberScrollState())
                                        .padding(12.dp)
                                ) {
                                    SelectionContainer {
                                        Text(
                                            text = builder.generatedCode.ifBlank { "// Generating…" },
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = FontFamily.Monospace
                                            ),
                                            color = IceCyan
                                        )
                                    }
                                }
                            }

                            if (!builder.isGenerating && builder.generatedCode.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(builder.generatedCode))
                                            Toast.makeText(context, "Code copied to clipboard", Toast.LENGTH_SHORT).show()
                                        },
                                        border = BorderStroke(1.dp, CyanBorderSubtle),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("builder_copy_button")
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = IceCyan, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Copy", color = IceCyan)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, builder.generatedTitle.ifBlank { builder.targetType.displayName })
                                                putExtra(Intent.EXTRA_TEXT, builder.generatedCode)
                                            }
                                            context.startActivity(Intent.createChooser(sendIntent, "Export ${builder.targetType.displayName} Code"))
                                        },
                                        border = BorderStroke(1.dp, CyanBorderSubtle),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("builder_share_button")
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, tint = BrightGold, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Share", color = BrightGold)
                                    }
                                    OutlinedButton(
                                        onClick = onSaveToNotes,
                                        border = BorderStroke(1.dp, PulseEmerald.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("builder_save_note_button")
                                    ) {
                                        Icon(Icons.Rounded.EditNote, contentDescription = null, tint = PulseEmerald, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Save", color = PulseEmerald)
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SandboxedBuilderWebView(
    html: String,
    reloadNonce: Int,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(android.graphics.Color.parseColor("#080E1A"))
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    @Suppress("DEPRECATION")
                    allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    allowUniversalAccessFromFileURLs = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val url = request?.url?.toString().orEmpty()
                        return !url.startsWith("https://khizr.local")
                    }
                }
            }
        },
        update = { webView ->
            val tagKey = "${html.hashCode()}_$reloadNonce"
            if (webView.tag != tagKey) {
                webView.tag = tagKey
                webView.loadDataWithBaseURL(
                    "https://khizr.local/",
                    html,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        },
        modifier = modifier
    )
}

private fun targetIcon(target: BuilderTargetType): ImageVector = when (target) {
    BuilderTargetType.WEBSITE -> Icons.Rounded.Language
    BuilderTargetType.GAME -> Icons.Rounded.SportsEsports
    BuilderTargetType.ANDROID_APP -> Icons.Rounded.Android
}

private fun targetAccent(target: BuilderTargetType): Color = when (target) {
    BuilderTargetType.WEBSITE -> ElectricCyan
    BuilderTargetType.GAME -> BrightGold
    BuilderTargetType.ANDROID_APP -> PulseEmerald
}
