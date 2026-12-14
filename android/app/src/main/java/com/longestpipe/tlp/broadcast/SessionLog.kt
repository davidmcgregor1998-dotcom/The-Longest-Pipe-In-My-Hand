package com.longestpipe.tlp.broadcast

import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Local, append-only record of broadcast sessions: one JSON object per line.
 * Private to the app; nothing is sent anywhere.
 */
class SessionLog(private val file: File) {

    enum class Ended { TIME_UP, FINISHED_EARLY, REPLACED }

    data class Session(
        val app: String,
        val plannedMinutes: Int,
        val startMs: Long,
        val endMs: Long,
        val ended: Ended,
    ) {
        val actualMinutes: Int get() = (((endMs - startMs).coerceAtLeast(0) + 30_000) / 60_000).toInt()
    }

    fun append(s: Session) {
        file.parentFile?.mkdirs()
        val line = JSONObject()
            .put("app", s.app.take(80))
            .put("planned", s.plannedMinutes)
            .put("start", s.startMs)
            .put("end", s.endMs)
            .put("ended", s.ended.name)
            .toString()
        FileOutputStream(file, true).bufferedWriter().use { it.write(line); it.write("\n") }
    }

    /** Newest first. Lines that don't parse are skipped, never fatal. */
    fun recent(limit: Int = 30): List<Session> {
        if (!file.isFile) return emptyList()
        return file.readLines().asReversed().asSequence().mapNotNull { l ->
            try {
                val o = JSONObject(l)
                Session(
                    o.getString("app"), o.getInt("planned"), o.getLong("start"), o.getLong("end"),
                    Ended.valueOf(o.getString("ended")),
                )
            } catch (_: Exception) { null }
        }.take(limit).toList()
    }
}
