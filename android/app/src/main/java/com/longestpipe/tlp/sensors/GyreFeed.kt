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
    /** The original MobMuPlat-Android /motion: rotation-vector components × π (all three move together). */
    fun motion(rotationVector: FloatArray): DoubleArray =
        DoubleArray(3) { rotationVector[it] * PI }

    /**
     * Gyre's three voices, one movement each (David, 15 Dec), in radians centred on the phone held
     * upright facing you (0 = upright; ±π is the far side of the circle):
     *  [0] tip   — towards / away from you
     *  [1] steer — left / right, like a steering wheel
     *  [2] turn  — turning round on the spot (compass heading)
     * Built from the orientation quaternion, so no Euler flips; each stays steady while the others move.
     */
    fun axes(rv: FloatArray): DoubleArray {
        val x = rv[0].toDouble(); val y = rv[1].toDouble(); val z = rv[2].toDouble()
        val w = if (rv.size > 3 && rv[3] != 0f) rv[3].toDouble() else kotlin.math.sqrt(maxOf(0.0, 1 - x * x - y * y - z * z))
        // world "up" seen from the phone (third row of the device→world rotation matrix)
        val ux = 2 * (x * z - w * y); val uy = 2 * (y * z + w * x); val uz = 1 - 2 * (x * x + y * y)
        val tip = kotlin.math.atan2(uz, uy + kotlin.math.abs(ux))
        val steer = kotlin.math.atan2(ux, uy + uz)
        // heading from whichever of the phone's back or top is more level, so it works upright and flat
        val bx = -2 * (x * z + w * y); val by = -2 * (y * z - w * x)            // back of the phone, east/north
        val tx = 2 * (x * y - w * z); val ty = 1 - 2 * (x * x + z * z)           // top of the phone, east/north
        val bl = kotlin.math.hypot(bx, by); val tl = kotlin.math.hypot(tx, ty)
        // the back's direction is unaffected by steering, so use it unless the phone is nearly flat
        val k = ((bl - 0.15) / 0.3).coerceIn(0.0, 1.0); val wb = k * k * (3 - 2 * k)
        val hx = (if (bl > 1e-6) bx / bl else 0.0) * wb + (if (tl > 1e-6) tx / tl else 0.0) * (1 - wb)
        val hy = (if (bl > 1e-6) by / bl else 0.0) * wb + (if (tl > 1e-6) ty / tl else 0.0) * (1 - wb)
        val turn = kotlin.math.atan2(hx, hy)
        return doubleArrayOf(tip, steer, turn)
    }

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
            Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GAME_ROTATION_VECTOR -> GyreMath.motionJs(GyreMath.axes(e.values))
            Sensor.TYPE_ACCELEROMETER -> GyreMath.accelJs(GyreMath.accelG(e.values[0], e.values[1], e.values[2]))
            else -> null
        } ?: return
        main.post { if (running) send(js) }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
