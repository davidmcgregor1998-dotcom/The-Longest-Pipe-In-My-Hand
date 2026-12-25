package com.longestpipe.tlp.inspiration

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Typeface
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
import java.util.concurrent.Executors

/**
 * Opens today's inspiration item in full: an image fitted to the screen, the
 * complete text of a poem or note, or every page of a PDF (plus the system
 * viewer). Previous and Next follow the shuffled order. CHANGE FOLDER picks
 * a different archive. Nothing is required: Back just returns home.
 */
class InspirationActivity : ComponentActivity() {
    override fun onResume() { super.onResume(); com.longestpipe.tlp.morning.Morning.guard(this) }


    @Volatile private var current: Inspiration.Today? = null
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var meta: TextView
    private lateinit var title: TextView
    private lateinit var content: LinearLayout
    private lateinit var actions: LinearLayout

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                Inspiration.setFolder(this, uri)
            } catch (e: SecurityException) {
                Toast.makeText(this, "COULD NOT KEEP ACCESS TO THAT FOLDER", Toast.LENGTH_LONG).show()
            }
            load()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (com.longestpipe.tlp.morning.Morning.guard(this)) return
        val pad = Ui.dp(this, 12f)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Ui.BLACK)
        }
        col.addView(Ui.button(this, "← RETURN") { finish() })
        meta = Ui.text(this, "", 10f, Ui.DIM).apply { letterSpacing = 0.1f }
        title = Ui.text(this, "", 20f).apply { setPadding(0, Ui.dp(context, 4f), 0, Ui.dp(context, 10f)) }
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        actions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, pad, 0, 0) }
        listOf(meta, title, content, actions).forEach(col::addView)
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(col) })
        load()
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    private fun load(direction: Int = 0) {
        val from = current
        current = null
        content.removeAllViews(); actions.removeAllViews()
        if (Inspiration.folder(this) == null) {
            meta.text = "DAILY INSPIRATION"
            title.text = "Choose a folder"
            content.addView(body("Pick a folder on this phone with images, poems or notes (.txt, .md) and reading lists (.pdf). " +
                "The wallet steps through the folder, one item a minute, in a shuffled order that shows everything once before repeating. Only that folder is readable by the app; nothing leaves the phone."))
            actions.addView(Ui.button(this, "CHOOSE FOLDER") { pickFolder.launch(null) }.apply { setTextColor(Ui.HIGHLIGHT) })
            return
        }
        meta.text = "LOADING…"
        title.text = ""
        io.execute {
            val t = if (from == null || direction == 0) Inspiration.today(this)
                    else Inspiration.browse(this, from, direction)
            runOnUiThread { if (!isDestroyed) show(t) }
        }
    }

    private fun show(t: Inspiration.Today?) {
        content.removeAllViews(); actions.removeAllViews()
        if (t == null) {
            meta.text = "DAILY INSPIRATION"
            title.text = "Nothing to show"
            content.addView(body("The folder is empty, has no supported files, or access to it was lost. Supported: .jpg .png .webp .txt .md .pdf (up to two folders deep)."))
            actions.addView(Ui.button(this, "CHANGE FOLDER") { pickFolder.launch(null) }.apply { setTextColor(Ui.HIGHLIGHT) })
            return
        }
        current = t
        meta.text = "THIS MINUTE · ${t.index + 1} OF ${t.count}"
        title.text = t.item.name.substringAfterLast('/').substringBeforeLast('.')
        when (t.item.kind) {
            Inspiration.Kind.IMAGE -> showImage(t)
            Inspiration.Kind.TEXT -> showText(t)
            Inspiration.Kind.PDF -> showPdf(t)
        }
        if (t.count > 1) {
            actions.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                fun add(label: String, step: Int) {
                    val button = Ui.button(context, label) { load(step) }
                    addView(button, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                }
                add("← PREVIOUS", -1)
                add("NEXT →", 1)
            })
        }
        // 23 Dec: kept away from PREVIOUS / NEXT (it was always being hit by accident), small, and it asks first
        // 25 Dec: only the words are tappable; the gap above is a margin, not part of the button
        actions.addView(Ui.text(this, "change folder…", 11f, Ui.DIM).apply {
            setPadding(Ui.dp(context, 6f), Ui.dp(context, 6f), Ui.dp(context, 6f), Ui.dp(context, 6f))
            isClickable = true
            setOnClickListener {
                android.app.AlertDialog.Builder(this@InspirationActivity, android.R.style.Theme_Material_Dialog_NoActionBar)
                    .setMessage("Choose a different folder for the wallet?")
                    .setPositiveButton("Choose folder") { _, _ -> pickFolder.launch(Inspiration.folder(this@InspirationActivity)) }
                    .setNegativeButton("Cancel", null).show()
            }
        }, android.widget.LinearLayout.LayoutParams(-2, -2).apply {
            gravity = android.view.Gravity.END
            topMargin = Ui.dp(this@InspirationActivity, 72f); bottomMargin = Ui.dp(this@InspirationActivity, 12f)
        })
    }

    private fun showImage(t: Inspiration.Today) {
        val dm = resources.displayMetrics
        io.execute {
            val bmp = Inspiration.decodeImage(this, t.item.uri, maxOf(dm.widthPixels, dm.heightPixels))
            runOnUiThread {
                if (isDestroyed || current !== t) return@runOnUiThread
                if (bmp == null) { content.addView(body("This image couldn't be opened.")); return@runOnUiThread }
                content.addView(ImageView(this).apply {
                    setImageBitmap(bmp)
                    adjustViewBounds = true
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    contentDescription = t.item.name
                    setOnClickListener { viewer(t.item.name) { Inspiration.decodeImage(this@InspirationActivity, t.item.uri, 3072) } }
                })
                content.addView(Ui.text(this, "TAP TO LOOK CLOSER · PINCH · TWIST TO ROTATE", 10f, Ui.DIM).apply {
                    letterSpacing = 0.1f; setPadding(0, Ui.dp(context, 6f), 0, 0)
                })
            }
        }
    }

    private fun showText(t: Inspiration.Today) {
        io.execute {
            val text = try { Inspiration.readText(this, t.item.uri) } catch (_: Exception) { "" }
            runOnUiThread {
                if (isDestroyed || current !== t) return@runOnUiThread
                content.addView(TextView(this).apply {
                    this.text = text.ifBlank { "(empty)" }
                    setTextColor(Ui.TEXT)
                    typeface = Typeface.create("serif", Typeface.NORMAL)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                    setLineSpacing(0f, 1.35f)
                    setTextIsSelectable(true)
                })
            }
        }
    }

    private fun showPdf(t: Inspiration.Today) {
        actions.addView(Ui.button(this, "OPEN IN PDF VIEWER") { openExternally(t) }.apply { setTextColor(Ui.HIGHLIGHT) })
        val width = resources.displayMetrics.widthPixels
        io.execute {
            val pages = Inspiration.pdfPageCount(this, t.item.uri)
            for (i in 0 until minOf(pages, 40)) {
                if (current !== t || Thread.currentThread().isInterrupted) break
                val bmp = Inspiration.renderPdfPage(this, t.item.uri, i, width) ?: break
                runOnUiThread {
                    if (!isDestroyed && current === t) content.addView(ImageView(this).apply {
                        setImageBitmap(bmp); adjustViewBounds = true
                        setPadding(0, 0, 0, Ui.dp(context, 6f))
                        setOnClickListener { viewer("Page ${i + 1}") { Inspiration.renderPdfPage(this@InspirationActivity, t.item.uri, i, minOf(width * 3, 3000)) } }
                    })
                }
            }
            if (pages > 40) runOnUiThread { if (!isDestroyed && current === t) content.addView(body("First 40 of $pages pages · open in the PDF viewer for the rest.")) }
            if (pages == 0) runOnUiThread { if (!isDestroyed && current === t) content.addView(body("This PDF couldn't be rendered here.")) }
        }
    }

    private fun openExternally(t: Inspiration.Today) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(t.item.uri, t.item.mime.ifBlank { "application/pdf" })
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "NO PDF VIEWER INSTALLED", Toast.LENGTH_SHORT).show()
        }
    }

    /** Full-screen close look: pinch, drag, twist, double-tap; ↻ turns a quarter. Loads a sharper copy. */
    private fun viewer(name: String, load: () -> android.graphics.Bitmap?) {
        val zoom = ZoomView(this).apply { setBackgroundColor(android.graphics.Color.BLACK) }
        val d = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val p = Ui.dp(context, 10f); setPadding(p, p / 2, p, p / 2)
            setBackgroundColor(0xB3000000.toInt())
            fun b(label: String, act: () -> Unit) = Ui.button(context, label, act).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            addView(b("← CLOSE") { d.dismiss() })
            addView(b("↻ 90°") { zoom.rotate90() }.apply { setTextColor(Ui.HIGHLIGHT) })
            addView(b("RESET") { zoom.reset() })
        }
        val frame = android.widget.FrameLayout(this).apply {
            addView(zoom, android.widget.FrameLayout.LayoutParams(-1, -1))
            addView(bar, android.widget.FrameLayout.LayoutParams(-1, -2, android.view.Gravity.TOP))
        }
        zoom.contentDescription = name
        d.setContentView(frame)
        d.show()
        io.execute {
            val bmp = try { load() } catch (_: OutOfMemoryError) { null }
            runOnUiThread {
                if (isDestroyed || !d.isShowing) return@runOnUiThread
                if (bmp == null) { Toast.makeText(this, "COULDN'T OPEN IT LARGER", Toast.LENGTH_SHORT).show(); d.dismiss() }
                else zoom.bitmap = bmp
            }
        }
    }

    private fun body(s: String) = Ui.text(this, s, 15f).apply { setLineSpacing(0f, 1.3f) }
}
