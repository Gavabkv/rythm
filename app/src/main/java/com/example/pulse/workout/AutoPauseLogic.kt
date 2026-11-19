package com.example.pulse.workout

class AutoPauseLogic(
    private val stopSpeedMps: Float = 0.3f,
    private val moveSpeedMps: Float = 1.0f,
    private val stopDelayMs: Long = 5_000L,
    private val moveDelayMs: Long = 2_000L
) {
    private var stationarySince: Long? = null
    private var movingSince: Long? = null

    fun onTick(nowMs: Long, speedMps: Float?, paused: Boolean): Boolean? {
        if (speedMps == null) {
            stationarySince = null
            movingSince = null
            return null
        }
        return if (!paused) {
            movingSince = null
            if (speedMps < stopSpeedMps) {
                val since = stationarySince ?: nowMs.also { stationarySince = it }
                if (nowMs - since >= stopDelayMs) {
                    stationarySince = null
                    true
                } else {
                    null
                }
            } else {
                stationarySince = null
                null
            }
        } else {
            stationarySince = null
            if (speedMps > moveSpeedMps) {
                val since = movingSince ?: nowMs.also { movingSince = it }
                if (nowMs - since >= moveDelayMs) {
                    movingSince = null
                    false
                } else {
                    null
                }
            } else {
                movingSince = null
                null
            }
        }
    }

    fun reset() {
        stationarySince = null
        movingSince = null
    }
}