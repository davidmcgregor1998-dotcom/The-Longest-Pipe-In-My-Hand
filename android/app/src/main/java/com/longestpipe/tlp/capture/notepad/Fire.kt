package com.longestpipe.tlp.capture.notepad

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The classic cellular fire (each cell takes the heat of the one below, minus a little, drifting
 * sideways). Pure and deterministic given a seed, so it is unit-tested. Heat 0..[MAX].
 */
class FireField(val w: Int, val h: Int, seed: Int = 7) {
    val heat = IntArray(w * h)
    private val rnd = Random(seed)

    /** One step. [level] 0..1 sets the source heat and how tall the flames climb; [wind] shifts sideways. */
    fun step(level: Float, wind: Int = 0) {
        val lv = level.coerceIn(0f, 1f)
        val base = h * w - w
        for (x in 0 until w) {
            val edge = min(x, w - 1 - x).toFloat() / (w * 0.12f)           // slightly cooler at the far edges
            val src = if (lv <= 0f) 0 else (MAX * (0.82f + 0.18f * lv) * min(1f, 0.55f + edge) + rnd.nextInt(-4, 4)).toInt()
            heat[base + x] = src.coerceIn(0, MAX)
        }
        val extraDecay = if (lv <= 0f) 1f else (1f - lv) * 0.42f
        for (y in 1 until h) for (x in 0 until w) {
            val from = y * w + x
            val p = heat[from]
            if (p == 0) { heat[from - w] = 0; continue }
            val r = rnd.nextInt(4)
            val to = (from - r + 1 + wind).coerceIn(w, w * h - 1)
            var v = p - (r and 1)
            if (rnd.nextFloat() < extraDecay) v -= 1
            heat[to - w] = max(0, v)
        }
    }

    companion object {
        const val MAX = 36
        /** deep red → orange → amber → pale yellow → near white; cool tips fade to clear */
        val PALETTE: IntArray = run {
            val t = floatArrayOf(0f, .15f, .3f, .5f, .7f, .85f, 1f)
            val rgb = arrayOf(intArrayOf(20, 4, 2), intArrayOf(150, 25, 5), intArrayOf(225, 70, 10), intArrayOf(255, 130, 25),
                intArrayOf(255, 185, 55), intArrayOf(255, 225, 130), intArrayOf(255, 250, 225))
            IntArray(MAX + 1) { i ->
                val x = i / MAX.toFloat()
                var k = 0; while (k < t.size - 2 && x > t[k + 1]) k++
                val f = ((x - t[k]) / (t[k + 1] - t[k])).coerceIn(0f, 1f)
                val ch = IntArray(3) { j -> (rgb[k][j] + (rgb[k + 1][j] - rgb[k][j]) * f).toInt() }
                val s = ((x - 0.08f) / 0.27f).coerceIn(0f, 1f)
                val a = if (i == 0) 0 else (255 * s * s * (3 - 2 * s)).toInt()
                (a shl 24) or (ch[0] shl 16) or (ch[1] shl 8) or ch[2]   // packed ARGB (pure Kotlin, unit-testable)
            }
        }
    }
}

/**
 * Full-screen, untouchable overlay: the bottom of the notepad burns. A charred, glowing edge
 * sits above live flames, and embers drift up across the page. [feed] makes the fire climb
 * (typing feeds it); it settles back on its own. Runs only while [running].
 */
class FireView(context: Context) : View(context) {
    private val fire = FireField(110, 80)
    private val bmp = Bitmap.createBitmap(fire.w, fire.h, Bitmap.Config.ARGB_8888)
    private val px = IntArray(fire.w * fire.h)
    private val flamePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val char = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val ember = Paint(Paint.ANTI_ALIAS_FLAG)
    private val warm = Paint()
    private val edge = Path()
    private var profile = FloatArray(0)
    private var level = 0.62f
    private var boost = 0f
    private var lastStep = 0L
    private var lastFrame = 0L
    var running = false
        set(v) { field = v; if (v) { lastFrame = 0; postInvalidateOnAnimation() } }

    /** Fraction of the view's height the fire region occupies. */
    var fraction = 0.3f

    private class Ember(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, var age: Float, var r: Float)
    private val embers = ArrayList<Ember>()
    private val rnd = Random(11)

