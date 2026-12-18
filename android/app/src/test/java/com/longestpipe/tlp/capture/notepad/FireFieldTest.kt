package com.longestpipe.tlp.capture.notepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FireFieldTest {
    private fun rowHeat(f: FireField, y: Int) = (0 until f.w).sumOf { f.heat[y * f.w + it] }

    @Test fun burnsUpwardFromTheBottom() {
        val f = FireField(40, 30)
        repeat(60) { f.step(1f) }
        assertTrue(rowHeat(f, 29) > rowHeat(f, 15))
        assertTrue(rowHeat(f, 15) > rowHeat(f, 3))
        assertTrue(f.heat.all { it in 0..FireField.MAX })
    }

    @Test fun higherLevelClimbsHigher() {
        val low = FireField(40, 30, seed = 1); val high = FireField(40, 30, seed = 1)
        repeat(80) { low.step(0.4f); high.step(1f) }
        assertTrue((0 until 30).sumOf { rowHeat(high, it) } > (0 until 30).sumOf { rowHeat(low, it) })
    }

    @Test fun goesOutWithoutFuel() {
        val f = FireField(40, 30)
        repeat(40) { f.step(1f) }
        repeat(200) { f.step(0f) }
        assertEquals(0, (0 until 29).sumOf { rowHeat(f, it) })
    }

    @Test fun paletteIsTransparentWhenCold() {
        assertEquals(0, FireField.PALETTE[0] ushr 24)
        assertEquals(FireField.MAX + 1, FireField.PALETTE.size)
    }
}
