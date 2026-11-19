package com.example.pulse

import com.example.pulse.ui.capitalizeFirst
import org.junit.Assert.assertEquals
import org.junit.Test

class NameCapitalizationTest {

    @Test
    fun lowercaseFirstBecomesUpper() {
        assertEquals("Разминка", capitalizeFirst("разминка"))
    }

    @Test
    fun alreadyUpperUnchanged() {
        assertEquals("Test workout", capitalizeFirst("Test workout"))
    }

    @Test
    fun onlyFirstCharAffected() {
        assertEquals("Мой интервал", capitalizeFirst("мой интервал"))
    }

    @Test
    fun emptyStaysEmpty() {
        assertEquals("", capitalizeFirst(""))
    }
}