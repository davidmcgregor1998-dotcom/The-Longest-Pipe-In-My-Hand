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
        // "stopped responding" (ANR) never reaches the handler above; Android keeps a report of it,
        // so copy the newest one we haven't seen into the same file.
        Thread { saveLastAnr(this) }.start()
    }

    companion object {
        fun crashFile(c: Context) = File(c.filesDir, "last-crash.txt")

        /** Copies Android's own record of the newest freeze or crash (incl. native, e.g. WebView) not yet seen. */
        fun saveLastAnr(c: Context) {
            if (android.os.Build.VERSION.SDK_INT < 30) return
            try {
                val am = c.getSystemService(android.app.ActivityManager::class.java)
                val kinds = mapOf(android.app.ApplicationExitInfo.REASON_ANR to "stopped responding",
                    android.app.ApplicationExitInfo.REASON_CRASH to "crashed",
                    android.app.ApplicationExitInfo.REASON_CRASH_NATIVE to "crashed (native)")
                val exit = am.getHistoricalProcessExitReasons(c.packageName, 0, 10).firstOrNull { it.reason in kinds } ?: return
                val prefs = c.getSharedPreferences("tlp.crash", Context.MODE_PRIVATE)
                if (prefs.getLong("anrSeen", 0L) >= exit.timestamp) return
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.UK).format(Date(exit.timestamp))
                val head = "TLP ${kinds[exit.reason]} · $stamp · ${exit.description ?: ""} · build ${BuildConfig.VERSION_NAME}"
                val detail = if (exit.reason == android.app.ApplicationExitInfo.REASON_ANR) {
                    val trace = exit.traceInputStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    // the main thread's stack is the part that says what was stuck
                    trace.substringAfter("\"main\"", "").substringBefore("\n\n\"").let { if (it.isEmpty()) trace.take(12_000) else "\"main\"$it" }
                } else {
                    val f = crashFile(c) // a Java crash is already written in full by the handler
                    if (exit.reason == android.app.ApplicationExitInfo.REASON_CRASH && f.isFile && f.lastModified() >= exit.timestamp - 60_000) return
                    "(Android gives no stack for this kind; the line above names it.)"
                }
                crashFile(c).writeText("$head\n\n" + detail.take(16_000))
                prefs.edit().putLong("anrSeen", exit.timestamp).apply()
            } catch (_: Throwable) { }
        }
    }
}
