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
