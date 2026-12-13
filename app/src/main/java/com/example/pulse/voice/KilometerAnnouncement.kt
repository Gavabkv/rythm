package com.example.pulse.voice

import com.example.pulse.workout.KmSplit
import com.example.pulse.workout.RuNumerals
import java.util.Locale

data class KilometerAnnouncementConfig(
    val paceEnabled: Boolean = true,
    val hrEnabled: Boolean = false,
    val distanceEnabled: Boolean = false,
    val recordsEnabled: Boolean = false
)

/**
 * Шаблоны и формы слов километрового объявления (локализация).
 * Русские значения по умолчанию: числа словами (useWords), падежи как раньше.
 * Для других языков числа цифрами (useWords=false) — TTS в них цифры не склоняет.
 */
data class KilometerPhrases(
    val distanceTemplate: String = "Общее расстояние %1\$s %2\$s.",
    val paceTemplate: String = "Средний темп за последний километр составил %1\$s %2\$s %3\$s %4\$s на километр",
    val paceRecordSuffix: String = ", и это лучший темп за всю тренировку",
    val hrTemplate: String = "Средний пульс за последний километр %1\$s %2\$s в минуту",
    val hrRecordSuffix: String = ", и это лучший пульс за всю тренировку",
    val kmOne: String = "километр",
    val kmFew: String = "километра",
    val kmMany: String = "километров",
    val minuteOne: String = "минуту",
    val minuteFew: String = "минуты",
    val minuteMany: String = "минут",
    val secondOne: String = "секунду",
    val secondFew: String = "секунды",
    val secondMany: String = "секунд",
    val beatOne: String = "удар",
    val beatFew: String = "удара",
    val beatMany: String = "ударов",
    val useWords: Boolean = true
)

fun kilometerAnnouncement(
    split: KmSplit,
    previous: List<KmSplit>,
    config: KilometerAnnouncementConfig,
    phrases: KilometerPhrases = KilometerPhrases()
): String? {
    val compareRecords = config.recordsEnabled && previous.isNotEmpty()
    val locale = Locale.getDefault()
    fun number(value: Int, feminineAccusative: Boolean = false): String =
        if (phrases.useWords) {
            RuNumerals.cardinal(value, feminine = feminineAccusative, accusativeFeminine = feminineAccusative)
        } else {
            value.toString()
        }
    fun noun(value: Int, one: String, few: String, many: String): String =
        if (phrases.useWords) word(value, one, few, many) else if (value == 1) one else many

    val parts = mutableListOf<String>()
    if (config.distanceEnabled) {
        parts += String.format(
            locale, phrases.distanceTemplate,
            number(split.number),
            noun(split.number, phrases.kmOne, phrases.kmFew, phrases.kmMany)
        )
    }
    val pace = split.stats.avgPaceSecPerKm
    if (config.paceEnabled && pace != null) {
        val minutes = pace / 60
        val seconds = pace % 60
        var text = String.format(
            locale, phrases.paceTemplate,
            number(minutes, feminineAccusative = true),
            noun(minutes, phrases.minuteOne, phrases.minuteFew, phrases.minuteMany),
            number(seconds, feminineAccusative = true),
            noun(seconds, phrases.secondOne, phrases.secondFew, phrases.secondMany)
        )
        if (compareRecords && previous.all { it.stats.avgPaceSecPerKm?.let { old -> pace < old } == true }) {
            text += phrases.paceRecordSuffix
        }
        parts += "$text."
    }
    val hr = split.stats.avgHr
    if (config.hrEnabled && hr != null) {
        var text = String.format(
            locale, phrases.hrTemplate,
            number(hr),
            noun(hr, phrases.beatOne, phrases.beatFew, phrases.beatMany)
        )
        if (compareRecords && previous.all { it.stats.avgHr?.let { old -> hr < old } == true }) {
            text += phrases.hrRecordSuffix
        }
        parts += "$text."
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
}

private fun word(value: Int, one: String, few: String, many: String): String = when {
    value % 100 in 11..14 -> many
    value % 10 == 1 -> one
    value % 10 in 2..4 -> few
    else -> many
}
