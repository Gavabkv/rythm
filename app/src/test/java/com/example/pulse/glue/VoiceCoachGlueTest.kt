package com.example.pulse.glue

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.pulse.voice.TtsStatus
import com.example.pulse.voice.VoiceCoach
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceCoachGlueTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun zeroVolumeIsIgnoredAndClearResetsSpeechState() {
        val coach = VoiceCoach(context)
        coach.speak("Привет", 0f)
        assertFalse(coach.speechActive.value)
        coach.speak("Привет", 1f)
        coach.clear()
        assertFalse(coach.speechActive.value)
        coach.shutdown()
        coach.shutdown()
    }

    @Test
    fun statusIsNeverStuckUninitializedAfterConstruction() {
        val coach = VoiceCoach(context)
        val status = coach.status.value
        assertTrue(
            status == TtsStatus.INITIALIZING || status == TtsStatus.READY ||
                status == TtsStatus.MISSING_RU_DATA || status == TtsStatus.FAILED
        )
        coach.shutdown()
    }

    @Test
    fun speakAfterShutdownDoesNotThrow() {
        val coach = VoiceCoach(context)
        coach.shutdown()
        coach.speak("Ещё одна фраза", 1f)
        assertEquals(TtsStatus.INITIALIZING, coach.status.value)
    }
}
