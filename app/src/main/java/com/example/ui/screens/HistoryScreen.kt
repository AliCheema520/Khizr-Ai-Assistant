package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ConversationSessionEntity
import com.example.model.LanguageMode
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.CyanBorderBright
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.IceCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TelemetrySlate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    uiState: KhizrUiState,
    onOpenSession: (Long) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onClearAll: () -> Unit,
    onStartChat: () -> Unit,
    onBackToVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackToVoice)

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showClearDialog by remember { mutableStateOf(false) }

    val filteredSessions = remember(uiState.sessions, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            uiState.sessions
        } else {
            uiState.sessions.filter { session ->
                session.title.contains(q, ignoreCase = true) ||
                    session.lastMessagePreview.contains(q, ignoreCase = true)
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = DeepNavy,
            titleContentColor = IceCyan,
            textContentColor = TelemetrySlate,
            title = { Text(stringResource(R.string.history_clear_confirm_title)) },
            text = { Text(stringResource(R.string.history_clear_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearAll()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = AlertCoral
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = IceCyan
                    )
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.history_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = IceCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${uiState.sessions.size} saved local sessions",
                        style = MaterialTheme.typography.labelSmall,
                        color = TelemetrySlate,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))

                if (uiState.sessions.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showClearDialog = true },
                        border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("history_clear_all_button")
                    ) {
                        Text(
                            text = stringResource(R.string.history_clear_all),
                            style = MaterialTheme.typography.labelLarge,
                            color = AlertCoral
                        )
                    }
                }
            }

            if (uiState.sessions.isNotEmpty()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.history_search_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TelemetrySlate
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = ElectricCyan
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("history_search_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.history_clear_search),
                                    tint = TelemetrySlate
                                )
                            }
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = FrostWhite),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = CyanBorderSubtle,
                        focusedContainerColor = TacticalNavy.copy(alpha = 0.72f),
                        unfocusedContainerColor = TacticalNavy.copy(alpha = 0.52f),
                        cursorColor = ElectricCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_search_input")
                )
            }

            if (filteredSessions.isEmpty()) {
                val isSearchNoMatch = uiState.sessions.isNotEmpty() && searchQuery.isNotBlank()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(ElectricCyan.copy(alpha = 0.14f))
                                    .border(1.dp, ElectricCyan, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isSearchNoMatch) Icons.Rounded.Search else Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = IceCyan,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = stringResource(
                                    if (isSearchNoMatch) R.string.history_no_matches_title
                                    else R.string.history_empty_title
                                ),
                                style = MaterialTheme.typography.headlineSmall,
                                color = IceCyan
                            )
                            Text(
                                text = if (isSearchNoMatch) {
                                    "No saved sessions match \"${searchQuery.trim()}\"."
                                } else {
                                    stringResource(R.string.history_empty_subtitle)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TelemetrySlate
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    if (isSearchNoMatch) searchQuery = "" else onStartChat()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = ObsidianVoid
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag(
                                    if (isSearchNoMatch) "history_clear_search_button"
                                    else "history_start_chat_button"
                                )
                            ) {
                                Text(
                                    text = stringResource(
                                        if (isSearchNoMatch) R.string.history_clear_search
                                        else R.string.voice_open_chat
                                    ),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        items = filteredSessions,
                        key = { it.id }
                    ) { session ->
                        SessionHistoryCard(
                            session = session,
                            isActive = session.id == uiState.activeSessionId,
                            onClick = { onOpenSession(session.id) },
                            onDelete = { onDeleteSession(session.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionHistoryCard(
    session: ConversationSessionEntity,
    isActive: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val langLabel = LanguageMode.fromCode(session.languageCode).shortCode
    KhizrGlassCard(
        highlighted = isActive,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("history_session_card_${session.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = ElectricCyan.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, CyanBorderBright.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = langLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = IceCyan,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "${session.messageCount} msgs • ${formatSessionDate(session.updatedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TelemetrySlate
                    )
                }

                UrduAwareText(
                    text = session.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = FrostWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (session.lastMessagePreview.isNotBlank()) {
                    UrduAwareText(
                        text = session.lastMessagePreview,
                        style = MaterialTheme.typography.bodySmall,
                        color = TelemetrySlate,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("history_delete_button_${session.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.history_delete_session_desc),
                    tint = TelemetrySlate
                )
            }
        }
    }
}

private fun formatSessionDate(timestamp: Long): String {
    return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestamp))
}
