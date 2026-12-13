package com.example.pulse.voice

import com.example.pulse.workout.Goal
import com.example.pulse.workout.GuidanceKind
import com.example.pulse.workout.PaceFormat

data class PraiseAverages(
    val hr: Int?,
    val paceSecPerKm: Int?,
    val speedKmh: Float?
)

class InZonePraiseLogic(
    private val config: () -> VoiceCoachConfig = { VoiceCoachConfig() }
) {
    private var inZoneSince: Long? = null
    private var lastPeriod = 0L

    fun onTick(
        nowMs: Long,
        kind: GuidanceKind,
        goal: Goal?,
        averages: () -> PraiseAverages
    ): String? {
        if (kind != GuidanceKind.IN_ZONE || goal == null) {
            reset()
            return null
        }
        val since = inZoneSince
        if (since == null) {
            inZoneSince = nowMs
            return null
        }
        val period = (nowMs - since) / PERIOD_MS
        if (period < 1 || period == lastPeriod) return null
        val cfg = config()
        val locale = java.util.Locale.getDefault()
        val tail = when (goal) {
            is Goal.HeartRate -> averages().hr?.let {
                String.format(locale, cfg.praiseAvgHrTemplate, it)
            }
            is Goal.Pace -> averages().paceSecPerKm?.let {
                String.format(locale, cfg.praiseAvgPaceTemplate, PaceFormat.spoken(it))
            }
            is Goal.Speed -> averages().speedKmh?.let {
                String.format(locale, cfg.praiseAvgSpeedTemplate, spokenSpeed(it))
            }
        } ?: return null
        lastPeriod = period
        val word = pickRandomWord(cfg.praiseWords)
        return if (word.isBlank()) {
            String.format(locale, cfg.praiseLast2MinTemplate, tail)
        } else {
            String.format(locale, cfg.praiseLast2MinWordTemplate, word, tail)
        }
    }

    fun reset() {
        inZoneSince = null
        lastPeriod = 0
    }

    private fun spokenSpeed(kmh: Float): String =
        if (kmh == kmh.toInt().toFloat()) kmh.toInt().toString() else "%.1f".format(java.util.Locale.US, kmh)

    companion object {
        const val PERIOD_MS = 120_000L
    }
}