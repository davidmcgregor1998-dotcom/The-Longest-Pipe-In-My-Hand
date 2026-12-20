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

    /**
     * Deletes one entry (the first whose stamp and text match). The rest of the file is rewritten
     * through a temp file; the deleted entry is appended to notes-deleted.md beside it, so a slip of
     * the bin can still be undone by hand. Returns true if an entry was removed.
     */
    fun delete(entry: Entry): Boolean {
        if (!file.isFile) return false
        val lines = file.readLines(Charsets.UTF_8)
        val starts = lines.indices.filter { lines[it].startsWith("## ") }
        for ((k, a) in starts.withIndex()) {
            val b = starts.getOrNull(k + 1) ?: lines.size
            val stamp = lines[a].removePrefix("## ").trim()
            val text = lines.subList(a + 1, b).joinToString("\n").trim()
            if (stamp != entry.stamp || text != entry.text) continue
            val kept = lines.subList(0, a) + lines.subList(b, lines.size)
            val bin = File(file.parentFile, file.nameWithoutExtension + "-deleted.md")
            FileOutputStream(bin, true).bufferedWriter(Charsets.UTF_8).use { it.write("## $stamp\n\n$text\n\n") }
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(if (kept.isEmpty()) "" else kept.joinToString("\n") + "\n", Charsets.UTF_8)
            if (!tmp.renameTo(file)) { file.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8); tmp.delete() }
            return true
        }
        return false
    }

    companion object {
        /** A note's title is a first line written as "# title". */
        fun title(text: String): String? = text.lineSequence().firstOrNull()?.takeIf { it.startsWith("# ") }?.removePrefix("# ")?.trim()

        /** The text without its title line. */
        fun body(text: String): String = if (title(text) != null) text.substringAfter('\n', "").trim() else text.trim()

        /** What the list shows: the title, or else the first line with words in it. */
        fun headline(text: String): String = title(text) ?: text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: ""

        /** Note text from the two fields: "# title" above the body when there is a title. */
        fun compose(title: String, body: String): String {
            val t = title.replace('\n', ' ').trim(); val b = body.trim()
            return when { t.isEmpty() -> b; b.isEmpty() -> "# $t"; else -> "# $t\n\n$b" }
        }

        /** "2026-12-14 14:35" → "14 Dec 14:35" (no year). */
        fun shortDate(stamp: String): String = try {
            SimpleDateFormat("d MMM HH:mm", Locale.UK).format(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.UK).parse(stamp)!!)
        } catch (_: Exception) { stamp }
    }
}
