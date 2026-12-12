package com.example.pulse

import com.example.pulse.workout.RuNumerals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RuNumeralsTest {

    @Test
    fun ordinalUnitsAndTeens() {
        val expected = listOf(
            "первый", "второй", "третий", "четвёртый", "пятый",
            "шестой", "седьмой", "восьмой", "девятый", "десятый",
            "одиннадцатый", "двенадцатый", "тринадцатый", "четырнадцатый", "пятнадцатый",
            "шестнадцатый", "семнадцатый", "восемнадцатый", "девятнадцатый"
        )
        for ((i, word) in expected.withIndex()) assertEquals(word, RuNumerals.ordinal(i + 1))
    }

    @Test
    fun ordinalTensAndCompounds() {
        assertEquals("двадцатый", RuNumerals.ordinal(20))
        assertEquals("двадцать первый", RuNumerals.ordinal(21))
        assertEquals("двадцать второй", RuNumerals.ordinal(22))
        assertEquals("двадцать третий", RuNumerals.ordinal(23))
        assertEquals("двадцать пятый", RuNumerals.ordinal(25))
        assertEquals("тридцатый", RuNumerals.ordinal(30))
        assertEquals("тридцать первый", RuNumerals.ordinal(31))
        assertEquals("сороковой", RuNumerals.ordinal(40))
        assertEquals("сорок первый", RuNumerals.ordinal(41))
        assertEquals("пятидесятый", RuNumerals.ordinal(50))
        assertEquals("шестидесятый", RuNumerals.ordinal(60))
        assertEquals("семидесятый", RuNumerals.ordinal(70))
        assertEquals("восьмидесятый", RuNumerals.ordinal(80))
        assertEquals("девяностый", RuNumerals.ordinal(90))
        assertEquals("девяносто девятый", RuNumerals.ordinal(99))
    }

    @Test
    fun cardinalGenitiveUnitsAndTeens() {
        val expected = listOf(
            "одного", "двух", "трёх", "четырёх", "пяти", "шести", "семи", "восьми", "девяти",
            "десяти", "одиннадцати", "двенадцати", "тринадцати", "четырнадцати", "пятнадцати",
            "шестнадцати", "семнадцати", "восемнадцати", "девятнадцати"
        )
        for ((i, word) in expected.withIndex()) assertEquals(word, RuNumerals.cardinalGenitive(i + 1))
    }

    @Test
    fun cardinalGenitiveTensAndCompounds() {
        assertEquals("двадцати", RuNumerals.cardinalGenitive(20))
        assertEquals("двадцати одного", RuNumerals.cardinalGenitive(21))
        assertEquals("двадцати пяти", RuNumerals.cardinalGenitive(25))
        assertEquals("тридцати", RuNumerals.cardinalGenitive(30))
        assertEquals("сорока", RuNumerals.cardinalGenitive(40))
        assertEquals("сорока одного", RuNumerals.cardinalGenitive(41))
        assertEquals("пятидесяти", RuNumerals.cardinalGenitive(50))
        assertEquals("шестидесяти", RuNumerals.cardinalGenitive(60))
        assertEquals("семидесяти", RuNumerals.cardinalGenitive(70))
        assertEquals("восьмидесяти", RuNumerals.cardinalGenitive(80))
        assertEquals("девяноста", RuNumerals.cardinalGenitive(90))
        assertEquals("девяноста девяти", RuNumerals.cardinalGenitive(99))
    }

    @Test
    fun pluralFormMatchesRussianRules() {
        fun f(n: Int) = RuNumerals.pluralForm(n, "тренировка", "тренировки", "тренировок")
        assertEquals("тренировка", f(1))
        assertEquals("тренировка", f(21))
        assertEquals("тренировка", f(101))
        assertEquals("тренировки", f(2))
        assertEquals("тренировки", f(24))
        assertEquals("тренировки", f(122))
        assertEquals("тренировок", f(5))
        assertEquals("тренировок", f(11))
        assertEquals("тренировок", f(12))
        assertEquals("тренировок", f(25))
        assertEquals("тренировок", f(111))
    }

    @Test
    fun cardinalSpellsNominativeForms() {
        assertEquals("ноль", RuNumerals.cardinal(0))
        assertEquals("один", RuNumerals.cardinal(1))
        assertEquals("шесть", RuNumerals.cardinal(6))
        assertEquals("двенадцать", RuNumerals.cardinal(12))
        assertEquals("двадцать один", RuNumerals.cardinal(21))
        assertEquals("сто пятьдесят", RuNumerals.cardinal(150))
        assertEquals("двести тридцать четыре", RuNumerals.cardinal(234))
        assertEquals("одна", RuNumerals.cardinal(1, feminine = true))
        assertEquals("две", RuNumerals.cardinal(2, feminine = true))
        assertEquals("двадцать одна", RuNumerals.cardinal(21, feminine = true))
        assertEquals("одну", RuNumerals.cardinal(1, feminine = true, accusativeFeminine = true))
        assertEquals("двадцать одну", RuNumerals.cardinal(21, feminine = true, accusativeFeminine = true))
        assertEquals("сто одну", RuNumerals.cardinal(101, feminine = true, accusativeFeminine = true))
        // Вне 0..999 — цифры, TTS прочитает сам.
        assertEquals("1000", RuNumerals.cardinal(1000))
        assertEquals("-3", RuNumerals.cardinal(-3))
    }

    @Test
    fun outOfRangeThrows() {
        assertThrows(IllegalArgumentException::class.java) { RuNumerals.ordinal(0) }
        assertThrows(IllegalArgumentException::class.java) { RuNumerals.ordinal(100) }
        assertThrows(IllegalArgumentException::class.java) { RuNumerals.ordinal(-1) }
        assertThrows(IllegalArgumentException::class.java) { RuNumerals.cardinalGenitive(0) }
        assertThrows(IllegalArgumentException::class.java) { RuNumerals.cardinalGenitive(100) }
    }
}
