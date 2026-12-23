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
        if (android.os.Build.VERSION.SDK_INT >= 30) Thread { saveLastAnr() }.start()
    }

    @androidx.annotation.RequiresApi(30)
    private fun saveLastAnr() {
        try {
            val am = getSystemService(android.app.ActivityManager::class.java)
            val anr = am.getHistoricalProcessExitReasons(packageName, 0, 10)
                .firstOrNull { it.reason == android.app.ApplicationExitInfo.REASON_ANR } ?: return
            val prefs = getSharedPreferences("tlp.crash", MODE_PRIVATE)
            if (prefs.getLong("anrSeen", 0L) >= anr.timestamp) return
            val trace = anr.traceInputStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            // the main thread's stack is the part that says what was stuck
            val main = trace.substringAfter("\"main\"", "").substringBefore("\n\n\"").let { if (it.isEmpty()) trace.take(12_000) else "\"main\"$it" }
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.UK).format(Date(anr.timestamp))
            crashFile(this).writeText("TLP stopped responding · $stamp · ${anr.description ?: ""} · build ${BuildConfig.VERSION_NAME}\n\n" + main.take(16_000))
            prefs.edit().putLong("anrSeen", anr.timestamp).apply()
        } catch (_: Throwable) { }
    }

    companion object {
        fun crashFile(c: Context) = File(c.filesDir, "last-crash.txt")
    }
}
