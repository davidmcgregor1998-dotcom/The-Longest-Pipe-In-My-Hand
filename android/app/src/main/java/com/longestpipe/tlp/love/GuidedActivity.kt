package com.longestpipe.tlp.love

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.widget.Toast
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.longestpipe.tlp.Ui
import java.io.IOException

/**
 * A timed sequence of prompts: MOVE (gentle somatic movement) or GLOW (crown-light meditation).
 * Each prompt gets a pulse and an optional offline reading. The routine clock owns the
 * schedule, so changing narrator or letting a clip finish never advances a prompt.
 */
class GuidedActivity : ComponentActivity() {
    override fun onResume() { super.onResume(); com.longestpipe.tlp.morning.Morning.guard(this) }

    private val prefs by lazy { getSharedPreferences("tlp.love", Context.MODE_PRIVATE) }
    private val haptics by lazy { Haptics(this) }
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var routine: Guided

    private var player: MediaPlayer? = null
    private var voice = GuideVoice.EMMA
    private var previewButton: TextView? = null
    private var deferredCue = false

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
        if (com.longestpipe.tlp.morning.Morning.guard(this)) return
        routine = Guided.byId(intent.getStringExtra(EXTRA_ROUTINE)) ?: run { finish(); return }
        voice = GuideVoice.selected(
            prefs.getBoolean("voice.${routine.id}", true),
            prefs.getString("reader.${routine.id}", null)
        )
        showSetup()
    }

    override fun onPause() {
        if (running) { end(finished = false); showSetup() } else stopAudio()
        super.onPause()
    }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        stopAudio()
        super.onDestroy()
    }

    private fun stopAudio() {
        val old = player
        player = null
        old?.release()
        previewButton?.text = "▶ LISTEN"
    }

    private fun playCue(index: Int) {
        stopAudio()
        val path = voice.clip(routine, index) ?: return
        val clip = MediaPlayer()
        player = clip
        fun failed() {
            if (player !== clip) return
            stopAudio()
            Toast.makeText(this, "Couldn’t play this reading", Toast.LENGTH_SHORT).show()
        }
        try {
            clip.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            assets.openFd(path).use { clip.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            clip.setOnPreparedListener { if (player === it) it.start() }
            clip.setOnCompletionListener { if (player === it) stopAudio() }
            clip.setOnErrorListener { _, _, _ -> failed(); true }
            previewButton?.text = "■ STOP"
            clip.prepareAsync()
        } catch (_: IOException) {
            failed()
        } catch (_: IllegalArgumentException) {
            failed()
        }
    }

    private fun showSetup() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val pad = Ui.dp(this, 14f)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        col.addView(Ui.button(this, "← RETURN") { finish() })
        col.addView(Ui.text(this, routine.label, 10f, Ui.DIM).apply { letterSpacing = 0.1f; setPadding(0, pad, 0, 0) })
        col.addView(Ui.text(this, "${(routine.totalSeconds + 30) / 60} minutes", 22f))
        col.addView(Ui.text(this, routine.detail, 15f).apply { setLineSpacing(0f, 1.3f); setPadding(0, pad / 2, 0, pad / 2) })
        col.addView(Ui.text(this, "VOICE", 11f, Ui.DIM))
        val choices = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        GuideVoice.entries.forEach { option ->
            val choice = Ui.button(this, option.name) {
                stopAudio()
                voice = option
                prefs.edit().putBoolean("voice.${routine.id}", option != GuideVoice.OFF)
                    .putString("reader.${routine.id}", option.name).apply()
                updateChoices(choices)
            }.apply { gravity = Gravity.CENTER }
            choices.addView(choice, LinearLayout.LayoutParams(0, -2, 1f))
        }
        col.addView(choices)
        val preview = Ui.button(this, "▶ LISTEN") {
            if (player == null) playCue(0) else stopAudio()
        }
        previewButton = preview
        col.addView(preview)
        updateChoices(choices)
        col.addView(Ui.text(this, "A soft pulse marks each new step. Three slow pulses: finished.", 13f, Ui.DIM))
        col.addView(Ui.button(this, "BEGIN") { begin() }.apply { setTextColor(Ui.HIGHLIGHT); textSize = 20f; setPadding(0, pad, 0, 0) })
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(col) })
    }

    private fun updateChoices(choices: LinearLayout) {
        GuideVoice.entries.forEachIndexed { index, option ->
            val button = choices.getChildAt(index) as TextView
            button.isSelected = option == voice
            button.text = (if (button.isSelected) "● " else "") + option.name
            button.setTextColor(if (button.isSelected) Ui.HIGHLIGHT else Ui.TEXT)
        }
        previewButton?.visibility = if (voice == GuideVoice.OFF) TextView.GONE else TextView.VISIBLE
    }

    private fun begin() {
        stopAudio()
        previewButton = null
        deferredCue = false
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
                deferredCue = paused
                if (!paused) playCue(i)
            }
            stepView.text = "${routine.label} · ${i + 1} OF ${routine.prompts.size} · ${(left + 999) / 1000}s"
            ui.postDelayed(this, 200)
        }
    }

    private fun togglePause() {
        if (!running) return
        if (paused) {
            paused = false; segmentStart = SystemClock.elapsedRealtime(); pauseButton.text = "PAUSE"
            if (deferredCue && lastIndex == routine.at(baseElapsed)?.first) playCue(lastIndex)
            deferredCue = false
        } else {
            baseElapsed = elapsed(); paused = true; pauseButton.text = "RESUME"
            deferredCue = player != null
            stopAudio()
        }
    }

    private fun skip() {
        if (!running) return
        val next = (routine.at(elapsed())?.first ?: return) + 1
        stopAudio()
        baseElapsed = routine.startOf(next); segmentStart = SystemClock.elapsedRealtime()
        ui.removeCallbacks(tick); ui.post(tick)
    }

    private fun end(finished: Boolean) {
        running = false
        ui.removeCallbacks(tick)
        stopAudio()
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