    init {
        isClickable = false; isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun feed() { boost = min(1f, boost + 0.22f) }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val n = 12
        profile = FloatArray(n + 1) { i -> (sin(i * 0.8 + 1.3) * 0.4 + sin(i * 1.7) * 0.2 + rnd.nextFloat() * 0.3).toFloat() }
    }

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1000f).coerceIn(0f, 0.1f)
        lastFrame = now
        boost = max(0f, boost - dt * 0.18f)
        val lv = (level + boost * 0.38f).coerceAtMost(1f)
        if (now - lastStep >= 33) { // ~30 steps a second whatever the display rate
            fire.step(lv, wind = if (sin(now / 1700.0) > 0.6) 1 else 0)
            for (i in px.indices) px[i] = FireField.PALETTE[fire.heat[i].coerceIn(0, FireField.MAX)]
            bmp.setPixels(px, 0, fire.w, 0, 0, fire.w, fire.h)
            lastStep = now
        }
        val W = width.toFloat(); val H = height.toFloat()
        val regionH = H * fraction * (0.85f + boost * 0.35f)
        val top = H - regionH
        // charred paper: a ragged burnt edge, darkening to black below it
        val burnTop = top + regionH * 0.22f
        // firelight on the paper above the burn
        val glowTop = burnTop - regionH * (0.7f + boost * 0.3f)
        warm.shader = LinearGradient(0f, glowTop, 0f, burnTop + regionH * 0.1f, Color.argb(0, 255, 140, 40), Color.argb((70 + 50 * boost).toInt(), 255, 120, 30), Shader.TileMode.CLAMP)
        c.drawRect(0f, glowTop, W, burnTop + regionH * 0.1f, warm)
        val step = W / (profile.size - 1)
        edge.reset(); edge.moveTo(0f, H)
        smooth(edge, burnTop, regionH, step, now, true)
        edge.lineTo(W, H); edge.close()
        char.shader = LinearGradient(0f, burnTop - regionH * 0.08f, 0f, H, intArrayOf(Color.argb(120, 92, 52, 20), Color.argb(235, 30, 16, 8), Color.argb(255, 8, 5, 4)), floatArrayOf(0f, 0.25f, 0.7f), Shader.TileMode.CLAMP)
        c.drawPath(edge, char)
        // the glowing line where paper meets fire
        val flicker = 0.75f + 0.25f * sin(now / 120.0).toFloat()
        glow.strokeWidth = 5f; glow.color = Color.argb((90 * flicker).toInt(), 255, 140, 40); c.drawPath(edgeLine(burnTop, regionH, step, now), glow)
        glow.strokeWidth = 1.6f; glow.color = Color.argb((230 * flicker).toInt(), 255, 196, 90); c.drawPath(edgeLine(burnTop, regionH, step, now), glow)
        // flames
        c.drawBitmap(bmp, Rect(0, 0, fire.w, fire.h), RectF(-W * 0.04f, H - regionH * 1.6f, W * 1.04f, H + 4f), flamePaint) // tips lick above the burnt edge
        // embers
        if (embers.size < 26 && rnd.nextFloat() < 0.35f + boost) {
            embers += Ember(rnd.nextFloat() * W, burnTop + rnd.nextFloat() * regionH * 0.4f, rnd.nextFloat() * 30f - 15f,
                -(60f + rnd.nextFloat() * 120f) * resources.displayMetrics.density / 2f, 1.5f + rnd.nextFloat() * 3.5f, 0f, 1f + rnd.nextFloat() * 2.2f)
        }
        val it = embers.iterator()
        while (it.hasNext()) {
            val e = it.next()
            e.age += dt; if (e.age > e.life || e.y < -10f) { it.remove(); continue }
            e.vx += (rnd.nextFloat() - 0.5f) * 60f * dt
            e.x += e.vx * dt; e.y += e.vy * dt
            val a = (1f - e.age / e.life).coerceIn(0f, 1f)
            ember.color = Color.argb((60 * a).toInt(), 255, 120, 30); c.drawCircle(e.x, e.y, e.r * 3f, ember)
            ember.color = Color.argb((255 * a).toInt(), 255, 200, 110); c.drawCircle(e.x, e.y, e.r, ember)
        }
        if (running) postInvalidateOnAnimation()
    }

    private val line = Path()
    private fun edgeLine(burnTop: Float, regionH: Float, step: Float, now: Long): Path {
        line.reset(); smooth(line, burnTop, regionH, step, now, false); return line
    }

    /** A soft, slowly breathing burnt edge through the profile points. */
    private fun smooth(p: Path, burnTop: Float, regionH: Float, step: Float, now: Long, continueFrom: Boolean) {
        fun y(i: Int) = burnTop + profile[i] * regionH * 0.2f + sin(now / 1100.0 + i * 1.7).toFloat() * 1.5f
        if (continueFrom) p.lineTo(0f, y(0)) else p.moveTo(0f, y(0))
        for (i in 0 until profile.size - 1) {
            val mx = (i + 0.5f) * step; val my = (y(i) + y(i + 1)) / 2f
            p.quadTo(i * step, y(i), mx, my)
        }
        p.lineTo((profile.size - 1) * step, y(profile.size - 1))
    }
}
