package com.longestpipe.tlp.airs

import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** Immutable private packs. A part becomes visible only after every byte is verified. */
class AirPacks(private val root: File) {
    companion object {
        private val HASH = Regex("[a-f0-9]{64}")
        val MIDI = Regex("[a-f0-9]{64}-(pilot|survey)\\.mid")
        private val AUDIO = Regex("[a-f0-9]{64}\\.m4a")
        private const val MB = 1_000_000L
    }

    private fun folder(part: Int) = File(root, "part-$part")
    fun parts() = (1..2).filter { File(folder(it), "catalogue.json").isFile }

    fun find(name: String): File? {
        if (name != "catalogue.json" && !MIDI.matches(name) && !AUDIO.matches(name)) return null
        return (1..2).map { File(folder(it), name) }.firstOrNull { it.isFile }
    }

    private fun ByteArray.digestHex() = joinToString("") { "%02x".format(it) }

    private fun copy(input: InputStream, output: OutputStream, limit: Long): Pair<Long, String> {
        val md = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(65536)
        var n = 0L
        while (true) {
            check(!Thread.currentThread().isInterrupted)
            val count = input.read(buffer)
            if (count < 0) break
            n += count
            require(n <= limit)
            md.update(buffer, 0, count)
            output.write(buffer, 0, count)
        }
        return n to md.digest().digestHex()
    }

    private data class Expected(val bytes: Long?, val hash: String)

    @Synchronized
    fun install(input: InputStream, progress: (Int, Int) -> Unit): Int {
        root.mkdirs()
        val temp = File(root, "incoming")
        temp.deleteRecursively()
        check(temp.mkdir())
        try {
            ZipInputStream(input.buffered(65536)).use { zip ->
                require(zip.nextEntry?.name == "part.txt")
                val part = zip.read() - '0'.code
                require(part in 1..2 && zip.read() == -1)
                require(zip.nextEntry?.name == "catalogue.json")
                val index = File(temp, "catalogue.json")
                index.outputStream().use { copy(zip, it, 6 * MB) }
                find(index.name)?.let { require(it.readBytes().contentEquals(index.readBytes())) }
                val doc = JSONObject(index.readText())
                require(doc.getString("format") == "lost-airs-1")
                val entries = doc.getJSONArray("entries")
                require(entries.length() in 1..5000)
                val expected = mutableMapOf<String, Expected>()
                val ids = mutableSetOf<String>()
                val hashes = mutableSetOf<String>()
                var total = 0L
                for (i in 0 until entries.length()) {
                    val item = entries.getJSONObject(i)
                    val hash = item.getString("sha256")
                    require(HASH.matches(hash) && hashes.add(hash) && ids.add(item.getString("id")))
                    require(item.getInt("part") in 1..2)
                    if (item.getInt("part") != part) continue
                    val size = item.getLong("bytes")
                    require(size in 1..80 * MB)
                    expected["audio/$hash.m4a"] = Expected(size, hash)
                    total += size
                    val midi = item.getJSONArray("midi")
                    require(midi.length() <= 2)
                    for (j in 0 until midi.length()) {
                        val entry = midi.getJSONObject(j)
                        val file = entry.getString("path")
                        require(MIDI.matches(file) && file.startsWith(hash))
                        val digest = entry.getString("sha256")
                        require(HASH.matches(digest))
                        require(expected.put("midi/$file", Expected(null, digest)) == null)
                    }
                }
                require(expected.isNotEmpty() && total <= 900 * MB)
                if (part in parts()) return part
                check(root.usableSpace > total + 12 * MB) { "space" }
                val count = expected.size
                var written = 0L
                while (true) {
                    val name = zip.nextEntry?.name ?: break
                    val spec = requireNotNull(expected.remove(name))
                    // Only names constructed from validated hex identifiers ever reach disk.
                    val out = File(temp, name.substringAfter('/'))
                    val (bytes, digest) = out.outputStream().use { copy(zip, it, spec.bytes ?: MB) }
                    require((spec.bytes == null || bytes == spec.bytes) && digest == spec.hash)
                    written += bytes
                    require(written < total + 10 * MB)
                    if (expected.size % 10 == 0) progress(count - expected.size, count)
                }
                require(expected.isEmpty())
                check(temp.renameTo(folder(part)))
                return part
            }
        } finally {
            temp.deleteRecursively()
        }
    }
}
