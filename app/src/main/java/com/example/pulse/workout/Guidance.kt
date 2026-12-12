package com.example.pulse.workout

enum class GuidanceKind { IN_ZONE, TOO_SLOW, TOO_FAST, NO_DATA, INFO }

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
    currentSpeedKmh: Float?
): String = when (goal) {
    is Goal.HeartRate -> if (currentBpm != null && currentBpm in 0..255) {
        "Текущий пульс $currentBpm, а цель ${goal.minBpm}–${goal.maxBpm}"
    } else {
        goal.describe(withUnits = false)
    }
    is Goal.Pace -> if (currentPaceSecPerKm != null && currentPaceSecPerKm > 0) {
        "Текущий темп ${PaceFormat.spoken(currentPaceSecPerKm)}, а цель " +
            "${PaceFormat.spoken(goal.minSecPerKm)}–${PaceFormat.spoken(goal.maxSecPerKm)}"
    } else {
        goal.describe(withUnits = false)
    }
    is Goal.Speed -> if (currentSpeedKmh != null && currentSpeedKmh.isFinite() && currentSpeedKmh >= 0f) {
        "Текущая скорость ${spokenSpeed(currentSpeedKmh)}, а цель " +
            "${spokenSpeed(goal.minKmh)}–${spokenSpeed(goal.maxKmh)}"
    } else {
        goal.describe(withUnits = false)
    }
}

private fun spokenSpeed(kmh: Float): String =
    if (kmh == kmh.toInt().toFloat()) kmh.toInt().toString() else "%.1f".format(java.util.Locale.US, kmh)

data class Guidance(val kind: GuidanceKind, val text: String)

object WorkoutGuidance {

    fun forGoal(goal: Goal?, bpm: Int?, paceSecPerKm: Int?, speedKmh: Float? = null): Guidance = when (goal) {
        null -> Guidance(GuidanceKind.INFO, "Без цели — держите комфортный темп")
        is Goal.HeartRate -> when {
            bpm == null || bpm !in 0..255 -> Guidance(GuidanceKind.NO_DATA, "Нет данных пульса — подключите датчик")
            bpm < goal.minBpm -> Guidance(GuidanceKind.TOO_SLOW, "Пульс ниже цели — ускорьтесь")
            bpm > goal.maxBpm -> Guidance(GuidanceKind.TOO_FAST, "Пульс выше цели — замедлитесь")
            else -> Guidance(GuidanceKind.IN_ZONE, "Пульс в целевой зоне")
        }
        is Goal.Pace -> when {
            paceSecPerKm == null || paceSecPerKm <= 0 -> Guidance(GuidanceKind.NO_DATA, "Нет данных GPS — темп неизвестен")
            paceSecPerKm > goal.maxSecPerKm -> Guidance(GuidanceKind.TOO_SLOW, "Темп медленнее цели — ускорьтесь")
            paceSecPerKm < goal.minSecPerKm -> Guidance(GuidanceKind.TOO_FAST, "Темп быстрее цели — замедлитесь")
            else -> Guidance(GuidanceKind.IN_ZONE, "Темп в целевой зоне")
        }
        is Goal.Speed -> when {
            speedKmh == null || !speedKmh.isFinite() || speedKmh < 0f -> Guidance(GuidanceKind.NO_DATA, "Нет данных GPS — скорость неизвестна")
            speedKmh < goal.minKmh -> Guidance(GuidanceKind.TOO_SLOW, "Скорость ниже цели — ускорьтесь")
            speedKmh > goal.maxKmh -> Guidance(GuidanceKind.TOO_FAST, "Скорость выше цели — замедлитесь")
            else -> Guidance(GuidanceKind.IN_ZONE, "Скорость в целевой зоне")
        }
    }
}