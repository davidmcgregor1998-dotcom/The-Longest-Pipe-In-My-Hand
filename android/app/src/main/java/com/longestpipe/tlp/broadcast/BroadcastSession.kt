package com.longestpipe.tlp.broadcast

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import com.longestpipe.tlp.apps.AppCatalog
import com.longestpipe.tlp.apps.AppChoice
import com.longestpipe.tlp.apps.AppEntry
import com.longestpipe.tlp.apps.AppRole
import java.io.File

/**
 * A deliberate, finite session in one chosen app (issues #4 and #13).
 *
 * This is an intention with a little friction, not a blocker: nothing is hidden,
 * locked or blocked, and the app stays reachable from the Apps chamber at any time.
 * The session is started explicitly on the terminal; when the time is up, one
 * notification taps straight back home. Every session is logged locally.
 * Uses an inexact alarm (no exact-alarm permission); it fires within about a minute.
 */
object BroadcastSession {
    private const val PREFS = "tlp.broadcast"
    const val CHANNEL = "broadcast_end"
    const val NOTIFICATION_ID = 40
    const val REQ_NOTIFY = 41
    val DURATIONS = listOf(10, 20, 30)

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun log(c: Context) = SessionLog(File(c.filesDir, "broadcast/sessions.jsonl"))

    fun appLabel(c: Context): String? = AppChoice.label(c, AppRole.BROADCAST)

    fun endsAt(c: Context): Long = prefs(c).getLong("endsAt", 0L)

    fun active(c: Context): Boolean = endsAt(c) > System.currentTimeMillis()

    fun minutesLeft(c: Context): Int? {
        val left = endsAt(c) - System.currentTimeMillis()
        return if (left > 0) ((left + 59_999) / 60_000).toInt() else null
    }

    /** Milliseconds of the running session since [since] (0 if none). */
    fun liveMs(c: Context, since: Long): Long {
        val started = prefs(c).getLong("startedAt", 0L); val ends = endsAt(c)
        if (started <= 0L || ends <= 0L) return 0L
        return (minOf(System.currentTimeMillis(), ends) - maxOf(started, since)).coerceAtLeast(0L)
    }

    /** Explicit start from the terminal. Returns false if no app is chosen or it's unavailable. */
    fun start(a: Activity, minutes: Int): Boolean {
        val cn = AppChoice.component(a, AppRole.BROADCAST) ?: return false
        if (!AppChoice.installed(a, cn)) return false
        if (active(a)) finish(a, SessionLog.Ended.REPLACED)
        val now = System.currentTimeMillis()
        val endsAt = now + minutes * 60_000L
        prefs(a).edit().putLong("startedAt", now).putLong("endsAt", endsAt).putInt("planned", minutes).apply()
        a.getSystemService(AlarmManager::class.java).setWindow(AlarmManager.RTC_WAKEUP, endsAt, 60_000L, endIntent(a))
        return reopen(a)
    }

    /** Back into the session's app (the terminal's RETURN button). */
    fun reopen(a: Activity): Boolean {
        val cn = AppChoice.component(a, AppRole.BROADCAST) ?: return false
        return AppCatalog.launch(a, AppEntry(appLabel(a) ?: "", cn, Process.myUserHandle()))
    }

    /** Ends the current session (explicitly, by time-up, or because a new one started) and logs it. */
    fun finish(c: Context, how: SessionLog.Ended) {
        val p = prefs(c)
        val started = p.getLong("startedAt", 0L)
        val endsAt = p.getLong("endsAt", 0L)
        if (started > 0L && endsAt > 0L) {
            val end = if (how == SessionLog.Ended.TIME_UP) endsAt else minOf(System.currentTimeMillis(), endsAt)
            try {
                log(c).append(SessionLog.Session(appLabel(c) ?: "?", p.getInt("planned", 0), started, end, how))
            } catch (_: Exception) { }
        }
        p.edit().putLong("startedAt", 0L).putLong("endsAt", 0L).apply()
        c.getSystemService(AlarmManager::class.java).cancel(endIntent(c))
        if (how != SessionLog.Ended.TIME_UP) c.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    /** Back-compat for the Apps chamber's "end now" row. */
    fun end(c: Context) = finish(c, SessionLog.Ended.FINISHED_EARLY)

    fun needsNotificationPermission(c: Context) =
        Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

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
