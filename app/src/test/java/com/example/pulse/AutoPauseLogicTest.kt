package com.example.pulse

import com.example.pulse.workout.AutoPauseLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoPauseLogicTest {

    @Test
    fun pausesAfterStandingStill() {
        val logic = AutoPauseLogic()
        assertNull(logic.onTick(0, 0.1f, paused = false))
        assertNull(logic.onTick(4000, 0.1f, paused = false))
        assertEquals(true, logic.onTick(5000, 0.1f, paused = false))
    }

    @Test
    fun movementResetsStopTimer() {
        val logic = AutoPauseLogic()
        assertNull(logic.onTick(0, 0.1f, paused = false))
        assertNull(logic.onTick(3000, 2f, paused = false))
        assertNull(logic.onTick(6000, 0.1f, paused = false))
        assertNull(logic.onTick(10_000, 0.1f, paused = false))
        assertEquals(true, logic.onTick(11_000, 0.1f, paused = false))
    }

    @Test
    fun resumesAfterMovingWhilePaused() {
        val logic = AutoPauseLogic()
        assertNull(logic.onTick(0, 2f, paused = true))
        assertNull(logic.onTick(1000, 2f, paused = true))
        assertEquals(false, logic.onTick(2000, 2f, paused = true))
    }

    @Test
    fun standingDoesNotResume() {
        val logic = AutoPauseLogic()
        assertNull(logic.onTick(0, 0.1f, paused = true))
        assertNull(logic.onTick(10_000, 0.1f, paused = true))
    }

    @Test
    fun nullSpeedResetsTimers() {
        val logic = AutoPauseLogic()
        assertNull(logic.onTick(0, 0.1f, paused = false))
        assertNull(logic.onTick(3000, null, paused = false))
        assertNull(logic.onTick(6000, 0.1f, paused = false))
        assertNull(logic.onTick(10_000, 0.1f, paused = false))
        assertEquals(true, logic.onTick(11_000, 0.1f, paused = false))
    }

    @Test
    fun speedBetweenThresholdsDoesNothing() {
        val logic = AutoPauseLogic()
        assertNull(logic.onTick(0, 0.5f, paused = false))
        assertNull(logic.onTick(10_000, 0.5f, paused = false))
        assertNull(logic.onTick(20_000, 0.5f, paused = true))
        assertNull(logic.onTick(30_000, 0.5f, paused = true))
    }

    @Test
    fun resetClearsTimers() {
        val logic = AutoPauseLogic()
        assertNull(logic.onTick(0, 0.1f, paused = false))
        logic.reset()
        assertNull(logic.onTick(6000, 0.1f, paused = false))
        assertNull(logic.onTick(10_000, 0.1f, paused = false))
        assertEquals(true, logic.onTick(11_000, 0.1f, paused = false))
    }
}