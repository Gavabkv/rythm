package com.example.pulse

import com.example.pulse.workout.FitExport
import com.example.pulse.workout.RecordedSample
import com.example.pulse.workout.SavedRecording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FitExportTest {

    private val startedAt = 1_700_000_000_000L

    private fun recording(samples: List<RecordedSample>) =
        SavedRecording(File("test.json"), "Тест", startedAt, startedAt + 3000, 1000L, samples)

    private fun samples() = listOf(
        RecordedSample(0, 120, 55.7, 37.6, 10f, 170, altitudeM = 120f, tempC = 18f),
        RecordedSample(1000, 130, 55.7001, 37.6001, 11f, null, altitudeM = 121.4f, tempC = 19f),
        RecordedSample(2000, 140, null, null, null, 180)
    )

    @Test
    fun nullWithoutSamples() {
        assertNull(FitExport.toFit(recording(emptyList())))
    }

    @Test
    fun headerAndCrcAreValid() {
        val fit = FitExport.toFit(recording(samples()))!!
        assertEquals(14, fit[0].toInt())
        assertEquals(".FIT", String(fit.copyOfRange(8, 12), Charsets.US_ASCII))
        val dataSize = readU32(fit, 4).toInt()
        assertEquals(fit.size, 14 + dataSize + 2)
        assertEquals(crc(fit.copyOfRange(0, 12)), readU16(fit, 12))
        assertEquals(crc(fit.copyOfRange(0, fit.size - 2)), readU16(fit, fit.size - 2))
    }

    @Test
    fun recordsCarryTrackHrCadenceAndSpeed() {
        val messages = parse(FitExport.toFit(recording(samples()))!!)
        val records = messages.filter { it.first == 20 }.map { it.second }
        assertEquals(3, records.size)

        assertEquals(startedAt / 1000 - 631065600L, records[0][253])
        assertEquals((55.7 * 2147483648.0 / 180.0).toInt().toLong() and 0xFFFFFFFFL, records[0][0])
        assertEquals((37.6 * 2147483648.0 / 180.0).toInt().toLong() and 0xFFFFFFFFL, records[0][1])
        assertEquals(120L, records[0][3])
        assertEquals(170L, records[0][4])
        assertEquals(0L, records[0][5])
        assertEquals(2778L, records[0][6])
        // Высота: (120 + 500) * 5, температура — как есть.
        assertEquals(3100L, records[0][2])
        assertEquals(18L, records[0][13])
        assertEquals(3107L, records[1][2])
        assertEquals(19L, records[1][13])

        assertEquals(1L, records[1][253]!! - records[0][253]!!)
        // Расстояние берётся из трека: между двумя точками 12.76 м, а не 3.06 м,
        // которые дал бы интеграл скорости 11 км/ч за секунду.
        assertEquals("distance follows the track: 12.76 m", 1276L, records[1][5])
        assertEquals(0xFFL, records[1][4])

        assertEquals(0x7FFFFFFFL, records[2][0])
        assertEquals(0x7FFFFFFFL, records[2][1])
        assertEquals(140L, records[2][3])
        assertEquals(180L, records[2][4])
        assertEquals(0xFFFFL, records[2][6])
        assertEquals(0xFFFFL, records[2][2])
        assertEquals(0x7FL, records[2][13])
        assertEquals(records[1][5], records[2][5])
    }

    @Test
    fun lapSessionAndActivitySummarizeWorkout() {
        val messages = parse(FitExport.toFit(recording(samples()))!!)
        assertEquals(listOf(0, 21, 20, 20, 20, 21, 19, 18, 34), messages.map { it.first })

        val lap = messages.first { it.first == 19 }.second
        assertEquals(3000L, lap[7])
        assertEquals(2000L, lap[8])
        assertEquals(130L, lap[15])
        // Средневзвешенный каденс по длительности: (170*1с + 180*1с)/2с = 175 спм.
        assertEquals(175L, lap[17])
        // Средняя скорость — 12.76 м пути за 2 с работы таймера.
        assertEquals(6382L, lap[13])
        assertEquals(1L, lap[25])

        val session = messages.first { it.first == 18 }.second
        assertEquals(1L, session[5])
        assertEquals(3000L, session[7])
        assertEquals(2000L, session[8])
        assertEquals(130L, session[16])
        assertEquals(175L, session[18])
        assertEquals(1L, session[26])

        val activity = messages.first { it.first == 34 }.second
        assertEquals(2000L, activity[0])
        assertEquals(1L, activity[1])

        val events = messages.filter { it.first == 21 }.map { it.second }
        assertEquals(0L, events[0][1])
        assertEquals(4L, events[1][1])
    }

    @Test
    fun wallClockTimestampsAreUsedWhenPresent() {
        val ts = startedAt + 5000
        val rec = recording(listOf(RecordedSample(0, 120, null, null, null, null, timestampMs = ts)))
        val record = parse(FitExport.toFit(rec)!!).first { it.first == 20 }.second
        assertEquals(ts / 1000 - 631065600L, record[253])
    }

    @Test
    fun exportsWithoutGps() {
        val fit = FitExport.toFit(
            recording(listOf(RecordedSample(0, 120, null, null, null, 170)))
        )
        assertNotNull(fit)
        val record = parse(fit!!).first { it.first == 20 }.second
        assertEquals(0x7FFFFFFFL, record[0])
        assertEquals(0L, record[5])
        assertEquals(120L, record[3])
    }

    @Test
    fun definitionBaseTypesCarryEndianFlag() {
        val fit = FitExport.toFit(recording(samples()))!!
        val defs = definitions(fit)
        assertTrue(defs.isNotEmpty())
        for ((_, fields) in defs) {
            for (field in fields) {
                val size = field[1]
                val type = field[2]
                if (size > 1) {
                    assertTrue("multi-byte base type must set endian-able bit: $type", type and 0x80 != 0)
                } else {
                    assertEquals("single-byte base type must not set endian-able bit", 0, type and 0x80)
                }
            }
        }
        val record = defs.first { it.first == 20 }.second
        assertEquals(
            listOf(0x86, 0x85, 0x85, 0x84, 0x02, 0x02, 0x86, 0x84, 0x01),
            record.map { it[2] }
        )
    }

    @Test
    fun frequentSamplesGetStrictlyIncreasingTimestamps() {
        val samples = (0..10).map { i ->
            RecordedSample(i * 200L, 120, 55.7, 37.6, 10f, 170, timestampMs = startedAt + i * 200L)
        }
        val fit = FitExport.toFit(recording(samples))!!
        val records = parse(fit).filter { it.first == 20 }.map { it.second }
        val timestamps = records.map { it.getValue(253) }
        assertEquals(timestamps.sorted(), timestamps.distinct())
        // 11 сэмплов по 200 мс — 3 уникальные секунды.
        assertEquals(3, records.size)
    }

    @Test
    fun sessionStartsAtFirstCountedSample() {
        val samples = listOf(
            RecordedSample(60_000, 120, null, null, null, null, timestampMs = startedAt + 60_000),
            RecordedSample(61_000, 120, null, null, null, null, timestampMs = startedAt + 61_000)
        )
        val fit = FitExport.toFit(recording(samples))!!
        val lap = parse(fit).first { it.first == 19 }.second
        // Старт и таймер — от первого учтённого сэмпла, разминка в таймер не входит.
        assertEquals(startedAt / 1000 - 631065600L + 60, lap[2])
        assertEquals(1000L, lap[8])
    }

    @Test
    fun nonFiniteValuesBecomeInvalidSentinels() {
        val rec = recording(
            listOf(
                RecordedSample(0, 120, Double.NaN, 999.0, Float.POSITIVE_INFINITY, 170,
                    altitudeM = Float.NaN, tempC = Float.NaN)
            )
        )
        val record = parse(FitExport.toFit(rec)!!).first { it.first == 20 }.second
        assertEquals(0x7FFFFFFFL, record[0])
        assertEquals(0x7FFFFFFFL, record[1])
        assertEquals(0xFFFFL, record[6])
        assertEquals(0xFFFFL, record[2])
        assertEquals(0x7FL, record[13])
    }

    @Test
    fun averagesAreWeightedByDuration() {
        val samples = listOf(
            RecordedSample(0, 100, null, null, null, 160),
            RecordedSample(1000, 100, null, null, null, 160),
            RecordedSample(11_000, 200, null, null, null, 190)
        )
        val lap = parse(FitExport.toFit(recording(samples))!!).first { it.first == 19 }.second
        // Пульс: (100*1 + 100*10 + 200*1) / 12 = 108.3 -> 108.
        assertEquals(108L, lap[15])
        // Каденс: (160*1 + 160*10 + 190*1) / 12 = 162.5 спм -> 163.
        assertEquals(163L, lap[17])
    }

    @Test
    fun treadmillDistanceIntegratesSpeedWithoutGps() {
        val samples = listOf(
            RecordedSample(0, 120, null, null, 10f, 170, timestampMs = startedAt),
            RecordedSample(1000, 120, null, null, 10f, 170, timestampMs = startedAt + 1000)
        )
        val records = parse(FitExport.toFit(recording(samples))!!)
            .filter { it.first == 20 }.map { it.second }
        assertEquals(2, records.size)
        // Вторая запись: 10 км/ч за секунду = 2.78 м -> 278 см.
        assertEquals(278L, records[1][5])
    }

    @Test
    fun weightedAverageFallsBackToSimpleMeanWhenAllWeightsZero() {
        val samples = listOf(
            RecordedSample(0, 100, null, null, null, null, timestampMs = startedAt),
            RecordedSample(0, 200, null, null, null, null, timestampMs = startedAt + 1000),
            RecordedSample(0, 300, null, null, null, null, timestampMs = startedAt + 2000)
        )
        val rec = SavedRecording(File("zero.json"), "Ноль", startedAt, startedAt + 3000, 0L, samples)
        val lap = parse(FitExport.toFit(rec)!!).first { it.first == 19 }.second
        assertEquals(200L, lap[15])
    }

    private fun definitions(bytes: ByteArray): List<Pair<Int, List<IntArray>>> {
        val byLocal = HashMap<Int, Pair<Int, List<IntArray>>>()
        val result = mutableListOf<Pair<Int, List<IntArray>>>()
        var i = 14
        val end = bytes.size - 2
        while (i < end) {
            val header = bytes[i].toInt() and 0xFF
            i++
            val local = header and 0x0F
            if (header and 0x40 != 0) {
                i += 2
                val mesg = readU16(bytes, i)
                i += 2
                val count = bytes[i].toInt() and 0xFF
                i++
                val fields = ArrayList<IntArray>(count)
                repeat(count) {
                    fields.add(
                        intArrayOf(
                            bytes[i].toInt() and 0xFF,
                            bytes[i + 1].toInt() and 0xFF,
                            bytes[i + 2].toInt() and 0xFF
                        )
                    )
                    i += 3
                }
                val def = mesg to fields
                byLocal[local] = def
                result.add(def)
            } else {
                val fields = byLocal.getValue(local).second
                for (field in fields) i += field[1]
            }
        }
        return result
    }

    private fun readU16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun readU32(bytes: ByteArray, offset: Int): Long {
        var value = 0L
        for (i in 0 until 4) {
            value = value or ((bytes[offset + i].toLong() and 0xFF) shl (8 * i))
        }
        return value
    }

    private fun parse(bytes: ByteArray): List<Pair<Int, Map<Int, Long>>> {
        val definitions = HashMap<Int, Pair<Int, List<IntArray>>>()
        val result = mutableListOf<Pair<Int, Map<Int, Long>>>()
        var i = 14
        val end = bytes.size - 2
        while (i < end) {
            val header = bytes[i].toInt() and 0xFF
            i++
            assertEquals("compressed timestamp headers are not used", 0, header and 0x80)
            val local = header and 0x0F
            if (header and 0x40 != 0) {
                i++
                assertEquals("little endian expected", 0, bytes[i].toInt())
                i++
                val mesg = readU16(bytes, i)
                i += 2
                val count = bytes[i].toInt() and 0xFF
                i++
                val fields = ArrayList<IntArray>(count)
                repeat(count) {
                    fields.add(
                        intArrayOf(
                            bytes[i].toInt() and 0xFF,
                            bytes[i + 1].toInt() and 0xFF,
                            bytes[i + 2].toInt() and 0xFF
                        )
                    )
                    i += 3
                }
                definitions[local] = mesg to fields
            } else {
                val (mesg, fields) = definitions.getValue(local)
                val values = HashMap<Int, Long>()
                for (field in fields) {
                    var value = 0L
                    for (k in 0 until field[1]) {
                        value = value or ((bytes[i + k].toLong() and 0xFF) shl (8 * k))
                    }
                    i += field[1]
                    values[field[0]] = value
                }
                result.add(mesg to values)
            }
        }
        assertEquals("all data bytes consumed", end, i)
        return result
    }

    private fun crc(bytes: ByteArray): Int {
        val table = intArrayOf(
            0x0000, 0xCC01, 0xD801, 0x1400, 0xF001, 0x3C00, 0x2800, 0xE401,
            0xA001, 0x6C00, 0x7800, 0xB401, 0x5000, 0x9C01, 0x8801, 0x4400
        )
        var value = 0
        for (byte in bytes) {
            val b = byte.toInt() and 0xFF
            var tmp = table[value and 0xF]
            value = (value shr 4) and 0x0FFF
            value = value xor tmp xor table[b and 0xF]
            tmp = table[value and 0xF]
            value = (value shr 4) and 0x0FFF
            value = value xor tmp xor table[(b shr 4) and 0xF]
        }
        return value
    }
}