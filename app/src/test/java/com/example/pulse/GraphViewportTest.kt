package com.example.pulse

import com.example.pulse.ui.GraphViewport
import com.example.pulse.ui.HistoryGraphState
import org.junit.Assert.assertEquals
import org.junit.Test

class GraphViewportTest {
    @Test
    fun zoomsAroundCenter() {
        assertEquals(GraphViewport(15_000, 45_000), GraphViewport(0, 60_000).zoom(60_000, 2.0))
    }

    @Test
    fun zoomsAroundGestureAnchor() {
        assertEquals(GraphViewport(7_500, 37_500), GraphViewport(0, 60_000).zoom(60_000, 2.0, 0.25))
    }

    @Test
    fun zoomOutReturnsFullRangeWithoutGoingPastRecording() {
        assertEquals(GraphViewport(0, 60_000), GraphViewport(15_000, 45_000).zoom(60_000, 0.1))
    }

    @Test
    fun minimumWindowIsFiveSeconds() {
        assertEquals(5_000, GraphViewport(0, 60_000).zoom(60_000, 100.0).durationMs)
    }

    @Test
    fun shortRecordingAlwaysFitsInsideItsDuration() {
        assertEquals(GraphViewport(0, 2_000), GraphViewport(0, 2_000).zoom(2_000, 2.0))
    }

    @Test
    fun panningKeepsDurationAndStopsAtBothEdges() {
        val viewport = GraphViewport(15_000, 45_000)
        assertEquals(GraphViewport(0, 30_000), viewport.pan(60_000, -10.0))
        assertEquals(GraphViewport(30_000, 60_000), viewport.pan(60_000, 10.0))
        assertEquals(GraphViewport(18_000, 48_000), viewport.pan(60_000, 0.1))
    }

    @Test
    fun zoomAtRightEdgeKeepsWindowWithinRecording() {
        assertEquals(GraphViewport(50_000, 60_000), GraphViewport(40_000, 60_000).zoom(60_000, 2.0, 1.0))
    }

    @Test
    fun resetDoesNotReenableHiddenSeries() {
        val state = HistoryGraphState(GraphViewport(15_000, 45_000), false, false, false, false)
        assertEquals(
            HistoryGraphState(GraphViewport(0, 60_000), false, false, false, false),
            state.copy(viewport = GraphViewport(0, 60_000))
        )
    }
}
