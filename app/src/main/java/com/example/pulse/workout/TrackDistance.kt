package com.example.pulse.workout

import com.example.pulse.location.DistanceAccumulator

/**
 * Приращение пути по сэмплам записи.
 *
 * Если в сэмплах есть координаты, путь считается по геометрии трека — тогда
 * история совпадает с экспортированным GPX. Для тренировок без GPS (беговая
 * дорожка, старые записи) остаётся прежний расчёт по сохранённой скорости.
 */
internal class RecordedDistance {

    private val gps = DistanceAccumulator()
    private var prevElapsedMs: Long? = null
    private var hasGps = false

    /**
     * @param timestampMs момент сэмпла в реальном времени — по нему
     * [DistanceAccumulator] отличает движение от телепорта приёмника.
     * @return приращение пути в метрах или null, если координат нет вовсе —
     * тогда вызывающая сторона считает путь по сохранённой скорости.
     */
    fun delta(sample: RecordedSample, timestampMs: Long): Double? {
        val prev = prevElapsedMs
        prevElapsedMs = sample.elapsedMs
        val dtMs = if (prev == null) 0L else sample.elapsedMs - prev
        // Время тренировки не сдвинулось — это граница паузы. Путь через неё
        // не считаем: пока тренировка стояла на паузе, человек мог уйти вперёд.
        if (prev != null && dtMs <= 0L) gps.markBreak()
        val lat = sample.latitude
        val lon = sample.longitude
        if (lat != null && lon != null) {
            hasGps = true
            return gps.onFix(lat, lon, accuracyM = null, timestampMs = timestampMs)
        }
        // GPS в этой записи был, но у сэмпла нет координат — значит, сигнал
        // был недостоверен. Следующая точка начнёт новый участок, а разрыв
        // в путь не попадёт.
        if (hasGps) {
            gps.markBreak()
            return 0.0
        }
        return null
    }
}
