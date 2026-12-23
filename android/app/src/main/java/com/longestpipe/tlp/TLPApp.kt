package com.longestpipe.tlp

import android.app.Application
import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Keeps the last crash (23 Dec): the stack trace goes to a private file, and Settings shows a row to
 * copy it, so a crash on the phone can be pasted back for fixing. Nothing leaves the phone by itself.
 */
class TLPApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                val sw = StringWriter(); e.printStackTrace(PrintWriter(sw))
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.UK).format(Date())
                crashFile(this).writeText("TLP crash · $stamp · thread ${thread.name} · build ${BuildConfig.VERSION_NAME}\n\n" + sw.toString().take(20_000))
            } catch (_: Throwable) { }
            previous?.uncaughtException(thread, e)
        }
    }

    companion object {
        fun crashFile(c: Context) = File(c.filesDir, "last-crash.txt")
    }
}
