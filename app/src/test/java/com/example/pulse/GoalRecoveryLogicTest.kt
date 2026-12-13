package com.example.pulse

import com.example.pulse.voice.GoalRecoveryLogic
import com.example.pulse.voice.VoiceCoachConfig
import com.example.pulse.workout.Goal
import com.example.pulse.workout.GuidanceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GoalRecoveryLogicTest {

    private val hrGoal = Goal.HeartRate(130, 135)
    private val paceGoal = Goal.Pace(300, 360)
    private val speedGoal = Goal.Speed(8f, 10f)

    private fun out(logic: GoalRecoveryLogic, from: Int, to: Int, bpm: Int = 160) {
        for (t in from..to) {
            assertNull(logic.onTick(t * 1000L, GuidanceKind.TOO_FAST, hrGoal, bpm, null))
        }
    }

    private fun inZone(logic: GoalRecoveryLogic, from: Int, to: Int, bpm: Int = 132): String? {
        var phrase: String? = null
        for (t in from..to) {
            phrase = logic.onTick(t * 1000L, GuidanceKind.IN_ZONE, hrGoal, bpm, null) ?: phrase
        }
        return phrase
    }

    @Test
    fun noAnnouncementWhenOutOfZoneWasShort() {
        val logic = GoalRecoveryLogic()
        out(logic, 0, 39)
        // В зоне с 40-й секунды: подтверждения в 10 с недостаточно без взведения.
        assertNull(inZone(logic, 40, 60))
    }

    @Test
    fun announcesCurrentPulseAfterFortySecondsOutAndTenInZone() {
        val logic = GoalRecoveryLogic()
        out(logic, 0, 45)
        assertNull(inZone(logic, 46, 55))
        assertEquals("Текущий пульс 132", inZone(logic, 56, 56))
        // Эпизод закрыт: дальше молчание, пока снова не накопятся 40 с вне цели.
        assertNull(inZone(logic, 57, 70))
    }

    @Test
    fun leavingZoneDuringConfirmationRestartsIt() {
        val logic = GoalRecoveryLogic()
        out(logic, 0, 40)
        assertNull(inZone(logic, 41, 45))
        // Выскочили обратно на 46-й секунде — отсчёт подтверждения начинается заново.
        out(logic, 46, 46)
        assertNull(inZone(logic, 47, 55))
        assertEquals("Текущий пульс 132", inZone(logic, 56, 57))
    }

    @Test
    fun noDataBreaksOutOfZoneStreakButKeepsArmedState() {
        val logic = GoalRecoveryLogic()
        out(logic, 0, 39)
        assertNull(logic.onTick(40_000, GuidanceKind.NO_DATA, hrGoal, null, null))
        out(logic, 41, 70)
        assertNull(inZone(logic, 71, 80))
        // Взведено после полных 40 с подряд (41..80 — с 81-й секунды входа new streak):
        // здесь вход с 71-й при streak с 41-й: 71-41=30 <40, не взведено.
    }

    @Test
    fun customThresholdsFromSettings() {
        val logic = GoalRecoveryLogic(config = { VoiceCoachConfig(outOfZoneSec = 5, recoveryConfirmSec = 2) })
        out(logic, 0, 6)
        assertNull(inZone(logic, 7, 8))
        assertEquals("Текущий пульс 132", inZone(logic, 9, 9))
    }

    @Test
    fun paceAndSpeedPhrases() {
        val paceLogic = GoalRecoveryLogic()
        for (t in 0..40) {
            assertNull(paceLogic.onTick(t * 1000L, GuidanceKind.TOO_SLOW, paceGoal, null, 400))
        }
        var pacePhrase: String? = null
        for (t in 41..51) {
            pacePhrase = paceLogic.onTick(t * 1000L, GuidanceKind.IN_ZONE, paceGoal, null, 330) ?: pacePhrase
        }
        assertEquals("Текущий темп 5 30", pacePhrase)

        val speedLogic = GoalRecoveryLogic()
        for (t in 0..40) {
            assertNull(speedLogic.onTick(t * 1000L, GuidanceKind.TOO_FAST, speedGoal, null, null, 12.5f))
        }
        var speedPhrase: String? = null
        for (t in 41..51) {
            speedPhrase = speedLogic.onTick(t * 1000L, GuidanceKind.IN_ZONE, speedGoal, null, null, 9.5f) ?: speedPhrase
        }
        assertEquals("Текущая скорость 9.5", speedPhrase)
    }

    @Test
    fun customPhrasesAreUsed() {
        val logic = GoalRecoveryLogic(
            config = { VoiceCoachConfig(outOfZoneSec = 5, recoveryConfirmSec = 1) },
            phrases = { com.example.pulse.voice.RecoveryPhrases(currentHrTemplate = "HR is %1\$d") }
        )
        out(logic, 0, 6)
        assertEquals("HR is 132", inZone(logic, 7, 8))
    }

    @Test
    fun resetClearsEpisode() {
        val logic = GoalRecoveryLogic()
        out(logic, 0, 45)
        logic.reset()
        assertNull(inZone(logic, 46, 60))
    }
}
