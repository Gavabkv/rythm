package com.example.pulse.workout

import com.example.pulse.location.LocationFix
import kotlin.math.roundToInt

/** Участок трека одного цвета; соседние участки делят граничную точку. */
data class ColoredTrackSegment(val points: List<LocationFix>, val colorArgb: Int)

/**
 * Трек, раскрашенный по скорости. Границы шкалы — 5-й и 95-й перцентили,
 * чтобы одиночные выбросы GPS не растягивали всю палитру.
 */
data class SpeedTrack(
    val segments: List<ColoredTrackSegment>,
    val minSpeedKmh: Float?,
    val maxSpeedKmh: Float?
)

private val PALETTE = intArrayOf(
    0xFF3B5BDB.toInt(),
    0xFF1098AD.toInt(),
    0xFF2F9E44.toInt(),
    0xFF7CB518.toInt(),
    0xFFF2C043.toInt(),
    0xFFF08C00.toInt(),
    0xFFE8590C.toInt(),
    0xFFC92A2A.toInt()
)

private const val TRACK_GAP_MS = 10_000L
private const val MIN_BIN_SPEED_KMH = 1f
private const val MIN_SPREAD_KMH = 1f
private const val LOW_PERCENTILE = 0.05f
private const val HIGH_PERCENTILE = 0.95f

/** Цвета шкалы скорости от медленного к быстрому — для легенды на экране истории. */
fun speedTrackPalette(): List<Int> = PALETTE.toList()

/**
 * Собирает участки трека одинакового цвета по скорости.
 * Сэмплы без скорости (или без координат) не выкидывают точки из трека:
 * им достаётся цвет ближайшей известной скорости.
 */
fun speedTrackSegments(
    samples: List<RecordedSample>,
    fallbackColorArgb: Int,
    alpha: Int = 255
): SpeedTrack {
    val fixes = ArrayList<LocationFix>(samples.size)
    val speeds = ArrayList<Float?>(samples.size)
    val starts = ArrayList<Boolean>(samples.size)
    var prevElapsedMs: Long? = null
    var prevTimestampMs: Long? = null
    var broken = true
    for (sample in samples) {
        val prev = prevElapsedMs
        val prevWall = prevTimestampMs
        prevElapsedMs = sample.elapsedMs
        prevTimestampMs = sample.timestampMs
        // Пауза или разрыв сигнала: новый участок, прямую через него не рисуем.
        // Пауза не попадает в elapsedMs — смотрим также wall-clock разрыв.
        if (prev != null && sample.elapsedMs - prev > TRACK_GAP_MS) broken = true
        if (prevWall != null && sample.timestampMs != null &&
            sample.timestampMs - prevWall > TRACK_GAP_MS
        ) {
            broken = true
        }
        val lat = sample.latitude?.takeIf { it.isFinite() && it in -90.0..90.0 }
        val lon = sample.longitude?.takeIf { it.isFinite() && it in -180.0..180.0 }
        if (lat == null || lon == null) {
            broken = true
            continue
        }
        fixes.add(LocationFix(lat, lon))
        speeds.add(sample.speedKmh?.takeIf { it.isFinite() && it >= 0f })
        starts.add(broken)
        broken = false
    }
    if (fixes.size < 2) return SpeedTrack(emptyList(), null, null)

    val known = speeds.filterNotNull().filter { it.isFinite() && it >= MIN_BIN_SPEED_KMH }.sorted()
    val lo = known.getOrNull((known.size * LOW_PERCENTILE).toInt().coerceAtMost(known.lastIndex))
    val hi = known.getOrNull((known.size * HIGH_PERCENTILE).toInt().coerceAtMost(known.lastIndex))
    val scale = if (lo != null && hi != null && hi - lo >= MIN_SPREAD_KMH) lo to hi else null
    val uniformColor = applyAlpha(
        if (known.isEmpty()) fallbackColorArgb else PALETTE[PALETTE.size / 2],
        alpha
    )

    var lastSpeed: Float? = null
    fun colorFor(speed: Float?): Int {
        val safeSpeed = speed?.takeIf { it.isFinite() && it >= 0f }
        if (safeSpeed != null) lastSpeed = safeSpeed
        if (scale == null) return uniformColor
        val value = (safeSpeed ?: lastSpeed) ?: scale.first
        val t = ((value - scale.first) / (scale.second - scale.first)).coerceIn(0f, 1f)
        val index = (t * (PALETTE.size - 1)).roundToInt()
        return applyAlpha(PALETTE[index], alpha)
    }

    val segments = ArrayList<ColoredTrackSegment>()
    var currentColor = colorFor(speeds[0])
    var currentPoints = arrayListOf(fixes[0])
    for (i in 1 until fixes.size) {
        val color = colorFor(speeds[i] ?: speeds[i - 1])
        if (starts[i]) {
            if (currentPoints.size >= 2) {
                segments.add(ColoredTrackSegment(currentPoints, currentColor))
            }
            currentPoints = arrayListOf(fixes[i])
            currentColor = color
            continue
        }
        if (color != currentColor) {
            currentPoints.add(fixes[i])
            segments.add(ColoredTrackSegment(currentPoints, currentColor))
            currentPoints = arrayListOf(fixes[i])
            currentColor = color
        } else {
            currentPoints.add(fixes[i])
        }
    }
    if (currentPoints.size >= 2) {
        segments.add(ColoredTrackSegment(currentPoints, currentColor))
    }
    return SpeedTrack(segments, scale?.first, scale?.second)
}

private fun applyAlpha(argb: Int, alpha: Int): Int =
    (alpha.coerceIn(0, 255) shl 24) or (argb and 0x00FFFFFF)
