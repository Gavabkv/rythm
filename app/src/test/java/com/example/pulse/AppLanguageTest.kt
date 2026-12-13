package com.example.pulse

import com.example.pulse.settings.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLanguageTest {

    @Test
    fun explicitChoiceWinsOverSystem() {
        assertEquals("de", AppLanguage.resolve("de", "ru"))
        assertEquals("ru", AppLanguage.resolve("ru", "en"))
    }

    @Test
    fun systemFollowsDeviceLanguage() {
        assertEquals("es", AppLanguage.resolve(AppLanguage.SYSTEM, "es"))
        assertEquals("ja", AppLanguage.resolve(null, "ja"))
        assertEquals("pt", AppLanguage.resolve("system", "pt-BR".substringBefore("-")))
    }

    @Test
    fun unsupportedSystemFallsBackToEnglish() {
        assertEquals("en", AppLanguage.resolve(AppLanguage.SYSTEM, "zh"))
        assertEquals("en", AppLanguage.resolve(null, "ko"))
        assertEquals("en", AppLanguage.resolve("xx", "xx"))
    }

    @Test
    fun allowedCodesAreChecked() {
        assertTrue(AppLanguage.isAllowed("system"))
        assertTrue(AppLanguage.isAllowed("ja"))
        assertFalse(AppLanguage.isAllowed("zh"))
        assertFalse(AppLanguage.isAllowed(null))
        assertEquals(8, AppLanguage.SUPPORTED.size)
        assertEquals(AppLanguage.SUPPORTED.toSet(), AppLanguage.LABELS.keys)
    }
}
