package com.longestpipe.tlp.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceMemoLogicTest {

    @Test fun sanitizeKeepsWordsDropsPathCharacters() {
        assertEquals("Bassline idea 2", RecordingNames.sanitize("  Bassline   idea 2 "))
        assertEquals("a b c", RecordingNames.sanitize("a/b\\c"))
        assertEquals("Café ünïcode", RecordingNames.sanitize("Café ünïcode"))
        assertEquals("dots inside.ok", RecordingNames.sanitize("..dots inside.ok.."))
        assertNull(RecordingNames.sanitize("   "))
        assertNull(RecordingNames.sanitize("///"))
        assertEquals(60, RecordingNames.sanitize("x".repeat(200))!!.length)
    }

    @Test fun uniqueAddsNumbers() {
        assertEquals("Hook", RecordingNames.unique("Hook", setOf("Verse")))
        assertEquals("Hook 2", RecordingNames.unique("Hook", setOf("hook")))
        assertEquals("Hook 3", RecordingNames.unique("Hook", setOf("Hook", "Hook 2")))
    }

    @Test fun displayShowsDateForUntitled() {
        assertEquals("Recording · 14 Dec 15:20", RecordingNames.display("voice-20261214-152005"))
        assertEquals("My hook", RecordingNames.display("My hook"))
        assertTrue(RecordingNames.isUntitled("voice-20261214-152005"))
        assertFalse(RecordingNames.isUntitled("My hook"))
    }

    @Test fun peaksFoldIntoBucketsAndNormalise() {
        val acc = PeakAccumulator(buckets = 4, framesPerChunk = 2)
        // 8 mono frames → 4 chunks of 2 → peaks 4096, 8192, 16384, 0 → normalised 0.25, 0.5, 1, 0
        val s = shortArrayOf(2000, 4096, -8192, 10, 16384, -300, 0, 0)
        acc.add(s, s.size, 1)
        val r = acc.result()
        assertEquals(4, r.size)
        assertEquals(0.25f, r[0], 0.001f)
        assertEquals(0.5f, r[1], 0.001f)
        assertEquals(1f, r[2], 0.001f)
        assertEquals(0f, r[3], 0.001f)
    }

    @Test fun peaksStereoUsesLouderChannel() {
        val acc = PeakAccumulator(buckets = 1, framesPerChunk = 1)
        acc.add(shortArrayOf(10, -16000), 2, 2)
        assertEquals(1f, acc.result()[0], 0.001f) // normalised; the louder channel counted
    }

    @Test fun silenceIsNotAmplified() {
        val acc = PeakAccumulator(buckets = 2, framesPerChunk = 1)
        acc.add(shortArrayOf(3, 2), 2, 1)
        assertTrue(acc.result().all { it < 0.01f })
    }

    @Test fun trimRangeOrdersClampsAndEnforcesMinimum() {
        assertEquals(1_000_000L to 4_000_000L, TrimRange.toMicros(0.1f, 0.4f, 10_000))
        assertEquals(1_000_000L to 4_000_000L, TrimRange.toMicros(0.4f, 0.1f, 10_000))
        val tiny = TrimRange.toMicros(0.5f, 0.5f, 10_000)!!
        assertEquals(500_000L, tiny.second - tiny.first)
        val atEnd = TrimRange.toMicros(1f, 1f, 10_000)!!
        assertEquals(10_000_000L, atEnd.second)
        assertNull(TrimRange.toMicros(0f, 1f, 200))
        assertTrue(TrimRange.isWhole(0f, 1f))
    }

    @Test fun recentlyDeletedKeepsThirtyDays() {
        val day = 24 * 60 * 60 * 1000L
        assertFalse(DeletedPolicy.expired(0, 29 * day))
        assertTrue(DeletedPolicy.expired(0, 31 * day))
        assertEquals(30, DeletedPolicy.daysLeft(0, 0))
        assertEquals(0, DeletedPolicy.daysLeft(0, 40 * day))
    }
}
