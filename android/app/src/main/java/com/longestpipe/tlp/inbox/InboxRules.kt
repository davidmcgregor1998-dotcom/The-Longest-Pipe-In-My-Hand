package com.longestpipe.tlp.inbox

import org.json.JSONObject

/** Pure rules for the share inbox (no Android): names, collisions, history lines, warnings. */
object InboxRules {
    /** Autosync for Google Drive's free version uploads files up to this size. */
    const val SYNC_FREE_LIMIT = 10L * 1024 * 1024

    /** A safe single file name: no folders, no control characters, not hidden, not too long. */
    fun clean(name: String): String {
        var n = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().trimStart('.')
        if (n.isEmpty()) n = "file"
        if (n.length > 120) {
            val dot = n.lastIndexOf('.').takeIf { it > 0 && n.length - it <= 10 }
            n = if (dot != null) n.substring(0, 120 - (n.length - dot)) + n.substring(dot) else n.substring(0, 120)
        }
        return n
    }

    /** "name.ext", or "name (2).ext", "name (3).ext"… whichever is free (case-insensitive, as on most storage). */
    fun unique(name: String, taken: Set<String>): String {
        val lower = taken.mapTo(HashSet()) { it.lowercase() }
        if (name.lowercase() !in lower) return name
        val dot = name.lastIndexOf('.').takeIf { it > 0 }
        val stem = if (dot != null) name.substring(0, dot) else name
        val ext = if (dot != null) name.substring(dot) else ""
        var i = 2
        while ("$stem ($i)$ext".lowercase() in lower) i++
        return "$stem ($i)$ext"
    }

    fun size(bytes: Long): String = when {
        bytes < 0 -> "?"
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${(bytes + 512) / 1024} KB"
        else -> "%.1f MB".format(bytes / 1048576.0)
    }

    fun kind(name: String, mime: String?): String {
        val m = mime.orEmpty()
        val ext = name.substringAfterLast('.', "").lowercase()
        return when {
            m.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic") -> "image"
            m.startsWith("audio/") || ext in setOf("m4a", "mp3", "wav", "ogg", "flac", "aac") -> "audio"
            m.startsWith("video/") || ext in setOf("mp4", "mov", "webm", "mkv") -> "video"
            m == "application/pdf" || ext == "pdf" -> "pdf"
            m.startsWith("text/") || ext in setOf("txt", "md", "csv", "json") -> "text"
            else -> ext.ifEmpty { "file" }
        }
    }

    /** One line of the local export history (names and sizes only, never content). */
    data class Record(val time: Long, val name: String, val from: String, val size: Long, val sha: String, val folder: String) {
        fun line(): String = JSONObject().put("t", time).put("name", name).put("from", from).put("size", size)
            .put("sha", sha).put("folder", folder).toString()
    }

    fun parse(line: String): Record? = try {
        val o = JSONObject(line)
        Record(o.getLong("t"), o.getString("name"), o.optString("from"), o.optLong("size", -1), o.optString("sha"), o.optString("folder"))
    } catch (_: Exception) { null }

    /** The earlier export of identical bytes to the same folder, if any. */
    fun sentBefore(history: List<Record>, sha: String, folder: String): Record? =
        if (sha.isEmpty()) null else history.lastOrNull { it.sha == sha && it.folder == folder }
}
