package com.longestpipe.tlp.backup

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.longestpipe.tlp.BuildConfig
import com.longestpipe.tlp.capture.CaptureStorage
import com.longestpipe.tlp.capture.NoteLog
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * One-tap backup of everything the app stores, as a single ZIP in Downloads/TLP,
 * which survives uninstalling the app. Restore merges it back without overwriting
 * notes, recordings or sessions that are already there. Blocking: call off the main thread.
 */
object Backup {

    data class Report(val notes: Int, val recordings: Int, val sessions: Int, val pageStorage: Boolean) {
        fun describe() = buildList {
            add("$notes note${if (notes == 1) "" else "s"}")
            add("$recordings recording${if (recordings == 1) "" else "s"}")
            add("$sessions broadcast session${if (sessions == 1) "" else "s"}")
            if (pageStorage) add("home page data")
        }.joinToString(" · ")
    }

    private fun sessionsFile(c: Context) = File(c.filesDir, "broadcast/sessions.jsonl")
    fun pageStorageFile(c: Context) = File(c.filesDir, "page-storage.json")
    fun pendingPageRestore(c: Context) = File(c.filesDir, "page-storage.restore.json")
    fun pageStorageBeforeRestore(c: Context) = File(c.filesDir, "page-storage.before-restore.json")

    // --- Export ------------------------------------------------------------------

    /** Writes the backup; returns where it went (for the person to read) and what it holds. */
    fun export(c: Context, prefix: String = "TLP-backup-"): Pair<String, Report> {
        val name = prefix + SimpleDateFormat("yyyyMMdd-HHmm", Locale.UK).format(Date()) + ".zip"
        return if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/TLP")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val r = c.contentResolver
            val uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Downloads unavailable")
            val report = try {
                r.openOutputStream(uri)!!.use { writeZip(c, it) }
            } catch (e: Exception) {
                r.delete(uri, null, null); throw e
            }
            r.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            "Downloads/TLP/$name" to report
        } else {
            // Android 8–9 fallback (not the Jelly Star): app media folder, which an uninstall removes.
            val dir = File(CaptureStorage.root(c), "Backups").apply { mkdirs() }
            val f = File(dir, name)
            val report = f.outputStream().use { writeZip(c, it) }
            f.absolutePath to report
        }
    }

    private fun writeZip(c: Context, out: OutputStream): Report {
        val notesFile = File(CaptureStorage.root(c), "Notes/notes.md")
        val recordings = CaptureStorage.recordings(c)
        val sessions = sessionsFile(c)
        val page = pageStorageFile(c)
        val noteCount = if (notesFile.isFile) NoteLog(notesFile).entries().size else 0
        val sessionCount = if (sessions.isFile) sessions.readLines().count { it.isNotBlank() } else 0
        val report = Report(noteCount, recordings.size, sessionCount, page.isFile)
        ZipOutputStream(out.buffered()).use { z ->
            fun put(entry: String, f: File) { z.putNextEntry(ZipEntry(entry)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
            val manifest = JSONObject()
                .put("format", "tlp-backup").put("version", BackupFormat.VERSION)
                .put("app", BuildConfig.VERSION_NAME).put("created", System.currentTimeMillis())
                .put("notes", noteCount).put("recordings", recordings.size).put("sessions", sessionCount).put("pageStorage", page.isFile)
            z.putNextEntry(ZipEntry("manifest.json")); z.write(manifest.toString(2).toByteArray()); z.closeEntry()
            if (notesFile.isFile) put("notes.md", notesFile)
            recordings.forEach { put("recordings/${it.name}", it) }
            if (sessions.isFile) put("sessions.jsonl", sessions)
            if (page.isFile) put("page-storage.json", page)
        }
        return report
    }

    // --- Restore -----------------------------------------------------------------

    /** Merges a backup ZIP into the app. Unknown or unsafe entries are skipped. */
    fun restore(c: Context, zip: Uri): Report {
        var notes = 0; var recs = 0; var sessions = 0; var page = false
        val tmp = File(c.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        c.contentResolver.openInputStream(zip)?.use { raw ->
            ZipInputStream(raw.buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (e.isDirectory) continue
                    val kind = BackupFormat.classify(e.name) ?: continue
                    val limit = if (kind == BackupFormat.Kind.PAGE_STORAGE) BackupFormat.MAX_PAGE_STORAGE_BYTES else BackupFormat.MAX_ENTRY_BYTES
                    val staged = File(tmp, "entry")
                    if (!copyBounded(z, staged, limit)) continue
                    when (kind) {
                        BackupFormat.Kind.MANIFEST -> Unit
                        BackupFormat.Kind.NOTES -> notes += mergeNotes(c, staged)
                        BackupFormat.Kind.RECORDING -> if (mergeRecording(c, e.name.removePrefix("recordings/"), staged)) recs++
                        BackupFormat.Kind.SESSIONS -> sessions += mergeSessions(c, staged)
                        BackupFormat.Kind.PAGE_STORAGE -> page = stagePageStorage(c, staged)
                    }
                    staged.delete()
                }
            }
        } ?: error("Couldn't open that file")
        tmp.deleteRecursively()
        return Report(notes, recs, sessions, page)
    }

    private fun copyBounded(input: InputStream, to: File, limit: Long): Boolean {
        var total = 0L
        val buf = ByteArray(64 * 1024)
        to.outputStream().use { out ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > limit) { out.close(); to.delete(); return false }
                out.write(buf, 0, n)
            }
        }
        return true
    }

    private fun mergeNotes(c: Context, staged: File): Int {
        val log = CaptureStorage.notes(c)
        val add = BackupFormat.newNotes(log.entries(), NoteLog(staged).entries())
        // entries() is newest first; append oldest first so the file reads in order.
        return add.asReversed().count { log.appendStamped(it.stamp, it.text) }
    }

    private fun mergeRecording(c: Context, fileName: String, staged: File): Boolean {
        val dir = CaptureStorage.recordingsDir(c)
        val same = File(dir, fileName)
        if (same.isFile && same.length() == staged.length()) return false // already here
        val stem = fileName.removeSuffix(".m4a")
        val taken = CaptureStorage.recordings(c).map { it.nameWithoutExtension }.toSet()
        val target = File(dir, com.longestpipe.tlp.capture.RecordingNames.unique(stem, taken) + ".m4a")
        staged.copyTo(target, overwrite = false)
        return true
    }

    private fun mergeSessions(c: Context, staged: File): Int {
        val f = sessionsFile(c).apply { parentFile?.mkdirs() }
        val add = BackupFormat.newLines(if (f.isFile) f.readLines() else emptyList(), staged.readLines())
        if (add.isNotEmpty()) f.appendText(add.joinToString("\n", postfix = "\n"))
        return add.size
    }

    /** The pages' own storage is applied by the home screen on its next load (MainActivity). */
    private fun stagePageStorage(c: Context, staged: File): Boolean = try {
        JSONObject(staged.readText()) // must be a JSON object of key → string
        staged.copyTo(pendingPageRestore(c), overwrite = true)
        true
    } catch (_: Exception) { false }
}
