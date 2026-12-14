package com.longestpipe.tlp.safety

import android.content.Context

/**
 * Stops a crash loop from making the phone's home screen unusable. Each start of
 * the home is recorded; a start counts as healthy once the page has been on screen
 * for [HEALTHY_AFTER_MS]. [LIMIT] unhealthy starts within [WINDOW_MS] → safe mode
 * (the native fallback screen with Apps and the essentials, no web page).
 */
object CrashGuard {
    const val WINDOW_MS = 120_000L
    const val LIMIT = 3
    const val HEALTHY_AFTER_MS = 15_000L

    /** Pure: the recent unhealthy starts after adding [now]. */
    fun record(previous: List<Long>, now: Long): List<Long> =
        (previous.filter { now - it in 0..WINDOW_MS } + now).takeLast(10)

    /** Pure: should this start go straight to safe mode? */
    fun tooMany(starts: List<Long>, now: Long): Boolean = starts.count { now - it in 0..WINDOW_MS } >= LIMIT

    private fun prefs(c: Context) = c.getSharedPreferences("tlp.safety", Context.MODE_PRIVATE)

    private fun load(c: Context): List<Long> =
        prefs(c).getString("starts", "")!!.split(',').mapNotNull { it.toLongOrNull() }

    /** Call once per home start. Returns true if this start should be safe mode. */
    fun onStart(c: Context, now: Long = System.currentTimeMillis()): Boolean {
        val starts = record(load(c), now)
        prefs(c).edit().putString("starts", starts.joinToString(",")).commit() // commit: must survive a crash
        return tooMany(starts, now)
    }

    fun markHealthy(c: Context) {
        prefs(c).edit().remove("starts").apply()
    }
}
