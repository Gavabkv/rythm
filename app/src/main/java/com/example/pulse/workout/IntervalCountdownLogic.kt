package com.example.pulse.workout

class IntervalCountdownLogic {

    private val fired = mutableSetOf<Int>()

    fun onTick(
        nowMs: Long,
        intervalStartedAt: Long,
        durationSeconds: Int?,
        nextIntervalName: String? = null,
        nextRepeat: String? = null
    ): String? {
        if (durationSeconds == null) return null
        val remainingSec = durationSeconds - ((nowMs - intervalStartedAt) / 1000).toInt()
        var announce: Step? = null
        for (step in STEPS) {
            if (step.seconds >= durationSeconds) continue
            if (remainingSec <= step.seconds && fired.add(step.seconds) && announce == null) {
                announce = step
            }
        }
        return announce?.let { step ->
            val base = if (step.bare) step.label else "До конца интервала ${step.label}"
            if (step.seconds == 30 && nextIntervalName != null) {
                val repeat = if (nextRepeat != null) " — $nextRepeat" else ""
                "$base. Следующий интервал $nextIntervalName$repeat"
            } else {
                base
            }
        }
    }

    fun reset() {
        fired.clear()
    }

    private data class Step(val seconds: Int, val label: String, val bare: Boolean = false)

    companion object {
        private val STEPS = listOf(
            Step(3600, "1 час"),
            Step(1800, "30 минут"),
            Step(600, "10 минут"),
            Step(300, "5 минут"),
            Step(120, "2 минуты"),
            Step(60, "1 минута"),
            Step(30, "30 секунд"),
            Step(15, "пятнадцать", bare = true),
            Step(10, "десять", bare = true),
            Step(5, "пять", bare = true),
            Step(4, "четыре", bare = true),
            Step(3, "три", bare = true),
            Step(2, "два", bare = true),
            Step(1, "один", bare = true)
        )
    }
}