package com.example.pulse.voice

import com.example.pulse.workout.KmSplit
import com.example.pulse.workout.RuNumerals

data class KilometerAnnouncementConfig(
    val paceEnabled: Boolean = true,
    val hrEnabled: Boolean = false,
    val distanceEnabled: Boolean = false,
    val recordsEnabled: Boolean = false
)

fun kilometerAnnouncement(
    split: KmSplit,
    previous: List<KmSplit>,
    config: KilometerAnnouncementConfig
): String? {
    val compareRecords = config.recordsEnabled && previous.isNotEmpty()
    val parts = mutableListOf<String>()
    if (config.distanceEnabled) {
        // Число — словами: TTS склоняет голые цифры по соседнему существительному
        // («расстояние шести километров» вместо «шесть километров»).
        parts += "Общее расстояние ${RuNumerals.cardinal(split.number)} ${word(split.number, "километр", "километра", "километров")}."
    }
    val pace = split.stats.avgPaceSecPerKm
    if (config.paceEnabled && pace != null) {
        val minutes = pace / 60
        val seconds = pace % 60
        var text = "Средний темп за последний километр составил " +
            "${RuNumerals.cardinal(minutes, feminine = true, accusativeFeminine = true)} ${word(minutes, "минуту", "минуты", "минут")} " +
            "${RuNumerals.cardinal(seconds, feminine = true, accusativeFeminine = true)} ${word(seconds, "секунду", "секунды", "секунд")} на километр"
        if (compareRecords && previous.all { it.stats.avgPaceSecPerKm?.let { old -> pace < old } == true }) {
            text += ", и это лучший темп за всю тренировку"
        }
        parts += "$text."
    }
    val hr = split.stats.avgHr
    if (config.hrEnabled && hr != null) {
        var text = "Средний пульс за последний километр ${RuNumerals.cardinal(hr)} ${word(hr, "удар", "удара", "ударов")} в минуту"
        if (compareRecords && previous.all { it.stats.avgHr?.let { old -> hr < old } == true }) {
            text += ", и это лучший пульс за всю тренировку"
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
