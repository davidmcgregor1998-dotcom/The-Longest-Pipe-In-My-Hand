package com.longestpipe.tlp.love

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GuideVoiceTest {
    @Test fun preservesSilenceOnUpgradeAndRemembersVoice() {
        assertEquals(GuideVoice.OFF, GuideVoice.selected(false, null))
        assertEquals(GuideVoice.OFF, GuideVoice.selected(false, "GEORGE"))
        assertEquals(GuideVoice.EMMA, GuideVoice.selected(true, null))
        assertEquals(GuideVoice.GEORGE, GuideVoice.selected(true, "GEORGE"))
    }

    @Test fun everyPromptHasItsOwnClipForBothReaders() {
        val paths = mutableSetOf<String>()
        for (routine in Guided.entries) {
            for (index in routine.prompts.indices) {
                assertNull(GuideVoice.OFF.clip(routine, index))
                for (voice in listOf(GuideVoice.EMMA, GuideVoice.GEORGE)) {
                    val path = requireNotNull(voice.clip(routine, index))
                    assertTrue(path, paths.add(path))
                    val file = File("src/main/assets", path)
                    assertTrue(path, file.length() > 4096)
                    file.inputStream().use {
                        assertEquals("OggS", String(it.readNBytes(4), Charsets.US_ASCII))
                    }
                }
            }
            assertNull(GuideVoice.EMMA.clip(routine, routine.prompts.size))
        }
        assertEquals(42, paths.size)
    }
}
