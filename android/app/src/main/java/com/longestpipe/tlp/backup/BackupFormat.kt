package com.longestpipe.tlp.backup

import com.longestpipe.tlp.capture.NoteLog
import com.longestpipe.tlp.capture.RecordingNames

/**
 * The backup ZIP's layout and the rules for reading one back (pure, JVM-tested).
 *
 *   manifest.json            what's inside, app version, time
 *   notes.md                 the append-only notes log
 *   recordings/<name>.m4a    voice memos (not Recently Deleted)
 *   sessions.jsonl           broadcast session log
 *   page-storage.json        the pages' own local storage (web archive, ritual, drafts)
 *
 * Restoring only ever adds: notes and sessions that aren't already present,
 * recordings under a new name if one is taken, page storage keys that are missing.
 */
object BackupFormat {
    const val VERSION = 1
    const val MAX_ENTRY_BYTES = 200L * 1024 * 1024
    const val MAX_PAGE_STORAGE_BYTES = 25L * 1024 * 1024

    enum class Kind { MANIFEST, NOTES, RECORDING, SESSIONS, PAGE_STORAGE }

    /** Classifies a ZIP entry name; anything unexpected (paths, '..', other files) is null and skipped. */
    fun classify(name: String): Kind? = when {
        name == "manifest.json" -> Kind.MANIFEST
        name == "notes.md" -> Kind.NOTES
        name == "sessions.jsonl" -> Kind.SESSIONS
        name == "page-storage.json" -> Kind.PAGE_STORAGE
        name.startsWith("recordings/") && name.endsWith(".m4a") -> {
            val stem = name.removePrefix("recordings/").removeSuffix(".m4a")
            if (!stem.contains('/') && !stem.contains('\\') && stem.isNotEmpty() &&
                (RecordingNames.isUntitled(stem) || RecordingNames.sanitize(stem) == stem)
            ) Kind.RECORDING else null
        }
        else -> null
    }

    /** Incoming note entries that aren't already in the log (same stamp and text). */
    fun newNotes(existing: List<NoteLog.Entry>, incoming: List<NoteLog.Entry>): List<NoteLog.Entry> {
        val have = existing.map { it.stamp + "\u0000" + it.text }.toHashSet()
        return incoming.filter { have.add(it.stamp + "\u0000" + it.text) }
    }

    /** Incoming non-blank lines not already present, in their original order. */
    fun newLines(existing: List<String>, incoming: List<String>): List<String> {
        val have = existing.toHashSet()
        return incoming.filter { it.isNotBlank() && have.add(it) }
    }
}
