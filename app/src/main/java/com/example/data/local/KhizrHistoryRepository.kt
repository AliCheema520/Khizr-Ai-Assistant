package com.example.data.local

import com.example.model.LanguageMode
import kotlinx.coroutines.flow.Flow

class KhizrHistoryRepository(private val dao: KhizrDao) {

    val sessions: Flow<List<ConversationSessionEntity>> = dao.observeAllSessions()

    fun observeSessionsForUser(ownerUid: String): Flow<List<ConversationSessionEntity>> {
        return dao.observeSessionsForUser(ownerUid)
    }

    fun observeMessages(sessionId: Long): Flow<List<ChatMessageEntity>> {
        return dao.observeMessagesForSession(sessionId)
    }

    suspend fun getMessagesOnce(sessionId: Long): List<ChatMessageEntity> {
        return dao.getMessagesForSessionOnce(sessionId)
    }

    suspend fun claimLegacySessionsForUser(ownerUid: String) {
        if (ownerUid.isNotBlank()) {
            dao.claimLegacySessions(ownerUid)
        }
    }

    suspend fun createSession(
        firstUserMessage: String,
        languageMode: LanguageMode,
        ownerUid: String = ""
    ): Long {
        val now = System.currentTimeMillis()
        val cleanTitle = firstUserMessage.trim().replace("\n", " ").take(48).ifBlank {
            "KHIZR Session"
        }
        return dao.insertSession(
            ConversationSessionEntity(
                ownerUid = ownerUid,
                title = cleanTitle,
                languageCode = languageMode.code,
                lastMessagePreview = firstUserMessage.trim().take(120),
                messageCount = 0,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun appendMessage(
        sessionId: Long,
        role: String,
        content: String,
        languageTag: String,
        imagePath: String? = null
    ): Long {
        val now = System.currentTimeMillis()
        val insertedId = dao.insertMessage(
            ChatMessageEntity(
                sessionId = sessionId,
                role = role,
                content = content,
                languageTag = languageTag,
                timestamp = now,
                imagePath = imagePath
            )
        )
        val existingSession = dao.getSessionById(sessionId)
        val count = dao.getMessageCount(sessionId)
        val updatedTitle = if (existingSession == null || existingSession.title == "KHIZR Session") {
            content.trim().replace("\n", " ").take(48).ifBlank { "KHIZR Session" }
        } else {
            existingSession.title
        }
        dao.updateSessionMetadata(
            sessionId = sessionId,
            title = updatedTitle,
            preview = content.trim().replace("\n", " ").take(120),
            messageCount = count,
            updatedAt = now
        )
        return insertedId
    }

    suspend fun deleteSession(sessionId: Long) {
        dao.deleteSession(sessionId)
    }

    suspend fun clearAllSessions() {
        dao.deleteAllSessions()
    }

    suspend fun clearAllSessionsForUser(ownerUid: String) {
        dao.deleteAllSessionsForUser(ownerUid)
    }
}
