package com.longestpipe.tlp.love

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Soft, distinct pulses so a practice can be followed with eyes closed. */
class Haptics(context: Context) {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)

    val available: Boolean get() = vibrator?.hasVibrator() == true

    private fun play(timings: LongArray, amps: IntArray) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val a = if (v.hasAmplitudeControl()) amps else IntArray(amps.size) { if (amps[it] > 0) VibrationEffect.DEFAULT_AMPLITUDE else 0 }
        v.vibrate(VibrationEffect.createWaveform(timings, a, -1))
    }

    /** One rounded swell: breathe in. */
    fun inhale() = play(longArrayOf(0, 140), intArrayOf(0, 90))
    /** A tiny tick: hold. */
    fun hold() = play(longArrayOf(0, 25), intArrayOf(0, 60))
    /** Two soft taps: breathe out. */
    fun exhale() = play(longArrayOf(0, 55, 110, 55), intArrayOf(0, 80, 0, 80))
    /** One gentle pulse: next prompt. */
    fun next() = play(longArrayOf(0, 70), intArrayOf(0, 70))
    /** Three slow pulses: finished. */
    fun done() = play(longArrayOf(0, 90, 220, 90, 220, 90), intArrayOf(0, 80, 0, 80, 0, 80))

    fun phase(p: Phase) = when (p) {
        Phase.IN -> inhale()
        Phase.HOLD_IN, Phase.HOLD_OUT -> hold()
        Phase.OUT -> exhale()
    }

    fun stop() { vibrator?.cancel() }
}
