package com.longestpipe.tlp.capture.notepad

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.PixelFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import com.longestpipe.tlp.R
import kotlin.random.Random

/** The early-iPhone Notes look: leather, stitching, torn paper, yellow ruled pad, felt-tip. */
object Notepad {
    val PAPER = Color.parseColor("#FBF2A6")
    val RULE = Color.parseColor("#D9CB83")
    val MARGIN = Color.parseColor("#E39A8E")
    val INK = Color.parseColor("#3A2E1E")
    val INK_FAINT = Color.parseColor("#8C7A55")
    val CHARCOAL = Color.parseColor("#17110E")

    fun felt(c: Context): Typeface = try { c.resources.getFont(R.font.gochi_hand) } catch (_: Exception) { Typeface.create("casual", Typeface.NORMAL) }

    fun dp(c: Context, v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.resources.displayMetrics)

    /** A glossy leather pill button like the old toolbar buttons. */
    fun pill(c: Context, label: String, onClick: () -> Unit) = TextView(c).apply {
        text = label
        setTextColor(Color.WHITE)
        setShadowLayer(1f, 0f, -1f, Color.argb(160, 0, 0, 0))
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        gravity = Gravity.CENTER
        val ph = dp(c, 12f).toInt(); val pv = dp(c, 6f).toInt(); setPadding(ph, pv, ph, pv)
        minHeight = dp(c, 34f).toInt(); minWidth = dp(c, 54f).toInt()
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#8A6644"), Color.parseColor("#5E4027"), Color.parseColor("#4B321E"))).apply {
            cornerRadius = dp(c, 6f); setStroke(dp(c, 1f).toInt(), Color.parseColor("#2C1A0E"))
        }
        isClickable = true; isFocusable = true
        setOnClickListener { onClick() }
        foreground = GradientDrawable().apply { cornerRadius = dp(c, 6f); setColor(Color.TRANSPARENT) }
    }
}

/** Brown leather with a speckled grain and a cream stitch line, holding the title and buttons. */
class LeatherBar(c: Context) : FrameLayout(c) {
    private val grain: Bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also { b ->
        val r = Random(3)
        for (y in 0 until 64) for (x in 0 until 64) b.setPixel(x, y, Color.argb(r.nextInt(0, 34), 0, 0, 0))
    }
    private val grainPaint = Paint().apply { shader = BitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }
    private val base = Paint()
    private val stitch = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = Color.parseColor("#E8D7B3")
        strokeWidth = Notepad.dp(c, 1.4f); pathEffect = DashPathEffect(floatArrayOf(Notepad.dp(c, 6f), Notepad.dp(c, 4f)), 0f)
    }
    private val stitchShadow = Paint(stitch).apply { color = Color.argb(140, 0, 0, 0) }

    init { setWillNotDraw(false) }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        base.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(Color.parseColor("#6E4C2F"), Color.parseColor("#55391F"), Color.parseColor("#3F2914")), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, base)
        c.drawRect(0f, 0f, w, h, grainPaint)
        val y = h - Notepad.dp(context, 6f)
        c.drawLine(0f, y + 1f, w, y + 1f, stitchShadow)
        c.drawLine(0f, y, w, y, stitch)
        super.onDraw(c)
    }
}

/** The ragged strip left where pages were torn off the pad. */
class TornEdge(c: Context) : View(c) {
    private val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Notepad.PAPER }
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 60, 40, 10) }
    private val path = Path()
    private val back = Paint().apply { color = Color.parseColor("#3F2914") }
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        c.drawRect(0f, 0f, w, h, back)
        val r = Random(17)
        path.reset(); path.moveTo(0f, h)
        var x = 0f
        while (x <= w) { path.lineTo(x, h * (0.15f + r.nextFloat() * 0.55f)); x += Notepad.dp(context, 3f + r.nextFloat() * 5f) }
        path.lineTo(w, h); path.close()
        c.drawPath(path, shade); c.save(); c.translate(0f, 1.5f); c.drawPath(path, paper); c.restore()
    }
}

/** Yellow pad background with the double red margin line; text views draw their own rules. */
class PaperDrawable(private val c: Context) : Drawable() {
    private val p = Paint()
    private val margin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Notepad.MARGIN; strokeWidth = Notepad.dp(c, 1f) }
    override fun draw(canvas: Canvas) {
        val b = bounds
        p.color = Notepad.PAPER; canvas.drawRect(b, p)
        val x = b.left + Notepad.dp(c, 34f)
        canvas.drawLine(x, b.top.toFloat(), x, b.bottom.toFloat(), margin)
        canvas.drawLine(x + Notepad.dp(c, 3f), b.top.toFloat(), x + Notepad.dp(c, 3f), b.bottom.toFloat(), margin)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE
}

/** Draws a faint rule under every line of text, and on down to the bottom of the view. */
private fun drawRules(v: TextView, c: Canvas, paint: Paint) {
    val lh = v.lineHeight.toFloat()
    if (lh <= 0f) return
    val layout = v.layout
    val first = if (layout != null && v.lineCount > 0) v.getLineBounds(0, null).toFloat() + v.paint.descent() + 2f else v.paddingTop + lh
    var y = first
    val bottom = (v.height + v.scrollY).toFloat()
    while (y < bottom) { c.drawLine(0f, y, v.width.toFloat() + v.scrollX, y, paint); y += lh }
}

@SuppressLint("AppCompatCustomView")
class RuledEditText(c: Context) : EditText(c) {
    private val rule = Paint().apply { color = Notepad.RULE; strokeWidth = Notepad.dp(c, 1f) }
    override fun onDraw(canvas: Canvas) { drawRules(this, canvas, rule); super.onDraw(canvas) }
}

@SuppressLint("AppCompatCustomView")
class RuledTextView(c: Context) : TextView(c) {
    private val rule = Paint().apply { color = Notepad.RULE; strokeWidth = Notepad.dp(c, 1f) }
    override fun onDraw(canvas: Canvas) { drawRules(this, canvas, rule); super.onDraw(canvas) }
}
