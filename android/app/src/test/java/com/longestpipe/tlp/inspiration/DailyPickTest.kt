package com.longestpipe.tlp.inspiration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyPickTest {
    @Test fun stableWithinADay() {
        val a = DailyPick.index(50, "salt", "2026-12-14")
        repeat(5) { assertEquals(a, DailyPick.index(50, "salt", "2026-12-14")) }
    }

    @Test fun changesAcrossDays() {
        val days = (1..30).map { DailyPick.index(50, "salt", "2026-12-%02d".format(it)) }.toSet()
        assertTrue("expected variety over a month, got $days", days.size > 15)
    }

    @Test fun skipMovesToNextAndWraps() {
        val a = DailyPick.index(7, "s", "2026-12-14")
        assertEquals((a + 1) % 7, DailyPick.index(7, "s", "2026-12-14", skips = 1))
        assertEquals(a, DailyPick.index(7, "s", "2026-12-14", skips = 7))
    }

    @Test fun saltMakesOrderPersonal() {
        val x = (1..20).map { DailyPick.index(100, "one", "2026-01-%02d".format(it)) }
        val y = (1..20).map { DailyPick.index(100, "two", "2026-01-%02d".format(it)) }
        assertTrue(x != y)
    }

    @Test fun alwaysInRange() {
        for (n in listOf(1, 2, 3, 1000)) for (d in 1..28) {
            val i = DailyPick.index(n, "s", "2026-02-%02d".format(d), skips = d * 3)
            assertTrue(i in 0 until n)
        }
    }
}
