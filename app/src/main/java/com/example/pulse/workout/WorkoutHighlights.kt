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
 * Ищет первый по приоритету показатель, который был лучшим за год, месяц или неделю.
 * Порядок: средний темп/скорость, максимальная скорость, пульс, дистанция, время,
 * темп/скорость по километрам, пульс по километрам.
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

    private fun best(
        scope: HighlightScope,
        current: HighlightWorkout,
        kind: WorkoutKind,
        peers: List<HighlightWorkout>
    ): WorkoutHighlight? {
        val totals = peers.map { it.total }

        fun total(
            metric: HighlightMetric,
            value: Double?,
            peerValues: List<Double?>,
            higherIsBetter: Boolean
        ): WorkoutHighlight? {
            val v = value ?: return null
            val values = peerValues.filterNotNull()
            if (!isRecord(v, values, higherIsBetter)) return null
            return WorkoutHighlight(scope, metric, null, formatValue(metric, v))
        }

        // 1. Средний темп / скорость, 2. максимальная скорость.
        when (kind) {
            WorkoutKind.SLOW -> total(
                HighlightMetric.AVG_PACE,
                current.total.avgPaceSecPerKm?.toDouble(),
                totals.map { it.avgPaceSecPerKm?.toDouble() },
                higherIsBetter = false
            )?.let { return it }
            WorkoutKind.FAST -> {
                total(
                    HighlightMetric.AVG_SPEED,
                    current.total.avgSpeedKmh?.toDouble(),
                    totals.map { it.avgSpeedKmh?.toDouble() },
                    higherIsBetter = true
                )?.let { return it }
                total(
                    HighlightMetric.MAX_SPEED,
                    current.total.maxSpeedKmh?.toDouble(),
                    totals.map { it.maxSpeedKmh?.toDouble() },
                    higherIsBetter = true
                )?.let { return it }
            }
        }
        // 3. Пульс, 4. дистанция, 5. время.
        total(
            HighlightMetric.AVG_HR,
            current.total.avgHr?.toDouble(),
            totals.map { it.avgHr?.toDouble() },
            higherIsBetter = false
        )?.let { return it }
        total(
            HighlightMetric.DISTANCE,
            current.total.distanceMeters,
            totals.map { it.distanceMeters },
            higherIsBetter = true
        )?.let { return it }
        total(
            HighlightMetric.TIME,
            current.total.elapsedMs.toDouble(),
            totals.map { it.elapsedMs.toDouble() },
            higherIsBetter = true
        )?.let { return it }

        // 6. Показатели километров: сначала темп/скорость, затем пульс.
        val kmMetric = when (kind) {
            WorkoutKind.SLOW -> HighlightMetric.KM_PACE
            WorkoutKind.FAST -> HighlightMetric.KM_SPEED
        }
        splitRecord(scope, current, peers, kmMetric)?.let { return it }
        splitRecord(scope, current, peers, HighlightMetric.KM_HR)?.let { return it }
        return null
    }

    private fun splitRecord(
        scope: HighlightScope,
        current: HighlightWorkout,
        peers: List<HighlightWorkout>,
        metric: HighlightMetric
    ): WorkoutHighlight? {
        val higherIsBetter = metric == HighlightMetric.KM_SPEED
        var best: WorkoutHighlight? = null
        var bestImprovement = Double.NEGATIVE_INFINITY
        for (split in current.splits) {
            val peerSplits = peers.mapNotNull { peer ->
                peer.splits.firstOrNull { it.number == split.number }?.stats
            }
            if (peerSplits.isEmpty()) continue
            val value: Double?
            val peerValues: List<Double?>
            when (metric) {
                HighlightMetric.KM_PACE -> {
                    value = split.stats.avgPaceSecPerKm?.toDouble()
                    peerValues = peerSplits.map { it.avgPaceSecPerKm?.toDouble() }
                }
                HighlightMetric.KM_SPEED -> {
                    value = split.stats.avgSpeedKmh?.toDouble()
                    peerValues = peerSplits.map { it.avgSpeedKmh?.toDouble() }
                }
                else -> {
                    value = split.stats.avgHr?.toDouble()
                    peerValues = peerSplits.map { it.avgHr?.toDouble() }
                }
            }
            val v = value ?: continue
            val values = peerValues.filterNotNull()
            if (!isRecord(v, values, higherIsBetter)) continue
            // Если рекордных километров несколько, берём самый заметный.
            val improvement = improvement(v, values, higherIsBetter)
            if (improvement > bestImprovement) {
                bestImprovement = improvement
                best = WorkoutHighlight(scope, metric, split.number, formatValue(metric, v))
            }
        }
        return best
    }

    private fun isRecord(value: Double, peerValues: List<Double>, higherIsBetter: Boolean): Boolean {
        if (peerValues.isEmpty()) return false
        return if (higherIsBetter) {
            val bestPeer = peerValues.max()
            value > bestPeer && bestPeer > 0.0
        } else {
            val bestPeer = peerValues.min()
            value < bestPeer && bestPeer > 0.0
        }
    }

    private fun improvement(value: Double, peerValues: List<Double>, higherIsBetter: Boolean): Double =
        if (higherIsBetter) {
            val bestPeer = peerValues.max()
            (value - bestPeer) / bestPeer * 100.0
        } else {
            val bestPeer = peerValues.min()
            (bestPeer - value) / bestPeer * 100.0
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
        HighlightMetric.AVG_HR, HighlightMetric.KM_HR -> "${value.roundToInt()} уд/мин"
    }

    private fun scopeText(scope: HighlightScope): String = when (scope) {
        HighlightScope.YEAR -> "этот год"
        HighlightScope.MONTH -> "этот месяц"
        HighlightScope.WEEK -> "эту неделю"
    }

    private fun kmLabel(km: Int?): String = "${km ?: 0}-м километре"
}
