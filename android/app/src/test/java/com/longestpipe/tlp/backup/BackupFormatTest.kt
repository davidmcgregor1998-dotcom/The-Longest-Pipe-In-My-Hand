package com.longestpipe.tlp.backup

import com.longestpipe.tlp.capture.NoteLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupFormatTest {

    @Test fun acceptsOnlyKnownEntries() {
        assertEquals(BackupFormat.Kind.NOTES, BackupFormat.classify("notes.md"))
        assertEquals(BackupFormat.Kind.SESSIONS, BackupFormat.classify("sessions.jsonl"))
        assertEquals(BackupFormat.Kind.PAGE_STORAGE, BackupFormat.classify("page-storage.json"))
        assertEquals(BackupFormat.Kind.MANIFEST, BackupFormat.classify("manifest.json"))
        assertEquals(BackupFormat.Kind.RECORDING, BackupFormat.classify("recordings/voice-20261214-152005.m4a"))
        assertEquals(BackupFormat.Kind.RECORDING, BackupFormat.classify("recordings/Bassline idea 2.m4a"))
    }

    @Test fun rejectsPathsAndStrangers() {
        listOf(
            "../notes.md", "/notes.md", "recordings/../../evil.m4a", "recordings/a/b.m4a",
            "recordings/x.mp3", "recordings/.m4a", "recordings/bad:name.m4a", "AndroidManifest.xml",
            "notes.md/", "recordings/..m4a",
        ).forEach { assertNull(it, BackupFormat.classify(it)) }
    }

    @Test fun notesMergeAddsOnlyMissing() {
        val have = listOf(NoteLog.Entry("2026-12-14 09:00", "a"), NoteLog.Entry("2026-12-14 10:00", "b"))
        val incoming = listOf(NoteLog.Entry("2026-12-14 09:00", "a"), NoteLog.Entry("2026-12-13 08:00", "old"), NoteLog.Entry("2026-12-13 08:00", "old"))
        assertEquals(listOf(NoteLog.Entry("2026-12-13 08:00", "old")), BackupFormat.newNotes(have, incoming))
    }

    @Test fun linesMergeKeepsOrderSkipsDuplicatesAndBlanks() {
        assertEquals(listOf("c", "d"), BackupFormat.newLines(listOf("a", "b"), listOf("a", "c", "", "d", "c")))
    }
}
