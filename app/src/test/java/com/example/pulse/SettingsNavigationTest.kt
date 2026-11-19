package com.example.pulse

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
                SettingsPage.VOICE,
                SettingsPage.VOLUME,
                SettingsPage.METRONOME,
                SettingsPage.TRAINING,
                SettingsPage.SENSORS,
                SettingsPage.HR_ZONES,
                SettingsPage.DISPLAY,
                SettingsPage.BACKUP,
                SettingsPage.ABOUT
            ),
            SettingsPage.ROOT.children
        )
    }

    @Test
    fun volumeControlsHaveTheirOwnRootCategory() {
        assertEquals(SettingsPage.ROOT, SettingsPage.VOLUME.parent)
        assertEquals("Громкость", SettingsPage.VOLUME.title)
        assertTrue(SettingsPage.VOLUME.children.isEmpty())
    }

    @Test
    fun voiceGroupsPhrasesAndTiming() {
        assertEquals(
            listOf(SettingsPage.VOICE_WORDS, SettingsPage.VOICE_TIMING, SettingsPage.VOICE_KILOMETERS),
            SettingsPage.VOICE.children
        )
        assertEquals(SettingsPage.VOICE, SettingsPage.VOICE_WORDS.parent)
        assertEquals(SettingsPage.VOICE, SettingsPage.VOICE_TIMING.parent)
    }

    @Test
    fun sensorsGroupConnectionAndMeasurements() {
        assertEquals(
            listOf(SettingsPage.HEART_RATE_SENSOR, SettingsPage.MEASUREMENTS),
            SettingsPage.SENSORS.children
        )
    }

    @Test
    fun displayGroupsTrackAppearance() {
        assertEquals(listOf(SettingsPage.TRACK), SettingsPage.DISPLAY.children)
        assertEquals(SettingsPage.DISPLAY, SettingsPage.TRACK.parent)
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
            assertTrue(page.title.isNotBlank())
            assertTrue(page.description.isNotBlank())
        }
    }

    @Test
    fun detailPagesDoNotContainUnrelatedCategories() {
        val groups = setOf(SettingsPage.ROOT, SettingsPage.VOICE, SettingsPage.SENSORS, SettingsPage.DISPLAY)
        for (page in SettingsPage.entries.filterNot { it in groups }) {
            assertTrue(page.children.isEmpty())
        }
    }
}
