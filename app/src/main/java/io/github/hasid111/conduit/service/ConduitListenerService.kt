package io.github.hasid111.conduit.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import io.github.hasid111.conduit.ConduitApplication
import io.github.hasid111.conduit.MainActivity
import io.github.hasid111.conduit.R
import io.github.hasid111.conduit.data.network.GatewayEventEnvelope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import android.util.LruCache
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Opt-in Foreground Service that maintains a direct WebSocket listener to the user's
 * self-hosted Hermes Agent over Tailscale/LAN, firing instant Android notifications for
 * "Needs You" approvals/questions and finished replies with zero third-party cloud relay.
 */
class ConduitListenerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // Bounded caches — prevent unbounded memory growth on long-running sessions.
    private val seenInboxIds = LruCache<String, Unit>(1000) // bounded set of seen inbox session IDs
    private val streamedBuffers = LruCache<String, StringBuilder>(50) // partial message buffers
    private val seenSessionTimestamps = LruCache<String, Long>(100) // last-known session timestamps
    private val seenSessionPreviews = LruCache<String, String>(100) // last-known session previews
    private val recentDirectNotifyAt = LruCache<String, Long>(100) // per-session last-notify time
    // Monotonic counter for notification IDs — replaces hashCode() which can
    // collide between different session IDs / prompt IDs and cancel the wrong alert.
    private val notificationIdCounter = AtomicInteger(0)
    // Maps logical notification key -> assigned counter ID, so cancellations match.
    private val notificationIdMap = LruCache<String, Int>(1000)

    private fun notificationIdFor(key: String): Int {
        val existing = notificationIdMap.get(key)
        if (existing != null) return existing
        val newId = notificationIdCounter.incrementAndGet()
        notificationIdMap.put(key, newId)
        return newId
    }

    @Volatile
    private var inboxSeeded = false
    @Volatile
    private var sessionsSeeded = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as ConduitApplication
        val repo = app.repository

        serviceScope.launch {
            repo.reconnectFromSaved()
        }

        serviceScope.launch {
            repo.gatewayClient.events.collect { event ->
                handleNotificationEvent(event, repo)
                if (event.type == "sessions.changed") {
                    checkSessionsForNewMessages(repo)
                    checkInboxForNewDeliveries(repo)
                }
            }
        }

        // Backstop poll every 30s for new chat messages & Inbox deliveries across all agents
        serviceScope.launch {
            delay(4_000L)
            while (isActive) {
                checkSessionsForNewMessages(repo)
                checkInboxForNewDeliveries(repo)
                delay(30_000L)
            }
        }

        serviceScope.launch {
            repo.gatewayClient.serverRequests.collect { req ->
                if (req.method == "approval" || req.method == "clarify") {
                    val title = if (req.method == "approval") {
                        "Needs your OK"
                    } else {
                        "Question from Hermes"
                    }
                    val body = req.params["description"]?.jsonPrimitive?.contentOrNull
                        ?: req.params["command"]?.jsonPrimitive?.contentOrNull
                        ?: "Open Conduit to respond."
                    postAlertNotification(
                        channelId = ConduitApplication.CHANNEL_APPROVALS,
                        tag = "ask-${req.id}",
                        notificationId = notificationIdFor("ask-${req.id}"),
                        title = title,
                        body = body,
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildStatusNotification("Listening to your Hermes host")
        ServiceCompat.startForeground(
            this,
            STATUS_NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
        return START_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private suspend fun checkSessionsForNewMessages(repo: io.github.hasid111.conduit.data.repository.ConduitRepository) {
        runCatching { repo.refreshSessions(archived = false) }
        val sessions = runCatching { repo.activeSessions.first() }.getOrDefault(emptyList())
        if (!sessionsSeeded) {
            sessions.forEach { s ->
                seenSessionTimestamps.put(s.id, s.lastActiveMillis)
                seenSessionPreviews.put(s.id, s.preview)
            }
            if (sessions.isNotEmpty()) sessionsSeeded = true
            return
        }
        val now = System.currentTimeMillis()
        for (s in sessions) {
            val prevTs = seenSessionTimestamps.get(s.id)
            val prevPreview = seenSessionPreviews.get(s.id)
            seenSessionTimestamps.put(s.id, s.lastActiveMillis)
            seenSessionPreviews.put(s.id, s.preview)

            val updated = (prevTs == null && s.unread) ||
                (prevTs != null && s.lastActiveMillis > prevTs && s.preview.isNotBlank() && s.preview != prevPreview)
            if (!updated) continue

            val lastDirect = recentDirectNotifyAt.get(s.id) ?: 0L
            if (now - lastDirect < 12_000L) continue

            // Suppress chat notification if the user currently has this chat open in the foreground
            if (ActiveChatTracker.isAnySessionActivelyOpen(repo.equivalentSessionIds(s.id))) continue

            val agentTag = s.profile?.takeIf { it.isNotBlank() && it != "default" }?.let { " · @$it" }.orEmpty()
            postAlertNotification(
                channelId = ConduitApplication.CHANNEL_REPLIES,
                tag = "turn-${s.id}",
                notificationId = notificationIdFor("turn-${s.id}"),
                title = "${s.title}$agentTag",
                body = s.preview.ifBlank { "New message from Hermes" }.take(240),
            )
        }
    }

    private suspend fun checkInboxForNewDeliveries(repo: io.github.hasid111.conduit.data.repository.ConduitRepository) {
        val prefs = runCatching { repo.preferences.first() }.getOrNull() ?: return
        if (!prefs.notifyInboxDeliveries) return
        val profiles = repo.getKnownProfileNames()
        runCatching { repo.workspace.refreshInbox(profiles) }
        val items = repo.workspace.inbox.value.items
        if (!inboxSeeded) {
            items.forEach { seenInboxIds.put(it.sessionId, Unit) }
            inboxSeeded = true
            return
        }
        for (item in items) {
            if (seenInboxIds.put(item.sessionId, Unit) == null) {
                val profTag = item.profile?.takeIf { it.isNotBlank() && it != "default" }?.let { " · @$it" }.orEmpty()
                postAlertNotification(
                    channelId = ConduitApplication.CHANNEL_REPLIES,
                    tag = "inbox-${item.sessionId}",
                    notificationId = notificationIdFor("inbox-${item.sessionId}"),
                    title = "Inbox · ${item.jobName}$profTag",
                    body = item.preview.ifBlank { "Scheduled job delivery ready in Conduit." }.take(240),
                )
            }
        }
    }

    private fun handleNotificationEvent(
        event: GatewayEventEnvelope,
        repo: io.github.hasid111.conduit.data.repository.ConduitRepository,
    ) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        when (event.type) {
            "approval.request" -> {
                val promptId = event.payload["prompt_id"]?.jsonPrimitive?.contentOrNull ?: return
                val desc = event.payload["description"]?.jsonPrimitive?.contentOrNull
                    ?: event.payload["command"]?.jsonPrimitive?.contentOrNull
                    ?: "Command approval requested"
                postAlertNotification(
                    channelId = ConduitApplication.CHANNEL_APPROVALS,
                    tag = "ask-$promptId",
                    notificationId = notificationIdFor("ask-$promptId"),
                    title = "Needs your OK",
                    body = desc,
                )
            }

            "clarify.request" -> {
                val promptId = event.payload["prompt_id"]?.jsonPrimitive?.contentOrNull ?: return
                val question = event.payload["question"]?.jsonPrimitive?.contentOrNull
                    ?: "Hermes has a question"
                postAlertNotification(
                    channelId = ConduitApplication.CHANNEL_APPROVALS,
                    tag = "ask-$promptId",
                    notificationId = notificationIdFor("ask-$promptId"),
                    title = "Question from Hermes",
                    body = question,
                )
            }

            "approval.settled", "clarify.settled" -> {
                val promptId = event.payload["prompt_id"]?.jsonPrimitive?.contentOrNull ?: return
                manager.cancel("ask-$promptId", notificationIdFor("ask-$promptId"))
            }

            "request.cancel" -> {
                val id = event.payload["id"]?.jsonPrimitive?.contentOrNull ?: return
                manager.cancel("ask-$id", notificationIdFor("ask-$id"))
            }

            "message.delta" -> {
                val sid = event.sessionId ?: return
                val chunk = event.payload["text"]?.jsonPrimitive?.contentOrNull
                    ?: event.payload["delta"]?.jsonPrimitive?.contentOrNull
                    ?: return
                val sb = streamedBuffers.get(sid)?.also { } ?: run {
                    val newSb = StringBuilder()
                    streamedBuffers.put(sid, newSb)
                    newSb
                }
                if (sb.length < 1000) sb.append(chunk)
            }

            "message.complete" -> {
                val status = event.payload["status"]?.jsonPrimitive?.contentOrNull
                val sid = event.sessionId ?: "hermes"
                val buffered = streamedBuffers.remove(sid)?.toString()?.trim().orEmpty()
                if (status == "interrupted") return
                val text = event.payload["text"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: event.payload["content"]?.jsonPrimitive?.contentOrNull?.trim()
                        ?.takeIf { it.isNotEmpty() }
                    ?: buffered
                if (text == "[SILENT]" || text == "NO_REPLY") return
                recentDirectNotifyAt.put(sid, System.currentTimeMillis())
                repo.equivalentSessionIds(sid).forEach { eqId ->
                    recentDirectNotifyAt.put(eqId, System.currentTimeMillis())
                }
                if (ActiveChatTracker.isAnySessionActivelyOpen(repo.equivalentSessionIds(sid))) return
                postAlertNotification(
                    channelId = ConduitApplication.CHANNEL_REPLIES,
                    tag = "turn-$sid",
                    notificationId = notificationIdFor("turn-$sid"),
                    title = "Hermes replied",
                    body = text.ifBlank { "New reply ready in Conduit." }.take(240),
                )
            }
        }
    }

    private fun buildStatusNotification(statusText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, ConduitApplication.CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .build()
    }

    private fun postAlertNotification(
        channelId: String,
        tag: String,
        notificationId: Int,
        title: String,
        body: String,
    ) {
        val openIntent = PendingIntent.getActivity(
            this,
            notificationId,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent)
            .build()

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(tag, notificationId, notification)
    }

    companion object {
        private const val STATUS_NOTIFICATION_ID = 1001
        private const val ACTION_STOP = "io.github.hasid111.conduit.STOP_LISTENER"

        fun start(context: Context) {
            val intent = Intent(context, ConduitListenerService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ConduitListenerService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
