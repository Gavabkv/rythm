package com.example.pulse

import com.example.pulse.voice.InZonePraiseLogic
import com.example.pulse.voice.PraiseAverages
import com.example.pulse.voice.VoiceCoachConfig
import com.example.pulse.workout.Goal
import com.example.pulse.workout.GuidanceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InZonePraiseLogicTest {

    private val hrGoal = Goal.HeartRate(120, 150)
    private val paceGoal = Goal.Pace(300, 360)
    private val speedGoal = Goal.Speed(8f, 10f)
    private val hrAvg = { PraiseAverages(130, null, null) }

    @Test
    fun silentBeforeTwoMinutesInZone() {
        val logic = InZonePraiseLogic()
        assertNull(logic.onTick(0, GuidanceKind.IN_ZONE, hrGoal, hrAvg))
        assertNull(logic.onTick(119_000, GuidanceKind.IN_ZONE, hrGoal, hrAvg))
    }

    @Test
    fun speaksAtTwoMinutesThenEveryTwoMinutes() {
        val logic = InZonePraiseLogic()
        logic.onTick(0, GuidanceKind.IN_ZONE, hrGoal, hrAvg)
        assertEquals(
            "вы молодец, последние 2 минуты ваш средний пульс был 130",
            logic.onTick(120_000, GuidanceKind.IN_ZONE, hrGoal, hrAvg)
        )
        assertNull(logic.onTick(180_000, GuidanceKind.IN_ZONE, hrGoal, hrAvg))
        assertEquals(
            "вы молодец, последние 2 минуты ваш средний пульс был 130",
            logic.onTick(240_000, GuidanceKind.IN_ZONE, hrGoal, hrAvg)
        )
    }

    @Test
    fun leavingZoneResetsTimer() {
        val logic = InZonePraiseLogic()
        logic.onTick(0, GuidanceKind.IN_ZONE, hrGoal, hrAvg)
        logic.onTick(120_000, GuidanceKind.IN_ZONE, hrGoal, hrAvg)
        assertNull(logic.onTick(130_000, GuidanceKind.TOO_FAST, hrGoal, hrAvg))
        assertNull(logic.onTick(140_000, GuidanceKind.IN_ZONE, hrGoal, hrAvg))
        assertNull(logic.onTick(250_000, GuidanceKind.IN_ZONE, hrGoal, hrAvg))
        assertEquals(
            "вы молодец, последние 2 минуты ваш средний пульс был 130",
            logic.onTick(260_000, GuidanceKind.IN_ZONE, hrGoal, hrAvg)
        )
    }

    @Test
    fun paceGoalSpeaksPace() {
        val logic = InZonePraiseLogic()
        logic.onTick(0, GuidanceKind.IN_ZONE, paceGoal) { PraiseAverages(null, 330, null) }
        assertEquals(
            "вы молодец, последние 2 минуты ваш средний темп был 5 30",
            logic.onTick(120_000, GuidanceKind.IN_ZONE, paceGoal) { PraiseAverages(null, 330, null) }
        )
    }

    @Test
    fun speedGoalSpeaksSpeed() {
        val logic = InZonePraiseLogic()
        logic.onTick(0, GuidanceKind.IN_ZONE, speedGoal) { PraiseAverages(null, null, 8f) }
        assertEquals(
            "вы молодец, последние 2 минуты ваша средняя скорость была 8",
            logic.onTick(120_000, GuidanceKind.IN_ZONE, speedGoal) { PraiseAverages(null, null, 8f) }
        )
    }

    @Test
    fun noAverageNoSpeech() {
        val logic = InZonePraiseLogic()
        logic.onTick(0, GuidanceKind.IN_ZONE, hrGoal) { PraiseAverages(null, null, null) }
        assertNull(logic.onTick(120_000, GuidanceKind.IN_ZONE, hrGoal) { PraiseAverages(null, null, null) })
    }

    @Test
    fun blankPraiseWordsSpeakOnlyValue() {
        val logic = InZonePraiseLogic { VoiceCoachConfig(praiseWords = "") }
        logic.onTick(0, GuidanceKind.IN_ZONE, hrGoal, hrAvg)
        assertEquals(
            "Последние 2 минуты ваш средний пульс был 130",
            logic.onTick(120_000, GuidanceKind.IN_ZONE, hrGoal, hrAvg)
        )
    }

    @Test
    fun picksRandomPraiseFromCommaList() {
        val allowed = setOf("молодец", "отлично", "так держать")
        val logic = InZonePraiseLogic { VoiceCoachConfig(praiseWords = "молодец, отлично, так держать") }
        logic.onTick(0, GuidanceKind.IN_ZONE, hrGoal, hrAvg)
        val seen = mutableSetOf<String>()
        for (i in 1..200) {
            val phrase = logic.onTick(i * 120_000L, GuidanceKind.IN_ZONE, hrGoal, hrAvg)!!
            val word = phrase.substringBefore(",")
            assertTrue(word in allowed)
            seen.add(word)
        }
        assertEquals(allowed, seen)
    }
}