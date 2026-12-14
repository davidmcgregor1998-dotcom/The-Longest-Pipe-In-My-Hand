package com.longestpipe.tlp.probe

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.webkit.WebView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Issue #2 capability probe. A separate app from the launcher so nothing here can
 * affect the home screen. Sensors are read only while this screen is in front.
 * Nothing is recorded or sent anywhere; "COPY REPORT" puts JSON on the clipboard.
 */
class ProbeActivity : Activity(), SensorEventListener {

    private lateinit var sm: SensorManager
    private val detector = SomaticDetector()
    private val ui = Handler(Looper.getMainLooper())

    private val latest = HashMap<Int, FloatArray>()
    private val keyLog = ArrayList<String>()
    private val eventLog = ArrayList<String>()
    private var gesturesOn = false
    private var calibrationNote = "not run"
    private var notificationResult = "not run"

    private lateinit var liveView: TextView
    private lateinit var gestureView: TextView
    private lateinit var keyView: TextView
    private lateinit var gestureToggle: TextView

    // Design pass 1 palette (issue #6).
    private val bg = Color.parseColor("#0B0B0B")
    private val ink = Color.parseColor("#B3D8DCE0")
    private val dim = Color.parseColor("#66D8DCE0")
    private val blue = Color.parseColor("#8FD3FF")
    private val face = Typeface.create("sans-serif-condensed", Typeface.NORMAL)
    private val mono = Typeface.MONOSPACE

    private val liveTypes = listOf(
        Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_PROXIMITY,
        Sensor.TYPE_LIGHT, Sensor.TYPE_GAME_ROTATION_VECTOR,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sm = getSystemService(SensorManager::class.java)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(10f); setPadding(p, p, p, p)
            setBackgroundColor(bg)
        }
        col.addView(label("TLP / PROBE 0.2 · ISSUE #2"))
        col.addView(action("COPY REPORT") { copyReport() })

        col.addView(label("DEVICE"))
        col.addView(body(deviceSummary(), mono))

        col.addView(label("LIVE · FOREGROUND ONLY"))
        liveView = body("…", mono); col.addView(liveView)

        col.addView(label("GESTURES · OFF UNTIL YOU TURN THEM ON"))
        gestureToggle = action("TURN GESTURES ON") { toggleGestures() }; col.addView(gestureToggle)
        col.addView(action("CALIBRATE STILLNESS · PHONE FLAT ON A TABLE, 2 S") { calibrate() })
        col.addView(body("Twist: turn your wrist quickly, about a quarter turn, as if turning a key. " +
            "Still: hold the phone still for 1.5 s. Both buzz and are logged below.", face, dim))
        gestureView = body("—", mono); col.addView(gestureView)

        col.addView(label("KEYS · PRESS THE PROGRAMMABLE KEY, VOLUME, ETC."))
        keyView = body("—", mono); col.addView(keyView)

        col.addView(label("LEDS"))
        col.addView(action("TEST NOTIFICATION LIGHT (LIGHT BLUE)") { testNotificationLight() })
        col.addView(body(ledSummary(), mono))

        col.addView(label("ALL SENSORS"))
        col.addView(body(sensorInventory().joinToString("\n") { s ->
            "${typeName(s.type)} · ${s.name} · ${s.vendor}" + if (s.isWakeUpSensor) " · wake" else ""
        }, mono, dim))

