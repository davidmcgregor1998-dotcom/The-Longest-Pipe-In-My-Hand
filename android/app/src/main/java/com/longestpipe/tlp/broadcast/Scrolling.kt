package com.longestpipe.tlp.broadcast

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import java.util.Calendar

/**
 * Scrolling apps (David, 15 Dec): Instagram, TikTok, YouTube, X, Reddit and anything else he scrolls
 * on. They are hidden from Apps; the way in from TLP is Broadcast, through a prayer that grows with
 * the day's use. Android's own routes (recents, notifications) can't be stopped without overlays or
 * accessibility, which stay ruled out; with Usage access on, those minutes still count.
 */
object Scrolling {
    val DEFAULTS = setOf(
        "com.instagram.android", "com.instagram.barcelona", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.google.android.youtube", "com.twitter.android", "com.reddit.frontpage", "com.facebook.katana",
        "com.snapchat.android", "com.pinterest",
    )
    private fun p(c: Context) = c.getSharedPreferences("tlp.scrolling", Context.MODE_PRIVATE)

    fun packages(c: Context): Set<String> =
        (DEFAULTS + (p(c).getStringSet("added", emptySet()) ?: emptySet())) - (p(c).getStringSet("removed", emptySet()) ?: emptySet())

    fun isScrolling(c: Context, pkg: String) = pkg in packages(c)

    fun mark(c: Context, pkg: String, scrolling: Boolean) {
        val added = (p(c).getStringSet("added", emptySet()) ?: emptySet()).toMutableSet()
        val removed = (p(c).getStringSet("removed", emptySet()) ?: emptySet()).toMutableSet()
        if (scrolling) { added += pkg; removed -= pkg } else { removed += pkg; added -= pkg }
        p(c).edit().putStringSet("added", added).putStringSet("removed", removed).apply()
    }

    // --- How much today -----------------------------------------------------------------

    fun usageAccess(c: Context): Boolean = try {
        val ops = c.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        mode == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) { false }

    fun midnight(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Minutes in scrolling apps today: every route if Usage access is on, else TLP's own sessions. */
    fun minutesToday(c: Context): Int {
        val since = midnight(); val now = System.currentTimeMillis()
        if (usageAccess(c)) try {
            val um = c.getSystemService(UsageStatsManager::class.java)
            val ev = um.queryEvents(since, now); val e = UsageEvents.Event(); val list = ArrayList<Usage.Event>()
            val pk = packages(c)
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e)
                if (e.packageName !in pk) continue
                @Suppress("DEPRECATION")
                val kind = when (e.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> Usage.Kind.START
                    UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> Usage.Kind.STOP
                    else -> null
                } ?: continue
                list += Usage.Event(e.packageName, kind, e.timeStamp)
            }
            return (Usage.foregroundMs(list, since, now) / 60_000L).toInt()
        } catch (_: Exception) { }
        val sessions = BroadcastSession.log(c).recent(200).filter { it.endMs >= since }
            .sumOf { (it.endMs - maxOf(it.startMs, since)).coerceAtLeast(0) }
        val live = BroadcastSession.liveMs(c, since)
        return ((sessions + live) / 60_000L).toInt()
    }
}

/** Pure, unit-tested: usage-event folding, escalation and the prayer code. */
object Usage {
    enum class Kind { START, STOP }
    data class Event(val pkg: String, val kind: Kind, val t: Long)

    /** Total foreground time from START/STOP pairs per app, clipped to [from, to]; an open start runs to [to]. */
    fun foregroundMs(events: List<Event>, from: Long, to: Long): Long {
        val open = HashMap<String, Long>(); var total = 0L
        for (e in events.sortedBy { it.t }) when (e.kind) {
            Kind.START -> open.putIfAbsent(e.pkg, maxOf(e.t, from))
            Kind.STOP -> open.remove(e.pkg)?.let { s -> total += (minOf(e.t, to) - s).coerceAtLeast(0) }
        }
        open.values.forEach { s -> total += (to - s).coerceAtLeast(0) }
        return total
    }

    /** 0..4: the more scrolled today, the longer the prayer stays and the more of it must be typed. */
    fun level(minutes: Int): Int = when { minutes < 10 -> 0; minutes < 30 -> 1; minutes < 60 -> 2; minutes < 120 -> 3; else -> 4 }
    val READ_SECONDS = intArrayOf(8, 20, 40, 75, 120)
    val CODE_WORDS = intArrayOf(2, 3, 5, 7, 10)

    /** Visible cost on the home, 0..1 (fog and grey); two hours is the most it shows. */
    fun cost(minutes: Int): Float = (minutes / 120f).coerceIn(0f, 1f)

    /** Words as shown: letters, digits and apostrophes (straight or curly) held together. */
    fun words(text: String): List<String> = Regex("[\\p{L}\\p{M}\\p{N}'’‘ʼ]+").findAll(text).map { it.value }.toList()

    /**
     * A word as compared: lower case, accents off, apostrophes dropped — so "Lord’s", "Lord's" and
     * "Lords" are the same, and so are "ā" and "a".
     */
    fun norm(w: String): String = java.text.Normalizer.normalize(w.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace(Regex("['’‘ʼ]"), "")

    /** Can this be typed on an ordinary keyboard? (Mostly Latin letters once accents are off.) */
    fun typeable(text: String): Boolean {
        val letters = norm(text).filter { it.isLetter() }
        if (letters.isEmpty()) return false
        return letters.count { it in 'a'..'z' } >= letters.length * 0.97
    }

    /**
     * The code: [n] consecutive words that follow a cue, so they can only be found by reading.
     * The cue is chosen (and lengthened up to five words) so it appears only once in the prayer —
     * litanies repeat themselves. Returns (cue, answer) or null if the text is too short.
     */
    fun code(text: String, n: Int, seed: Long): Pair<String, String>? {
        val w = words(text); val k = w.map(::norm)
        if (w.size < 2 + n) return null
        fun count(from: Int, len: Int): Int {
            val cue = k.subList(from, from + len); var c = 0
            for (j in 0..k.size - len) if (k.subList(j, j + len) == cue) c++
            return c
        }
        val starts = (2..(w.size - n)).toList()
        val first = Math.floorMod(seed, starts.size.toLong()).toInt()
        for (len in 2..5) {
            for (step in starts.indices) {
                val i = starts[(first + step) % starts.size]
                if (i - len < 0) continue
                if (count(i - len, len) == 1) return w.subList(i - len, i).joinToString(" ") to w.subList(i, i + n).joinToString(" ")
            }
        }
        val i = starts[first]
        return w.subList(i - 2, i).joinToString(" ") to w.subList(i, i + n).joinToString(" ")
    }

    /**
     * Right if the same letters come in the same order: spaces, punctuation, capitals, accents
     * and apostrophes don't matter, and "ever-lasting" may be typed "everlasting".
     */
    fun matches(typed: String, answer: String): Boolean {
        val t = words(typed).joinToString("") { norm(it) }
        return t.isNotEmpty() && t == words(answer).joinToString("") { norm(it) }
    }
}
