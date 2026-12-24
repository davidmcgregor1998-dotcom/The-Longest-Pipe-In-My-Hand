package com.longestpipe.tlp.notices

import android.app.Notification
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.text.format.DateUtils
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.ComponentActivity
import com.longestpipe.tlp.Ui

/**
 * What's waiting, read here rather than on the home: app, title, a line of text, how long ago.
 * Tap opens it in its app; CLEAR dismisses one. If notification access is off, explains it and
 * offers the Android setting. Nothing is stored or sent anywhere.
 */
class NoticesActivity : ComponentActivity() {
    private lateinit var col: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = Ui.dp(this, 14f)
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(col) })
    }

    override fun onResume() {
        super.onResume()
        if (com.longestpipe.tlp.morning.Morning.guard(this)) return
        NoticeListener.onChangeHere = { if (!isFinishing) render() }
        render()
    }

    override fun onPause() {
        NoticeListener.onChangeHere = null
        super.onPause()
    }

    private fun render() {
        col.removeAllViews()
        col.addView(Ui.button(this, "← RETURN") { finish() })
        col.addView(Ui.text(this, "NOTIFICATIONS", 10f, Ui.DIM).apply { letterSpacing = 0.1f; setPadding(0, Ui.dp(context, 10f), 0, 0) })
        if (!NoticeListener.allowed(this)) {
            col.addView(Ui.text(this, "Show them on the home?", 22f))
            col.addView(Ui.text(this,
                "Waiting notifications can rise as glowing bubbles in the cyan glass tube on the home: one bubble per app, " +
                "no content shown there. Tap the tube to read them here.\n\nThis needs Android's notification access for TLP. " +
                "The app keeps nothing and sends nothing; you can switch it off again in the same setting.", 15f).apply {
                setLineSpacing(0f, 1.3f); setPadding(0, Ui.dp(context, 8f), 0, Ui.dp(context, 8f))
            })
            col.addView(Ui.button(this, "1 · OPEN NOTIFICATION ACCESS") { openAccess() }.apply { setTextColor(Ui.HIGHLIGHT) })
            col.addView(Ui.text(this,
                "Switch greyed out, or \"Restricted setting\"? Android blocks this for apps installed outside the Play Store " +
                "until you allow it once:\n\n" +
                "• Tap the greyed switch once (Android then says it's restricted).\n" +
                "• Open TLP's App info below, tap ⋮ (top right) → Allow restricted settings, and confirm.\n" +
                "• Come back here and open notification access again: the switch now works.", 14f, Ui.DIM).apply {
                setLineSpacing(0f, 1.3f); setPadding(0, Ui.dp(context, 14f), 0, Ui.dp(context, 6f))
            })
            col.addView(Ui.button(this, "2 · OPEN TLP APP INFO") {
                try {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
                } catch (_: ActivityNotFoundException) { }
            }.apply { setTextColor(Ui.HIGHLIGHT) })
            return
        }
        val list = NoticeListener.active()
            .filter { it.packageName != packageName && !it.isOngoing && (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
            .sortedByDescending { it.postTime }
        col.addView(Ui.text(this, if (list.isEmpty()) "Nothing waiting" else "${list.size} waiting", 22f).apply {
            setPadding(0, 0, 0, Ui.dp(context, 8f))
        })
        val pm = packageManager
        for (sbn in list) row(sbn, NoticeListener.label(pm, sbn.packageName))
        if (list.any { it.isClearable }) {
            col.addView(Ui.button(this, "CLEAR ALL") {
                list.filter { it.isClearable }.forEach { NoticeListener.cancel(it.key) }
            }.apply { setTextColor(Ui.DIM); setPadding(0, Ui.dp(context, 16f), 0, 0) })
        }
    }

    private fun row(sbn: StatusBarNotification, app: String) {
        val ex = sbn.notification.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val ago = DateUtils.getRelativeTimeSpanString(sbn.postTime, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, Ui.dp(context, 8f), 0, Ui.dp(context, 8f)) }
        box.addView(Ui.text(this, "${app.uppercase()} · $ago", 10f, Ui.DIM).apply { letterSpacing = 0.08f })
        box.addView(Ui.button(this, if (title.isNotBlank()) title else app) { open(sbn) }.apply { textSize = 17f })
        if (text.isNotBlank()) box.addView(Ui.text(this, text, 14f).apply { maxLines = 3; setLineSpacing(0f, 1.2f) })
        if (sbn.isClearable) box.addView(Ui.button(this, "CLEAR") { NoticeListener.cancel(sbn.key) }.apply { setTextColor(Ui.DIM); textSize = 12f })
        col.addView(box)
    }

    private fun open(sbn: StatusBarNotification) {
        val pi = sbn.notification.contentIntent
        try {
            if (pi != null) {
                if (Build.VERSION.SDK_INT >= 34) {
                    val opts = android.app.ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    pi.send(this, 0, null, null, null, null, opts.toBundle())
                } else pi.send()
            } else {
                packageManager.getLaunchIntentForPackage(sbn.packageName)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            if ((sbn.notification.flags and Notification.FLAG_AUTO_CANCEL) != 0) NoticeListener.cancel(sbn.key)
        } catch (_: PendingIntent.CanceledException) {
            packageManager.getLaunchIntentForPackage(sbn.packageName)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    private fun openAccess() {
        val detail = if (Build.VERSION.SDK_INT >= 30)
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(this, NoticeListener::class.java).flattenToString())
        else null
        try { startActivity(detail ?: Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        catch (_: ActivityNotFoundException) {
            try { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: ActivityNotFoundException) { }
        }
    }
}
