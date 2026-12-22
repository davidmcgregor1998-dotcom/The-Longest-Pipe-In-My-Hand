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
 * The phone's lock screen moves through the Greatest Pictures Ever (22 Dec): each time the screen goes
 * off, the wallet's current item becomes the lock screen wallpaper, fitted whole on black (not cropped).
 * Only the wallpaper: Android's own lock, PIN and emergency call are untouched.
 */
object LockScreen {
    private const val TAG = "TLP/LockScreen"
    private val bg = Executors.newSingleThreadExecutor()
    private fun prefs(c: Context) = c.getSharedPreferences("tlp.lockscreen", Context.MODE_PRIVATE)

    fun enabled(c: Context) = prefs(c).getBoolean("on", true)

    fun setEnabled(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("on", on).remove("last").apply()
        if (on) refresh(c)
        else bg.execute { runCatching { WallpaperManager.getInstance(c).clear(WallpaperManager.FLAG_LOCK) } } // back to the phone's own
    }

    /** Puts the current wallet item on the lock screen, if it changed. Off the main thread. */
    fun refresh(c: Context) {
        val app = c.applicationContext
        if (!enabled(app) || Inspiration.folder(app) == null) return
        bg.execute {
            try {
                val t = Inspiration.today(app) ?: return@execute
                val key = t.item.uri.toString()
                if (prefs(app).getString("last", null) == "$key#r") return@execute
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
                prefs(app).edit().putString("last", "$key#r").apply()
            } catch (e: Exception) {
                Log.w(TAG, "lock screen picture", e)
            }
        }
    }
}
