package com.longestpipe.tlp.love

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticesTest {
    @Test fun patternsHaveTheAgreedTimings() {
        assertEquals(10_000L, BreathPattern.SLOW.cycleMs)
        assertEquals(16_000L, BreathPattern.BOX.cycleMs)
        assertEquals(19_000L, BreathPattern.FOUR_SEVEN_EIGHT.cycleMs)
        assertEquals(BreathPattern.FOUR_SEVEN_EIGHT, BreathPattern.byId("478"))
        assertEquals(BreathPattern.SLOW, BreathPattern.byId("nonsense"))
    }

    @Test fun positionWalksThroughBoxBreathing() {
        val p = BreathPattern.BOX
        assertEquals(Phase.IN, Breath.at(p, 0).phase)
        assertEquals(Phase.HOLD_IN, Breath.at(p, 4_000).phase)
        assertEquals(Phase.OUT, Breath.at(p, 8_500).phase)
        assertEquals(0.125f, Breath.at(p, 8_500).progress, 1e-4f)
        assertEquals(Phase.HOLD_OUT, Breath.at(p, 15_999).phase)
        val next = Breath.at(p, 16_000)
        assertEquals(Phase.IN, next.phase); assertEquals(1, next.cycle)
        assertEquals(3_000L, Breath.at(p, 1_000).stepRemainingMs)
    }

    @Test fun ringGrowsHoldsAndShrinks() {
        val p = BreathPattern.BOX
        assertEquals(0f, Breath.size(Breath.at(p, 0)), 1e-4f)
        assertEquals(0.5f, Breath.size(Breath.at(p, 2_000)), 1e-3f)
        assertEquals(1f, Breath.size(Breath.at(p, 5_000)), 1e-4f)
        assertEquals(0.5f, Breath.size(Breath.at(p, 10_000)), 1e-3f)
        assertEquals(0f, Breath.size(Breath.at(p, 13_000)), 1e-4f)
    }

    @Test fun sessionsEndOnWholeCycles() {
        assertEquals(30, Breath.cycles(BreathPattern.SLOW, 5))
        assertEquals(6, Breath.cycles(BreathPattern.FOUR_SEVEN_EIGHT, 2))
        assertEquals(1, Breath.cycles(BreathPattern.BOX, 0))
    }

    @Test fun guidedRoutinesStepAndEnd() {
        val g = Guided.GLOW
        assertEquals(0 to 40_000L, g.at(0))
        assertEquals(1, g.at(40_000)!!.first)
        assertEquals(40_000L, g.startOf(1))
        assertNull(g.at(g.totalSeconds * 1000L))
        assertTrue(Guided.MOVE.totalSeconds in 240..420)
        assertTrue(Guided.GLOW.totalSeconds in 300..600)
        assertEquals(Guided.MOVE, Guided.byId("move"))
        assertNull(Guided.byId("prayers"))
    }
}
