package com.longestpipe.tlp.sensors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class GyreMathTest {
    @Test fun motionIsRotationVectorTimesPiInOriginalOrderAndSign() {
        val m = GyreMath.motion(floatArrayOf(0.5f, -0.25f, 1f, 0.3f))
        assertEquals(0.5 * PI, m[0], 1e-6)
        assertEquals(-0.25 * PI, m[1], 1e-6)
        assertEquals(PI, m[2], 1e-6)
        assertEquals(3, m.size)
    }

    @Test fun accelIsMagnitudeOverTenLikeMobMuPlat() {
        assertEquals(1.0, GyreMath.accelG(0f, 0f, 10f), 1e-9)
        assertEquals(0.981, GyreMath.accelG(0f, 9.81f, 0f), 1e-6)
        assertEquals(0.5, GyreMath.accelG(3f, 4f, 0f), 1e-9)
    }

    @Test fun jsOnlyForFiniteValues() {
        assertTrue(GyreMath.motionJs(doubleArrayOf(1.0, 2.0, 3.0))!!.contains("TLP.gyreMotion(1.0,2.0,3.0)"))
        assertNull(GyreMath.motionJs(doubleArrayOf(1.0, Double.NaN, 3.0)))
        assertTrue(GyreMath.accelJs(0.98)!!.contains("TLP.gyreAccel(0.98)"))
        assertNull(GyreMath.accelJs(-1.0))
        assertNull(GyreMath.accelJs(Double.POSITIVE_INFINITY))
    }

    private fun q(ax: Double, ay: Double, az: Double, deg: Double): FloatArray {
        val h = Math.toRadians(deg) / 2; val n = kotlin.math.sqrt(ax * ax + ay * ay + az * az); val s = kotlin.math.sin(h) / n
        return floatArrayOf((ax * s).toFloat(), (ay * s).toFloat(), (az * s).toFloat(), kotlin.math.cos(h).toFloat())
    }
    private fun mul(a: FloatArray, b: FloatArray): FloatArray { // quaternion product a*b (x,y,z,w)
        val (ax, ay, az, aw) = a.map { it.toDouble() }; val (bx, by, bz, bw) = b.map { it.toDouble() }
        return floatArrayOf((aw * bx + ax * bw + ay * bz - az * by).toFloat(), (aw * by - ax * bz + ay * bw + az * bx).toFloat(),
            (aw * bz + ax * by - ay * bx + az * bw).toFloat(), (aw * bw - ax * bx - ay * by - az * bz).toFloat())
    }
    private val upright = q(1.0, 0.0, 0.0, 90.0)

    @Test fun uprightFacingNorthIsTheCentreOfAllThree() {
        val a = GyreMath.axes(upright)
        for (v in a) assertEquals(0.0, v, 1e-4)
    }

    @Test fun eachMovementMovesOnlyItsOwnVoice() {
        val tip = GyreMath.axes(mul(upright, q(1.0, 0.0, 0.0, -30.0)))      // top tips away (about the phone's x axis)
        assertEquals(0.0, tip[1], 1e-3); assertEquals(0.0, tip[2], 1e-3); assertTrue(kotlin.math.abs(tip[0]) > 0.5)
        val steer = GyreMath.axes(mul(upright, q(0.0, 0.0, 1.0, 30.0)))    // steering wheel (about the screen's normal)
        assertEquals(0.0, steer[0], 1e-3); assertEquals(0.0, steer[2], 1e-3); assertTrue(kotlin.math.abs(steer[1]) > 0.5)
        val turn = GyreMath.axes(mul(q(0.0, 0.0, 1.0, 40.0), upright))      // turn round on the spot (about world up)
        assertEquals(0.0, turn[0], 1e-3); assertEquals(0.0, turn[1], 1e-3); assertEquals(Math.toRadians(40.0), kotlin.math.abs(turn[2]), 1e-3)
    }

    @Test fun fullTurnIsContinuous() {
        var prev = GyreMath.axes(upright)[2]
        for (d in 1..359) {
            val v = GyreMath.axes(mul(q(0.0, 0.0, 1.0, d.toDouble()), upright))[2]
            var dv = kotlin.math.abs(v - prev); if (dv > Math.PI) dv = 2 * Math.PI - dv
            assertTrue("jump at $d", dv < Math.toRadians(2.0)); prev = v
        }
    }
}
