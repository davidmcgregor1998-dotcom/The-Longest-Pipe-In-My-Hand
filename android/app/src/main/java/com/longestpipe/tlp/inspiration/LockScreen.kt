package com.longestpipe.tlp.inspiration

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import java.util.concurrent.Executors

/**
 * The phone's lock screen moves through the Greatest Pictures Ever (22 Dec): a new picture every lock,
 * fitted whole on black (not cropped). It is put in place just after you unlock, so it is already
 * there the next time the screen locks: changing it at screen-off showed the swap (David: "switching
 * twice"). One receiver for the whole app, and at most one change every few seconds.
 * Only the wallpaper: Android's own lock, PIN and emergency call are untouched.
 */
object LockScreen {
    private const val TAG = "TLP/LockScreen"
    private val bg = Executors.newSingleThreadExecutor()
    private fun prefs(c: Context) = c.getSharedPreferences("tlp.lockscreen", Context.MODE_PRIVATE)

    private val started = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var lastSet = 0L

    /** Listens for unlocks for the life of the app; safe to call from every onCreate. */
    fun start(c: Context) {
        if (!enabled(c)) return
        if (!started.compareAndSet(false, true)) return
        val app = c.applicationContext
        val rx = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: android.content.Intent) {
                if (i.action == android.content.Intent.ACTION_USER_PRESENT) refresh(app)
            }
        }
        val f = android.content.IntentFilter(android.content.Intent.ACTION_USER_PRESENT)
        if (android.os.Build.VERSION.SDK_INT >= 33) app.registerReceiver(rx, f, Context.RECEIVER_EXPORTED) // system-only broadcast
        else app.registerReceiver(rx, f)
    }

    // 24 Dec: off by default (new key) — the freezes began with this feature; on again only by choice
    fun enabled(c: Context) = prefs(c).getBoolean("on2", false)

    fun setEnabled(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("on2", on).apply()
        if (on) { start(c); refresh(c) }
        else bg.execute { runCatching { WallpaperManager.getInstance(c).clear(WallpaperManager.FLAG_LOCK) } } // back to the phone's own
    }

    /** Puts the current wallet item on the lock screen, if it changed. Off the main thread. */
    fun refresh(c: Context) {
        val app = c.applicationContext
        if (!enabled(app) || Inspiration.folder(app) == null) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastSet < 5_000) return
        lastSet = now
        bg.execute {
            try {
                // a new picture every lock, stepping through its own shuffled order (everything once, then reshuffled)
                val n = prefs(app).getLong("locks", 0L)
                val t = Inspiration.at(app, n) ?: return@execute
                val dm = app.resources.displayMetrics
                val w = minOf(dm.widthPixels, dm.heightPixels); val h = maxOf(dm.widthPixels, dm.heightPixels)
                val raw = Inspiration.fullImage(app, t, maxOf(w, h)) ?: return@execute
                // landscape pictures lie on their side, to be read with the phone turned to the left
                val pic = if (raw.width > raw.height)
                    Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, android.graphics.Matrix().apply { postRotate(-90f) }, true)
                else raw
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                Canvas(out).apply {
                    drawColor(Color.BLACK)
                    val s = minOf(w.toFloat() / pic.width, h.toFloat() / pic.height)
                    val dw = pic.width * s; val dh = pic.height * s
                    drawBitmap(pic, null, RectF((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f), Paint(Paint.FILTER_BITMAP_FLAG))
                }
                WallpaperManager.getInstance(app).setBitmap(out, null, true, WallpaperManager.FLAG_LOCK)
                prefs(app).edit().putLong("locks", n + 1).apply()
            } catch (e: Exception) {
                Log.w(TAG, "lock screen picture", e)
            }
        }
    }
}
