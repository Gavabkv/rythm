package com.example.pulse.location

import kotlin.math.max
import kotlin.math.min

enum class GpsSignalState {
    /** Ещё нет ни одной точки с достаточной точностью. */
    WAITING,

    /** Сигнал пригоден для записи. */
    GOOD,

    /** Точки отброшены: сигнал потерян или координаты подменены. */
    HOLD
}

data class GpsQualityConfig(
    val enabled: Boolean = true,
    /** Точки хуже этого радиуса не попадают в запись, м. */
    val maxAccuracyM: Float = 25f,
    /** Тишина дольше этого времени считается разрывом, с. */
    val lossTimeoutMs: Long = 15_000L,
    /** Отбрасывать скачки, до которых нельзя добраться с текущей скоростью. */
    val teleportProtection: Boolean = true,
    /** Минимальный запас скорости для скачка, км/ч. */
    val minAllowedSpeedKmh: Float = 50f,
    /** Во сколько раз скачок может превысить среднюю скорость. */
    val speedMargin: Float = 2f,
    /** Верхний предел правдоподобной скорости, км/ч. */
    val maxAllowedSpeedKmh: Float = 120f,
    /** Радиус, в котором после подмены ждём возврат к нормальному месту, м. */
    val regainRadiusM: Float = 200f
) {
    val lossTimeoutMsClamped: Long get() = lossTimeoutMs.coerceIn(MIN_LOSS_TIMEOUT_MS, MAX_LOSS_TIMEOUT_MS)
    val maxAccuracyMClamped: Float get() = maxAccuracyM.coerceIn(MIN_ACCURACY_M, MAX_ACCURACY_M)
    val minAllowedSpeedKmhClamped: Float
        get() = minAllowedSpeedKmh.coerceIn(MIN_JUMP_SPEED_KMH, MAX_JUMP_SPEED_KMH)

    companion object {
        const val MIN_LOSS_TIMEOUT_MS = 5_000L
        const val MAX_LOSS_TIMEOUT_MS = 60_000L
        const val MIN_ACCURACY_M = 5f
        const val MAX_ACCURACY_M = 100f
        const val MIN_JUMP_SPEED_KMH = 20f
        const val MAX_JUMP_SPEED_KMH = 120f
    }
}

data class GpsDecision(
    val accepted: Boolean,
    /** Точка открывает новый участок: разрыв в путь не попадёт. */
    val restart: Boolean,
    val state: GpsSignalState
)

/**
 * Отсев недостоверных GPS-точек до того, как они попадут в скорость и запись.
 *
 * Три ситуации:
 * 1. Плохая точность на старте: ждём фикс с погрешностью не хуже порога.
 * 2. Пропал сигнал: после длинной тишины первая точная точка принимается, но
 *    открывает новый участок, поэтому путь через неизвестный промежуток не
 *    начисляется. Пульс, каденс и время при этом продолжают записываться.
 * 3. Подмена координат: скачок, до которого невозможно добраться с текущей
 *    скоростью, отбрасывается, а сигнал удерживается, пока приёмник не вернётся
 *    в окрестность последней нормальной точки. Замороженный приёмник (долго
 *    одинаковые координаты) после скачка считается восстановлением сигнала, а не
 *    подменой: промежуток просто выпадает из пути.
 *
 * Настоящее движение неровное: скорость меняется. Ровное движение по чужой
 * траектории само по себе не доказывает подмену, поэтому решает проверяемость
 * перемещения, а не равномерность скорости.
 */
