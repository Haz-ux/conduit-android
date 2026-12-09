package io.github.hasid111.conduit.service

/**
 * Tracks whether Conduit is currently in the foreground and which chat session(s)
 * are actively visible on screen so background notifications are suppressed for
 * the chat the user is already reading.
 */
object ActiveChatTracker {
    @Volatile
    var isAppInForeground: Boolean = false

    @Volatile
    var openSessionIds: Set<String> = emptySet()

    fun isSessionActivelyOpen(sessionId: String?): Boolean {
        if (!isAppInForeground || sessionId.isNullOrBlank()) return false
        return sessionId in openSessionIds
    }

    fun isAnySessionActivelyOpen(sessionIds: Collection<String>): Boolean {
        if (!isAppInForeground || sessionIds.isEmpty()) return false
        val open = openSessionIds
        if (open.isEmpty()) return false
        return sessionIds.any { it in open }
    }
}
