package com.example.pulse.workout

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/** Какие показатели добавлять в GPX помимо маршрута и времени. */
data class GpxExportOptions(
    val hr: Boolean = true,
    val cadence: Boolean = true,
    val temperature: Boolean = true,
    val altitude: Boolean = true,
    val speed: Boolean = true
)

object GpxExport {

    fun toGpx(
        recording: SavedRecording,
        options: GpxExportOptions = GpxExportOptions(),
        creatorName: String = "Ритм"
    ): String? {
        val segments = trackSegments(recording.samples)
        if (segments.isEmpty()) return null
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append(
            "<gpx version=\"1.1\" creator=\"$creatorName\" xmlns=\"http://www.topografix.com/GPX/1/1\" " +
                "xmlns:gpxtpx=\"http://www.garmin.com/xmlschemas/TrackPointExtension/v1\">\n"
        )
        sb.append("  <trk>\n    <name>")
            .append(escape(ExportNaming.trackName(recording.workoutName, recording.startedAt)))
            .append("</name>\n")
        for (segment in segments) {
            sb.append("    <trkseg>\n")
            for (sample in segment) {
                sb.append("      <trkpt lat=\"").append(sample.latitude)
                    .append("\" lon=\"").append(sample.longitude).append("\">\n")
                val altitude = sample.altitudeM?.takeIf { options.altitude && it.isFinite() }
                altitude?.let { sb.append("        <ele>").append(it).append("</ele>\n") }
                sb.append("        <time>")
                    .append(format.format(Date(sample.timestampMs ?: (recording.startedAt + sample.elapsedMs))))
                    .append("</time>\n")
                val hr = sample.hr?.takeIf { options.hr && it in 0..255 }
                // GPX TPX хранит каденс бега как есть — шаги/мин (Garmin-импортёры показывают
                // именно это значение, не «обороты»). Деление пополам здесь — ошибка: 132 spm
                // превращалось в 66. FIT — отдельный формат, там свой контракт (см. FitExport).
                val cadence = sample.cadence
                    ?.takeIf { options.cadence && it >= 0 }
                    ?.let { it.coerceIn(0, 254) }
                val temperature = sample.tempC?.takeIf { options.temperature && it.isFinite() }
                val speed = sample.speedKmh?.takeIf { options.speed && it.isFinite() && it >= 0f }
                if (hr != null || cadence != null || temperature != null || speed != null) {
                    // Порядок полей TPX v1: atemp, hr, cad, spd. Скорость — в м/с.
                    sb.append("        <extensions><gpxtpx:TrackPointExtension>")
                    temperature?.let { sb.append("<gpxtpx:atemp>").append(it).append("</gpxtpx:atemp>") }
                    hr?.let { sb.append("<gpxtpx:hr>").append(it).append("</gpxtpx:hr>") }
                    cadence?.let { sb.append("<gpxtpx:cad>").append(it).append("</gpxtpx:cad>") }
                    speed?.let {
                        sb.append("<gpxtpx:spd>")
                            .append(String.format(Locale.US, "%.2f", it / 3.6f))
                            .append("</gpxtpx:spd>")
                    }
                    sb.append("</gpxtpx:TrackPointExtension></extensions>\n")
                }
                sb.append("      </trkpt>\n")
            }
            sb.append("    </trkseg>\n")
        }
        sb.append("  </trk>\n</gpx>\n")
        return sb.toString()
    }

    /** Разрывы сигнала и паузы разделяем на отдельные участки, без прямых через них. */
    private fun trackSegments(samples: List<RecordedSample>): List<List<RecordedSample>> {
        val segments = ArrayList<List<RecordedSample>>()
        var current = ArrayList<RecordedSample>()
        var prevElapsedMs: Long? = null
        var prevTimestampMs: Long? = null
        for (sample in samples) {
            val prev = prevElapsedMs
            val prevWall = prevTimestampMs
            prevElapsedMs = sample.elapsedMs
            prevTimestampMs = sample.timestampMs
            val latOk = sample.latitude?.let { it.isFinite() && it in -90.0..90.0 } == true
            val lonOk = sample.longitude?.let { it.isFinite() && it in -180.0..180.0 } == true
            if (!latOk || !lonOk) {
                if (current.isNotEmpty()) segments.add(current)
                current = ArrayList()
                continue
            }
            // Пауза не попадает в elapsedMs, поэтому смотрим также wall-clock разрыв.
            val elapsedGap = prev != null && sample.elapsedMs - prev > TRACK_GAP_MS
            val wallGap = prevWall != null && sample.timestampMs != null &&
                sample.timestampMs - prevWall > TRACK_GAP_MS
            if ((elapsedGap || wallGap) && current.isNotEmpty()) {
                segments.add(current)
                current = ArrayList()
            }
            current.add(sample)
        }
        if (current.isNotEmpty()) segments.add(current)
        return segments
    }

    private const val TRACK_GAP_MS = 10_000L

    private fun escape(text: String): String = text
        // Управляющие символы XML 1.0 запрещены (кроме tab/LF/CR): вырезаем их,
        // иначе строгий импортёр не распарсит весь файл.
        .filter { it == '\t' || it == '\n' || it == '\r' || (it.code >= 0x20 && it.code != 0xFFFE && it.code != 0xFFFF) }
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
