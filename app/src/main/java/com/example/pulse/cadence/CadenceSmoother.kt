package com.example.pulse.cadence

import kotlin.math.roundToInt

class CadenceSmoother(private val windowSec: () -> Int) {

    private val samples = ArrayDeque<Pair<Long, Int>>()

    fun offer(nowMs: Long, value: Int): Int {
        val window = windowSec()
        if (window <= 0) {
            samples.clear()
            return value
        }
        samples.addLast(nowMs to value)
        while (samples.isNotEmpty() && nowMs - samples.first().first > window * 1000L) {
            samples.removeFirst()
        }
        return samples.map { it.second }.average().roundToInt()
    }

    fun reset() {
        samples.clear()
    }
}