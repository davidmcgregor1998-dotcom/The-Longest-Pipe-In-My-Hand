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

/** A Book of Prayers — Volume I (bundled from prayers/longest_pipe_prayers.json, PR #24). */
data class BookEntry(
    val id: String, val title: String, val author: String, val tradition: String, val kind: String,
    val themes: List<String>, val text: String, val textStatus: String, val sourceUrl: String,
    val favourite: Boolean, val visit: Boolean, val private: Boolean = false,
) { val hasText get() = text.isNotBlank() }

object PrayerBook {
    const val ASSET = "prayers/longest_pipe_prayers.json"
    @Volatile private var cache: List<BookEntry>? = null

    fun parse(json: String): List<BookEntry> {
        val arr = org.json.JSONObject(json).getJSONArray("entries")
        fun org.json.JSONObject.s(k: String) = if (isNull(k)) "" else optString(k, "")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val th = o.optJSONArray("themes")
            BookEntry(o.s("id"), o.s("title"), o.s("author"), o.s("tradition"), o.s("kind"),
                (0 until (th?.length() ?: 0)).map { th!!.getString(it) }, o.s("text").trim(), o.s("text_status"),
                o.s("source_url"), o.optBoolean("favourite"), o.optBoolean("eligible_for_visitation"))
        }
    }

    fun entries(c: Context): List<BookEntry> = cache ?: try {
        parse(c.assets.open(ASSET).bufferedReader().use { it.readText() }).also { cache = it }
    } catch (_: Exception) { emptyList() }

    @Volatile private var mine: Pair<Long, List<BookEntry>>? = null

    /**
     * The bundled book plus David's private sheet(s) from the prayer folder, merged by ID (his copy
     * wins, new IDs are added). Reads files: call off the main thread. Re-read at most once a minute.
     */
    fun all(c: Context): List<BookEntry> {
        val now = System.currentTimeMillis()
        val private = mine?.takeIf { now - it.first < 60_000 }?.second ?: run {
            // 1. the imported edition (whole book, replaces everything) 2. newest sheet in the prayer folder
            val list = imported(c).takeIf { it.exists() }?.let { f -> try { f.inputStream().use { PrayerSheet.parse(it) } } catch (_: Exception) { emptyList() } }
                ?.takeIf { it.isNotEmpty() }
                ?: Prayers.folder(c)?.let { tree -> PrayerSheet.files(c, tree).lastOrNull()?.let { PrayerSheet.read(c, it) } }
                ?: emptyList()
            mine = now to list; list
        }
        // His edition is the whole book: no sorting or merging with the bundled one.
        return private.ifEmpty { entries(c) }
    }

    /** David's imported edition, kept privately inside the app (never in the public repo). */
    fun imported(c: Context) = java.io.File(c.filesDir, "prayers/edition.xlsx")

    /** Copy a chosen .xlsx in as the whole book. Returns the number of entries, 0 if unreadable (old edition kept). */
    fun import(c: Context, uri: Uri): Int {
        val bytes = c.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return 0
        val n = PrayerSheet.parse(bytes.inputStream()).size
        if (n == 0) throw IllegalArgumentException("no sheet with ID and Prayer / text columns")
        val f = imported(c); f.parentFile?.mkdirs()
        val tmp = java.io.File(f.parentFile, "edition.tmp"); tmp.writeBytes(bytes)
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        forget(); return n
    }

    fun forget() { mine = null }

    fun merge(base: List<BookEntry>, private: List<BookEntry>): List<BookEntry> {
        if (private.isEmpty()) return base
        val byId = LinkedHashMap<String, BookEntry>(); base.forEach { byId[it.id] = it }
        for (p in private) {
            val b = byId[p.id]
            byId[p.id] = if (b == null) p else p.copy(
                title = p.title.ifBlank { b.title }, author = p.author.ifBlank { b.author },
                tradition = p.tradition.ifBlank { b.tradition }, kind = b.kind,
                themes = p.themes.ifEmpty { b.themes }, text = p.text.ifBlank { b.text },
                textStatus = p.textStatus.ifBlank { b.textStatus }, sourceUrl = p.sourceUrl.ifBlank { b.sourceUrl },
                visit = p.text.isNotBlank() || b.visit, private = p.text.isNotBlank() && p.text != b.text,
            )
        }
        return byId.values.toList()
    }

    /** Only entries with text ever appear on their own (display rule: only_auto_show_entries_with_text). */
    fun summonable(c: Context) = all(c).filter { it.hasText && it.visit }

    /** A different one each time: random, never the one shown last. */
    fun <T> pick(list: List<T>, last: Int, rnd: java.util.Random = java.util.Random()): Int {
        if (list.size <= 1) return 0
        var i = rnd.nextInt(list.size - 1); if (i >= last && last >= 0) i++
        return i
    }
}

