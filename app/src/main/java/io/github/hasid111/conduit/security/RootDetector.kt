package io.github.hasid111.conduit.security

import android.content.Context
import android.content.pm.PackageManager
import java.io.File

/**
 * Basic root / integrity detection for Conduit Android.
 *
 * Checks common indicators of a rooted or tampered device. Returns true if any
 * indicator is found. Not a guarantee — a sophisticated attacker can bypass
 * each check — but raises the cost of running Conduit on a compromised device.
 */
object RootDetector {

    private const val TAG = "RootDetector"

    /**
     * Returns true if the device shows signs of being rooted or tampered.
     */
    fun isRooted(context: Context): Boolean {
        return checkBuildTags()
            || checkRootManagementApps(context)
            || checkRootBinaries()
            || checkRootFiles()
            || checkDebuggable(context)
    }

    internal fun checkBuildTags(): Boolean {
        return "test-keys".equals(android.os.Build.TAGS, ignoreCase = true)
    }

    internal fun checkDebuggable(context: Context): Boolean {
        return context.applicationInfo.flags and
            android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
    }

    internal fun checkRootManagementApps(context: Context): Boolean {
        val packageManager = context.packageManager
        val rootAppPackages = listOf(
            "com.noshufou.android.su",
            "com.noshufou.android.su.elite",
            "eu.chainfire.supersu",
            "com.koushikdutta.superuser",
            "com.thirdparty.superuser",
            "com.yellowes.su",
            "com.topjohnwu.magisk",
        )
        return rootAppPackages.any { pkg ->
            try {
                packageManager.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
                true
            } catch (e: PackageManager.NameNotFoundException) {
                false
            }
        }
    }

    internal fun checkRootBinaries(): Boolean {
        val rootBinaryPaths = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/system/su",
            "/system/bin/.ext/.su",
            "/system/usr/we-need-root/su",
        )
        return rootBinaryPaths.any { File(it).exists() }
    }

    internal fun checkRootFiles(): Boolean {
        val rootFiles = listOf(
            "/system/app/Superuser.apk",
            "/system/xbin/daemonsu",
            "/system/etc/init.d/99SuperSUDaemon",
        )
        return rootFiles.any { File(it).exists() }
    }
}
