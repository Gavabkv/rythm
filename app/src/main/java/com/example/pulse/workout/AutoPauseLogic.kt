package com.example.pulse.workout

class AutoPauseLogic(
    private val stopSpeedMps: Float = 0.3f,
    private val moveSpeedMps: Float = 1.0f,
    private val stopDelayMs: Long = 5_000L,
    private val moveDelayMs: Long = 2_000L
) {
    private var stationarySince: Long? = null
    private var movingSince: Long? = null

    /**
     * Без GPS (дорожка, провал сигнала) движение оцениваем по каденсу:
     * при шаге около метра скорость ≈ каденс / 60 м/с.
     */
    fun onTick(nowMs: Long, speedMps: Float?, cadence: Int?, paused: Boolean): Boolean? {
        val speed = speedMps ?: cadence?.let { it / 60f }
        if (speed == null) {
            stationarySince = null
            movingSince = null
            return null
        }
        return if (!paused) {
            movingSince = null
            if (speed < stopSpeedMps) {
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
            if (speed > moveSpeedMps) {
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