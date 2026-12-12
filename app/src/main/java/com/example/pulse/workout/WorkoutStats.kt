package com.example.pulse.workout

import kotlin.math.roundToInt

data class SegmentView(
    val distanceMeters: Double,
    val elapsedMs: Long,
    val avgHr: Int?,
    val avgCadence: Int?,
    val avgPaceSecPerKm: Int?,
    val avgSpeedKmh: Float?,
    /** Средняя длина шага, м: путь за время с каденсом, делённый на число шагов. */
    val avgStrideMeters: Float? = null,
    /** Максимальная зафиксированная скорость. */
    val maxSpeedKmh: Float? = null,
    /** Средняя скорость только за время движения (ССД), остановки не учитываются. */
    val avgMovingSpeedKmh: Float? = null
)

data class KmSplit(val number: Int, val stats: SegmentView)

data class WorkoutStatsSnapshot(
    val total: SegmentView,
    val currentKmNumber: Int,
    val currentKm: SegmentView,
    val splits: List<KmSplit>,
    /** Набор/сброс высоты; null, если в записи нет высот. */
    val elevation: ElevationStats? = null
)

class WorkoutStats {

    private class Segment {
        var distanceMeters = 0.0
        var elapsedMs = 0L
        private var hrSum = 0L
        private var hrDurationMs = 0L
        private var cadenceSum = 0L
        private var cadenceDurationMs = 0L
        private var strideDistanceMeters = 0.0
        private var strideSteps = 0.0
        private var maxSpeedMps: Float? = null
        private var movingTimeMs = 0L
        private var movingSpeedSum = 0.0

        fun add(dtMs: Long, meters: Double, hr: Int?, cadence: Int?, speedMps: Float? = null) {
            val safeMeters = if (meters.isFinite() && meters >= 0.0) meters else 0.0
            val safeSpeed = speedMps?.takeIf { it.isFinite() && it >= 0f }
            val safeHr = hr?.takeIf { it in 0..255 }
            val safeCadence = cadence?.takeIf { it >= 0 }
            if (dtMs <= 0) return
            elapsedMs += dtMs
            distanceMeters += safeMeters
            // Скорость учитываем только на участках с реальным перемещением:
            // на стоянке датчик может продолжать отдавать прошлое значение.
            if (safeSpeed != null && safeMeters > 0) {
                if (maxSpeedMps == null || safeSpeed > maxSpeedMps!!) maxSpeedMps = safeSpeed
                if (safeSpeed >= MIN_MOVING_SPEED_MPS) {
                    movingTimeMs += dtMs
                    movingSpeedSum += safeSpeed.toDouble() * dtMs
                }
            }
            if (safeHr != null) {
                hrSum += safeHr.toLong() * dtMs
                hrDurationMs += dtMs
            }
            if (safeCadence != null) {
                cadenceSum += safeCadence.toLong() * dtMs
                cadenceDurationMs += dtMs
                // Шаги считаем только там, где они реально есть, и путь сопоставляем
                // с тем же временем — иначе стоянка (дрейф GPS) завышает длину шага.
                if (safeCadence > 0) {
                    strideDistanceMeters += safeMeters
                    strideSteps += safeCadence * dtMs / 60_000.0
                }
            }
        }

        fun view(): SegmentView = SegmentView(
            distanceMeters = distanceMeters,
            elapsedMs = elapsedMs,
            avgHr = if (hrDurationMs > 0) (hrSum.toDouble() / hrDurationMs).roundToInt() else null,
            avgCadence = if (cadenceDurationMs > 0) (cadenceSum.toDouble() / cadenceDurationMs).roundToInt() else null,
            avgPaceSecPerKm = if (elapsedMs > 0 && distanceMeters >= MIN_PACE_DISTANCE_M) {
                (elapsedMs / distanceMeters).roundToInt()
            } else {
                null
            },
            avgSpeedKmh = if (distanceMeters >= MIN_PACE_DISTANCE_M && elapsedMs > 0) {
                (distanceMeters * 3600.0 / elapsedMs).toFloat()
            } else {
                null
            },
            avgStrideMeters = if (strideSteps >= MIN_STRIDE_STEPS &&
                strideDistanceMeters >= MIN_STRIDE_DISTANCE_M
            ) {
                (strideDistanceMeters / strideSteps).toFloat()
            } else {
                null
            },
            maxSpeedKmh = maxSpeedMps?.times(3.6f),
            avgMovingSpeedKmh = if (movingTimeMs > 0) {
                (movingSpeedSum * 3.6 / movingTimeMs).toFloat()
            } else {
                null
            }
        )
    }

