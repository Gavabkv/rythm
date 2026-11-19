package com.example.pulse

import com.example.pulse.ble.HeartRateParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeartRateParserTest {

    @Test
    fun parsesUint8Value() {
        val sample = HeartRateParser.parse(byteArrayOf(0x00, 72), 1000L)!!
        assertEquals(72, sample.bpm)
        assertEquals(1000L, sample.timestampMs)
        assertTrue(sample.rrIntervalsMs.isEmpty())
        assertNull(sample.sensorContact)
    }

    @Test
    fun parsesUint16Value() {
        val sample = HeartRateParser.parse(byteArrayOf(0x01, 0x2C, 0x01), 0L)!!
        assertEquals(300, sample.bpm)
    }

    @Test
    fun parsesRrIntervals() {
        val sample = HeartRateParser.parse(byteArrayOf(0x10, 60, 0x00, 0x04), 0L)!!
        assertEquals(60, sample.bpm)
        assertEquals(listOf(1000), sample.rrIntervalsMs)
    }

    @Test
    fun parsesMultipleRrIntervals() {
        val sample = HeartRateParser.parse(byteArrayOf(0x10, 70, 0x00, 0x04, 0x00, 0x04), 0L)!!
        assertEquals(listOf(1000, 1000), sample.rrIntervalsMs)
    }

    @Test
    fun skipsEnergyExpendedField() {
        val sample = HeartRateParser.parse(byteArrayOf(0x18, 80, 0x10, 0x00, 0x00, 0x02), 0L)!!
        assertEquals(80, sample.bpm)
        assertEquals(listOf(500), sample.rrIntervalsMs)
    }

    @Test
    fun parsesSensorContact() {
        val detected = HeartRateParser.parse(byteArrayOf(0x06, 65), 0L)!!
        assertEquals(true, detected.sensorContact)

        val notDetected = HeartRateParser.parse(byteArrayOf(0x04, 65), 0L)!!
        assertEquals(false, notDetected.sensorContact)
    }

    @Test
    fun rejectsInvalidData() {
        assertNull(HeartRateParser.parse(byteArrayOf()))
        assertNull(HeartRateParser.parse(byteArrayOf(0x00)))
        assertNull(HeartRateParser.parse(byteArrayOf(0x01, 0x00)))
        assertNull(HeartRateParser.parse(byteArrayOf(0x00, 0)))
    }
}