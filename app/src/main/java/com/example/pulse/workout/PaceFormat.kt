package com.example.pulse.workout

import java.util.Locale

object PaceFormat {

    fun format(totalSeconds: Int): String = "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)

    fun spoken(totalSeconds: Int): String = "%d %02d".format(totalSeconds / 60, totalSeconds % 60)

    fun parse(text: String): Int? {
        val match = Regex("^(\\d{1,3}):([0-5]?\\d)$").matchEntire(text.trim()) ?: return null
        val minutes = match.groupValues[1].toInt()
        val seconds = match.groupValues[2].toInt()
        return minutes * 60 + seconds
    }

    fun paceValue(paceSecPerKm: Int?): String =
        if (paceSecPerKm == null) "—" else format(paceSecPerKm)

    fun paceText(paceSecPerKm: Int?): String =
        if (paceSecPerKm == null) "—" else "${format(paceSecPerKm)} мин/км"

    fun speedValue(speedKmh: Float?): String =
        if (speedKmh == null) "—" else decimal(speedKmh, 1)

    fun speedText(speedKmh: Float?): String =
        if (speedKmh == null) "—" else "${decimal(speedKmh, 1)} км/ч"

    /** Десятичная запятая независимо от локали устройства. */
    fun decimal(value: Float, digits: Int): String =
        String.format(Locale.US, "%.${digits}f", value).replace('.', ',')

    fun decimal(value: Double, digits: Int): String =
        String.format(Locale.US, "%.${digits}f", value).replace('.', ',')
}