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
 * Decides which samples are worth sending to the page: at most one per
 * [minIntervalNs], and only when the tilt moved by at least [minChangeDeg].
 * Keeps evaluateJavascript traffic low on the Jelly Star.
 */
class TiltThrottle(
    private val minIntervalNs: Long = 33_000_000L, // ~30 Hz
    private val minChangeDeg: Float = 0.3f,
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
    private val gain: Float = 2.5f,
    private val baselineSeconds: Float = 6f,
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
