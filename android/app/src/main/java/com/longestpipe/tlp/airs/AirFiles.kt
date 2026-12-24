package com.longestpipe.tlp.airs

import android.net.Uri
import android.webkit.WebResourceResponse
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.webkit.WebViewAssetLoader
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/** Private audio stays outside the web assets and the public repository. */
class AirFiles(private val activity: ComponentActivity, private val notifyPage: (String) -> Unit) :
    WebViewAssetLoader.PathHandler {
    // lazy (24 Dec): this is built while MainActivity is constructed, before it has a Context;
    // reading filesDir then crashed TLP on every launch.
    private val packs by lazy { AirPacks(File(activity.filesDir, "lost-airs")) }
    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var busy = false
    @Volatile private var message = ""
    private var exporting: File? = null

    private fun status() = JSONObject().put("parts", JSONArray(packs.parts()))
        .put("busy", busy).put("message", message).toString()

    private fun report(text: String) {
        message = text
        activity.runOnUiThread { if (!activity.isDestroyed) notifyPage(status()) }
    }

    private val picker = activity.registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        if (files.isEmpty()) return@registerForActivityResult
        if (files.size > 2 || files.any { it.scheme != "content" }) {
            report("Choose one or both Lost Airs ZIPs.")
            return@registerForActivityResult
        }
        busy = true
        report("Checking the archive…")
        worker.execute {
            var failures = 0
            var space = false
            for ((i, uri) in files.withIndex()) {
                try {
                    requireNotNull(activity.contentResolver.openInputStream(uri)).use { input ->
                        packs.install(input) { n, total -> report("Pack ${i+1} of ${files.size} · $n / $total files") }
                    }
                } catch (e: Exception) {
                    space = space || e.message == "space"
                    failures++
                }
            }
            busy = false
            report(when {
                space -> "Free some storage, then add the missing pack again."
                failures > 0 -> "Couldn’t verify a pack. Choose the original Lost Airs ZIP again."
                packs.parts().size == 2 -> "Both packs verified. All recordings are on this phone."
                else -> "One pack verified. Add the other to complete the archive."
            })
        }
    }

    private val save = activity.registerForActivityResult(ActivityResultContracts.CreateDocument("audio/midi")) { uri ->
        val file = exporting
        exporting = null
        if (uri != null && file != null && uri.scheme == "content") worker.execute {
            try {
                requireNotNull(activity.contentResolver.openOutputStream(uri)).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                }
                report("MIDI saved.")
            } catch (_: Exception) { report("Couldn’t save MIDI. Try another location.") }
        }
    }

    fun pick() {
        if (!busy) try { picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
        catch (_: android.content.ActivityNotFoundException) { report("No file picker is available.") }
    }

    fun export(name: String, title: String) {
        if (!AirPacks.MIDI.matches(name) || exporting != null) return
        exporting = packs.find(name) ?: return report("Add the matching pack first.")
        val safe = title.filter { it.isLetterOrDigit() || it in " ._-" }.take(80).trim(' ', '.')
        try { save.launch(safe.ifBlank { "Lost Air" } + ".mid") }
        catch (_: android.content.ActivityNotFoundException) { exporting = null; report("No file picker is available.") }
    }

    override fun handle(path: String): WebResourceResponse {
        val type = if (path.endsWith(".m4a")) "audio/mp4" else "application/json"
        val stream = when {
            path == "status.json" -> status().byteInputStream()
            path == "catalogue.json" || path.endsWith(".m4a") -> packs.find(path)?.inputStream()
            else -> null
        }
        val code = if (stream == null) 404 else 200
        return WebResourceResponse(type, null, code, if (code == 200) "OK" else "Not Found",
            mapOf("Cache-Control" to "no-store", "X-Content-Type-Options" to "nosniff"), stream)
    }

    fun close() { worker.shutdownNow() }
}
