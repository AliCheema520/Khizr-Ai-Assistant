package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface KhizrDao {
    @Query("SELECT * FROM conversation_sessions ORDER BY updatedAt DESC")
    fun observeAllSessions(): Flow<List<ConversationSessionEntity>>

    @Query("SELECT * FROM conversation_sessions WHERE ownerUid = :ownerUid ORDER BY updatedAt DESC")
    fun observeSessionsForUser(ownerUid: String): Flow<List<ConversationSessionEntity>>

    @Query("SELECT * FROM conversation_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: Long): ConversationSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ConversationSessionEntity): Long

    @Query(
        """
        UPDATE conversation_sessions
        SET title = :title,
            lastMessagePreview = :preview,
            messageCount = :messageCount,
            updatedAt = :updatedAt
        WHERE id = :sessionId
        """
    )
    suspend fun updateSessionMetadata(
        sessionId: Long,
        title: String,
        preview: String,
        messageCount: Int,
        updatedAt: Long
    )

    @Query("DELETE FROM conversation_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("DELETE FROM conversation_sessions")
    suspend fun deleteAllSessions()

    @Query("DELETE FROM conversation_sessions WHERE ownerUid = :ownerUid")
    suspend fun deleteAllSessionsForUser(ownerUid: String)

    @Query("UPDATE conversation_sessions SET ownerUid = :ownerUid WHERE ownerUid = ''")
    suspend fun claimLegacySessions(ownerUid: String)

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    fun observeMessagesForSession(sessionId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    suspend fun getMessagesForSessionOnce(sessionId: Long): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("SELECT COUNT(*) FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun getMessageCount(sessionId: Long): Int

    @Query("SELECT * FROM khizr_notes ORDER BY isDone ASC, updatedAt DESC")
    fun observeAllNotes(): Flow<List<KhizrNoteEntity>>

    @Query("SELECT * FROM khizr_notes WHERE ownerUid = :ownerUid ORDER BY isDone ASC, updatedAt DESC")
    fun observeNotesForUser(ownerUid: String): Flow<List<KhizrNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: KhizrNoteEntity): Long

    @Query("UPDATE khizr_notes SET isDone = :isDone, updatedAt = :updatedAt WHERE id = :noteId")
    suspend fun updateNoteDone(noteId: Long, isDone: Boolean, updatedAt: Long)

    @Query("DELETE FROM khizr_notes WHERE id = :noteId")
    suspend fun deleteNote(noteId: Long)

    @Query("DELETE FROM khizr_notes WHERE isTodo = 1 AND isDone = 1")
    suspend fun deleteCompletedTodos()

    @Query("DELETE FROM khizr_notes WHERE isTodo = 1 AND isDone = 1 AND ownerUid = :ownerUid")
    suspend fun deleteCompletedTodosForUser(ownerUid: String)

    @Query("UPDATE khizr_notes SET ownerUid = :ownerUid WHERE ownerUid = ''")
    suspend fun claimLegacyNotes(ownerUid: String)
}
