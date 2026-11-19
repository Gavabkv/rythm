package com.example.pulse.ble

data class HrDevice(
    val address: String,
    val name: String?,
    val rssi: Int
)

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val deviceName: String) : ConnectionState
    data class Connected(val deviceName: String, val address: String) : ConnectionState
    data class Failed(val message: String) : ConnectionState
}

data class HeartRateSample(
    val bpm: Int,
    val timestampMs: Long,
    val rrIntervalsMs: List<Int> = emptyList(),
    val sensorContact: Boolean? = null
)