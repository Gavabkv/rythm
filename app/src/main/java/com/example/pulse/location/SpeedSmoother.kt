package com.example.pulse.location

class SpeedSmoother(private val windowSec: () -> Int) {

    private val samples = ArrayDeque<Pair<Long, Float>>()

    fun offer(nowMs: Long, value: Float): Float {
        val window = windowSec()
        if (window <= 0) {
            samples.clear()
            return value
        }
        samples.addLast(nowMs to value)
        while (samples.isNotEmpty() && nowMs - samples.first().first > window * 1000L) {
            samples.removeFirst()
        }
        return samples.map { it.second }.average().toFloat()
    }

    fun reset() {
        samples.clear()
    }
}