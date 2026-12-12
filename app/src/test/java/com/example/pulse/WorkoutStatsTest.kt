package com.example.pulse

import com.example.pulse.location.DistanceAccumulator
import com.example.pulse.workout.RecordedSample
import com.example.pulse.workout.SavedRecording
import com.example.pulse.workout.WorkoutStats
import com.example.pulse.workout.recordingStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class WorkoutStatsTest {

    @Test
    fun firstTickOnlySetsBaseline() {
        val stats = WorkoutStats()
        stats.onTick(0, 120, 170, 0.0)
        val snapshot = stats.snapshot()
        assertEquals(0L, snapshot.total.elapsedMs)
        assertEquals(0.0, snapshot.total.distanceMeters, 1e-9)
        assertNull(snapshot.total.avgHr)
    }

    @Test
    fun constantSpeedAccumulatesDistanceTimeAndAverages() {
        val stats = WorkoutStats()
        stats.onTick(0, null, null, 0.0)
        for (i in 1..10) stats.onTick(i * 1000L, 150, 170, 3.0)
        val snapshot = stats.snapshot()
        assertEquals(10_000L, snapshot.total.elapsedMs)
        assertEquals(30.0, snapshot.total.distanceMeters, 1e-6)
        assertEquals(150, snapshot.total.avgHr)
        assertEquals(170, snapshot.total.avgCadence)
        assertNull(snapshot.total.avgPaceSecPerKm)
        assertNull(snapshot.total.avgSpeedKmh)
    }

    @Test
    fun paceAppearsAfterMinDistance() {
        val stats = WorkoutStats()
        stats.onTick(0, null, null, 0.0)
        for (i in 1..20) stats.onTick(i * 1000L, null, null, 3.0)
        val snapshot = stats.snapshot()
        assertEquals(60.0, snapshot.total.distanceMeters, 1e-6)
        assertEquals(333, snapshot.total.avgPaceSecPerKm)
        assertEquals(10.8f, snapshot.total.avgSpeedKmh!!, 0.01f)
    }

    @Test
    fun nullSensorValuesAreExcludedFromAverages() {
        val stats = WorkoutStats()
        stats.onTick(0, null, null, 0.0)
        stats.onTick(1000, 120, null, 0.0)
        stats.onTick(2000, null, 180, 0.0)
        stats.onTick(3000, 160, null, 0.0)
        val snapshot = stats.snapshot()
        assertEquals(3000L, snapshot.total.elapsedMs)
        assertEquals(0.0, snapshot.total.distanceMeters, 1e-9)
        assertEquals(140, snapshot.total.avgHr)
        assertEquals(180, snapshot.total.avgCadence)
        assertNull(snapshot.total.avgPaceSecPerKm)
    }

    @Test
    fun kilometerSplitFreezesAndNewKmStarts() {
        val stats = WorkoutStats()
        stats.onTick(0, 140, 160, 0.0)
        for (i in 1..250) stats.onTick(i * 1000L, 140 + (i % 2) * 10, 160, 5.0)
        val snapshot = stats.snapshot()
        assertEquals(1, snapshot.splits.size)
        val split = snapshot.splits[0]
        assertEquals(1, split.number)
        assertEquals(1000.0, split.stats.distanceMeters, 1e-6)
        assertEquals(200_000L, split.stats.elapsedMs)
        assertEquals(200, split.stats.avgPaceSecPerKm)
        assertEquals(18f, split.stats.avgSpeedKmh!!, 0.01f)
        assertEquals(145, split.stats.avgHr)
        assertEquals(160, split.stats.avgCadence)
        assertEquals(2, snapshot.currentKmNumber)
        assertEquals(250.0, snapshot.currentKm.distanceMeters, 1e-6)
        assertEquals(50_000L, snapshot.currentKm.elapsedMs)
        assertEquals(1250.0, snapshot.total.distanceMeters, 1e-6)
    }

    @Test
    fun splitValuesDoNotChangeAfterNewKmAccumulates() {
        val stats = WorkoutStats()
        stats.onTick(0, 140, 160, 0.0)
        for (i in 1..210) stats.onTick(i * 1000L, 140, 160, 5.0)
        val frozen = stats.snapshot().splits[0]
        for (i in 211..300) stats.onTick(i * 1000L, 190, 200, 5.0)
        val later = stats.snapshot().splits[0]
        assertEquals(frozen, later)
        assertEquals(185, stats.snapshot().currentKm.avgHr)
    }

    @Test
    fun largeTickCrossesMultipleKilometers() {
        val stats = WorkoutStats()
        stats.onTick(0, null, null, 0.0)
        stats.onTick(600_000, 150, 170, 3000.0)
        var snapshot = stats.snapshot()
        assertEquals(3000.0, snapshot.total.distanceMeters, 1e-6)
        assertEquals(3, snapshot.splits.size)
        assertEquals(200_000L, snapshot.splits[0].stats.elapsedMs)
        assertEquals(200_000L, snapshot.splits[1].stats.elapsedMs)
        assertEquals(200_000L, snapshot.splits[2].stats.elapsedMs)
        assertEquals(150, snapshot.splits[0].stats.avgHr)
        assertEquals(150, snapshot.splits[1].stats.avgHr)
        assertEquals(150, snapshot.splits[2].stats.avgHr)
        assertEquals(4, snapshot.currentKmNumber)
        assertEquals(0.0, snapshot.currentKm.distanceMeters, 1e-6)
        stats.onTick(601_000, null, null, 0.0)
        snapshot = stats.snapshot()
        assertEquals(3, snapshot.splits.size)
        assertEquals(4, snapshot.currentKmNumber)
        assertEquals(0.0, snapshot.currentKm.distanceMeters, 1e-9)
    }

    @Test
    fun exactKilometerCompletesWithoutWaitingForNextTick() {
        val stats = WorkoutStats()
        stats.onTick(0, null, null, 0.0)
        stats.onTick(200_000, 140, 170, 1000.0)
        val snapshot = stats.snapshot()
        assertEquals(1, snapshot.splits.size)
        assertEquals(140, snapshot.splits.single().stats.avgHr)
        assertEquals(170, snapshot.splits.single().stats.avgCadence)
        assertEquals(0L, snapshot.currentKm.elapsedMs)
        assertNull(snapshot.currentKm.avgHr)
    }

    @Test
    fun sensorAveragesUseDurationRatherThanSampleCount() {
        val stats = WorkoutStats()
        stats.onTick(0, null, null, 0.0)
        stats.onTick(1_000, 100, 150, 0.0)
        stats.onTick(10_000, 160, 180, 0.0)
        val total = stats.snapshot().total
        assertEquals(154, total.avgHr)
        assertEquals(177, total.avgCadence)
    }

    @Test
    fun averageStrideDividesDistanceBySteps() {
        val stats = WorkoutStats()
        stats.onTick(0, null, 160, 0.0)
        for (i in 1..30) stats.onTick(i * 1000L, null, 160, 2.5)
        val total = stats.snapshot().total
        // 30 с по 160 шагов/мин — 80 шагов и 75 м пути.
        assertEquals((75.0 / 80.0).toFloat(), total.avgStrideMeters!!, 1e-4f)
    }

    @Test
    fun averageStrideIgnoresTicksWithoutCadence() {
        val stats = WorkoutStats()
        stats.onTick(0, null, null, 0.0)
        for (i in 1..30) stats.onTick(i * 1000L, null, null, 2.5)
        assertNull(stats.snapshot().total.avgStrideMeters)
    }

    @Test
    fun averageStrideIgnoresDistanceWithoutSteps() {
        val stats = WorkoutStats()
        stats.onTick(0, null, 0, 0.0)
        // 10 с без шагов, но GPS «сдвигает» точку — этот путь не должен
        // попадать в длину шага.
        for (i in 1..10) stats.onTick(i * 1000L, null, 0, 1.0)
        // 30 с по 120 шагов/мин и 2 м/с: 60 м и 60 шагов.
        for (i in 11..40) stats.onTick(i * 1000L, null, 120, 2.0)
        val total = stats.snapshot().total
        assertEquals(1.0f, total.avgStrideMeters!!, 1e-4f)
    }

    @Test
    fun averageStrideIsNullWhileTooShort() {
        val stats = WorkoutStats()
        stats.onTick(0, null, 160, 0.0)
        for (i in 1..3) stats.onTick(i * 1000L, null, 160, 2.5)
        assertNull(stats.snapshot().total.avgStrideMeters)
    }

    @Test
    fun crossingTickContributesSensorDataToBothKilometers() {
        val stats = WorkoutStats()
        stats.onTick(0, null, null, 0.0)
        stats.onTick(10_000, 120, 160, 990.0)
        stats.onTick(12_000, 180, 190, 20.0)
        val snapshot = stats.snapshot()
        assertEquals(1, snapshot.splits.size)
        assertEquals(125, snapshot.splits.single().stats.avgHr)
        assertEquals(180, snapshot.currentKm.avgHr)
        assertEquals(190, snapshot.currentKm.avgCadence)
        assertEquals(10.0, snapshot.currentKm.distanceMeters, 1e-9)
        assertEquals(1_000L, snapshot.currentKm.elapsedMs)
    }

    @Test
    fun stationaryAccumulatesTimeButNotDistance() {
        val stats = WorkoutStats()
        stats.onTick(0, 100, 0, 0.0)
        for (i in 1..30) stats.onTick(i * 1000L, 100, 0, 0.0)
        val snapshot = stats.snapshot()
        assertEquals(30_000L, snapshot.total.elapsedMs)
        assertEquals(0.0, snapshot.total.distanceMeters, 1e-9)
        assertNull(snapshot.total.avgPaceSecPerKm)
        assertNull(snapshot.total.avgSpeedKmh)
        assertEquals(0, snapshot.splits.size)
        assertEquals(1, snapshot.currentKmNumber)
    }

    @Test
    fun resetClearsEverything() {
        val stats = WorkoutStats()
        stats.onTick(0, 140, 160, 0.0)
        for (i in 1..250) stats.onTick(i * 1000L, 140, 160, 5.0)
        stats.reset()
        val snapshot = stats.snapshot()
        assertEquals(0L, snapshot.total.elapsedMs)
        assertEquals(0.0, snapshot.total.distanceMeters, 1e-9)
        assertEquals(0, snapshot.splits.size)
        assertEquals(1, snapshot.currentKmNumber)
        stats.onTick(1000, 120, 150, 0.0)
        assertEquals(0L, stats.snapshot().total.elapsedMs)
    }

    @Test
    fun markResumeSkipsPausedGap() {
        val stats = WorkoutStats()
        stats.onTick(0, 140, 160, 0.0)
        stats.onTick(10_000, 140, 160, 30.0)
        stats.markResume(70_000)
        stats.onTick(71_000, 140, 160, 3.0)
        val snapshot = stats.snapshot()
        assertEquals(11_000L, snapshot.total.elapsedMs)
        assertEquals(33.0, snapshot.total.distanceMeters, 1e-6)
    }

    @Test
    fun maxSpeedAndMovingAverageIgnoreStops() {
        val stats = WorkoutStats()
        stats.onTick(0, null, null, 0.0, 0f)
        for (i in 1..10) stats.onTick(i * 1000L, null, null, 2.0, 2f)
        for (i in 11..20) stats.onTick(i * 1000L, null, null, 0.0, 0f)
        for (i in 21..30) stats.onTick(i * 1000L, null, null, 3.0, 3f)
        val snapshot = stats.snapshot()
        assertEquals(10.8f, snapshot.total.maxSpeedKmh!!, 1e-4f)
        assertEquals(9.0f, snapshot.total.avgMovingSpeedKmh!!, 1e-4f)
        assertEquals(6.0f, snapshot.total.avgSpeedKmh!!, 1e-3f)
    }

    @Test
    fun recordingStatsComputesMaxAndMovingSpeed() {
        val samples = listOf(
            RecordedSample(0, null, 55.7000, 37.6, 8f, null, 0),
            RecordedSample(1000, null, 55.7001, 37.6, 12f, null, 1000),
            RecordedSample(2000, null, 55.7002, 37.6, 0f, null, 2000),
            RecordedSample(3000, null, 55.7003, 37.6, 4f, null, 3000)
        )
        val snapshot = recordingStats(SavedRecording(File("speed.json"), "Темп", 0, 3000, 1000, samples))
        assertEquals(12f, snapshot.total.maxSpeedKmh!!, 1e-4f)
        assertEquals(8f, snapshot.total.avgMovingSpeedKmh!!, 1e-4f)
    }

    @Test
    fun recordingStatsReplaysSamples() {
        // Точки идут строго на север по 0.00005° в секунду — это 5.56 м за тик,
        // так что счётчик пути принимает каждый шаг целиком.
        val stepDeg = 0.00005
        val samples = (0..400).map { i ->
            RecordedSample(i * 1000L, 140, 55.7 + i * stepDeg, 37.6, 18f, 160, 10_000L + i * 1000L)
        }
        val recording = SavedRecording(File("test.json"), "Тест", 10_000, 410_000, 1000, samples)
        val snapshot = recordingStats(recording)
        val expected = 400 * DistanceAccumulator.haversineMeters(55.7, 37.6, 55.7 + stepDeg, 37.6)
        assertEquals(400_000L, snapshot.total.elapsedMs)
        assertEquals(expected, snapshot.total.distanceMeters, 1e-6)
        assertEquals(140, snapshot.total.avgHr)
        assertEquals(160, snapshot.total.avgCadence)
        // 2223.9 м за 400 с — это 20.0 км/ч, а не записанные 18 км/ч.
        assertEquals((expected * 3.6 / 400).toFloat(), snapshot.total.avgSpeedKmh!!, 1e-4f)
        assertEquals(2, snapshot.splits.size)
        assertEquals(1000.0, snapshot.splits[0].stats.distanceMeters, 1e-6)
        assertEquals(1000.0, snapshot.splits[1].stats.distanceMeters, 1e-6)
        assertEquals(3, snapshot.currentKmNumber)
    }

    @Test
    fun recordingStatsIgnoresSpeedWhileStandingStill() {
        // Стоянка: координаты не меняются, но датчик скорости продолжал отдавать
        // 18 км/ч. Раньше интеграл скорости превращал это в 180 м пути.
        val samples = (0..60).map { i ->
            RecordedSample(i * 1000L, 140, 55.7, 37.6, 18f, 160, 10_000L + i * 1000L)
        }
        val recording = SavedRecording(File("test.json"), "Стоянка", 10_000, 70_000, 1000, samples)
        val snapshot = recordingStats(recording)
        assertEquals(60_000L, snapshot.total.elapsedMs)
        assertEquals(0.0, snapshot.total.distanceMeters, 1e-9)
        assertEquals(0, snapshot.splits.size)
        assertNull(snapshot.total.avgSpeedKmh)
    }

    @Test
    fun recordingStatsWithoutSpeedHasNoDistance() {
        val samples = listOf(
            RecordedSample(0, 120, null, null, null, 150),
            RecordedSample(1000, 130, null, null, null, 160)
        )
        val recording = SavedRecording(File("test.json"), "Тест", 0, 1000, 1000, samples)
        val snapshot = recordingStats(recording)
        assertEquals(1000L, snapshot.total.elapsedMs)
        assertEquals(0.0, snapshot.total.distanceMeters, 1e-9)
        assertEquals(130, snapshot.total.avgHr)
        assertEquals(160, snapshot.total.avgCadence)
        assertNull(snapshot.total.avgPaceSecPerKm)
        assertNull(snapshot.elevation)
    }

    @Test
    fun recordingStatsComputesElevation() {
        val samples = (0..3).map { i ->
            RecordedSample(i * 1000L, null, null, null, null, altitudeM = 100f + i * 5f)
        }
        val snapshot = recordingStats(SavedRecording(File("elev.json"), "Горы", 0, 3000, 1000, samples))
        val elevation = snapshot.elevation!!
        assertEquals(15.0, elevation.gainM, 1e-9)
        assertEquals(0.0, elevation.lossM, 1e-9)
    }

    @Test
    fun pauseBoundarySamplesMakeLiveAndHistoryStatisticsEqual() {
        val stats = WorkoutStats()
        stats.onTick(0, 140, 170, 0.0)
        stats.onTick(2000, 150, 175, 6.0)
        stats.onTick(3000, 160, 180, 3.0)
        stats.markResume(103000)
        stats.onTick(104000, 170, 185, 3.0)
        val samples = listOf(
            RecordedSample(0, 140, null, null, 10.8f, 170, 0),
            RecordedSample(2000, 150, null, null, 10.8f, 175, 2000),
            RecordedSample(3000, 160, null, null, 10.8f, 180, 3000),
            RecordedSample(3000, 160, null, null, 10.8f, 180, 103000),
            RecordedSample(4000, 170, null, null, 10.8f, 185, 104000)
        )
        val replay = recordingStats(SavedRecording(File("pause.json"), "Пауза", 0, 104000, 1000, samples))
        assertEquals(4000L, replay.total.elapsedMs)
        assertEquals(stats.snapshot().total.distanceMeters, replay.total.distanceMeters, 1e-5)
        assertEquals(stats.snapshot().total.avgHr, replay.total.avgHr)
        assertEquals(stats.snapshot().total.avgCadence, replay.total.avgCadence)
    }

    @Test
    fun infiniteMetersDoNotHangOrCreateSplits() {
        val stats = WorkoutStats()
        stats.onTick(0, 140, 160, 0.0)
        stats.onTick(1000, 140, 160, Double.POSITIVE_INFINITY)
        stats.onTick(2000, 140, 160, 5.0)
        val snapshot = stats.snapshot()
        assertEquals(0, snapshot.splits.size)
        assertEquals(5.0, snapshot.total.distanceMeters, 1e-9)
        assertEquals(140, snapshot.total.avgHr)
    }

    @Test
    fun nanAndNegativeValuesAreIgnored() {
        val stats = WorkoutStats()
        stats.onTick(0, null, null, 0.0)
        stats.onTick(1000, -5, -10, Double.NaN, Float.NaN)
        stats.onTick(2000, 150, 170, 5.0, 2f)
        val snapshot = stats.snapshot()
        assertEquals(5.0, snapshot.total.distanceMeters, 1e-9)
        assertEquals(150, snapshot.total.avgHr)
        assertEquals(170, snapshot.total.avgCadence)
    }

    @Test
    fun fractionalAveragesAreRounded() {
        val stats = WorkoutStats()
        stats.onTick(0, null, null, 0.0)
        stats.onTick(1000, 100, 100, 0.0)
        stats.onTick(2000, 101, 102, 0.0)
        // (100*1000 + 101*1000)/2000 = 100.5 -> 101; каденс 101.0 -> 101.
        assertEquals(101, stats.snapshot().total.avgHr)
        assertEquals(101, stats.snapshot().total.avgCadence)
    }
}