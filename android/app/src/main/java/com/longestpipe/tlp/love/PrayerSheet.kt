package com.longestpipe.tlp.love

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import org.w3c.dom.Element
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * David's private copy of the prayer book: an .xlsx (e.g. "The Longest Pipe Prayer Collection
 * Edition III") dropped into his prayer folder. It stays on the phone; the public repo only bundles
 * the texts that are free to share. The sheet with an ID / Title / Prayer header (the master sheet)
 * is read; entries override the bundled book by ID, new IDs are added.
 */
object PrayerSheet {

    /** Every .xlsx in the prayer folder (two folders deep), newest edition name last. */
    fun files(c: Context, tree: Uri): List<Uri> {
        val out = ArrayList<Pair<String, Uri>>()
        fun walk(parent: String, depth: Int) {
            val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
            c.contentResolver.query(kids, arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { cur ->
                while (cur.moveToNext()) {
                    val id = cur.getString(0) ?: continue; val name = cur.getString(1) ?: continue
                    if (name.startsWith(".")) continue
                    if (cur.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) { if (depth < 2) walk(id, depth + 1); continue }
                    if (name.lowercase().endsWith(".xlsx")) out += name to DocumentsContract.buildDocumentUriUsingTree(tree, id)
                }
            }
        }
        return try { walk(DocumentsContract.getTreeDocumentId(tree), 0); out.sortedBy { it.first.lowercase() }.map { it.second } }
        catch (_: Exception) { emptyList() }
    }

    fun read(c: Context, uri: Uri): List<BookEntry> = try {
        c.contentResolver.openInputStream(uri)?.use { parse(it) } ?: emptyList()
    } catch (_: Exception) { emptyList() }

    // ---- minimal .xlsx reader (zip of XML; no external library) ----------------------------

    fun parse(input: InputStream): List<BookEntry> {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(input).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val n = e.name.trimStart('/')
                if (n.startsWith("xl/") && n.endsWith(".xml") || n.endsWith(".rels")) files[n] = z.readBytes()
            }
        }
        val shared = files["xl/sharedStrings.xml"]?.let { xml(it).getElementsByTagNameNS("*", "si").let { l -> (0 until l.length).map { i -> textOf(l.item(i) as Element) } } } ?: emptyList()
        // sheet order from workbook.xml → targets from its rels
        val rels = files["xl/_rels/workbook.xml.rels"]?.let { xml(it).getElementsByTagNameNS("*", "Relationship") }
        val target = HashMap<String, String>()
        if (rels != null) for (i in 0 until rels.length) {
            val r = rels.item(i) as Element
            target[r.getAttribute("Id")] = r.getAttribute("Target").removePrefix("/xl/").removePrefix("/").let { if (it.startsWith("xl/")) it else "xl/$it" }
        }
        val sheets = files["xl/workbook.xml"]?.let { xml(it).getElementsByTagNameNS("*", "sheet") }
        val paths = ArrayList<String>()
        if (sheets != null) for (i in 0 until sheets.length) {
            val s = sheets.item(i) as Element
            (target[s.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id")] ?: target[s.getAttribute("r:id")])?.let(paths::add)
        }
        if (paths.isEmpty()) paths += files.keys.filter { it.startsWith("xl/worksheets/sheet") }.sorted()
        for (p in paths) {
            val rows = rows(files[p] ?: continue, shared)
            entries(rows)?.let { return it }
        }
        return emptyList()
    }

    /** Find the header row (has ID, Title and a Prayer / text column) and read entries under it. */
    internal fun entries(rows: List<Map<Int, String>>): List<BookEntry>? {
        val h = rows.indexOfFirst { r -> r.values.any { it.trim().equals("ID", true) } && r.values.any { it.trim().lowercase().startsWith("prayer") } }
        if (h < 0) return null
        val head = rows[h].mapValues { it.value.trim().lowercase() }
        fun col(vararg starts: String) = head.entries.firstOrNull { e -> starts.any { e.value.startsWith(it) } }?.key
        val cId = col("id") ?: return null; val cTitle = col("title"); val cText = col("prayer")
        val cAuthor = col("author"); val cTrad = col("tradition"); val cThemes = col("theme")
        val cStatus = col("text / edition", "text status", "status"); val cSrc = col("source"); val cFav = col("favourite", "favorite")
        val out = ArrayList<BookEntry>()
        for (r in rows.drop(h + 1)) {
            val id = r[cId]?.trim().orEmpty(); if (id.isEmpty()) continue
            fun g(c: Int?) = c?.let { r[it] }?.trim().orEmpty()
            val text = g(cText)
            out += BookEntry(id, g(cTitle), g(cAuthor), g(cTrad), "", g(cThemes).split(',').map { it.trim() }.filter { it.isNotEmpty() },
                text, g(cStatus), g(cSrc), g(cFav).equals("yes", true), text.isNotBlank(), private = true)
        }
        return out.takeIf { it.isNotEmpty() }
    }

    private fun rows(bytes: ByteArray, shared: List<String>): List<Map<Int, String>> {
        val out = ArrayList<Map<Int, String>>()
        val rl = xml(bytes).getElementsByTagNameNS("*", "row")
        for (i in 0 until rl.length) {
            val row = rl.item(i) as Element
            val cells = HashMap<Int, String>()
            val cl = row.getElementsByTagNameNS("*", "c")
            for (j in 0 until cl.length) {
                val c = cl.item(j) as Element
                val col = colIndex(c.getAttribute("r")).takeIf { it >= 0 } ?: j
                val v = c.getElementsByTagNameNS("*", "v").let { if (it.length > 0) it.item(0).textContent else null }
                val value = when (c.getAttribute("t")) {
                    "s" -> v?.toIntOrNull()?.let { shared.getOrNull(it) }
                    "inlineStr" -> c.getElementsByTagNameNS("*", "is").let { if (it.length > 0) textOf(it.item(0) as Element) else null }
                    else -> v
                } ?: continue
                cells[col] = value
            }
            out += cells
        }
        return out
    }

    internal fun colIndex(ref: String): Int {
        var n = 0; var any = false
        for (ch in ref) { if (ch in 'A'..'Z') { n = n * 26 + (ch - 'A' + 1); any = true } else break }
        return if (any) n - 1 else -1
    }

    /** All <t> text inside an element (rich-text runs joined), skipping phonetic <rPh>. */
    private fun textOf(e: Element): String {
        val sb = StringBuilder(); val ts = e.getElementsByTagNameNS("*", "t")
        for (i in 0 until ts.length) { val t = ts.item(i); if (t.parentNode?.localName != "rPh") sb.append(t.textContent) }
        return sb.toString()
    }

    private fun xml(b: ByteArray) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        try { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) } catch (_: Exception) { }
        isExpandEntityReferences = false
    }.newDocumentBuilder().parse(
        // some writers start each part with a UTF-8 byte-order mark
        (if (b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte()) b.copyOfRange(3, b.size) else b).inputStream()
    ).documentElement
}
