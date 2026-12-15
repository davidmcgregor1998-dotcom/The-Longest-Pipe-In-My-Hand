package com.longestpipe.tlp.love

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.longestpipe.tlp.Ui
import java.util.Locale

/**
 * A timed sequence of prompts: MOVE (gentle somatic movement) or GLOW (crown-light meditation).
 * Each new prompt gets one soft pulse and, with VOICE on, is spoken by the phone's own text-to-speech
 * (offline where the phone has a voice installed). PAUSE, SKIP and END; stops if the app leaves the
 * screen. Nothing is recorded or sent anywhere.
 */
class GuidedActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private val prefs by lazy { getSharedPreferences("tlp.love", Context.MODE_PRIVATE) }
    private val haptics by lazy { Haptics(this) }
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var routine: Guided

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var voice = true

    private var running = false
    private var paused = false
    private var baseElapsed = 0L      // elapsed before the current run segment
    private var segmentStart = 0L
    private var lastIndex = -1

    private lateinit var promptView: TextView
    private lateinit var stepView: TextView
    private lateinit var pauseButton: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        routine = Guided.byId(intent.getStringExtra(EXTRA_ROUTINE)) ?: run { finish(); return }
        voice = prefs.getBoolean("voice.${routine.id}", true)
        tts = TextToSpeech(this, this)
        showSetup()
    }

    override fun onInit(status: Int) {
        val t = tts ?: return
        ttsReady = status == TextToSpeech.SUCCESS &&
            t.setLanguage(Locale.UK).let { it != TextToSpeech.LANG_MISSING_DATA && it != TextToSpeech.LANG_NOT_SUPPORTED }
        if (ttsReady) { t.setSpeechRate(0.82f); t.setPitch(0.95f) }
        if (!running) showSetup()
    }

    override fun onPause() {
        super.onPause()
        if (running) { end(finished = false); showSetup() }
    }

    override fun onDestroy() {
        tts?.shutdown(); tts = null
        super.onDestroy()
    }

    private fun showSetup() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val pad = Ui.dp(this, 14f)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        col.addView(Ui.button(this, "← RETURN") { finish() })
        col.addView(Ui.text(this, routine.label, 10f, Ui.DIM).apply { letterSpacing = 0.1f; setPadding(0, pad, 0, 0) })
        col.addView(Ui.text(this, "${(routine.totalSeconds + 30) / 60} minutes", 22f))
        col.addView(Ui.text(this, routine.detail, 15f).apply { setLineSpacing(0f, 1.3f); setPadding(0, pad / 2, 0, pad / 2) })
        val voiceLabel = when {
            tts == null || (!ttsReady && voice) -> if (voice) "VOICE ON · (waiting for the phone's voice…)" else "VOICE OFF"
            else -> if (voice) "VOICE ON" else "VOICE OFF"
        }
        col.addView(Ui.button(this, (if (voice) "● " else "○ ") + voiceLabel) {
            voice = !voice; prefs.edit().putBoolean("voice.${routine.id}", voice).apply(); showSetup()
        }.apply { setTextColor(if (voice) Ui.HIGHLIGHT else Ui.TEXT) })
        col.addView(Ui.text(this, "A soft pulse marks each new step. Three slow pulses: finished.", 13f, Ui.DIM))
        col.addView(Ui.button(this, "BEGIN") { begin() }.apply { setTextColor(Ui.HIGHLIGHT); textSize = 20f; setPadding(0, pad, 0, 0) })
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(col) })
    }

    private fun begin() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val pad = Ui.dp(this, 18f)
        stepView = Ui.text(this, "", 11f, Ui.DIM).apply { letterSpacing = 0.1f }
        promptView = TextView(this).apply {
            setTextColor(Ui.TEXT); typeface = Ui.FACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f); setLineSpacing(0f, 1.25f)
            gravity = Gravity.CENTER_VERTICAL
        }
        pauseButton = Ui.button(this, "PAUSE") { togglePause() }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(pauseButton.apply { setPadding(0, 0, Ui.dp(context, 28f), 0) })
            addView(Ui.button(context, "SKIP →") { skip() }.apply { setPadding(0, 0, Ui.dp(context, 28f), 0) })
            addView(Ui.button(context, "END") { end(finished = false); showSetup() })
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(pad, pad * 2, pad, pad); setBackgroundColor(Ui.BLACK)
            addView(stepView)
            addView(promptView, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(controls)
        }
        setContentView(col)
        running = true; paused = false; baseElapsed = 0; lastIndex = -1
        segmentStart = SystemClock.elapsedRealtime()
        ui.post(tick)
    }

    private fun elapsed(): Long = baseElapsed + if (paused) 0 else SystemClock.elapsedRealtime() - segmentStart

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val at = routine.at(elapsed())
            if (at == null) { end(finished = true); return }
            val (i, left) = at
            if (i != lastIndex) {
                lastIndex = i
                val p = routine.prompts[i]
                promptView.text = p.text
                haptics.next()
                if (voice && ttsReady) tts?.speak(p.text, TextToSpeech.QUEUE_FLUSH, null, "tlp-$i")
            }
            stepView.text = "${routine.label} · ${i + 1} OF ${routine.prompts.size} · ${(left + 999) / 1000}s"
            ui.postDelayed(this, 200)
        }
    }

    private fun togglePause() {
        if (!running) return
        if (paused) {
            paused = false; segmentStart = SystemClock.elapsedRealtime(); pauseButton.text = "PAUSE"
        } else {
            baseElapsed = elapsed(); paused = true; pauseButton.text = "RESUME"; tts?.stop()
        }
    }

    private fun skip() {
        if (!running) return
        val next = (routine.at(elapsed())?.first ?: return) + 1
        baseElapsed = routine.startOf(next); segmentStart = SystemClock.elapsedRealtime()
        ui.removeCallbacks(tick); ui.post(tick)
    }

    private fun end(finished: Boolean) {
        running = false
        ui.removeCallbacks(tick)
        tts?.stop()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (finished) {
            haptics.done()
            promptView.text = "Finished."
            stepView.text = routine.label
            ui.postDelayed({ if (!running && !isFinishing) showSetup() }, 3000)
        } else haptics.stop()
    }

    companion object {
        const val EXTRA_ROUTINE = "routine"
        fun intent(c: Context, g: Guided): Intent = Intent(c, GuidedActivity::class.java).putExtra(EXTRA_ROUTINE, g.id)
    }
}
