package com.longestpipe.tlp

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.longestpipe.tlp.apps.AppCatalog
import com.longestpipe.tlp.apps.AppEntry
import com.longestpipe.tlp.apps.Essential

/**
 * Settings, moved out of the Apps list (15 Dec): home interface, tilt, notifications, inspiration,
 * broadcast, music and assistant choices, backup. Reached from the ⚙ in Apps.
 */
class SettingsActivity : ComponentActivity() {

    private sealed interface Row {
        data class Header(val text: String) : Row
        data class Ess(val essential: Essential) : Row
        data class App(val entry: AppEntry) : Row
        data class Mode(val mode: InterfaceMode, val selected: Boolean) : Row
        data class Action(val label: String, val highlight: Boolean = false, val run: () -> Unit) : Row
    }

    private val backupIo = java.util.concurrent.Executors.newSingleThreadExecutor()

    /** Restore: the system file picker, ZIP files only. */
    private val pickBackup = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runBackupJob("RESTORING…") {
            val r = com.longestpipe.tlp.backup.Backup.restore(this, uri)
            "Restored\n\n${r.describe()}\n\nNothing already on the phone was replaced. Notes and recordings that were already here were skipped." +
                if (r.pageStorage) "\n\nThe home page's own data (web archive, morning progress) is applied the next time home appears." else ""
        }
    }

    private fun runBackupJob(working: String, job: () -> String) {
        Toast.makeText(this, working, Toast.LENGTH_SHORT).show()
        backupIo.execute {
            val msg = try { job() } catch (e: Exception) { "That didn't work: ${e.message ?: e.javaClass.simpleName}" }
            runOnUiThread {
                if (!isDestroyed) android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_NoActionBar)
                    .setMessage(msg).setPositiveButton("OK", null).show()
            }
        }
    }

    private var all: List<AppEntry> = emptyList()
    private val icons = android.util.LruCache<String, android.graphics.drawable.Drawable>(300)
    private val iconLoader = java.util.concurrent.Executors.newSingleThreadExecutor()
    private fun iconKey(e: AppEntry) = e.component.flattenToShortString() + "#" + e.user.hashCode()
    private var filter = ""
    private val adapter = RowAdapter()
    private lateinit var count: android.widget.TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = Ui.dp(this, 9f)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BLACK)
            setPadding(pad, pad, pad, 0)
        }
        root.addView(Ui.button(this, "← APPS") { finish() })
        count = Ui.text(this, "", 10f, Ui.DIM).apply { setPadding(0, pad, 0, pad) }
        root.addView(count)


        val list = ListView(this).apply {
            adapter = this@SettingsActivity.adapter
            divider = null
            setBackgroundColor(Ui.BLACK)
            isFastScrollEnabled = true
            setOnItemClickListener { _, _, pos, _ -> onRowClick(this@SettingsActivity.adapter.getItem(pos)) }
            setOnItemLongClickListener { _, _, pos, _ ->
                (this@SettingsActivity.adapter.getItem(pos) as? Row.App)?.let { AppCatalog.openDetails(this@SettingsActivity, it.entry); true } ?: false
            }
        }
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (com.longestpipe.tlp.morning.Morning.guard(this)) return
        refresh()
    }

    override fun onDestroy() {
        backupIo.shutdown()
        iconLoader.shutdownNow()
        super.onDestroy()
    }

    private fun refresh() {
        val rows = buildList {
            if (filter.isEmpty()) {
                // Reversible switch between the classic pipe and experiments.
                add(Row.Header("HOME SCREEN INTERFACE"))
                val current = InterfaceMode.get(this@SettingsActivity)
                InterfaceMode.choices(this@SettingsActivity).forEach { add(Row.Mode(it, it == current)) }
                // Tilt calibration tools for the landscape (issue #16): compare modes on the phone.
                val tctx = this@SettingsActivity
                val tm = com.longestpipe.tlp.sensors.TiltSettings.mode(tctx)
                add(Row.Action("TILT · ${tm.label} ▸") {
                    com.longestpipe.tlp.sensors.TiltSettings.setMode(tctx, tm.next()); refresh()
                })
                val diagOn = com.longestpipe.tlp.sensors.TiltSettings.diagnostic(tctx)
                add(Row.Action("TILT READOUT ON HOME · ${if (diagOn) "ON" else "OFF"}", highlight = diagOn) {
                    com.longestpipe.tlp.sensors.TiltSettings.setDiagnostic(tctx, !diagOn); refresh()
                })

                add(Row.Header("DAILY INSPIRATION · BROADCAST · MUSIC · ASSISTANT"))
                val ctx = this@SettingsActivity
                val noticesOn = com.longestpipe.tlp.notices.NoticeListener.allowed(ctx)
                add(Row.Action("NOTIFICATIONS AS BUBBLES ON HOME · ${if (noticesOn) "ON · READ THEM" else "OFF · SWITCH ON"}", highlight = noticesOn) {
                    startActivity(android.content.Intent(ctx, com.longestpipe.tlp.notices.NoticesActivity::class.java))
                })
                add(Row.Action(if (com.longestpipe.tlp.inspiration.Inspiration.folder(ctx) == null) "CHOOSE INSPIRATION FOLDER" else "INSPIRATION · TODAY / CHANGE FOLDER") {
                    startActivity(android.content.Intent(ctx, com.longestpipe.tlp.inspiration.InspirationActivity::class.java))
                })
                run {
                    val M = com.longestpipe.tlp.morning.Morning
                    fun hm(m: Int) = "%02d:%02d".format(m / 60, m % 60)
                    add(Row.Action("MORNING · ${hm(M.start(ctx))}–${hm(M.end(ctx))} · MOVEMENT, WATER, PAGES · CHANGE HOURS") {
                        android.app.TimePickerDialog(ctx, { _, h1, m1 ->
                            android.app.TimePickerDialog(ctx, { _, h2, m2 -> M.setWindow(ctx, h1 * 60 + m1, h2 * 60 + m2); refresh() },
                                M.end(ctx) / 60, M.end(ctx) % 60, true).apply { setTitle("Morning ends at") }.show()
                        }, M.start(ctx) / 60, M.start(ctx) % 60, true).apply { setTitle("Morning starts at") }.show()
                    })
                    val quiet = com.longestpipe.tlp.morning.Quiet.allowed(ctx)
                    add(Row.Action("HIDE NOTIFICATIONS IN THE MORNING (DO NOT DISTURB ACCESS) · ${if (quiet) "ON" else "OFF"}", highlight = quiet) {
                        android.app.AlertDialog.Builder(ctx, android.R.style.Theme_Material_Dialog_NoActionBar)
                            .setMessage("Until the pages are done, TLP turns on Do Not Disturb: calls and alarms still come through, everything else waits out of sight and appears when the morning is finished. Your own Do Not Disturb settings are put back exactly. Turn TLP on in the next screen.")
                            .setPositiveButton("Open Do Not Disturb access") { _, _ ->
                                try { startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) } catch (_: Exception) { }
                            }.setNegativeButton("Cancel", null).show()
                    })
                }
                val crash = TLPApp.crashFile(ctx)
                if (crash.isFile) add(Row.Action("LAST CRASH · " + crash.readLines().firstOrNull().orEmpty().substringAfter("· ").substringBefore(" ·") + " · TAP TO COPY", highlight = true) {
                    val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("TLP crash", crash.readText()))
                    android.widget.Toast.makeText(ctx, "COPIED · PASTE IT TO CLAUDE", android.widget.Toast.LENGTH_LONG).show()
                })
                add(Row.Action("SEND TO INBOX (FOR YOUR ASSISTANT) · " + (com.longestpipe.tlp.inbox.Inbox.folderName(ctx)?.uppercase() ?: "NO FOLDER YET")) {
                    startActivity(android.content.Intent(ctx, com.longestpipe.tlp.inbox.InboxActivity::class.java))
                })
                val usageOn = com.longestpipe.tlp.broadcast.Scrolling.usageAccess(ctx)
                add(Row.Action("COUNT ALL SCROLLING TIME (USAGE ACCESS) · ${if (usageOn) "ON" else "OFF"}", highlight = usageOn) {
                    android.app.AlertDialog.Builder(ctx, android.R.style.Theme_Material_Dialog_NoActionBar)
                        .setMessage("With Usage access, TLP counts today's minutes in scrolling apps however you opened them (recents, notifications), " +
                            "not just through Broadcast. It reads only how long, on the phone, and keeps nothing. Turn it on or off for TLP in the next screen.")
                        .setPositiveButton("Open Usage access") { _, _ ->
                            try { startActivity(android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (_: Exception) { }
                        }.setNegativeButton("Cancel", null).show()
                })
                add(Row.Action("SCROLLING APPS (HIDDEN FROM APPS) · MANAGE") {
                    val apps = com.longestpipe.tlp.apps.AppCatalog.load(ctx).distinctBy { it.component.packageName }
                    val checked = BooleanArray(apps.size) { com.longestpipe.tlp.broadcast.Scrolling.isScrolling(ctx, apps[it].component.packageName) }
                    android.app.AlertDialog.Builder(ctx, android.R.style.Theme_Material_Dialog_NoActionBar)
                        .setTitle("Scrolling apps")
                        .setMultiChoiceItems(apps.map { it.label }.toTypedArray(), checked) { _, i, on -> checked[i] = on }
                        .setPositiveButton("Save") { _, _ -> apps.forEachIndexed { i, e -> com.longestpipe.tlp.broadcast.Scrolling.mark(ctx, e.component.packageName, checked[i]) }; refresh() }
                        .setNegativeButton("Cancel", null).show()
                })
                add(Row.Action("BROADCAST TERMINAL" + (com.longestpipe.tlp.broadcast.BroadcastSession.minutesLeft(ctx)?.let { " · $it MIN LEFT" } ?: ""),
                    highlight = com.longestpipe.tlp.broadcast.BroadcastSession.active(ctx)) {
                    startActivity(com.longestpipe.tlp.broadcast.BroadcastActivity.intent(ctx, null))
                })
                fun roleRow(role: com.longestpipe.tlp.apps.AppRole, name: String) {
                    val l = com.longestpipe.tlp.apps.AppChoice.label(ctx, role)
                    add(Row.Action(if (l == null) "CHOOSE $name" else "$name · $l · CHANGE") {
                        com.longestpipe.tlp.apps.AppChoice.choose(ctx, role) { refresh() }
                    })
                }
                roleRow(com.longestpipe.tlp.apps.AppRole.BROADCAST, "BROADCAST APP")
                roleRow(com.longestpipe.tlp.apps.AppRole.MUSIC, "MUSIC PLAYER")
                roleRow(com.longestpipe.tlp.apps.AppRole.ASSISTANT, "ASSISTANT APP")

                // Backup: survives uninstalling (needed until updates install over the top).
                add(Row.Header("BACKUP"))
                add(Row.Action("BACK UP TO DOWNLOADS (NOTES, RECORDINGS, SESSIONS, HOME DATA)") {
                    runBackupJob("BACKING UP…") {
                        val (where, r) = com.longestpipe.tlp.backup.Backup.export(ctx)
                        "Backed up to\n$where\n\n${r.describe()}\n\nThis file stays if the app is uninstalled. Copy it to your PC to be extra safe."
                    }
                })
                val auto = com.longestpipe.tlp.backup.AutoBackup.lastAt(ctx)
                add(Row.Action("AUTOMATIC BACKUP · " + (if (auto == 0L) "NONE YET" else "LAST " +
                    java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.UK).format(java.util.Date(auto)).uppercase()) +
                    " · DOWNLOADS/TLP") {
                    android.widget.Toast.makeText(ctx, "TLP backs itself up to Downloads/TLP whenever something has changed. Uninstalling doesn't remove it.", android.widget.Toast.LENGTH_LONG).show()
                })
                add(Row.Action("RESTORE FROM A BACKUP…") { pickBackup.launch(arrayOf("application/zip", "application/octet-stream")) })
            }

        }
        count.text = "⚙ SETTINGS"
        adapter.submit(rows)
    }

    private fun onRowClick(row: Row) {
        val ok = when (row) {
            is Row.Header -> return
            is Row.Ess -> row.essential.open(this)
            is Row.App -> AppCatalog.launch(this, row.entry)
            is Row.Action -> { row.run(); true }
            is Row.Mode -> {
                if (!row.selected) {
                    InterfaceMode.set(this, row.mode)
                    Toast.makeText(this, "HOME SCREEN: ${row.mode.label}", Toast.LENGTH_SHORT).show()
                }
                finish() // the home screen reloads with the chosen interface
                true
            }
        }
        if (!ok) Toast.makeText(this, "UNAVAILABLE", Toast.LENGTH_SHORT).show()
    }

    private inner class RowAdapter : BaseAdapter() {
        private var rows: List<Row> = emptyList()

        fun submit(next: List<Row>) { rows = next; notifyDataSetChanged() }

        override fun getCount() = rows.size
        override fun getItem(position: Int): Row = rows[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getViewTypeCount() = 2
        override fun getItemViewType(position: Int) = if (rows[position] is Row.Header) 0 else 1
        override fun isEnabled(position: Int) = rows[position] !is Row.Header

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = rows[position]
            val ctx = this@SettingsActivity
            val tv = (convertView as? android.widget.TextView) ?: if (row is Row.Header) {
                Ui.text(ctx, "", 10f, Ui.DIM).apply {
                    setPadding(0, Ui.dp(ctx, 12f), 0, Ui.dp(ctx, 6f))
                }
            } else {
                Ui.button(ctx, "") {}.apply { isClickable = false; isFocusable = false }
            }
            tv.layoutParams = AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            tv.text = when (row) {
                is Row.Header -> row.text
                is Row.Ess -> row.essential.label
                is Row.App -> row.entry.label
                is Row.Mode -> (if (row.selected) "● " else "○ ") + row.mode.label
                is Row.Action -> row.label
            }
            if (row !is Row.Header) {
                // Real installed icon for apps; other rows line their text up with app labels.
                val size = Ui.dp(ctx, 28f)
                val gap = Ui.dp(ctx, 12f)
                val icon = (row as? Row.App)?.let { icons.get(iconKey(it.entry)) }?.mutate()?.apply { setBounds(0, 0, size, size) }
                tv.setCompoundDrawablesRelative(icon, null, null, null)
                tv.compoundDrawablePadding = gap
                val inset = Ui.dp(ctx, 4f)
                tv.setPaddingRelative(if (icon != null) inset else inset + size + gap, 0, inset, 0)
                val lit = (row is Row.Mode && row.selected) || (row is Row.Action && row.highlight)
                tv.setTextColor(if (lit) Ui.HIGHLIGHT else Ui.TEXT)
            }
            return tv
        }
    }
}
