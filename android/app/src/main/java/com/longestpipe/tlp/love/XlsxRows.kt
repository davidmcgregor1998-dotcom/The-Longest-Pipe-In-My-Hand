package com.longestpipe.tlp.love

import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * A tiny .xlsx reader with no XML library: the same code on the phone and in tests.
 * (Android's DOM rejected the Edition IX file that the desktop JVM read fine.)
 * Returns each sheet's rows, in workbook order, as column index → cell text.
 */
object XlsxRows {

    fun sheets(input: InputStream): List<Pair<String, List<Map<Int, String>>>> {
        val files = HashMap<String, String>()
        ZipInputStream(input).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val n = e.name.trimStart('/')
                if ((n.startsWith("xl/") && n.endsWith(".xml")) || n.endsWith(".rels")) files[n] = utf8(z.readBytes())
            }
        }
        val shared = files["xl/sharedStrings.xml"]?.let { x -> elements(x, "si").map { textOf(it.inner.orEmpty()) } } ?: emptyList()
        val target = HashMap<String, String>()
        files["xl/_rels/workbook.xml.rels"]?.let { x ->
            for (r in elements(x, "Relationship")) {
                val a = attrs(r.attrs)
                val t = (a["Target"] ?: continue).removePrefix("/")
                target[a["Id"] ?: continue] = if (t.startsWith("xl/")) t else "xl/$t"
            }
        }
        val order = ArrayList<Pair<String, String>>()
        files["xl/workbook.xml"]?.let { x ->
            for (s in elements(x, "sheet")) {
                val a = attrs(s.attrs)
                val id = a.entries.firstOrNull { it.key == "r:id" || it.key.endsWith(":id") }?.value ?: continue
                target[id]?.let { order += (a["name"] ?: it) to it }
            }
        }
        if (order.isEmpty()) files.keys.filter { it.startsWith("xl/worksheets/") }.sorted().forEach { order += it to it }
        return order.mapNotNull { (name, path) -> files[path]?.let { name to rows(it, shared) } }
    }

    fun rows(x: String, shared: List<String>): List<Map<Int, String>> {
        val data = elements(x, "sheetData").firstOrNull()?.inner ?: return emptyList()
        return elements(data, "row").map { row ->
            val cells = HashMap<Int, String>()
            elements(row.inner.orEmpty(), "c").forEachIndexed { j, c ->
                val a = attrs(c.attrs)
                val col = colIndex(a["r"].orEmpty()).takeIf { it >= 0 } ?: j
                val inner = c.inner ?: return@forEachIndexed
                val v = elements(inner, "v").firstOrNull()?.inner?.let(::unescape)
                val value = when (a["t"]) {
                    "s" -> v?.trim()?.toIntOrNull()?.let { shared.getOrNull(it) }
                    "inlineStr" -> elements(inner, "is").firstOrNull()?.inner?.let(::textOf)
                    else -> v
                } ?: return@forEachIndexed
                cells[col] = clean(value)
            }
            cells
        }
    }

    fun colIndex(ref: String): Int {
        var n = 0; var any = false
        for (ch in ref) { if (ch in 'A'..'Z') { n = n * 26 + (ch - 'A' + 1); any = true } else break }
        return if (any) n - 1 else -1
    }

    // ---- scanning ------------------------------------------------------------------------

    class El(val attrs: String, val inner: String?)

    /** Elements whose local name is [local] (any prefix), not descending into a match. */
    fun elements(x: String, local: String): List<El> {
        val out = ArrayList<El>()
        var i = 0
        while (true) {
            i = x.indexOf('<', i); if (i < 0 || i + 1 >= x.length) break
            val c0 = x[i + 1]
            if (c0 == '/' || c0 == '?' || c0 == '!') { i += 2; continue }
            var j = i + 1
            while (j < x.length && !x[j].isWhitespace() && x[j] != '>' && x[j] != '/') j++
            val q = x.substring(i + 1, j)
            val gt = x.indexOf('>', j); if (gt < 0) break
            if (q == local || q.endsWith(":$local")) {
                val self = x[gt - 1] == '/'
                val attrs = x.substring(j, if (self) gt - 1 else gt)
                if (self) { out += El(attrs, null); i = gt + 1; continue }
                val close = x.indexOf("</$q", gt + 1)
                if (close < 0) { out += El(attrs, x.substring(gt + 1)); break }
                out += El(attrs, x.substring(gt + 1, close))
                i = x.indexOf('>', close).let { if (it < 0) x.length else it + 1 }
            } else i = gt + 1
        }
        return out
    }

    private val ATTR = Regex("""([\w:.-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
    fun attrs(s: String): Map<String, String> =
        ATTR.findAll(s).associate { it.groupValues[1] to unescape(it.groupValues[2].ifEmpty { it.groupValues[3] }) }

    /** Rich text: every <t> joined, phonetic <rPh> runs left out. */
    private fun textOf(inner: String): String {
        var s = inner
        for (p in elements(inner, "rPh")) p.inner?.let { s = s.replace(it, "") }
        return elements(s, "t").joinToString("") { unescape(it.inner.orEmpty()) }
    }

    fun unescape(s: String): String {
        if ('&' !in s) return s
        val sb = StringBuilder(s.length); var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '&') {
                val semi = s.indexOf(';', i)
                if (semi > i && semi - i <= 10) {
                    val ent = s.substring(i + 1, semi)
                    val rep: String? = when {
                        ent == "amp" -> "&"; ent == "lt" -> "<"; ent == "gt" -> ">"; ent == "quot" -> "\""; ent == "apos" -> "'"
                        ent.startsWith("#x") || ent.startsWith("#X") -> ent.substring(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
                        ent.startsWith("#") -> ent.substring(1).toIntOrNull()?.let { String(Character.toChars(it)) }
                        else -> null
                    }
                    if (rep != null) { sb.append(rep); i = semi + 1; continue }
                }
            }
            sb.append(ch); i++
        }
        return sb.toString()
    }

    /** Excel's _x000D_ escapes and Windows line ends. */
    private val XESC = Regex("_x([0-9A-Fa-f]{4})_")
    private fun clean(s: String) = XESC.replace(s) { m -> m.groupValues[1].toInt(16).toChar().toString() }
        .replace("\r\n", "\n").replace('\r', '\n')

    private fun utf8(b: ByteArray): String {
        val s = String(b, Charsets.UTF_8)
        return if (s.startsWith('﻿')) s.substring(1) else s
    }
}
