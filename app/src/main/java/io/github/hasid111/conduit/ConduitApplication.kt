package io.github.hasid111.conduit

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.util.Base64
import java.security.MessageDigest
import io.github.hasid111.conduit.data.local.ConduitDatabase
import io.github.hasid111.conduit.data.local.CrashLogStore
import io.github.hasid111.conduit.data.local.SecureCredentialStore
import io.github.hasid111.conduit.data.network.HermesAuthClient
import io.github.hasid111.conduit.data.network.HermesGatewayClient
import io.github.hasid111.conduit.data.repository.ConduitRepository
import io.github.hasid111.conduit.security.RootDetector
import com.google.firebase.FirebaseApp

class ConduitApplication : Application() {

    lateinit var repository: ConduitRepository
        private set

    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
        verifyAppSignatureOrExit()
        checkRootedOrExit()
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

        /**
         * Expected SHA-512 fingerprint of the app's signing certificate.
         * Haz must set this to the fingerprint of the certificate used to sign
         * release/debug builds. Compute with:
         *   keytool -printcert -jarfile app-release.apk | grep SHA-512
         * If left empty, signature verification is bypassed (not recommended for
         * production builds).
         */
        const val EXPECTED_SIGNING_FINGERPRINT_SHA512 = "BpAr2woBDZ1kSS2GVj24jIY2oo1w/9zjaj13EQaCvkY/+vs/VtM0hCgz8InKa/2WKUN7fBtf2R+ZmTcJCOnOSg=="
    }

    /**
     * Verifies the installed package's signing certificate against the expected
     * fingerprint. Aborts the process if the signatures don't match, preventing
     * a tampered or re-signed APK from running.
     */
    private fun verifyAppSignatureOrExit() {
        val expected = EXPECTED_SIGNING_FINGERPRINT_SHA512.takeIf { it.isNotBlank() }
        if (expected == null) return // Verification not configured; skip.

        val packageName = packageName
        val info = try {
            packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } catch (e: PackageManager.NameNotFoundException) {
            return
        }
        val signatures: Array<Signature>? = info?.signatures

        if (signatures == null || signatures.isEmpty()) {
            throw SecurityException("No signing certificates found for $packageName")
        }

        val actualFingerprints = signatures.map { sig ->
            val digest = MessageDigest.getInstance("SHA-512").digest(sig.toByteArray())
            Base64.encodeToString(digest, Base64.NO_WRAP)
        }.toSet()

        if (!actualFingerprints.contains(expected.lowercase())) {
            throw SecurityException(
                "App signature verification failed. Expected fingerprint $expected " +
                    "but found $actualFingerprints. The APK may be tampered or re-signed."
            )
        }
    }

    /**
     * Refuses to run on a rooted/tampered device in release builds.
     * Debug builds log a warning instead of blocking (developers often root).
     */
    private fun checkRootedOrExit() {
        if (RootDetector.isRooted(this)) {
            val msg = "Device appears to be rooted or tampered. Conduit may not be safe to run."
            if (BuildConfig.DEBUG) {
                android.util.Log.w("Conduit", msg)
            } else {
                throw SecurityException(msg)
            }
        }
    }
}
