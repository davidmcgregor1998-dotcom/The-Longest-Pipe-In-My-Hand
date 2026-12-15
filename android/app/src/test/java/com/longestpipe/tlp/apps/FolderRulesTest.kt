package com.longestpipe.tlp.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderRulesTest {
    @Test fun androidCategoryWinsThenNameThenOther() {
        assertEquals("Music & audio", FolderRules.auto("com.example.player", 1))
        assertEquals("Social", FolderRules.auto("com.example.x", 4))
        assertEquals("Messages", FolderRules.auto("com.whatsapp", -1))
        assertEquals("Music & audio", FolderRules.auto("com.ntslive.ntsradio", -1))
        assertEquals("AI", FolderRules.auto("com.openai.chatgpt", -1))
        assertEquals("Other", FolderRules.auto("uk.co.something", -1))
    }

    @Test fun manualMovesOverrideAutoAndOrderIsFavouritesFirstOtherLast() {
        val apps = listOf("com.whatsapp", "com.spotify.music", "uk.co.thing")
        val g = FolderRules.group(apps, { it }, { FolderRules.auto(it, -1) }, mapOf("com.spotify.music" to FolderRules.FAVOURITES))
        assertEquals(listOf("com.spotify.music"), g[FolderRules.FAVOURITES])
        assertEquals(listOf("com.whatsapp"), g["Messages"])
        assertEquals(listOf("Favourites", "Messages", "Zines", "Other"), FolderRules.order(listOf("Other", "Zines", "Messages", "Favourites")))
    }

    @Test fun folderNamesAreTidied() {
        assertEquals("Late night", FolderRules.clean("  Late   night "))
        assertEquals(28, FolderRules.clean("x".repeat(60)).length)
    }
}
