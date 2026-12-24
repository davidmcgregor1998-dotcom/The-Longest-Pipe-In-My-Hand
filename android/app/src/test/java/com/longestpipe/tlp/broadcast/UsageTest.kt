package com.longestpipe.tlp.broadcast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageTest {
    private fun ev(p: String, k: Usage.Kind, t: Long) = Usage.Event(p, k, t)

    @Test fun foregroundTimeAddsPairsClipsToTodayAndCountsAnOpenSession() {
        val list = listOf(
            ev("insta", Usage.Kind.START, 50), ev("insta", Usage.Kind.STOP, 160),     // started before midnight (100): counts 60
            ev("tiktok", Usage.Kind.START, 200), ev("tiktok", Usage.Kind.STOP, 260),  // 60
            ev("insta", Usage.Kind.START, 300),                                       // still open at 400: 100
        )
        assertEquals(220L, Usage.foregroundMs(list, from = 100, to = 400))
    }

    @Test fun moreScrollingMeansLongerPrayer() {
        assertEquals(0, Usage.level(0)); assertEquals(1, Usage.level(10)); assertEquals(2, Usage.level(45))
        assertEquals(3, Usage.level(90)); assertEquals(4, Usage.level(500))
        for (i in 1 until 5) {
            assertTrue(Usage.READ_SECONDS[i] > Usage.READ_SECONDS[i - 1])
            assertTrue(Usage.CODE_WORDS[i] > Usage.CODE_WORDS[i - 1])
        }
        assertEquals(1f, Usage.cost(240), 0f); assertEquals(0.5f, Usage.cost(60), 1e-6f)
    }

    @Test fun codeComesFromThePrayerAndMatchesLoosely() {
        val text = "Give us this day our daily bread. And forgive us our debts, as we forgive our debtors."
        val (cue, answer) = Usage.code(text, 3, seed = 4)!!
        val w = Usage.words(text).map(Usage::norm)
        val c = Usage.words(cue).map(Usage::norm); val a = Usage.words(answer).map(Usage::norm)
        assertEquals(3, a.size)
        assertTrue((0..w.size - c.size - 3).any { w.subList(it, it + c.size) == c && w.subList(it + c.size, it + c.size + 3) == a })
        assertTrue(Usage.matches(answer.uppercase() + "  ", answer))
        assertTrue(Usage.matches("our daily, bread", "our daily bread"))
        assertFalse(Usage.matches("our daily", "our daily bread"))
        assertFalse(Usage.matches("", "our daily bread"))
        assertNotNull(Usage.code(text, 10, 99))
        assertEquals(null, Usage.code("too short", 5, 0))
    }

    @Test fun apostrophesHyphensAndAccentsDontTripItUp() {
        assertTrue(Usage.matches("the Lord's prayer", "the Lord’s prayer"))   // straight vs curly
        assertTrue(Usage.matches("thy kingdom", "thy  kingdom,"))
        assertTrue(Usage.matches("everlasting life", "ever-lasting life"))
        assertTrue(Usage.matches("o er the", "o’er the"))
        assertTrue(Usage.matches("dhimahi", "dhīmahi"))
        assertFalse(Usage.matches("the lords prayers", "the Lord’s prayer"))
        assertTrue(Usage.typeable("Our Father, which art in heaven")); assertTrue(Usage.typeable("Om bhūr bhuvaḥ svaḥ"))
        assertFalse(Usage.typeable("بِسْمِ ٱللَّٰهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"))
    }

    @Test fun theCueOccursOnlyOnceSoTheAnswerIsUnambiguous() {
        val litany = "Lord have mercy. Christ have mercy. Lord have mercy upon us all. Lord have mercy on the sick and the dying tonight."
        for (seed in 0L..40L) {
            val (cue, _) = Usage.code(litany, 2, seed)!!
            val c = Usage.words(cue).map(Usage::norm); val w = Usage.words(litany).map(Usage::norm)
            assertEquals("cue '$cue' seed $seed", 1, (0..w.size - c.size).count { w.subList(it, it + c.size) == c })
        }
    }
}

class PrayerBookTest {
    private val json = java.io.File("src/main/assets/prayers/longest_pipe_prayers.json").readText()

    @Test fun bundledBookParsesAndOnlyTextEntriesCanBeSummoned() {
        val all = com.longestpipe.tlp.love.PrayerBook.parse(json)
        assertEquals(81, all.size)
        assertTrue(all.count { it.hasText } >= 50)
        val withText = all.filter { it.hasText }
        assertTrue(withText.size >= 20)
        assertTrue(all.first().title.isNotBlank())
        // enough long ones for the Broadcast gate's codes
        assertTrue(withText.count { Usage.words(it.text).size >= 25 } >= 8)
    }

    @Test fun pickNeverRepeatsTheLastOne() {
        val l = listOf(1, 2, 3, 4)
        val r = java.util.Random(7)
        repeat(200) { val last = it % 4; assertTrue(com.longestpipe.tlp.love.PrayerBook.pick(l, last, r) != last) }
        assertEquals(0, com.longestpipe.tlp.love.PrayerBook.pick(listOf(1), 0, r))
    }
}

class PrayerSheetTest {
    @Test fun readsTheMasterSheetAndMergesByIdWithoutLosingTheBook() {
        val sheet = javaClass.classLoader!!.getResourceAsStream("prayer-sheet-fixture.xlsx")!!.use { com.longestpipe.tlp.love.PrayerSheet.parse(it) }
        assertEquals(listOf("P001", "P900", "P901"), sheet.map { it.id })
        assertEquals("Line one\nline two", sheet[0].text)
        assertTrue(sheet[0].favourite); assertEquals(listOf("a", "b"), sheet[0].themes)
        assertFalse(sheet[2].hasText)
        val book = com.longestpipe.tlp.love.PrayerBook.parse(java.io.File("src/main/assets/prayers/longest_pipe_prayers.json").readText())
        val merged = com.longestpipe.tlp.love.PrayerBook.merge(book, sheet)
        assertEquals(book.size + 2, merged.size)
        val p1 = merged.first { it.id == "P001" }
        assertEquals("Override title", p1.title); assertTrue(p1.private); assertEquals(book[0].kind, p1.kind)
        assertTrue(merged.first { it.id == "P900" }.visit)
        assertEquals(1, com.longestpipe.tlp.love.PrayerSheet.colIndex("B7")); assertEquals(26, com.longestpipe.tlp.love.PrayerSheet.colIndex("AA12"))
    }
}

class PrayerSheetRealFormatTest {
    /** Same zip/XML layout as "Prayer Collection Edition III" (x: prefixes, BOM, absolute rel targets), one public-domain row. */
    @Test fun readsPrefixedSpreadsheetMl() {
        val sheet = javaClass.classLoader!!.getResourceAsStream("prayer-sheet-prefixed.xlsx")!!.use { com.longestpipe.tlp.love.PrayerSheet.parse(it) }
        assertEquals(listOf("P001"), sheet.map { it.id })
        assertTrue(sheet[0].text.startsWith("Our Father"))
        assertEquals("KJV Matthew 6:9–13", sheet[0].textStatus)
    }
}
