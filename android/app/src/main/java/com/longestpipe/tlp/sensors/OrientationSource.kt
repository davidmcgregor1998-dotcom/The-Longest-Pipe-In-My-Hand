package com.longestpipe.tlp.sensors

import android.app.Activity
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface

/**
 * Screen-relative tilt for the page. Uses the game rotation vector (gyro +
 * accelerometer, no compass), so it is smooth and unaffected by nearby magnets.
 * Only runs between start() and stop(); MainActivity calls those from
 * onResume/onPause, so nothing listens while the home screen is not in front.
 */
class OrientationSource(
    private val activity: Activity,
    /** raw = screen-relative W3C angles; sent = what the page receives in the current [TiltMode]. */
    private val onTilt: (raw: Tilt, sent: Tilt) -> Unit,
) : SensorEventListener {

    private val sm = activity.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? =
        sm?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) ?: sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val throttle = TiltThrottle()
    private var mode = TiltMode.SHAPED
    private var shaper = TiltShaper()
    private val unwrap = Unwrap()
    private val betaFilter = OneEuro()
    private val gammaFilter = OneEuro()
    private val raw = FloatArray(9)
    private val screen = FloatArray(9)
    private var running = false

    val available: Boolean get() = sensor != null

    fun start() {
        if (running || sensor == null) return
        throttle.reset(); unwrap.reset(); betaFilter.reset(); gammaFilter.reset()
        mode = TiltSettings.mode(activity)
        shaper = when (mode) {
            TiltMode.STEADY -> TiltShaper(baselineSeconds = Float.POSITIVE_INFINITY) // centre fixed at first sample
            else -> TiltShaper()
        }
        running = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        if (!running) return
        sm?.unregisterListener(this)
        running = false
    }

    override fun onSensorChanged(e: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(raw, e.values)
        @Suppress("DEPRECATION")
        val rotation = activity.windowManager.defaultDisplay.rotation
        val (ax, ay) = when (rotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
        SensorManager.remapCoordinateSystem(raw, ax, ay, screen)
        val raw = OrientationMath.tilt(screen) // W3C angles, shown in the readout and sent in RAW mode
        val sent = if (mode == TiltMode.RAW) raw else {
            // Continuous gravity-based tilt, unwrapped and jitter-filtered, then re-centred.
            val g = GravityTilt.of(screen)
            val smooth = Tilt(betaFilter.filter(e.timestamp, unwrap.next(g.beta)), gammaFilter.filter(e.timestamp, g.gamma))
            shaper.shape(e.timestamp, smooth)
        }
        if (throttle.accept(e.timestamp, sent)) onTilt(raw, sent)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
