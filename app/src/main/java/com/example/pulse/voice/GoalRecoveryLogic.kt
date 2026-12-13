package com.example.pulse.voice

import com.example.pulse.workout.Goal
import com.example.pulse.workout.GuidanceKind
import com.example.pulse.workout.PaceFormat
import java.util.Locale

/**
 * Возврат в целевую зону после долгого отклонения: человек бежал вне цели дольше
 * порога (по умолчанию 40 с), затем вернулся и удержался в зоне подтверждение
 * (по умолчанию 10 с) — помощник называет текущее значение: «Текущий пульс 132».
 *
 * Эпизод закрывается объявлением; следующий эпизод требует нового непрерывного
 * отклонения дольше порога. Пропуски данных (NO_DATA) сбрасывают обе непрерывные
 * серии, но не снимают взведённое состояние: возврат всё равно будет объявлен,
 * когда данные вернутся и зона удержится нужное время.
 */
data class RecoveryPhrases(
    val currentHrTemplate: String = "Текущий пульс %1\$d",
    val currentPaceTemplate: String = "Текущий темп %1\$s",
    val currentSpeedTemplate: String = "Текущая скорость %1\$s"
)

class GoalRecoveryLogic(
    private val config: () -> VoiceCoachConfig = { VoiceCoachConfig() },
    private val phrases: () -> RecoveryPhrases = { RecoveryPhrases() }
) {
    private var outOfZoneSince: Long? = null
    private var inZoneSince: Long? = null
    private var armed = false

    fun onTick(
        nowMs: Long,
        kind: GuidanceKind,
        goal: Goal?,
        bpm: Int?,
        paceSecPerKm: Int?,
        speedKmh: Float? = null
    ): String? {
        if (goal == null) {
            reset()
            return null
        }
        val cfg = config()
        return when (kind) {
            GuidanceKind.TOO_FAST, GuidanceKind.TOO_SLOW -> {
                inZoneSince = null
                val since = outOfZoneSince
                if (since == null) {
                    outOfZoneSince = nowMs
                } else if (nowMs - since >= cfg.outOfZoneSec * 1000L) {
                    armed = true
                }
                null
            }
            GuidanceKind.IN_ZONE -> {
                outOfZoneSince = null
                if (!armed) {
                    inZoneSince = null
                    return null
                }
                val since = inZoneSince ?: nowMs.also { inZoneSince = it }
                if (nowMs - since < cfg.recoveryConfirmSec * 1000L) return null
                val phrase = currentPhrase(goal, bpm, paceSecPerKm, speedKmh) ?: return null
                reset()
                phrase
            }
            GuidanceKind.NO_DATA, GuidanceKind.INFO -> {
                outOfZoneSince = null
                inZoneSince = null
                null
            }
        }
    }

    private fun currentPhrase(goal: Goal, bpm: Int?, paceSecPerKm: Int?, speedKmh: Float?): String? {
        val p = phrases()
        val locale = Locale.getDefault()
        return when (goal) {
            is Goal.HeartRate -> bpm?.takeIf { it in 0..255 }
                ?.let { String.format(locale, p.currentHrTemplate, it) }
            is Goal.Pace -> paceSecPerKm?.takeIf { it > 0 }
                ?.let { String.format(locale, p.currentPaceTemplate, PaceFormat.spoken(it)) }
            is Goal.Speed -> speedKmh
                ?.takeIf { it.isFinite() && it >= 0f }
                ?.let { String.format(locale, p.currentSpeedTemplate, spokenSpeed(it)) }
        }
    }

    private fun spokenSpeed(kmh: Float): String =
        if (kmh == kmh.toInt().toFloat()) kmh.toInt().toString() else "%.1f".format(Locale.US, kmh)

    fun reset() {
        outOfZoneSince = null
        inZoneSince = null
        armed = false
    }
}
