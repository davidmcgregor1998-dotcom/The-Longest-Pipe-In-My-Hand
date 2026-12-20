package com.longestpipe.tlp.inbox

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.File
import java.security.MessageDigest

/**
 * The share inbox: one folder David chooses (e.g. Documents/TLP Share) that his sync app uploads
 * to a private Drive folder. TLP only ever copies into it, on his explicit confirmation; it never
 * moves or deletes originals, never uploads anything itself, and holds only the grant for that one
 * folder (Storage Access Framework). History keeps names and sizes, never content.
 */
object Inbox {
    private const val PREFS = "tlp.inbox"
    private fun p(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Something about to be copied: a content URI the user handed us, one of TLP's own files, or text. */
    data class Item(val name: String, val mime: String, val size: Long, val from: String,
                    val uri: Uri? = null, val file: File? = null, val text: String? = null) {
        val kind get() = InboxRules.kind(name, mime)
    }

    // ---- folder ------------------------------------------------------------------------

    fun folder(c: Context): Uri? = p(c).getString("tree", null)?.let(Uri::parse)

    /** The folder is chosen and TLP still holds write access to it. */
    fun usable(c: Context): Boolean {
        val t = folder(c) ?: return false
        return c.contentResolver.persistedUriPermissions.any { it.uri == t && it.isWritePermission && it.isReadPermission } &&
            try { name(c, t) != null } catch (_: Exception) { false }
    }

    fun setFolder(c: Context, tree: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        c.contentResolver.takePersistableUriPermission(tree, flags)
        val old = folder(c)
        if (old != null && old != tree) try { c.contentResolver.releasePersistableUriPermission(old, flags) } catch (_: Exception) { }
        p(c).edit().putString("tree", tree.toString()).apply()
    }

    /** Give the folder grant back to Android and forget it. Files already copied stay where they are. */
    fun forget(c: Context) {
        folder(c)?.let { try { c.contentResolver.releasePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Exception) { } }
        p(c).edit().remove("tree").apply()
    }

    fun folderName(c: Context): String? = folder(c)?.let { try { name(c, it) } catch (_: Exception) { null } }

    private fun root(tree: Uri) = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    private fun name(c: Context, tree: Uri): String? =
        c.contentResolver.query(root(tree), arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    /** Names already in the folder (top level), for collision-free naming. */
    fun names(c: Context, tree: Uri): MutableSet<String> {
        val out = HashSet<String>()
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        c.contentResolver.query(kids, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            while (it.moveToNext()) it.getString(0)?.let(out::add)
        }
        return out
    }

    // ---- items -------------------------------------------------------------------------

    /** Describe a content URI the user picked or shared to us. Only content:// is accepted. */
    fun fromUri(c: Context, uri: Uri, from: String): Item? {
        if (uri.scheme != "content") return null
        if (uri.authority == c.packageName + ".files") return null // never re-read our own provider from outside
        var name: String? = null; var size = -1L
        try {
            c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst()) {
                    name = it.getString(0)
                    if (!it.isNull(1)) size = it.getLong(1)
                }
            }
        } catch (_: Exception) { return null }
        val mime = c.contentResolver.getType(uri) ?: "application/octet-stream"
        return Item(InboxRules.clean(name ?: ("shared." + (android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"))), mime, size, from, uri = uri)
    }

    /** One of TLP's own capture files (recordings, notes) — only from inside its media folder. */
    fun fromOwnFile(c: Context, f: File, from: String): Item? {
        val root = com.longestpipe.tlp.capture.CaptureStorage.root(c).canonicalFile
        val cf = try { f.canonicalFile } catch (_: Exception) { return null }
        if (!cf.isFile || !cf.path.startsWith(root.path + File.separator)) return null
        val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(cf.extension.lowercase()) ?: "application/octet-stream"
        return Item(InboxRules.clean(cf.name), mime, cf.length(), from, file = cf)
    }

    fun fromText(name: String, text: String, from: String) =
        Item(InboxRules.clean(name), "text/plain", text.toByteArray(Charsets.UTF_8).size.toLong(), from, text = text)

    private fun open(c: Context, i: Item) = when {
        i.text != null -> i.text.toByteArray(Charsets.UTF_8).inputStream()
        i.file != null -> i.file.inputStream()
        i.uri != null -> c.contentResolver.openInputStream(i.uri) ?: throw java.io.IOException("can't open")
        else -> throw java.io.IOException("nothing to read")
    }

    /** SHA-256 of an item's bytes (streamed), to notice something already sent. */
    fun sha(c: Context, i: Item): String = try {
        val md = MessageDigest.getInstance("SHA-256")
        open(c, i).use { s -> val b = ByteArray(65536); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Exception) { "" }

    // ---- copying -----------------------------------------------------------------------

    data class Copied(val item: Item, val savedAs: String?, val error: String?)

    /**
     * Copies [items] into the inbox folder, never overwriting: a taken name gets " (2)".
     * Streams; a failed copy deletes its partial file. Returns one result per item.
     */
    fun copyAll(c: Context, items: List<Item>, progress: (Int) -> Unit): List<Copied> {
        val tree = folder(c) ?: return items.map { Copied(it, null, "no inbox folder") }
        val folderName = folderName(c) ?: return items.map { Copied(it, null, "folder access lost") }
        val taken = try { names(c, tree) } catch (e: Exception) { return items.map { Copied(it, null, "folder access lost") } }
        val parent = root(tree)
        val out = ArrayList<Copied>()
        items.forEachIndexed { idx, item ->
            progress(idx)
            if (Thread.currentThread().isInterrupted) { out += Copied(item, null, "cancelled"); return@forEachIndexed }
            val want = InboxRules.unique(item.name, taken)
            var doc: Uri? = null
            try {
                // octet-stream keeps the name exactly as given (providers may otherwise add extensions)
                val d = DocumentsContract.createDocument(c.contentResolver, parent, "application/octet-stream", want)
                    ?: throw java.io.IOException("couldn't create file")
                doc = d
                val md = MessageDigest.getInstance("SHA-256")
                var bytes = 0L
                open(c, item).use { input ->
                    (c.contentResolver.openOutputStream(d, "w") ?: throw java.io.IOException("couldn't write")).use { output ->
                        val b = ByteArray(65536)
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException()
                            val n = input.read(b); if (n < 0) break
                            output.write(b, 0, n); md.update(b, 0, n); bytes += n
                        }
                    }
                }
                val saved = displayName(c, d) ?: want
                taken += saved
                record(c, InboxRules.Record(System.currentTimeMillis(), saved, item.from, bytes,
                    md.digest().joinToString("") { "%02x".format(it) }, folderName))
                out += Copied(item, saved, null)
            } catch (e: Throwable) {
                doc?.let { try { DocumentsContract.deleteDocument(c.contentResolver, it) } catch (_: Exception) { } }
                out += Copied(item, null, if (e is InterruptedException) "cancelled" else (e.message ?: e.javaClass.simpleName))
                if (e is InterruptedException) Thread.currentThread().interrupt()
            }
        }
        return out
    }

    private fun displayName(c: Context, doc: Uri): String? = try {
        c.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (_: Exception) { null }

    // ---- history -----------------------------------------------------------------------

    private fun historyFile(c: Context) = File(c.filesDir, "inbox/history.jsonl")

    @Synchronized private fun record(c: Context, r: InboxRules.Record) {
        val f = historyFile(c); f.parentFile?.mkdirs()
        f.appendText(r.line() + "\n", Charsets.UTF_8)
    }

    fun history(c: Context): List<InboxRules.Record> {
        val f = historyFile(c)
        if (!f.isFile) return emptyList()
        return f.readLines(Charsets.UTF_8).mapNotNull(InboxRules::parse)
    }

    // ---- opening the inbox from elsewhere in TLP ---------------------------------------

    /**
     * Keeps one file in the inbox folder the same as [source] (20 Dec: notes go to the PC by themselves).
     * Overwrites the file of that name if it is there, creates it if not; does nothing without a folder.
     */
    @Synchronized fun mirror(c: Context, source: File, name: String): Boolean {
        val tree = folder(c) ?: return false
        if (!usable(c)) return false
        return try {
            val parentId = DocumentsContract.getTreeDocumentId(tree)
            val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
            var doc: Uri? = null
            c.contentResolver.query(kids, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
                while (it.moveToNext()) if (it.getString(1) == name) { doc = DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(0)); break }
            }
            val d = doc ?: DocumentsContract.createDocument(c.contentResolver, root(tree), "application/octet-stream", name) ?: return false
            (c.contentResolver.openOutputStream(d, "wt") ?: return false).use { out ->
                if (source.isFile) source.inputStream().use { it.copyTo(out) }
            }
            true
        } catch (e: Exception) {
            android.util.Log.w("TLP/Inbox", "mirror failed", e); false
        }
    }

    fun openWithFiles(c: Context, files: List<File>, from: String) =
        c.startActivity(Intent(c, InboxActivity::class.java)
            .putExtra(InboxActivity.EXTRA_FILES, files.map { it.absolutePath }.toTypedArray())
            .putExtra(InboxActivity.EXTRA_FROM, from))

    fun openWithText(c: Context, name: String, text: String) =
        c.startActivity(Intent(c, InboxActivity::class.java)
            .putExtra(InboxActivity.EXTRA_TEXT_NAME, name).putExtra(InboxActivity.EXTRA_TEXT, text))
}
