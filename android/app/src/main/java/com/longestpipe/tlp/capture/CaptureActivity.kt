package com.longestpipe.tlp.capture

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.longestpipe.tlp.capture.notepad.FireView
import com.longestpipe.tlp.capture.notepad.LeatherBar
import com.longestpipe.tlp.capture.notepad.Notepad
import com.longestpipe.tlp.capture.notepad.PaperDrawable
import com.longestpipe.tlp.capture.notepad.RuledEditText
import com.longestpipe.tlp.capture.notepad.RuledTextView
import com.longestpipe.tlp.capture.notepad.TornEdge
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Immediate note capture from the home screen, as an early-iPhone Notes pad that is on fire:
 * leather bar, torn paper, yellow ruled page in felt-tip; flames lick up from the bottom and
 * typing feeds them. The fire is only decoration: SAVE appends a dated entry, leaving with text
 * typed also appends it, and earlier notes are never overwritten.
 *
 * Voice capture lives in [RecordingsActivity]; [intent] routes there.
 */
class CaptureActivity : ComponentActivity() {

    private lateinit var list: LinearLayout
    private lateinit var fire: FireView
    private var editor: RuledEditText? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window.statusBarColor = Color.parseColor("#3F2914")
        val felt = Notepad.felt(this)
        val dp = { v: Float -> Notepad.dp(this, v).toInt() }

        // leather bar: Back · Notes · Save
        val bar = LeatherBar(this).apply { minimumHeight = dp(52f) }
        bar.addView(Notepad.pill(this, "‹ Back") { finish() }, FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.CENTER_VERTICAL).apply { leftMargin = dp(8f); bottomMargin = dp(4f) })
        bar.addView(TextView(this).apply {
            text = "Notes"; setTextColor(Color.WHITE); setShadowLayer(1f, 0f, -1f, Color.argb(170, 0, 0, 0))
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        }, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER).apply { bottomMargin = dp(4f) })
        bar.addView(Notepad.pill(this, "Save") { saveNote(clear = true) }, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL).apply { rightMargin = dp(8f); bottomMargin = dp(4f) })

        // the page
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = PaperDrawable(context)
            setPadding(dp(44f), dp(6f), dp(14f), 0)
        }
        page.addView(TextView(this).apply {
            text = SimpleDateFormat("EEE d MMM  HH:mm", Locale.UK).format(Date())
            setTextColor(Notepad.INK_FAINT); typeface = felt; setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); gravity = Gravity.END
        })
        val e = RuledEditText(this).apply {
            setTextColor(Notepad.INK); setHintTextColor(Notepad.INK_FAINT)
            hint = "write…"
            typeface = felt; setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
            minLines = 5
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            background = null
            highlightColor = Color.argb(90, 255, 140, 40)
            setPadding(0, dp(2f), 0, dp(6f))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { if (c > 0) fire.feed() }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        editor = e
        page.addView(e, LinearLayout.LayoutParams(-1, -2))
        page.addView(TextView(this).apply {
            text = "tear off & discard"; setTextColor(Color.parseColor("#B0573F")); typeface = felt
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); minHeight = dp(44f); gravity = Gravity.CENTER_VERTICAL or Gravity.END
            isClickable = true; setOnClickListener { e.setText("") }
        }, LinearLayout.LayoutParams(-1, -2))
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(list)
        // room at the bottom so the last note can be scrolled up out of the flames
        page.addView(View(this), LinearLayout.LayoutParams(-1, (resources.displayMetrics.heightPixels * 0.3f).toInt()))

        val scroll = ScrollView(this).apply { background = PaperDrawable(context); isFillViewport = true; addView(page) }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(bar, LinearLayout.LayoutParams(-1, -2))
            addView(TornEdge(context), LinearLayout.LayoutParams(-1, dp(9f)))
            addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        fire = FireView(this)
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Notepad.CHARCOAL)
            addView(column, FrameLayout.LayoutParams(-1, -1))
            addView(fire, FrameLayout.LayoutParams(-1, -1))
        })
        e.requestFocus()
        refreshNotes()
    }

    override fun onResume() { super.onResume(); fire.running = true }

    private fun saveNote(clear: Boolean): Boolean {
        val e = editor ?: return false
        val saved = try {
            CaptureStorage.notes(this).append(e.text.toString())
        } catch (ex: Exception) {
            Log.e(TAG, "note save failed", ex)
            Toast.makeText(this, "COULD NOT SAVE", Toast.LENGTH_LONG).show()
            return false
        }
        if (saved) {
            if (clear) e.setText("")
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
            refreshNotes()
        }
        return saved
    }

    private fun refreshNotes() {
        list.removeAllViews()
        val felt = Notepad.felt(this)
        val entries = try { CaptureStorage.notes(this).entries() } catch (_: Exception) { emptyList() }
        list.addView(TextView(this).apply {
            text = if (entries.isEmpty()) "no notes yet" else "earlier · ${entries.size}  ·  send to inbox ›"
            if (entries.isNotEmpty()) setOnClickListener {
                val all = entries.asReversed().joinToString("\n\n") { "## ${it.stamp}\n\n${it.text}" } + "\n"
                com.longestpipe.tlp.inbox.Inbox.openWithText(context, "notes " + java.text.SimpleDateFormat("yyyy-MM-dd HH.mm", java.util.Locale.UK).format(java.util.Date()) + ".txt", all)
            }
            setTextColor(Notepad.INK_FAINT); typeface = felt; setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(0, Notepad.dp(context, 18f).toInt(), 0, 0)
        })
        entries.take(50).forEach { n ->
            list.addView(TextView(this).apply {
                text = n.stamp + "  ›"; setTextColor(Notepad.INK_FAINT); typeface = felt; setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                // tap the date: send just this note to the inbox (as plain text)
                setOnClickListener { com.longestpipe.tlp.inbox.Inbox.openWithText(context, "note " + n.stamp.replace(':', '.') + ".txt", n.text + "\n") }
                gravity = Gravity.END; setPadding(0, Notepad.dp(context, 12f).toInt(), 0, 0)
            })
            list.addView(RuledTextView(this).apply {
                text = n.text; setTextColor(Notepad.INK); typeface = felt; setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                setTextIsSelectable(true)
            })
        }
    }

    override fun onPause() {
        fire.running = false
        if (!isChangingConfigurations) saveNote(clear = true) // never lose typed text
        super.onPause()
    }

    companion object {
        private const val TAG = "TLP/Capture"
        const val MODE_NOTE = "note"
        const val MODE_VOICE = "voice"
        const val MODE_RECORDINGS = "recordings"

        /** note → this screen; voice → recorder (starts recording); recordings → list only. */
        fun intent(context: Context, mode: String?): Intent = when (mode) {
            MODE_VOICE -> RecordingsActivity.intent(context, autoRecord = true)
            MODE_RECORDINGS -> RecordingsActivity.intent(context, autoRecord = false)
            else -> Intent(context, CaptureActivity::class.java)
        }
    }
}
