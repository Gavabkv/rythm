package com.example.pulse.workout

enum class GuidanceKind { IN_ZONE, TOO_SLOW, TOO_FAST, NO_DATA, INFO }

/**
 * Отклонение текущего значения от ближайшей границы цели в процентах от этой границы:
 * пульс 152 при цели до 150 — это 1,33%. Внутри цели — 0, без данных — null.
 */
fun goalDeviationPercent(
    goal: Goal?,
    bpm: Int?,
    paceSecPerKm: Int?,
    speedKmh: Float?
): Double? = when (goal) {
    is Goal.HeartRate -> {
        val v = bpm?.takeIf { it >= 0 } ?: return null
        when {
            v < goal.minBpm -> (goal.minBpm - v) * 100.0 / goal.minBpm
            v > goal.maxBpm -> (v - goal.maxBpm) * 100.0 / goal.maxBpm
            else -> 0.0
        }
    }
    is Goal.Pace -> {
        val v = paceSecPerKm?.takeIf { it > 0 } ?: return null
        when {
            v < goal.minSecPerKm -> (goal.minSecPerKm - v) * 100.0 / goal.minSecPerKm
            v > goal.maxSecPerKm -> (v - goal.maxSecPerKm) * 100.0 / goal.maxSecPerKm
            else -> 0.0
        }
    }
    is Goal.Speed -> {
        val v = speedKmh?.takeIf { it.isFinite() && it >= 0f } ?: return null
        when {
            v < goal.minKmh && goal.minKmh > 0f -> (goal.minKmh - v) * 100.0 / goal.minKmh
            v > goal.maxKmh && goal.maxKmh > 0f -> (v - goal.maxKmh) * 100.0 / goal.maxKmh
            v < goal.minKmh || v > goal.maxKmh -> null
            else -> 0.0
        }
    }
    null -> null
}

/** Шаблоны фразы цели (локализация): %1$s/%1$d — значения, %2$s/%2$d — вторая граница. */
data class IntervalGoalPhrases(
    val currentHrTemplate: String = "Текущий пульс %1\$d, а цель %2\$d–%3\$d",
    val currentPaceTemplate: String = "Текущий темп %1\$s, а цель %2\$s–%3\$s",
    val currentSpeedTemplate: String = "Текущая скорость %1\$s, а цель %2\$s–%3\$s",
    val fallbackHrTemplate: String = "Пульс %1\$d–%2\$d",
    val fallbackPaceTemplate: String = "Темп %1\$s–%2\$s",
    val fallbackSpeedTemplate: String = "Скорость %1\$s–%2\$s"
)

/**
 * Фраза цели для анонса старта/смены интервала: «Текущий пульс 162, а цель 130–135» —
 * сразу слышно, насколько человек сейчас вне цели. Если текущего значения нет
 * (датчик молчит, GPS ещё не поймал), остаётся прежняя формулировка без префикса.
 * Форматы значений — те же, что в голосовых подсказках VoiceCoachLogic.
 */
fun intervalGoalAnnouncement(
    goal: Goal,
    currentBpm: Int?,
    currentPaceSecPerKm: Int?,
    currentSpeedKmh: Float?,
    phrases: IntervalGoalPhrases = IntervalGoalPhrases()
): String {
    val locale = java.util.Locale.getDefault()
    return when (goal) {
        is Goal.HeartRate -> if (currentBpm != null && currentBpm in 0..255) {
            String.format(locale, phrases.currentHrTemplate, currentBpm, goal.minBpm, goal.maxBpm)
        } else {
            String.format(locale, phrases.fallbackHrTemplate, goal.minBpm, goal.maxBpm)
        }
        is Goal.Pace -> if (currentPaceSecPerKm != null && currentPaceSecPerKm > 0) {
            String.format(
                locale, phrases.currentPaceTemplate,
                PaceFormat.spoken(currentPaceSecPerKm),
                PaceFormat.spoken(goal.minSecPerKm),
                PaceFormat.spoken(goal.maxSecPerKm)
            )
        } else {
            String.format(
                locale, phrases.fallbackPaceTemplate,
                PaceFormat.format(goal.minSecPerKm),
                PaceFormat.format(goal.maxSecPerKm)
            )
        }
        is Goal.Speed -> if (currentSpeedKmh != null && currentSpeedKmh.isFinite() && currentSpeedKmh >= 0f) {
            String.format(
                locale, phrases.currentSpeedTemplate,
                spokenSpeed(currentSpeedKmh),
                spokenSpeed(goal.minKmh),
                spokenSpeed(goal.maxKmh)
            )
        } else {
            String.format(
                locale, phrases.fallbackSpeedTemplate,
                PaceFormat.decimal(goal.minKmh, 1),
                PaceFormat.decimal(goal.maxKmh, 1)
            )
        }
    }
}

