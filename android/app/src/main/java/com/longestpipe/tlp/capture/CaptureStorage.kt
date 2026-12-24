package com.longestpipe.tlp.capture

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Where captures live: the app's folder under Android/media on shared storage
 * (Android/media/com.longestpipe.tlp/), which shows up when the phone is plugged
 * into a PC. No storage permission needed. Android deletes it if the app is
 * uninstalled, so copy anything precious to the PC.
 */
object CaptureStorage {
    @Suppress("DEPRECATION")
    fun root(context: Context): File =
        context.externalMediaDirs.firstOrNull { it != null } ?: context.filesDir

    fun notesFile(context: Context) = File(root(context), "Notes/notes.md")
    fun notes(context: Context) = NoteLog(notesFile(context))

    fun recordingsDir(context: Context): File = File(root(context), "Recordings").apply { mkdirs() }

    /** Recently Deleted: kept 30 days, restorable (Voice Memos-style). */
    fun deletedDir(context: Context): File = File(recordingsDir(context), ".deleted").apply { mkdirs() }

    fun newRecording(context: Context): File =
        File(recordingsDir(context), "voice-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.UK).format(Date()) + ".m4a")

    fun recordings(context: Context): List<File> =
        recordingsDir(context).listFiles { f -> f.isFile && f.name.endsWith(".m4a") && f.length() > 0 }
            ?.sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name }).orEmpty() // newest first
}
