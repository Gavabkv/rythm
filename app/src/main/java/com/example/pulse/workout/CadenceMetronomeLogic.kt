package com.example.pulse.workout

import kotlin.math.roundToInt

class CadenceMetronomeLogic {

    private var target: Int? = null
    private var outsideSince: Long? = null
    private var insideSince: Long? = null
    /** Момент последней коррекции (любой цели). */
    private var lastCorrectionAt: Long? = null
    /** Направление отклонения прошлого тика (`kind`), для «смены направления». */
    private var lastDirection: GuidanceKind? = null
    /** Был ли прошлый тик «в цели», для «пересечении цели». */
    private var wasInZone: Boolean = false
    /** С какого момента «бегун в ритм» (±RHYTHM_TOLERANCE от цели метронома), но всё ещё вне цели. */
    private var inRhythmSince: Long? = null
    /** С какого момента «бегун стабильно быстрее метронома» и вне цели (страховка 60 с). */
    private var fasterSince: Long? = null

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
            // метроном стабилен в цели; сброс «вне цели» таймеров
            inRhythmSince = null
            fasterSince = null
            lastDirection = null
            if (target == null) return null
            val since = insideSince ?: nowMs.also {
                insideSince = it
                target = cadence
            }
            if (nowMs - since >= ZONE_DURATION_MS) {
                reset()
                return null
            }
            wasInZone = true
            return target
        }
        insideSince = null
        val since = outsideSince ?: nowMs.also { outsideSince = it }
        if (target == null && nowMs - since <= ZONE_DURATION_MS) return null

        // === Выдержка после коррекции (цель — метроном без рыскания) ===
        val tgt = target ?: cadence
        // «Бегун в ритм» — сглаженный каденс в пределах ±RHYTHM_TOLERANCE от цели метронома.
        val inRhythm = kotlin.math.abs(cadence - tgt) <= RHYTHM_TOLERANCE
        inRhythmSince = if (inRhythm) inRhythmSince ?: nowMs else null
        // «бегун стабильно быстрее метронома» (и вне цели)
        val fasterThanMetro = cadence > tgt + RHYTHM_TOLERANCE
        fasterSince = if (fasterThanMetro) fasterSince ?: nowMs else null
        // «смена направления» — kind чередуется; «пересечении цели» — выход из цели после «в цели».
        val directionChanged = lastDirection != null && lastDirection != kind
        val crossing = directionChanged || wasInZone
        val minElapsed = lastCorrectionAt == null || nowMs - lastCorrectionAt!! >= MIN_BETWEEN_MS
        val inRhythmHeld = inRhythmSince != null && nowMs - inRhythmSince!! >= MIN_BETWEEN_MS
        // страховка: через STUCK_MS бегун всё ещё быстрее метронома и вне цели — коррекция от свежего каденса
        val insurance = fasterSince != null && nowMs - fasterSince!! >= STUCK_MS

        val shouldCorrect = when {
            crossing -> true                                            // при пересечении цели / смене направления сразу
            !minElapsed && !insurance -> false                          // выдержка MIN_BETWEEN_MS после коррекции
            inRhythmHeld -> true                                        // в ритме MIN_BETWEEN_MS, но вне цели
            !fasterThanMetro -> true                                    // медленнее метронома и вне цели — снова
            fasterThanMetro -> insurance                                // стабильно быстрее метронома — ждать (или страховка)
            else -> false
        }
        wasInZone = false
        if (!shouldCorrect) return target

        val next = (cadence * factor.coerceIn(1 - step, 1 + step)).roundToInt()
        target = next
        lastCorrectionAt = nowMs
        lastDirection = kind
        inRhythmSince = null
        fasterSince = null
        return next
    }

    fun reset() {
        target = null
        outsideSince = null
        insideSince = null
        lastCorrectionAt = null
        lastDirection = null
        wasInZone = false
        inRhythmSince = null
        fasterSince = null
    }

    companion object {
        private const val ZONE_DURATION_MS = 60_000L
        /** Минимальная пауза между коррекциями. */
        private const val MIN_BETWEEN_MS = 30_000L
        /** Страховка: столько ждать, если бегун всё ещё быстрее метронома и вне цели. */
        private const val STUCK_MS = 60_000L
        /** «Бегун в ритм» — каденс в пределах ±N шаг/мин от цели метронома. */
        private const val RHYTHM_TOLERANCE = 3
    }
}