class GpsSignalFilter(
    private val config: () -> GpsQualityConfig = { GpsQualityConfig() }
) {

    private var state = GpsSignalState.WAITING
    private var lastLat = Double.NaN
    private var lastLon = Double.NaN
    private var lastTimeMs = 0L
    private var lastAccuracyM = 0f
    private var avgSpeedMps = 0.0
    private var stillSinceMs: Long? = null
    private var startFixes = 0
    private var startCandidateMs = 0L
    private var holdLat = Double.NaN
    private var holdLon = Double.NaN
    private var holdSinceMs = 0L
    private var holdFarFixes = 0

    val signalState: GpsSignalState get() = state

    fun reset() {
        state = GpsSignalState.WAITING
        lastLat = Double.NaN
        lastLon = Double.NaN
        lastTimeMs = 0L
        lastAccuracyM = 0f
        avgSpeedMps = 0.0
        stillSinceMs = null
        startFixes = 0
        startCandidateMs = 0L
        holdLat = Double.NaN
        holdLon = Double.NaN
        holdSinceMs = 0L
        holdFarFixes = 0
    }

    fun onFix(
        latitude: Double,
        longitude: Double,
        accuracyM: Float?,
        timestampMs: Long
    ): GpsDecision {
        if (!latitude.isFinite() || !longitude.isFinite() || timestampMs < 0L) {
            return GpsDecision(false, false, state)
        }
        val cfg = config()
        if (!cfg.enabled) {
            val restart = state != GpsSignalState.GOOD || lastLat.isNaN()
            state = GpsSignalState.GOOD
            remember(latitude, longitude, timestampMs, accuracyM)
            return GpsDecision(true, restart, state)
        }
        val accuracy = accuracyM?.takeIf { it.isFinite() && it > 0f } ?: MISSING_ACCURACY_M
        if (accuracy > cfg.maxAccuracyMClamped) {
            // Неточную точку не запоминаем: якорем остаётся последняя надёжная.
            if (state == GpsSignalState.WAITING) startFixes = 0
            return GpsDecision(false, false, state)
        }
        return when (state) {
            GpsSignalState.WAITING -> {
                // Ждём две точные точки подряд: первая ещё может быть
                // «пристрелкой» приёмника после включения GPS.
                if (startFixes == 0 || timestampMs - startCandidateMs > cfg.lossTimeoutMsClamped) {
                    startFixes = 1
                    startCandidateMs = timestampMs
                    return GpsDecision(false, false, state)
                }
                startFixes = 0
                state = GpsSignalState.GOOD
                remember(latitude, longitude, timestampMs, accuracy)
                stillSinceMs = timestampMs
                avgSpeedMps = 0.0
                GpsDecision(true, true, state)
            }
            GpsSignalState.HOLD -> {
                if (DistanceAccumulator.haversineMeters(holdLat, holdLon, latitude, longitude) <=
                    cfg.regainRadiusM
                ) {
                    state = GpsSignalState.GOOD
                    holdFarFixes = 0
                    remember(latitude, longitude, timestampMs, accuracy)
                    stillSinceMs = timestampMs
                    avgSpeedMps = 0.0
                    GpsDecision(true, true, state)
                } else {
                    holdFarFixes++
                    // У бегуна ушли дальше радиуса возврата: после таймаута серия
                    // точных фиксов открывает новый участок, иначе весь остаток
                    // тренировки отбрасывался бы до конца.
                    if (timestampMs - holdSinceMs >= cfg.lossTimeoutMsClamped &&
                        holdFarFixes >= HOLD_ESCAPE_FIXES
                    ) {
                        state = GpsSignalState.GOOD
                        holdFarFixes = 0
                        remember(latitude, longitude, timestampMs, accuracy)
                        stillSinceMs = timestampMs
                        avgSpeedMps = 0.0
                        GpsDecision(true, true, state)
                    } else {
                        GpsDecision(false, false, state)
                    }
                }
            }
            GpsSignalState.GOOD -> acceptGood(latitude, longitude, timestampMs, accuracy, cfg)
        }
    }

    private fun acceptGood(
        latitude: Double,
        longitude: Double,
        timestampMs: Long,
        accuracyM: Float,
        cfg: GpsQualityConfig
    ): GpsDecision {
        val dtMs = timestampMs - lastTimeMs
        if (dtMs <= 0L) return GpsDecision(false, false, state)
        val distance = DistanceAccumulator.haversineMeters(lastLat, lastLon, latitude, longitude)

        // Приёмник молчал: где человек был всё это время — неизвестно. Точку
        // принимаем, но участок открываем заново.
        if (dtMs > cfg.lossTimeoutMsClamped) {
            remember(latitude, longitude, timestampMs, accuracyM)
            stillSinceMs = timestampMs
            avgSpeedMps = 0.0
            return GpsDecision(true, true, state)
        }

        if (distance < STILL_STEP_M && stillSinceMs == null) stillSinceMs = lastTimeMs
        val stillForMs = stillSinceMs?.let { timestampMs - it } ?: 0L

        if (cfg.teleportProtection && isTeleport(distance, dtMs, accuracyM, cfg)) {
            if (stillForMs > cfg.lossTimeoutMsClamped) {
                // Координаты долго стояли на месте, а потом прыгнули: это
                // оттаявший приёмник, а не мгновенное перемещение.
                remember(latitude, longitude, timestampMs, accuracyM)
                stillSinceMs = timestampMs
                avgSpeedMps = 0.0
                return GpsDecision(true, true, state)
            }
            state = GpsSignalState.HOLD
            holdLat = lastLat
            holdLon = lastLon
            holdSinceMs = timestampMs
            holdFarFixes = 0
            return GpsDecision(false, false, state)
        }

        if (distance >= STILL_STEP_M) stillSinceMs = null

        val dtSec = dtMs / 1000.0
        if (distance >= MOVING_STEP_M && dtSec > 0.0) {
            val instant = distance / dtSec
            avgSpeedMps =
                if (avgSpeedMps <= 0.0) instant else avgSpeedMps * SPEED_AVG_KEEP + instant * (1 - SPEED_AVG_KEEP)
        }
        remember(latitude, longitude, timestampMs, accuracyM)
        return GpsDecision(true, false, state)
    }

    private fun isTeleport(
        distanceM: Double,
        dtMs: Long,
        accuracyM: Float,
        cfg: GpsQualityConfig
    ): Boolean {
        val dtSec = dtMs / 1000.0
        if (dtSec < MIN_BASELINE_S) return false
        val avgKmh = (avgSpeedMps * 3.6).toFloat()
        val limitKmh = min(
            cfg.maxAllowedSpeedKmh,
            max(cfg.minAllowedSpeedKmhClamped, avgKmh * cfg.speedMargin)
        )
        val slack = max(accuracyM, lastAccuracyM) * ACCURACY_SLACK + REACH_SLACK_M
        return distanceM > limitKmh / 3.6 * dtSec + slack
    }

    private fun remember(latitude: Double, longitude: Double, timestampMs: Long, accuracyM: Float?) {
        lastLat = latitude
        lastLon = longitude
        lastTimeMs = timestampMs
        lastAccuracyM = accuracyM?.takeIf { it.isFinite() && it > 0f } ?: MISSING_ACCURACY_M
    }

    companion object {
        /** Погрешность, если приёмник её не сообщил, м. */
        private const val MISSING_ACCURACY_M = 10f

        /** Смещение меньше этого считаем стоянием на месте, м. */
        private const val STILL_STEP_M = 0.7

        /** Смещение, с которого начинаем оценивать среднюю скорость, м. */
        private const val MOVING_STEP_M = 2.0

        /** Доля старой средней скорости при обновлении. */
        private const val SPEED_AVG_KEEP = 0.7

        /** Нижняя граница времени для проверки скачка, с. */
        private const val MIN_BASELINE_S = 0.4

        /** Запас на погрешность обеих точек. */
        private const val ACCURACY_SLACK = 1.0

        /** Дополнительный запас на округления, м. */
        private const val REACH_SLACK_M = 8.0

        /** Сколько подряд точных фиксов вдали от точки HOLD нужно для выхода по таймауту. */
        private const val HOLD_ESCAPE_FIXES = 5
    }
}
