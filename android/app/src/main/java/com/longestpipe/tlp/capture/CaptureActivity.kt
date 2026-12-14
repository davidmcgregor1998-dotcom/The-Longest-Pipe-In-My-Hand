package com.longestpipe.tlp.capture

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.longestpipe.tlp.Ui

/**
 * Immediate note capture from the home screen. Opens straight into typing.
 * SAVE appends a dated entry; leaving with text typed also appends it, so nothing
 * is lost. Earlier notes are listed below and are never overwritten.
 *
 * Voice capture lives in [RecordingsActivity]; [intent] routes there.
 */
class CaptureActivity : ComponentActivity() {

    private lateinit var column: LinearLayout
    private lateinit var list: LinearLayout
    private var editor: EditText? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = Ui.dp(this, 12f)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Ui.BLACK)
        }
        column.addView(Ui.button(this, "← RETURN") { finish() })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        buildNote()
        column.addView(list)
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(column) })
    }

    private fun buildNote() {
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        column.addView(Ui.text(this, "NOTE", 22f).apply { setPadding(0, Ui.dp(context, 8f), 0, Ui.dp(context, 8f)) })
        val e = EditText(this).apply {
            setTextColor(Ui.TEXT)
            setHintTextColor(Ui.DIM)
            hint = "write…"
            typeface = Ui.FACE
            textSize = 17f
            minLines = 4
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            background = Ui.outline()
            highlightColor = Ui.HIGHLIGHT
            val p = Ui.dp(context, 8f); setPadding(p, p, p, p)
        }
        editor = e
        column.addView(e)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(Ui.button(this, "SAVE") { saveNote(clear = true) }.apply {
            setTextColor(Ui.HIGHLIGHT)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(Ui.button(this, "DISCARD") { e.setText("") }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        column.addView(row)
        e.requestFocus()
        refreshNotes()
    }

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
            Toast.makeText(this, "SAVED", Toast.LENGTH_SHORT).show()
            refreshNotes()
        }
        return saved
    }

    private fun refreshNotes() {
        list.removeAllViews()
        val entries = try { CaptureStorage.notes(this).entries() } catch (_: Exception) { emptyList() }
        list.addView(Ui.text(this, if (entries.isEmpty()) "NO NOTES YET" else "EARLIER · ${entries.size}", 10f, Ui.DIM).apply {
            letterSpacing = 0.1f; setPadding(0, Ui.dp(context, 18f), 0, Ui.dp(context, 4f))
        })
        entries.take(50).forEach { n ->
            list.addView(Ui.text(this, n.stamp, 10f, Ui.DIM).apply { setPadding(0, Ui.dp(context, 10f), 0, 0) })
            list.addView(Ui.text(this, n.text, 15f))
        }
    }

    override fun onPause() {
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
