package com.longestpipe.tlp.inspiration

import java.security.MessageDigest

/**
 * Today's item from an archive of [count] items, sorted by path.
 *
 * index = (SHA-256(salt + date) mod count + skips) mod count
 *
 * Same item for the whole period (now one local hour; the key is e.g. "2026-12-14T16"),
 * a different one next period, no network. The salt is random
 * per install, so the order is personal. Skip moves to the next item for the
 * rest of the day only.
 */
object DailyPick {
    /**
     * Rotation (15 Dec): one item a minute, stepping through a per-install shuffled order so every item
     * comes round once per cycle. [order] ranks each item by SHA-256(salt + name); [minute] is minutes
     * since the epoch; skips move the rotation on.
     */
    fun rotation(names: List<String>, salt: String, minute: Long, skips: Int = 0): Int {
        require(names.isNotEmpty())
        val ranked = names.indices.sortedWith(compareBy({ rank(salt + names[it]) }, { names[it] }))
        val pos = Math.floorMod(minute + skips, names.size.toLong()).toInt()
        return ranked[pos]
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
