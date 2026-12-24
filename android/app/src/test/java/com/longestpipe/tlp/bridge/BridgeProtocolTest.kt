package com.longestpipe.tlp.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeProtocolTest {

    private fun accepted(json: String): BridgeAction {
        val r = BridgeProtocol.parse(json)
        assertTrue("expected Accepted for $json but got $r", r is ParseResult.Accepted)
        return (r as ParseResult.Accepted).action
    }

    private fun rejected(json: String?) {
        val r = BridgeProtocol.parse(json)
        assertTrue("expected Rejected for $json but got $r", r is ParseResult.Rejected)
    }

    @Test fun openAppWithoutPackageShowsList() {
        assertEquals(BridgeAction.OpenAppList, accepted("""{"version":1,"type":"openApp","payload":{}}"""))
    }

    @Test fun missingPayloadIsEmptyPayload() {
        assertEquals(BridgeAction.OpenAppList, accepted("""{"version":1,"type":"openApp"}"""))
    }

    @Test fun openAppWithValidPackage() {
        assertEquals(
            BridgeAction.OpenApp("com.android.dialer"),
            accepted("""{"version":1,"type":"openApp","payload":{"package":"com.android.dialer"}}"""),
        )
    }

    @Test fun openAppRejectsNonPackageStrings() {
        listOf(
            "dialer",
            "com.android.dialer/.Main",
            "https://example.com",
            "com..double",
            "1com.start.digit",
            "com.android.dialer; rm -rf /",
            "",
        ).forEach { rejected("""{"version":1,"type":"openApp","payload":{"package":${org.json.JSONObject.quote(it)}}}""") }
    }

    @Test fun openAppRejectsNonStringPackage() {
        rejected("""{"version":1,"type":"openApp","payload":{"package":42}}""")
    }

    @Test fun broadcastMinutesFromPrototype() {
        listOf(10, 20, 30).forEach {
            assertEquals(BridgeAction.Broadcast(it), accepted("""{"version":1,"type":"broadcast","payload":{"minutes":$it}}"""))
        }
    }

    @Test fun broadcastRejectsOutOfRangeOrNonInteger() {
        rejected("""{"version":1,"type":"broadcast","payload":{"minutes":0}}""")
        rejected("""{"version":1,"type":"broadcast","payload":{"minutes":999}}""")
        rejected("""{"version":1,"type":"broadcast","payload":{"minutes":"10"}}""")
        rejected("""{"version":1,"type":"broadcast","payload":{"minutes":10.5}}""")
        rejected("""{"version":1,"type":"broadcast","payload":{}}""")
    }

    @Test fun mockTypesAccepted() {
        assertEquals(BridgeAction.Capture(null), accepted("""{"version":1,"type":"capture","payload":{}}"""))
        assertEquals(BridgeAction.OpenArchive, accepted("""{"version":1,"type":"openArchive","payload":{}}"""))
        assertEquals(BridgeAction.Assistant, accepted("""{"version":1,"type":"assistant","payload":{}}"""))
    }

    @Test fun captureModesFromFirstMetre() {
        assertEquals(BridgeAction.Capture("voice"), accepted("""{"version":1,"type":"capture","payload":{"mode":"voice"}}"""))
        rejected("""{"version":1,"type":"capture","payload":{"mode":"video"}}""")
        rejected("""{"version":1,"type":"capture","payload":{"mode":"camera"}}""")
        rejected("""{"version":1,"type":"capture","payload":{"mode":42}}""")
        rejected("""{"version":1,"type":"capture","payload":{"mode":"VOICE"}}""")
        assertEquals(BridgeAction.Capture("note"), accepted("""{"version":1,"type":"capture","payload":{"mode":"note"}}"""))
    }

    @Test fun openEssentialClosedAllowlist() {
        listOf("camera", "messages", "calls").forEach {
            assertEquals(BridgeAction.OpenEssential(it), accepted("""{"version":1,"type":"openEssential","payload":{"target":"$it"}}"""))
        }
        listOf("settings", "com.android.camera", "Camera", "", "calls;rm").forEach {
            rejected("""{"version":1,"type":"openEssential","payload":{"target":${org.json.JSONObject.quote(it)}}}""")
        }
        rejected("""{"version":1,"type":"openEssential","payload":{}}""")
        rejected("""{"version":1,"type":"openEssential","payload":{"target":["camera"]}}""")
    }

    @Test fun openNoticesTakesNoPayload() {
        assertEquals(BridgeAction.OpenNotices, accepted("""{"version":1,"type":"openNotices","payload":{}}"""))
        rejected("""{"version":1,"type":"openNotices","payload":{"package":"com.whatsapp"}}""")
    }

    @Test fun openLoveClosedTargets() {
        for (t in listOf("breathe", "move", "glow", "prayers", "prayer")) {
            assertEquals(BridgeAction.OpenLove(t), accepted("""{"version":1,"type":"openLove","payload":{"target":"$t"}}"""))
        }
        rejected("""{"version":1,"type":"openLove","payload":{"target":"archive"}}""")
        rejected("""{"version":1,"type":"openLove","payload":{"target":"glow","minutes":5}}""")
        rejected("""{"version":1,"type":"openLove","payload":{}}""")
    }

    @Test fun openMusicServiceAllowlistOnly() {
        for (id in listOf("spotify", "bandcamp", "nts", "soundcloud")) {
            assertEquals(BridgeAction.OpenMusicService(id), accepted("""{"version":1,"type":"openMusicService","payload":{"service":"$id"}}"""))
        }
        rejected("""{"version":1,"type":"openMusicService","payload":{"service":"com.spotify.music"}}""")
        rejected("""{"version":1,"type":"openMusicService","payload":{"service":"https://evil.example"}}""")
        rejected("""{"version":1,"type":"openMusicService","payload":{"service":"Spotify"}}""")
        rejected("""{"version":1,"type":"openMusicService","payload":{"service":"spotify","package":"x.y"}}""")
        rejected("""{"version":1,"type":"openMusicService","payload":{}}""")
    }

    @Test fun openMusicClosedTargets() {
        assertEquals(BridgeAction.OpenMusic("player"), accepted("""{"version":1,"type":"openMusic","payload":{"target":"player"}}"""))
        assertEquals(BridgeAction.OpenMusic("recordings"), accepted("""{"version":1,"type":"openMusic","payload":{"target":"recordings"}}"""))
        rejected("""{"version":1,"type":"openMusic","payload":{"target":"spotify"}}""")
        rejected("""{"version":1,"type":"openMusic","payload":{"target":"com.spotify.music"}}""")
        rejected("""{"version":1,"type":"openMusic","payload":{}}""")
    }

    @Test fun inspirationTakesNoPayload() {
        assertEquals(BridgeAction.OpenInspiration, accepted("""{"version":1,"type":"inspiration","payload":{}}"""))
        assertEquals(BridgeAction.OpenInspiration, accepted("""{"version":1,"type":"inspiration"}"""))
        rejected("""{"version":1,"type":"inspiration","payload":{"path":"/sdcard/DCIM"}}""")
    }

    @Test fun envelopeValidation() {
        rejected(null)
        rejected("")
        rejected("not json")
        rejected("[]")
        rejected("""{"type":"openApp","payload":{}}""")
        rejected("""{"version":2,"type":"openApp","payload":{}}""")
        rejected("""{"version":"1","type":"openApp","payload":{}}""")
        rejected("""{"version":1,"payload":{}}""")
        rejected("""{"version":1,"type":"shell","payload":{"cmd":"ls"}}""")
        rejected("""{"version":1,"type":"openApp","payload":"com.android.dialer"}""")
    }

    @Test fun oversizedMessageRejected() {
        val big = "x".repeat(BridgeProtocol.MAX_MESSAGE_CHARS)
        rejected("""{"version":1,"type":"capture","payload":{"pad":"$big"}}""")
    }
}

class MorningStepProtocolTest {
    @org.junit.Test fun morningStepAcceptsOnlyItsStages() {
        val ok = BridgeProtocol.parse("""{"version":1,"type":"morningStep","payload":{"stage":"pages"}}""")
        org.junit.Assert.assertEquals(ParseResult.Accepted(BridgeAction.MorningStep("pages")), ok)
        for (bad in listOf("""{"stage":"sleep"}""", """{}""", """{"stage":"pages","skip":true}"""))
            org.junit.Assert.assertTrue(BridgeProtocol.parse("""{"version":1,"type":"morningStep","payload":$bad}""") is ParseResult.Rejected)
    }
}
