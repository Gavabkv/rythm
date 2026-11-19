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
            "Общее расстояние 2 километра. Средний темп за последний километр составил 6 минут 0 секунд на километр. " +
                "Средний пульс за последний километр 150 ударов в минуту.",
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
            "Средний пульс за последний километр 140 ударов в минуту.",
            kilometerAnnouncement(split(2, pace = null, hr = 140), listOf(split(1)),
                KilometerAnnouncementConfig(paceEnabled = false, hrEnabled = true))
        )
    }

    @Test
    fun distanceCanBeAnnouncedWithoutSensorValues() {
        assertEquals("Общее расстояние 1 километр.",
            kilometerAnnouncement(split(1, null, null), emptyList(),
                KilometerAnnouncementConfig(paceEnabled = false, distanceEnabled = true)))
    }

    @Test
    fun missingMetricsAreNotInvented() {
        assertEquals("Общее расстояние 3 километра.",
            kilometerAnnouncement(split(3, null, null), listOf(split(1), split(2)), all))
    }

    @Test
    fun firstKilometerAnnouncesAllSelectedMetricsWithoutRecords() {
        val text = requireNotNull(kilometerAnnouncement(split(1), emptyList(), all.copy(recordsEnabled = true)))
        assertEquals(
            "Общее расстояние 1 километр. Средний темп за последний километр составил 6 минут 0 секунд на километр. " +
                "Средний пульс за последний километр 150 ударов в минуту.",
            text
        )
        assertFalse(text.contains("лучший"))
    }

    @Test
    fun firstKilometerCanAnnounceOnlyPaceWithRecordsEnabled() {
        assertEquals(
            "Средний темп за последний километр составил 6 минут 0 секунд на километр.",
            kilometerAnnouncement(split(1), emptyList(), KilometerAnnouncementConfig(recordsEnabled = true))
        )
    }

    @Test
    fun firstKilometerCanAnnounceOnlyHrWithRecordsEnabled() {
        assertEquals(
            "Средний пульс за последний километр 150 ударов в минуту.",
            kilometerAnnouncement(split(1), emptyList(),
                KilometerAnnouncementConfig(paceEnabled = false, hrEnabled = true, recordsEnabled = true))
        )
    }

    @Test
    fun firstKilometerCanAnnounceOnlyDistanceWithRecordsEnabled() {
        assertEquals(
            "Общее расстояние 1 километр.",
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
        for ((number, word) in listOf(1 to "километр", 2 to "километра", 5 to "километров",
            11 to "километров", 21 to "километр", 22 to "километра")) {
            assertEquals("Общее расстояние $number $word.", kilometerAnnouncement(split(number), emptyList(), config))
        }
    }
}
