package com.longestpipe.tlp

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.Gravity
import android.widget.TextView

/**
 * Minimal native visual language matching prototype/: black, off-white,
 * monospace, 1px outlines, no shadows. Native surfaces are only the app list
 * and the fallback, so this stays deliberately small.
 */
object Ui {
    val BLACK = Color.parseColor("#0B0B0B")
    val WHITE = Color.parseColor("#F2F1E9")
    val DIM = Color.parseColor("#B5B5A7")
    val LINE = Color.parseColor("#9B9B91")
    val AMBER = Color.parseColor("#FDB44B")

    fun dp(context: Context, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics).toInt()

    fun outline(color: Int = LINE): GradientDrawable = GradientDrawable().apply {
        setColor(BLACK)
        setStroke(1, color) // a true 1px line, per the design canon
    }

    fun text(context: Context, s: CharSequence, sizeSp: Float = 14f, color: Int = WHITE) =
        TextView(context).apply {
            text = s
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            typeface = Typeface.MONOSPACE
        }

    /** A full-width, 44dp-minimum, outlined touch target. */
    fun button(context: Context, s: CharSequence, onClick: () -> Unit) =
        text(context, s).apply {
            minHeight = dp(context, 44f)
            gravity = Gravity.CENTER_VERTICAL
            val pad = dp(context, 9f)
            setPadding(pad, 0, pad, 0)
            background = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#33F2F1E9")), outline(), null)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
}
