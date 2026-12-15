package com.longestpipe.tlp.notices

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NoticeRulesTest {
    private fun e(pkg: String, t: Long, ongoing: Boolean = false, summary: Boolean = false) = NoticeRules.Entry(pkg, ongoing, summary, t)

    @Test fun groupsByAppNewestFirstSkippingOngoingSummariesAndSelf() {
        val g = NoticeRules.groups(listOf(
            e("com.whatsapp", 100), e("com.whatsapp", 300), e("com.whatsapp", 50, summary = true),
            e("com.spotify.music", 999, ongoing = true),
            e("com.google.android.gm", 200),
            e("com.longestpipe.tlp", 500),
        ), "com.longestpipe.tlp") { it.substringAfterLast('.') }
        assertEquals(listOf("whatsapp" to 2, "gm" to 1), g.map { it.label to it.count })
    }

    @Test fun pageJsonCarriesOnlyLabelsAndCounts() {
        val json = NoticeRules.pageJson(listOf(NoticeGroup("com.whatsapp", "WhatsApp", 150, 1)))
        val o = JSONArray(json).getJSONObject(0)
        assertEquals("WhatsApp", o.getString("app")); assertEquals(99, o.getInt("count"))
        assertFalse(json.contains("com.whatsapp"))
    }
}
