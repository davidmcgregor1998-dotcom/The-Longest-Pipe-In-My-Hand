package com.longestpipe.tlp.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.sqrt

/**
 * Raw motion for Gyre, in the conventions of the original MobMuPlat Android app
 * (MainActivity.onSensorChanged), which the Gyre patch was written against:
 *
 *  - /motion: TYPE_ROTATION_VECTOR values[0], [1], [2], each multiplied by pi, unchanged order and sign.
 *  - /accel:  TYPE_ACCELEROMETER values negated and divided by 10; Gyre uses its magnitude,
 *             so we send |a| / 10 (MobMuPlat's "g", not / 9.80665).
 *  - both at SENSOR_DELAY_NORMAL, no smoothing, centring, clamping or gain.
 *
 * Completely separate from the landscape tilt (OrientationSource): tilt modes, the
 * reduce-motion setting and the shaper never touch these values.
 */
object GyreMath {
    fun motion(rotationVector: FloatArray): DoubleArray =
        DoubleArray(3) { rotationVector[it] * PI }

    fun accelG(x: Float, y: Float, z: Float): Double =
        sqrt((x * x + y * y + z * z).toDouble()) / 10.0

    /** JS call for the page; null if any value isn't finite. */
    fun motionJs(m: DoubleArray): String? =
        if (m.all { it.isFinite() }) "window.TLP&&TLP.gyreMotion&&TLP.gyreMotion(${m[0]},${m[1]},${m[2]})" else null

    fun accelJs(g: Double): String? =
        if (g.isFinite() && g >= 0) "window.TLP&&TLP.gyreAccel&&TLP.gyreAccel($g)" else null
}

class GyreFeed(context: Context, private val send: (String) -> Unit) : SensorEventListener {
    private val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    // The original uses the geomagnetic rotation vector; fall back only if a phone lacks it.
    private val rotation: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        ?: sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val accel: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val main = Handler(Looper.getMainLooper())
    private var running = false

    /** True only when both feeds can actually be provided (drives TLPCapabilities.gyreRawMotion). */
    val available: Boolean get() = rotation != null && accel != null

    fun start() {
        if (running || !available) return
        running = true
        sm.registerListener(this, rotation, SensorManager.SENSOR_DELAY_NORMAL)
        sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_NORMAL)
    }

    fun stop() {
        if (!running) return
        running = false
        sm.unregisterListener(this)
    }

    override fun onSensorChanged(e: SensorEvent) {
        if (!running) return
        val js = when (e.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GAME_ROTATION_VECTOR -> GyreMath.motionJs(GyreMath.motion(e.values))
            Sensor.TYPE_ACCELEROMETER -> GyreMath.accelJs(GyreMath.accelG(e.values[0], e.values[1], e.values[2]))
            else -> null
        } ?: return
        main.post { if (running) send(js) }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
