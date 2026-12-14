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
}
