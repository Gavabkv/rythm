package com.example.pulse

import com.example.pulse.voice.VoiceCoachConfig
import com.example.pulse.voice.VoiceCoachLogic
import com.example.pulse.workout.Goal
import com.example.pulse.workout.GuidanceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCoachLogicTest {

    private val hrGoal = Goal.HeartRate(120, 150)
    private val paceGoal = Goal.Pace(300, 360)
    private val speedGoal = Goal.Speed(8f, 10f)

    private fun tickSeconds(
        logic: VoiceCoachLogic,
        from: Int,
        to: Int,
        kind: GuidanceKind,
        goal: Goal? = null,
        bpm: Int? = null,
        pace: Int? = null,
        speed: Float? = null
    ): List<Int> {
        val spoken = mutableListOf<Int>()
        for (t in from..to) {
            if (logic.onTick(t * 1000L, kind, goal, bpm, pace, speed) != null) spoken.add(t)
        }
        return spoken
    }

    @Test
    fun silentWhileInZone() {
        val logic = VoiceCoachLogic()
        assertNull(logic.onTick(0, GuidanceKind.IN_ZONE, hrGoal, 130, null))
        assertNull(logic.onTick(60_000, GuidanceKind.IN_ZONE, hrGoal, 130, null))
    }

    @Test
    fun silentForFirstTwentySecondsOutOfZone() {
        val logic = VoiceCoachLogic()
        val spoken = tickSeconds(logic, 0, 19, GuidanceKind.TOO_FAST, hrGoal, bpm = 160)
        assertEquals(emptyList<Int>(), spoken)
    }

    @Test
    fun speaksAtTwentySecondsThenEveryTen() {
        val logic = VoiceCoachLogic()
        val spoken = tickSeconds(logic, 0, 60, GuidanceKind.TOO_SLOW, hrGoal, bpm = 100)
        assertEquals(listOf(20, 30, 40, 50, 60), spoken)
    }

    @Test
    fun phraseDependsOnDirection() {
        val logic = VoiceCoachLogic()
        tickSeconds(logic, 0, 19, GuidanceKind.TOO_FAST, hrGoal, bpm = 160)
        assertEquals("тише", logic.onTick(20_000, GuidanceKind.TOO_FAST, hrGoal, 160, null))
        logic.reset()
        tickSeconds(logic, 0, 19, GuidanceKind.TOO_SLOW, hrGoal, bpm = 100)
        assertEquals("быстрее", logic.onTick(20_000, GuidanceKind.TOO_SLOW, hrGoal, 100, null))
    }

    @Test
    fun customWordsAndDelays() {
        val logic = VoiceCoachLogic {
            VoiceCoachConfig(
                fasterWord = "ускорься",
                slowerWord = "замедлись",
                startDelaySec = 5,
                repeatSec = 5,
                valueDelaySec = 100,
                targetDelaySec = 200
            )
        }
        val spoken = tickSeconds(logic, 0, 20, GuidanceKind.TOO_FAST, hrGoal, bpm = 160)
        assertEquals(listOf(5, 10, 15, 20), spoken)
        logic.reset()
        tickSeconds(logic, 0, 4, GuidanceKind.TOO_SLOW, hrGoal, bpm = 100)
        assertEquals("ускорься", logic.onTick(5_000, GuidanceKind.TOO_SLOW, hrGoal, 100, null))
        logic.reset()
        tickSeconds(logic, 0, 4, GuidanceKind.TOO_FAST, hrGoal, bpm = 160)
        assertEquals("замедлись", logic.onTick(5_000, GuidanceKind.TOO_FAST, hrGoal, 160, null))
    }

    @Test
    fun hrCurrentValueAfterThirtySeconds() {
        val logic = VoiceCoachLogic()
        tickSeconds(logic, 0, 19, GuidanceKind.TOO_FAST, hrGoal, bpm = 160)
        assertEquals("тише", logic.onTick(20_000, GuidanceKind.TOO_FAST, hrGoal, 160, null))
        assertEquals("тише. Пульс 160", logic.onTick(30_000, GuidanceKind.TOO_FAST, hrGoal, 160, null))
        assertEquals("тише. Пульс 162", logic.onTick(40_000, GuidanceKind.TOO_FAST, hrGoal, 162, null))
    }

    @Test
    fun hrCurrentAndNearestBoundaryAfterTwoMinutes() {
        val logic = VoiceCoachLogic()
        tickSeconds(logic, 0, 119, GuidanceKind.TOO_FAST, hrGoal, bpm = 160)
        assertEquals("тише. Пульс 160, цель 150", logic.onTick(120_000, GuidanceKind.TOO_FAST, hrGoal, 160, null))
        logic.reset()
        tickSeconds(logic, 0, 119, GuidanceKind.TOO_SLOW, hrGoal, bpm = 100)
        assertEquals("быстрее. Пульс 100, цель 120", logic.onTick(120_000, GuidanceKind.TOO_SLOW, hrGoal, 100, null))
    }

    @Test
    fun paceCurrentValueSpokenAsMinutesSeconds() {
        val logic = VoiceCoachLogic()
        tickSeconds(logic, 0, 29, GuidanceKind.TOO_SLOW, paceGoal, pace = 400)
        assertEquals("быстрее. Темп 6 40", logic.onTick(30_000, GuidanceKind.TOO_SLOW, paceGoal, null, 400))
        logic.reset()
        tickSeconds(logic, 0, 29, GuidanceKind.TOO_FAST, paceGoal, pace = 255)
        assertEquals("тише. Темп 4 15", logic.onTick(30_000, GuidanceKind.TOO_FAST, paceGoal, null, 255))
    }

    @Test
    fun paceCurrentAndNearestBoundaryAfterTwoMinutes() {
        val logic = VoiceCoachLogic()
        tickSeconds(logic, 0, 119, GuidanceKind.TOO_SLOW, paceGoal, pace = 400)
        assertEquals("быстрее. Темп 6 40, цель 6 00", logic.onTick(120_000, GuidanceKind.TOO_SLOW, paceGoal, null, 400))
        logic.reset()
        tickSeconds(logic, 0, 119, GuidanceKind.TOO_FAST, paceGoal, pace = 250)
        assertEquals("тише. Темп 4 10, цель 5 00", logic.onTick(120_000, GuidanceKind.TOO_FAST, paceGoal, null, 250))
    }

    @Test
    fun speedCurrentValueAfterThirtySeconds() {
        val logic = VoiceCoachLogic()
        tickSeconds(logic, 0, 29, GuidanceKind.TOO_SLOW, speedGoal, speed = 6.5f)
        assertEquals("быстрее. Скорость 6.5", logic.onTick(30_000, GuidanceKind.TOO_SLOW, speedGoal, null, null, 6.5f))
    }

    @Test
    fun speedCurrentAndNearestBoundaryAfterTwoMinutes() {
        val logic = VoiceCoachLogic()
        tickSeconds(logic, 0, 119, GuidanceKind.TOO_SLOW, speedGoal, speed = 6.5f)
        assertEquals("быстрее. Скорость 6.5, цель 8", logic.onTick(120_000, GuidanceKind.TOO_SLOW, speedGoal, null, null, 6.5f))
        logic.reset()
        tickSeconds(logic, 0, 119, GuidanceKind.TOO_FAST, speedGoal, speed = 12f)
        assertEquals("тише. Скорость 12, цель 10", logic.onTick(120_000, GuidanceKind.TOO_FAST, speedGoal, null, null, 12f))
    }

    @Test
    fun blankWordsSpeakMetricAndNumber() {
        val logic = VoiceCoachLogic { VoiceCoachConfig(fasterWord = "", slowerWord = "") }
        logic.onTick(0, GuidanceKind.TOO_FAST, hrGoal, 160, null)
        assertNull(logic.onTick(20_000, GuidanceKind.TOO_FAST, hrGoal, 160, null))
        assertEquals("Пульс 160", logic.onTick(30_000, GuidanceKind.TOO_FAST, hrGoal, 160, null))
    }

    @Test
    fun picksRandomWordFromCommaList() {
        val logic = VoiceCoachLogic {
            VoiceCoachConfig(fasterWord = "быстрее, скорей, давай", startDelaySec = 0, repeatSec = 0)
        }
        val allowed = setOf("быстрее", "скорей", "давай")
        val seen = mutableSetOf<String>()
        for (t in 1..200) {
            val phrase = logic.onTick(t * 1000L, GuidanceKind.TOO_SLOW, hrGoal, 100, null) ?: continue
            val word = phrase.substringBefore(".")
            assertTrue(word in allowed)
            seen.add(word)
        }
        assertEquals(allowed, seen)
    }

    @Test
    fun returningToZoneResetsTimer() {
        val logic = VoiceCoachLogic()
        tickSeconds(logic, 0, 19, GuidanceKind.TOO_FAST, hrGoal, bpm = 160)
        assertNull(logic.onTick(20_000, GuidanceKind.IN_ZONE, hrGoal, 130, null))
        val spoken = tickSeconds(logic, 21, 39, GuidanceKind.TOO_FAST, hrGoal, bpm = 160)
        assertEquals(emptyList<Int>(), spoken)
        assertEquals("тише", logic.onTick(41_000, GuidanceKind.TOO_FAST, hrGoal, 160, null))
    }

    @Test
    fun noDataDoesNotTriggerSpeech() {
        val logic = VoiceCoachLogic()
        val spoken = tickSeconds(logic, 0, 60, GuidanceKind.NO_DATA, hrGoal)
        assertEquals(emptyList<Int>(), spoken)
    }
}