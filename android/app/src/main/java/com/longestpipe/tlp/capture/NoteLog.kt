package com.longestpipe.tlp.capture

import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Append-only notes in one plain Markdown file:
 *
 *     ## 2026-12-14 14:35
 *
 *     the note text
 *
 * The file is only ever opened in append mode, so saving can never overwrite an
 * earlier note. Plain Markdown means it opens on the PC in anything.
 */
class NoteLog(private val file: File, private val now: () -> Date = { Date() }) {

    data class Entry(val stamp: String, val text: String)

    /** Appends a dated entry. Blank text is ignored. Returns true if something was written. */
    fun append(text: String): Boolean = appendAt(now(), text)

    /** Appends an entry stamped with [at] (used when importing older notes). */
    fun appendAt(at: Date, text: String): Boolean {
        val body = text.replace("\r\n", "\n").trim()
        if (body.isEmpty()) return false
        file.parentFile?.mkdirs()
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.UK).format(at)
        // A line that itself starts with "## " would read as a new entry; indent it.
        val safe = body.lines().joinToString("\n") { if (it.startsWith("## ")) " $it" else it }
        FileOutputStream(file, true).bufferedWriter(Charsets.UTF_8).use {
            it.write("## $stamp\n\n$safe\n\n")
        }
        return true
    }

    /** Re-adds an entry exactly as stamped elsewhere (restoring a backup). */
    fun appendStamped(stamp: String, text: String): Boolean {
        val body = text.trim()
        if (body.isEmpty() || !Regex("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}").matches(stamp)) return false
        file.parentFile?.mkdirs()
        val safe = body.lines().joinToString("\n") { if (it.startsWith("## ")) " $it" else it }
        FileOutputStream(file, true).bufferedWriter(Charsets.UTF_8).use { it.write("## $stamp\n\n$safe\n\n") }
        return true
    }

    /** All entries, newest first by their stamp (imported older notes sort into place). */
    fun entries(): List<Entry> {
        if (!file.isFile) return emptyList()
        val out = ArrayList<Entry>()
        var stamp: String? = null
        val text = StringBuilder()
        fun flush() {
            stamp?.let { out.add(Entry(it, text.toString().trim())) }
            text.setLength(0)
        }
        file.forEachLine(Charsets.UTF_8) { line ->
            if (line.startsWith("## ")) {
                flush()
                stamp = line.removePrefix("## ").trim()
            } else if (stamp != null) {
                text.append(line).append('\n')
            }
        }
        flush()
        // Stamps are "yyyy-MM-dd HH:mm", so text order is time order. Stable sort keeps
        // file order for equal stamps; reversing gives newest first.
        return out.sortedBy { it.stamp }.asReversed()
    }
}
