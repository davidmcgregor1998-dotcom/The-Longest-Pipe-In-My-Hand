package com.longestpipe.tlp.airs

import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

class AirPacksTest {
    private fun key(value: String) = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun pack(n: Int, bad: String = ""): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { z ->
            fun put(name: String, text: String) {
                z.putNextEntry(ZipEntry(name))
                z.write(text.toByteArray())
                z.closeEntry()
            }
            val rows = (1..2).joinToString(",") { i ->
                val h = key("tape$i")
                """{"part":$i,"id":"t$i","sha256":"$h","bytes":5,"midi":[{"path":"$h-pilot.mid","sha256":"${key("notes")}"}]}"""
            }
            put("part.txt", "$n")
            put("catalogue.json", """{"format":"lost-airs-1","entries":[$rows]}""")
            val h = key("tape$n")
            if (bad == "path") put("audio/../../other", "data")
            put("audio/$h.m4a", if (bad == "hash") "wrong" else "tape$n")
            if (bad != "missing") put("midi/$h-pilot.mid", "notes")
        }
        return bytes.toByteArray()
    }

    @Test fun importsInEitherOrderKeepsFirstOnFailureAndSurvivesReopen() {
        val root = Files.createTempDirectory("lost-airs").toFile()
        try {
            val reader = AirPacks(root)
            reader.install(pack(2).inputStream()) { _,_ -> }
            for (bad in listOf("missing","hash","path")) {
                assertTrue(runCatching { reader.install(pack(1,bad).inputStream()) { _,_ -> } }.isFailure)
                assertEquals(listOf(2), reader.parts())
                assertFalse(root.resolve("other").exists())
            }
            reader.install(pack(1).inputStream()) { _,_ -> }
            reader.install(pack(2).inputStream()) { _,_ -> }
            val reopened = AirPacks(root)
            assertEquals(listOf(1,2), reopened.parts())
            assertEquals("tape1", reopened.find(key("tape1") + ".m4a")!!.readText())
            assertEquals("notes", reopened.find(key("tape2") + "-pilot.mid")!!.readText())
            assertNull(reopened.find("../catalogue.json"))
        } finally { root.deleteRecursively() }
    }
}
