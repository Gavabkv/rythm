package com.example.pulse.glue

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.pulse.R
import com.example.pulse.settings.AppSettings
import com.example.pulse.voice.KilometerAnnouncementConfig
import com.example.pulse.voice.kilometerAnnouncement
import com.example.pulse.workout.IntervalCountdownLogic
import com.example.pulse.workout.KmSplit
import com.example.pulse.workout.SegmentView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Регрессия локализованных голосовых шаблонов: билдеры фраз AppSettings обязаны возвращать
 * непустые шаблоны. Раньше localizedString без аргументов форматировал шаблоны (%1$s…)
 * через getString(resId, *emptyArray()) → MissingFormatArgumentException → пустая строка,
 * и TTS читал один «.», а километровые/отсчётные анонсы молчали.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoicePhrasesResourceProbeTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun countdownAndKilometerTemplatesAreNotBlank() {
        val settings = AppSettings(context)
        val cd = settings.countdownPhrases()
        assertTrue("remainingTemplate='${cd.remainingTemplate}'", cd.remainingTemplate.isNotBlank())
        assertTrue("nextIntervalTemplate='${cd.nextIntervalTemplate}'", cd.nextIntervalTemplate.isNotBlank())
        assertTrue("repeatSuffixTemplate='${cd.repeatSuffixTemplate}'", cd.repeatSuffixTemplate.isNotBlank())
        assertTrue(cd.labels.all { it.isNotBlank() })
        assertEquals(14, cd.labels.size)

        val km = settings.kilometerPhrases()
        assertTrue("kmDistance='${km.distanceTemplate}'", km.distanceTemplate.isNotBlank())
        assertTrue("kmPace='${km.paceTemplate}'", km.paceTemplate.isNotBlank())
        assertTrue("kmHr='${km.hrTemplate}'", km.hrTemplate.isNotBlank())

        // Обратный отсчёт с реальными локализованными фразами.
        val logic = IntervalCountdownLogic { settings.countdownPhrases() }
        // Длительность 1830 с: на отметке 1800 с осталось 30 секунд.
        val at30 = logic.onTick(1_800_000, 0, 1830, "Быстрый отрезок", "2 из 3")
        assertNotNull("30s announce", at30)
        assertTrue(at30!!, at30.contains("30") && at30.contains("Быстрый отрезок"))

        // Километровый анонс с реальными фразами.
        val split = KmSplit(1, SegmentView(1000.0, 300_000, 150, null, 300, null))
        val text = kilometerAnnouncement(split, emptyList(), KilometerAnnouncementConfig(), km)
        assertNotNull("km announce", text)
        assertTrue(text!!, text.any { it.isLetterOrDigit() })
    }

    @Test
    fun localizedStringReturnsRawTemplateWithoutArgsAndFormatsWithArgs() {
        val settings = AppSettings(context)
        val raw = settings.localizedString(R.string.countdown_remaining_template)
        assertTrue("raw='$raw'", raw.contains("%1"))
        val formatted = settings.localizedString(R.string.countdown_remaining_template, "30 секунд")
        assertTrue("formatted='$formatted'", formatted.contains("30") && !formatted.contains("%1"))
    }
}
