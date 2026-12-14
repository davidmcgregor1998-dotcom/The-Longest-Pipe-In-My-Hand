package com.longestpipe.tlp

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.TextView

/**
 * Native visual language for the Apps chamber and fallback, following design
 * pass 1 (issue #6): black, transparent grey text, light blue highlight, no beige,
 * no edge controls. The typeface is a placeholder until the design track picks one.
 */
object Ui {
    val BLACK = Color.parseColor("#0B0B0B")
    val TEXT = Color.parseColor("#B3D8DCE0")      // grey, 70% opacity
    val DIM = Color.parseColor("#66D8DCE0")       // grey, 40% opacity
    val LINE = Color.parseColor("#33D8DCE0")      // grey, 20% opacity
    val HIGHLIGHT = Color.parseColor("#8FD3FF")   // light blue

    val FACE: Typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL)

    fun dp(context: Context, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics).toInt()

    /** Hairline field outline, used only for the filter box. */
    fun outline(color: Int = LINE): GradientDrawable = GradientDrawable().apply {
        setColor(BLACK)
        setStroke(1, color)
    }

    fun text(context: Context, s: CharSequence, sizeSp: Float = 15f, color: Int = TEXT) =
        TextView(context).apply {
            text = s
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            typeface = FACE
        }

    /** A borderless, 44dp-minimum touch target that flashes light blue when pressed. */
    fun button(context: Context, s: CharSequence, onClick: () -> Unit) =
        text(context, s).apply {
            minHeight = dp(context, 44f)
            gravity = Gravity.CENTER_VERTICAL
            val pad = dp(context, 4f)
            setPadding(pad, 0, pad, 0)
            background = RippleDrawable(
                ColorStateList.valueOf(Color.argb(64, 143, 211, 255)),
                null,
                ColorDrawable(Color.WHITE),
            )
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
}
