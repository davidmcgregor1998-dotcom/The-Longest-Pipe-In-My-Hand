package com.longestpipe.tlp.apps

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserHandle
import android.util.Log

data class AppEntry(
    val label: String,
    val component: ComponentName,
    val user: UserHandle,
    /** Kept for loading the real installed icon (badged for a work profile). */
    val info: LauncherActivityInfo? = null,
) {
    fun icon(): Drawable? = try { info?.getBadgedIcon(0) } catch (_: Exception) { null }
}

/**
 * Installed, launchable apps via LauncherApps. Covers the main user and any
 * managed (work) profile. Nothing is launched that LauncherApps did not resolve.
 */
object AppCatalog {
    private const val TAG = "TLP/AppCatalog"

    fun load(context: Context): List<AppEntry> {
        val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return emptyList()
        val pm = context.packageManager
        val me = Process.myUserHandle()
        return launcherApps.profiles.flatMap { user ->
            launcherApps.getActivityList(null, user).map { info ->
                val base = info.label?.toString().orEmpty().ifBlank { info.componentName.packageName }
                val label = if (user == me) base else pm.getUserBadgedLabel(base, user).toString()
                AppEntry(label, info.componentName, user, info)
            }
        }
            .filterNot { it.component.packageName == context.packageName && it.user == me }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    fun launch(context: Context, entry: AppEntry): Boolean {
        val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return false
        return try {
            launcherApps.startMainActivity(entry.component, entry.user, null, null)
            true
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "launch failed", e); false
        } catch (e: SecurityException) {
            Log.w(TAG, "launch refused", e); false
        }
    }

    /** Launch by package name, preferring the current user's copy. */
    fun launchPackage(context: Context, packageName: String): Boolean {
        val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return false
        val me = Process.myUserHandle()
        val users = launcherApps.profiles.sortedBy { if (it == me) 0 else 1 }
        for (user in users) {
            val info = launcherApps.getActivityList(packageName, user).firstOrNull() ?: continue
            return launch(context, AppEntry(info.label.toString(), info.componentName, user))
        }
        return false
    }

    fun openDetails(context: Context, entry: AppEntry) {
        val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return
        try {
            launcherApps.startAppDetailsActivity(entry.component, entry.user, null, null)
        } catch (e: RuntimeException) {
            Log.w(TAG, "details failed", e)
        }
    }
}
