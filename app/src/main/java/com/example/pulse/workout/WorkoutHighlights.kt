package com.example.pulse.workout

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

enum class WorkoutKind { SLOW, FAST }

enum class HighlightScope { YEAR, MONTH, WEEK }

enum class HighlightMetric {
    DISTANCE,
    TIME,
    AVG_PACE,
    AVG_SPEED,
    MAX_SPEED,
    AVG_CADENCE,
    AVG_HR,
    KM_PACE,
    KM_SPEED,
    KM_HR
}

data class HighlightWorkout(
    val startedAt: Long,
    val total: SegmentView,
    val splits: List<KmSplit>
)

data class WorkoutHighlight(
    val scope: HighlightScope,
    val metric: HighlightMetric,
    val kmNumber: Int?,
    val valueText: String
)

/**
 * Ищет показатель тренировки, который был лучшим за год, месяц или неделю,
 * и выбирает среди рекордов самое заметное улучшение.
 */
object WorkoutHighlights {

    /** Выше этой максимальной скорости тренировка считается быстрой: велосипед, сноуборд и т. п. */
    const val FAST_SPEED_KMH = 15f

    private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

    private val scopes = listOf(HighlightScope.YEAR, HighlightScope.MONTH, HighlightScope.WEEK)

    fun kind(maxSpeedKmh: Float?): WorkoutKind =
        if ((maxSpeedKmh ?: 0f) > FAST_SPEED_KMH) WorkoutKind.FAST else WorkoutKind.SLOW

    fun detect(
        current: HighlightWorkout,
        others: List<HighlightWorkout>,
        zone: ZoneId
    ): WorkoutHighlight? {
        val currentKind = kind(current.total.maxSpeedKmh)
        val peers = others.filter { kind(it.total.maxSpeedKmh) == currentKind }
        if (peers.isEmpty()) return null
        for (scope in scopes) {
            val scopePeers = peers.filter { inScope(scope, current.startedAt, it.startedAt, zone) }
            if (scopePeers.isEmpty()) continue
            best(scope, current, currentKind, scopePeers)?.let { return it }
        }
        return null
    }

    fun describe(highlight: WorkoutHighlight, praise: String): String {
        val scoped = "за ${scopeText(highlight.scope)}"
        val value = "(${highlight.valueText})"
        val body = when (highlight.metric) {
            HighlightMetric.DISTANCE ->
                "ваша дистанция $value была лучшей $scoped"
            HighlightMetric.TIME ->
                "ваше время $value было лучшим $scoped"
            HighlightMetric.AVG_PACE ->
                "ваш средний темп $value был лучшим $scoped"
            HighlightMetric.AVG_SPEED ->
                "ваша средняя скорость $value была лучшей $scoped"
            HighlightMetric.MAX_SPEED ->
                "ваша максимальная скорость $value была лучшей $scoped"
            HighlightMetric.AVG_CADENCE ->
                "ваш средний каденс $value был лучшим $scoped"
            HighlightMetric.AVG_HR ->
                "ваш средний пульс $value был лучшим $scoped"
            HighlightMetric.KM_PACE ->
                "ваш средний темп на ${kmLabel(highlight.kmNumber)} $value был лучшим $scoped"
            HighlightMetric.KM_SPEED ->
                "ваша средняя скорость на ${kmLabel(highlight.kmNumber)} $value была лучшей $scoped"
            HighlightMetric.KM_HR ->
                "ваш средний пульс на ${kmLabel(highlight.kmNumber)} $value был лучшим $scoped"
        }
        val prefix = praise.trim()
        return if (prefix.isBlank()) body.replaceFirstChar { it.titlecase() } else "$prefix, $body"
    }

    private class Candidate(
        val metric: HighlightMetric,
        val kmNumber: Int?,
        val value: Double,
        val improvement: Double
    )

