package com.longestpipe.tlp.probe

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Events the detector can emit. Contract for issue #2 (see docs/technical/somatic.md). */
sealed interface SomaticEvent {
    val timeNs: Long

    /** A deliberate wrist twist about the phone's long axis. direction = +1 or -1. */
    data class Twist(override val timeNs: Long, val direction: Int, val degrees: Float) : SomaticEvent

    /** The phone has been held still for [STILL_WINDOW_NS]. Fires once per still period. */
    data class Still(override val timeNs: Long) : SomaticEvent
}

/**
 * Foreground-only gesture detection from raw sensor samples. Pure Kotlin with no
 * Android types, so it runs in JVM unit tests. Feed it from onSensorChanged.
 *
 * Twist: integrate gyroscope rotation about the device Y axis (the long axis when
 * held upright) over a sliding window; a large enough turn inside the window is a twist.
 *
 * Stillness: the spread of accelerometer magnitude across a window stays below a
 * threshold. calibrate() measures the device's own noise to set that threshold.
 */
class SomaticDetector(
    var twistDegrees: Float = 75f,
    private val twistWindowNs: Long = 450_000_000L,
    private val refractoryNs: Long = 900_000_000L,
) {
    /** Accel-magnitude spread (m/s²) below which the phone counts as still. */
    var stillThreshold: Float = DEFAULT_STILL_THRESHOLD
        private set

    private val gyro = ArrayDeque<Pair<Long, Float>>() // (time, radians turned in this step)
    private var lastGyroNs = 0L
    private var lastTwistNs = Long.MIN_VALUE / 2

    private val accel = ArrayDeque<Pair<Long, Float>>() // (time, |a|)
    private var stillArmed = true

    private var calibrating = false
    private val calibration = ArrayList<Float>()

    fun startCalibration() {
        calibrating = true
        calibration.clear()
    }

    /** Ends calibration. Returns the new threshold, or null if too few samples arrived. */
    fun finishCalibration(): Float? {
        calibrating = false
        if (calibration.size < 20) return null
        val spread = calibration.max() - calibration.min()
        stillThreshold = max(MIN_STILL_THRESHOLD, spread * 3f)
        return stillThreshold
    }

    fun onGyro(timeNs: Long, x: Float, y: Float, z: Float): SomaticEvent? {
        val dt = if (lastGyroNs == 0L) 0f else (timeNs - lastGyroNs) / 1e9f
        lastGyroNs = timeNs
        if (dt <= 0f || dt > 0.2f) return null // first sample, or a gap after pause
        gyro.addLast(timeNs to y * dt)
        while (gyro.isNotEmpty() && timeNs - gyro.first().first > twistWindowNs) gyro.removeFirst()

        if (timeNs - lastTwistNs < refractoryNs) return null
        val turned = Math.toDegrees(gyro.sumOf { it.second.toDouble() }).toFloat()
        if (abs(turned) < twistDegrees) return null

        lastTwistNs = timeNs
        gyro.clear()
        return SomaticEvent.Twist(timeNs, if (turned > 0) 1 else -1, abs(turned))
    }

    fun onAccel(timeNs: Long, x: Float, y: Float, z: Float): SomaticEvent? {
        val mag = sqrt(x * x + y * y + z * z)
        if (calibrating) {
            calibration.add(mag)
            return null
        }
        accel.addLast(timeNs to mag)
        while (accel.isNotEmpty() && timeNs - accel.first().first > STILL_WINDOW_NS) accel.removeFirst()

        val covered = timeNs - accel.first().first >= STILL_WINDOW_NS * 9 / 10
        var lo = Float.MAX_VALUE
        var hi = -Float.MAX_VALUE
        for ((_, m) in accel) { if (m < lo) lo = m; if (m > hi) hi = m }
        val spread = hi - lo

        if (!stillArmed) {
            // Re-arm only after clear movement, so one still period gives one event.
            if (spread > stillThreshold * 2f) stillArmed = true
            return null
        }
        if (covered && spread < stillThreshold) {
            stillArmed = false
            return SomaticEvent.Still(timeNs)
        }
        return null
    }

    companion object {
        const val STILL_WINDOW_NS = 1_500_000_000L
        const val DEFAULT_STILL_THRESHOLD = 0.25f
        const val MIN_STILL_THRESHOLD = 0.08f
    }
}
