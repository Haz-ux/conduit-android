package io.github.hasid111.conduit.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import io.github.hasid111.conduit.data.local.SecureCredentialStore
import io.github.hasid111.conduit.data.network.HermesUrlNormalizer
import io.github.hasid111.conduit.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException

/**
 * Firebase Cloud Messaging service for Hermes Conduit Android.
 *
 * Handles FCM registration tokens and push payloads so notifications arrive
 * even when the app is swiped away or killed (the foreground-service WebSocket
 * alone cannot guarantee delivery in those states).
 *
 * Responsibilities:
 *  - onNewToken: POST the FCM registration token to Hermes so the server can
 *    address pushes to this device.
 *  - onMessageReceived: display an incoming push via the existing notification
 *    channels (conduit_needs_you / conduit_replies_v2).
 */
class ConduitFirebaseMessagingService : FirebaseMessagingService() {

    private companion object {
        const val CHANNEL_APPROVALS = "conduit_needs_you"
        const val CHANNEL_REPLIES = "conduit_replies_v2"
        const val DEVICE_REGISTER_PATH = "/api/plugins/conduit_push/device/register"
        const val MAX_REGISTER_RETRIES = 2
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Store the FCM token in DataStore on a background coroutine so we don't
        // block the FCM callback thread.
        GlobalScope.launch(Dispatchers.IO) {
            try {
                SecureCredentialStore(applicationContext).saveFcmToken(token)
                // Immediately register with Hermes if we have a known base URL.
                registerFcmToken(applicationContext, token)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private suspend fun registerFcmToken(context: Context, token: String) {
        val store = SecureCredentialStore(context)
        val prefs = store.preferences.first()
        val baseUrl = prefs.hostUrl ?: return
        val normalized = HermesUrlNormalizer.normalizeBaseUrl(baseUrl)

        var lastError: Exception? = null
        for (attempt in 1..MAX_REGISTER_RETRIES) {
            try {
                val json = buildJsonObject {
                    put("fcm_token", token)
                    put("platform", "android")
                    put("package_name", "io.github.hasid111.conduit")
                }
                val authClient = io.github.hasid111.conduit.data.network.HermesAuthClient()
                authClient.postJson(normalized, DEVICE_REGISTER_PATH, json.toString())
                return // Success
            } catch (e: Exception) {
                lastError = e
                if (attempt < MAX_REGISTER_RETRIES) {
                    withContext(Dispatchers.IO) {
                        Thread.sleep(1000L * attempt)
                    }
                }
            }
        }
        lastError?.printStackTrace()
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        val notification = remoteMessage.notification
        val data = remoteMessage.data

        val title = notification?.title ?: "Hermes"
        val body = notification?.body ?: data.getOrDefault("body", "New message from Hermes")
        val channel = data.getOrDefault("channel", CHANNEL_REPLIES)
        val clickAction = data.getOrDefault("click_action", null)

        showNotification(title, body, channel, clickAction)
    }

    private fun showNotification(title: String, body: String, channel: String, clickAction: String?) {
        val context = applicationContext
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Ensure the channel exists on Android O+.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = when (channel) {
                CHANNEL_APPROVALS -> NotificationManager.IMPORTANCE_HIGH
                else -> NotificationManager.IMPORTANCE_HIGH
            }
            val chan = NotificationChannel(
                channel,
                when (channel) {
                    CHANNEL_APPROVALS -> "Command Approvals"
                    CHANNEL_REPLIES -> "Replies & Messages"
                    else -> channel
                },
                importance,
            ).apply {
                description = "Hermes Conduit push notifications"
                enableLights(true)
                enableVibration(true)
            }
            manager.createNotificationChannel(chan)
        }

        val intent = Intent(context, MainActivity::class.java)
        clickAction?.let { intent.action = it }
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)

        // Use a monotonically increasing request code so PendingIntents don't collide.
        val requestCode = NotificationRequestCode.next()
        val pendingIntent = android.app.PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)

        NotificationManagerCompat.from(context).notify(requestCode, builder.build())
    }

    /** Monotonically increasing request code to avoid PendingIntent collisions. */
    private object NotificationRequestCode {
        private var counter = 0
        fun next(): Int {
            counter++
            return counter
        }
    }
}
