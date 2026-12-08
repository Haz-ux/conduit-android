package io.github.hasid111.conduit.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ConduitDao {
    @Query("SELECT * FROM chat_sessions WHERE archived = 0 ORDER BY pinned DESC, lastActiveMillis DESC")
    fun observeActiveSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_sessions WHERE archived = 1 ORDER BY lastActiveMillis DESC")
    fun observeArchivedSessions(): Flow<List<ChatSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSessions(sessions: List<ChatSessionEntity>)

    @Query("DELETE FROM chat_sessions WHERE archived = :archived")
    suspend fun clearSessionsByArchive(archived: Boolean)

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY sortOrder ASC, timestampMillis ASC")
    fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<ChatMessageEntity>)

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun clearMessagesForSession(sessionId: String)

    @Query("SELECT * FROM bot_profiles ORDER BY isDefault DESC, displayName ASC")
    fun observeBots(): Flow<List<BotProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBots(bots: List<BotProfileEntity>)

    @Query("DELETE FROM bot_profiles")
    suspend fun clearBots()
}
