package com.longestpipe.tlp.inspiration

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

/**
 * The private archive behind the home wallet: one folder chosen by David with
 * the system picker (read access to that folder only, nothing else on the phone).
 * Items: images, text/Markdown (poems, notes) and PDFs (reading lists).
 * Nothing leaves the phone.
 */
object Inspiration {
    private const val TAG = "TLP/Inspiration"
    private const val PREFS = "tlp.inspiration"
    private const val MAX_ITEMS = 20000
    private const val MAX_DEPTH = 8

    enum class Kind { IMAGE, TEXT, PDF }

    data class Item(val uri: Uri, val name: String, val kind: Kind, val mime: String)

    /** The item for the current period (one local hour). [date] is the period key, e.g. 2026-12-14T16. */
    data class Today(val item: Item, val index: Int, val count: Int, val date: String, val position: Long)

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun folder(c: Context): Uri? = prefs(c).getString("folder", null)?.let(Uri::parse)

    fun setFolder(c: Context, tree: Uri) {
        forgetListing()
        c.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Release the previous folder's access so only one is ever held (unless the prayer folder uses it too).
        folder(c)?.takeIf { it != tree && it != com.longestpipe.tlp.love.Prayers.folder(c) }?.let {
            try { c.contentResolver.releasePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) { }
        }
        prefs(c).edit().putString("folder", tree.toString()).putInt("skips", 0).apply()
        clearPreviews(c)
    }

    private fun salt(c: Context): String {
        val p = prefs(c)
        return p.getString("salt", null) ?: UUID.randomUUID().toString().also { p.edit().putString("salt", it).apply() }
    }

    /** Rotation period: one minute (David, 15 Dec). The period key names the minute. */
    fun todayString(): String = "m" + minuteNow()
    fun minuteNow(): Long = System.currentTimeMillis() / 60_000L
    /** The manual offset expires at local midnight. Keep the old preference keys for upgrades. */
    private fun dayString(): String = SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(Date())

    // The folder listing is cached for a few minutes: walking the folder every minute is wasteful.
    // The current time round's random order is cached with it, so a big archive isn't re-shuffled every minute.
    private class Listing(val at: Long, val items: List<Item>, val salt: String) {
        @Volatile var round: Pair<Long, IntArray>? = null
        fun order(cycle: Long): IntArray = round?.takeIf { it.first == cycle }?.second
            ?: DailyPick.shuffle(items.size, salt, cycle).also { round = cycle to it }
    }
    @Volatile private var cached: Listing? = null
    private fun listCached(c: Context): Listing {
        val now = System.currentTimeMillis()
        val salt = salt(c)
        cached?.let { if (now - it.at < 10 * 60_000L && it.salt == salt) return it }
        val items = list(c)
        return Listing(now, items, salt).also { cached = it }
    }
    fun forgetListing() { cached = null }

    private fun skips(c: Context, date: String): Int {
        val p = prefs(c)
        if (p.getString("skipsDate", null) != date) {
            p.edit().putString("skipsDate", date).putInt("skips", 0).apply()
            return 0
        }
        return p.getInt("skips", 0)
    }

    /** Move from the open item, even if a minute rolled over while reading a poem. */
    fun browse(c: Context, current: Today, direction: Int): Today? {
        val minute = minuteNow()
        val offset = DailyPick.browseOffset(current.position, minute, direction, current.count)
        prefs(c).edit().putString("skipsDate", dayString()).putInt("skips", offset).apply()
        return pick(c, minute, offset)
    }

    /** Lists the archive (blocking; call off the main thread). Empty if no folder or access was lost. */
    fun list(c: Context): List<Item> = folder(c)?.let { listTree(c, it) } ?: emptyList()

    /** Lists any folder this app holds access to (also used by the prayer folder). Blocking. */
    fun listTree(c: Context, tree: Uri): List<Item> {
        val out = ArrayList<Item>()
        return try {
            walk(c, tree, DocumentsContract.getTreeDocumentId(tree), "", 0, out)
            out.sortedBy { it.name.lowercase(Locale.ROOT) }
        } catch (e: Exception) {
            Log.w(TAG, "archive unreadable", e)
            emptyList()
        }
    }

