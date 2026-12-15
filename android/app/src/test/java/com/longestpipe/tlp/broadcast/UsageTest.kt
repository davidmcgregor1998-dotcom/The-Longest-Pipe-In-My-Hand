package com.longestpipe.tlp.broadcast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageTest {
    private fun ev(p: String, k: Usage.Kind, t: Long) = Usage.Event(p, k, t)

    @Test fun foregroundTimeAddsPairsClipsToTodayAndCountsAnOpenSession() {
        val list = listOf(
            ev("insta", Usage.Kind.START, 50), ev("insta", Usage.Kind.STOP, 160),     // started before midnight (100): counts 60
            ev("tiktok", Usage.Kind.START, 200), ev("tiktok", Usage.Kind.STOP, 260),  // 60
            ev("insta", Usage.Kind.START, 300),                                       // still open at 400: 100
        )
        assertEquals(220L, Usage.foregroundMs(list, from = 100, to = 400))
    }

    @Test fun moreScrollingMeansLongerPrayer() {
        assertEquals(0, Usage.level(0)); assertEquals(1, Usage.level(10)); assertEquals(2, Usage.level(45))
        assertEquals(3, Usage.level(90)); assertEquals(4, Usage.level(500))
        for (i in 1 until 5) {
            assertTrue(Usage.READ_SECONDS[i] > Usage.READ_SECONDS[i - 1])
            assertTrue(Usage.CODE_WORDS[i] > Usage.CODE_WORDS[i - 1])
        }
        assertEquals(1f, Usage.cost(240), 0f); assertEquals(0.5f, Usage.cost(60), 1e-6f)
    }

    @Test fun codeComesFromThePrayerAndMatchesLoosely() {
        val text = "Give us this day our daily bread. And forgive us our debts, as we forgive our debtors."
        val (cue, answer) = Usage.code(text, 3, seed = 4)!!
        assertTrue(text.contains(cue)); assertEquals(3, Usage.words(answer).size)
        assertTrue(Usage.matches(answer.uppercase() + "  ", answer))
        assertTrue(Usage.matches("our daily, bread", "our daily bread"))
        assertFalse(Usage.matches("our daily", "our daily bread"))
        assertNotNull(Usage.code(text, 10, 99))
        assertEquals(null, Usage.code("too short", 5, 0))
    }
}