    private fun best(
        scope: HighlightScope,
        current: HighlightWorkout,
        kind: WorkoutKind,
        peers: List<HighlightWorkout>
    ): WorkoutHighlight? {
        val candidates = mutableListOf<Candidate>()

        fun add(
            metric: HighlightMetric,
            kmNumber: Int?,
            value: Double?,
            peerValues: List<Double?>,
            higherIsBetter: Boolean
        ) {
            val v = value ?: return
            val values = peerValues.filterNotNull()
            if (values.isEmpty()) return
            val improvement = if (higherIsBetter) {
                val bestPeer = values.max()
                if (v <= bestPeer || bestPeer <= 0.0) return
                (v - bestPeer) / bestPeer * 100.0
            } else {
                val bestPeer = values.min()
                if (v >= bestPeer || bestPeer <= 0.0) return
                (bestPeer - v) / bestPeer * 100.0
            }
            candidates += Candidate(metric, kmNumber, v, improvement)
        }

        val totals = peers.map { it.total }
        add(
            HighlightMetric.DISTANCE,
            null,
            current.total.distanceMeters,
            totals.map { it.distanceMeters },
            higherIsBetter = true
        )
        add(
            HighlightMetric.TIME,
            null,
            current.total.elapsedMs.toDouble(),
            totals.map { it.elapsedMs.toDouble() },
            higherIsBetter = true
        )
        add(
            HighlightMetric.AVG_HR,
            null,
            current.total.avgHr?.toDouble(),
            totals.map { it.avgHr?.toDouble() },
            higherIsBetter = false
        )
        when (kind) {
            WorkoutKind.SLOW -> {
                add(
                    HighlightMetric.AVG_PACE,
                    null,
                    current.total.avgPaceSecPerKm?.toDouble(),
                    totals.map { it.avgPaceSecPerKm?.toDouble() },
                    higherIsBetter = false
                )
                add(
                    HighlightMetric.AVG_CADENCE,
                    null,
                    current.total.avgCadence?.toDouble(),
                    totals.map { it.avgCadence?.toDouble() },
                    higherIsBetter = true
                )
            }
            WorkoutKind.FAST -> {
                add(
                    HighlightMetric.AVG_SPEED,
                    null,
                    current.total.avgSpeedKmh?.toDouble(),
                    totals.map { it.avgSpeedKmh?.toDouble() },
                    higherIsBetter = true
                )
                add(
                    HighlightMetric.MAX_SPEED,
                    null,
                    current.total.maxSpeedKmh?.toDouble(),
                    totals.map { it.maxSpeedKmh?.toDouble() },
                    higherIsBetter = true
                )
            }
        }

        for (split in current.splits) {
            val peerSplits = peers.mapNotNull { peer ->
                peer.splits.firstOrNull { it.number == split.number }?.stats
            }
            if (peerSplits.isEmpty()) continue
            add(
                HighlightMetric.KM_HR,
                split.number,
                split.stats.avgHr?.toDouble(),
                peerSplits.map { it.avgHr?.toDouble() },
                higherIsBetter = false
            )
            when (kind) {
                WorkoutKind.SLOW -> add(
                    HighlightMetric.KM_PACE,
                    split.number,
                    split.stats.avgPaceSecPerKm?.toDouble(),
                    peerSplits.map { it.avgPaceSecPerKm?.toDouble() },
                    higherIsBetter = false
                )
                WorkoutKind.FAST -> add(
                    HighlightMetric.KM_SPEED,
                    split.number,
                    split.stats.avgSpeedKmh?.toDouble(),
                    peerSplits.map { it.avgSpeedKmh?.toDouble() },
                    higherIsBetter = true
                )
            }
        }

        val winner = candidates.maxByOrNull { it.improvement } ?: return null
        return WorkoutHighlight(
            scope = scope,
            metric = winner.metric,
            kmNumber = winner.kmNumber,
            valueText = formatValue(winner.metric, winner.value)
        )
    }

    private fun inScope(scope: HighlightScope, startedAt: Long, peerStartedAt: Long, zone: ZoneId): Boolean {
        val current = Instant.ofEpochMilli(startedAt).atZone(zone)
        val peer = Instant.ofEpochMilli(peerStartedAt).atZone(zone)
        return when (scope) {
            HighlightScope.YEAR -> current.year == peer.year
            HighlightScope.MONTH ->
                current.year == peer.year &&
                    YearMonth.from(current) == YearMonth.from(peer)
            HighlightScope.WEEK ->
                peerStartedAt < startedAt && peerStartedAt >= startedAt - WEEK_MS
        }
    }

    private fun formatValue(metric: HighlightMetric, value: Double): String = when (metric) {
        HighlightMetric.DISTANCE -> "${PaceFormat.decimal(value / 1000.0, 2)} км"
        HighlightMetric.TIME -> durationText(value.toLong())
        HighlightMetric.AVG_PACE, HighlightMetric.KM_PACE ->
            "${PaceFormat.format(value.roundToInt())} мин/км"
        HighlightMetric.AVG_SPEED, HighlightMetric.MAX_SPEED, HighlightMetric.KM_SPEED ->
            "${PaceFormat.decimal(value, 1)} км/ч"
        HighlightMetric.AVG_CADENCE -> "${value.roundToInt()} шаг/мин"
        HighlightMetric.AVG_HR, HighlightMetric.KM_HR -> "${value.roundToInt()} уд/мин"
    }

    private fun scopeText(scope: HighlightScope): String = when (scope) {
        HighlightScope.YEAR -> "этот год"
        HighlightScope.MONTH -> "этот месяц"
        HighlightScope.WEEK -> "эту неделю"
    }

    private fun kmLabel(km: Int?): String = "${km ?: 0}-м километре"
}
