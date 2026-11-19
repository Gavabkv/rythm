package com.example.pulse.ble

object HeartRateParser {

    fun parse(data: ByteArray, timestampMs: Long = System.currentTimeMillis()): HeartRateSample? {
        if (data.size < 2) return null
        val flags = data[0].toInt() and 0xFF
        val is16Bit = flags and 0x01 != 0
        val sensorContact = if (flags and 0x04 != 0) flags and 0x02 != 0 else null

        var offset = 1
        val bpm: Int
        if (is16Bit) {
            if (data.size < offset + 2) return null
            bpm = (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
            offset += 2
        } else {
            bpm = data[offset].toInt() and 0xFF
            offset += 1
        }
        if (bpm == 0) return null

        if (flags and 0x08 != 0) offset += 2

        val rrIntervals = mutableListOf<Int>()
        if (flags and 0x10 != 0) {
            while (offset + 2 <= data.size) {
                val raw = (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
                rrIntervals += raw * 1000 / 1024
                offset += 2
            }
        }

        return HeartRateSample(bpm, timestampMs, rrIntervals, sensorContact)
    }
}