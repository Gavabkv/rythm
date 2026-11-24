package com.example.pulse.workout

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

/** Минимум данных о сохранённой тренировке для глобальной статистики. */
data class ActivityRecord(
    val startedAt: Long,
    val distanceMeters: Double,
    val elapsedMs: Long,
    val avgHr: Int?,
    val avgCadence: Int?
)

/** Суммарные показатели за период. */
data class PeriodTotals(
    val distanceMeters: Double = 0.0,
    val elapsedMs: Long = 0L,
    val workouts: Int = 0,
    val avgHr: Int? = null,
    val avgCadence: Int? = null
) {
    val distanceKm: Double get() = distanceMeters / 1000.0

    val avgPaceSecPerKm: Int?
        get() = if (distanceMeters >= MIN_PACE_DISTANCE_M && elapsedMs > 0) {
            (elapsedMs / distanceMeters).roundToInt()
        } else {
            null
        }

    val avgSpeedKmh: Float?
        get() = if (distanceMeters >= MIN_PACE_DISTANCE_M && elapsedMs > 0) {
            (distanceMeters * 3600.0 / elapsedMs).toFloat()
        } else {
            null
        }

    val avgDistanceKm: Double?
        get() = if (workouts > 0) distanceKm / workouts else null

    private companion object {
        const val MIN_PACE_DISTANCE_M = 50.0
    }
}

data class MonthTotals(val year: Int, val month: Int, val totals: PeriodTotals)

data class YearTotals(val year: Int, val totals: PeriodTotals)

/** Сравнение периода с предыдущим (месяц к месяцу, год к году). */
data class PeriodProgress(
    val current: PeriodTotals,
    val previous: PeriodTotals
) {
    /** Изменение дистанции, %; null, если в предыдущем периоде дистанции почти не было. */
    val distanceDeltaPercent: Int?
        get() = if (previous.distanceMeters >= MIN_COMPARE_DISTANCE_M) {
            ((current.distanceMeters - previous.distanceMeters) / previous.distanceMeters * 100).roundToInt()
        } else {
            null
        }

    /** На сколько секунд на километр темп стал быстрее; положительно — быстрее. */
    val paceDeltaSec: Int?
        get() = current.avgPaceSecPerKm?.let { cur ->
            previous.avgPaceSecPerKm?.minus(cur)
        }

    private companion object {
        const val MIN_COMPARE_DISTANCE_M = 100.0
    }
}

object HistoryStats {

    fun totals(records: List<ActivityRecord>): PeriodTotals {
        var distance = 0.0
        var elapsed = 0L
        var hrSum = 0.0
        var hrMs = 0L
        var cadenceSum = 0.0
        var cadenceMs = 0L
        for (record in records) {
            distance += record.distanceMeters
            elapsed += record.elapsedMs
            record.avgHr?.let {
                hrSum += it.toDouble() * record.elapsedMs
                hrMs += record.elapsedMs
            }
            record.avgCadence?.let {
                cadenceSum += it.toDouble() * record.elapsedMs
                cadenceMs += record.elapsedMs
            }
        }
        return PeriodTotals(
            distanceMeters = distance,
            elapsedMs = elapsed,
            workouts = records.size,
            avgHr = if (hrMs > 0) (hrSum / hrMs).roundToInt() else null,
            avgCadence = if (cadenceMs > 0) (cadenceSum / cadenceMs).roundToInt() else null
        )
    }

    /** Месяцы по убыванию без пропусков: от первого месяца с записью до текущего. */
    fun byMonth(
        records: List<ActivityRecord>,
        zone: ZoneId = ZoneId.systemDefault(),
        nowMs: Long = System.currentTimeMillis()
    ): List<MonthTotals> {
        if (records.isEmpty()) return emptyList()
        val grouped = records.groupBy { monthOf(it.startedAt, zone) }
        val first = grouped.keys.min()
        val last = maxOf(grouped.keys.max(), YearMonth.from(Instant.ofEpochMilli(nowMs).atZone(zone)))
        val result = mutableListOf<MonthTotals>()
        var month = last
        while (month >= first) {
            result += MonthTotals(
                year = month.year,
                month = month.monthValue,
                totals = totals(grouped[month].orEmpty())
            )
            month = month.minusMonths(1)
        }
        return result
    }

    /** Годы по убыванию без пропусков: от первого года с записью до текущего. */
    fun byYear(
        records: List<ActivityRecord>,
        zone: ZoneId = ZoneId.systemDefault(),
        nowMs: Long = System.currentTimeMillis()
    ): List<YearTotals> {
        if (records.isEmpty()) return emptyList()
        val grouped = records.groupBy { yearOf(it.startedAt, zone) }
        val first = grouped.keys.min()
        val last = maxOf(grouped.keys.max(), Instant.ofEpochMilli(nowMs).atZone(zone).year)
        val result = mutableListOf<YearTotals>()
        for (year in last downTo first) {
            result += YearTotals(year, totals(grouped[year].orEmpty()))
        }
        return result
    }

    fun monthProgress(
        records: List<ActivityRecord>,
        zone: ZoneId = ZoneId.systemDefault(),
        nowMs: Long = System.currentTimeMillis()
    ): PeriodProgress {
        val currentMonth = YearMonth.from(Instant.ofEpochMilli(nowMs).atZone(zone))
        val previousMonth = currentMonth.minusMonths(1)
        return PeriodProgress(
            current = totals(records.filter { monthOf(it.startedAt, zone) == currentMonth }),
            previous = totals(records.filter { monthOf(it.startedAt, zone) == previousMonth })
        )
    }

    fun yearProgress(
        records: List<ActivityRecord>,
        zone: ZoneId = ZoneId.systemDefault(),
        nowMs: Long = System.currentTimeMillis()
    ): PeriodProgress {
        val currentYear = Instant.ofEpochMilli(nowMs).atZone(zone).year
        return PeriodProgress(
            current = totals(records.filter { yearOf(it.startedAt, zone) == currentYear }),
            previous = totals(records.filter { yearOf(it.startedAt, zone) == currentYear - 1 })
        )
    }

    private fun monthOf(timestampMs: Long, zone: ZoneId): YearMonth =
        YearMonth.from(Instant.ofEpochMilli(timestampMs).atZone(zone))

    private fun yearOf(timestampMs: Long, zone: ZoneId): Int =
        Instant.ofEpochMilli(timestampMs).atZone(zone).year
}
