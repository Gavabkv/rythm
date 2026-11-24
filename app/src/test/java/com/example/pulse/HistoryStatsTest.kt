package com.example.pulse

import com.example.pulse.workout.ActivityRecord
import com.example.pulse.workout.HistoryStats
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryStatsTest {

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")

    private fun ts(year: Int, month: Int, day: Int, hour: Int = 9): Long =
        LocalDateTime.of(year, month, day, hour, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private fun record(
        startedAt: Long,
        km: Double,
        minutes: Int,
        hr: Int? = null,
        cadence: Int? = null
    ) = ActivityRecord(
        startedAt = startedAt,
        distanceMeters = km * 1000,
        elapsedMs = minutes * 60_000L,
        avgHr = hr,
        avgCadence = cadence
    )

    @Test
    fun totalsSumsDistanceTimeAndAverages() {
        val totals = HistoryStats.totals(
            listOf(
                record(ts(2026, 10, 3), km = 10.0, minutes = 50, hr = 150, cadence = 170),
                record(ts(2026, 10, 7), km = 5.0, minutes = 40, hr = 120, cadence = 160)
            )
        )
        assertEquals(15.0, totals.distanceKm, 0.001)
        assertEquals(90, totals.elapsedMs / 60_000)
        assertEquals(2, totals.workouts)
        assertEquals(137, totals.avgHr)
        assertEquals(166, totals.avgCadence)
        assertEquals(360, totals.avgPaceSecPerKm)
        assertEquals(10.0f, totals.avgSpeedKmh!!, 0.01f)
        assertEquals(7.5, totals.avgDistanceKm!!, 0.001)
    }

    @Test
    fun totalsIgnoresMissingSensors() {
        val totals = HistoryStats.totals(listOf(record(ts(2026, 10, 3), km = 3.0, minutes = 20)))
        assertNull(totals.avgHr)
        assertNull(totals.avgCadence)
        assertNull(HistoryStats.totals(emptyList()).avgPaceSecPerKm)
    }

    @Test
    fun byMonthFillsGapMonthsAndEndsWithCurrent() {
        val months = HistoryStats.byMonth(
            records = listOf(
                record(ts(2026, 4, 12), km = 4.0, minutes = 30),
                record(ts(2026, 6, 2), km = 8.0, minutes = 50)
            ),
            zone = zone,
            nowMs = ts(2026, 8, 15)
        )
        assertEquals(listOf(8, 7, 6, 5, 4), months.map { it.month })
        assertEquals(0, months.first().totals.workouts)
        assertEquals(0, months[1].totals.workouts)
        assertEquals(8.0, months[2].totals.distanceKm, 0.001)
        assertEquals(2026, months.first().year)
    }

    @Test
    fun byMonthSplitsByLocalMonth() {
        val months = HistoryStats.byMonth(
            records = listOf(
                record(ts(2026, 9, 30, hour = 23), km = 2.0, minutes = 15),
                record(ts(2026, 10, 1, hour = 1), km = 3.0, minutes = 20)
            ),
            zone = zone,
            nowMs = ts(2026, 10, 2)
        )
        assertEquals(listOf(10, 9), months.map { it.month })
        assertEquals(3.0, months[0].totals.distanceKm, 0.001)
        assertEquals(2.0, months[1].totals.distanceKm, 0.001)
    }

    @Test
    fun byYearFillsGapsAndEndsWithCurrent() {
        val years = HistoryStats.byYear(
            records = listOf(
                record(ts(2024, 5, 5), km = 6.0, minutes = 40),
                record(ts(2026, 2, 2), km = 9.0, minutes = 50)
            ),
            zone = zone,
            nowMs = ts(2026, 11, 20)
        )
        assertEquals(listOf(2026, 2025, 2024), years.map { it.year })
        assertEquals(1, years[0].totals.workouts)
        assertEquals(0, years[1].totals.workouts)
        assertEquals(6.0, years[2].totals.distanceKm, 0.001)
    }

    @Test
    fun monthProgressComparesWithPreviousMonth() {
        val progress = HistoryStats.monthProgress(
            records = listOf(
                record(ts(2026, 10, 5), km = 10.0, minutes = 60),
                record(ts(2026, 11, 5), km = 12.0, minutes = 60)
            ),
            zone = zone,
            nowMs = ts(2026, 11, 20)
        )
        assertEquals(12.0, progress.current.distanceKm, 0.001)
        assertEquals(10.0, progress.previous.distanceKm, 0.001)
        assertEquals(20, progress.distanceDeltaPercent)
        // 60 мин на 10 км (360 с/км) → 60 мин на 12 км (300 с/км): быстрее на 60 с.
        assertEquals(60, progress.paceDeltaSec)
    }

    @Test
    fun monthProgressWithoutPreviousDataHasNoDelta() {
        val progress = HistoryStats.monthProgress(
            records = listOf(record(ts(2026, 11, 5), km = 12.0, minutes = 60)),
            zone = zone,
            nowMs = ts(2026, 11, 20)
        )
        assertNull(progress.distanceDeltaPercent)
        assertNull(progress.paceDeltaSec)
        assertEquals(0, progress.previous.workouts)
    }

    @Test
    fun yearProgressComparesWithPreviousYear() {
        val progress = HistoryStats.yearProgress(
            records = listOf(
                record(ts(2025, 6, 5), km = 40.0, minutes = 240),
                record(ts(2026, 6, 5), km = 50.0, minutes = 250)
            ),
            zone = zone,
            nowMs = ts(2026, 11, 20)
        )
        assertEquals(25, progress.distanceDeltaPercent)
        assertEquals(60, progress.paceDeltaSec)
    }

    @Test
    fun emptyRecordsProduceEmptyLists() {
        val nowMs = ts(2026, 11, 20)
        assertEquals(emptyList<Any>(), HistoryStats.byMonth(emptyList(), zone, nowMs))
        assertEquals(emptyList<Any>(), HistoryStats.byYear(emptyList(), zone, nowMs))
    }

    @Test
    fun currentMonthWithoutRecordsStillListedAsZero() {
        val months = HistoryStats.byMonth(
            records = listOf(record(LocalDate.of(2026, 9, 1).atStartOfDay(zone).toInstant().toEpochMilli(), 1.0, 10)),
            zone = zone,
            nowMs = ts(2026, 11, 20)
        )
        assertEquals(listOf(11, 10, 9), months.map { it.month })
        assertEquals(0, months[0].totals.workouts)
    }
}
