package com.longestpipe.tlp.love

/** One short, self-contained clip for each timed cue. No voice service is needed. */
enum class GuideVoice(val folder: String) {
    EMMA("bf_emma"), GEORGE("bm_george"), OFF("");

    fun clip(routine: Guided, index: Int): String? {
        if (this == OFF || index !in routine.prompts.indices) return null
        val number = (index + 1).toString().padStart(2, '0')
        return "guides/$folder/${routine.id}_$number.ogg"
    }

    companion object {
        fun selected(enabled: Boolean, saved: String?): GuideVoice = when {
            !enabled -> OFF
            saved == GEORGE.name -> GEORGE
            else -> EMMA
        }
    }
}
