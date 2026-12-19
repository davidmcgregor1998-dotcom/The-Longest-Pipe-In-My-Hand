package com.longestpipe.tlp.inspiration

import java.security.MessageDigest

/** Rotation for the wallet. The older daily index remains available for other callers. */
object DailyPick {
    fun browseOffset(position: Long, minute: Long, direction: Int, count: Int): Int {
        require(direction == -1 || direction == 1)
        require(count > 0)
        return Math.floorMod(position + direction - minute, count.toLong()).toInt()
    }

    /**
     * Rotation: one item a minute, stepping through a per-install order so every item comes round once
     * per cycle. [minute] is minutes since the epoch; skips move the rotation on.
     */
    fun rotation(names: List<String>, salt: String, minute: Long, skips: Int = 0): Int {
        require(names.isNotEmpty())
        val ranked = order(names, salt)
        return ranked[Math.floorMod(minute + skips, names.size.toLong()).toInt()]
    }

    /**
     * The cycle order (19 Dec: "similar pictures every time"). Each folder's items are shuffled, then
     * spread evenly through the whole cycle, so neighbouring minutes come from different folders and a
     * big folder of near-identical shots can't clump. Item k of a folder of n sits at (k + jitter) / n.
     */
    fun order(names: List<String>, salt: String): List<Int> {
        val key = DoubleArray(names.size)
        names.indices.groupBy { names[it].substringBeforeLast('/', "") }.values.forEach { group ->
            val n = group.size.toDouble()
            group.sortedWith(compareBy({ rank(salt + names[it]) }, { names[it] })).forEachIndexed { k, i ->
                val jitter = (rank("$salt~${names[i]}") ushr 11).toDouble() / (1L shl 53).toDouble()
                key[i] = (k + jitter) / n
            }
        }
        return names.indices.sortedWith(compareBy({ key[it] }, { names[it] }))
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
