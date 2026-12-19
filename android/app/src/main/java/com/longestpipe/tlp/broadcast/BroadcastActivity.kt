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
 * The broadcast terminal, at the far end of the long cable: the only way into scrolling apps from TLP.
 * Choose the app and how long, then pass the prayer gate: a prayer from David's prayer folder that
 * stays longer, and asks for more of itself to be typed, the more he has scrolled today. Firm but
 * escapable: reading is always enough. During a session: return to the app, or finish early.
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
        if (com.longestpipe.tlp.morning.Morning.guard(this)) return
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
        val today = Scrolling.minutesToday(this)
        col.addView(Ui.text(this, "Scrolling apps are hidden from Apps; this is the way in. Today: $today min" +
            (if (Scrolling.usageAccess(this)) " (all routes)." else " (sessions here).") +
            " When the time is up you get one message that taps back home.", 13f, Ui.DIM).apply { setPadding(0, Ui.dp(context, 4f), 0, Ui.dp(context, 10f)); setLineSpacing(0f, 1.25f) })
        col.addView(Ui.button(this, "MINI PLAYER STUCK OVER THE PIPE? TURN OFF FLOATING (PICTURE-IN-PICTURE) →") { stopFloating() }.apply {
            textSize = 11f; setTextColor(Ui.DIM); setPadding(0, 0, 0, Ui.dp(context, 10f))
        })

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
            val me = android.os.Process.myUserHandle()
            val scrollers = com.longestpipe.tlp.apps.AppCatalog.load(this).filter { it.user == me && Scrolling.isScrolling(this, it.component.packageName) }
            val chosen = AppChoice.component(this, AppRole.BROADCAST)
            if (scrollers.isEmpty()) col.addView(Ui.text(this, "No scrolling apps installed.", 14f))
            scrollers.forEach { e ->
                val on = e.component == chosen
                col.addView(Ui.button(this, (if (on) "● " else "○ ") + e.label) { AppChoice.set(this, AppRole.BROADCAST, e); render() }.apply {
                    setTextColor(if (on) Ui.HIGHLIGHT else Ui.TEXT)
                })
            }
            col.addView(Ui.text(this, "HOW LONG", 10f, Ui.DIM).apply { setPadding(0, Ui.dp(context, 10f), 0, 0) })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            BroadcastSession.DURATIONS.forEach { m ->
                row.addView(Ui.button(this, "$m MIN") { minutes = m; render() }.apply {
                    setTextColor(if (m == minutes) Ui.HIGHLIGHT else Ui.TEXT)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
            }
            col.addView(row)
            col.addView(Ui.button(this, "▶ CONTINUE · $minutes MIN") { gate() }.apply {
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

    // --- The prayer gate ----------------------------------------------------------------

    private var gateEdit: android.widget.EditText? = null

    private fun gate() {
        val cn = AppChoice.component(this, AppRole.BROADCAST)
        if (cn == null || !AppChoice.installed(this, cn) || !Scrolling.isScrolling(this, cn.packageName)) {
            Toast.makeText(this, "CHOOSE ONE OF THE APPS ABOVE", Toast.LENGTH_SHORT).show(); return
        }
        ui.removeCallbacksAndMessages(null)
        col.removeAllViews()
        val pad = Ui.dp(this, 8f)
        col.addView(Ui.button(this, "← NOT NOW") { render() })
        val minutesToday = Scrolling.minutesToday(this)
        val lvl = Usage.level(minutesToday)
        col.addView(Ui.text(this, "BEFORE ${(BroadcastSession.appLabel(this) ?: "").uppercase()} · TODAY $minutesToday MIN", 10f, Ui.DIM).apply { letterSpacing = 0.08f; setPadding(0, pad, 0, pad) })
        val body = Ui.text(this, "…", 19f).apply {
            typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL); setLineSpacing(0f, 1.4f)
            setTextIsSelectable(false)
        }
        col.addView(body)
        val ask = Ui.text(this, "", 14f, Ui.HIGHLIGHT).apply { setPadding(0, pad * 2, 0, pad / 2) }
        col.addView(ask)
        val edit = android.widget.EditText(this).apply {
            setTextColor(Ui.TEXT); setHintTextColor(Ui.DIM); hint = "type them here"; background = Ui.outline()
            setPadding(pad, 0, pad, 0); minHeight = Ui.dp(context, 44f)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        }
        gateEdit = edit
        col.addView(edit)
        val go = Ui.button(this, "") { }.apply { textSize = 17f; setPadding(0, pad * 2, 0, pad) }
        col.addView(go)
        val seconds = Usage.READ_SECONDS[lvl]; val words = Usage.CODE_WORDS[lvl]
        val openAt = android.os.SystemClock.elapsedRealtime() + seconds * 1000L
        java.util.concurrent.Executors.newSingleThreadExecutor().execute {
            val (heading, text) = prayerText()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                body.text = if (heading.isBlank()) text else "$heading\n\n$text"
                val code = Usage.code(text, words, System.currentTimeMillis() / 1000) ?: Usage.code(FALLBACK[0], words, 1)!!
                ask.text = "Type the $words words after “${code.first}”"
                fun refresh() {
                    val left = ((openAt - android.os.SystemClock.elapsedRealtime() + 999) / 1000).toInt()
                    val ok = Usage.matches(edit.text.toString(), code.second)
                    go.text = when { left > 0 -> "stay with it · $left s"; !ok -> "type the words to continue"; else -> "▶ OPEN ${(BroadcastSession.appLabel(this) ?: "").uppercase()} · $minutes MIN" }
                    go.setTextColor(if (left <= 0 && ok) Ui.HIGHLIGHT else Ui.DIM)
                    go.setOnClickListener { if (left <= 0 && ok) startSession() }
                    if (left > 0) ui.postDelayed({ refresh() }, 500)
                }
                edit.addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                    override fun afterTextChanged(s: android.text.Editable?) { refresh() }
                })
                refresh()
            }
        }
    }

    /**
     * A prayer long enough to type from: the Book of Prayers' texts and David's own text files,
     * picked at random. Returns (who/what it is, the text).
     */
    private fun prayerText(): Pair<String, String> {
        val pool = mutableListOf<() -> Pair<String, String>?>()
        com.longestpipe.tlp.love.PrayerBook.summonable(this).filter { Usage.words(it.text).size in 25..MAX_WORDS && Usage.typeable(it.text) }.forEach { e ->
            pool += { (listOf(e.title, e.author).filter { it.isNotBlank() }.joinToString(" — ")) to e.text }
        }
        try {
            com.longestpipe.tlp.love.Prayers.list(this).filter { it.kind == com.longestpipe.tlp.inspiration.Inspiration.Kind.TEXT }.forEach { item ->
                pool += {
                    com.longestpipe.tlp.inspiration.Inspiration.readText(this, item.uri, 20_000).trim()
                        .takeIf { Usage.words(it).size in 25..MAX_WORDS && Usage.typeable(it) }?.let { item.name.substringAfterLast('/').substringBeforeLast('.') to it }
                }
            }
        } catch (_: Exception) { }
        val rnd = java.util.Random()
        repeat(6) { if (pool.isNotEmpty()) try { pool[rnd.nextInt(pool.size)]()?.let { return it } } catch (_: Exception) { } }
        return "" to FALLBACK[rnd.nextInt(FALLBACK.size)]
    }

    /**
     * YouTube's mini player is Android's picture-in-picture: it belongs to YouTube and the system,
     * and a home screen can't close it. Android lets each app's floating be switched off in its
     * App info (Picture-in-picture); this opens that page for the scrolling app chosen.
     */
    private fun stopFloating() {
        val me = android.os.Process.myUserHandle()
        val apps = com.longestpipe.tlp.apps.AppCatalog.load(this).filter { it.user == me && Scrolling.isScrolling(this, it.component.packageName) }
            .distinctBy { it.component.packageName }
        if (apps.isEmpty()) return
        android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_NoActionBar)
            .setTitle("Turn off floating for…")
            .setItems(apps.map { it.label }.toTypedArray()) { _, i ->
                android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_NoActionBar)
                    .setMessage("In the next screen, open \"Picture-in-picture\" (sometimes under Advanced) and switch it off. " +
                        "${apps[i].label} will then stop when you leave it, instead of floating over the pipe.\n\n" +
                        "If one is stuck on screen now and won't drag or close, press Force stop on that page first: it closes the app and its floating window.")
                    .setPositiveButton("Open App info") { _, _ ->
                        try {
                            startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package", apps[i].component.packageName, null)))
                        } catch (_: Exception) { Toast.makeText(this, "COULDN'T OPEN APP INFO", Toast.LENGTH_SHORT).show() }
                    }.setNegativeButton("Cancel", null).show()
            }.setNegativeButton("Cancel", null).show()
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
        /** Long enough to read, short enough not to be five pages: about two pages at most. */
        const val MAX_WORDS = 1000
        /** Used only until the prayer folder has text prayers (King James Version; Serenity Prayer). */
        val FALLBACK = listOf(
            "Our Father which art in heaven, Hallowed be thy name. Thy kingdom come. Thy will be done in earth, as it is in heaven. " +
                "Give us this day our daily bread. And forgive us our debts, as we forgive our debtors. " +
                "And lead us not into temptation, but deliver us from evil: For thine is the kingdom, and the power, and the glory, for ever. Amen.",
            "The LORD is my shepherd; I shall not want. He maketh me to lie down in green pastures: he leadeth me beside the still waters. " +
                "He restoreth my soul: he leadeth me in the paths of righteousness for his name's sake.",
            "God, grant me the serenity to accept the things I cannot change, the courage to change the things I can, and the wisdom to know the difference.",
        )
        const val EXTRA_MINUTES = "minutes"
        fun intent(c: Context, minutes: Int?) = Intent(c, BroadcastActivity::class.java).apply { if (minutes != null) putExtra(EXTRA_MINUTES, minutes) }
    }
}
