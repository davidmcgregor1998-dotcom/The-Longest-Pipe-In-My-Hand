package com.longestpipe.tlp.broadcast

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.widget.Toast
import com.longestpipe.tlp.apps.AppCatalog
import com.longestpipe.tlp.apps.AppEntry

/**
 * A deliberate, finite session in one chosen social app (issue #4, stage 1).
 *
 * Start: choose 10/20/30 minutes on the Broadcast terminal; the chosen app opens.
 * End: a notification when time is up, which taps straight back to the home screen.
 * Nothing is blocked, hidden or locked; the app can be left or reopened freely.
 * Uses an inexact alarm (no exact-alarm permission); it fires within about a minute.
 */
object BroadcastSession {
    private const val PREFS = "tlp.broadcast"
    const val CHANNEL = "broadcast_end"
    const val NOTIFICATION_ID = 40

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun app(c: Context): ComponentName? =
        prefs(c).getString("app", null)?.let(ComponentName::unflattenFromString)

    fun appLabel(c: Context): String? = prefs(c).getString("appLabel", null)

    private fun setApp(c: Context, e: AppEntry) {
        prefs(c).edit().putString("app", e.component.flattenToString()).putString("appLabel", e.label).apply()
    }

    fun endsAt(c: Context): Long = prefs(c).getLong("endsAt", 0L)

    fun minutesLeft(c: Context): Int? {
        val left = endsAt(c) - System.currentTimeMillis()
        return if (left > 0) ((left + 59_999) / 60_000).toInt() else null
    }

    /** From the Broadcast terminal. Asks which app the first time. */
    fun start(activity: Activity, minutes: Int) {
        val chosen = app(activity)
        if (chosen == null || !installed(activity, chosen)) {
            chooseApp(activity) { start(activity, minutes) }
            return
        }
        askNotificationsIfNeeded(activity)
        val endsAt = System.currentTimeMillis() + minutes * 60_000L
        prefs(activity).edit().putLong("endsAt", endsAt).apply()
        val am = activity.getSystemService(AlarmManager::class.java)
        am.setWindow(AlarmManager.RTC_WAKEUP, endsAt, 60_000L, endIntent(activity))
        Toast.makeText(activity, "BROADCAST · $minutes MIN · ${appLabel(activity) ?: ""}".uppercase(), Toast.LENGTH_SHORT).show()
        AppCatalog.launch(activity, AppEntry(appLabel(activity) ?: "", chosen, Process.myUserHandle()))
    }

    fun end(c: Context) {
        prefs(c).edit().putLong("endsAt", 0L).apply()
        c.getSystemService(AlarmManager::class.java).cancel(endIntent(c))
        c.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    /** Lists installed apps; the choice is remembered until changed from the Apps chamber. */
    fun chooseApp(activity: Activity, then: (() -> Unit)? = null) {
        val apps = AppCatalog.load(activity).filter { it.user == Process.myUserHandle() }
        AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_NoActionBar)
            .setTitle("Which app is your broadcast?")
            .setItems(apps.map { it.label }.toTypedArray()) { _, i ->
                setApp(activity, apps[i])
                then?.invoke()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun installed(c: Context, cn: ComponentName) = try {
        c.packageManager.getActivityInfo(cn, 0); true
    } catch (_: PackageManager.NameNotFoundException) { false }

    private fun askNotificationsIfNeeded(a: Activity) {
        if (Build.VERSION.SDK_INT >= 33 &&
            a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            // Only used for the time's-up message. If declined, sessions still start.
            a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 41)
        }
    }

    private fun endIntent(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 0, Intent(c, BroadcastEndReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun ensureChannel(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Broadcast time's up", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "One message when a broadcast session you started has ended"
                    enableVibration(true)
                },
            )
        }
    }
}
