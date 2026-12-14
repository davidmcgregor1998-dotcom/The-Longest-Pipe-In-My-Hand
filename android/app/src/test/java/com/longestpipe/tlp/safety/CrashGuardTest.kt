package com.longestpipe.tlp.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashGuardTest {
    @Test fun threeQuickStartsTripSafeMode() {
        var s = emptyList<Long>()
        s = CrashGuard.record(s, 0); assertFalse(CrashGuard.tooMany(s, 0))
        s = CrashGuard.record(s, 10_000); assertFalse(CrashGuard.tooMany(s, 10_000))
        s = CrashGuard.record(s, 20_000); assertTrue(CrashGuard.tooMany(s, 20_000))
    }

    @Test fun spreadOutStartsDoNot() {
        var s = emptyList<Long>()
        listOf(0L, 200_000L, 400_000L, 600_000L).forEach { s = CrashGuard.record(s, it) }
        assertFalse(CrashGuard.tooMany(s, 600_000L))
        assertEquals(listOf(600_000L), s)
    }

    @Test fun clockGoingBackwardsIsIgnored() {
        val s = CrashGuard.record(listOf(500_000L, 510_000L), 100_000L) // device clock changed
        assertFalse(CrashGuard.tooMany(s, 100_000L))
    }
}
