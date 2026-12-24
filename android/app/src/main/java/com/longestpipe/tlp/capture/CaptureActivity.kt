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
import com.longestpipe.tlp.capture.notepad.BinView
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
    private lateinit var writing: LinearLayout  // date, title, page, bin
    private lateinit var viewer: LinearLayout   // an earlier note, opened in full where the writing was
    private lateinit var scroll: ScrollView
    private lateinit var fire: FireView
    private var editor: RuledEditText? = null
    private var titleField: android.widget.EditText? = null
    private var openStamp: String? = null // the earlier note shown in full

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window.statusBarColor = Color.parseColor("#3F2914")
        val felt = Notepad.felt(this)
        val dp = { v: Float -> Notepad.dp(this, v).toInt() }

        // leather bar: Back · Notes · Save
        val bar = LeatherBar(this).apply { minimumHeight = dp(52f) }
        bar.addView(Notepad.pill(this, "‹ Back") { if (openStamp != null) closeNote() else finish() }, FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.CENTER_VERTICAL).apply { leftMargin = dp(8f); bottomMargin = dp(4f) })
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
        writing = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(writing, LinearLayout.LayoutParams(-1, -2))
        viewer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        page.addView(viewer, LinearLayout.LayoutParams(-1, -2))
        writing.addView(TextView(this).apply {
            text = SimpleDateFormat("EEE d MMM  HH:mm", Locale.UK).format(Date())
            setTextColor(Notepad.INK_FAINT); typeface = felt; setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); gravity = Gravity.END
        })
        val feed = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { if (c > 0) fire.feed() }
            override fun afterTextChanged(s: Editable?) {}
        }
        val t = android.widget.EditText(this).apply {
            setTextColor(Notepad.INK); setHintTextColor(Notepad.INK_FAINT); hint = "title"
            typeface = android.graphics.Typeface.create(felt, android.graphics.Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f); background = null; isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_NEXT
            setPadding(0, dp(2f), 0, dp(2f)); addTextChangedListener(feed)
        }
        titleField = t
        writing.addView(t, LinearLayout.LayoutParams(-1, -2))
        val e = RuledEditText(this).apply {
            setTextColor(Notepad.INK); setHintTextColor(Notepad.INK_FAINT)
            hint = "write…"
            typeface = felt; setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            minLines = 4
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            background = null
            highlightColor = Color.argb(90, 255, 140, 40)
            setPadding(0, dp(2f), 0, dp(6f))
            addTextChangedListener(feed)
        }
        editor = e
        writing.addView(e, LinearLayout.LayoutParams(-1, -2))
        // a little bin, which asks first (the old "tear off & discard" was too easy to hit)
        writing.addView(BinView(this).apply {
            contentDescription = "Delete what you've written"
            setOnClickListener {
                if (e.text.isNullOrBlank() && t.text.isNullOrBlank()) return@setOnClickListener
                confirm("Are you sure you want to delete what you've written?") { e.setText(""); t.setText(""); t.requestFocus() }
            }
        }, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.END })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(list)
        // room at the bottom so the last note can be scrolled up out of the flames
        page.addView(View(this), LinearLayout.LayoutParams(-1, (resources.displayMetrics.heightPixels * 0.2f).toInt()))

        scroll = ScrollView(this).apply { background = PaperDrawable(context); isFillViewport = true; addView(page) }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(bar, LinearLayout.LayoutParams(-1, -2))
            addView(TornEdge(context), LinearLayout.LayoutParams(-1, dp(9f)))
            addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        fire = FireView(this).apply { fraction = 0.17f } // low: there isn't much screen
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Notepad.CHARCOAL)
            addView(column, FrameLayout.LayoutParams(-1, -1))
            addView(fire, FrameLayout.LayoutParams(-1, -1))
        })
        t.requestFocus()
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (openStamp != null) closeNote() else finish() }
        })
        refreshNotes()
    }

    override fun onResume() { super.onResume(); fire.running = true }

    private fun saveNote(clear: Boolean): Boolean {
        val e = editor ?: return false
        val saved = try {
            CaptureStorage.notes(this).append(NoteLog.compose(titleField?.text?.toString() ?: "", e.text.toString()))
        } catch (ex: Exception) {
            Log.e(TAG, "note save failed", ex)
            Toast.makeText(this, "COULD NOT SAVE", Toast.LENGTH_LONG).show()
            return false
        }
        if (saved) {
            if (clear) { e.setText(""); titleField?.setText("") }
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
            refreshNotes(); mirrorToInbox()
        }
        return saved
    }

    private fun refreshNotes() {
        list.removeAllViews()
        val felt = Notepad.felt(this)
        val entries = try { CaptureStorage.notes(this).entries() } catch (_: Exception) { emptyList() }
        if (entries.isEmpty()) list.addView(TextView(this).apply {
            text = "no notes yet"; setTextColor(Notepad.INK_FAINT); typeface = felt; setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        })
        list.setPadding(0, Notepad.dp(this, 10f).toInt(), 0, 0)
        entries.take(200).forEach { n ->
            val open = n.stamp == openStamp
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                minimumHeight = Notepad.dp(context, 40f).toInt()
                setOnClickListener { openStamp = if (open) null else n.stamp; refreshNotes() }
            }
            row.addView(TextView(this).apply {
                text = NoteLog.headline(n.text); setTextColor(Notepad.INK); typeface = if (NoteLog.title(n.text) != null) android.graphics.Typeface.create(felt, android.graphics.Typeface.BOLD) else felt
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(TextView(this).apply {
                text = NoteLog.shortDate(n.stamp); setTextColor(Notepad.INK_FAINT); typeface = felt
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setPadding(Notepad.dp(context, 10f).toInt(), 0, 0, 0)
            })
            list.addView(row)
        }
        showOpen(entries.firstOrNull { it.stamp == openStamp })
    }

    private fun closeNote() { openStamp = null; refreshNotes() }

    /** The opened note, whole, at the top of the page; the writing comes back when it closes. */
    private fun showOpen(n: NoteLog.Entry?) {
        viewer.removeAllViews()
        if (n == null) {
            openStamp = null
            viewer.visibility = View.GONE; writing.visibility = View.VISIBLE
            return
        }
        val felt = Notepad.felt(this)
        val title = NoteLog.title(n.text)
        viewer.addView(TextView(this).apply {
            text = NoteLog.shortDate(n.stamp); setTextColor(Notepad.INK_FAINT); typeface = felt
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); gravity = Gravity.END
        })
        if (title != null) viewer.addView(TextView(this).apply {
            text = title; setTextColor(Notepad.INK); setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = android.graphics.Typeface.create(felt, android.graphics.Typeface.BOLD); setTextIsSelectable(true)
            setPadding(0, Notepad.dp(this@CaptureActivity, 2f).toInt(), 0, Notepad.dp(this@CaptureActivity, 2f).toInt())
        })
        val body = NoteLog.body(n.text)
        if (body.isNotEmpty()) viewer.addView(RuledTextView(this).apply {
            text = body; setTextColor(Notepad.INK); typeface = felt; setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            setTextIsSelectable(true)
        }, LinearLayout.LayoutParams(-1, -2))
        viewer.addView(BinView(this).apply {
            contentDescription = "Delete this note"
            setOnClickListener {
                confirm("Are you sure you want to delete \u201C${NoteLog.headline(n.text).take(40)}\u201D?") {
                    val gone = try { CaptureStorage.notes(context).delete(n) } catch (ex: Exception) { Log.e(TAG, "delete failed", ex); false }
                    if (!gone) Toast.makeText(context, "COULD NOT DELETE", Toast.LENGTH_LONG).show()
                    openStamp = null; refreshNotes(); mirrorToInbox()
                }
            }
        }, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.END })
        writing.visibility = View.GONE; viewer.visibility = View.VISIBLE
        currentFocus?.let { f -> (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(f.windowToken, 0); f.clearFocus() }
        scroll.post { scroll.scrollTo(0, 0) }
    }

    /** The notes file, copied into the inbox folder (if one is set) so it reaches the PC by itself. */
    private fun mirrorToInbox() {
        val app = applicationContext
        Thread { com.longestpipe.tlp.inbox.Inbox.mirror(app, CaptureStorage.notesFile(app), "notes.md") }.start()
    }

    private fun confirm(question: String, onYes: () -> Unit) {
        android.app.AlertDialog.Builder(this)
            .setMessage(question)
            .setPositiveButton("Delete") { _, _ -> onYes() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onPause() {
        fire.running = false
        if (!isChangingConfigurations) saveNote(clear = true) // never lose typed text
        super.onPause()
        com.longestpipe.tlp.backup.AutoBackup.maybe(this) // a copy in Downloads that survives uninstalling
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
