package com.longestpipe.tlp.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Calendar
import java.util.Date

class NoteLogTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun at(h: Int, m: Int): () -> Date = {
        Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 14, h, m, 0) }.time
    }

    @Test fun appendsDatedEntriesAndNeverOverwrites() {
        val f = tmp.root.resolve("Notes/notes.md")
        assertTrue(NoteLog(f, at(9, 5)).append("first thought"))
        assertTrue(NoteLog(f, at(14, 35)).append("second\nwith two lines"))
        val text = f.readText()
        assertTrue(text.startsWith("## 2026-12-14 09:05\n\nfirst thought\n\n"))
        assertTrue(text.contains("## 2026-12-14 14:35\n\nsecond\nwith two lines\n\n"))
        val e = NoteLog(f).entries()
        assertEquals(2, e.size)
        assertEquals("second\nwith two lines", e[0].text) // newest first
        assertEquals("first thought", e[1].text)
    }

    @Test fun blankIsIgnored() {
        val f = tmp.root.resolve("n.md")
        assertFalse(NoteLog(f).append("   \n "))
        assertFalse(f.exists())
    }

    @Test fun existingContentSurvives() {
        val f = tmp.root.resolve("n.md")
        f.writeText("## 2026-01-01 00:00\n\nold\n\n")
        NoteLog(f, at(10, 0)).append("new")
        val e = NoteLog(f).entries()
        assertEquals(listOf("new", "old"), e.map { it.text })
    }

    @Test fun headingInsideNoteDoesNotSplitIt() {
        val f = tmp.root.resolve("n.md")
        NoteLog(f, at(10, 0)).append("## not a heading\nbody")
        val e = NoteLog(f).entries()
        assertEquals(1, e.size)
        assertEquals("## not a heading\nbody", e[0].text.trimStart())
    }

    @Test fun importedOlderNoteSortsIntoPlace() {
        val f = tmp.root.resolve("n.md")
        NoteLog(f, at(14, 0)).append("today")
        val older = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 1, 9, 30, 0) }.time
        NoteLog(f).appendAt(older, "[from page] older")
        assertEquals(listOf("today", "[from page] older"), NoteLog(f).entries().map { it.text })
        assertTrue(f.readText().startsWith("## 2026-12-14 14:00")) // file stays append-only
    }

    @Test fun deletingRemovesOnlyThatNoteAndKeepsItInTheDeletedFile() {
        val f = tmp.root.resolve("Notes/notes.md")
        NoteLog(f, at(9, 5)).append("keep me")
        NoteLog(f, at(10, 0)).append(NoteLog.compose("Shopping", "eggs\nmilk"))
        NoteLog(f, at(11, 0)).append("also keep")
        val log = NoteLog(f)
        val victim = log.entries().first { NoteLog.title(it.text) == "Shopping" }
        assertTrue(log.delete(victim))
        assertEquals(listOf("also keep", "keep me"), log.entries().map { it.text })
        assertTrue(tmp.root.resolve("Notes/notes-deleted.md").readText().contains("# Shopping\n\neggs\nmilk"))
        assertFalse(log.delete(victim))
    }

    @Test fun titlesHeadlinesAndDatesWithoutTheYear() {
        assertEquals("# Gig list\n\nbring cables", NoteLog.compose(" Gig list ", "bring cables\n"))
        assertEquals("just a body", NoteLog.compose("", "just a body"))
        assertEquals("Gig list", NoteLog.headline("# Gig list\n\nbring cables"))
        assertEquals("bring cables", NoteLog.body("# Gig list\n\nbring cables"))
        assertEquals("first line", NoteLog.headline("\nfirst line\nsecond"))
        assertEquals("14 Dec 09:05", NoteLog.shortDate("2026-12-14 09:05"))
    }
}
