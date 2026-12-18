package com.longestpipe.tlp.apps

import android.content.Context

/**
 * Apps for making music, shown in the Making room. Known instruments are found by package or by
 * name (so a re-published app with a new package still turns up); David can add or remove any
 * other app with a long press in Apps.
 */
object MakingRules {
    /** package → name; names double as label keywords. */
    val KNOWN = linkedMapOf(
        "com.elf.koalasampler" to "Koala Sampler",
        "com.iglesiaintermedia.mobmuplat" to "MobMuPlat",
        "cx.mccormick.pddroidparty" to "PdDroidParty",
        "com.singlecellsoftware.caustic" to "Caustic",
        "com.planeth.rhythm" to "G-Stomper Rhythm",
        "com.planeth.gstompercommon" to "G-Stomper Studio",
        "nightradio.sunvox" to "SunVox",
        "nightradio.sunvoxlite" to "SunVox Lite",
        "com.imaginando.drc" to "DRC",
        "com.bandlab.bandlab" to "BandLab",
        "com.imageline.FLM" to "FL Studio Mobile",
        "com.extreamsd.aemobile" to "Audio Evolution Mobile",
        "com.extreamsd.aemobiledemo" to "Audio Evolution (trial)",
        // one-off, playful, phone-specific instruments
        "com.thiiird.fang" to "Fang Synth",
        "com.AffinityBlue.NodeBeat" to "NodeBeat",
        "com.AffinityBlue.NodeBeatFree" to "NodeBeat",
        "org.sensors2.osc" to "Sensors2OSC",
    )
    private val WORDS = listOf("koala", "mobmuplat", "droidparty", "caustic", "g-stomper", "sunvox", "fl studio", "audio evolution", "bandlab", "drc - polyphonic",
        "fang synth", "fyoumbox", "theremin", "kaossilator", "phonopaper", "pixitracker", "nature - oscillator", "virtual ans",
        "spectrumgen", "pixelwave", "fractal bits", "nodebeat", "sensors2osc", "pixilang")

    fun isMaking(pkg: String, label: String, added: Set<String>, removed: Set<String>): Boolean {
        if (pkg in removed) return false
        if (pkg in added || pkg in KNOWN) return true
        val l = label.lowercase()
        return WORDS.any { it in l }
    }
}

object MakingApps {
    private fun p(c: Context) = c.getSharedPreferences("tlp.making", Context.MODE_PRIVATE)
    fun added(c: Context): Set<String> = p(c).getStringSet("added", emptySet())!!
    fun removed(c: Context): Set<String> = p(c).getStringSet("removed", emptySet())!!

    fun isMaking(c: Context, e: AppEntry) = MakingRules.isMaking(e.component.packageName, e.label, added(c), removed(c))

    fun set(c: Context, pkg: String, on: Boolean) {
        val a = added(c).toMutableSet(); val r = removed(c).toMutableSet()
        if (on) { a += pkg; r -= pkg } else { a -= pkg; r += pkg }
        p(c).edit().putStringSet("added", a).putStringSet("removed", r).apply()
    }

    /** Installed making apps, one per package, in a stable order. */
    fun installed(c: Context): List<AppEntry> {
        val a = added(c); val r = removed(c)
        return AppCatalog.load(c).filter { MakingRules.isMaking(it.component.packageName, it.label, a, r) }
            .distinctBy { it.component.packageName }.sortedBy { it.label.lowercase() }
    }
}
