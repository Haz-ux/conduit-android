package io.github.hasid111.conduit

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import io.github.hasid111.conduit.data.local.ConduitDatabase
import io.github.hasid111.conduit.data.local.CrashLogStore
import io.github.hasid111.conduit.data.local.SecureCredentialStore
import io.github.hasid111.conduit.data.network.HermesAuthClient
import io.github.hasid111.conduit.data.network.HermesGatewayClient
import io.github.hasid111.conduit.data.repository.ConduitRepository

class ConduitApplication : Application() {

    lateinit var repository: ConduitRepository
        private set

    override fun onCreate() {
        super.onCreate()
        CrashLogStore.install(this)
        createNotificationChannels()

        val authClient = HermesAuthClient()
        val gatewayClient = HermesGatewayClient(authClient)
        val database = ConduitDatabase.create(this)
        val credentialStore = SecureCredentialStore(this)
        repository = ConduitRepository(
            authClient = authClient,
            gatewayClient = gatewayClient,
            dao = database.conduitDao(),
            credentialStore = credentialStore,
        )
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val statusChannel = NotificationChannel(
            CHANNEL_STATUS,
            getString(R.string.notif_channel_status),
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            setShowBadge(false)
            description = "Persistent status indicator while background Tailscale/LAN notifications are enabled."
        }

        val approvalsChannel = NotificationChannel(
            CHANNEL_APPROVALS,
            getString(R.string.notif_channel_approvals),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Command approvals and questions waiting on your response."
        }

        val repliesChannel = NotificationChannel(
            CHANNEL_REPLIES,
            getString(R.string.notif_channel_replies),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Heads-up alerts when Hermes sends a chat message or Inbox delivery."
        }

        manager.createNotificationChannels(listOf(statusChannel, approvalsChannel, repliesChannel))
    }

    companion object {
        const val CHANNEL_STATUS = "conduit_listener_status"
        const val CHANNEL_APPROVALS = "conduit_needs_you"
        const val CHANNEL_REPLIES = "conduit_replies_v2"
    }
}
