package com.longestpipe.tlp.morning

import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.longestpipe.tlp.MainActivity
import com.longestpipe.tlp.bridge.BridgeAction
import java.util.Calendar

/**
 * The morning, in order: movement → water → three pages. Not optional: from the start of the
 * morning window until the pages are done, the home shows only the morning, TLP's own rooms close,
 * and only Phone, Notes and Camera open. Nothing is proven: each step has a minimum time, then
 * David says it's done. The window ends on its own (default 04:00–12:00) so it can never lock a day.
 */
object MorningRules {
    val STAGES = listOf("movement", "water", "pages")
    /** Seconds before "done" can be pressed for each step. */
    val MIN_SECONDS = mapOf("movement" to 60, "water" to 30, "pages" to 600)
    const val DONE = 3

    data class State(val day: String, val stage: Int, val since: Long)

    fun inWindow(minute: Int, start: Int, end: Int) =
        if (start == end) false else if (start < end) minute in start until end else minute >= start || minute < end

    /** The morning a moment belongs to (a window that crosses midnight counts from its start). */
    fun dayKey(cal: Calendar, start: Int, end: Int): String {
        val c = cal.clone() as Calendar
        val minute = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        if (start > end && minute < end) c.add(Calendar.DAY_OF_YEAR, -1)
        return "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    fun readyAt(s: State): Long {
        if (s.stage >= DONE || s.since <= 0) return 0
        return s.since + MIN_SECONDS.getValue(STAGES[s.stage]) * 1000L
    }

    /** The next state, or null if that step isn't the current one or its time isn't up. */
    fun advance(s: State, stage: String, now: Long): State? {
        if (s.stage >= DONE || STAGES[s.stage] != stage || s.since <= 0 || now < readyAt(s)) return null
        return State(s.day, s.stage + 1, now)
    }

    /** What may happen from the home page while the morning is on. */
    fun permits(a: BridgeAction) = when (a) {
        is BridgeAction.MorningStep -> true
        is BridgeAction.OpenEssential -> a.target == "camera" || a.target == "calls"
        is BridgeAction.Capture -> a.mode == null || a.mode == "note"
        else -> false
    }
}

object Morning {
    private const val PREFS = "tlp.morning"
    const val DEFAULT_START = 4 * 60
    const val DEFAULT_END = 12 * 60

    private fun p(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun start(c: Context) = p(c).getInt("start", DEFAULT_START)
    fun end(c: Context) = p(c).getInt("end", DEFAULT_END)
    fun setWindow(c: Context, start: Int, end: Int) { p(c).edit().putInt("start", start).putInt("end", end).apply(); Alarm.schedule(c) }

    private fun cal(now: Long) = Calendar.getInstance().apply { timeInMillis = now }
    private fun minute(now: Long) = cal(now).let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }

    fun state(c: Context, now: Long = System.currentTimeMillis()): MorningRules.State {
        val day = MorningRules.dayKey(cal(now), start(c), end(c))
        val pr = p(c)
        return if (pr.getString("day", null) == day) MorningRules.State(day, pr.getInt("stage", 0), pr.getLong("since", 0))
        else MorningRules.State(day, 0, 0)
    }

    private fun save(c: Context, s: MorningRules.State) =
        p(c).edit().putString("day", s.day).putInt("stage", s.stage).putLong("since", s.since).apply()

    fun active(c: Context, now: Long = System.currentTimeMillis()) =
        MorningRules.inWindow(minute(now), start(c), end(c)) && state(c, now).stage < MorningRules.DONE

    /** The home is showing the morning: the current step's clock starts now if it hasn't. */
    fun shown(c: Context, now: Long = System.currentTimeMillis()): MorningRules.State {
        val s = state(c, now)
        if (s.since > 0 || s.stage >= MorningRules.DONE) return s
        return s.copy(since = now).also { save(c, it) }
    }

    fun advance(c: Context, stage: String, now: Long = System.currentTimeMillis()): Boolean {
        val next = MorningRules.advance(state(c, now), stage, now) ?: return false
        save(c, next); Quiet.sync(c); return true
    }

    /** Minutes until the window ends (to re-check the home then). */
    fun msUntilEnd(c: Context, now: Long = System.currentTimeMillis()): Long {
        val m = minute(now); val e = end(c)
        val mins = ((e - m) % 1440 + 1440) % 1440
        val cl = cal(now); val secs = cl.get(Calendar.SECOND) * 1000L + cl.get(Calendar.MILLISECOND)
        return mins * 60_000L - secs + 1_000L
    }

    fun json(c: Context, now: Long = System.currentTimeMillis()): String {
        val o = org.json.JSONObject()
        val on = active(c, now)
        o.put("active", on)
        if (on) {
            val s = shown(c, now)
            o.put("stage", MorningRules.STAGES[s.stage]); o.put("step", s.stage)
            o.put("readyAt", MorningRules.readyAt(s)); o.put("now", now)
            o.put("quiet", Quiet.allowed(c))
        }
        return o.toString()
    }

