package com.longestpipe.tlp.capture

import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/** Pure helpers behind the voice memos screen (unit-tested on the JVM). */
object RecordingNames {
    private val DEFAULT = Regex("^voice-(\\d{8})-(\\d{6})$")
    private const val MAX = 60

    /**
     * Turns a typed title into a safe file name stem: letters (any language),
     * digits, spaces and . _ - only; trimmed; at most 60 characters.
     * Blank or nothing usable → null.
     */
    fun sanitize(title: String): String? {
        val cleaned = title.map { ch -> if (ch.isLetterOrDigit() || ch == ' ' || ch == '.' || ch == '_' || ch == '-') ch else ' ' }
            .joinToString("")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '.')
            .take(MAX)
            .trim()
        return cleaned.ifEmpty { null }
    }

    /** [stem], or "[stem] 2", "[stem] 3"… so it doesn't collide with [taken] (case-insensitive). */
    fun unique(stem: String, taken: Set<String>): String {
        val lower = taken.map { it.lowercase(Locale.ROOT) }.toSet()
        if (stem.lowercase(Locale.ROOT) !in lower) return stem
        var n = 2
        while ("$stem $n".lowercase(Locale.ROOT) in lower) n++
        return "$stem $n"
    }

    /** What the list shows: a typed name as-is; an untitled one as its date and time. */
    fun display(stem: String): String {
        val m = DEFAULT.matchEntire(stem) ?: return stem
        return try {
            val d = SimpleDateFormat("yyyyMMddHHmmss", Locale.UK).parse(m.groupValues[1] + m.groupValues[2])!!
            "Recording · " + SimpleDateFormat("d MMM HH:mm", Locale.UK).format(d)
        } catch (_: Exception) { stem }
    }

    fun isUntitled(stem: String) = DEFAULT.matches(stem)
}

/**
 * Builds a fixed-width waveform (peak per bucket, 0..1) from a PCM stream of
 * unknown length: peaks are collected at a fine resolution, then folded into
 * [buckets] at the end.
 */
class PeakAccumulator(private val buckets: Int, private val framesPerChunk: Int = 256) {
    private val chunkPeaks = ArrayList<Float>()
    private var current = 0
    private var inChunk = 0

    /** Feeds interleaved 16-bit samples. */
    fun add(samples: ShortArray, count: Int, channels: Int) {
        var i = 0
        while (i + channels - 1 < count) {
            var frame = 0
            for (c in 0 until channels) frame = max(frame, abs(samples[i + c].toInt()))
            if (frame > current) current = frame
            inChunk++
            if (inChunk >= framesPerChunk) flushChunk()
            i += channels
        }
    }

    private fun flushChunk() {
        chunkPeaks.add(current / 32768f)
        current = 0
        inChunk = 0
    }

    fun result(): FloatArray {
        if (inChunk > 0) flushChunk()
        val out = FloatArray(buckets)
        if (chunkPeaks.isEmpty()) return out
        for (b in 0 until buckets) {
            val from = b * chunkPeaks.size / buckets
            val to = max(from + 1, (b + 1) * chunkPeaks.size / buckets)
            var p = 0f
            for (k in from until minOf(to, chunkPeaks.size)) p = max(p, chunkPeaks[k])
            out[b] = p
        }
        // Normalise so quiet recordings still read clearly, but never amplify silence.
        val loudest = out.maxOrNull() ?: 0f
        if (loudest > 0.02f) for (b in out.indices) out[b] = (out[b] / loudest).coerceIn(0f, 1f)
        return out
    }
}

/** Trim selection as fractions of the recording, kept sane. */
object TrimRange {
    const val MIN_MS = 500L

    /** Converts handle fractions to microseconds, ordered and at least [MIN_MS] long. Null if impossible. */
    fun toMicros(startFrac: Float, endFrac: Float, durationMs: Long): Pair<Long, Long>? {
        if (durationMs < MIN_MS) return null
        val a = startFrac.coerceIn(0f, 1f)
        val b = endFrac.coerceIn(0f, 1f)
        var s = (minOf(a, b) * durationMs).toLong()
        var e = (maxOf(a, b) * durationMs).toLong()
        if (e - s < MIN_MS) {
            e = minOf(durationMs, s + MIN_MS)
            s = maxOf(0L, e - MIN_MS)
        }
        return s * 1000 to e * 1000
    }

    fun isWhole(startFrac: Float, endFrac: Float) = startFrac <= 0.001f && endFrac >= 0.999f
}

/** Recently Deleted keeps recordings for 30 days, like Voice Memos. */
object DeletedPolicy {
    const val KEEP_MS = 30L * 24 * 60 * 60 * 1000
    fun expired(deletedAtMs: Long, nowMs: Long) = nowMs - deletedAtMs > KEEP_MS
    fun daysLeft(deletedAtMs: Long, nowMs: Long): Int =
        maxOf(0, ((KEEP_MS - (nowMs - deletedAtMs)) / (24 * 60 * 60 * 1000L)).toInt())
}
