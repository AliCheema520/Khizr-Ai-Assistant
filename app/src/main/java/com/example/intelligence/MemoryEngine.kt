package com.example.intelligence

import com.example.data.local.ChatMessageEntity
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.KhizrHistoryRepository
import com.example.data.local.KhizrNoteEntity
import com.example.data.local.KhizrNotesRepository
import com.example.data.local.KhizrPreferencesRepository
import com.example.model.KhizrUserPreferences
import com.example.model.LanguageMode
import kotlinx.coroutines.flow.Flow

data class MemoryContextSnapshot(
    val userName: String,
    val sessionCount: Int,
    val totalNotesCount: Int,
    val openTodosCount: Int
)

/**
 * Phase 2 — Memory Engine:
 * Manages user-approved preferences, persistent conversation sessions/messages,
 * and local Notes / To-Do project memory in Room + DataStore.
 */
class MemoryEngine(
    val historyRepository: KhizrHistoryRepository,
    val notesRepository: KhizrNotesRepository,
    val preferencesRepository: KhizrPreferencesRepository
) {
    val sessions: Flow<List<ConversationSessionEntity>> = historyRepository.sessions
    val notes: Flow<List<KhizrNoteEntity>> = notesRepository.notes
    val preferences: Flow<KhizrUserPreferences> = preferencesRepository.preferencesFlow

    suspend fun loadMessages(sessionId: Long): List<ChatMessageEntity> {
        return historyRepository.getMessagesOnce(sessionId)
    }

    suspend fun createSession(firstUserMessage: String, languageMode: LanguageMode): Long {
        return historyRepository.createSession(firstUserMessage, languageMode)
    }

    suspend fun appendTurnMessage(
        sessionId: Long,
        role: String,
        content: String,
        languageMode: LanguageMode,
        imagePath: String? = null
    ) {
        historyRepository.appendMessage(
            sessionId = sessionId,
            role = role,
            content = content,
            languageTag = languageMode.code,
            imagePath = imagePath
        )
    }

    suspend fun saveProjectMemory(title: String, content: String, isTodo: Boolean = false) {
        notesRepository.addNote(title = title, content = content, isTodo = isTodo)
    }

    fun buildSnapshot(
        prefs: KhizrUserPreferences,
        sessionsList: List<ConversationSessionEntity>,
        notesList: List<KhizrNoteEntity>
    ): MemoryContextSnapshot {
        return MemoryContextSnapshot(
            userName = prefs.userName,
            sessionCount = sessionsList.size,
            totalNotesCount = notesList.size,
            openTodosCount = notesList.count { it.isTodo && !it.isDone }
        )
    }
}
