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
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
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
 * Issue #2 capability probe, as a guided test: one step on screen at a time,
 * each saying exactly what to do, with live feedback and a NEXT button.
 * Separate app from the launcher. Sensors run only while this screen is in front.
 * Nothing is recorded or sent; the last step copies a JSON report to the clipboard.
 */
class ProbeActivity : Activity(), SensorEventListener {

    private lateinit var sm: SensorManager
    private val detector = SomaticDetector()
    private val ui = Handler(Looper.getMainLooper())

    // Results for the report.
    private var calibrationNote = "not run"
    private var twistRight = 0
    private var twistLeft = 0
    private val twistPeaks = ArrayList<Int>() // every deliberate-looking turn, hit or miss
    private var stillCount = 0
    private val keyLog = ArrayList<String>()
    private val lightAnswers = LinkedHashMap<String, String>()

    // Live state.
    private var step = 0
    private var calibrating = false
    private var peak = 0f

    // Design pass 1 palette (issue #6).
    private val bg = Color.parseColor("#0B0B0B")
    private val ink = Color.parseColor("#B3D8DCE0")
    private val dim = Color.parseColor("#66D8DCE0")
    private val blue = Color.parseColor("#8FD3FF")
    private val face = Typeface.create("sans-serif-condensed", Typeface.NORMAL)

    private lateinit var stepLabel: TextView
    private lateinit var stepTitle: TextView
    private lateinit var stepBody: TextView
    private lateinit var live: TextView
    private lateinit var actions: LinearLayout

