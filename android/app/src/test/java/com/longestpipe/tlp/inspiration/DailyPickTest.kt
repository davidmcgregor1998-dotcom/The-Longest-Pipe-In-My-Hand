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
        val seen = (0L until 37L).map { DailyPick.rotation(names, "salt", 1_000_000L + it) }
        assertEquals(37, seen.toSet().size)
        assertEquals(seen[0], DailyPick.rotation(names, "salt", 1_000_037L)) // next cycle starts again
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
        val before = DailyPick.browseOffset(0L, 4L, -1, names.size)
        assertEquals(DailyPick.rotation(names, "s", 2), DailyPick.rotation(names, "s", 4, before))
        val after = DailyPick.browseOffset(4L + before, 6L, 1, names.size)
        assertEquals(DailyPick.rotation(names, "s", 0), DailyPick.rotation(names, "s", 6, after))
        assertEquals(0, DailyPick.browseOffset(2, 3, -1, 1))
    }

    @Test fun aBigFolderIsSpreadThroughTheCycleNotClumped() {
        val names = (1..60).map { "screenshots/shot$it.png" } + (1..10).map { "paintings/p$it.jpg" } +
            (1..10).map { "film/f$it.jpg" }
        val seq = DailyPick.order(names, "x").map { names[it].substringBefore('/') }
        assertEquals(names.indices.toSet(), DailyPick.order(names, "x").toSet()) // each item once
        // every quarter of the cycle holds some of each small folder
        for (q in 0 until 4) {
            val part = seq.subList(q * 20, q * 20 + 20)
            assertTrue("quarter $q: $part", part.count { it == "paintings" } in 1..5 && part.count { it == "film" } in 1..5)
        }
    }
}
