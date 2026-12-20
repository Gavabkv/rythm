package com.example.pulse.workout

import java.util.Locale

/** Подписи порогов обратного отсчёта и шаблоны фраз (локализация), русские по умолчанию. */
data class CountdownPhrases(
    val labels: List<String> = DEFAULT_LABELS,
    val remainingTemplate: String = "До конца интервала %1\$s",
    val nextIntervalTemplate: String = "Следующий интервал %1\$s%2\$s",
    val repeatSuffixTemplate: String = " — %1\$s"
) {
    companion object {
        val DEFAULT_LABELS = listOf(
            "1 час", "30 минут", "10 минут", "5 минут", "2 минуты", "1 минута",
            "30 секунд", "пятнадцать", "десять", "пять", "четыре", "три", "два", "один"
        )
    }
}

class IntervalCountdownLogic(
    private val phrasesProvider: () -> CountdownPhrases = { CountdownPhrases() }
) {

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
        // Пороги идут от больших к малым. Объявляем ближайший достигнутый порог
        // (самый маленький, ещё не объявленный и не больший остатка времени) и отмечаем
        // только его: большой прыжок времени не должен съедать все пороги сразу.
        var announceSeconds: Int? = null
        for (step in STEP_SECONDS.asReversed()) {
            if (step >= durationSeconds) continue
            if (step !in fired && remainingSec <= step) {
                announceSeconds = step
                break
            }
        }
        if (announceSeconds == null) return null
        fired.add(announceSeconds)
        val step = announceSeconds ?: return null
        val phrases = phrasesProvider()
        val label = phrases.labels.getOrElse(STEP_SECONDS.indexOf(step)) {
            CountdownPhrases.DEFAULT_LABELS[STEP_SECONDS.indexOf(step)]
        }
        val locale = Locale.getDefault()
        val base = if (step in BARE_SECONDS) {
            label
        } else {
            String.format(locale, phrases.remainingTemplate, label)
        }
        return if (step == 30 && nextIntervalName != null) {
            val repeat = if (nextRepeat != null) {
                String.format(locale, phrases.repeatSuffixTemplate, nextRepeat)
            } else {
                ""
            }
            "$base. ${String.format(locale, phrases.nextIntervalTemplate, nextIntervalName, repeat)}"
        } else {
            base
        }
    }

    fun reset() {
        fired.clear()
    }

    companion object {
        private val STEP_SECONDS = listOf(3600, 1800, 600, 300, 120, 60, 30, 15, 10, 5, 4, 3, 2, 1)
        private val BARE_SECONDS = setOf(15, 10, 5, 4, 3, 2, 1)
    }
}
