package com.example.pulse.workout

/**
 * Числительные по-русски для голосовых подсказок (1..99).
 * Ординал — порядковое, мужской род, именительный падеж («третий»).
 * cardinalGenitive — количественное в родительном падеже («из пяти»).
 */
object RuNumerals {

    private val unitsOrdinal = listOf(
        "", "первый", "второй", "третий", "четвёртый",
        "пятый", "шестой", "седьмой", "восьмой", "девятый"
    )
    private val teensOrdinal = listOf(
        "десятый", "одиннадцатый", "двенадцатый", "тринадцатый", "четырнадцатый",
        "пятнадцатый", "шестнадцатый", "семнадцатый", "восемнадцатый", "девятнадцатый"
    )
    private val tensOrdinalWhole = listOf(
        "", "", "двадцатый", "тридцатый", "сороковой",
        "пятидесятый", "шестидесятый", "семидесятый", "восьмидесятый", "девяностый"
    )
    private val tensCardinal = listOf(
        "", "", "двадцать", "тридцать", "сорок",
        "пятьдесят", "шестьдесят", "семьдесят", "восемьдесят", "девяносто"
    )

    /** Выбор формы слова по числу: 1 тренировка, 2–4 тренировки, 5+ тренировок (11 и 111 — «many»). */
    fun pluralForm(count: Int, one: String, few: String, many: String): String {
        val mod10 = count % 10
        val mod100 = count % 100
        return when {
            mod10 == 1 && mod100 != 11 -> one
            mod10 in 2..4 && mod100 !in 12..14 -> few
            else -> many
        }
    }

    fun ordinal(n: Int): String {
        require(n in 1..99) { "ordinal expects 1..99" }
        if (n < 10) return unitsOrdinal[n]
        if (n < 20) return teensOrdinal[n - 10]
        val tens = n / 10
        val unit = n % 10
        return if (unit == 0) tensOrdinalWhole[tens] else tensCardinal[tens] + " " + unitsOrdinal[unit]
    }

    private val unitsGenitive = listOf(
        "", "одного", "двух", "трёх", "четырёх",
        "пяти", "шести", "семи", "восьми", "девяти"
    )
    private val teensGenitive = listOf(
        "десяти", "одиннадцати", "двенадцати", "тринадцати", "четырнадцати",
        "пятнадцати", "шестнадцати", "семнадцати", "восемнадцати", "девятнадцати"
    )
    private val tensGenitiveWhole = listOf(
        "", "", "двадцати", "тридцати", "сорока",
        "пятидесяти", "шестидесяти", "семидесяти", "восьмидесяти", "девяноста"
    )

    fun cardinalGenitive(n: Int): String {
        require(n in 1..99) { "cardinalGenitive expects 1..99" }
        if (n < 10) return unitsGenitive[n]
        if (n < 20) return teensGenitive[n - 10]
        val tens = n / 10
        val unit = n % 10
        val tensWord = tensGenitiveWhole[tens]
        return if (unit == 0) tensWord else "$tensWord ${unitsGenitive[unit]}"
    }
}
