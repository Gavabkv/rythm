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

    private val unitsMasculine = listOf("", "один", "два", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять")
    private val unitsFeminine = listOf("", "одна", "две", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять")
    private val unitsFeminineAccusative = listOf("", "одну", "две", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять")
    private val teensCardinal = listOf(
        "десять", "одиннадцать", "двенадцать", "тринадцать", "четырнадцать",
        "пятнадцать", "шестнадцать", "семнадцать", "восемнадцать", "девятнадцать"
    )
    private val tensCardinalPlain = listOf(
        "", "", "двадцать", "тридцать", "сорок", "пятьдесят",
        "шестьдесят", "семьдесят", "восемьдесят", "девяносто"
    )
    private val hundredsCardinal = listOf(
        "", "сто", "двести", "триста", "четыреста", "пятьсот",
        "шестьсот", "семьсот", "восемьсот", "девятьсот"
    )

    /**
     * Количественное числительное именительного падежа (0..999) словами: «шесть», «сто пятьдесят».
     * Вне диапазона возвращаем цифры — TTS прочитает их сам, а память на километры >999 не рассчитываем.
     * Для темпа («составил … минуту») женский винительный падеж: «одну» вместо «одна».
     */
    fun cardinal(n: Int, feminine: Boolean = false, accusativeFeminine: Boolean = false): String {
        if (n !in 0..999) return n.toString()
        if (n == 0) return "ноль"
        val units = when {
            accusativeFeminine -> unitsFeminineAccusative
            feminine -> unitsFeminine
            else -> unitsMasculine
        }
        val parts = mutableListOf<String>()
        val hundreds = n / 100
        val rest = n % 100
        if (hundreds > 0) parts += hundredsCardinal[hundreds]
        if (rest in 10..19) {
            parts += teensCardinal[rest - 10]
        } else {
            if (rest / 10 > 0) parts += tensCardinalPlain[rest / 10]
            if (rest % 10 > 0) parts += units[rest % 10]
        }
        return parts.joinToString(" ")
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
