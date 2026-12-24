package com.longestpipe.tlp.backup

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.longestpipe.tlp.capture.CaptureStorage
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Automatic backups (24 Dec, after an uninstall lost David's notes and voice memos): whenever TLP is
 * left and something has changed since the last one (or a day has passed), the usual backup ZIP is
 * written to Downloads/TLP as TLP-auto-….zip. Downloads survives uninstalling; Settings → restore reads
 * it back. The newest [KEEP] automatic ones are kept; hand-made backups are never touched.
 */
object AutoBackup {
    private const val TAG = "TLP/AutoBackup"
    private const val PREFIX = "TLP-auto-"
    private const val KEEP = 3
    private const val MIN_GAP_MS = 60_000L
    private const val DAY_MS = 24 * 60 * 60_000L
    private val bg = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var lastWritten = 0L
    @Volatile private var pending = false

    private fun prefs(c: Context) = c.getSharedPreferences("tlp.autobackup", Context.MODE_PRIVATE)

    fun lastAt(c: Context): Long = prefs(c).getLong("at", 0L)

    /**
     * Call when leaving a screen that changes things. Always checks (cheap); writes at most once a
     * minute, and a change inside that minute is written when the minute is up, not dropped.
     */
    fun maybe(context: Context) {
        val c = context.applicationContext
        synchronized(this) { if (pending) return; pending = true }
        val wait = (MIN_GAP_MS - (System.currentTimeMillis() - lastWritten)).coerceAtLeast(0L)
        bg.schedule({
            pending = false
            try {
                val now = System.currentTimeMillis()
                val sig = signature(c)
                val p = prefs(c)
                if (sig == EMPTY || (sig == p.getString("sig", null) && now - p.getLong("at", 0L) < DAY_MS)) return@schedule
                Backup.export(c, PREFIX)
                lastWritten = System.currentTimeMillis()
                p.edit().putString("sig", sig).putLong("at", lastWritten).apply()
                prune(c)
            } catch (e: Exception) {
                Log.w(TAG, "automatic backup", e)
            }
        }, wait, TimeUnit.MILLISECONDS)
    }

    private const val EMPTY = "0"

    /** What a backup would hold, as names, sizes and times: changes when anything in it does. */
    private fun signature(c: Context): String {
        val parts = mutableListOf<String>()
        fun add(f: File) { if (f.isFile) parts += "${f.name}:${f.length()}:${f.lastModified()}" }
        add(CaptureStorage.notesFile(c))
        CaptureStorage.recordings(c).forEach(::add)
        add(File(c.filesDir, "broadcast/sessions.jsonl"))
        add(Backup.pageStorageFile(c))
        if (parts.isEmpty()) return EMPTY
        return parts.sorted().joinToString("|").hashCode().toString()
    }

    /** Keeps the newest automatic backups this install made (others it can't see, and leaves alone). */
    private fun prune(c: Context) {
        if (Build.VERSION.SDK_INT < 29) return
        val r = c.contentResolver
        val ids = mutableListOf<Long>()
        r.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?", arrayOf("$PREFIX%"),
            "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { while (it.moveToNext()) ids += it.getLong(0) }
        ids.drop(KEEP).forEach { id ->
            runCatching { r.delete(ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id), null, null) }
        }
    }
}
