package com.longestpipe.tlp

import android.content.Context

/**
 * Which page the home screen shows. Capture home with the new housing (v0.4) is the
 * default; capture home v0.3 stays selectable as the fallback until v0.4 is accepted
 * on the Jelly Star. (Classic pipe and First Metre were retired on 14 Dec 2026; a
 * saved choice of either falls back to the default.)
 */
enum class InterfaceMode(
    val label: String,
    val path: String,
    val experimental: Boolean,
    /** Art files the page needs; the mode is offered only when they are packaged. */
    private val needs: List<String> = emptyList(),
) {
    HOME_V05(
        "CAPTURE HOME · PHOTO HOUSING (v0.5)", "first-metre/home-v05.html", true,
        listOf("first-metre/assets/housing-v05.webp", "first-metre/assets/housing-v05-connector.webp"),
    ),
    HOME_V04("CAPTURE HOME · VECTOR HOUSING (v0.4)", "first-metre/home-v04.html", true),
    HOME_V03("CAPTURE HOME · PREVIOUS (v0.3)", "first-metre/home-v03.html", true);

    fun available(context: Context): Boolean = needs.all {
        try { context.assets.open(it).close(); true } catch (_: java.io.IOException) { false }
    }

    companion object {
        private const val PREFS = "tlp"
        private const val KEY = "interface"
        private const val KEY_V05_ONCE = "interface_v05_default_applied"

        fun choices(context: Context): List<InterfaceMode> = entries.filter { it.available(context) }

        fun get(context: Context): InterfaceMode {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            // v0.5 became the default once its art shipped; move to it once, then respect choices.
            if (HOME_V05.available(context) && !prefs.getBoolean(KEY_V05_ONCE, false)) {
                prefs.edit().putString(KEY, HOME_V05.name).putBoolean(KEY_V05_ONCE, true).apply()
            }
            val name = prefs.getString(KEY, null)
            val stored = entries.firstOrNull { it.name == name }
            return stored?.takeIf { it.available(context) } ?: choices(context).first()
        }

        fun set(context: Context, mode: InterfaceMode) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, mode.name).apply()
        }
    }
}