    /** TLP's own rooms close while the morning is on (Notes stays). */
    fun guard(a: Activity): Boolean {
        if (!active(a)) return false
        a.startActivity(Intent(a, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        a.finish(); return true
    }
}

/**
 * Hides notifications during the morning with Android's own Do Not Disturb: calls (and repeat
 * callers) and alarms still come through; everything else is held out of the shade, the status bar
 * and the lock screen, and appears again when the pages are done. Needs "Do Not Disturb access"
 * for TLP, granted by David. His own settings are saved and put back exactly.
 */
object Quiet {
    private const val PREFS = "tlp.quiet"
    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)
    private fun p(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun allowed(c: Context) = try { nm(c).isNotificationPolicyAccessGranted } catch (_: Exception) { false }
    fun engaged(c: Context) = p(c).getBoolean("engaged", false)

    fun sync(c: Context) { if (Morning.active(c)) engage(c) else release(c) }

    fun engage(c: Context) {
        if (engaged(c) || !allowed(c)) return
        val n = nm(c)
        try {
            val old = n.notificationPolicy
            p(c).edit().putBoolean("engaged", true)
                .putInt("filter", n.currentInterruptionFilter)
                .putInt("cats", old.priorityCategories).putInt("calls", old.priorityCallSenders)
                .putInt("msgs", old.priorityMessageSenders).putInt("fx", old.suppressedVisualEffects)
                .putInt("conv", if (Build.VERSION.SDK_INT >= 30) old.priorityConversationSenders else 0)
                .commit()
            var cats = NotificationManager.Policy.PRIORITY_CATEGORY_CALLS or NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS
            var fx = @Suppress("DEPRECATION") (NotificationManager.Policy.SUPPRESSED_EFFECT_SCREEN_ON or NotificationManager.Policy.SUPPRESSED_EFFECT_SCREEN_OFF)
            if (Build.VERSION.SDK_INT >= 28) {
                cats = cats or NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS or NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA or
                    NotificationManager.Policy.PRIORITY_CATEGORY_SYSTEM
                fx = NotificationManager.Policy.SUPPRESSED_EFFECT_FULL_SCREEN_INTENT or NotificationManager.Policy.SUPPRESSED_EFFECT_LIGHTS or
                    NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK or NotificationManager.Policy.SUPPRESSED_EFFECT_STATUS_BAR or
                    NotificationManager.Policy.SUPPRESSED_EFFECT_BADGE or NotificationManager.Policy.SUPPRESSED_EFFECT_AMBIENT or
                    NotificationManager.Policy.SUPPRESSED_EFFECT_NOTIFICATION_LIST
            }
            n.notificationPolicy = NotificationManager.Policy(cats, NotificationManager.Policy.PRIORITY_SENDERS_ANY,
                NotificationManager.Policy.PRIORITY_SENDERS_STARRED, fx)
            n.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        } catch (_: Exception) { /* access withdrawn: nothing held */ }
    }

    fun release(c: Context) {
        if (!engaged(c)) return
        val pr = p(c)
        if (allowed(c)) try {
            val n = nm(c)
            n.notificationPolicy = if (Build.VERSION.SDK_INT >= 30)
                NotificationManager.Policy(pr.getInt("cats", 0), pr.getInt("calls", 0), pr.getInt("msgs", 0), pr.getInt("fx", 0), pr.getInt("conv", 0))
            else NotificationManager.Policy(pr.getInt("cats", 0), pr.getInt("calls", 0), pr.getInt("msgs", 0), pr.getInt("fx", 0))
            val f = pr.getInt("filter", NotificationManager.INTERRUPTION_FILTER_ALL)
            n.setInterruptionFilter(if (f == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) NotificationManager.INTERRUPTION_FILTER_ALL else f)
        } catch (_: Exception) { }
        pr.edit().putBoolean("engaged", false).apply()
    }
}

/** Wakes at the start and end of the morning window (and after a restart) to hold or release notifications. */
class Alarm : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        Quiet.sync(c)
        schedule(c)
    }

    companion object {
        fun schedule(c: Context) {
            val am = c.getSystemService(AlarmManager::class.java) ?: return
            val pi = PendingIntent.getBroadcast(c, 7, Intent(c, Alarm::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val now = System.currentTimeMillis()
            val next = listOf(Morning.start(c), Morning.end(c)).minOf { at(now, it) }
            am.cancel(pi)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
        }

        /** The next time (after now) the clock reads [minute]. */
        private fun at(now: Long, minute: Int): Long {
            val c = Calendar.getInstance().apply {
                timeInMillis = now; set(Calendar.HOUR_OF_DAY, minute / 60); set(Calendar.MINUTE, minute % 60)
                set(Calendar.SECOND, 5); set(Calendar.MILLISECOND, 0)
            }
            if (c.timeInMillis <= now) c.add(Calendar.DAY_OF_YEAR, 1)
            return c.timeInMillis
        }
    }
}
