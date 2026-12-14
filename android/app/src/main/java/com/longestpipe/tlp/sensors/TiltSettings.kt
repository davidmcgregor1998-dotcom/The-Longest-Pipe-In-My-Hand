package com.longestpipe.tlp.sensors

import android.content.Context

/**
 * How native tilt is shaped before it reaches the page (issue #16 asks for device
 * calibration rather than more gain). Selectable from the Apps chamber so David can
 * compare on the Jelly Star.
 */
enum class TiltMode(val label: String) {
    /** Re-centres slowly on the holding angle (6 s) and multiplies movement by 2.5. */
    SHAPED("SHAPED · DRIFTS BACK TO CENTRE"),
    /** Centre is fixed where the phone was held when the home appeared; ×2.5; no drift. */
    STEADY("STEADY · FIXED CENTRE, NO DRIFT"),
    /** Exactly what a browser's deviceorientation would give (no centring, no gain). */
    RAW("RAW · UNSHAPED");

    fun next() = entries[(ordinal + 1) % entries.size]
}

object TiltSettings {
    private fun p(c: Context) = c.getSharedPreferences("tlp.tilt", Context.MODE_PRIVATE)
    fun mode(c: Context): TiltMode = p(c).getString("mode", null)?.let { n -> TiltMode.entries.firstOrNull { it.name == n } } ?: TiltMode.SHAPED
    fun setMode(c: Context, m: TiltMode) = p(c).edit().putString("mode", m.name).apply()
    fun diagnostic(c: Context): Boolean = p(c).getBoolean("diagnostic", false)
    fun setDiagnostic(c: Context, on: Boolean) = p(c).edit().putBoolean("diagnostic", on).apply()
}
