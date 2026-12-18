package com.longestpipe.tlp.inbox

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.longestpipe.tlp.Ui
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * SEND TO INBOX: look at what is about to leave TLP, confirm, and it is copied (never moved) into
 * the inbox folder that David's sync app uploads. Copied ≠ uploaded: TLP can't see Drive and
 * never says it can. Not exported: other apps reach it only through ShareReceiverActivity.
 */
class InboxActivity : ComponentActivity() {
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var col: LinearLayout
    private val pending = ArrayList<Inbox.Item>()
    private val shas = HashMap<Inbox.Item, String>()
    private var busy: java.util.concurrent.Future<*>? = null

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) try { Inbox.setFolder(this, uri) } catch (_: SecurityException) {
            Toast.makeText(this, "COULDN'T KEEP ACCESS TO THAT FOLDER", Toast.LENGTH_LONG).show()
        }
        render()
    }
    private val pickFiles = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        add(uris.mapNotNull { Inbox.fromUri(this, it, "picked") })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (com.longestpipe.tlp.morning.Morning.guard(this)) return
        val pad = Ui.dp(this, 12f)
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(col) })
        if (savedInstanceState == null) take(intent) else render()
    }

    override fun onResume() { super.onResume(); com.longestpipe.tlp.morning.Morning.guard(this) }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); take(intent) }

    override fun onDestroy() { io.shutdownNow(); super.onDestroy() }

    /** Items handed in by TLP itself (own files, a note) or forwarded by ShareReceiverActivity. */
    private fun take(i: Intent) {
        val items = ArrayList<Inbox.Item>()
        val from = i.getStringExtra(EXTRA_FROM) ?: "tlp"
        i.getStringArrayExtra(EXTRA_FILES)?.forEach { path -> Inbox.fromOwnFile(this, File(path), from)?.let(items::add) }
        val text = i.getStringExtra(EXTRA_TEXT)
        if (text != null) items += Inbox.fromText(i.getStringExtra(EXTRA_TEXT_NAME) ?: "note.txt", text, "note")
        @Suppress("DEPRECATION")
        i.getParcelableArrayListExtra<Uri>(EXTRA_URIS)?.forEach { u -> Inbox.fromUri(this, u, "shared")?.let(items::add) }
        i.getStringExtra(EXTRA_SHARED_TEXT)?.let { items += Inbox.fromText("shared text " + stamp() + ".txt", it, "shared") }
        add(items)
    }

    private fun add(items: List<Inbox.Item>) {
        pending += items.filter { n -> pending.none { it.uri == n.uri && it.file == n.file && it.text == n.text } }
        render()
        // fingerprints in the background, to notice things already sent
        val todo = items.filter { it !in shas }
        if (todo.isNotEmpty()) io.execute {
            for (it in todo) shas[it] = Inbox.sha(this, it)
            runOnUiThread { if (!isDestroyed && busy == null) render() }
        }
    }

    private fun stamp() = SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.UK).format(Date())

    private fun render() {
        col.removeAllViews()
        col.addView(Ui.button(this, "← RETURN") { finish() })
        col.addView(Ui.text(this, "SEND TO INBOX", 22f).apply { setPadding(0, Ui.dp(context, 6f), 0, Ui.dp(context, 2f)) })
        val ok = Inbox.usable(this)
        val folder = Inbox.folderName(this)
        col.addView(Ui.text(this, when {
            ok -> "Inbox folder: $folder · your sync app uploads it, TLP only copies into it."
            Inbox.folder(this) != null -> "TLP lost access to the inbox folder. Choose it again."
            else -> "Choose the folder your sync app uploads (e.g. Documents/TLP Share — make it in the picker)."
        }, 12f, if (ok) Ui.DIM else Ui.HIGHLIGHT).apply { setLineSpacing(0f, 1.2f) })
        col.addView(Ui.button(this, if (ok) "CHANGE FOLDER" else "CHOOSE INBOX FOLDER") { pickFolder.launch(Inbox.folder(this)) }
            .apply { setTextColor(if (ok) Ui.DIM else Ui.HIGHLIGHT); textSize = 13f })

        // what is about to leave
        col.addView(Ui.text(this, if (pending.isEmpty()) "NOTHING CHOSEN" else "ABOUT TO COPY · ${pending.size}", 10f, Ui.HIGHLIGHT)
            .apply { letterSpacing = 0.1f; setPadding(0, Ui.dp(context, 14f), 0, Ui.dp(context, 4f)) })
        val history = Inbox.history(this)
        for (item in pending.toList()) {
            val prior = if (folder != null) InboxRules.sentBefore(history, shas[item].orEmpty(), folder) else null
            val notes = listOfNotNull(item.kind, InboxRules.size(item.size),
                prior?.let { "already sent " + SimpleDateFormat("d MMM", Locale.UK).format(Date(it.time)) },
                if (item.size > InboxRules.SYNC_FREE_LIMIT) "over 10 MB: free Autosync won't upload it" else null)
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            line.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(Ui.text(context, item.name, 15f))
                addView(Ui.text(context, notes.joinToString(" · "), 11f, if (prior != null) Ui.HIGHLIGHT else Ui.DIM))
            }, LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(Ui.button(this, "✕") { pending.remove(item); render() }.apply { setTextColor(Ui.DIM) })
            col.addView(line)
        }
        val adds = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        adds.addView(Ui.button(this, "+ FILES") { pickFiles.launch(arrayOf("*/*")) }.apply { textSize = 13f }, LinearLayout.LayoutParams(0, -2, 1f))
        adds.addView(Ui.button(this, "+ ALL NOTES") { addAllNotes() }.apply { textSize = 13f }, LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(adds)

        if (pending.isNotEmpty()) {
            col.addView(Ui.button(this, "COPY ${pending.size} TO INBOX →") { confirm() }.apply {
                textSize = 17f; setTextColor(if (ok) Ui.HIGHLIGHT else Ui.DIM); setPadding(0, Ui.dp(context, 10f), 0, 0)
            })
            col.addView(Ui.button(this, "SHARE ANOTHER WAY…") { shareSheet() }.apply { textSize = 12f; setTextColor(Ui.DIM) })
        }

        // what has been copied (this phone only)
        col.addView(Ui.text(this, "COPIED TO INBOX", 10f, Ui.DIM).apply { letterSpacing = 0.1f; setPadding(0, Ui.dp(context, 18f), 0, Ui.dp(context, 2f)) })
        col.addView(Ui.text(this, "Copied means in the folder on this phone. Uploaded is up to your sync app: check TLP Share in Drive.", 11f, Ui.DIM)
            .apply { setLineSpacing(0f, 1.2f) })
        val f = SimpleDateFormat("d MMM HH:mm", Locale.UK)
        history.takeLast(20).asReversed().forEach { r ->
            col.addView(Ui.text(this, "✓ ${r.name} · ${InboxRules.size(r.size)} · ${f.format(Date(r.time))}", 12f, Ui.DIM).apply { setPadding(0, Ui.dp(context, 3f), 0, 0) })
        }
        if (history.isEmpty()) col.addView(Ui.text(this, "nothing yet", 12f, Ui.DIM))
        if (Inbox.folder(this) != null) col.addView(Ui.button(this, "FORGET INBOX FOLDER") {
            Inbox.forget(this); Toast.makeText(this, "TLP NO LONGER HAS ACCESS TO THAT FOLDER", Toast.LENGTH_SHORT).show(); render()
        }.apply { textSize = 11f; setTextColor(Ui.DIM); setPadding(0, Ui.dp(context, 14f), 0, 0) })
    }

    private fun addAllNotes() {
        val entries = try { com.longestpipe.tlp.capture.CaptureStorage.notes(this).entries() } catch (_: Exception) { emptyList() }
        if (entries.isEmpty()) { Toast.makeText(this, "NO NOTES YET", Toast.LENGTH_SHORT).show(); return }
        val text = entries.asReversed().joinToString("\n\n") { "## ${it.stamp}\n\n${it.text}" } + "\n"
        add(listOf(Inbox.fromText("notes " + stamp() + ".txt", text, "notes")))
    }

    private fun confirm() {
        if (!Inbox.usable(this)) { pickFolder.launch(Inbox.folder(this)); return }
        val n = pending.size
        android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_NoActionBar)
            .setTitle("Copy $n to ${Inbox.folderName(this)}?")
            .setMessage(pending.joinToString("\n") { "• " + it.name } +
                "\n\nCopies only: the originals stay where they are. Anything in that folder will be uploaded by your sync app.")
            .setPositiveButton("Copy") { _, _ -> copy() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun copy() {
        val items = pending.toList()
        col.removeAllViews()
        val status = Ui.text(this, "COPYING…", 16f)
        col.addView(status)
        col.addView(Ui.button(this, "CANCEL") { busy?.cancel(true) }.apply { setTextColor(Ui.DIM) })
        busy = io.submit {
            val res = Inbox.copyAll(this, items) { i -> runOnUiThread { status.text = "COPYING ${i + 1} OF ${items.size}…" } }
            runOnUiThread {
                busy = null
                if (isDestroyed) return@runOnUiThread
                val done = res.filter { it.savedAs != null }
                pending.removeAll(done.map { it.item }.toSet())
                render()
                val failed = res.filter { it.error != null }
                val msg = buildString {
                    append("${done.size} copied to inbox")
                    if (failed.isNotEmpty()) append("\n\nNot copied:\n" + failed.joinToString("\n") { "• ${it.item.name}: ${it.error}" })
                    append("\n\nUploaded or not is up to your sync app; check the folder in Drive.")
                }
                android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_NoActionBar)
                    .setMessage(msg).setPositiveButton("OK", null).show()
            }
        }
    }

    /** Fallback when there's no sync app: Android's own share sheet, with the same items. */
    private fun shareSheet() {
        val uris = ArrayList<Uri>()
        val texts = ArrayList<String>()
        for (i in pending) when {
            i.uri != null -> uris += i.uri
            i.file != null -> uris += androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", i.file)
            i.text != null -> texts += i.text
        }
        val send = if (uris.size == 1 && texts.isEmpty()) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else if (uris.isEmpty()) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, texts.joinToString("\n\n"))
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        if (texts.isNotEmpty() && uris.isNotEmpty()) send.putExtra(Intent.EXTRA_TEXT, texts.joinToString("\n\n"))
        send.type = if (uris.isEmpty()) "text/plain" else "*/*"
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (uris.isNotEmpty()) send.clipData = android.content.ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
        try { startActivity(Intent.createChooser(send, "Share")) } catch (_: Exception) { Toast.makeText(this, "NOTHING TO SHARE WITH", Toast.LENGTH_SHORT).show() }
    }

    companion object {
        const val EXTRA_FILES = "files"
        const val EXTRA_FROM = "from"
        const val EXTRA_TEXT = "text"
        const val EXTRA_TEXT_NAME = "textName"
        const val EXTRA_URIS = "uris"
        const val EXTRA_SHARED_TEXT = "sharedText"
    }
}
