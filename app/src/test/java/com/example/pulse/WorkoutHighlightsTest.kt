package com.example.pulse

import com.example.pulse.workout.HighlightMetric
import com.example.pulse.workout.HighlightScope
import com.example.pulse.workout.HighlightWorkout
import com.example.pulse.workout.KmSplit
import com.example.pulse.workout.SegmentView
import com.example.pulse.workout.WorkoutHighlight
import com.example.pulse.workout.WorkoutHighlights
import com.example.pulse.workout.WorkoutKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class WorkoutHighlightsTest {

    private val zone = ZoneId.of("Europe/Moscow")

    private fun at(month: Int, day: Int, year: Int = 2026): Long =
        LocalDateTime.of(year, month, day, 10, 0).atZone(zone).toInstant().toEpochMilli()

    private fun segment(
        distanceMeters: Double = 5000.0,
        elapsedMs: Long = 1_500_000L,
        avgHr: Int? = 140,
        avgCadence: Int? = 170,
        paceSecPerKm: Int? = 300,
        speedKmh: Float? = 12f,
        maxSpeedKmh: Float? = 14f
    ) = SegmentView(
        distanceMeters = distanceMeters,
        elapsedMs = elapsedMs,
        avgHr = avgHr,
        avgCadence = avgCadence,
        avgPaceSecPerKm = paceSecPerKm,
        avgSpeedKmh = speedKmh,
        maxSpeedKmh = maxSpeedKmh
    )

    private fun workout(
        startedAt: Long,
        total: SegmentView,
        splits: List<KmSplit> = emptyList()
    ) = HighlightWorkout(startedAt, total, splits)

    @Test
    fun fastKindStartsAboveFifteenKmh() {
        assertEquals(WorkoutKind.SLOW, WorkoutHighlights.kind(15f))
        assertEquals(WorkoutKind.FAST, WorkoutHighlights.kind(15.1f))
        assertEquals(WorkoutKind.SLOW, WorkoutHighlights.kind(null))
    }

    @Test
    fun slowWorkoutHighlightedForYear() {
        val current = workout(at(5, 15), segment(paceSecPerKm = 290))
        val peer = workout(at(1, 10), segment(paceSecPerKm = 310))

        val result = WorkoutHighlights.detect(current, listOf(peer), zone)!!

        assertEquals(HighlightScope.YEAR, result.scope)
        assertEquals(HighlightMetric.AVG_PACE, result.metric)
        assertEquals("4:50 мин/км", result.valueText)
    }

    @Test
    fun monthScopeWhenYearHasFasterWorkout() {
        val current = workout(at(5, 15), segment(paceSecPerKm = 290))
        val january = workout(at(1, 10), segment(paceSecPerKm = 280))
        val may = workout(at(5, 10), segment(paceSecPerKm = 300))

        val result = WorkoutHighlights.detect(current, listOf(january, may), zone)!!

        assertEquals(HighlightScope.MONTH, result.scope)
        assertEquals(HighlightMetric.AVG_PACE, result.metric)
    }

    @Test
    fun weekScopeWhenMonthHasFasterWorkout() {
        val current = workout(at(5, 15), segment(paceSecPerKm = 290))
        val january = workout(at(1, 10), segment(paceSecPerKm = 280))
        val mayFirst = workout(at(5, 1), segment(paceSecPerKm = 280))
        val mayTwelfth = workout(at(5, 12), segment(paceSecPerKm = 310))

        val result = WorkoutHighlights.detect(current, listOf(january, mayFirst, mayTwelfth), zone)!!

        assertEquals(HighlightScope.WEEK, result.scope)
        assertEquals(HighlightMetric.AVG_PACE, result.metric)
    }

    @Test
    fun noHighlightWhenNeverBest() {
        val current = workout(at(5, 15), segment(paceSecPerKm = 310))
        val january = workout(at(1, 10), segment(paceSecPerKm = 280))
        val may = workout(at(5, 10), segment(paceSecPerKm = 290))

        assertNull(WorkoutHighlights.detect(current, listOf(january, may), zone))
    }

    @Test
    fun noHighlightWithoutCompetitors() {
        val current = workout(at(5, 15), segment())

        assertNull(WorkoutHighlights.detect(current, emptyList(), zone))
    }

    @Test
    fun fastWorkoutComparesSpeedNotPace() {
        val current = workout(
            at(5, 15),
            segment(paceSecPerKm = null, speedKmh = 24f, maxSpeedKmh = 32f)
        )
        val peer = workout(
            at(4, 10),
            segment(paceSecPerKm = null, speedKmh = 20f, maxSpeedKmh = 28f)
        )

        val result = WorkoutHighlights.detect(current, listOf(peer), zone)!!

        assertEquals(HighlightScope.YEAR, result.scope)
        assertEquals(HighlightMetric.AVG_SPEED, result.metric)
        assertEquals("24,0 км/ч", result.valueText)
    }

    @Test
    fun differentKindIsNotCompared() {
        val run = workout(at(5, 15), segment(paceSecPerKm = 300, maxSpeedKmh = 12f))
        val bike = workout(
            at(4, 10),
            segment(
                distanceMeters = 20_000.0,
                paceSecPerKm = 200,
                speedKmh = 25f,
                maxSpeedKmh = 30f
            )
        )

        assertNull(WorkoutHighlights.detect(run, listOf(bike), zone))
    }

    @Test
    fun perKilometerRecordKeepsSplitNumber() {
        val current = workout(
            at(5, 15),
            segment(paceSecPerKm = 300),
            splits = listOf(KmSplit(5, segment(paceSecPerKm = 240)))
        )
        val peer = workout(
            at(1, 10),
            segment(paceSecPerKm = 300),
            splits = listOf(KmSplit(5, segment(paceSecPerKm = 250)))
        )

        val result = WorkoutHighlights.detect(current, listOf(peer), zone)!!

        assertEquals(HighlightScope.YEAR, result.scope)
        assertEquals(HighlightMetric.KM_PACE, result.metric)
        assertEquals(5, result.kmNumber)
        assertEquals("4:00 мин/км", result.valueText)
    }

    @Test
    fun fastKilometerSpeedRecordAfterTotalsLose() {
        // Тотальные скорость/макс/пульс/дистанция/время — не рекорды,
        // выигрывает только скорость пятого километра.
        val current = workout(
            at(5, 15),
            segment(speedKmh = 20f, maxSpeedKmh = 30f, avgHr = 150, distanceMeters = 5000.0, elapsedMs = 900_000),
            splits = listOf(KmSplit(2, segment(speedKmh = 25f, maxSpeedKmh = 26f)))
        )
        val peer = workout(
            at(1, 10),
            segment(speedKmh = 24f, maxSpeedKmh = 34f, avgHr = 140, distanceMeters = 6000.0, elapsedMs = 1_000_000),
            splits = listOf(KmSplit(2, segment(speedKmh = 22f, maxSpeedKmh = 23f)))
        )

        val result = WorkoutHighlights.detect(current, listOf(peer), zone)!!

        assertEquals(HighlightMetric.KM_SPEED, result.metric)
        assertEquals(2, result.kmNumber)
    }

    @Test
    fun kilometerPulseRecordWhenPaceTies() {
        val current = workout(
            at(5, 15),
            segment(),
            splits = listOf(KmSplit(3, segment(avgHr = 120)))
        )
        val peer = workout(
            at(1, 10),
            segment(),
            splits = listOf(KmSplit(3, segment(avgHr = 145)))
        )

        val result = WorkoutHighlights.detect(current, listOf(peer), zone)!!

        assertEquals(HighlightMetric.KM_HR, result.metric)
        assertEquals(3, result.kmNumber)
    }

    @Test
    fun paceOutranksLongerDistance() {
        val current = workout(
            at(5, 15),
            segment(distanceMeters = 9000.0, elapsedMs = 2_160_000L, paceSecPerKm = 240)
        )
        val peer = workout(
            at(1, 10),
            segment(distanceMeters = 5000.0, elapsedMs = 1_500_000L, paceSecPerKm = 300)
        )

        val result = WorkoutHighlights.detect(current, listOf(peer), zone)!!

        assertEquals(HighlightMetric.AVG_PACE, result.metric)
    }

    @Test
    fun pulseOutranksLongerDistance() {
        val current = workout(
            at(5, 15),
            segment(distanceMeters = 6000.0, avgHr = 130)
        )
        val peer = workout(
            at(1, 10),
            segment(distanceMeters = 5000.0, avgHr = 140)
        )

        val result = WorkoutHighlights.detect(current, listOf(peer), zone)!!

        assertEquals(HighlightMetric.AVG_HR, result.metric)
    }

    @Test
    fun maxSpeedIsSecondForFastWorkout() {
        val current = workout(
            at(5, 15),
            segment(paceSecPerKm = null, speedKmh = 20f, maxSpeedKmh = 34f)
        )
        val peer = workout(
            at(1, 10),
            segment(paceSecPerKm = null, speedKmh = 24f, maxSpeedKmh = 28f)
        )

        val result = WorkoutHighlights.detect(current, listOf(peer), zone)!!

        assertEquals(HighlightMetric.MAX_SPEED, result.metric)
        assertEquals("34,0 км/ч", result.valueText)
    }

    @Test
    fun kilometerPaceOutranksKilometerPulse() {
        val current = workout(
            at(5, 15),
            segment(),
            splits = listOf(KmSplit(3, segment(avgHr = 120, paceSecPerKm = 240)))
        )
        val peer = workout(
            at(1, 10),
            segment(),
            splits = listOf(KmSplit(3, segment(avgHr = 145, paceSecPerKm = 250)))
        )

        val result = WorkoutHighlights.detect(current, listOf(peer), zone)!!

        assertEquals(HighlightMetric.KM_PACE, result.metric)
        assertEquals(3, result.kmNumber)
    }

    @Test
    fun mostImprovedKilometerWinsWithinClass() {
        val current = workout(
            at(5, 15),
            segment(),
            splits = listOf(
                KmSplit(1, segment(paceSecPerKm = 290)),
                KmSplit(5, segment(paceSecPerKm = 240))
            )
        )
        val peer = workout(
            at(1, 10),
            segment(),
            splits = listOf(
                KmSplit(1, segment(paceSecPerKm = 300)),
                KmSplit(5, segment(paceSecPerKm = 260))
            )
        )

        val result = WorkoutHighlights.detect(current, listOf(peer), zone)!!

        assertEquals(HighlightMetric.KM_PACE, result.metric)
        assertEquals(5, result.kmNumber)
    }

    @Test
    fun timeHighlightUsesDurationFormat() {
        val current = workout(at(5, 15), segment(elapsedMs = 3_920_000L))
        val peer = workout(at(1, 10), segment(elapsedMs = 3_600_000L))

        val result = WorkoutHighlights.detect(current, listOf(peer), zone)!!

        assertEquals(HighlightMetric.TIME, result.metric)
        assertEquals("1:05:20", result.valueText)
    }

    @Test
    fun phraseUsesPraiseAndScope() {
        assertEquals(
            "вы молодец, ваш средний темп (5:04 мин/км) был лучшим за этот месяц",
            WorkoutHighlights.describe(
                WorkoutHighlight(HighlightScope.MONTH, HighlightMetric.AVG_PACE, null, "5:04 мин/км"),
                "вы молодец"
            )
        )
        assertEquals(
            "Ваша максимальная скорость (32,1 км/ч) была лучшей за этот год",
            WorkoutHighlights.describe(
                WorkoutHighlight(HighlightScope.YEAR, HighlightMetric.MAX_SPEED, null, "32,1 км/ч"),
                ""
            )
        )
        assertEquals(
            "вы молодец, ваш средний темп на 5-м километре (4:01 мин/км) был лучшим за эту неделю",
            WorkoutHighlights.describe(
                WorkoutHighlight(HighlightScope.WEEK, HighlightMetric.KM_PACE, 5, "4:01 мин/км"),
                "вы молодец"
            )
        )
    }
}
