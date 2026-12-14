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
        val th = TiltThrottle()
        assertTrue(th.accept(0L, Tilt(45f, 0f)))
        assertFalse(th.accept(10_000_000L, Tilt(50f, 0f)))      // too soon
        assertFalse(th.accept(40_000_000L, Tilt(45.1f, 0.1f)))  // jitter
        assertTrue(th.accept(80_000_000L, Tilt(46f, 0f)))
        th.reset()
        assertTrue(th.accept(81_000_000L, Tilt(46f, 0f)))
    }
}
