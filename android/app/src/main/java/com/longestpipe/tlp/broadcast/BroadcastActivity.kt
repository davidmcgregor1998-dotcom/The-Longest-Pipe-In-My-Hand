package com.longestpipe.tlp.broadcast

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.longestpipe.tlp.Ui
import com.longestpipe.tlp.apps.AppChoice
import com.longestpipe.tlp.apps.AppRole
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The broadcast terminal, at the far end of the long cable.
 * Choose the app and how long, then press START: nothing happens until then.
 * During a session: return to the app, or finish early. Recent sessions are listed.
 * Labelled plainly as an intention, not a blocker.
 */
class BroadcastActivity : ComponentActivity() {

    private lateinit var col: LinearLayout
    private var minutes = 20
    private val ui = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        minutes = intent.getIntExtra(EXTRA_MINUTES, 20).takeIf { it in 1..180 } ?: 20
        val pad = Ui.dp(this, 12f)
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad); setBackgroundColor(Ui.BLACK) }
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(col) })
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onPause() {
        ui.removeCallbacksAndMessages(null)
        super.onPause()
    }

    private fun render() {
        ui.removeCallbacksAndMessages(null)
        col.removeAllViews()
        col.addView(Ui.button(this, "← RETURN TO THE PIPE") { finish() })
        col.addView(Ui.text(this, "BROADCAST TERMINAL", 10f, Ui.DIM).apply { letterSpacing = 0.1f; setPadding(0, Ui.dp(context, 8f), 0, 0) })
        col.addView(Ui.text(this, "An intention, not a blocker. Nothing is blocked or hidden; every app stays reachable from Apps. " +
            "When the time is up you get one message that taps back home.", 13f, Ui.DIM).apply { setPadding(0, Ui.dp(context, 4f), 0, Ui.dp(context, 10f)); setLineSpacing(0f, 1.25f) })

        val label = BroadcastSession.appLabel(this)
        val left = BroadcastSession.minutesLeft(this)
        if (left != null) {
            col.addView(Ui.text(this, "SESSION · ${label ?: ""}", 12f, Ui.HIGHLIGHT))
            col.addView(Ui.text(this, "$left MIN LEFT", 34f).apply { setPadding(0, Ui.dp(context, 4f), 0, Ui.dp(context, 8f)) })
            col.addView(Ui.button(this, "↗ RETURN TO ${label ?: "APP"}".uppercase()) {
                if (!BroadcastSession.reopen(this)) Toast.makeText(this, "UNAVAILABLE", Toast.LENGTH_SHORT).show()
            })
            col.addView(Ui.button(this, "■ FINISH NOW") {
                BroadcastSession.finish(this, SessionLog.Ended.FINISHED_EARLY)
                Toast.makeText(this, "SESSION FINISHED", Toast.LENGTH_SHORT).show()
                render()
            }.apply { setTextColor(Ui.HIGHLIGHT) })
            ui.postDelayed({ render() }, 30_000)
        } else {
            col.addView(Ui.text(this, "APP", 10f, Ui.DIM))
            col.addView(Ui.button(this, (label ?: "CHOOSE AN APP").uppercase() + "  ·  CHANGE") {
                AppChoice.choose(this, AppRole.BROADCAST) { render() }
            })
            col.addView(Ui.text(this, "HOW LONG", 10f, Ui.DIM).apply { setPadding(0, Ui.dp(context, 10f), 0, 0) })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            BroadcastSession.DURATIONS.forEach { m ->
                row.addView(Ui.button(this, "$m MIN") { minutes = m; render() }.apply {
                    setTextColor(if (m == minutes) Ui.HIGHLIGHT else Ui.TEXT)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
            }
            col.addView(row)
            col.addView(Ui.button(this, "▶ START $minutes-MINUTE SESSION") { startSession() }.apply {
                textSize = 18f; setTextColor(Ui.HIGHLIGHT); setPadding(paddingLeft, Ui.dp(context, 12f), paddingRight, Ui.dp(context, 12f))
            })
        }

        val recent = BroadcastSession.log(this).recent(15)
        col.addView(Ui.text(this, if (recent.isEmpty()) "NO SESSIONS YET" else "RECENT SESSIONS", 10f, Ui.DIM).apply { setPadding(0, Ui.dp(context, 18f), 0, Ui.dp(context, 4f)) })
        val fmt = SimpleDateFormat("EEE d MMM HH:mm", Locale.UK)
        recent.forEach { s ->
            val how = when (s.ended) {
                SessionLog.Ended.TIME_UP -> "time up"
                SessionLog.Ended.FINISHED_EARLY -> "finished early"
                SessionLog.Ended.REPLACED -> "replaced"
            }
            col.addView(Ui.text(this, "${fmt.format(Date(s.startMs))} · ${s.app} · ${s.actualMinutes}/${s.plannedMinutes} min · $how", 13f))
        }
    }

    private fun startSession() {
        val cn = AppChoice.component(this, AppRole.BROADCAST)
        if (cn == null || !AppChoice.installed(this, cn)) {
            AppChoice.choose(this, AppRole.BROADCAST) { render() }
            return
        }
        // Notifications are only for the time's-up message, so ask only now, and start either way.
        if (BroadcastSession.needsNotificationPermission(this)) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), BroadcastSession.REQ_NOTIFY)
            return // continues in onRequestPermissionsResult
        }
        go()
    }

    @Deprecated("Simple single-permission flow")
    @Suppress("DEPRECATION")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == BroadcastSession.REQ_NOTIFY) {
            if (grantResults.firstOrNull() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "NO TIME'S-UP MESSAGE · CHECK THE TERMINAL INSTEAD", Toast.LENGTH_LONG).show()
            }
            go()
        }
    }

    private fun go() {
        if (!BroadcastSession.start(this, minutes)) Toast.makeText(this, "APP UNAVAILABLE", Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val EXTRA_MINUTES = "minutes"
        fun intent(c: Context, minutes: Int?) = Intent(c, BroadcastActivity::class.java).apply { if (minutes != null) putExtra(EXTRA_MINUTES, minutes) }
    }
}