    private var total = Segment()
    private var current = Segment()
    private var kmNumber = 1
    private val splits = mutableListOf<KmSplit>()
    private var lastTickMs: Long? = null

    fun reset() {
        total = Segment()
        current = Segment()
        kmNumber = 1
        splits.clear()
        lastTickMs = null
    }

    fun markResume(nowMs: Long) {
        lastTickMs = nowMs
    }

    /**
     * @param meters приращение пути за тик, м. Считается по координатам GPS
     * (`DistanceAccumulator`), поэтому не зависит от сглаженной скорости.
     * @param speedMps скорость для записей без GPS (беговая дорожка): путь
     * интегрируется по ней, только если [meters] не задано.
     */
    fun onTick(
        nowMs: Long,
        hr: Int?,
        cadence: Int?,
        meters: Double?,
        speedMps: Float? = null
    ) {
        val prev = lastTickMs
        lastTickMs = nowMs
        if (prev == null) return
        val dtMs = nowMs - prev
        if (dtMs <= 0) return
        val safeSpeed = speedMps?.takeIf { it.isFinite() && it >= 0f }
        val safeHr = hr?.takeIf { it in 0..255 }
        val safeCadence = cadence?.takeIf { it >= 0 }
        val safeMeters = meters?.takeIf { it.isFinite() && it >= 0.0 }
            ?: ((safeSpeed ?: 0f).toDouble() * dtMs / 1000.0)
        total.add(dtMs, safeMeters, safeHr, safeCadence, safeSpeed)
        var distLeft = safeMeters
        var timeLeft = dtMs
        while (distLeft >= KM_METERS - current.distanceMeters) {
            val room = KM_METERS - current.distanceMeters
            val takeTime = if (distLeft == room) timeLeft else (timeLeft * room / distLeft).toLong()
            current.add(takeTime, room, safeHr, safeCadence, safeSpeed)
            splits.add(KmSplit(kmNumber, current.view()))
            kmNumber++
            current = Segment()
            distLeft -= room
            timeLeft -= takeTime
        }
        current.add(timeLeft, distLeft, safeHr, safeCadence, safeSpeed)
    }

    fun snapshot(): WorkoutStatsSnapshot = WorkoutStatsSnapshot(
        total = total.view(),
        currentKmNumber = kmNumber,
        currentKm = current.view(),
        splits = splits.toList()
    )

    companion object {
        private const val KM_METERS = 1000.0
        private const val MIN_PACE_DISTANCE_M = 50.0
        private const val MIN_STRIDE_STEPS = 20.0
        private const val MIN_STRIDE_DISTANCE_M = 20.0
        private const val MIN_MOVING_SPEED_MPS = 0.5f
    }
}

fun recordingStats(recording: SavedRecording): WorkoutStatsSnapshot {
    val stats = WorkoutStats()
    val distance = RecordedDistance()
    val elevation = ElevationAccumulator()
    for (sample in recording.samples) {
        val timestampMs = sample.timestampMs ?: (recording.startedAt + sample.elapsedMs)
        elevation.add(sample.altitudeM)
        stats.onTick(
            recording.startedAt + sample.elapsedMs,
            sample.hr,
            sample.cadence,
            distance.delta(sample, timestampMs),
            sample.speedKmh?.div(3.6f)
        )
    }
    return stats.snapshot().copy(elevation = elevation.stats())
}