package com.longestpipe.tlp.capture

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageNoteImportTest {

    /** What evaluateJavascript hands back: the page's string, JSON-quoted again. */
    private fun asEvaluateResult(arr: JSONArray) = JSONObject.quote(arr.toString())

    @Test fun parsesNotesWithDatesAndSingleSlotNotes() {
        val arr = JSONArray()
            .put(JSONObject().put("source", "home notes").put("at", "2026-12-14T09:05:00.000Z").put("text", "morning page"))
            .put(JSONObject().put("source", "tlp-first-metre-note").put("at", "").put("text", "single slot"))
        val f = PageNoteImport.parse(asEvaluateResult(arr))
        assertEquals(2, f.size)
        assertNotNull(f[0].at)
        assertNull(f[1].at)
        assertEquals("single slot", f[1].text)
    }

    @Test fun skipsBlankAndMalformed() {
        val arr = JSONArray().put(JSONObject().put("source", "x").put("text", "   ")).put("not an object")
        assertTrue(PageNoteImport.parse(asEvaluateResult(arr)).isEmpty())
        assertTrue(PageNoteImport.parse(null).isEmpty())
        assertTrue(PageNoteImport.parse("null").isEmpty())
        assertTrue(PageNoteImport.parse("\"not json\"").isEmpty())
    }

    @Test fun keyIsStableAndContentSensitive() {
        val a = PageNoteImport.key("home notes", "2026-12-14T09:05:00Z", "hello")
        assertEquals(a, PageNoteImport.key("home notes", "2026-12-14T09:05:00Z", "hello"))
        assertTrue(a != PageNoteImport.key("home notes", "2026-12-14T09:05:00Z", "hello!"))
    }
}
