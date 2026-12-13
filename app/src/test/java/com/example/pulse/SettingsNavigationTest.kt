package com.example.pulse

import com.example.pulse.R
import com.example.pulse.ui.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsNavigationTest {

    @Test
    fun rootShowsOnlyMainCategoriesInOrder() {
        assertEquals(
            listOf(
                SettingsPage.SENSORS,
                SettingsPage.VOICE,
                SettingsPage.HR_ZONES,
                SettingsPage.TRAINING,
                SettingsPage.DISPLAY,
                SettingsPage.LANGUAGE,
                SettingsPage.ABOUT
            ),
            SettingsPage.ROOT.children
        )
    }

    @Test
    fun volumeLivesInsideVoiceAssistant() {
        assertEquals(SettingsPage.VOICE, SettingsPage.VOLUME.parent)
        assertEquals(R.string.settings_page_volume_title, SettingsPage.VOLUME.titleRes)
        assertTrue(SettingsPage.VOLUME.children.isEmpty())
    }

    @Test
    fun trainingGroupsAutoPauseAndMetronome() {
        assertEquals(R.string.settings_page_training_title, SettingsPage.TRAINING.titleRes)
        assertEquals(listOf(SettingsPage.METRONOME), SettingsPage.TRAINING.children)
        assertEquals(SettingsPage.TRAINING, SettingsPage.METRONOME.parent)
    }

    @Test
    fun aboutGroupsVersionAndBackup() {
        assertEquals(listOf(SettingsPage.BACKUP), SettingsPage.ABOUT.children)
        assertEquals(SettingsPage.ABOUT, SettingsPage.BACKUP.parent)
    }

    @Test
    fun voiceGroupsPhrasesTimingAndVolume() {
        assertEquals(
            listOf(
                SettingsPage.VOICE_WORDS, SettingsPage.VOICE_TIMING,
                SettingsPage.VOICE_KILOMETERS, SettingsPage.VOLUME
            ),
            SettingsPage.VOICE.children
        )
        assertEquals(SettingsPage.VOICE, SettingsPage.VOICE_WORDS.parent)
        assertEquals(SettingsPage.VOICE, SettingsPage.VOICE_TIMING.parent)
    }

    @Test
    fun sensorsGroupConnectionMeasurementsAndGps() {
        assertEquals(
            listOf(SettingsPage.HEART_RATE_SENSOR, SettingsPage.MEASUREMENTS, SettingsPage.GPS),
            SettingsPage.SENSORS.children
        )
        assertEquals(SettingsPage.SENSORS, SettingsPage.GPS.parent)
    }

    @Test
    fun displayGroupsTrackAndMapAppearance() {
        assertEquals(listOf(SettingsPage.TRACK, SettingsPage.MAP), SettingsPage.DISPLAY.children)
        assertEquals(SettingsPage.DISPLAY, SettingsPage.TRACK.parent)
        assertEquals(SettingsPage.DISPLAY, SettingsPage.MAP.parent)
    }

    @Test
    fun everyPageCanReturnToRootWithoutCycles() {
        assertNull(SettingsPage.ROOT.parent)
        for (page in SettingsPage.entries) {
            val visited = mutableSetOf<SettingsPage>()
            var current = page
            while (current != SettingsPage.ROOT) {
                assertTrue("Navigation cycle at $current", visited.add(current))
                val parent = requireNotNull(current.parent)
                assertTrue("$current is unreachable from $parent", current in parent.children)
                current = parent
            }
        }
    }

    @Test
    fun allPagesHaveTitlesAndDescriptions() {
        for (page in SettingsPage.entries) {
            assertTrue(page.titleRes != 0)
            assertTrue(page.descriptionRes != 0)
        }
    }

    @Test
    fun detailPagesDoNotContainUnrelatedCategories() {
        val groups = setOf(
            SettingsPage.ROOT, SettingsPage.VOICE, SettingsPage.SENSORS, SettingsPage.DISPLAY,
            SettingsPage.TRAINING, SettingsPage.ABOUT
        )
        for (page in SettingsPage.entries.filterNot { it in groups }) {
            assertTrue(page.children.isEmpty())
        }
    }
}
