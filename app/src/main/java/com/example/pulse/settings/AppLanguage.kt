package com.example.pulse.settings

import java.util.Locale

/** Языки интерфейса и голосового помощника. «system» — следовать языку устройства. */
object AppLanguage {

    const val SYSTEM = "system"

    val SUPPORTED = listOf("ru", "en", "es", "de", "ja", "fr", "pt", "it")

    /** Подписи в настройках — самоназвания, не переводятся. */
    val LABELS = mapOf(
        "ru" to "Русский",
        "en" to "English",
        "es" to "Español",
        "de" to "Deutsch",
        "ja" to "日本語",
        "fr" to "Français",
        "pt" to "Português",
        "it" to "Italiano"
    )

    fun isAllowed(code: String?): Boolean = code == SYSTEM || code in SUPPORTED

    /**
     * Итоговый код языка: явный выбор пользователя, иначе язык системы,
     * иначе английский (универсальный запасной для неподдерживаемых локалей).
     */
    fun resolve(code: String?, systemLanguage: String): String = when {
        code != null && code in SUPPORTED -> code
        systemLanguage in SUPPORTED -> systemLanguage
        else -> "en"
    }

    fun localeFor(resolvedCode: String): Locale = Locale.forLanguageTag(resolvedCode)
}
