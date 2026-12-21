package com.longestpipe.tlp.capture

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Where a voice memo was made (21 Dec): names it after the street, like Apple's Voice Memos, and lets
 * the recorder write the coordinates into the file. Only when the user has allowed location; nothing
 * runs in the background, and a failure just leaves the date name.
 */
object Whereabouts {
    private const val FRESH_MS = 15 * 60_000L
    private val main = Handler(Looper.getMainLooper())
    private val bg = Executors.newSingleThreadExecutor()

    fun allowed(c: Context) =
        c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun lm(c: Context) = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    /** The best recent fix the phone already has, if any (no waiting). */
    @SuppressLint("MissingPermission")
    fun recent(c: Context): Location? {
        if (!allowed(c)) return null
        val now = System.currentTimeMillis()
        return try {
            lm(c).getProviders(true).mapNotNull { runCatching { lm(c).getLastKnownLocation(it) }.getOrNull() }
                .filter { now - it.time < FRESH_MS }
                .minByOrNull { it.accuracy }
        } catch (_: Exception) { null }
    }

    /** Asks for one current fix; [done] runs on the main thread with it, or null after ~20 s. */
    @SuppressLint("MissingPermission")
    fun now(c: Context, done: (Location?) -> Unit) {
        if (!allowed(c)) { done(null); return }
        val m = lm(c)
        val enabled = m.getProviders(true)
        val provider = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { it in enabled }
            ?: run { done(null); return }
        var answered = false
        val once = { l: Location? -> if (!answered) { answered = true; done(l) } }
        main.postDelayed({ once(recent(c)) }, 20_000)
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                m.getCurrentLocation(provider, CancellationSignal(), c.mainExecutor) { once(it ?: recent(c)) }
            } else {
                @Suppress("DEPRECATION")
                m.requestSingleUpdate(provider, { l: Location -> once(l) }, Looper.getMainLooper())
            }
        } catch (_: Exception) { once(recent(c)) }
    }

    /**
     * The place for [l]: a named park, building or venue from OpenStreetMap if you're in one, else the
     * street; Android's own lookup if OpenStreetMap can't be reached. [done] runs on the main thread.
     */
    fun place(c: Context, l: Location, done: (String?) -> Unit) {
        bg.execute {
            val osm = runCatching { PlaceName.fromNominatim(nominatim(l.latitude, l.longitude)) }.getOrNull()
            if (osm != null) main.post { done(osm) } else main.post { android(c, l, done) }
        }
    }

    /** One reverse lookup, as OpenStreetMap's usage policy asks: identified, one per recording. */
    private fun nominatim(lat: Double, lon: Double): String {
        val url = java.net.URL(String.format(Locale.ROOT,
            "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=%.6f&lon=%.6f&zoom=18&addressdetails=1", lat, lon))
        val h = url.openConnection() as java.net.HttpURLConnection
        h.connectTimeout = 8000; h.readTimeout = 8000
        h.setRequestProperty("User-Agent", "TheLongestPipe/1.0 (personal Android home screen; voice memo names)")
        h.setRequestProperty("Accept-Language", "en-GB,en")
        return try { h.inputStream.bufferedReader().use { it.readText() } } finally { h.disconnect() }
    }

    private fun android(c: Context, l: Location, done: (String?) -> Unit) {
        if (!Geocoder.isPresent()) { done(null); return }
        val g = Geocoder(c, Locale.UK)
        val reply = { a: Address? -> main.post { done(a?.let(::name)) } }
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                g.getFromLocation(l.latitude, l.longitude, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(list: MutableList<Address>) { reply(list.firstOrNull()) }
                    override fun onError(message: String?) { reply(null) }
                })
            } else bg.execute {
                @Suppress("DEPRECATION")
                reply(runCatching { g.getFromLocation(l.latitude, l.longitude, 1)?.firstOrNull() }.getOrNull())
            }
        } catch (_: Exception) { done(null) }
    }

    /** Street name first, as Apple does; then a named place, the district, the town. */
    fun name(a: Address): String? = listOf(a.thoroughfare, a.featureName?.takeUnless { f -> f.all { it.isDigit() || it == ' ' || it == '-' } },
        a.subLocality, a.locality).firstOrNull { !it.isNullOrBlank() }?.trim()
}