    private val steps = listOf("CALIBRATE", "TWIST", "STILL", "KEYS", "LIGHTS", "REPORT")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sm = getSystemService(SensorManager::class.java)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(14f); setPadding(p, p, p, p)
            setBackgroundColor(bg)
        }
        stepLabel = text("", 10f, dim).apply { letterSpacing = 0.12f }
        stepTitle = text("", 30f, ink).apply { setPadding(0, dp(6f), 0, dp(10f)) }
        stepBody = text("", 16f, ink).apply { setLineSpacing(0f, 1.25f) }
        live = text("", 18f, blue).apply { setPadding(0, dp(16f), 0, dp(16f)); typeface = Typeface.MONOSPACE }
        actions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listOf(stepLabel, stepTitle, stepBody, live, actions).forEach(col::addView)

        setContentView(ScrollView(this).apply { setBackgroundColor(bg); isFillViewport = true; addView(col) })
        show(0)
    }

    override fun onResume() {
        super.onResume()
        listOf(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE).forEach { t ->
            sm.getDefaultSensor(t)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        }
        ui.post(tick)
    }

    override fun onPause() {
        sm.unregisterListener(this)
        ui.removeCallbacks(tick)
        super.onPause()
    }

    // --- Steps -----------------------------------------------------------------

    private fun show(i: Int) {
        step = i
        stepLabel.text = "TLP PROBE 0.2 · STEP ${i + 1} OF ${steps.size}"
        stepTitle.text = steps[i]
        live.text = ""
        actions.removeAllViews()
        when (steps[i]) {
            "CALIBRATE" -> {
                stepBody.text = "Put the phone flat on a table, screen up.\n\nTap START, then don't touch it for 2 seconds."
                actions.addView(button("START") { calibrate() })
                actions.addView(button("SKIP →") { show(i + 1) })
            }
            "TWIST" -> {
                stepBody.text = "Hold the phone upright, as if reading it.\n\n" +
                    "Quickly turn your wrist about a quarter turn, like turning a key, then back.\n\n" +
                    "Do it 5 times turning right, then 5 times turning left. Each one that counts buzzes."
                actions.addView(button("NEXT →") { show(i + 1) })
            }
            "STILL" -> {
                stepBody.text = "Hold the phone in your hand, as still as you naturally can, for about 3 seconds.\n\n" +
                    "Move it around a bit, then hold still again. Do this 3 times. Each one that counts buzzes."
                actions.addView(button("NEXT →") { show(i + 1) })
            }
            "KEYS" -> {
                stepBody.text = "Press the programmable key on the side: once short, once long, then a double press.\n\n" +
                    "Then press volume up and volume down.\n\n" +
                    "Anything this app can see appears below. Nothing showing is also a result."
                actions.addView(button("NEXT →") { show(i + 1) })
            }
            "LIGHTS" -> {
                stepBody.text = "First switch off any setting that keeps the back light on all the time, so changes are visible.\n\n" +
                    "Then for each test: tap it, turn the phone over to watch the back, and answer."
                lightTest("A · SILENT NOTIFICATION", "silentNotification") { postNotification(withSound = false) }
                lightTest("B · NOTIFICATION WITH SOUND", "soundNotification") { postNotification(withSound = true) }
                lightTest("C · TONE PATTERN (MEDIA VOLUME UP)", "tonePattern") { playTones() }
                actions.addView(button("NEXT →") { show(i + 1) })
            }
            "REPORT" -> {
                stepBody.text = "Done. Tap COPY REPORT and paste it into the chat with Claude."
                live.text = summary()
                actions.addView(button("COPY REPORT") { copyReport() })
                actions.addView(button("← START AGAIN") { show(0) })
            }
        }
    }

    private fun lightTest(title: String, key: String, run: () -> Unit) {
        val answer = text(lightAnswers[key]?.let { "recorded: $it" } ?: "", 13f, dim)
        actions.addView(button(title) { run() })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun choice(s: String) = button(s) {
            lightAnswers[key] = s.lowercase(Locale.UK)
            answer.text = "recorded: ${lightAnswers[key]}"
        }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        row.addView(choice("LIT UP"))
        row.addView(choice("PULSED"))
        row.addView(choice("NOTHING"))
        actions.addView(row)
        actions.addView(answer)
    }

    private val tick = object : Runnable {
        override fun run() {
            when (steps[step]) {
                "TWIST" -> live.text = "TURN NOW %3.0f°  (needs %.0f°)\nRIGHT %d / 5   LEFT %d / 5".format(
                    detector.windowDegrees, detector.twistDegrees, twistRight, twistLeft,
                )
                "STILL" -> live.text = "STILL %d / 3".format(stillCount)
                "KEYS" -> live.text = if (keyLog.isEmpty()) "nothing yet" else keyLog.joinToString("\n")
            }
            ui.postDelayed(this, 100)
        }
    }

    // --- Sensors ---------------------------------------------------------------

    override fun onSensorChanged(e: SensorEvent) {
        val name = steps[step]
        if (!(calibrating || name == "TWIST" || name == "STILL")) return
        val ev = when (e.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> detector.onGyro(e.timestamp, e.values[0], e.values[1], e.values[2])
            Sensor.TYPE_ACCELEROMETER -> detector.onAccel(e.timestamp, e.values[0], e.values[1], e.values[2])
            else -> null
        }
        if (name == "TWIST" && e.sensor.type == Sensor.TYPE_GYROSCOPE) trackPeak()
        if (ev is SomaticEvent.Twist && name == "TWIST") {
            if (ev.direction > 0) twistRight++ else twistLeft++
            buzz()
        } else if (ev is SomaticEvent.Still && name == "STILL") {
            stillCount++
            buzz()
        }
    }

    /** Records the peak of each deliberate-looking turn, so misses show how close they got. */
    private fun trackPeak() {
        val d = detector.windowDegrees
        if (d > peak) peak = d
        if (d < 10f) {
            if (peak >= 30f) twistPeaks.add(peak.toInt())
            peak = 0f
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

    private fun calibrate() {
        calibrating = true
        detector.startCalibration()
        live.text = "measuring… don't touch"
        ui.postDelayed({
            val r = detector.finishCalibration()
            calibrating = false
            calibrationNote = when (r) {
                is SomaticDetector.Calibration.Ok -> "OK · noise %.3f m/s²".format(r.spread)
                is SomaticDetector.Calibration.Moved -> "PHONE MOVED (%.2f) · TRY AGAIN ON A TABLE".format(r.spread)
                SomaticDetector.Calibration.TooFewSamples -> "NO ACCELEROMETER DATA"
            }
            live.text = calibrationNote
            actions.removeAllViews()
            if (r is SomaticDetector.Calibration.Ok) actions.addView(button("NEXT →") { show(step + 1) })
            actions.addView(button(if (r is SomaticDetector.Calibration.Ok) "REDO" else "TRY AGAIN") { calibrate() })
            if (r !is SomaticDetector.Calibration.Ok) actions.addView(button("SKIP →") { show(step + 1) })
        }, 2300)
    }

    private fun buzz() = live.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)

    // --- Keys ------------------------------------------------------------------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val t = SimpleDateFormat("HH:mm:ss", Locale.UK).format(Date())
            val name = KeyEvent.keyCodeToString(event.keyCode).removePrefix("KEYCODE_")
            when (event.repeatCount) {
                0 -> keyLog.add(0, "$t $name (${event.keyCode}/${event.scanCode})")
                1 -> keyLog.add(0, "$t $name held")
            }
            while (keyLog.size > 12) keyLog.removeAt(keyLog.lastIndex)
        }
        // Never consume: volume, power and the system shortcut keep working normally.
        return super.dispatchKeyEvent(event)
    }

    // --- Lights ----------------------------------------------------------------

    private var pendingSound: Boolean? = null

    private fun postNotification(withSound: Boolean) {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingSound = withSound
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFY)
            return
        }
        val nm = getSystemService(NotificationManager::class.java)
        val id = if (withSound) "tlp_probe_sound" else "tlp_probe_silent"
        nm.createNotificationChannel(
            NotificationChannel(
                id,
                if (withSound) "Probe test (sound)" else "Probe test (silent)",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                enableLights(true)
                lightColor = blue
                if (withSound) {
                    setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), Notification.AUDIO_ATTRIBUTES_DEFAULT)
                } else {
                    setSound(null, null)
                }
            },
        )
        nm.notify(
            if (withSound) 2 else 1,
            Notification.Builder(this, id)
                .setSmallIcon(android.R.drawable.star_on)
                .setContentTitle("TLP probe")
                .setContentText(if (withSound) "Light test with sound" else "Silent light test")
                .setAutoCancel(true)
                .build(),
        )
        toast("POSTED · WATCH THE BACK")
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val s = pendingSound ?: return
        pendingSound = null
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            postNotification(s)
        } else {
            lightAnswers[if (s) "soundNotification" else "silentNotification"] = "permission declined"
        }
    }

    private fun playTones() {
        val tg = try {
            ToneGenerator(AudioManager.STREAM_MUSIC, 90)
        } catch (e: RuntimeException) {
            toast("NO AUDIO"); return
        }
        val pattern = listOf(ToneGenerator.TONE_DTMF_1, ToneGenerator.TONE_DTMF_5, ToneGenerator.TONE_DTMF_9, ToneGenerator.TONE_DTMF_5)
        pattern.forEachIndexed { n, tone -> ui.postDelayed({ tg.startTone(tone, 250) }, n * 400L) }
        ui.postDelayed({ tg.release() }, pattern.size * 400L + 300)
    }

    // --- Report ----------------------------------------------------------------

    private fun summary(): String =
        "CALIBRATION  $calibrationNote\n" +
            "TWIST        right $twistRight · left $twistLeft\n" +
            "TURN PEAKS   ${if (twistPeaks.isEmpty()) "none" else twistPeaks.joinToString(" ") + "°"}\n" +
            "STILL        $stillCount\n" +
            "KEYS         ${keyLog.size} lines\n" +
            "LIGHTS       ${if (lightAnswers.isEmpty()) "no answers" else lightAnswers.entries.joinToString { "${it.key}: ${it.value}" }}"

    private fun copyReport() {
        val dm = resources.displayMetrics
        val json = JSONObject().apply {
            put("probe", "0.2")
            put("time", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.UK).format(Date()))
            put("device", "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.DISPLAY}")
            put("display", "${dm.widthPixels}x${dm.heightPixels}px ${dm.densityDpi}dpi fontScale ${resources.configuration.fontScale}")
            put("webview", WebView.getCurrentWebViewPackage()?.versionName ?: "none")
            put("calibration", calibrationNote)
            put("stillThreshold", detector.stillThreshold.toDouble())
            put("twistThresholdDeg", detector.twistDegrees.toDouble())
            put("twist", JSONObject().apply { put("right", twistRight); put("left", twistLeft) })
            put("turnPeaksDeg", JSONArray(twistPeaks))
            put("still", stillCount)
            put("keys", JSONArray(keyLog))
            put("lights", JSONObject().apply { lightAnswers.forEach { (k, v) -> put(k, v) } })
        }
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("TLP probe report", json.toString(2)))
        toast("COPIED · PASTE IT TO CLAUDE")
    }

    // --- Helpers ---------------------------------------------------------------

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    private fun text(s: String, sp: Float, color: Int) = TextView(this).apply {
        text = s
        setTextColor(color)
        typeface = face
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    }

    /** Borderless touch target; flashes light blue when tapped. */
    private fun button(s: String, onClick: () -> Unit) = text(s, 17f, ink).apply {
        minHeight = dp(48f)
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        isFocusable = true
        setOnClickListener {
            setTextColor(blue)
            postDelayed({ setTextColor(ink) }, 250)
            onClick()
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private companion object {
        const val REQ_NOTIFY = 7
    }
}
