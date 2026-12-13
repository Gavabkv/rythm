package com.example.pulse.workout

import java.util.Locale

object PaceFormat {

    /** Самый медленный допустимый темп цели, с/км: 30:00 (2 км/ч) — медленнее уже не бег. */
    const val MAX_GOAL_SEC_PER_KM = 30 * 60

    fun isValidGoalRange(minSecPerKm: Int, maxSecPerKm: Int): Boolean =
        minSecPerKm > 0 && maxSecPerKm <= MAX_GOAL_SEC_PER_KM && minSecPerKm <= maxSecPerKm

    fun format(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        return "%d:%02d".format(safe / 60, safe % 60)
    }

    fun spoken(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        return "%d %02d".format(safe / 60, safe % 60)
    }

    fun parse(text: String): Int? {
        val match = Regex("^(\\d{1,3}):([0-5]?\\d)$").matchEntire(text.trim()) ?: return null
        val minutes = match.groupValues[1].toInt()
        val seconds = match.groupValues[2].toInt()
        return minutes * 60 + seconds
    }

    fun paceValue(paceSecPerKm: Int?): String =
        if (paceSecPerKm == null) "—" else format(paceSecPerKm)

    fun paceText(paceSecPerKm: Int?, paceUnit: String = "мин/км"): String =
        if (paceSecPerKm == null) "—" else "${format(paceSecPerKm)} $paceUnit"

    fun speedValue(speedKmh: Float?): String =
        if (speedKmh == null) "—" else decimal(speedKmh, 1)

    fun speedText(speedKmh: Float?, speedUnit: String = "км/ч"): String =
        if (speedKmh == null) "—" else "${decimal(speedKmh, 1)} $speedUnit"

    /** Десятичная запятая независимо от локали устройства. */
    fun decimal(value: Float, digits: Int): String =
        String.format(Locale.US, "%.${digits}f", value).replace('.', ',')

    fun decimal(value: Double, digits: Int): String =
        String.format(Locale.US, "%.${digits}f", value).replace('.', ',')
}