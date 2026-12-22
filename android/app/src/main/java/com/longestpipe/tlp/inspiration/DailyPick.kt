package com.longestpipe.tlp.inspiration

import java.security.MessageDigest

/** Rotation for the wallet. The older daily index remains available for other callers. */
object DailyPick {
    fun browseOffset(position: Long, minute: Long, direction: Int, count: Int): Int {
        require(direction == -1 || direction == 1)
        require(count > 0)
        // exact, not wrapped: with a fresh shuffle each time round, wrapping could land in another round
        return (position + direction - minute).coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
    }

    /**
     * Rotation: one item a minute, in a random order that shows everything once, then a fresh random
     * order for the next time round (22 Dec: "randomised"). [minute] is minutes since the epoch; skips
     * move it on. The same position always gives the same item, so back and forward work.
     */
    fun rotation(names: List<String>, salt: String, minute: Long, skips: Int = 0): Int {
        require(names.isNotEmpty())
        val p = minute + skips
        val n = names.size.toLong()
        return shuffle(names.size, salt, Math.floorDiv(p, n))[Math.floorMod(p, n).toInt()]
    }

    /** A random order of 0 until [n] for one time round the collection ([cycle]). */
    fun shuffle(n: Int, salt: String, cycle: Long): IntArray {
        val a = IntArray(n) { it }
        val r = java.util.Random(rank("$salt#$cycle"))
        for (i in n - 1 downTo 1) { val j = r.nextInt(i + 1); val t = a[i]; a[i] = a[j]; a[j] = t }
        return a
    }

    private fun rank(s: String): Long {
        val h = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        var v = 0L
        for (i in 0 until 8) v = (v shl 8) or (h[i].toLong() and 0xff)
        return v xor Long.MIN_VALUE // unsigned order
    }

    fun index(count: Int, salt: String, date: String, skips: Int = 0): Int {
        require(count > 0)
        val h = MessageDigest.getInstance("SHA-256").digest((salt + date).toByteArray(Charsets.UTF_8))
        var v = 0L
        for (i in 0 until 8) v = (v shl 8) or (h[i].toLong() and 0xff)
        val base = java.lang.Long.remainderUnsigned(v, count.toLong()).toInt()
        return Math.floorMod(base + skips, count)
    }
}
