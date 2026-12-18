package com.longestpipe.tlp.love

/**
 * The L room ("Love"): breathing, guided movement, the crown-light meditation and the prayer folder.
 * Pure timing and scripts, no Android types, so they are unit-tested.
 */
enum class Phase(val word: String) { IN("in"), HOLD_IN("hold"), OUT("out"), HOLD_OUT("hold") }

data class Step(val phase: Phase, val seconds: Int)

enum class BreathPattern(val id: String, val label: String, val detail: String, val steps: List<Step>) {
    SLOW("slow", "SLOW EVEN", "5 in · 5 out", listOf(Step(Phase.IN, 5), Step(Phase.OUT, 5))),
    BOX("box", "BOX", "4 in · 4 hold · 4 out · 4 hold",
        listOf(Step(Phase.IN, 4), Step(Phase.HOLD_IN, 4), Step(Phase.OUT, 4), Step(Phase.HOLD_OUT, 4))),
    FOUR_SEVEN_EIGHT("478", "4-7-8", "4 in · 7 hold · 8 out, for winding down",
        listOf(Step(Phase.IN, 4), Step(Phase.HOLD_IN, 7), Step(Phase.OUT, 8)));

    val cycleMs: Long get() = steps.sumOf { it.seconds } * 1000L

    companion object {
        fun byId(id: String?): BreathPattern = entries.firstOrNull { it.id == id } ?: SLOW
    }
}

object Breath {
    /** Where a session is at [elapsedMs]: which step, its phase, progress through it (0..1) and cycle number. */
    data class Position(val step: Int, val phase: Phase, val progress: Float, val cycle: Int, val stepRemainingMs: Long)

    fun at(p: BreathPattern, elapsedMs: Long): Position {
        val t = elapsedMs.coerceAtLeast(0)
        val cycle = (t / p.cycleMs).toInt()
        var r = t % p.cycleMs
        p.steps.forEachIndexed { i, s ->
            val len = s.seconds * 1000L
            if (r < len) return Position(i, s.phase, r.toFloat() / len, cycle, len - r)
            r -= len
        }
        val last = p.steps.last()
        return Position(p.steps.lastIndex, last.phase, 1f, cycle, 0)
    }

    /** Whole cycles that fit the chosen minutes (at least one), so a session always ends on an out-breath. */
    fun cycles(p: BreathPattern, minutes: Int): Int =
        ((minutes * 60_000L) / p.cycleMs).toInt().coerceAtLeast(1)

    /** Ring size 0..1: grows on the in-breath, rests full on hold, shrinks on the out-breath, rests small after. */
    fun size(pos: Position): Float {
        val e = ease(pos.progress)
        return when (pos.phase) {
            Phase.IN -> e
            Phase.HOLD_IN -> 1f
            Phase.OUT -> 1f - e
            Phase.HOLD_OUT -> 0f
        }
    }

    private fun ease(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return (1f - kotlin.math.cos(Math.PI * c).toFloat()) / 2f
    }
}

data class Prompt(val text: String, val seconds: Int)

enum class Guided(val id: String, val label: String, val detail: String, val prompts: List<Prompt>) {
    MOVE("move", "MOVE", "Gentle somatic movement, standing or seated. Go slowly; skip anything that doesn't feel right.", listOf(
        Prompt("Stand or sit tall. Feel your feet on the floor.", 30),
        Prompt("Lift your shoulders up to your ears, and let them drop. Again, slowly.", 30),
        Prompt("Roll your head gently to one side, then the other. Small, slow circles.", 40),
        Prompt("Sway side to side from your ankles, like seaweed in water.", 40),
        Prompt("Shake out your hands, then your arms. Let the shake travel through you.", 30),
        Prompt("Twist gently left and right. Let your arms swing loose.", 40),
        Prompt("Reach up tall as you breathe in. Let your arms float down as you breathe out.", 30),
        Prompt("Bounce softly in your knees. Let your jaw go loose.", 30),
        Prompt("Rest a hand on your chest. Feel it rise and fall.", 30),
        Prompt("Stillness. Notice how your body feels now.", 20),
    )),
    GLOW("glow", "GLOW", "Crown-light meditation. Sit comfortably; you can keep your eyes closed, the voice and a soft buzz guide you.", listOf(
        Prompt("Sit comfortably. Close your eyes, and let your breathing slow down.", 40),
        Prompt("Imagine a small point of light, just above the top of your head.", 40),
        Prompt("Let it glow warmer and brighter. The size of a coin, then the size of your palm.", 45),
        Prompt("Feel the light resting on the crown of your head. Soft, and warm.", 45),
        Prompt("With each breath in, it glows a little brighter.", 45),
        Prompt("Let it pour slowly down over your forehead, your eyes, your jaw. Everything softens.", 45),
        Prompt("Down through your neck and shoulders, and into your chest.", 45),
        Prompt("Into your arms and hands. Your belly. Your legs, all the way to your feet.", 50),
        Prompt("You're filled with light, from the crown of your head to the floor.", 45),
        Prompt("Let the light gather back into a small glow above your head.", 30),
        Prompt("Take a deeper breath. When you're ready, open your eyes.", 20),
    ));

    val totalSeconds: Int get() = prompts.sumOf { it.seconds }

    /** Index of the prompt at [elapsedMs] and the time left in it, or null when the routine is over. */
    fun at(elapsedMs: Long): Pair<Int, Long>? {
        var r = elapsedMs.coerceAtLeast(0)
        prompts.forEachIndexed { i, p ->
            val len = p.seconds * 1000L
            if (r < len) return i to (len - r)
            r -= len
        }
        return null
    }

    /** Elapsed time at which prompt [index] starts (used by SKIP). */
    fun startOf(index: Int): Long = prompts.take(index.coerceIn(0, prompts.size)).sumOf { it.seconds } * 1000L

    companion object {
        fun byId(id: String?): Guided? = entries.firstOrNull { it.id == id }
    }
}
