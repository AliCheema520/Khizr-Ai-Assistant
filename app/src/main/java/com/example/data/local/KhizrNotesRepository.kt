package com.example.data.local

import kotlinx.coroutines.flow.Flow

class KhizrNotesRepository(private val dao: KhizrDao) {
    val notes: Flow<List<KhizrNoteEntity>> = dao.observeAllNotes()

    fun observeNotesForUser(ownerUid: String): Flow<List<KhizrNoteEntity>> {
        return dao.observeNotesForUser(ownerUid)
    }

    suspend fun claimLegacyNotesForUser(ownerUid: String) {
        if (ownerUid.isNotBlank()) {
            dao.claimLegacyNotes(ownerUid)
        }
    }

    suspend fun addNote(
        title: String,
        content: String,
        isTodo: Boolean,
        ownerUid: String = ""
    ): Long {
        val now = System.currentTimeMillis()
        val cleanContent = content.trim()
        val resolvedTitle = title.trim().ifBlank {
            cleanContent.lineSequence().firstOrNull()?.take(48).orEmpty().ifBlank {
                if (isTodo) "To-Do Task" else "Quick Note"
            }
        }
        return dao.insertNote(
            KhizrNoteEntity(
                ownerUid = ownerUid,
                title = resolvedTitle,
                content = cleanContent.ifBlank { resolvedTitle },
                isTodo = isTodo,
                isDone = false,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun toggleDone(noteId: Long, isDone: Boolean) {
        dao.updateNoteDone(noteId, isDone, System.currentTimeMillis())
    }

    suspend fun deleteNote(noteId: Long) {
        dao.deleteNote(noteId)
    }

    suspend fun clearCompletedTodos() {
        dao.deleteCompletedTodos()
    }

    suspend fun clearCompletedTodosForUser(ownerUid: String) {
        dao.deleteCompletedTodosForUser(ownerUid)
    }
}
