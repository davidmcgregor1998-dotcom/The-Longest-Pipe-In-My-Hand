package com.longestpipe.tlp.capture

import android.content.Context
import org.json.JSONArray
import org.json.JSONTokener
import java.security.MessageDigest
import java.time.OffsetDateTime
import java.util.Date

/**
 * Keeps notes written before native capture existed. The pages stored them in
 * WebView localStorage (shared by every bundled page, one origin):
 *   - home v0.3 `tlp.daily.v1` (notes[] with ISO dates, plus a draft)
 *   - First Metre `tlp-first-metre-note`
 *   - classic pipe `tlp-Capture`, `tlp-Writing`
 * Each is copied once into the append-only native log, marked "[from …]".
 * Nothing is deleted from the page, so the page's own views and exports keep working.
 */
object PageNoteImport {

    /** Runs in the page; returns a JSON array of {source, at, text}. */
    const val COLLECT_JS = """(function(){var out=[];function add(s,a,t){if(typeof t==='string'&&t.trim())out.push({source:s,at:a||'',text:t.slice(0,50000)})}
try{var d=JSON.parse(localStorage.getItem('tlp.daily.v1')||'null');if(d){(d.notes||[]).forEach(function(n){if(n)add('home notes',n.at,n.text)});add('home draft','',d.draft)}}catch(e){}
['tlp-first-metre-note','tlp-Capture','tlp-Writing'].forEach(function(k){try{add(k,'',localStorage.getItem(k))}catch(e){}});
return JSON.stringify(out.slice(0,500))})()"""

    data class Found(val key: String, val source: String, val at: Date?, val text: String)

    /** Parses evaluateJavascript's result (a JSON string literal holding a JSON array). */
    fun parse(evaluateResult: String?): List<Found> {
        if (evaluateResult == null || evaluateResult == "null") return emptyList()
        val inner = try { JSONTokener(evaluateResult).nextValue() as? String } catch (_: Exception) { null } ?: return emptyList()
        val arr = try { JSONArray(inner) } catch (_: Exception) { return emptyList() }
        val out = ArrayList<Found>()
        for (i in 0 until minOf(arr.length(), 500)) {
            val o = arr.optJSONObject(i) ?: continue
            val source = o.optString("source").take(40)
            val text = o.optString("text").take(50_000)
            if (text.isBlank() || source.isBlank()) continue
            val atStr = o.optString("at")
            val at = try { if (atStr.isBlank()) null else Date.from(OffsetDateTime.parse(atStr).toInstant()) } catch (_: Exception) { null }
            out.add(Found(key(source, atStr, text), source, at, text))
        }
        return out
    }

    fun key(source: String, at: String, text: String): String =
        MessageDigest.getInstance("SHA-256").digest("$source\u0000$at\u0000$text".toByteArray())
            .joinToString("") { "%02x".format(it) }.take(32)

    /** Imports anything not imported before. Blocking; returns how many were added. */
    fun import(context: Context, found: List<Found>): Int {
        if (found.isEmpty()) return 0
        val prefs = context.getSharedPreferences("tlp.capture", Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("importedPageNotes", emptySet())!!.toMutableSet()
        val log = CaptureStorage.notes(context)
        var added = 0
        for (f in found) {
            if (f.key in seen) continue
            if (log.appendAt(f.at ?: Date(), "[from ${f.source}] ${f.text}")) added++
            seen.add(f.key)
        }
        prefs.edit().putStringSet("importedPageNotes", seen).apply()
        return added
    }
}
