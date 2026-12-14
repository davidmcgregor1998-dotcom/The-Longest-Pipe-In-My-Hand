package com.longestpipe.tlp.probe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SomaticDetectorTest {

    private val step = 10_000_000L // 100 Hz

    /** Rotate about Y at [radPerSec] for [ms]; returns emitted events. */
    private fun spin(d: SomaticDetector, startNs: Long, radPerSec: Float, ms: Int): List<SomaticEvent> {
        val out = mutableListOf<SomaticEvent>()
        var t = startNs
        repeat(ms / 10) { t += step; d.onGyro(t, 0f, radPerSec, 0f)?.let(out::add) }
        return out
    }

    private fun hold(d: SomaticDetector, startNs: Long, ms: Int, noise: Float, seed: Int = 1): List<SomaticEvent> {
        val r = Random(seed)
        val out = mutableListOf<SomaticEvent>()
        var t = startNs
        repeat(ms / 10) {
            t += step
            val n = (r.nextFloat() - 0.5f) * noise
            d.onAccel(t, 0f, 9.81f + n, 0f)?.let(out::add)
        }
        return out
    }

    @Test fun fastQuarterTurnIsTwist() {
        val d = SomaticDetector()
        // ~180°/s for 0.4 s ≈ 72°... use 4 rad/s (229°/s) for 0.4 s ≈ 92°
        val events = spin(d, 1_000_000_000L, 4f, 400)
        assertEquals(1, events.size)
        val e = events[0] as SomaticEvent.Twist
        assertEquals(1, e.direction)
        assertTrue(e.degrees >= 75f)
    }

    @Test fun oppositeDirection() {
        val d = SomaticDetector()
        val e = spin(d, 1_000_000_000L, -4f, 400).single() as SomaticEvent.Twist
        assertEquals(-1, e.direction)
    }

    @Test fun slowTurnIsNotTwist() {
        val d = SomaticDetector()
        // 0.5 rad/s for 2 s = 57° total, never 75° inside a 450 ms window
        assertTrue(spin(d, 1_000_000_000L, 0.5f, 2000).isEmpty())
    }

    @Test fun refractoryPreventsDoubleFire() {
        val d = SomaticDetector()
        val events = spin(d, 1_000_000_000L, 6f, 700) // continuous fast spin
        assertEquals(1, events.size)
    }

    @Test fun stillAfterWindowThenOnlyOnce() {
        val d = SomaticDetector()
        val events = hold(d, 1_000_000_000L, 4000, noise = 0.05f)
        assertEquals(1, events.size)
        assertTrue(events[0] is SomaticEvent.Still)
    }

    @Test fun movingIsNotStill() {
        val d = SomaticDetector()
        assertTrue(hold(d, 1_000_000_000L, 4000, noise = 2f).isEmpty())
    }

    @Test fun stillRearmsAfterMovement() {
        val d = SomaticDetector()
        var t = 1_000_000_000L
        assertEquals(1, hold(d, t, 2000, 0.05f).size); t += 2_000_000_000L
        assertTrue(hold(d, t, 500, 3f, seed = 2).isEmpty()); t += 500_000_000L
        assertEquals(1, hold(d, t, 2500, 0.05f, seed = 3).size)
    }

    @Test fun calibrationRaisesThresholdForNoisyDevice() {
        val d = SomaticDetector()
        d.startCalibration()
        hold(d, 1_000_000_000L, 2000, noise = 0.12f)
        val r = d.finishCalibration()
        assertTrue(r is SomaticDetector.Calibration.Ok)
        assertTrue(d.stillThreshold > SomaticDetector.DEFAULT_STILL_THRESHOLD)
        // The same noise now reads as still.
        assertEquals(1, hold(d, 4_000_000_000L, 3000, noise = 0.12f, seed = 9).size)
    }

    @Test fun calibrationIgnoresStartingTapJolt() {
        val d = SomaticDetector()
        d.startCalibration()
        var t = 1_000_000_000L
        // 200 ms of a hard jolt (the tap), then a steady table.
        repeat(20) { t += step; d.onAccel(t, 0f, 9.81f + if (it % 2 == 0) 3f else -3f, 0f) }
        hold(d, t, 1800, noise = 0.02f)
        val r = d.finishCalibration()
        assertTrue("got $r", r is SomaticDetector.Calibration.Ok)
        assertTrue(d.stillThreshold < 0.2f)
    }

    @Test fun calibrationWhileMovingIsRejectedAndKeepsThreshold() {
        val d = SomaticDetector()
        d.startCalibration()
        hold(d, 1_000_000_000L, 2000, noise = 0.9f) // hand-held and wobbling, like the first report
        val r = d.finishCalibration()
        assertTrue("got $r", r is SomaticDetector.Calibration.Moved)
        assertEquals(SomaticDetector.DEFAULT_STILL_THRESHOLD, d.stillThreshold, 0f)
    }

    @Test fun calibrationWithTooFewSamplesKeepsThreshold() {
        val d = SomaticDetector()
        d.startCalibration()
        hold(d, 1_000_000_000L, 50, 0.01f)
        assertEquals(SomaticDetector.Calibration.TooFewSamples, d.finishCalibration())
        assertEquals(SomaticDetector.DEFAULT_STILL_THRESHOLD, d.stillThreshold, 0f)
    }

    @Test fun gapAfterPauseDoesNotIntegrate() {
        val d = SomaticDetector()
        d.onGyro(1_000_000_000L, 0f, 0f, 0f)
        // A single sample after a 5 s gap at high rate must not count as 5 s of rotation.
        assertNull(d.onGyro(6_000_000_000L, 0f, 10f, 0f))
    }
}
