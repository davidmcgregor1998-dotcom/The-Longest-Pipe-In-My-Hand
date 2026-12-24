package com.longestpipe.tlp.sensors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class OrientationMathTest {

    private fun rx(deg: Double): FloatArray { // rotation about device X (tilt toward/away)
        val a = Math.toRadians(deg); val c = cos(a).toFloat(); val s = sin(a).toFloat()
        return floatArrayOf(1f, 0f, 0f, 0f, c, -s, 0f, s, c)
    }

    private fun ry(deg: Double): FloatArray { // rotation about device Y (tilt left/right)
        val a = Math.toRadians(deg); val c = cos(a).toFloat(); val s = sin(a).toFloat()
        return floatArrayOf(c, 0f, s, 0f, 1f, 0f, -s, 0f, c)
    }

    private fun mul(a: FloatArray, b: FloatArray) = FloatArray(9) { i ->
        val r = i / 3; val c = i % 3
        a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c]
    }

    @Test fun flatOnTable() {
        val t = OrientationMath.tilt(floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f))
        assertEquals(0f, t.beta, 0.01f); assertEquals(0f, t.gamma, 0.01f)
    }

    @Test fun heldAtReadingAngle() {
        assertEquals(45f, OrientationMath.tilt(rx(45.0)).beta, 0.01f)
    }

    @Test fun upright() {
        val t = OrientationMath.tilt(rx(90.0))
        assertEquals(90f, t.beta, 0.01f); assertEquals(0f, t.gamma, 0.01f)
    }

    @Test fun leaningBackPastUpright() {
        assertEquals(120f, OrientationMath.tilt(rx(120.0)).beta, 0.05f)
    }

    @Test fun sideTilt() {
        assertEquals(30f, OrientationMath.tilt(ry(30.0)).gamma, 0.01f)
        assertEquals(-30f, OrientationMath.tilt(ry(-30.0)).gamma, 0.01f)
    }

    @Test fun readingAngleWithSideTilt() {
        val t = OrientationMath.tilt(mul(rx(45.0), ry(20.0)))
        assertEquals(45f, t.beta, 0.05f); assertEquals(20f, t.gamma, 0.05f)
    }

    @Test fun throttleLimitsRateAndIgnoresJitter() {
        val th = TiltThrottle(minIntervalNs = 33_000_000L, minChangeDeg = 0.3f)
        assertTrue(th.accept(0L, Tilt(45f, 0f)))
        assertFalse(th.accept(10_000_000L, Tilt(50f, 0f)))      // too soon
        assertFalse(th.accept(40_000_000L, Tilt(45.1f, 0.1f)))  // jitter
        assertTrue(th.accept(80_000_000L, Tilt(46f, 0f)))
        th.reset()
        assertTrue(th.accept(81_000_000L, Tilt(46f, 0f)))
    }

    @Test fun shaperCentresOnHoldingAngle() {
        val s = TiltShaper(gain = 2.5f)
        val first = s.shape(0L, Tilt(70f, 5f))   // held steeper and slightly tilted
        assertEquals(45f, first.beta, 0.01f); assertEquals(0f, first.gamma, 0.01f)
    }

    @Test fun shaperAmplifiesQuickMovement() {
        val s = TiltShaper(gain = 2.5f)
        s.shape(0L, Tilt(60f, 0f))
        val t = s.shape(50_000_000L, Tilt(70f, 10f))   // +10° within 50 ms
        assertEquals(45f + 25f, t.beta, 0.5f)
        assertEquals(25f, t.gamma, 0.5f)
    }

    @Test fun shaperDriftsBackWhenHeldAtNewAngle() {
        val s = TiltShaper(gain = 2.5f, baselineSeconds = 6f)
        s.shape(0L, Tilt(60f, 0f))
        var t = s.shape(20_000_000L, Tilt(70f, 0f))
        val early = t.beta
        var ns = 20_000_000L
        repeat(30 * 50) { ns += 20_000_000L; t = s.shape(ns, Tilt(70f, 0f)) } // 30 s at 50 Hz
        assertTrue(early > 65f)
        assertEquals(45f, t.beta, 0.5f)
    }

    @Test fun shaperResetRecentres() {
        val s = TiltShaper()
        s.shape(0L, Tilt(30f, 0f)); s.reset()
        assertEquals(45f, s.shape(1_000_000_000L, Tilt(80f, 0f)).beta, 0.01f)
    }

    @Test fun steadyShaperNeverDrifts() {
        val s = TiltShaper(gain = 2.5f, baselineSeconds = Float.POSITIVE_INFINITY)
        s.shape(0L, Tilt(60f, 0f))
        var t = Tilt(0f, 0f); var ns = 0L
        repeat(60 * 50) { ns += 20_000_000L; t = s.shape(ns, Tilt(70f, 4f)) } // held 60 s
        assertEquals(45f + 25f, t.beta, 0.01f)
        assertEquals(10f, t.gamma, 0.01f)
    }

    // --- Continuous tilt (gravity direction), unwrap and One Euro -------------------

    private fun up(x: Float, y: Float, z: Float): FloatArray {
        val n = kotlin.math.sqrt(x * x + y * y + z * z)
        return floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, x / n, y / n, z / n)
    }

    @Test fun gravityTiltMatchesW3cAtRestPositions() {
        GravityTilt.of(up(0f, 0f, 1f)).let { assertEquals(0f, it.beta, 0.01f); assertEquals(0f, it.gamma, 0.01f) }
        GravityTilt.of(up(0f, 1f, 0f)).let { assertEquals(90f, it.beta, 0.01f); assertEquals(0f, it.gamma, 0.01f) }
    }

    @Test fun gravityTiltIsContinuousThroughUpright() {
        // Sweep from 80° to 100° (leaning back past vertical) with a slight sideways tilt:
        // W3C gamma flips by ~180° here; gravity tilt must not jump.
        var prev: Tilt? = null
        for (i in 0..40) {
            val b = Math.toRadians(80.0 + i * 0.5)
            val t = GravityTilt.of(up(-0.08f, kotlin.math.sin(b).toFloat(), kotlin.math.cos(b).toFloat()))
            prev?.let {
                assertTrue("beta jump at $i", kotlin.math.abs(t.beta - it.beta) < 1.5f)
                assertTrue("gamma jump at $i", kotlin.math.abs(t.gamma - it.gamma) < 0.5f)
            }
            prev = t
        }
        assertEquals(100f, prev!!.beta, 1f)
        assertTrue(prev.gamma in 4f..5f)
    }

    @Test fun unwrapKeepsAnglesContinuousAcross180() {
        val u = Unwrap()
        assertEquals(170f, u.next(170f), 0.01f)
        assertEquals(190f, u.next(-170f), 0.01f)
        assertEquals(200f, u.next(-160f), 0.01f)
        assertEquals(175f, u.next(175f), 0.01f)
    }

    @Test fun oneEuroSmoothsJitterButFollowsMovement() {
        val f = OneEuro()
        var ns = 0L
        f.filter(ns, 45f)
        var out = 45f
        repeat(120) { i -> ns += 16_000_000L; out = f.filter(ns, 45f + if (i % 2 == 0) 0.6f else -0.6f) }
        assertTrue("jitter should be damped, got $out", kotlin.math.abs(out - 45f) < 0.25f)
        repeat(40) { ns += 16_000_000L; out = f.filter(ns, 60f) } // held at a new angle for 0.64 s
        assertTrue("should follow a real move, got $out", out > 58f)
    }
}
