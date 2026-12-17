package com.longestpipe.tlp.love

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.ComponentActivity
import com.longestpipe.tlp.Ui

/**
 * Paced breathing: slow even, box or 4-7-8, for 2, 5 or 10 minutes. A ring grows and shrinks with the
 * breath; with FEEL on, distinct vibrations mark in, hold and out so eyes can stay closed. The screen
 * stays on during a session and the session stops if the app leaves the screen. Nothing is recorded.
 */
class BreathActivity : ComponentActivity() {
    override fun onResume() { super.onResume(); com.longestpipe.tlp.morning.Morning.guard(this) }

    private val prefs by lazy { getSharedPreferences("tlp.love", Context.MODE_PRIVATE) }
    private val haptics by lazy { Haptics(this) }
    private val ui = Handler(Looper.getMainLooper())

    private var pattern = BreathPattern.SLOW
    private var minutes = 5
    private var feel = true

    private var running = false
    private var startedAt = 0L
    private var totalMs = 0L
    private var lastStep = -1
    private var lastCycle = -1
    private lateinit var ring: RingView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (com.longestpipe.tlp.morning.Morning.guard(this)) return
        pattern = BreathPattern.byId(prefs.getString("breath.pattern", null))
        minutes = prefs.getInt("breath.minutes", 5).takeIf { it in MINUTES } ?: 5
        feel = prefs.getBoolean("breath.feel", true)
        showSetup()
    }

    override fun onPause() {
        super.onPause()
        if (running) { stopSession(finished = false); showSetup() } // never keeps going behind another app or a locked screen
    }

    private fun showSetup() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val pad = Ui.dp(this, 14f)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        col.addView(Ui.button(this, "← RETURN") { finish() })
        col.addView(Ui.text(this, "BREATHE", 10f, Ui.DIM).apply { letterSpacing = 0.1f; setPadding(0, pad, 0, 0) })
        col.addView(Ui.text(this, "Choose a rhythm", 22f).apply { setPadding(0, 0, 0, pad / 2) })
        for (p in BreathPattern.entries) {
            col.addView(choice("${p.label}  ·  ${p.detail}", p == pattern) {
                pattern = p; prefs.edit().putString("breath.pattern", p.id).apply(); showSetup()
            })
        }
        col.addView(Ui.text(this, "LENGTH", 10f, Ui.DIM).apply { letterSpacing = 0.1f; setPadding(0, pad, 0, 0) })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (m in MINUTES) {
            row.addView(choice("$m MIN", m == minutes) {
                minutes = m; prefs.edit().putInt("breath.minutes", m).apply(); showSetup()
            }.apply { setPadding(0, 0, Ui.dp(context, 22f), 0) })
        }
        col.addView(row)
        if (haptics.available) {
            col.addView(choice(if (feel) "FEEL IT · VIBRATION ON" else "FEEL IT · VIBRATION OFF", feel) {
                feel = !feel; prefs.edit().putBoolean("breath.feel", feel).apply(); showSetup()
            }.apply { setPadding(0, pad, 0, 0) })
            col.addView(Ui.text(this, "One swell: in.  A tick: hold.  Two taps: out.  Three slow pulses: done.", 13f, Ui.DIM))
        }
        col.addView(Ui.button(this, "BEGIN") { startSession() }.apply {
            setTextColor(Ui.HIGHLIGHT); textSize = 20f; setPadding(0, pad, 0, 0)
        })
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(col) })
    }

    private fun choice(label: String, on: Boolean, onClick: () -> Unit) =
        Ui.button(this, (if (on) "● " else "○ ") + label, onClick).apply { setTextColor(if (on) Ui.HIGHLIGHT else Ui.TEXT) }

    private fun startSession() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        totalMs = Breath.cycles(pattern, minutes) * pattern.cycleMs
        ring = RingView(this)
        val frame = FrameLayout(this).apply {
            setBackgroundColor(Ui.BLACK)
            addView(ring, FrameLayout.LayoutParams(-1, -1))
            addView(Ui.button(context, "END") { stopSession(finished = false); showSetup() }.apply {
                setTextColor(Ui.DIM); gravity = Gravity.CENTER
            }, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = Ui.dp(context, 28f)
            })
        }
        setContentView(frame)
        running = true; lastStep = -1; lastCycle = -1
        startedAt = SystemClock.elapsedRealtime()
        ui.post(tick)
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val t = SystemClock.elapsedRealtime() - startedAt
            if (t >= totalMs) { stopSession(finished = true); return }
            val pos = Breath.at(pattern, t)
            if (pos.step != lastStep || pos.cycle != lastCycle) {
                lastStep = pos.step; lastCycle = pos.cycle
                if (feel) haptics.phase(pos.phase)
            }
            val left = ((totalMs - t) / 1000).toInt()
            ring.set(Breath.size(pos), pos.phase.word, ((pos.stepRemainingMs + 999) / 1000).toInt(), "%d:%02d".format(left / 60, left % 60))
            ui.postDelayed(this, 16)
        }
    }

    private fun stopSession(finished: Boolean) {
        running = false
        ui.removeCallbacks(tick)
        haptics.stop()
        if (finished) {
            if (feel) haptics.done()
            ring.set(0f, "done", 0, "")
            ui.postDelayed({ if (!running && !isFinishing) showSetup() }, 2500)
        }
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /** A soft light-blue ring that breathes. */
    private class RingView(context: Context) : View(context) {
        private var size = 0f
        private var word = ""
        private var count = 0
        private var left = ""
        private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = Ui.HIGHLIGHT; strokeWidth = Ui.dp(context, 2f).toFloat()
        }
        private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Ui.TEXT; textAlign = Paint.Align.CENTER; typeface = Ui.FACE; textSize = Ui.dp(context, 30f).toFloat()
        }
        private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Ui.DIM; textAlign = Paint.Align.CENTER; typeface = Ui.FACE; textSize = Ui.dp(context, 13f).toFloat()
        }

        fun set(size: Float, word: String, count: Int, left: String) {
            this.size = size; this.word = word; this.count = count; this.left = left; invalidate()
        }

        override fun onDraw(c: Canvas) {
            val cx = width / 2f; val cy = height * 0.45f
            val maxR = minOf(width, height) * 0.40f; val minR = maxR * 0.28f
            val r = minR + (maxR - minR) * size
            glow.shader = RadialGradient(cx, cy, r * 1.35f,
                intArrayOf(Color.argb((40 + 70 * size).toInt(), 143, 211, 255), Color.argb(0, 143, 211, 255)),
                floatArrayOf(0.55f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, r * 1.35f, glow)
            stroke.alpha = (110 + 145 * size).toInt()
            c.drawCircle(cx, cy, r, stroke)
            c.drawText(word, cx, cy + big.textSize * 0.15f, big)
            if (count > 0) c.drawText(count.toString(), cx, cy + big.textSize * 1.2f, small)
            if (left.isNotEmpty()) c.drawText(left, cx, height * 0.08f, small)
        }
    }

    companion object {
        val MINUTES = listOf(2, 5, 10)
    }
}
