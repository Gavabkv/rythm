package com.example.pulse.workout

import kotlin.math.roundToInt

data class HrZone(val number: Int, val name: String, val minBpm: Int, val maxBpm: Int)

data class ZoneTime(val zone: HrZone, val seconds: Long)

object HrZones {

    val NAMES = listOf(
        "Восстановительная",
        "Жиросжигающая",
        "Аэробная",
        "Анаэробная",
        "Максимальная"
    )

    private val PERCENTS = listOf(50 to 60, 60 to 70, 70 to 80, 80 to 90, 90 to 100)

    fun maxHrForAge(age: Int): Int = (205.8 - 0.685 * age).roundToInt()

    fun fromMaxHr(maxHr: Int): List<HrZone> = PERCENTS.mapIndexed { i, (lo, hi) ->
        HrZone(
            number = i + 1,
            name = NAMES[i],
            minBpm = (maxHr * lo / 100.0).roundToInt(),
            maxBpm = (maxHr * hi / 100.0).roundToInt()
        )
    }

    fun fromAge(age: Int): List<HrZone> = fromMaxHr(maxHrForAge(age))

    fun parseManual(text: String?): List<HrZone>? {
        if (text.isNullOrBlank()) return null
        val tokens = text.split(',')
        if (tokens.size != 10) return null
        val values = tokens.map { it.trim().toIntOrNull() ?: return null }
        if (values.any { it !in 30..230 }) return null
        val zones = (0 until 5).map { i ->
            HrZone(i + 1, NAMES[i], values[i * 2], values[i * 2 + 1])
        }
        if (zones.any { it.minBpm >= it.maxBpm }) return null
        if (zones.zipWithNext().any { (a, b) -> b.minBpm < a.minBpm || b.maxBpm < a.maxBpm }) return null
        return zones
    }

    fun encodeManual(zones: List<HrZone>): String =
        zones.joinToString(",") { "${it.minBpm},${it.maxBpm}" }

    fun zoneNumberFor(hr: Int, zones: List<HrZone>): Int? {
        if (zones.isEmpty()) return null
        if (hr < zones.first().minBpm) return null
        for (zone in zones) if (hr < zone.maxBpm) return zone.number
        return zones.last().number
    }

    fun zoneTimes(
        samples: List<RecordedSample>,
        zones: List<HrZone>,
        periodMs: Long
    ): List<ZoneTime> {
        if (zones.isEmpty()) return emptyList()
        val seconds = DoubleArray(zones.size)
        for (i in samples.indices) {
            val hr = samples[i].hr ?: continue
            val number = zoneNumberFor(hr, zones) ?: continue
            // Вес по фактической дельте до следующего сэмпла: корректно при смене частоты
            // записи посреди тренировки; для последнего сэмпла используется период.
            val weightMs = if (i + 1 < samples.size) {
                (samples[i + 1].elapsedMs - samples[i].elapsedMs).coerceAtLeast(0L)
            } else {
                periodMs
            }
            seconds[number - 1] += weightMs / 1000.0
        }
        return zones.mapIndexed { i, zone -> ZoneTime(zone, seconds[i].roundToInt().toLong()) }
    }
}