        setContentView(ScrollView(this).apply { setBackgroundColor(bg); addView(col) })
    }

    override fun onResume() {
        super.onResume()
        liveTypes.forEach { t -> sm.getDefaultSensor(t)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) } }
        ui.post(refresh)
    }

    override fun onPause() {
        sm.unregisterListener(this)
        ui.removeCallbacks(refresh)
        super.onPause()
    }

    // --- Sensors ---------------------------------------------------------------

    override fun onSensorChanged(e: SensorEvent) {
        latest[e.sensor.type] = e.values.clone()
        if (!gesturesOn && !calibratingNow) return
        val ev = when (e.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> detector.onGyro(e.timestamp, e.values[0], e.values[1], e.values[2])
            Sensor.TYPE_ACCELEROMETER -> detector.onAccel(e.timestamp, e.values[0], e.values[1], e.values[2])
            else -> null
        } ?: return
        if (!gesturesOn) return
        val line = when (ev) {
            is SomaticEvent.Twist -> "TWIST ${if (ev.direction > 0) "→" else "←"} %.0f°".format(ev.degrees)
            is SomaticEvent.Still -> "STILL"
        }
        log(eventLog, line)
        gestureView.text = eventLog.joinToString("\n")
        gestureView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

    private val refresh = object : Runnable {
        override fun run() {
            val sb = StringBuilder()
            latest[Sensor.TYPE_ACCELEROMETER]?.let { sb.append("ACC  ").append(fmt(it, 3)).append(" m/s²\n") }
            latest[Sensor.TYPE_GYROSCOPE]?.let { sb.append("GYRO ").append(fmt(it, 3)).append(" rad/s\n") }
            latest[Sensor.TYPE_GAME_ROTATION_VECTOR]?.let { sb.append("ROT  ").append(fmt(it, 3)).append('\n') }
            latest[Sensor.TYPE_PROXIMITY]?.let { sb.append("PROX %.1f cm\n".format(it[0])) }
            latest[Sensor.TYPE_LIGHT]?.let { sb.append("LUX  %.0f\n".format(it[0])) }
            if (gesturesOn) sb.append("TWIST NOW %3.0f° / NEEDS %.0f°\n".format(detector.windowDegrees, detector.twistDegrees))
            sb.append("STILL THRESHOLD %.3f m/s² (calibration: %s)".format(detector.stillThreshold, calibrationNote))
            liveView.text = sb
            ui.postDelayed(this, 120)
        }
    }

    private var calibratingNow = false

    private fun calibrate() {
        calibratingNow = true
        detector.startCalibration()
        toast("HOLD STILL…")
        ui.postDelayed({
            val r = detector.finishCalibration()
            calibratingNow = false
            calibrationNote = when (r) {
                is SomaticDetector.Calibration.Ok -> "ok, noise %.3f".format(r.spread)
                is SomaticDetector.Calibration.Moved -> "rejected, phone moved (spread %.2f)".format(r.spread)
                SomaticDetector.Calibration.TooFewSamples -> "failed, no accelerometer samples"
            }
            toast(when (r) {
                is SomaticDetector.Calibration.Ok -> "CALIBRATED"
                is SomaticDetector.Calibration.Moved -> "PHONE MOVED · PUT IT ON A TABLE AND TRY AGAIN"
                SomaticDetector.Calibration.TooFewSamples -> "CALIBRATION FAILED"
            })
        }, 2000)
    }

    private fun toggleGestures() {
        gesturesOn = !gesturesOn
        gestureToggle.text = if (gesturesOn) "TURN GESTURES OFF" else "TURN GESTURES ON"
        gestureToggle.setTextColor(if (gesturesOn) blue else ink)
    }

    // --- Keys ------------------------------------------------------------------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            log(keyLog, "${KeyEvent.keyCodeToString(event.keyCode)} code=${event.keyCode} scan=${event.scanCode} dev=${event.device?.name ?: "?"}")
            keyView.text = keyLog.joinToString("\n")
        }
        // Never consume: volume, power and anything else keep working normally.
        return super.dispatchKeyEvent(event)
    }

    // --- LEDs ------------------------------------------------------------------

    private fun ledSummary(): String =
        "No public Android API controls the rear LEDs. The test posts a notification " +
            "asking for a light-blue light; note whether the rear LEDs react and in what colour."

    private fun testNotificationLight() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFY)
            return
        }
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL, "Probe light test", NotificationManager.IMPORTANCE_DEFAULT).apply {
            enableLights(true)
            lightColor = blue
            setSound(null, null)
        }
        nm.createNotificationChannel(channel)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.star_on)
            .setContentTitle("TLP probe")
            .setContentText("Light test. Lock the screen to see if the rear LEDs react.")
            .setAutoCancel(true)
            .build()
        nm.notify(1, n)
        notificationResult = "posted (light ${Integer.toHexString(blue)})"
        toast("POSTED · LOCK THE SCREEN AND WATCH THE BACK")
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_NOTIFY) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) testNotificationLight()
            else notificationResult = "notification permission declined"
        }
    }

    // --- Report ----------------------------------------------------------------

    private fun copyReport() {
        val dm = resources.displayMetrics
        val json = JSONObject().apply {
            put("probe", "0.2")
            put("time", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.UK).format(Date()))
            put("device", JSONObject().apply {
                put("manufacturer", Build.MANUFACTURER); put("model", Build.MODEL); put("device", Build.DEVICE)
                put("android", Build.VERSION.RELEASE); put("sdk", Build.VERSION.SDK_INT)
                put("build", Build.DISPLAY)
            })
            put("display", JSONObject().apply {
                put("px", "${dm.widthPixels}x${dm.heightPixels}"); put("densityDpi", dm.densityDpi)
                put("dp", "%.0fx%.0f".format(dm.widthPixels / dm.density, dm.heightPixels / dm.density))
                put("fontScale", resources.configuration.fontScale.toDouble())
            })
            put("webview", webViewVersion())
            put("sensors", JSONArray().apply {
                sensorInventory().forEach { s ->
                    put(JSONObject().apply {
                        put("type", typeName(s.type)); put("name", s.name); put("vendor", s.vendor)
                        put("maxRange", s.maximumRange.toDouble()); put("resolution", s.resolution.toDouble())
                        put("minDelayUs", s.minDelay); put("wakeUp", s.isWakeUpSensor)
                    })
                }
            })
            put("stillThreshold", detector.stillThreshold.toDouble())
            put("calibration", calibrationNote)
            put("gestureEvents", JSONArray(eventLog))
            put("keys", JSONArray(keyLog))
            put("notificationLight", notificationResult)
        }
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("TLP probe report", json.toString(2)))
        toast("REPORT COPIED · PASTE IT TO CLAUDE")
    }

    // --- Helpers ---------------------------------------------------------------

    private fun deviceSummary(): String {
        val dm = resources.displayMetrics
        return "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
            "${dm.widthPixels}×${dm.heightPixels} px · ${dm.densityDpi} dpi · " +
            "%.0f×%.0f dp\n".format(dm.widthPixels / dm.density, dm.heightPixels / dm.density) +
            "WebView ${webViewVersion()}"
    }

    private fun webViewVersion(): String =
        WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" } ?: "none"

    private fun sensorInventory(): List<Sensor> = sm.getSensorList(Sensor.TYPE_ALL).sortedBy { it.type }

    private fun typeName(type: Int): String = when (type) {
        Sensor.TYPE_ACCELEROMETER -> "accelerometer"
        Sensor.TYPE_GYROSCOPE -> "gyroscope"
        Sensor.TYPE_MAGNETIC_FIELD -> "magnetometer"
        Sensor.TYPE_PROXIMITY -> "proximity"
        Sensor.TYPE_LIGHT -> "light"
        Sensor.TYPE_GRAVITY -> "gravity"
        Sensor.TYPE_LINEAR_ACCELERATION -> "linear_acceleration"
        Sensor.TYPE_ROTATION_VECTOR -> "rotation_vector"
        Sensor.TYPE_GAME_ROTATION_VECTOR -> "game_rotation_vector"
        Sensor.TYPE_STEP_COUNTER -> "step_counter"
        Sensor.TYPE_STEP_DETECTOR -> "step_detector"
        Sensor.TYPE_SIGNIFICANT_MOTION -> "significant_motion"
        Sensor.TYPE_PRESSURE -> "pressure"
        else -> "type_$type"
    }

    private fun fmt(v: FloatArray, n: Int) = v.take(n).joinToString(" ") { "%+6.2f".format(it) }

    private fun log(list: MutableList<String>, line: String) {
        val t = SimpleDateFormat("HH:mm:ss", Locale.UK).format(Date())
        list.add(0, "$t  $line")
        if (list.size > 20) list.removeAt(list.lastIndex)
    }

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    private fun label(s: String) = TextView(this).apply {
        text = s; setTextColor(dim); typeface = face
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f); letterSpacing = 0.1f
        setPadding(0, dp(14f), 0, dp(4f))
    }

    private fun body(s: String, tf: Typeface, color: Int = ink) = TextView(this).apply {
        text = s; setTextColor(color); typeface = tf
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (tf == mono) 11f else 13f)
        setTextIsSelectable(false)
    }

    private fun action(s: String, onClick: () -> Unit) = TextView(this).apply {
        text = s; setTextColor(ink); typeface = face
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        minHeight = dp(44f); gravity = android.view.Gravity.CENTER_VERTICAL
        isClickable = true; isFocusable = true
        setOnClickListener { setTextColor(blue); postDelayed({ if (this != gestureToggleOrNull()) setTextColor(ink) }, 300); onClick() }
    }

    private fun gestureToggleOrNull(): View? = if (::gestureToggle.isInitialized) gestureToggle else null

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private companion object {
        const val CHANNEL = "tlp_probe_light"
        const val REQ_NOTIFY = 7
    }
}
