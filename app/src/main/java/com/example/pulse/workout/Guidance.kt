package com.example.pulse.workout

enum class GuidanceKind { IN_ZONE, TOO_SLOW, TOO_FAST, NO_DATA, INFO }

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