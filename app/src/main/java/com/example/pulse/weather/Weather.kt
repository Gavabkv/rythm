package com.example.pulse.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Погода по координатам с Open-Meteo: бесплатно, без ключа и регистрации.
 * Нужна как запасной источник, потому что датчик TYPE_AMBIENT_TEMPERATURE
 * есть лишь в единичных моделях телефонов, а эмуляторы отдают заглушку вроде −1e33.
 */
object OpenMeteo {

    fun currentTemperatureUrl(lat: Double, lon: Double): String = String.format(
        Locale.US,
        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m",
        lat,
        lon
    )

    fun parseCurrentTemperature(json: String): Float? = runCatching {
        val current = JSONObject(json).optJSONObject("current") ?: return null
        if (!current.has("temperature_2m")) return null
        current.getDouble("temperature_2m").toFloat().takeIf(::isPlausibleAirTemperature)
    }.getOrNull()
}

/** Отсекает заглушки датчиков и ошибки: температура воздуха вне этих границ невозможна. */
fun isPlausibleAirTemperature(value: Float?): Boolean =
    value != null && value in -90f..60f

/**
 * Когда разрешено идти за погодой: только по достаточно точному GPS-фиксу,
 * не чаще раза в 15 минут и только пока аппаратный датчик не даёт свежих значений.
 */
object WeatherPolicy {

    const val MAX_ACCURACY_M = 50f
    const val REFRESH_MS = 15 * 60_000L
    const val RETRY_MS = 2 * 60_000L
    const val SENSOR_FRESH_MS = 60_000L

    fun canRequest(
        nowMs: Long,
        nextAttemptMs: Long,
        accuracyM: Float?,
        sensorFresh: Boolean,
        demoMode: Boolean
    ): Boolean = !demoMode && !sensorFresh &&
        accuracyM != null && accuracyM <= MAX_ACCURACY_M && nowMs >= nextAttemptMs
}

class WeatherClient(
    private val httpGet: (String) -> String = { url -> defaultHttpGet(url) }
) {

    suspend fun currentTemperature(lat: Double, lon: Double): Float? =
        withContext(Dispatchers.IO) {
            runCatching {
                OpenMeteo.parseCurrentTemperature(httpGet(OpenMeteo.currentTemperatureUrl(lat, lon)))
            }.getOrNull()
        }

    private companion object {
        fun defaultHttpGet(url: String): String {
            val connection = URL(url).openConnection() as HttpURLConnection
            return try {
                connection.connectTimeout = 5_000
                connection.readTimeout = 5_000
                connection.setRequestProperty("User-Agent", "Ritm/1.0")
                if (connection.responseCode !in 200..299) {
                    throw IOException("HTTP ${connection.responseCode}")
                }
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }
    }
}
