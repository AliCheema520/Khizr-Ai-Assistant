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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.KhizrNoteEntity
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
import com.example.ui.theme.LocalKhizrTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class NotesFilter(val label: String) {
    ALL("All"),
    TODOS("To-Do"),
    NOTES("Notes")
}

@Composable
fun NotesTodoScreen(
    uiState: KhizrUiState,
    onAddNoteOrTodo: (title: String, content: String, isTodo: Boolean) -> Unit,
    onToggleTodoDone: (Long, Boolean) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onClearCompletedTodos: () -> Unit,
    onSpeakText: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val theme = LocalKhizrTheme.current
    var filter by rememberSaveable { mutableStateOf(NotesFilter.ALL) }
    var draftContent by rememberSaveable { mutableStateOf("") }
    var draftIsTodo by rememberSaveable { mutableStateOf(true) }

    val filteredItems = remember(uiState.notes, filter) {
        when (filter) {
            NotesFilter.ALL -> uiState.notes
            NotesFilter.TODOS -> uiState.notes.filter { it.isTodo }
            NotesFilter.NOTES -> uiState.notes.filter { !it.isTodo }
        }
    }
    val hasCompletedTodos = remember(uiState.notes) {
        uiState.notes.any { it.isTodo && it.isDone }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            KhizrTopBar(
                title = "Notes & To-Do",
                subtitle = "On-device Room vault • Save via voice, chat, or quick entry",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    KhizrGlassCard(
                        highlighted = true,
                        accentGold = draftIsTodo,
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = draftIsTodo,
                                    onClick = { draftIsTodo = true },
                                    leadingIcon = { Icon(Icons.Rounded.Checklist, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("To-Do Task") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = theme.secondaryAccent,
                                        selectedLabelColor = theme.onSecondaryAccent,
                                        containerColor = theme.surfaceContainer.copy(alpha = 0.85f),
                                        labelColor = theme.textSecondary
                                    ),
                                    modifier = Modifier.testTag("notes_mode_todo_chip")
                                )
                                FilterChip(
                                    selected = !draftIsTodo,
                                    onClick = { draftIsTodo = false },
                                    leadingIcon = { Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Quick Note") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = theme.primaryAccent,
                                        selectedLabelColor = theme.onPrimaryAccent,
                                        containerColor = theme.surfaceContainer.copy(alpha = 0.85f),
                                        labelColor = theme.textSecondary
                                    ),
                                    modifier = Modifier.testTag("notes_mode_note_chip")
                                )
                            }

                            OutlinedTextField(
                                value = draftContent,
                                onValueChange = { draftContent = it },
                                placeholder = {
                                    Text(
                                        if (draftIsTodo) "Enter task (e.g., Pay electricity bill)…"
                                        else "Write a quick note to save locally…"
                                    )
                                },
                                maxLines = 4,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = theme.textPrimary),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = if (draftIsTodo) theme.secondaryAccent else theme.primaryAccent,
                                    unfocusedBorderColor = theme.borderSubtle
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("notes_content_input")
                            )

                            Button(
                                onClick = {
                                    val clean = draftContent.trim()
                                    if (clean.isNotEmpty()) {
                                        onAddNoteOrTodo(clean.take(48), clean, draftIsTodo)
                                        draftContent = ""
                                    }
                                },
                                enabled = draftContent.isNotBlank(),
                                shape = theme.buttonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (draftIsTodo) theme.secondaryAccent else theme.primaryAccent,
                                    contentColor = if (draftIsTodo) theme.onSecondaryAccent else theme.onPrimaryAccent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("notes_add_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (draftIsTodo) "Add To-Do Item" else "Save Note Locally")
                            }

                            Text(
                                text = "Voice tip: Say \"Note save karo: ...\" or \"To-do add karo: ...\"",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.textMuted
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NotesFilter.entries.forEach { tab ->
                                val selected = filter == tab
                                FilterChip(
                                    selected = selected,
                                    onClick = { filter = tab },
                                    label = { Text(tab.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = theme.primaryAccent,
                                        selectedLabelColor = theme.onPrimaryAccent,
                                        containerColor = theme.surfaceContainer.copy(alpha = 0.85f),
                                        labelColor = theme.textSecondary
                                    ),
                                    modifier = Modifier.testTag("notes_filter_${tab.name.lowercase()}")
                                )
                            }
                        }

                        if (hasCompletedTodos) {
                            TextButton(onClick = onClearCompletedTodos) {
                                Text("Clear Done", color = theme.errorColor)
                            }
                        }
                    }
                }

                if (filteredItems.isEmpty()) {
                    item {
                        KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Checklist,
                                    contentDescription = null,
                                    tint = theme.primaryAccent,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "No saved items yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = theme.textPrimary
                                )
                                Text(
                                    text = "Add a note or task above, share text to KHIZR, or tell KHIZR by voice to save a reminder.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textMuted
                                )
                            }
                        }
                    }
                } else {
                    items(items = filteredItems, key = { it.id }) { item ->
                        NoteItemCard(
                            item = item,
                            onToggleDone = { onToggleTodoDone(item.id, !item.isDone) },
                            onDelete = { onDeleteNote(item.id) },
                            onSpeak = { onSpeakText(item.content) }
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun NoteItemCard(
    item: KhizrNoteEntity,
    onToggleDone: () -> Unit,
    onDelete: () -> Unit,
    onSpeak: () -> Unit
) {
    val theme = LocalKhizrTheme.current
    val badgeColor = when {
        item.isTodo && item.isDone -> theme.successColor
        item.isTodo -> theme.secondaryAccent
        else -> theme.primaryAccent
    }
    val dateLabel = remember(item.updatedAt) {
        SimpleDateFormat("MMM d • hh:mm a", Locale.getDefault()).format(Date(item.updatedAt))
    }

    KhizrGlassCard(
        cornerRadius = theme.tileCornerRadius,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("note_card_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (item.isTodo) {
                IconButton(
                    onClick = onToggleDone,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("todo_toggle_${item.id}")
                ) {
                    Icon(
                        imageVector = if (item.isDone) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                        contentDescription = if (item.isDone) "Mark pending" else "Mark completed",
                        tint = if (item.isDone) theme.successColor else theme.secondaryAccent
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(theme.tileShape)
                        .background(theme.primaryAccent.copy(alpha = 0.14f))
                        .border(1.dp, theme.borderSubtle, theme.tileShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.EditNote, contentDescription = null, tint = theme.primaryAccent)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(if (item.isTodo) Modifier.clickable(onClick = onToggleDone) else Modifier),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = badgeColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (item.isTodo) if (item.isDone) "DONE" else "TO-DO" else "NOTE",
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = item.content,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        textDecoration = if (item.isTodo && item.isDone) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (item.isTodo && item.isDone) theme.textMuted else theme.textPrimary
                )
            }

            IconButton(
                onClick = onSpeak,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Read aloud",
                    tint = theme.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("note_delete_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete item",
                    tint = theme.errorColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
