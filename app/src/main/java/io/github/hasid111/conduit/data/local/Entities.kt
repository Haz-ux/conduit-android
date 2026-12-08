package io.github.hasid111.conduit.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val preview: String,
    val profile: String?,
    val source: String?,
    val lastActiveMillis: Long,
    val pinned: Boolean,
    val unread: Boolean,
    val archived: Boolean,
    val messageCount: Int,
)

@Entity(
    tableName = "chat_messages",
    indices = [Index("sessionId")],
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val role: String, // "user", "assistant", "tool", "reasoning", "system"
    val content: String,
    val reasoning: String? = null,
    val toolName: String? = null,
    val toolArgs: String? = null,
    val toolStatus: String? = null, // "running" | "done"
    val timestampMillis: Long,
    val sortOrder: Int,
)

@Entity(tableName = "bot_profiles")
data class BotProfileEntity(
    @PrimaryKey val name: String,
    val displayName: String,
    val description: String,
    val model: String?,
    val isDefault: Boolean,
    val canonicalSessionId: String?,
    val lastActiveMillis: Long,
    val faceIndex: Int = 0,
)
