package com.example.pulse.location

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Путь по координатам GPS, а не по интегралу скорости.
 *
 * Раньше приложение считало дистанцию как «скорость × время» на каждом тике.
 * Скорость между обновлениями GPS удерживается прежней и сглаживается, поэтому
 * на остановках, разворотах и медленных участках в путь попадали лишние метры:
 * на реальной тренировке разница с треком доходила до 100 м на 8 км.
 *
 * Здесь путь суммируется по смещениям между соседними точками трека. Чтобы шум
 * приёмника не превращался в пройденные метры, якорь сдвигается только после
 * того, как точка заметно отошла от него. Порог сравним с погрешностью GPS,
 * поэтому дрожание координат на месте в путь не попадает, а наклонные
 * повороты срезаются не сильнее, чем на пару метров.
 */
class DistanceAccumulator {

    /** Суммарный путь за тренировку, м. */
    var totalMeters: Double = 0.0
        private set

    private var anchorLat = Double.NaN
    private var anchorLon = Double.NaN
    private var anchorAtMs = 0L

    fun reset() {
        totalMeters = 0.0
        markBreak()
    }

    /**
     * Забыть якорь. Следующая точка начнёт новый участок, поэтому путь через
     * паузу или разрыв сигнала в дистанцию не попадёт.
     */
    fun markBreak() {
        anchorLat = Double.NaN
        anchorLon = Double.NaN
    }

    /**
     * Добавить точку GPS и вернуть приращение пути в метрах.
     *
     * Возвращает 0, если точка ещё не сдвинула якорь (она открывает участок,
     * признана выбросом или её смещение меньше порога шума).
     */
    fun onFix(latitude: Double, longitude: Double, accuracyM: Float?, timestampMs: Long): Double {
        if (!latitude.isFinite() || latitude !in -90.0..90.0 ||
            !longitude.isFinite() || longitude !in -180.0..180.0
        ) {
            return 0.0
        }
        if (accuracyM != null && accuracyM > MAX_ACCURACY_M) {
            // Пока точность плохая, путь неизвестен: новый участок начнётся
            // с первой надёжной точки, а не растянется через весь разрыв.
            markBreak()
            return 0.0
        }
        if (anchorLat.isNaN()) {
            anchorLat = latitude
            anchorLon = longitude
            anchorAtMs = timestampMs
            return 0.0
        }
        val dtMs = timestampMs - anchorAtMs
        if (dtMs > MAX_GAP_MS) {
            // Долгая тишина: расстояние через неизвестный промежуток не считаем.
            anchorLat = latitude
            anchorLon = longitude
            anchorAtMs = timestampMs
            return 0.0
        }
        val meters = haversineMeters(anchorLat, anchorLon, latitude, longitude)
        val dtSec = dtMs / 1000.0
        val speedMps = if (dtSec > 0.0) meters / dtSec else Double.MAX_VALUE
        // Телепорт быстрее MAX_SPEED_MPS — сбой приёмника, а не движение.
        // Якорь переносим, чтобы выброс не «прилипал» к счёту навсегда.
        if (speedMps > MAX_SPEED_MPS) {
            anchorLat = latitude
            anchorLon = longitude
            anchorAtMs = timestampMs
            return 0.0
        }
        if (meters < gateMeters(accuracyM)) return 0.0
        if (speedMps < DRIFT_MPS) {
            // Якорь долго не сдвигался, а смещение мизерное — это дрейф на месте.
            // Путь не наращиваем, но якорь переносим, чтобы дрейф не копился.
            anchorLat = latitude
            anchorLon = longitude
            anchorAtMs = timestampMs
            return 0.0
        }
        totalMeters += meters
        anchorLat = latitude
        anchorLon = longitude
        anchorAtMs = timestampMs
        return meters
    }

    private fun gateMeters(accuracyM: Float?): Double {
        val accuracy = accuracyM?.toDouble()?.takeIf { it > 0.0 } ?: DEFAULT_ACCURACY_M
        return min(max(MIN_STEP_M, accuracy * ACCURACY_FACTOR), MAX_STEP_M)
    }

    companion object {
        /**
         * Минимальное смещение, которое вообще считается движением, м.
         *
         * Порог нельзя делать слишком маленьким: шум приёмника в 1–2 м больше
         * него и целиком попадает в сумму. На эталонном треке (3703 точки, 1 Гц)
         * сырая ломаная даёт 7.99 км, сглаживание по пяти точкам — 7.87 км,
         * а этот порог — около 7.93 км, то есть шум срезан почти весь, а дуги
         * поворотов ещё сохраняются. Шаг меньше порога не теряется: точка просто
         * не двигает якорь, и её смещение войдёт в следующий принятый шаг.
         */
        const val MIN_STEP_M = 3.0

        /** Порог не растёт выше этого значения даже при плохом GPS, м. */
        const val MAX_STEP_M = 8.0

        /** Погрешность, если приёмник её не сообщил, м. */
        const val DEFAULT_ACCURACY_M = 3.0

        /** Какую долю заявленной погрешности считаем шумом. */
        private const val ACCURACY_FACTOR = 0.5

        /** Точки с погрешностью хуже этой не учитываем совсем, м. */
        private const val MAX_ACCURACY_M = 50.0

        /** Физически невозможная скорость, м/с (144 км/ч). */
        private const val MAX_SPEED_MPS = 40.0

        /** Тишина GPS дольше этого времени выпадает из пути. */
        private const val MAX_GAP_MS = 15_000L

        /** Ниже этой скорости смещение считаем дрейфом на месте, м/с. */
        private const val DRIFT_MPS = 0.3

        private const val EARTH_RADIUS_M = 6_371_000.0

        /** Расстояние между двумя точками по сфере, м. */
        fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val phi1 = Math.toRadians(lat1)
            val phi2 = Math.toRadians(lat2)
            val dPhi = phi2 - phi1
            val dLambda = Math.toRadians(lon2 - lon1)
            val a = sin(dPhi / 2) * sin(dPhi / 2) +
                cos(phi1) * cos(phi2) * sin(dLambda / 2) * sin(dLambda / 2)
            return 2 * EARTH_RADIUS_M * asin(min(1.0, sqrt(a)))
        }
    }
}
