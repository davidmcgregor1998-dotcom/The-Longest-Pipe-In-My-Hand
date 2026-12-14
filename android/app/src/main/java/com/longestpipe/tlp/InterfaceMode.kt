package com.longestpipe.tlp

import android.content.Context

/**
 * Which page the home screen shows. Classic is the default and always the way back.
 * Experimental interfaces are opt-in from the Apps chamber and from the fallback screen.
 */
enum class InterfaceMode(val label: String, val path: String, val experimental: Boolean) {
    CLASSIC("CLASSIC PIPE", "index.html", false),
    FIRST_METRE("FIRST METRE (EXPERIMENT)", "first-metre/index.html", true),
    HOME_V03("CAPTURE HOME v0.3 (EXPERIMENT)", "first-metre/home-v03.html", true);

    companion object {
        private const val PREFS = "tlp"
        private const val KEY = "interface"

        fun get(context: Context): InterfaceMode {
            val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            return entries.firstOrNull { it.name == name } ?: CLASSIC
        }

        fun set(context: Context, mode: InterfaceMode) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, mode.name).apply()
        }
    }
}
