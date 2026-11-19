package com.example.pulse.workout

import kotlin.math.roundToInt

class CadenceMetronomeLogic {

    private var target: Int? = null
    private var outsideSince: Long? = null
    private var insideSince: Long? = null
    private var heartRateAdjustedAt: Long? = null
    private var heartRateDirection: GuidanceKind? = null

    fun onTick(
        nowMs: Long,
        kind: GuidanceKind,
        cadence: Int?,
        paceSecPerKm: Int?,
        speedKmh: Float?,
        goal: Goal?,
        maxStepPercent: Int
    ): Int? {
        if (kind == GuidanceKind.NO_DATA || kind == GuidanceKind.INFO ||
            cadence == null || cadence <= 0 || goal == null
        ) {
            reset()
            return null
        }
        val step = maxStepPercent / 100.0
        val factor = when (goal) {
            is Goal.HeartRate -> if (kind == GuidanceKind.TOO_SLOW) 1 + step else 1 - step
            is Goal.Pace -> {
                if (paceSecPerKm == null || paceSecPerKm <= 0) {
                    reset()
                    return null
                }
                val desired = if (kind == GuidanceKind.TOO_SLOW) goal.maxSecPerKm else goal.minSecPerKm
                paceSecPerKm.toDouble() / desired
            }
            is Goal.Speed -> {
                if (speedKmh == null || !speedKmh.isFinite() || speedKmh <= 0f) {
                    reset()
                    return null
                }
                val desired = if (kind == GuidanceKind.TOO_SLOW) goal.minKmh else goal.maxKmh
                desired.toDouble() / speedKmh
            }
        }
        if (kind == GuidanceKind.IN_ZONE) {
            outsideSince = null
            heartRateAdjustedAt = null
            heartRateDirection = null
            if (target == null) return null
            val since = insideSince ?: nowMs.also {
                insideSince = it
                target = cadence
            }
            if (nowMs - since >= ZONE_DURATION_MS) {
                reset()
                return null
            }
            return target
        }
        insideSince = null
        val since = outsideSince ?: nowMs.also { outsideSince = it }
        if (target == null && nowMs - since <= ZONE_DURATION_MS) return null

        if (goal is Goal.HeartRate) {
            val adjustedAt = heartRateAdjustedAt
            // Пульс реагирует с задержкой: удерживаем ритм между коррекциями в одну сторону.
            if (target != null && heartRateDirection == kind && adjustedAt != null &&
                nowMs - adjustedAt < HEART_RATE_ADJUSTMENT_MS
            ) return target
            heartRateAdjustedAt = nowMs
            heartRateDirection = kind
        }
        val next = (cadence * factor.coerceIn(1 - step, 1 + step)).roundToInt()
        target = next
        return next
    }

    fun reset() {
        target = null
        outsideSince = null
        insideSince = null
        heartRateAdjustedAt = null
        heartRateDirection = null
    }

    companion object {
        private const val ZONE_DURATION_MS = 60_000L
        private const val HEART_RATE_ADJUSTMENT_MS = 30_000L
    }
}
