package com.longestpipe.tlp.capture.notepad

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/** A small line-drawn bin in felt-tip red, drawn rather than an emoji so it sits on the paper. */
class BinView(context: Context) : View(context) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        color = Color.parseColor("#B0573F")
    }
    private val p = Path()

    init { isClickable = true; isFocusable = true; contentDescription = "Delete" }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val s = Notepad.dp(context, 40f).toInt()
        setMeasuredDimension(resolveSize(s, widthMeasureSpec), resolveSize(s, heightMeasureSpec))
    }

    override fun onDraw(c: Canvas) {
        val s = Notepad.dp(context, 20f)                  // icon size inside the 40 dp target
        val x = (width - s) / 2f; val y = (height - s) / 2f
        ink.strokeWidth = s * 0.085f
        ink.alpha = if (isPressed) 255 else 215
        p.reset()
        p.moveTo(x + s * .30f, y + s * .14f); p.lineTo(x + s * .70f, y + s * .14f)          // handle
        p.moveTo(x + s * .10f, y + s * .26f); p.lineTo(x + s * .90f, y + s * .26f)          // lid
        p.moveTo(x + s * .20f, y + s * .34f); p.lineTo(x + s * .27f, y + s * .94f)          // body
        p.lineTo(x + s * .73f, y + s * .94f); p.lineTo(x + s * .80f, y + s * .34f)
        p.moveTo(x + s * .40f, y + s * .44f); p.lineTo(x + s * .42f, y + s * .82f)          // slats
        p.moveTo(x + s * .60f, y + s * .44f); p.lineTo(x + s * .58f, y + s * .82f)
        c.drawPath(p, ink)
    }

    override fun drawableStateChanged() { super.drawableStateChanged(); invalidate() }
}
