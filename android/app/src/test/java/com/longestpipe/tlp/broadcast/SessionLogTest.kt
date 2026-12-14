package com.longestpipe.tlp.broadcast

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SessionLogTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun appendsAndReadsNewestFirst() {
        val log = SessionLog(tmp.root.resolve("b/sessions.jsonl"))
        log.append(SessionLog.Session("Instagram", 20, 0L, 20 * 60_000L, SessionLog.Ended.TIME_UP))
        log.append(SessionLog.Session("Instagram", 10, 100_000_000L, 100_000_000L + 4 * 60_000L, SessionLog.Ended.FINISHED_EARLY))
        val r = log.recent()
        assertEquals(2, r.size)
        assertEquals(SessionLog.Ended.FINISHED_EARLY, r[0].ended)
        assertEquals(4, r[0].actualMinutes)
        assertEquals(20, r[1].actualMinutes)
    }

    @Test fun skipsCorruptLines() {
        val f = tmp.root.resolve("s.jsonl")
        f.writeText("not json\n{\"app\":\"X\",\"planned\":10,\"start\":0,\"end\":600000,\"ended\":\"TIME_UP\"}\n{\"app\":\"Y\"}\n")
        val r = SessionLog(f).recent()
        assertEquals(listOf("X"), r.map { it.app })
    }

    @Test fun emptyWhenNoFile() {
        assertEquals(0, SessionLog(tmp.root.resolve("none.jsonl")).recent().size)
    }
}
