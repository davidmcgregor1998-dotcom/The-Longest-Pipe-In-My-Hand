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

    @Test fun rotationShowsEveryItemOncePerCycle() {
        val names = (1..37).map { "pic-$it.jpg" }
        val seen = (0L until 37L).map { DailyPick.rotation(names, "salt", 37_000L * 27 + it) }
        assertEquals(37, seen.toSet().size)
    }

    @Test fun rotationIsPersonalAndSkipsMoveOn() {
        val names = (1..20).map { "p$it" }
        val a = (0L until 20L).map { DailyPick.rotation(names, "alpha", it) }
        val b = (0L until 20L).map { DailyPick.rotation(names, "beta", it) }
        assertTrue(a != b)
        assertEquals(DailyPick.rotation(names, "alpha", 6), DailyPick.rotation(names, "alpha", 5, skips = 1))
    }

    @Test fun browseUsesDisplayedItemEvenAcrossMinuteBoundaries() {
        val names = listOf("a", "b", "c")
        // showing position 2 (shown at minute 2), the minute is now 4: back goes to position 1, whatever the round
        val back = DailyPick.browseOffset(2L, 4L, -1, names.size)
        assertEquals(DailyPick.rotation(names, "s", 1), DailyPick.rotation(names, "s", 4, back))
        // and forward from there, a few minutes later, to position 2 again
        val fwd = DailyPick.browseOffset(1L, 7L, 1, names.size)
        assertEquals(DailyPick.rotation(names, "s", 2), DailyPick.rotation(names, "s", 7, fwd))
    }

    @Test fun eachTimeRoundIsAFreshRandomOrder() {
        val names = (1..40).map { "pic-$it.jpg" }
        val first = (0L until 40L).map { DailyPick.rotation(names, "s", it) }
        val second = (40L until 80L).map { DailyPick.rotation(names, "s", it) }
        assertEquals(40, second.toSet().size)
        assertTrue(first != second)
    }
}