    private fun walk(c: Context, tree: Uri, parentId: String, prefix: String, depth: Int, out: MutableList<Item>) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        c.contentResolver.query(children, cols, null, null, null)?.use { cur ->
            while (cur.moveToNext() && out.size < MAX_ITEMS) {
                val id = cur.getString(0) ?: continue
                val name = cur.getString(1) ?: continue
                val mime = cur.getString(2) ?: ""
                if (name.startsWith(".")) continue
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (depth < MAX_DEPTH) walk(c, tree, id, "$prefix$name/", depth + 1, out)
                    continue
                }
                val kind = kindOf(name, mime) ?: continue
                out.add(Item(DocumentsContract.buildDocumentUriUsingTree(tree, id), prefix + name, kind, mime))
            }
        }
    }

    internal fun kindOf(name: String, mime: String): Kind? {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when {
            mime in setOf("image/jpeg", "image/png", "image/webp") || ext in setOf("jpg", "jpeg", "png", "webp") -> Kind.IMAGE
            mime == "application/pdf" || ext == "pdf" -> Kind.PDF
            mime == "text/plain" || mime == "text/markdown" || ext in setOf("txt", "md") -> Kind.TEXT
            else -> null
        }
    }

    /** The item at a position of its own (the lock screen counts locks, not minutes). Blocking. */
    fun at(c: Context, position: Long): Today? = pick(c, position, 0)

    /** This minute's item (blocking). */
    fun today(c: Context): Today? = pick(c, minuteNow(), skips(c, dayString()))

    private fun pick(c: Context, minute: Long, offset: Int): Today? {
        val listing = listCached(c)
        val items = listing.items
        if (items.isEmpty()) return null
        val p = minute + offset
        val n = items.size.toLong()
        val i = listing.order(Math.floorDiv(p, n))[Math.floorMod(p, n).toInt()]
        return Today(items[i], i, items.size, "m$minute", minute + offset)
    }

    fun readText(c: Context, uri: Uri, limit: Int = 200_000): String =
        c.contentResolver.openInputStream(uri)?.use { s ->
            val bytes = s.readNBytesCompat(limit)
            String(bytes, Charsets.UTF_8)
        } ?: ""

    private fun java.io.InputStream.readNBytesCompat(n: Int): ByteArray {
        val buf = ByteArray(n); var off = 0
        while (off < n) { val r = read(buf, off, n - off); if (r < 0) break; off += r }
        return buf.copyOf(off)
    }

    /** Decodes an image no larger than [maxSide] on its longest edge. */
    fun decodeImage(c: Context, uri: Uri, maxSide: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        c.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    } catch (e: Exception) {
        Log.w(TAG, "image decode failed", e); null
    }

    fun renderPdfPage(c: Context, uri: Uri, page: Int, width: Int): Bitmap? {
        return try {
            val fd = c.contentResolver.openFileDescriptor(uri, "r") ?: return null
            val r = PdfRenderer(fd) // takes ownership of fd; closing r closes it
            try {
                if (r.pageCount == 0) return null
                val p = r.openPage(page.coerceIn(0, r.pageCount - 1))
                try {
                    val h = (width.toFloat() * p.height / p.width).toInt().coerceAtLeast(1)
                    Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(Color.WHITE)
                        p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                } finally {
                    p.close()
                }
            } finally {
                r.close()
            }
        } catch (e: Exception) {
            Log.w(TAG, "pdf render failed", e)
            null
        }
    }

    fun pdfPageCount(c: Context, uri: Uri): Int = try {
        val fd = c.contentResolver.openFileDescriptor(uri, "r")
        if (fd == null) 0 else PdfRenderer(fd).let { r -> try { r.pageCount } finally { r.close() } }
    } catch (_: Exception) { 0 }

    // --- Wallet preview --------------------------------------------------------

    fun previewDir(c: Context) = File(c.filesDir, "inspiration").apply { mkdirs() }

    private fun clearPreviews(c: Context) {
        previewDir(c).listFiles()?.forEach { it.delete() }
    }

    /**
     * A small WebP for the home wallet, cached by minute and rotation offset. Returns the file
     * name (served to the page as /local/<name>), or null if there's no archive.
     * Blocking; call off the main thread. File paths never reach the page.
     */
    /** The item as a picture at up to [maxSide] (the lock screen uses it). Blocking. */
    fun fullImage(c: Context, t: Today, maxSide: Int): Bitmap? = when (t.item.kind) {
        Kind.IMAGE -> decodeImage(c, t.item.uri, maxSide)?.let { fit(it, maxSide) }
        Kind.PDF -> renderPdfPage(c, t.item.uri, 0, maxSide)
        Kind.TEXT -> textCard(readText(c, t.item.uri, 4000), t.item.name.substringAfterLast('/').substringBeforeLast('.'))
    }

    fun preview(c: Context): String? {
        val t = today(c) ?: return null
        val name = "wallet-${t.date}-${skips(c, dayString())}-${t.index}.webp"
        val file = File(previewDir(c), name)
        if (file.isFile && file.length() > 0) return name
        val bmp = when (t.item.kind) {
            Kind.IMAGE -> decodeImage(c, t.item.uri, 720)?.let { fit(it, 720) }
            Kind.PDF -> renderPdfPage(c, t.item.uri, 0, 600)
            Kind.TEXT -> textCard(readText(c, t.item.uri, 4000), t.item.name.substringAfterLast('/').substringBeforeLast('.'))
        } ?: return null
        previewDir(c).listFiles()?.forEach { if (it.name != name) it.delete() }
        file.outputStream().use {
            @Suppress("DEPRECATION")
            val fmt = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
            bmp.compress(fmt, 82, it)
        }
        return name
    }

    private fun fit(b: Bitmap, maxSide: Int): Bitmap {
        val s = min(1f, maxSide.toFloat() / max(b.width, b.height))
        return if (s >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true)
    }

    private fun textCard(text: String, title: String): Bitmap {
        val w = 600; val h = 760; val pad = 44
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.drawColor(Color.parseColor("#16191A"))
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D8DCE0"); textSize = 30f
            typeface = Typeface.create("serif", Typeface.NORMAL)
        }
        val titleP = TextPaint(tp).apply { color = Color.parseColor("#8FD3FF"); textSize = 22f; typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL) }
        cv.drawText(title.take(40).uppercase(Locale.UK), pad.toFloat(), (pad + 22).toFloat(), titleP)
        val body = text.lineSequence().dropWhile { it.isBlank() }.take(24).joinToString("\n")
        val layout = StaticLayout.Builder.obtain(body, 0, body.length, tp, w - pad * 2)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.25f)
            .setMaxLines(16).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
        cv.save(); cv.translate(pad.toFloat(), (pad + 56).toFloat()); layout.draw(cv); cv.restore()
        return bmp
    }
}
