package com.example.pulse

import com.example.pulse.voice.KilometerAnnouncementConfig
import com.example.pulse.voice.kilometerAnnouncement
import com.example.pulse.workout.KmSplit
import com.example.pulse.workout.SegmentView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KilometerAnnouncementTest {
    private fun split(number: Int, pace: Int? = 360, hr: Int? = 150) =
        KmSplit(number, SegmentView(1000.0, 360_000, hr, null, pace, null))

    private val all = KilometerAnnouncementConfig(paceEnabled = true, hrEnabled = true, distanceEnabled = true)

    @Test
    fun allMetricsAreSpokenInDistancePaceHrOrder() {
        assertEquals(
            "Общее расстояние два километра. Средний темп за последний километр составил шесть минут ноль секунд на километр. " +
                "Средний пульс за последний километр сто пятьдесят ударов в минуту.",
            kilometerAnnouncement(split(2), listOf(split(1)), all)
        )
    }

    @Test
    fun defaultOnlyAnnouncesPace() {
        val text = requireNotNull(kilometerAnnouncement(split(1), emptyList(), KilometerAnnouncementConfig()))
        assertTrue(text.startsWith("Средний темп"))
        assertFalse(text.contains("пульс"))
        assertFalse(text.contains("расстояние"))
    }

    @Test
    fun allDisabledMeansSilence() {
        assertNull(kilometerAnnouncement(split(2), listOf(split(1)), KilometerAnnouncementConfig(paceEnabled = false)))
    }

    @Test
    fun hrCanBeAnnouncedWithoutPaceData() {
        assertEquals(
            "Средний пульс за последний километр сто сорок ударов в минуту.",
            kilometerAnnouncement(split(2, pace = null, hr = 140), listOf(split(1)),
                KilometerAnnouncementConfig(paceEnabled = false, hrEnabled = true))
        )
    }

    @Test
    fun distanceCanBeAnnouncedWithoutSensorValues() {
        assertEquals("Общее расстояние один километр.",
            kilometerAnnouncement(split(1, null, null), emptyList(),
                KilometerAnnouncementConfig(paceEnabled = false, distanceEnabled = true)))
    }

    @Test
    fun missingMetricsAreNotInvented() {
        assertEquals("Общее расстояние три километра.",
            kilometerAnnouncement(split(3, null, null), listOf(split(1), split(2)), all))
    }

    @Test
    fun firstKilometerAnnouncesAllSelectedMetricsWithoutRecords() {
        val text = requireNotNull(kilometerAnnouncement(split(1), emptyList(), all.copy(recordsEnabled = true)))
        assertEquals(
            "Общее расстояние один километр. Средний темп за последний километр составил шесть минут ноль секунд на километр. " +
                "Средний пульс за последний километр сто пятьдесят ударов в минуту.",
            text
        )
        assertFalse(text.contains("лучший"))
    }

    @Test
    fun firstKilometerCanAnnounceOnlyPaceWithRecordsEnabled() {
        assertEquals(
            "Средний темп за последний километр составил шесть минут ноль секунд на километр.",
            kilometerAnnouncement(split(1), emptyList(), KilometerAnnouncementConfig(recordsEnabled = true))
        )
    }

    @Test
    fun firstKilometerCanAnnounceOnlyHrWithRecordsEnabled() {
        assertEquals(
            "Средний пульс за последний километр сто пятьдесят ударов в минуту.",
            kilometerAnnouncement(split(1), emptyList(),
                KilometerAnnouncementConfig(paceEnabled = false, hrEnabled = true, recordsEnabled = true))
        )
    }

    @Test
    fun firstKilometerCanAnnounceOnlyDistanceWithRecordsEnabled() {
        assertEquals(
            "Общее расстояние один километр.",
            kilometerAnnouncement(split(1, null, null), emptyList(),
                KilometerAnnouncementConfig(paceEnabled = false, distanceEnabled = true, recordsEnabled = true))
        )
    }

    @Test
    fun recordsEnabledWithoutSelectedMetricsMeansSilence() {
        val config = KilometerAnnouncementConfig(paceEnabled = false, recordsEnabled = true)
        assertNull(kilometerAnnouncement(split(1), emptyList(), config))
        assertNull(kilometerAnnouncement(split(2, 300, 140), listOf(split(1)), config))
    }

    @Test
    fun fasterPaceAndLowerHrProduceBothRecords() {
        val text = requireNotNull(kilometerAnnouncement(split(3, 300, 140),
            listOf(split(1, 330, 145), split(2, 320, 150)), all.copy(recordsEnabled = true)))
        assertTrue(text.contains("и это лучший темп за всю тренировку"))
        assertTrue(text.contains("и это лучший пульс за всю тренировку"))
    }

    @Test
    fun recordMustBeatEveryPreviousKilometerNotOnlyLast() {
        val text = requireNotNull(kilometerAnnouncement(split(3, 300, 140),
            listOf(split(1, 290, 135), split(2, 330, 150)), all.copy(recordsEnabled = true)))
        assertFalse(text.contains("лучший"))
    }

    @Test
    fun equalValuesAreNotNewRecords() {
        val text = requireNotNull(kilometerAnnouncement(split(2), listOf(split(1)), all.copy(recordsEnabled = true)))
        assertFalse(text.contains("лучший"))
    }

    @Test
    fun disabledMetricCannotProduceRecordPhrase() {
        val config = all.copy(paceEnabled = false, recordsEnabled = true)
        val text = requireNotNull(kilometerAnnouncement(split(2, 300, 140), listOf(split(1, 360, 150)), config))
        assertFalse(text.contains("темп"))
        assertTrue(text.contains("лучший пульс"))
        val paceOnly = requireNotNull(kilometerAnnouncement(split(2, 300, 140), listOf(split(1, 360, 150)),
            config.copy(paceEnabled = true, hrEnabled = false)))
        assertFalse(paceOnly.contains("пульс"))
        assertTrue(paceOnly.contains("лучший темп"))
    }

    @Test
    fun missingPreviousHrPreventsUnverifiableRecord() {
        val text = requireNotNull(kilometerAnnouncement(split(3, 300, 140),
            listOf(split(1, 360, null), split(2, 350, 150)), all.copy(recordsEnabled = true)))
        assertTrue(text.contains("лучший темп"))
        assertFalse(text.contains("лучший пульс"))
    }

    @Test
    fun recordsDisabledNeverAddsPraise() {
        val text = requireNotNull(kilometerAnnouncement(split(2, 300, 140), listOf(split(1, 360, 150)), all))
        assertFalse(text.contains("лучший"))
    }

    @Test
    fun distanceWordsHandleRussianPluralForms() {
        val config = KilometerAnnouncementConfig(paceEnabled = false, distanceEnabled = true)
        for ((number, phrase) in listOf(
            1 to "один километр", 2 to "два километра", 5 to "пять километров",
            6 to "шесть километров", 11 to "одиннадцать километров",
            21 to "двадцать один километр", 22 to "двадцать два километра",
            101 to "сто один километр", 111 to "сто одиннадцать километров"
        )) {
            assertEquals("Общее расстояние $phrase.", kilometerAnnouncement(split(number), emptyList(), config))
        }
    }

    @Test
    fun customPhrasesWithDigitsAreUsedWhenWordsDisabled() {
        val phrases = com.example.pulse.voice.KilometerPhrases(
            distanceTemplate = "Total distance %1\$s %2\$s.",
            paceTemplate = "Average pace was %1\$s %2\$s %3\$s %4\$s per kilometre",
            hrTemplate = "Average heart rate: %1\$s %2\$s per minute",
            kmOne = "kilometre",
            kmFew = "kilometres",
            kmMany = "kilometres",
            minuteOne = "minute",
            minuteFew = "minutes",
            minuteMany = "minutes",
            secondOne = "second",
            secondFew = "seconds",
            secondMany = "seconds",
            beatOne = "beat",
            beatFew = "beats",
            beatMany = "beats",
            useWords = false
        )
        assertEquals(
            "Total distance 21 kilometres. Average pace was 6 minutes 0 seconds per kilometre. " +
                "Average heart rate: 150 beats per minute.",
            kilometerAnnouncement(split(21), listOf(split(1)), all, phrases)
        )
    }

    @Test
    fun paceMinutesAndSecondsUseAccusativeWordForms() {
        val paceOnly = KilometerAnnouncementConfig()
        assertEquals(
            "Средний темп за последний километр составил одну минуту одну секунду на километр.",
            kilometerAnnouncement(split(1, pace = 61), emptyList(), paceOnly)
        )
        assertEquals(
            "Средний темп за последний километр составил две минуты пять секунд на километр.",
            kilometerAnnouncement(split(1, pace = 125), emptyList(), paceOnly)
        )
        assertEquals(
            "Средний темп за последний километр составил двадцать одну минуту ноль секунд на километр.",
            kilometerAnnouncement(split(1, pace = 1260), emptyList(), paceOnly)
        )
    }
}
