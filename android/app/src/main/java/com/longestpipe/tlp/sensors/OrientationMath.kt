package com.longestpipe.tlp.sensors

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2

/** W3C DeviceOrientation angles in degrees. beta: front/back tilt (−180..180), gamma: left/right (−90..90). */
data class Tilt(val beta: Float, val gamma: Float)

object OrientationMath {

    /**
     * Converts a row-major 3×3 device→world rotation matrix (as produced by
     * SensorManager.getRotationMatrixFromVector, already remapped to the screen)
     * into W3C beta/gamma. Same decomposition Chromium uses for the browser's own
     * deviceorientation event, so the page sees the values it was designed against:
     * flat on a table ≈ (0, 0), upright facing you ≈ (90, 0).
     */
    fun tilt(r: FloatArray): Tilt {
        require(r.size >= 9)
        val beta: Double
        val gamma: Double
        when {
            r[8] > 0f -> {
                beta = asin(r[7].toDouble().coerceIn(-1.0, 1.0))
                gamma = atan2(-r[6].toDouble(), r[8].toDouble())
            }
            r[8] < 0f -> {
                var b = -asin(r[7].toDouble().coerceIn(-1.0, 1.0))
                b += if (b >= 0) -PI else PI
                beta = b
                gamma = atan2(r[6].toDouble(), -r[8].toDouble())
            }
            r[6] > 0f -> {
                beta = asin(r[7].toDouble().coerceIn(-1.0, 1.0))
                gamma = -PI / 2
            }
            r[6] < 0f -> {
                var b = -asin(r[7].toDouble().coerceIn(-1.0, 1.0))
                b += if (b >= 0) -PI else PI
                beta = b
                gamma = -PI / 2
            }
            else -> {
                beta = if (r[7] > 0f) PI / 2 else -PI / 2
                gamma = 0.0
            }
        }
        return Tilt(Math.toDegrees(beta).toFloat(), Math.toDegrees(gamma).toFloat())
    }
}

/**
 * Continuous tilt from the direction of gravity in screen coordinates (third row of the
 * screen-remapped rotation matrix: world "up" seen from the phone). Unlike W3C Euler angles,
 * nothing flips near upright: beta = atan2(up.y, up.z) (flat 0, upright 90, leaning back > 90),
 * gamma = asin(-up.x) (right edge down positive, ±90). Near flat both equal the W3C values.
 * Turning around the vertical axis (compass direction) is deliberately ignored.
 */
object GravityTilt {
    fun of(r: FloatArray): Tilt {
        require(r.size >= 9)
        val ux = r[6].toDouble(); val uy = r[7].toDouble(); val uz = r[8].toDouble()
        val beta = Math.toDegrees(atan2(uy, uz))
        val gamma = Math.toDegrees(asin((-ux).coerceIn(-1.0, 1.0)))
        return Tilt(beta.toFloat(), gamma.toFloat())
    }
}

/** Keeps an angle continuous across the ±180° seam (phone tipped past face-down). */
class Unwrap {
    private var last = Float.NaN
    private var offset = 0f
    fun next(deg: Float): Float {
        if (!last.isNaN()) {
            val d = deg - last
            if (d > 180f) offset -= 360f else if (d < -180f) offset += 360f
        }
        last = deg
        return deg + offset
    }
    fun reset() { last = Float.NaN; offset = 0f }
}

/**
 * One Euro filter (Casiez, Roussel & Vogel, CHI 2012): heavy smoothing while the hand is still,
 * little lag when it moves. [minCutoff] Hz sets the resting smoothness, [beta] how quickly the
 * cutoff opens with speed (deg/s).
 */
class OneEuro(private val minCutoff: Float = 0.8f, private val beta: Float = 0.015f, private val dCutoff: Float = 1.0f) {
    private var x = Float.NaN
    private var dx = 0f
    private var lastNs = 0L

    private fun alpha(cutoff: Float, dt: Float): Float {
        val tau = 1f / (2f * PI.toFloat() * cutoff)
        return 1f / (1f + tau / dt)
    }

    fun filter(timeNs: Long, value: Float): Float {
        if (x.isNaN()) { x = value; lastNs = timeNs; return value }
        val dt = ((timeNs - lastNs) / 1e9f).coerceIn(1e-4f, 0.5f)
        lastNs = timeNs
        val rawDx = (value - x) / dt
        dx += alpha(dCutoff, dt) * (rawDx - dx)
        val cutoff = minCutoff + beta * abs(dx)
        x += alpha(cutoff, dt) * (value - x)
        return x
    }

    fun reset() { x = Float.NaN; dx = 0f }
}

/**
 * Decides which samples are worth sending to the page: at most one per
 * [minIntervalNs], and only when the tilt moved by at least [minChangeDeg].
 * Keeps evaluateJavascript traffic low on the Jelly Star.
 */
class TiltThrottle(
    private val minIntervalNs: Long = 16_000_000L, // ~60 Hz; the page eases between samples
    private val minChangeDeg: Float = 0.05f,
) {
    private var lastNs = Long.MIN_VALUE / 2
    private var last: Tilt? = null

    fun accept(timeNs: Long, t: Tilt): Boolean {
        if (timeNs - lastNs < minIntervalNs) return false
        val prev = last
        if (prev != null && abs(prev.beta - t.beta) < minChangeDeg && abs(prev.gamma - t.gamma) < minChangeDeg) return false
        lastNs = timeNs
        last = t
        return true
    }

    fun reset() {
        lastNs = Long.MIN_VALUE / 2
        last = null
    }
}

/**
 * Turns raw tilt into what the page should see.
 *
 * - Re-centres on how the phone is actually being held: a slow baseline follows
 *   the holding angle (time constant [baselineSeconds]), so a resting hand maps
 *   to the page's centre (beta [centreBeta], gamma 0) whatever the angle.
 * - Multiplies movement away from that baseline by [gain], so small wrist
 *   movements travel further.
 *
 * Edges stay hidden because the page clamps its shift (±35 px x, ±25 px y in
 * First Metre and home v0.3), below the landscape's 15% overscan (about 52 × 93 px
 * on the Jelly Star's 349 × 621 viewport). This only changes how quickly the page
 * reaches its own limits.
 */
class TiltShaper(
    private val gain: Float = 1.6f,
    private val baselineSeconds: Float = 10f,
    private val centreBeta: Float = 45f,
) {
    private var betaBase = Float.NaN
    private var gammaBase = 0f
    private var lastNs = 0L

    fun reset() {
        betaBase = Float.NaN
    }

    fun shape(timeNs: Long, t: Tilt): Tilt {
        if (betaBase.isNaN()) {
            betaBase = t.beta
            gammaBase = t.gamma
            lastNs = timeNs
        }
        val dt = ((timeNs - lastNs) / 1e9f).coerceIn(0f, 0.5f)
        lastNs = timeNs
        val a = 1f - kotlin.math.exp(-dt / baselineSeconds)
        betaBase += (t.beta - betaBase) * a
        gammaBase += (t.gamma - gammaBase) * a
        val db = (t.beta - betaBase).coerceIn(-90f, 90f)
        val dg = (t.gamma - gammaBase).coerceIn(-90f, 90f)
        return Tilt(centreBeta + gain * db, gain * dg)
    }
}
