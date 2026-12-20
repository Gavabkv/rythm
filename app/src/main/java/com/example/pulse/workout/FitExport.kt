package com.example.pulse.workout

import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object FitExport {

    private const val EPOCH_OFFSET = 631_065_600L
    private const val SEMICIRCLES_PER_DEG = 2147483648.0 / 180.0
    private const val PROFILE_VERSION = 2140

    private const val INVALID_U8 = 0xFF
    private const val INVALID_U16 = 0xFFFF
    private const val INVALID_S32 = 0x7FFFFFFF

    private const val ENUM = 0x00
    private const val S8 = 0x01
    private const val U8 = 0x02
    // Многобайтовые типы записываются с битом endian-able (0x80), как требует спецификация FIT.
    private const val U16 = 0x84
    private const val S32 = 0x85
    private const val U32 = 0x86
    private const val U32Z = 0x8C

    fun toFit(recording: SavedRecording): ByteArray? {
        val samples = recording.samples
        if (samples.isEmpty()) return null

        // Таймлайн FIT ведём от первого учтённого сэмпла: исключённая разминка
        // в запись не попадает, и её время не должно занижать среднюю скорость.
        val firstSample = samples.first()
        val firstElapsedMs = firstSample.elapsedMs
        val firstWallMs = firstSample.timestampMs ?: (recording.startedAt + firstElapsedMs)
        val start = firstWallMs / 1000 - EPOCH_OFFSET
        val timerSec = ((samples.last().elapsedMs - firstElapsedMs).coerceAtLeast(0L)) / 1000
        val elapsedSec = (((recording.finishedAt - firstWallMs).coerceAtLeast(0L)) / 1000)
            .coerceAtLeast(timerSec)
        var end = start + elapsedSec

        val data = ByteArrayOutputStream()

        fun def(local: Int, mesg: Int, fields: List<Triple<Int, Int, Int>>) {
            data.write(0x40 or local)
            data.write(0)
            data.write(0)
            data.write(mesg and 0xFF)
            data.write((mesg shr 8) and 0xFF)
            data.write(fields.size)
            for ((num, size, type) in fields) {
                data.write(num)
                data.write(size)
                data.write(type)
            }
        }

        fun msg(local: Int, body: ByteArray) {
            data.write(local)
            data.write(body)
        }

        def(
            0, 0,
            listOf(
                Triple(0, 1, ENUM), Triple(1, 2, U16), Triple(2, 2, U16),
                Triple(3, 4, U32Z), Triple(4, 4, U32)
            )
        )
        msg(0, u8(4) + u16(255) + u16(1) + u32(1) + u32(start))

        def(1, 21, listOf(Triple(253, 4, U32), Triple(0, 1, ENUM), Triple(1, 1, ENUM)))
        msg(1, u32(start) + u8(0) + u8(0))

        def(
            2, 20,
            listOf(
                Triple(253, 4, U32), Triple(0, 4, S32), Triple(1, 4, S32),
                Triple(2, 2, U16), Triple(3, 1, U8), Triple(4, 1, U8),
                Triple(5, 4, U32), Triple(6, 2, U16), Triple(13, 1, S8)
            )
        )

        var distanceM = 0.0
        val distance = RecordedDistance()
        var prevElapsedMs: Long? = null
        var lastRecordSec = Long.MIN_VALUE
        for (sample in samples) {
            val sampleAtMs = sample.timestampMs ?: (recording.startedAt + sample.elapsedMs)
            // Та же дистанция, что в истории и в GPX: по координатам трека,
            // а без GPS — по сохранённой скорости.
            val stepRaw = distance.delta(sample, sampleAtMs) ?: prevElapsedMs?.let { prev ->
                val dtMs = (sample.elapsedMs - prev).coerceAtLeast(0L)
                sample.speedKmh
                    ?.takeIf { it.isFinite() && it >= 0f }
                    ?.let { it / 3.6f * dtMs / 1000.0 } ?: 0.0
            } ?: 0.0
            val step = if (stepRaw.isFinite() && stepRaw >= 0.0) stepRaw else 0.0
            distanceM += step
            prevElapsedMs = sample.elapsedMs
            val timestampSec = sample.timestampMs?.let { it / 1000 - EPOCH_OFFSET }
                ?: (start + (sample.elapsedMs - firstElapsedMs).coerceAtLeast(0L) / 1000)
            // FIT требует строго возрастающих таймстампов: при записи чаще 1 Гц
            // несколько сэмплов попадают в одну секунду — лишние пропускаем,
            // дистанция при этом уже накоплена и попадёт в следующую запись.
            if (timestampSec <= lastRecordSec) continue
            lastRecordSec = timestampSec
            val lat = sample.latitude?.takeIf { it.isFinite() && it in -90.0..90.0 }
            val lon = sample.longitude?.takeIf { it.isFinite() && it in -180.0..180.0 }
            val latRaw = if (lat == null) INVALID_S32 else (lat * SEMICIRCLES_PER_DEG).roundToInt()
            val lonRaw = if (lon == null) INVALID_S32 else (lon * SEMICIRCLES_PER_DEG).roundToInt()
            val hrRaw = sample.hr?.takeIf { it in 0..255 }?.coerceIn(0, 254) ?: INVALID_U8
            // FIT record.cadence — шаги/мин (не обороты): пишется как есть.
            // Деление пополам из «цикла в два шага» было ошибкой — каденс в FIT/Garmin вдвое занижался.
            val cadRaw = sample.cadence
                ?.takeIf { it >= 0 }
                ?.let { it.coerceIn(0, 254) } ?: INVALID_U8
            val speedRaw = sample.speedKmh
                ?.takeIf { it.isFinite() && it >= 0f }
                ?.let { (it / 3.6f * 1000f).roundToInt().coerceIn(0, 0xFFFE) }
                ?: INVALID_U16
            // FIT хранит высоту со смещением 500 м и шагом 0.2 м.
            val altRaw = sample.altitudeM
                ?.takeIf { it.isFinite() }
                ?.let { ((it + 500f) * 5f).roundToInt().coerceIn(0, 0xFFFE) }
                ?: INVALID_U16
            val tempRaw = sample.tempC
                ?.takeIf { it.isFinite() }
                ?.let { it.roundToInt().coerceIn(-128, 126) }
                ?: 0x7F
            msg(
                2,
                u32(timestampSec) + s32(latRaw) + s32(lonRaw) + u16(altRaw) +
                    u8(hrRaw) + u8(cadRaw) + u32((distanceM * 100).roundToLong()) +
                    u16(speedRaw) + s8(tempRaw)
            )
        }
        if (end < lastRecordSec) end = lastRecordSec

        msg(1, u32(end) + u8(0) + u8(4))

        val weightedHr = weightedAverage(samples, recording.periodMs) { it.hr }
        val weightedCadence = weightedAverage(samples, recording.periodMs) { it.cadence }
        val avgHr = weightedHr?.let { it.roundToInt().coerceIn(0, 254) } ?: INVALID_U8
        val avgCad = weightedCadence?.let { it.roundToInt().coerceIn(0, 254) } ?: INVALID_U8
        val avgSpeed = if (timerSec <= 0) {
            INVALID_U16
        } else {
            (distanceM / timerSec * 1000).roundToInt().coerceIn(0, 0xFFFE)
        }
        val distanceRaw = (distanceM * 100).roundToLong()
        val elapsedRaw = elapsedSec * 1000
        val timerRaw = timerSec * 1000

        def(
            3, 19,
            listOf(
                Triple(253, 4, U32), Triple(2, 4, U32), Triple(7, 4, U32), Triple(8, 4, U32),
                Triple(9, 4, U32), Triple(13, 2, U16), Triple(15, 1, U8), Triple(17, 1, U8),
                Triple(25, 1, ENUM)
            )
        )
        msg(
            3,
            u32(end) + u32(start) + u32(elapsedRaw) + u32(timerRaw) + u32(distanceRaw) +
                u16(avgSpeed) + u8(avgHr) + u8(avgCad) + u8(1)
        )

        def(
            4, 18,
            listOf(
                Triple(253, 4, U32), Triple(2, 4, U32), Triple(5, 1, ENUM), Triple(7, 4, U32),
                Triple(8, 4, U32), Triple(9, 4, U32), Triple(14, 2, U16), Triple(16, 1, U8),
                Triple(18, 1, U8), Triple(25, 2, U16), Triple(26, 2, U16)
            )
        )
        msg(
            4,
            u32(end) + u32(start) + u8(1) + u32(elapsedRaw) + u32(timerRaw) + u32(distanceRaw) +
                u16(avgSpeed) + u8(avgHr) + u8(avgCad) + u16(0) + u16(1)
        )

        def(5, 34, listOf(Triple(253, 4, U32), Triple(0, 4, U32), Triple(1, 2, U16), Triple(2, 1, ENUM)))
        msg(5, u32(end) + u32(timerRaw) + u16(1) + u8(0))

        val body = data.toByteArray()
        val header = ByteArray(14)
        header[0] = 14
        header[1] = 0x20
        header[2] = (PROFILE_VERSION and 0xFF).toByte()
        header[3] = ((PROFILE_VERSION shr 8) and 0xFF).toByte()
        System.arraycopy(u32(body.size.toLong()), 0, header, 4, 4)
        System.arraycopy(".FIT".toByteArray(Charsets.US_ASCII), 0, header, 8, 4)
        val headerCrc = crc(header.copyOfRange(0, 12))
        header[12] = (headerCrc and 0xFF).toByte()
        header[13] = ((headerCrc shr 8) and 0xFF).toByte()

        val file = header + body
        return file + u16(crc(file))
    }

    /**
     * Среднее, взвешенное по длительности до следующего сэмпла, как в истории:
     * при смене частоты записи простое среднее по сэмплам расходится с историей.
     * Для последнего сэмпла вес — период записи.
     */
    private fun weightedAverage(
        samples: List<RecordedSample>,
        periodMs: Long,
        value: (RecordedSample) -> Int?
    ): Double? {
        var weightedSum = 0.0
        var totalWeightMs = 0L
        for (i in samples.indices) {
            val v = value(samples[i]) ?: continue
            if (v < 0) continue
            val weightMs = if (i + 1 < samples.size) {
                (samples[i + 1].elapsedMs - samples[i].elapsedMs).coerceAtLeast(0L)
            } else {
                periodMs.coerceAtLeast(0L)
            }
            weightedSum += v * weightMs
            totalWeightMs += weightMs
        }
        if (totalWeightMs <= 0L) {
            val values = samples.mapNotNull(value).filter { it >= 0 }
            return if (values.isEmpty()) null else values.average()
        }
        return weightedSum / totalWeightMs
    }

    private fun u8(value: Int) = byteArrayOf((value and 0xFF).toByte())

    private fun u16(value: Int) = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte()
    )

    private fun u32(value: Long) = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 24) and 0xFF).toByte()
    )

    private fun s32(value: Int) = u32(value.toLong() and 0xFFFFFFFFL)

    private fun s8(value: Int) = byteArrayOf((value and 0xFF).toByte())

    private val crcTable = intArrayOf(
        0x0000, 0xCC01, 0xD801, 0x1400, 0xF001, 0x3C00, 0x2800, 0xE401,
        0xA001, 0x6C00, 0x7800, 0xB401, 0x5000, 0x9C01, 0x8801, 0x4400
    )

    private fun crc(bytes: ByteArray): Int {
        var value = 0
        for (byte in bytes) {
            val b = byte.toInt() and 0xFF
            var tmp = crcTable[value and 0xF]
            value = (value shr 4) and 0x0FFF
            value = value xor tmp xor crcTable[b and 0xF]
            tmp = crcTable[value and 0xF]
            value = (value shr 4) and 0x0FFF
            value = value xor tmp xor crcTable[(b shr 4) and 0xF]
        }
        return value
    }
}