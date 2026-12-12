package com.example.pulse.glue

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.pulse.workout.CadenceMetronome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CadenceMetronomeGlueTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun clickCount(metronome: CadenceMetronome): Long {
        val field = CadenceMetronome::class.java.getDeclaredField("clickCount")
        field.isAccessible = true
        return field.getLong(metronome)
    }

    private fun awaitClicks(metronome: CadenceMetronome, atLeast: Long, timeoutMs: Long = 4_000): Long {
        val deadline = System.currentTimeMillis() + timeoutMs
        var count = clickCount(metronome)
        while (count < atLeast && System.currentTimeMillis() < deadline) {
            Thread.sleep(50)
            count = clickCount(metronome)
        }
        return count
    }

    @Test
    fun clicksAtTargetCadenceAndStopsOnNull() {
        val metronome = CadenceMetronome(context)
        try {
            metronome.update(180)
            assertTrue("expected clicks, got ${clickCount(metronome)}", awaitClicks(metronome, 2) >= 2)
            metronome.update(null)
            assertEquals(0L, clickCount(metronome))
        } finally {
            metronome.shutdown()
        }
    }

    @Test
    fun suppressedMetronomeDoesNotClick() {
        val metronome = CadenceMetronome(context)
        try {
            metronome.setSuppressed(true)
            metronome.update(180)
            Thread.sleep(700)
            assertEquals(0L, clickCount(metronome))
            metronome.setSuppressed(false)
            assertTrue(awaitClicks(metronome, 1) >= 1)
        } finally {
            metronome.shutdown()
        }
    }

    @Test
    fun updateWithZeroVolumeDoesNotStart() {
        val metronome = CadenceMetronome(context)
        try {
            metronome.update(180, volume = 0f)
            Thread.sleep(300)
            assertEquals(0L, clickCount(metronome))
        } finally {
            metronome.shutdown()
        }
    }
}
