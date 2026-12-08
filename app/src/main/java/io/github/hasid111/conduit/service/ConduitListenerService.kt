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
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Opt-in Foreground Service that maintains a direct WebSocket listener to the user's
 * self-hosted Hermes Agent over Tailscale/LAN, firing instant Android notifications for
 * "Needs You" approvals/questions and finished replies with zero third-party cloud relay.
 */
class ConduitListenerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
                handleNotificationEvent(event)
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
                        notificationId = req.id.hashCode(),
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

    private fun handleNotificationEvent(event: GatewayEventEnvelope) {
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
                    notificationId = promptId.hashCode(),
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
                    notificationId = promptId.hashCode(),
                    title = "Question from Hermes",
                    body = question,
                )
            }

            "approval.settled", "clarify.settled" -> {
                val promptId = event.payload["prompt_id"]?.jsonPrimitive?.contentOrNull ?: return
                manager.cancel("ask-$promptId", promptId.hashCode())
            }

            "request.cancel" -> {
                val id = event.payload["id"]?.jsonPrimitive?.contentOrNull ?: return
                manager.cancel("ask-$id", id.hashCode())
            }

            "message.complete" -> {
                val status = event.payload["status"]?.jsonPrimitive?.contentOrNull
                if (status == "interrupted") return
                val text = event.payload["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (text.isEmpty() || text == "[SILENT]" || text == "NO_REPLY") return
                val sid = event.sessionId ?: "hermes"
                postAlertNotification(
                    channelId = ConduitApplication.CHANNEL_REPLIES,
                    tag = "turn-$sid",
                    notificationId = sid.hashCode(),
                    title = "Hermes replied",
                    body = text.take(240),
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
