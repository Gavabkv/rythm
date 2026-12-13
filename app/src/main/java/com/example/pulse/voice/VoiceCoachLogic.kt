package com.example.pulse.voice

import com.example.pulse.workout.Goal
import com.example.pulse.workout.GuidanceKind
import com.example.pulse.workout.PaceFormat
import com.example.pulse.workout.goalDeviationPercent

data class VoiceCoachConfig(
    val fasterWord: String = "быстрее",
    val slowerWord: String = "тише",
    val praiseWords: String = "вы молодец",
    val startDelaySec: Int = 20,
    val repeatSec: Int = 10,
    val valueDelaySec: Int = 30,
    val targetDelaySec: Int = 120,
    /** Непрерывное время вне цели, после которого возврат в зону объявляется голосом, с. */
    val outOfZoneSec: Int = 40,
    /** Сколько секунд нужно удержаться в целевой зоне, чтобы объявить возврат, с. */
    val recoveryConfirmSec: Int = 10,
    val metricHrWord: String = "Пульс",
    val metricPaceWord: String = "Темп",
    val metricSpeedWord: String = "Скорость",
    val goalWord: String = "цель",
    val praiseAvgHrTemplate: String = "ваш средний пульс был %1\$d",
    val praiseAvgPaceTemplate: String = "ваш средний темп был %1\$s",
    val praiseAvgSpeedTemplate: String = "ваша средняя скорость была %1\$s",
    val praiseLast2MinTemplate: String = "Последние 2 минуты %1\$s",
    val praiseLast2MinWordTemplate: String = "%1\$s, последние 2 минуты %2\$s"
)

class VoiceCoachLogic(
    private val config: () -> VoiceCoachConfig = { VoiceCoachConfig() }
) {
    private var outOfZoneSince: Long? = null
    private var lastSpokenAt: Long? = null

    fun onTick(
        nowMs: Long,
        kind: GuidanceKind,
        goal: Goal?,
        bpm: Int?,
        paceSecPerKm: Int?,
        speedKmh: Float? = null
    ): String? {
        if (kind != GuidanceKind.TOO_FAST && kind != GuidanceKind.TOO_SLOW) {
            reset()
            return null
        }
        val since = outOfZoneSince
        if (since == null) {
            outOfZoneSince = nowMs
            return null
        }
        val cfg = config()
        val elapsedMs = nowMs - since
        if (elapsedMs < cfg.startDelaySec * 1000L) return null
        val last = lastSpokenAt
        if (last != null && nowMs - last < effectiveRepeatMs(cfg, goal, bpm, paceSecPerKm, speedKmh)) return null
        lastSpokenAt = nowMs
        val word = pickWord(if (kind == GuidanceKind.TOO_FAST) cfg.slowerWord else cfg.fasterWord)
        val number = spokenNumber(cfg, elapsedMs, kind, goal, bpm, paceSecPerKm, speedKmh)
        val valuePart = number?.let {
            listOf(metricWord(goal, cfg), it).filter { p -> p.isNotBlank() }.joinToString(" ")
        }
        val phrase = when {
            word.isBlank() -> valuePart
            valuePart == null -> word
            else -> "$word. $valuePart"
        }
        return phrase?.ifBlank { null }
    }

    /**
     * Близко к границе цели подсказки повторяются чаще: отклонение <2% — вдвое чаще,
     * 2–3% — в полтора раза, дальше — частота из настроек. Первая подсказка и задержки
     * значения/границы не ускоряются.
     */
    private fun effectiveRepeatMs(
        cfg: VoiceCoachConfig,
        goal: Goal?,
        bpm: Int?,
        paceSecPerKm: Int?,
        speedKmh: Float?
    ): Long {
        val deviation = goalDeviationPercent(goal, bpm, paceSecPerKm, speedKmh)
        val multiplier = when {
            deviation == null -> 1.0
            deviation < 2.0 -> 2.0
            deviation < 3.0 -> 1.5
            else -> 1.0
        }
        return (cfg.repeatSec * 1000L / multiplier).toLong()
    }

    private fun pickWord(raw: String): String = pickRandomWord(raw)

    private fun metricWord(goal: Goal?, cfg: VoiceCoachConfig): String = when (goal) {
        is Goal.HeartRate -> cfg.metricHrWord
        is Goal.Pace -> cfg.metricPaceWord
        is Goal.Speed -> cfg.metricSpeedWord
        null -> ""
    }

    private fun spokenNumber(
        cfg: VoiceCoachConfig,
        elapsedMs: Long,
        kind: GuidanceKind,
        goal: Goal?,
        bpm: Int?,
        paceSecPerKm: Int?,
        speedKmh: Float?
    ): String? {
        if (elapsedMs >= cfg.targetDelaySec * 1000L) {
            val boundary = boundaryNumber(kind, goal) ?: return null
            val current = currentNumber(goal, bpm, paceSecPerKm, speedKmh)
            return if (current == null) boundary else "$current, ${cfg.goalWord} $boundary"
        }
        if (elapsedMs >= cfg.valueDelaySec * 1000L) {
            return currentNumber(goal, bpm, paceSecPerKm, speedKmh)
        }
        return null
    }

    private fun currentNumber(goal: Goal?, bpm: Int?, paceSecPerKm: Int?, speedKmh: Float?): String? =
        when (goal) {
            is Goal.HeartRate -> bpm?.toString()
            is Goal.Pace -> paceSecPerKm?.let { spokenPace(it) }
            is Goal.Speed -> speedKmh?.let { spokenSpeed(it) }
            null -> null
        }

    private fun boundaryNumber(kind: GuidanceKind, goal: Goal?): String? = when (goal) {
        is Goal.HeartRate ->
            (if (kind == GuidanceKind.TOO_FAST) goal.maxBpm else goal.minBpm).toString()
        is Goal.Pace ->
            spokenPace(if (kind == GuidanceKind.TOO_FAST) goal.minSecPerKm else goal.maxSecPerKm)
        is Goal.Speed ->
            spokenSpeed(if (kind == GuidanceKind.TOO_FAST) goal.maxKmh else goal.minKmh)
        null -> null
    }

    private fun spokenPace(totalSeconds: Int): String = PaceFormat.spoken(totalSeconds)

    private fun spokenSpeed(kmh: Float): String =
        if (kmh == kmh.toInt().toFloat()) kmh.toInt().toString() else "%.1f".format(java.util.Locale.US, kmh)

    fun reset() {
        outOfZoneSince = null
        lastSpokenAt = null
    }
}

fun pickRandomWord(raw: String): String {
    val words = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    return if (words.isEmpty()) "" else words.random()
}