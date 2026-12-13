package com.example.pulse.workout

/** До часа — минуты, до суток — ч:мм:сс, больше суток — ч:мм без секунд. */
fun durationText(ms: Long, minuteUnit: String = "мин"): String {
    val (value, unit) = durationTile(ms, minuteUnit)
    return if (unit != null) "$value $unit" else value
}

fun durationTile(ms: Long, minuteUnit: String = "мин"): Pair<String, String?> {
    val safeMs = ms.coerceAtLeast(0)
    val minutes = safeMs / 60_000
    if (minutes < 60) return minutes.toString() to minuteUnit
    val totalSeconds = safeMs / 1000
    val hours = totalSeconds / 3600
    val minutesInHour = totalSeconds % 3600 / 60
    return if (hours > 24) {
        "%d:%02d".format(hours, minutesInHour) to null
    } else {
        "%d:%02d:%02d".format(hours, minutesInHour, totalSeconds % 60) to null
    }
}
