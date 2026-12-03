package com.example.pulse

import com.example.pulse.cadence.CadenceEstimator
import com.example.pulse.cadence.StepDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Golden-тест на РЕАЛЬНОЙ записи акселерометра (`t_ms,x_milli,y_milli,z_milli`, ~50 Гц):
 * реплей StepDetector + CadenceEstimator должен давать ~150 шаг/мин (эталон часов),
 * и НЕ защёлкивать фильтр коротких интервалов (не отдавать ~половину каденса).
 */
class CadenceEstimatorRealDataTest {

    private data class Sample(val tMs: Long, val x: Float, val y: Float, val z: Float)

    @Test
    fun realRunningAccelGivesPerStepCadenceWithoutLock() {
        val samples = loadAccelCsv("cadence/running.accel.csv")
        assertTrue("нужен достаточный объём данных", samples.size > 50_000)

        val detector = StepDetector()
        val estimator = CadenceEstimator()
        var rawTriggers = 0
        val steps = ArrayList<Long>()
        for (s in samples) {
            if (detector.onSample(s.tMs, s.x, s.y, s.z)) {
                rawTriggers++
                estimator.addStep(s.tMs)
                steps.add(s.tMs)
            }
        }

        // сырой детектор считает ~150 шаг/мин (по одному на шаг)
        val spanMs = samples.last().tMs - samples.first().tMs
        val rawCadence = rawTriggers * 60_000.0 / spanMs
        assertTrue("raw ~150, was $rawCadence", rawCadence in 130.0..170.0)

        // интервалы между принятыми шагами НЕ удваиваются (~не защёлка фильтра)
        val iv = steps.zipWithNext { a, b -> b - a }.sorted()
        val medianInterval = if (iv.isEmpty()) 0L else iv[iv.size / 2]
        assertTrue("step interval ~400ms not ~800ms, was $medianInterval", medianInterval in 300..500)
        // не выбрасывается ~половина шагов
        assertTrue("accepted steps ~raw, ${steps.size} vs $rawTriggers", steps.size * 2 > rawTriggers)
        // каденс ~150 (120000/2*интервал), НЕ ~75 (половина)
        val cadenceFromMedian = 120_000.0 / (2.0 * medianInterval)
        assertTrue("cadence ~150 not ~75, was $cadenceFromMedian", cadenceFromMedian in 135.0..165.0)
        // и НЕ защёлкнутый (~половина)
        val cadenceAtEnd = estimator.cadence(samples.last().tMs + 100)
        assertTrue("end cadence not halved (~75), was $cadenceAtEnd", cadenceAtEnd > 100)
    }

    @Test
    fun realRunningCadenceIsNotBimodalAndMatchesWatchTolerance() {
        // На реальной записи каденс НЕ двухмодален (~78 + ~154): без самоссылающегося
        // фильтра коротких интервалов и с робастной медианой пар p25/p75 узко
        // вокруг ~150, что в пределах погрешности относительно часов (~154).
        val samples = loadAccelCsv("cadence/running.accel.csv")
        val detector = StepDetector()
        val estimator = CadenceEstimator()
        val timeline = ArrayList<Int>()
        val t0 = samples.first().tMs
        val t1 = samples.last().tMs
        var tick = t0
        var index = 0
        val sortedSamples = samples // уже по времени
        while (tick <= t1) {
            while (index < sortedSamples.size && sortedSamples[index].tMs <= tick) {
                val s = sortedSamples[index]
                if (detector.onSample(s.tMs, s.x, s.y, s.z)) estimator.addStep(s.tMs)
                index++
            }
            timeline.add(estimator.cadence(tick))
            tick += 1000
        }
        val moving = timeline.filter { it > 0 }.sorted()
        assertTrue("достаточно показаний, ${moving.size}", moving.size > 1000)
        val p25 = percentile(moving, 25.0)
        val p50 = percentile(moving, 50.0)
        val p75 = percentile(moving, 75.0)
        // ~150, как эталон часов; НЕ двухмодально ~78/~154; узкий разброс
        assertTrue("median ~150 not ~78/154, was $p50", p50 in 135..170)
        assertTrue("p25 ~150 (no low mode ~78), was $p25", p25 in 130..175)
        assertTrue("p75 ~150 (no split mode), was $p75", p75 in 130..185)
        assertTrue("p75-p25 narrow (not bimodal), was ${p75 - p25}", p75 - p25 < 30)
    }

    @Test
    fun app3RawAccelMatchesWatchWithinToleranceAndIsNotBimodal() {
        // ТА ЖЕ запись тренировки, что у пользователя (`app3.accel.csv`, ~50 Гц),
        // часы Zepp Life этой тренировки дают ~154-156. Без самоссылающегося фильтра
        // коротких интервалов каденс ~155 и НЕ двухмодален (~78 + ~154).
        val samples = loadAccelCsv("cadence/app3.accel.csv")
        assertTrue(samples.size > 50_000)
        val detector = StepDetector()
        val estimator = CadenceEstimator()
        val timeline = ArrayList<Int>()
        val t0 = samples.first().tMs
        val t1 = samples.last().tMs
        var tick = t0
        var index = 0
        while (tick <= t1) {
            while (index < samples.size && samples[index].tMs <= tick) {
                val s = samples[index]
                if (detector.onSample(s.tMs, s.x, s.y, s.z)) estimator.addStep(s.tMs)
                index++
            }
            timeline.add(estimator.cadence(tick))
            tick += 1000
        }
        val moving = timeline.filter { it > 0 }.sorted()
        val p25 = percentile(moving, 25.0)
        val p50 = percentile(moving, 50.0)
        val p75 = percentile(moving, 75.0)
        val watchMedian = 154 // часы Zepp Life этой тренировки (ns3:cad), медиана
        // предельно близко к часам: НЕ ×0.5, НЕ ~78, НЕ ~78+~154
        assertTrue("median ~$watchMedian, was $p50", p50 in 145..165)
        assertTrue("p25 no low mode ~78, was $p25", p25 in 135..175)
        assertTrue("p75, was $p75", p75 in 140..185)
        assertTrue("not bimodal 78/154, p75-p25=${p75 - p25}", p75 - p25 < 30)
    }

    private fun percentile(sorted: List<Int>, p: Double): Int {
        if (sorted.isEmpty()) return 0
        val k = (sorted.size - 1) * p / 100.0
        val f = k.toInt()
        val c = minOf(f + 1, sorted.size - 1)
        return if (f == c) sorted[f] else (sorted[f] * (c - k) + sorted[c] * (k - f)).toInt()
    }

    @Test
    fun singleStepIntervalDoublesForStride() {
        val estimator = CadenceEstimator()
        estimator.addStep(0)
        estimator.addStep(500)
        // один интервал 500 мс => страйд 1000 мс => 120 шаг/мин
        assertEquals(120, estimator.cadence(600))
    }

    private fun loadAccelCsv(resource: String): List<Sample> {
        val stream = javaClass.classLoader!!.getResourceAsStream(resource)
            ?: error("resource not found: $resource")
        val out = ArrayList<Sample>()
        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            var line = reader.readLine() // header
            while (true) {
                line = reader.readLine() ?: break
                if (line.isBlank()) continue
                val parts = line.split(',')
                if (parts.size < 4) continue
                val t = parts[0].trim().toLong()
                out.add(
                    Sample(
                        t,
                        parts[1].trim().toInt() / 1000f,
                        parts[2].trim().toInt() / 1000f,
                        parts[3].trim().toInt() / 1000f
                    )
                )
            }
        }
        return out
    }
}
