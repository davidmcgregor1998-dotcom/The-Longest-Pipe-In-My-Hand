package com.longestpipe.tlp

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import com.longestpipe.tlp.inspiration.LockScreen

/**
 * "TLP report" (24 Dec): its own icon in the app list, so the last crash / freeze report can be read and
 * copied even when the home screen won't open. Plain native views only; nothing here touches the WebView.
 */
class ReportActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = Ui.dp(this, 14f)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad); setBackgroundColor(Ui.BLACK) }
        val body = Ui.text(this, "Reading…", 11f, Ui.DIM).apply { setTextIsSelectable(true) }
        val lockOn = LockScreen.enabled(this)
        col.addView(Ui.text(this, "TLP REPORT", 18f))
        col.addView(Ui.button(this, "COPY REPORT") {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("TLP report", body.text))
            Toast.makeText(this, "COPIED · PASTE IT TO CLAUDE", Toast.LENGTH_LONG).show()
        }.apply { setTextColor(Ui.HIGHLIGHT) })
        col.addView(Ui.button(this, "LOCK SCREEN PICTURES · ${if (lockOn) "ON — TAP TO TURN OFF" else "OFF — TAP TO TURN ON"}") {
            LockScreen.setEnabled(this, !lockOn); recreate()
        })
        col.addView(body)
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(col) })
        Thread {
            TLPApp.saveLastAnr(applicationContext)
            val f = TLPApp.crashFile(this)
            val text = if (f.isFile) f.readText() else "No crash or freeze recorded since the recorder was installed."
            runOnUiThread { if (!isDestroyed) body.text = text }
        }.start()
    }
}