/**
 * The Book of Prayers (bundled) and David's own prayer folder. The cross on the finial opens one
 * prayer straight away, a different one each time; ANOTHER draws again. A place to go to:
 * no streaks, no reminders.
 */
class PrayersActivity : ComponentActivity() {
    override fun onResume() { super.onResume(); com.longestpipe.tlp.morning.Morning.guard(this) }

    private val io = Executors.newSingleThreadExecutor()
    private lateinit var col: LinearLayout
    private lateinit var scroll: ScrollView
    private var items: List<Inspiration.Item> = emptyList()
    private var book: List<BookEntry> = emptyList()
    private var reading: Any? = null
    private var oneOnly = false

    private val pickBook = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            header("PRAYERS", "Importing…")
            io.execute {
                var why = ""
                val n = try { PrayerBook.import(this, uri) } catch (e: Throwable) { why = e.message ?: e.javaClass.simpleName; 0 }
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    Toast.makeText(this, if (n > 0) "PRAYER BOOK REPLACED · $n ENTRIES" else "COULDN'T READ THAT SPREADSHEET ($why) · OLD BOOK KEPT", Toast.LENGTH_LONG).show()
                    oneOnly = false; loadList()
                }
            }
        }
    }

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try { Prayers.setFolder(this, uri) } catch (_: SecurityException) {
                Toast.makeText(this, "COULD NOT KEEP ACCESS TO THAT FOLDER", Toast.LENGTH_LONG).show()
            }
            PrayerBook.forget(); oneOnly = false; loadList()
        }
    }

    private val backToList = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { showList() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (com.longestpipe.tlp.morning.Morning.guard(this)) return
        val pad = Ui.dp(this, 14f)
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        scroll = ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(col) }
        setContentView(scroll)
        onBackPressedDispatcher.addCallback(this, backToList)
        oneOnly = intent.getBooleanExtra(EXTRA_ONE, false)
        loadList()
    }

    override fun onDestroy() { io.shutdownNow(); super.onDestroy() }

    private fun loadList() {
        reading = null; backToList.isEnabled = false
        header("PRAYERS", "…")
        io.execute {
            val b = PrayerBook.all(this)
            val list = try { Prayers.list(this) } catch (_: Exception) { emptyList() }
            runOnUiThread { if (!isDestroyed) { book = b; items = list; if (oneOnly) openOne() else showList() } }
        }
    }

    /** One prayer: from the book's texts and his own text files together, never the last one shown. */
    private fun openOne() {
        val pool: List<Any> = book.filter { it.hasText && it.visit } + items.filter { it.kind == Inspiration.Kind.TEXT }
        if (pool.isEmpty()) { showList(); return }
        val prefs = getSharedPreferences("tlp.love", MODE_PRIVATE)
        val i = PrayerBook.pick(pool, prefs.getInt("prayer.last", -1))
        prefs.edit().putInt("prayer.last", i).apply()
        when (val x = pool[i]) { is BookEntry -> openEntry(x); is Inspiration.Item -> open(x) }
        backToList.isEnabled = false
    }

    private fun header(meta: String, title: String) {
        col.removeAllViews()
        col.addView(Ui.button(this, if (reading == null || oneOnly) "← RETURN" else "← ALL PRAYERS") {
            if (reading == null || oneOnly) finish() else showList()
        })
        col.addView(Ui.text(this, meta, 10f, Ui.DIM).apply { letterSpacing = 0.1f; setPadding(0, Ui.dp(context, 10f), 0, 0) })
        col.addView(Ui.text(this, title, 22f).apply { setPadding(0, 0, 0, Ui.dp(context, 10f)) })
    }

    private fun section(s: String) = col.addView(Ui.text(this, s, 10f, Ui.HIGHLIGHT).apply {
        letterSpacing = 0.12f; setPadding(0, Ui.dp(context, 18f), 0, Ui.dp(context, 4f))
    })

    private fun showList() {
        reading = null; backToList.isEnabled = false; oneOnly = false
        header("PRAYERS · ${book.size + items.size}", "Prayers")
        col.addView(Ui.button(this, "✝ A PRAYER, ANY PRAYER") { oneOnly = true; openOne() }.apply { setTextColor(Ui.HIGHLIGHT) })
        section("YOUR FOLDER")
        if (Prayers.folder(this) == null) {
            col.addView(body("Your own prayers — text files, PDFs or images in a folder on this phone. Read-only; nothing leaves the phone."))
            col.addView(Ui.button(this, "CHOOSE FOLDER") { pickFolder.launch(null) })
        } else {
            if (items.isEmpty()) col.addView(body("Nothing found in the folder (.txt .md .pdf .jpg .png .webp, two folders deep), or access was lost."))
            col.addView(Ui.text(this, "A prayer-book spreadsheet (.xlsx) here also works: the newest one becomes the whole book.", 11f, Ui.DIM))
            for (item in items) col.addView(Ui.button(this, item.name.substringBeforeLast('.')) { open(item) }.apply { textSize = 18f })
            col.addView(Ui.button(this, "CHANGE FOLDER") { pickFolder.launch(Prayers.folder(this)) }.apply { setTextColor(Ui.DIM) })
        }
        val own = PrayerBook.imported(this).exists()
        section(if (own) "YOUR PRAYER BOOK · ${book.size}" else "A BOOK OF PRAYERS · VOLUME I")
        col.addView(Ui.button(this, if (own) "IMPORT A NEWER EDITION (.XLSX)" else "IMPORT YOUR PRAYER BOOK (.XLSX)") {
            pickBook.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream", "*/*"))
        }.apply { setTextColor(Ui.DIM) })
        for (e in book) {
            col.addView(Ui.button(this, if (e.hasText) e.title else "${e.title}  ↗") { openEntry(e) }.apply {
                textSize = 17f; if (!e.hasText) setTextColor(Ui.DIM)
            })
            col.addView(Ui.text(this, listOf(e.author, e.tradition).filter { it.isNotBlank() }.joinToString(" · "), 11f, Ui.DIM).apply {
                setPadding(0, 0, 0, Ui.dp(context, 8f))
            })
        }
        scroll.scrollTo(0, 0)
    }

    private fun openEntry(e: BookEntry) {
        reading = e; backToList.isEnabled = !oneOnly
        header((listOf(e.tradition, e.kind) + (if (e.private) listOf("your copy") else emptyList())).filter { it.isNotBlank() }.joinToString(" · ").uppercase(), e.title)
        scroll.scrollTo(0, 0)
        if (e.author.isNotBlank()) col.addView(Ui.text(this, e.author, 13f, Ui.DIM).apply { setPadding(0, 0, 0, Ui.dp(context, 14f)) })
        if (e.hasText) {
            col.addView(TextView(this).apply {
                text = e.text
                setTextColor(Ui.TEXT); typeface = Typeface.create("serif", Typeface.NORMAL)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f); setLineSpacing(0f, 1.45f)
                setTextIsSelectable(true)
            })
        } else {
            col.addView(body("Not reproduced here — it's someone's protected work. Read or hear it at the source."))
        }
        // say what this text is: KJV, a fresh rendering, an excerpt…
        if (e.textStatus.isNotBlank()) col.addView(Ui.text(this, e.textStatus, 11f, Ui.DIM).apply {
            setPadding(0, Ui.dp(context, 14f), 0, 0); setTypeface(typeface, Typeface.ITALIC)
        })
        if (e.sourceUrl.startsWith("http")) col.addView(Ui.button(this, if (e.hasText) "SOURCE ↗" else "READ IT AT THE SOURCE ↗") {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.sourceUrl))) } catch (_: ActivityNotFoundException) { }
        }.apply { setTextColor(if (e.hasText) Ui.DIM else Ui.HIGHLIGHT) })
        footer()
    }

    private fun footer() {
        if (!oneOnly) return
        col.addView(Ui.button(this, "ANOTHER") { openOne() }.apply { setTextColor(Ui.HIGHLIGHT); setPadding(0, Ui.dp(context, 22f), 0, 0) })
        col.addView(Ui.button(this, "THE WHOLE BOOK") { showList() }.apply { setTextColor(Ui.DIM) })
    }

    private fun open(item: Inspiration.Item) {
        reading = item; backToList.isEnabled = !oneOnly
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
                    footer()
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
