package com.longestpipe.tlp.morning

import com.longestpipe.tlp.bridge.BridgeAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MorningRulesTest {
    @Test fun windowIncludingMidnightCrossing() {
        assertTrue(MorningRules.inWindow(4 * 60, 240, 720)); assertTrue(MorningRules.inWindow(719, 240, 720))
        assertFalse(MorningRules.inWindow(720, 240, 720)); assertFalse(MorningRules.inWindow(239, 240, 720))
        assertTrue(MorningRules.inWindow(23 * 60, 22 * 60, 2 * 60)); assertTrue(MorningRules.inWindow(60, 22 * 60, 2 * 60))
        assertFalse(MorningRules.inWindow(12 * 60, 22 * 60, 2 * 60)); assertFalse(MorningRules.inWindow(300, 300, 300))
    }

    @Test fun aWindowAcrossMidnightBelongsToTheDayItStarted() {
        val c = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 18, 1, 30) }
        assertEquals("2026-12-17", MorningRules.dayKey(c, 22 * 60, 2 * 60))
        assertEquals("2026-12-18", MorningRules.dayKey(c, 4 * 60, 12 * 60))
    }

    @Test fun stepsGoInOrderAndOnlyAfterTheirTime() {
        val s = MorningRules.State("d", 0, 1_000)
        assertNull(MorningRules.advance(s, "water", 999_999))                // not the current step
        assertNull(MorningRules.advance(s, "movement", 1_000 + 59_000))       // too soon
        val w = MorningRules.advance(s, "movement", 1_000 + 60_000)!!
        assertEquals(1, w.stage); assertEquals(61_000, w.since)
        val p = MorningRules.advance(w, "water", 61_000 + 30_000)!!
        assertNull(MorningRules.advance(p, "pages", 91_000 + 599_000))
        assertEquals(MorningRules.DONE, MorningRules.advance(p, "pages", 91_000 + 600_000)!!.stage)
        assertNull(MorningRules.advance(MorningRules.State("d", 0, 0), "movement", 10_000_000)) // never shown: clock not started
    }

    @Test fun onlyPhoneNotesAndCameraDuringTheMorning() {
        assertTrue(MorningRules.permits(BridgeAction.OpenEssential("calls")))
        assertTrue(MorningRules.permits(BridgeAction.OpenEssential("camera")))
        assertFalse(MorningRules.permits(BridgeAction.OpenEssential("messages")))
        assertTrue(MorningRules.permits(BridgeAction.Capture("note"))); assertTrue(MorningRules.permits(BridgeAction.Capture(null)))
        assertFalse(MorningRules.permits(BridgeAction.Capture("voice")))
        assertTrue(MorningRules.permits(BridgeAction.MorningStep("water")))
        for (a in listOf(BridgeAction.OpenAppList, BridgeAction.OpenInspiration, BridgeAction.Assistant, BridgeAction.Broadcast(10),
                BridgeAction.OpenApp("com.instagram.android"), BridgeAction.OpenLove("prayer"), BridgeAction.OpenNotices))
            assertFalse(a.toString(), MorningRules.permits(a))
    }
}
