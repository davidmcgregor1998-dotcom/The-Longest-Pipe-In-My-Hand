package com.longestpipe.tlp.inbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxRulesTest {
    @Test fun namesAreSingleSafeFiles() {
        assertEquals("a_b.txt", InboxRules.clean("a/b.txt"))
        assertEquals("secret", InboxRules.clean("../.secret").trimStart('_'))
        assertEquals("file", InboxRules.clean("   "))
        val long = InboxRules.clean("x".repeat(300) + ".m4a")
        assertTrue(long.length <= 120); assertTrue(long.endsWith(".m4a"))
    }

    @Test fun collisionsNeverOverwrite() {
        assertEquals("memo.m4a", InboxRules.unique("memo.m4a", setOf("other.m4a")))
        assertEquals("memo (2).m4a", InboxRules.unique("memo.m4a", setOf("Memo.M4A")))
        assertEquals("memo (3).m4a", InboxRules.unique("memo.m4a", setOf("memo.m4a", "memo (2).m4a")))
        assertEquals("README (2)", InboxRules.unique("README", setOf("readme")))
    }

    @Test fun historyRoundTripsAndFindsEarlierSends() {
        val r = InboxRules.Record(1_700_000_000_000, "note.txt", "note", 12, "abc", "TLP Share")
        assertEquals(r, InboxRules.parse(r.line()))
        assertNull(InboxRules.parse("not json"))
        val h = listOf(r)
        assertEquals(r, InboxRules.sentBefore(h, "abc", "TLP Share"))
        assertNull(InboxRules.sentBefore(h, "abc", "Elsewhere"))
        assertNull(InboxRules.sentBefore(h, "", "TLP Share"))
    }

    @Test fun kindsAndSizes() {
        assertEquals("audio", InboxRules.kind("x.m4a", null)); assertEquals("image", InboxRules.kind("x", "image/jpeg"))
        assertEquals("pdf", InboxRules.kind("x.PDF", null)); assertEquals("zip", InboxRules.kind("x.zip", "application/zip"))
        assertEquals("1.5 MB", InboxRules.size(1_572_864)); assertEquals("3 KB", InboxRules.size(3000))
        assertFalse(5_000_000L > InboxRules.SYNC_FREE_LIMIT)
    }
}
