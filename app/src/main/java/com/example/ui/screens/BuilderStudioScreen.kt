package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import java.io.ByteArrayInputStream
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.toArgb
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
import com.example.builder.KhizrWebsiteProjectManager
import com.example.model.BuilderTargetType
import com.example.model.KhizrDefaults
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
import com.example.ui.theme.KhizrThemeSpec
import com.example.ui.theme.LocalKhizrTheme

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
    onToggleEditCode: (Boolean) -> Unit = {},
    onManualCodeChange: (String) -> Unit = {},
    onRevisionInstructionChange: (String) -> Unit = {},
    onApplyRevision: (String) -> Unit = {},
    onDebugFix: () -> Unit = {},
    onUndoRevision: () -> Unit = {},
    onRevalidate: () -> Unit = {},
    onRuntimeError: (String) -> Unit = {},
    onSelectProjectFile: (String) -> Unit = {},
    onAddProjectFile: (String) -> Unit = {},
    onDeleteProjectFile: (String) -> Unit = {},
    onAddBackendScaffold: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val theme = LocalKhizrTheme.current
    val builder = uiState.builderState
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var showPreviewTab by remember { mutableStateOf(builder.targetType.supportsLivePreview) }
    var fullscreenPreview by remember { mutableStateOf(false) }
    var webReloadNonce by remember { mutableIntStateOf(0) }
    var showAddFileDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("") }
    val previewHtml = if (builder.targetType == BuilderTargetType.WEBSITE && builder.previewHtmlOverride.isNotBlank()) {
        builder.previewHtmlOverride
    } else {
        builder.generatedCode
    }

    val exportBundleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val bundle = KhizrWebsiteProjectManager.exportProjectAsBundleText(
                    projectTitle = builder.generatedTitle,
                    files = builder.projectFiles
                )
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(bundle.toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open destination file.")
            }.onSuccess {
                Toast.makeText(context, "Exported website project bundle", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Bundle export failed: ${err.localizedMessage ?: "error"}", Toast.LENGTH_LONG).show()
            }
        }
    }

    if (showAddFileDialog) {
        AlertDialog(
            onDismissRequest = { showAddFileDialog = false },
            containerColor = theme.surfacePrimary,
            title = { Text("Add Website File", color = theme.textPrimary) },
            text = {
                OutlinedTextField(
                    value = newFileName,
                    onValueChange = { newFileName = it },
                    placeholder = { Text("e.g., about.html, extra.css, utils.js", color = theme.textMuted) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = theme.textPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("builder_new_file_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddProjectFile(newFileName)
                        newFileName = ""
                        showAddFileDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        newFileName = ""
                        showAddFileDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = theme.textSecondary)
                }
            }
        )
    }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(builder.generatedCode.toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open destination file.")
            }.onSuccess {
                Toast.makeText(context, "Exported HTML file successfully", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Export failed: ${err.localizedMessage ?: "error"}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val exportKotlinLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(builder.generatedCode.toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open destination file.")
            }.onSuccess {
                Toast.makeText(context, "Exported Kotlin Compose file successfully", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Export failed: ${err.localizedMessage ?: "error"}", Toast.LENGTH_LONG).show()
            }
        }
    }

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
                color = theme.voidBackground,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(theme.surfacePrimary)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = builder.generatedTitle.ifBlank { builder.targetType.displayName },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = theme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Sandboxed Interactive Preview",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.successColor
                            )
                        }
                        IconButton(
                            onClick = { webReloadNonce++ },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reload preview", tint = theme.primaryAccent)
                        }
                        TextButton(
                            onClick = { fullscreenPreview = false },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Close", color = theme.secondaryAccent)
                        }
                    }
                    SandboxedBuilderWebView(
                        html = previewHtml,
                        reloadNonce = webReloadNonce,
                        backgroundColorInt = theme.voidBackground.toArgb(),
                        onConsoleError = onRuntimeError,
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
            verticalArrangement = Arrangement.spacedBy(theme.sectionGap)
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
                verticalArrangement = Arrangement.spacedBy(theme.sectionGap)
            ) {
                // Target Type Selector Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BuilderTargetType.entries.forEach { target ->
                        val selected = builder.targetType == target
                        val accent = targetAccent(target, theme)
                        KhizrGlassCard(
                            highlighted = selected,
                            accentGold = selected && target == BuilderTargetType.GAME,
                            cornerRadius = theme.tileCornerRadius,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 84.dp)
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
                                    tint = if (selected) accent else theme.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = target.displayName,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) theme.textPrimary else theme.textSecondary,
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
                    cornerRadius = theme.cardCornerRadius,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(theme.cardPad),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = builder.targetType.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.primaryAccent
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
                                            tint = theme.secondaryAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(tpl.label, color = theme.textPrimary) },
                                    border = BorderStroke(1.dp, theme.borderSubtle),
                                    colors = AssistChipDefaults.assistChipColors(containerColor = theme.surfaceContainer),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("builder_template_${builder.targetType.code.lowercase()}_$idx")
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
                                    color = theme.textMuted
                                )
                            },
                            minLines = 3,
                            maxLines = 5,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = theme.textPrimary),
                            shape = theme.tileShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = theme.primaryAccent,
                                unfocusedBorderColor = theme.borderSubtle,
                                focusedContainerColor = theme.surfaceContainer.copy(alpha = 0.72f),
                                unfocusedContainerColor = theme.surfaceContainer.copy(alpha = 0.48f),
                                cursorColor = theme.primaryAccent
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
                                shape = theme.buttonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (builder.isGenerating) theme.errorColor else theme.primaryAccent,
                                    contentColor = if (builder.isGenerating) Color.White else theme.onPrimaryAccent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("builder_generate_button")
                            ) {
                                if (builder.isGenerating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = Color.White,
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
                                    shape = theme.buttonShape,
                                    border = BorderStroke(1.dp, theme.borderSubtle),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Clear", color = theme.textSecondary)
                                }
                            }
                        }

                        if (!builder.error.isNullOrBlank()) {
                            Surface(
                                color = theme.errorContainerColor,
                                shape = theme.tileShape,
                                border = BorderStroke(1.dp, theme.errorColor.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = builder.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textPrimary,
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
                        cornerRadius = theme.cardCornerRadius,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(theme.cardPad),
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
                                    color = if (builder.isGenerating) theme.secondaryAccent else theme.successColor,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (builder.targetType.supportsLivePreview) {
                                        Surface(
                                            shape = theme.buttonShape,
                                            color = if (showPreviewTab) theme.primaryAccent else theme.surfaceContainer,
                                            border = BorderStroke(1.dp, theme.borderSubtle),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .clickable {
                                                    showPreviewTab = true
                                                    webReloadNonce++
                                                }
                                                .testTag("builder_tab_preview")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.PlayArrow,
                                                    contentDescription = null,
                                                    tint = if (showPreviewTab) theme.onPrimaryAccent else theme.primaryAccent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "Live",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = if (showPreviewTab) theme.onPrimaryAccent else theme.primaryAccent
                                                )
                                            }
                                        }
                                    }
                                    Surface(
                                        shape = theme.buttonShape,
                                        color = if (!showPreviewTab) theme.primaryAccent else theme.surfaceContainer,
                                        border = BorderStroke(1.dp, theme.borderSubtle),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable { showPreviewTab = false }
                                            .testTag("builder_tab_code")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Code,
                                                contentDescription = null,
                                                tint = if (!showPreviewTab) theme.onPrimaryAccent else theme.primaryAccent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Code",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (!showPreviewTab) theme.onPrimaryAccent else theme.primaryAccent
                                            )
                                        }
                                    }
                                }
                            }

                            if (!builder.targetType.supportsLivePreview) {
                                Text(
                                    text = "Android Kotlin / Jetpack Compose code is generated cleanly for export to Android Studio (Play Protect safe: KHIZR never runs dynamic native APK/DEX code).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = theme.textSecondary
                                )
                            }

                            if (showPreviewTab && builder.targetType.supportsLivePreview) {
                                if (builder.isGenerating) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(220.dp)
                                            .clip(theme.tileShape)
                                            .background(theme.voidBackground)
                                            .border(1.dp, theme.borderSubtle, theme.tileShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            CircularProgressIndicator(color = theme.secondaryAccent)
                                            Text(
                                                text = "Writing ${builder.targetType.displayName}… Live preview unlocks when finished",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = theme.secondaryAccent
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(
                                            onClick = { webReloadNonce++ },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Reload", color = theme.primaryAccent)
                                        }
                                        TextButton(
                                            onClick = { fullscreenPreview = true },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Fullscreen, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Fullscreen", color = theme.secondaryAccent)
                                        }
                                    }
                                    SandboxedBuilderWebView(
                                        html = previewHtml,
                                        reloadNonce = webReloadNonce,
                                        backgroundColorInt = theme.voidBackground.toArgb(),
                                        onConsoleError = onRuntimeError,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 380.dp, max = 500.dp)
                                            .clip(theme.tileShape)
                                            .border(1.dp, theme.borderBright, theme.tileShape)
                                    )
                                }
                            } else {
                                if (!builder.isGenerating &&
                                    builder.targetType == BuilderTargetType.WEBSITE &&
                                    builder.projectFiles.isNotEmpty()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Rounded.FolderOpen,
                                            contentDescription = "Project files",
                                            tint = theme.secondaryAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        builder.projectFiles.forEach { file ->
                                            val isSelected = file.path == builder.selectedFilePath
                                            AssistChip(
                                                onClick = { onSelectProjectFile(file.path) },
                                                label = {
                                                    Text(
                                                        file.displayName,
                                                        color = if (isSelected) theme.onPrimaryAccent else theme.textPrimary
                                                    )
                                                },
                                                trailingIcon = if (!file.path.equals("index.html", ignoreCase = true)) {
                                                    {
                                                        IconButton(
                                                            onClick = { onDeleteProjectFile(file.path) },
                                                            modifier = Modifier.size(48.dp)
                                                        ) {
                                                            Icon(
                                                                Icons.Rounded.DeleteOutline,
                                                                contentDescription = "Delete ${file.displayName}",
                                                                tint = if (isSelected) theme.onPrimaryAccent else theme.errorColor,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }
                                                } else null,
                                                colors = AssistChipDefaults.assistChipColors(
                                                    containerColor = if (isSelected) theme.primaryAccent else theme.surfaceContainer
                                                ),
                                                border = BorderStroke(1.dp, if (isSelected) theme.primaryAccent else theme.borderSubtle),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("builder_file_chip_${file.displayName.replace('.', '_')}")
                                            )
                                        }
                                        if (!builder.includeBackendScaffold) {
                                            AssistChip(
                                                onClick = onAddBackendScaffold,
                                                leadingIcon = {
                                                    Icon(Icons.Rounded.Dns, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(16.dp))
                                                },
                                                label = { Text("+ Backend", color = theme.secondaryAccent) },
                                                border = BorderStroke(1.dp, theme.secondaryAccent.copy(alpha = 0.6f)),
                                                colors = AssistChipDefaults.assistChipColors(containerColor = theme.surfaceContainer),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("builder_add_backend_button")
                                            )
                                        }
                                        AssistChip(
                                            onClick = { showAddFileDialog = true },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.Add, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(16.dp))
                                            },
                                            label = { Text("+ File", color = theme.primaryAccent) },
                                            border = BorderStroke(1.dp, theme.borderSubtle),
                                            colors = AssistChipDefaults.assistChipColors(containerColor = theme.surfaceContainer),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("builder_add_file_button")
                                        )
                                    }
                                }
                                if (!builder.isGenerating) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = { onToggleEditCode(!builder.isEditingCode) },
                                            shape = theme.buttonShape,
                                            border = BorderStroke(1.dp, theme.primaryAccent.copy(alpha = 0.65f)),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("builder_edit_code_button")
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (builder.isEditingCode) "Done" else "Edit", color = theme.primaryAccent)
                                        }
                                        if (builder.revisionHistory.isNotEmpty()) {
                                            OutlinedButton(
                                                onClick = onUndoRevision,
                                                shape = theme.buttonShape,
                                                border = BorderStroke(1.dp, theme.secondaryAccent.copy(alpha = 0.65f)),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("builder_undo_button")
                                            ) {
                                                Icon(Icons.Rounded.Undo, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Undo", color = theme.secondaryAccent)
                                            }
                                        }
                                    }
                                }

                                if (builder.isEditingCode && !builder.isGenerating) {
                                    OutlinedTextField(
                                        value = builder.generatedCode,
                                        onValueChange = onManualCodeChange,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            color = theme.textPrimary
                                        ),
                                        minLines = 10,
                                        maxLines = 20,
                                        shape = theme.tileShape,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = theme.primaryAccent,
                                            unfocusedBorderColor = theme.borderBright.copy(alpha = 0.6f),
                                            focusedContainerColor = theme.voidBackground,
                                            unfocusedContainerColor = theme.voidBackground,
                                            cursorColor = theme.primaryAccent
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("builder_code_editor_input")
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 180.dp, max = 380.dp)
                                            .clip(theme.tileShape)
                                            .background(theme.voidBackground)
                                            .border(1.dp, theme.borderBright.copy(alpha = 0.55f), theme.tileShape)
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
                                                color = theme.primaryAccent
                                            )
                                        }
                                    }
                                }
                            }

                            if (!builder.isGenerating && builder.generatedCode.isNotBlank()) {
                                val hasIssues = builder.validationErrors.isNotEmpty() ||
                                    builder.validationWarnings.isNotEmpty() ||
                                    builder.runtimeConsoleErrors.isNotEmpty()
                                val statusColor = when {
                                    builder.validationErrors.isNotEmpty() || builder.runtimeConsoleErrors.isNotEmpty() -> theme.errorColor
                                    builder.validationWarnings.isNotEmpty() -> theme.warningColor
                                    else -> theme.successColor
                                }
                                Surface(
                                    color = theme.surfaceContainer.copy(alpha = 0.72f),
                                    shape = theme.tileShape,
                                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("builder_diagnostics_card")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (hasIssues) Icons.Rounded.Warning else Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = statusColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = builder.validationStatusLabel.ifBlank { "Ready to validate" },
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = statusColor
                                                )
                                                val metaParts = buildList {
                                                    if (builder.editModeLabel.isNotBlank()) add(builder.editModeLabel)
                                                    if (builder.lastBuildDurationMs > 0L) add("${"%.1f".format(builder.lastBuildDurationMs / 1000f)}s")
                                                    if (builder.runtimeConsoleErrors.isNotEmpty()) add("${builder.runtimeConsoleErrors.size} runtime error(s)")
                                                }
                                                if (metaParts.isNotEmpty()) {
                                                    Text(
                                                        text = metaParts.joinToString(" • "),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = theme.textMuted
                                                    )
                                                }
                                            }
                                        }

                                        builder.validationErrors.take(4).forEach { msg ->
                                            Text(msg, style = MaterialTheme.typography.labelSmall, color = theme.errorColor)
                                        }
                                        builder.runtimeConsoleErrors.take(3).forEach { msg ->
                                            Text("Runtime JS: $msg", style = MaterialTheme.typography.labelSmall, color = theme.errorColor)
                                        }
                                        builder.validationWarnings.take(4).forEach { msg ->
                                            Text(msg, style = MaterialTheme.typography.labelSmall, color = theme.warningColor)
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = onRevalidate,
                                                shape = theme.buttonShape,
                                                border = BorderStroke(1.dp, theme.borderSubtle),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("builder_validate_button")
                                            ) {
                                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Check Code", color = theme.primaryAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Button(
                                                onClick = onDebugFix,
                                                shape = theme.buttonShape,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = if (hasIssues) theme.warningColor else theme.secondaryAccent,
                                                    contentColor = theme.voidBackground
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("builder_debug_fix_button")
                                            ) {
                                                Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (hasIssues) "AI Fix Errors" else "AI Debug", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = builder.revisionInstruction,
                                        onValueChange = onRevisionInstructionChange,
                                        placeholder = {
                                            Text("Ask AI to edit or add a feature…", color = theme.textMuted, maxLines = 1)
                                        },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(color = theme.textPrimary),
                                        shape = theme.tileShape,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = theme.secondaryAccent,
                                            unfocusedBorderColor = theme.borderSubtle,
                                            focusedContainerColor = theme.surfaceContainer.copy(alpha = 0.72f),
                                            unfocusedContainerColor = theme.surfaceContainer.copy(alpha = 0.48f),
                                            cursorColor = theme.secondaryAccent
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("builder_revision_input")
                                    )
                                    Button(
                                        onClick = { onApplyRevision(builder.revisionInstruction) },
                                        enabled = builder.revisionInstruction.isNotBlank(),
                                        shape = theme.buttonShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = theme.secondaryAccent,
                                            contentColor = theme.voidBackground
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("builder_apply_edit_button")
                                    ) {
                                        Text("Apply Edit")
                                    }
                                }

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(builder.generatedCode))
                                                Toast.makeText(context, "Code copied to clipboard", Toast.LENGTH_SHORT).show()
                                            },
                                            shape = theme.buttonShape,
                                            border = BorderStroke(1.dp, theme.borderSubtle),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("builder_copy_button")
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Copy", color = theme.primaryAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                if (builder.targetType == BuilderTargetType.WEBSITE && builder.projectFiles.size > 1) {
                                                    val bundleName = "${builder.generatedTitle.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "khizr-website" }}-bundle.txt"
                                                    exportBundleLauncher.launch(bundleName)
                                                } else {
                                                    val suggestedName = if (builder.targetType == BuilderTargetType.WEBSITE && builder.selectedFilePath.isNotBlank()) {
                                                        builder.selectedFilePath.substringAfterLast('/')
                                                    } else {
                                                        suggestExportFileName(builder.generatedTitle, builder.targetType)
                                                    }
                                                    if (builder.targetType == BuilderTargetType.ANDROID_APP) {
                                                        exportKotlinLauncher.launch(suggestedName)
                                                    } else {
                                                        exportHtmlLauncher.launch(suggestedName)
                                                    }
                                                }
                                            },
                                            shape = theme.buttonShape,
                                            border = BorderStroke(1.dp, theme.primaryAccent.copy(alpha = 0.65f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("builder_export_file_button")
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                if (builder.targetType == BuilderTargetType.WEBSITE && builder.projectFiles.size > 1) "Export Bundle" else "Export File",
                                                color = theme.primaryAccent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    if (builder.targetType == BuilderTargetType.WEBSITE && builder.projectFiles.isNotEmpty()) {
                                        val readiness = remember(
                                            builder.projectFiles,
                                            builder.validationErrors,
                                            builder.runtimeConsoleErrors
                                        ) {
                                            KhizrWebsiteProjectManager.buildDeploymentReadiness(
                                                files = builder.projectFiles,
                                                validationErrors = builder.validationErrors,
                                                runtimeConsoleErrors = builder.runtimeConsoleErrors
                                            )
                                        }
                                        val readyColor = if (readiness.isReadyForExport) theme.successColor else theme.warningColor
                                        Surface(
                                            color = theme.surfaceContainer.copy(alpha = 0.65f),
                                            shape = theme.tileShape,
                                            border = BorderStroke(1.dp, readyColor.copy(alpha = 0.4f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("builder_deployment_readiness_card")
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "Deployment Readiness • ${readiness.summaryLabel}",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = readyColor
                                                )
                                                readiness.checks.forEach { chk ->
                                                    Text(
                                                        text = "${if (chk.passed) "✓" else "!"} ${chk.label}: ${chk.detail}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (chk.passed) theme.textSecondary else theme.warningColor
                                                    )
                                                }
                                                Text(
                                                    text = "Exports verified files only — publish manually to your authorized host (Firebase Hosting, Netlify, Vercel, or Node server).",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = theme.textMuted
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_SUBJECT, builder.generatedTitle.ifBlank { builder.targetType.displayName })
                                                    putExtra(Intent.EXTRA_TEXT, builder.generatedCode)
                                                }
                                                context.startActivity(Intent.createChooser(sendIntent, "Export ${builder.targetType.displayName} Code"))
                                            },
                                            shape = theme.buttonShape,
                                            border = BorderStroke(1.dp, theme.secondaryAccent.copy(alpha = 0.6f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("builder_share_button")
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Share", color = theme.secondaryAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        OutlinedButton(
                                            onClick = onSaveToNotes,
                                            shape = theme.buttonShape,
                                            border = BorderStroke(1.dp, theme.successColor.copy(alpha = 0.6f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("builder_save_note_button")
                                        ) {
                                            Icon(Icons.Rounded.EditNote, contentDescription = null, tint = theme.successColor, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Save Note", color = theme.successColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
}

private fun suggestExportFileName(rawTitle: String, targetType: BuilderTargetType): String {
    val sanitized = rawTitle
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')
        .take(36)
    return when (targetType) {
        BuilderTargetType.WEBSITE -> "${sanitized.ifBlank { "khizr-website" }}.html"
        BuilderTargetType.GAME -> "${sanitized.ifBlank { "khizr-game" }}.html"
        BuilderTargetType.ANDROID_APP -> {
            val pascal = rawTitle
                .replace(Regex("[^a-zA-Z0-9]+"), " ")
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }
                .joinToString("") { part ->
                    part.replaceFirstChar { c -> if (c.isLowerCase()) c.titlecase() else c.toString() }
                }
                .take(32)
            "${pascal.ifBlank { "KhizrGeneratedScreen" }}.kt"
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SandboxedBuilderWebView(
    html: String,
    reloadNonce: Int,
    backgroundColorInt: Int,
    onConsoleError: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { view ->
                runCatching {
                    view.stopLoading()
                    view.loadUrl("about:blank")
                    view.clearHistory()
                    view.removeAllViews()
                    view.destroy()
                }
            }
            webViewRef = null
        }
    }
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(backgroundColorInt)
                settings.apply {
                    javaScriptEnabled = true
                    javaScriptCanOpenWindowsAutomatically = false
                    domStorageEnabled = true
                    @Suppress("DEPRECATION")
                    databaseEnabled = false
                    @Suppress("DEPRECATION")
                    saveFormData = false
                    setGeolocationEnabled(false)
                    allowFileAccess = false
                    allowContentAccess = false
                    @Suppress("DEPRECATION")
                    allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    allowUniversalAccessFromFileURLs = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        safeBrowsingEnabled = true
                    }
                    useWideViewPort = true
                    loadWithOverviewMode = true
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                        if (consoleMessage?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                            val lineInfo = consoleMessage.lineNumber()
                            val msg = consoleMessage.message().orEmpty().take(180)
                            if (msg.isNotBlank()) {
                                val formatted = if (lineInfo > 0) "Line $lineInfo: $msg" else msg
                                onConsoleError(formatted)
                            }
                        }
                        return super.onConsoleMessage(consoleMessage)
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val url = request?.url?.toString().orEmpty()
                        val clean = url.trim().lowercase()
                        return !(clean == "https://khizr.local" || clean.startsWith("https://khizr.local/"))
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val url = request?.url?.toString().orEmpty()
                        if (isAllowedBuilderSandboxUrl(url)) {
                            return null
                        }
                        return WebResourceResponse(
                            "text/plain",
                            "UTF-8",
                            403,
                            "Blocked",
                            emptyMap(),
                            ByteArrayInputStream(ByteArray(0))
                        )
                    }
                }
                webViewRef = this
            }
        },
        update = { webView ->
            webView.setBackgroundColor(backgroundColorInt)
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

internal fun isAllowedBuilderSandboxUrl(url: String): Boolean {
    val clean = url.trim().lowercase()
    return clean == "https://khizr.local" ||
        clean.startsWith("https://khizr.local/") ||
        clean.startsWith("data:image/") ||
        clean.startsWith("blob:https://khizr.local/")
}

private fun targetIcon(target: BuilderTargetType): ImageVector = when (target) {
    BuilderTargetType.WEBSITE -> Icons.Rounded.Language
    BuilderTargetType.GAME -> Icons.Rounded.SportsEsports
    BuilderTargetType.ANDROID_APP -> Icons.Rounded.Android
}

private fun targetAccent(target: BuilderTargetType, theme: KhizrThemeSpec): Color = when (target) {
    BuilderTargetType.WEBSITE -> theme.primaryAccent
    BuilderTargetType.GAME -> theme.secondaryAccent
    BuilderTargetType.ANDROID_APP -> theme.successColor
}
