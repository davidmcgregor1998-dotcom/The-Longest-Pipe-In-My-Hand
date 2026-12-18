package com.longestpipe.tlp.apps

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MakingRulesTest {
    @Test fun knownPackagesNamesAndHisOwnChoices() {
        assertTrue(MakingRules.isMaking("com.elf.koalasampler", "Koala", emptySet(), emptySet()))
        assertTrue(MakingRules.isMaking("org.unknown.pkg", "MobMuPlat", emptySet(), emptySet()))   // found by name
        assertFalse(MakingRules.isMaking("com.spotify.music", "Spotify", emptySet(), emptySet()))
        assertTrue(MakingRules.isMaking("com.example.synth", "Synth", setOf("com.example.synth"), emptySet()))
        assertFalse(MakingRules.isMaking("com.elf.koalasampler", "Koala", emptySet(), setOf("com.elf.koalasampler")))
    }
}