private fun spokenSpeed(kmh: Float): String =
    if (kmh == kmh.toInt().toFloat()) kmh.toInt().toString() else "%.1f".format(java.util.Locale.US, kmh)

data class Guidance(val kind: GuidanceKind, val text: String)

/** Тексты подсказок по цели (локализация): значения по умолчанию — русские. */
data class GuidancePhrases(
    val noGoal: String = "Без цели — держите комфортный темп",
    val hrNoData: String = "Нет данных пульса — подключите датчик",
    val hrTooSlow: String = "Пульс ниже цели — ускорьтесь",
    val hrTooFast: String = "Пульс выше цели — замедлитесь",
    val hrInZone: String = "Пульс в целевой зоне",
    val paceNoData: String = "Нет данных GPS — темп неизвестен",
    val paceTooSlow: String = "Темп медленнее цели — ускорьтесь",
    val paceTooFast: String = "Темп быстрее цели — замедлитесь",
    val paceInZone: String = "Темп в целевой зоне",
    val speedNoData: String = "Нет данных GPS — скорость неизвестна",
    val speedTooSlow: String = "Скорость ниже цели — ускорьтесь",
    val speedTooFast: String = "Скорость выше цели — замедлитесь",
    val speedInZone: String = "Скорость в целевой зоне"
)

object WorkoutGuidance {

    fun forGoal(
        goal: Goal?,
        bpm: Int?,
        paceSecPerKm: Int?,
        speedKmh: Float? = null,
        phrases: GuidancePhrases = GuidancePhrases()
    ): Guidance = when (goal) {
        null -> Guidance(GuidanceKind.INFO, phrases.noGoal)
        is Goal.HeartRate -> when {
            bpm == null || bpm !in 0..255 -> Guidance(GuidanceKind.NO_DATA, phrases.hrNoData)
            bpm < goal.minBpm -> Guidance(GuidanceKind.TOO_SLOW, phrases.hrTooSlow)
            bpm > goal.maxBpm -> Guidance(GuidanceKind.TOO_FAST, phrases.hrTooFast)
            else -> Guidance(GuidanceKind.IN_ZONE, phrases.hrInZone)
        }
        is Goal.Pace -> when {
            paceSecPerKm == null || paceSecPerKm <= 0 -> Guidance(GuidanceKind.NO_DATA, phrases.paceNoData)
            paceSecPerKm > goal.maxSecPerKm -> Guidance(GuidanceKind.TOO_SLOW, phrases.paceTooSlow)
            paceSecPerKm < goal.minSecPerKm -> Guidance(GuidanceKind.TOO_FAST, phrases.paceTooFast)
            else -> Guidance(GuidanceKind.IN_ZONE, phrases.paceInZone)
        }
        is Goal.Speed -> when {
            speedKmh == null || !speedKmh.isFinite() || speedKmh < 0f -> Guidance(GuidanceKind.NO_DATA, phrases.speedNoData)
            speedKmh < goal.minKmh -> Guidance(GuidanceKind.TOO_SLOW, phrases.speedTooSlow)
            speedKmh > goal.maxKmh -> Guidance(GuidanceKind.TOO_FAST, phrases.speedTooFast)
            else -> Guidance(GuidanceKind.IN_ZONE, phrases.speedInZone)
        }
    }
}