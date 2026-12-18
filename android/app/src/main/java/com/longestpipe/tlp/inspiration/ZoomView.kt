package com.longestpipe.tlp.inspiration

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A picture you can look at closely: pinch to zoom (up to 10×), drag to move,
 * twist two fingers to rotate (it settles onto the nearest quarter turn when close),
 * double-tap to zoom in on a spot or back out. rotate90() and reset() are for buttons.
 */
class ZoomView(ctx: Context) : View(ctx) {

    var bitmap: Bitmap? = null
        set(v) { field = v; zoom = 1f; deg = 0f; cx = 0f; cy = 0f; invalidate() }

    // State: zoom relative to "fit", rotation in degrees, centre offset from the view centre.
    private var zoom = 1f
    private var deg = 0f
    private var cx = 0f
    private var cy = 0f

    private val m = Matrix()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private var anim: ValueAnimator? = null

    private fun fit(b: Bitmap): Float {
        val quarter = (Math.floorMod((deg / 90f).roundToInt(), 4)) % 2 == 1
        val bw = if (quarter) b.height else b.width
        val bh = if (quarter) b.width else b.height
        if (width == 0 || height == 0) return 1f
        return minOf(width.toFloat() / bw, height.toFloat() / bh)
    }

    override fun onDraw(canvas: Canvas) {
        val b = bitmap ?: return
        m.reset()
        m.postTranslate(-b.width / 2f, -b.height / 2f)
        m.postRotate(deg)
        val s = fit(b) * zoom
        m.postScale(s, s)
        m.postTranslate(width / 2f + cx, height / 2f + cy)
        canvas.drawBitmap(b, m, paint)
    }

    // ---- gestures ------------------------------------------------------------

    private var lastX = 0f; private var lastY = 0f
    private var lastSpan = 0f; private var lastAngle = 0f
    private var twoFinger = false

    private val taps = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (zoom > 1.1f) animateTo(1f, deg, 0f, 0f)
            else {
                // zoom 3× about the tapped point
                val k = 3f / zoom
                val fx = e.x - width / 2f; val fy = e.y - height / 2f
                animateTo(3f, deg, fx + (cx - fx) * k, fy + (cy - fy) * k)
            }
            return true
        }
    })

    override fun onTouchEvent(e: MotionEvent): Boolean {
        taps.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { anim?.cancel(); lastX = e.x; lastY = e.y; twoFinger = false }
            MotionEvent.ACTION_POINTER_DOWN -> if (e.pointerCount >= 2) {
                twoFinger = true
                lastSpan = span(e); lastAngle = angle(e); lastX = midX(e); lastY = midY(e)
            }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount >= 2) {
                    val sp = span(e); val an = angle(e); val mx = midX(e); val my = midY(e)
                    // pan with the midpoint
                    cx += mx - lastX; cy += my - lastY
                    val fx = mx - width / 2f; val fy = my - height / 2f
                    // scale about the midpoint
                    if (lastSpan > 10f) {
                        val k = (sp / lastSpan).coerceIn(0.5f, 2f)
                        val nz = (zoom * k).coerceIn(0.6f, 10f); val kk = nz / zoom
                        cx = fx + (cx - fx) * kk; cy = fy + (cy - fy) * kk; zoom = nz
                    }
                    // rotate about the midpoint
                    var d = an - lastAngle
                    if (d > 180f) d -= 360f; if (d < -180f) d += 360f
                    val r = Math.toRadians(d.toDouble())
                    val ox = cx - fx; val oy = cy - fy
                    cx = fx + (ox * cos(r) - oy * sin(r)).toFloat(); cy = fy + (ox * sin(r) + oy * cos(r)).toFloat()
                    deg += d
                    lastSpan = sp; lastAngle = an; lastX = mx; lastY = my
                    invalidate()
                } else if (!twoFinger) {
                    cx += e.x - lastX; cy += e.y - lastY; lastX = e.x; lastY = e.y
                    invalidate()
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                // keep panning smoothly with the finger that stays
                val keep = if (e.actionIndex == 0) 1 else 0
                lastX = e.getX(keep); lastY = e.getY(keep)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> settle()
        }
        return true
    }

    /** After a gesture: no smaller than fit, snap near-quarter turns, keep the picture on screen. */
    private fun settle() {
        val b = bitmap ?: return
        val q = (deg / 90f).roundToInt() * 90f
        val nd = if (abs(deg - q) < 7f) q else deg
        val nz = zoom.coerceAtLeast(1f)
        var nx = cx; var ny = cy
        if (nz <= 1.001f) { nx = 0f; ny = 0f } else {
            // extent of the picture on screen (bounding box at this rotation)
            val s = fit(b) * nz
            val r = Math.toRadians(nd.toDouble())
            val ew = (abs(b.width * cos(r)) + abs(b.height * sin(r))).toFloat() * s
            val eh = (abs(b.width * sin(r)) + abs(b.height * cos(r))).toFloat() * s
            val lx = maxOf(0f, (ew - width) / 2f); val ly = maxOf(0f, (eh - height) / 2f)
            nx = nx.coerceIn(-lx, lx); ny = ny.coerceIn(-ly, ly)
        }
        if (nz != zoom || nd != deg || nx != cx || ny != cy) animateTo(nz, nd, nx, ny)
    }

    fun rotate90() {
        val q = (deg / 90f).roundToInt() * 90f
        animateTo(zoom, q + 90f, cx, cy, then = ::settle)
    }

    fun reset() = animateTo(1f, (deg / 360f).roundToInt() * 360f, 0f, 0f)

    private fun animateTo(z: Float, d: Float, x: Float, y: Float, then: (() -> Unit)? = null) {
        anim?.cancel()
        val z0 = zoom; val d0 = deg; val x0 = cx; val y0 = cy
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260; interpolator = DecelerateInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                zoom = z0 + (z - z0) * t; deg = d0 + (d - d0) * t; cx = x0 + (x - x0) * t; cy = y0 + (y - y0) * t
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) { then?.invoke() }
            })
            start()
        }
    }

    private fun span(e: MotionEvent) = hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0))
    private fun angle(e: MotionEvent) = Math.toDegrees(atan2((e.getY(1) - e.getY(0)).toDouble(), (e.getX(1) - e.getX(0)).toDouble())).toFloat()
    private fun midX(e: MotionEvent) = (e.getX(0) + e.getX(1)) / 2f
    private fun midY(e: MotionEvent) = (e.getY(0) + e.getY(1)) / 2f
}
