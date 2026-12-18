package com.longestpipe.tlp.love

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.InputStream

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

    fun parse(input: InputStream): List<BookEntry> {
        for ((_, rows) in XlsxRows.sheets(input)) entries(rows)?.let { return it }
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

    internal fun colIndex(ref: String) = XlsxRows.colIndex(ref)
}
