package com.longestpipe.tlp.capture

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import com.longestpipe.tlp.Ui
import kotlin.math.abs
import kotlin.math.max

/**
 * Bars for a recording. Three uses:
 *  - playback: played part light blue, the rest grey; drag anywhere to scrub
 *  - trim: two handles; the parts outside them are dimmed
 *  - live: while recording, newest bars appear on the right and scroll left
 */
class WaveformView(context: Context) : View(context) {

    var peaks: FloatArray = FloatArray(0)
        set(v) { field = v; invalidate() }

    /** 0..1 playback position. */
    var progress = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }

    var trimming = false
        set(v) { field = v; invalidate() }
    var trimStart = 0f
        private set
    var trimEnd = 1f
        private set

    /** Live mode: [livePeaks] grows; drawn right-aligned. */
    var live = false
    private val livePeaks = ArrayList<Float>()

    var onSeek: ((Float) -> Unit)? = null
    var onScrub: ((Boolean) -> Unit)? = null // true when a drag starts, false when it ends
    var onTrimChanged: (() -> Unit)? = null

    private val bar = Ui.dp(context, 2f).toFloat()
    private val gap = Ui.dp(context, 1.5f).toFloat()
    private val played = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.HIGHLIGHT }
    private val unplayed = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.TEXT }
    private val dim = Paint().apply { color = Color.argb(170, 11, 11, 11) }
    private val head = Paint().apply { color = Color.WHITE; strokeWidth = Ui.dp(context, 1.5f).toFloat() }
    private val handle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.HIGHLIGHT; strokeWidth = Ui.dp(context, 3f).toFloat() }
    private val rec = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF5A4E") }

    fun resetTrim() { trimStart = 0f; trimEnd = 1f; invalidate() }

    fun addLive(level: Float) {
        livePeaks.add(level.coerceIn(0f, 1f))
        if (livePeaks.size > 2000) livePeaks.subList(0, 1000).clear()
        invalidate()
    }

    fun clearLive() { livePeaks.clear(); invalidate() }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val mid = h / 2f
        val step = bar + gap
        if (live) {
            val n = (w / step).toInt()
            val from = max(0, livePeaks.size - n)
            var x = w - (livePeaks.size - from) * step
            for (i in from until livePeaks.size) {
                val bh = max(bar, livePeaks[i] * h * 0.9f)
                canvas.drawRect(x, mid - bh / 2, x + bar, mid + bh / 2, rec)
                x += step
            }
            return
        }
        if (peaks.isEmpty()) {
            canvas.drawRect(0f, mid - 1, w, mid + 1, unplayed)
            return
        }
        val n = max(1, (w / step).toInt())
        for (i in 0 until n) {
            val p = peaks[(i.toLong() * peaks.size / n).toInt().coerceIn(0, peaks.size - 1)]
            val bh = max(bar, p * h * 0.9f)
            val x = i * step
            val paint = if ((x + bar / 2) / w <= progress) played else unplayed
            canvas.drawRect(x, mid - bh / 2, x + bar, mid + bh / 2, paint)
        }
        if (trimming) {
            canvas.drawRect(0f, 0f, trimStart * w, h, dim)
            canvas.drawRect(trimEnd * w, 0f, w, h, dim)
            canvas.drawLine(trimStart * w, 0f, trimStart * w, h, handle)
            canvas.drawLine(trimEnd * w, 0f, trimEnd * w, h, handle)
        } else {
            canvas.drawLine(progress * w, 0f, progress * w, h, head)
        }
    }

    private var dragging = 0 // 0 none, 1 start handle, 2 end handle, 3 scrub

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (live || width == 0) return false
        val f = (e.x / width).coerceIn(0f, 1f)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true) // keep the list from scrolling
                dragging = if (trimming) { if (abs(f - trimStart) <= abs(f - trimEnd)) 1 else 2 } else 3
                if (dragging == 3) onScrub?.invoke(true)
                move(f)
            }
            MotionEvent.ACTION_MOVE -> move(f)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging == 3) onScrub?.invoke(false)
                dragging = 0
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    private fun move(f: Float) {
        when (dragging) {
            1 -> { trimStart = f.coerceAtMost(trimEnd - 0.01f).coerceAtLeast(0f); onTrimChanged?.invoke(); invalidate() }
            2 -> { trimEnd = f.coerceAtLeast(trimStart + 0.01f).coerceAtMost(1f); onTrimChanged?.invoke(); invalidate() }
            3 -> { progress = f; onSeek?.invoke(f) }
        }
    }
}
