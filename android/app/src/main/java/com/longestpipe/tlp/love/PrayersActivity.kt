package com.longestpipe.tlp.love

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.longestpipe.tlp.Ui
import com.longestpipe.tlp.inspiration.Inspiration
import java.util.concurrent.Executors

/** David's prayer folder: one folder chosen with the system picker, read-only, separate from inspiration. */
object Prayers {
    private const val PREFS = "tlp.love"

    fun folder(c: Context): Uri? = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("prayers.folder", null)?.let(Uri::parse)

    fun setFolder(c: Context, tree: Uri) {
        c.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        folder(c)?.takeIf { it != tree && it != Inspiration.folder(c) }?.let {
            try { c.contentResolver.releasePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) { }
        }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("prayers.folder", tree.toString()).apply()
    }

    fun list(c: Context): List<Inspiration.Item> = folder(c)?.let { Inspiration.listTree(c, it) } ?: emptyList()
}

/**
 * Lists the prayer folder (texts, PDFs, images) and opens one full screen for reading. No hourly
 * rotation, no wallet: this is a place to go to, not something that comes to you.
 */
class PrayersActivity : ComponentActivity() {
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var col: LinearLayout
    private lateinit var scroll: ScrollView
    private var items: List<Inspiration.Item> = emptyList()
    private var reading: Inspiration.Item? = null

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try { Prayers.setFolder(this, uri) } catch (_: SecurityException) {
                Toast.makeText(this, "COULD NOT KEEP ACCESS TO THAT FOLDER", Toast.LENGTH_LONG).show()
            }
            loadList()
        }
    }

    private val backToList = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { showList() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = Ui.dp(this, 14f)
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        scroll = ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(col) }
        setContentView(scroll)
        onBackPressedDispatcher.addCallback(this, backToList)
        oneOnly = intent.getBooleanExtra(EXTRA_ONE, false)
        loadList()
    }

    /** From the cross on the finial: straight into one prayer (rotating), back goes home. */
    private var oneOnly = false

    private fun openOne() {
        val pick = items.filter { it.kind == Inspiration.Kind.TEXT }.ifEmpty { items }
        if (pick.isEmpty()) { fallback(); return }
        open(pick[Math.floorMod(System.currentTimeMillis() / 60_000L, pick.size.toLong()).toInt()])
        backToList.isEnabled = false // back from a single prayer goes straight home
    }

    /** No prayer folder yet: a short public-domain prayer, and the way to add his own. */
    private fun fallback() {
        reading = null
        header("A PRAYER", "")
        val f = com.longestpipe.tlp.broadcast.BroadcastActivity.FALLBACK
        col.addView(TextView(this).apply {
            text = f[Math.floorMod(System.currentTimeMillis() / 60_000L, f.size.toLong()).toInt()]
            setTextColor(Ui.TEXT); typeface = Typeface.create("serif", Typeface.NORMAL)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f); setLineSpacing(0f, 1.45f)
        })
        col.addView(Ui.button(this, if (Prayers.folder(this) == null) "CHOOSE YOUR PRAYER FOLDER" else "ALL PRAYERS") {
            oneOnly = false; if (Prayers.folder(this) == null) pickFolder.launch(null) else showList()
        }.apply { setTextColor(Ui.DIM); setPadding(0, Ui.dp(context, 18f), 0, 0) })
    }

    override fun onDestroy() { io.shutdownNow(); super.onDestroy() }

    private fun header(meta: String, title: String) {
        col.removeAllViews()
        col.addView(Ui.button(this, if (reading == null || oneOnly) "← RETURN" else "← ALL PRAYERS") {
            if (reading == null || oneOnly) finish() else showList()
        })
        col.addView(Ui.text(this, meta, 10f, Ui.DIM).apply { letterSpacing = 0.1f; setPadding(0, Ui.dp(context, 10f), 0, 0) })
        col.addView(Ui.text(this, title, 22f).apply { setPadding(0, 0, 0, Ui.dp(context, 10f)) })
    }

    private fun loadList() {
        reading = null; backToList.isEnabled = false
        if (Prayers.folder(this) == null) {
            if (oneOnly) { fallback(); return }
            header("PRAYERS", "Choose your prayer folder")
            col.addView(body("Pick a folder on this phone holding your prayers: text files (.txt, .md), PDFs or images. " +
                "Only that folder is readable by the app, read-only; nothing leaves the phone. It's separate from the inspiration folder."))
            col.addView(Ui.button(this, "CHOOSE FOLDER") { pickFolder.launch(null) }.apply { setTextColor(Ui.HIGHLIGHT) })
            return
        }
        header("PRAYERS", "…")
        io.execute {
            val list = Prayers.list(this)
            runOnUiThread { if (!isDestroyed) { items = list; if (oneOnly) openOne() else showList() } }
        }
    }

    private fun showList() {
        reading = null; backToList.isEnabled = false
        header("PRAYERS · ${items.size}", "Prayers")
        if (items.isEmpty()) {
            col.addView(body("Nothing here yet. The folder is empty, has no .txt .md .pdf .jpg .png .webp files (up to two folders deep), or access was lost."))
        }
        for (item in items) {
            col.addView(Ui.button(this, item.name.substringBeforeLast('.')) { open(item) }.apply { textSize = 18f })
        }
        col.addView(Ui.button(this, "CHANGE FOLDER") { pickFolder.launch(Prayers.folder(this)) }.apply {
            setTextColor(Ui.DIM); setPadding(0, Ui.dp(context, 16f), 0, 0)
        })
        scroll.scrollTo(0, 0)
    }

    private fun open(item: Inspiration.Item) {
        reading = item; backToList.isEnabled = true
        header(item.kind.name, item.name.substringAfterLast('/').substringBeforeLast('.'))
        scroll.scrollTo(0, 0)
        when (item.kind) {
            Inspiration.Kind.TEXT -> io.execute {
                val text = try { Inspiration.readText(this, item.uri) } catch (_: Exception) { "" }
                runOnUiThread {
                    if (isDestroyed || reading != item) return@runOnUiThread
                    col.addView(TextView(this).apply {
                        this.text = text.ifBlank { "(empty)" }
                        setTextColor(Ui.TEXT); typeface = Typeface.create("serif", Typeface.NORMAL)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f); setLineSpacing(0f, 1.45f)
                        setTextIsSelectable(true)
                    })
                }
            }
            Inspiration.Kind.IMAGE -> {
                val dm = resources.displayMetrics
                io.execute {
                    val bmp = Inspiration.decodeImage(this, item.uri, maxOf(dm.widthPixels, dm.heightPixels))
                    runOnUiThread {
                        if (isDestroyed || reading != item) return@runOnUiThread
                        if (bmp == null) col.addView(body("This image couldn't be opened."))
                        else col.addView(ImageView(this).apply { setImageBitmap(bmp); adjustViewBounds = true; contentDescription = item.name })
                    }
                }
            }
            Inspiration.Kind.PDF -> {
                col.addView(Ui.button(this, "OPEN IN PDF VIEWER") { external(item) }.apply { setTextColor(Ui.HIGHLIGHT) })
                val width = resources.displayMetrics.widthPixels
                io.execute {
                    val pages = Inspiration.pdfPageCount(this, item.uri)
                    for (i in 0 until minOf(pages, 40)) {
                        val bmp = Inspiration.renderPdfPage(this, item.uri, i, width) ?: break
                        runOnUiThread {
                            if (!isDestroyed && reading == item) col.addView(ImageView(this).apply {
                                setImageBitmap(bmp); adjustViewBounds = true; setPadding(0, 0, 0, Ui.dp(context, 6f))
                            })
                        }
                    }
                    if (pages == 0) runOnUiThread { if (!isDestroyed && reading == item) col.addView(body("This PDF couldn't be shown here.")) }
                }
            }
        }
    }

    private fun external(item: Inspiration.Item) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(item.uri, item.mime.ifBlank { "application/pdf" })
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "NO PDF VIEWER INSTALLED", Toast.LENGTH_SHORT).show()
        }
    }

    private fun body(s: String) = Ui.text(this, s, 15f).apply { setLineSpacing(0f, 1.3f) }

    companion object { const val EXTRA_ONE = "one" }
}
