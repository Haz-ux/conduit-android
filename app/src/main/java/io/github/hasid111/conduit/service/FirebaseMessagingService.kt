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
import io.github.hasid111.conduit.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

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
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Store the FCM token in DataStore on a background coroutine so we don't
        // block the FCM callback thread. The main app will POST it to Hermes
        // after connecting.
        GlobalScope.launch(Dispatchers.IO) {
            try {
                SecureCredentialStore(applicationContext).saveFcmToken(token)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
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

        // Use a distinct request code so pending intents don't collide.
        val pendingIntent = android.app.PendingIntent.getActivity(
            context,
            (title + body).hashCode(),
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

        NotificationManagerCompat.from(context).notify(Math.abs((title + body).hashCode()), builder.build())
    }
}
