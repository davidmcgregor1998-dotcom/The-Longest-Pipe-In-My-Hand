package com.longestpipe.tlp

import android.content.Context

/**
 * Which page the home screen shows. Capture home with the new housing (v0.4) is the
 * default; capture home v0.3 stays selectable as the fallback until v0.4 is accepted
 * on the Jelly Star. (Classic pipe and First Metre were retired on 14 Dec 2026; a
 * saved choice of either falls back to the default.)
 */
enum class InterfaceMode(val label: String, val path: String, val experimental: Boolean) {
    HOME_V04("CAPTURE HOME · NEW HOUSING (v0.4)", "first-metre/home-v04.html", true),
    HOME_V03("CAPTURE HOME · PREVIOUS (v0.3)", "first-metre/home-v03.html", true);

    companion object {
        private const val PREFS = "tlp"
        private const val KEY = "interface"
        val DEFAULT = HOME_V04

        fun get(context: Context): InterfaceMode {
            val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            return entries.firstOrNull { it.name == name } ?: DEFAULT
        }

        fun set(context: Context, mode: InterfaceMode) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, mode.name).apply()
        }
    }
}
