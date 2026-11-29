package com.example.pulse.workout

data class WorkoutBlock(
    val repeat: Int,
    val intervals: List<Interval>
)

data class Workout(
    val id: String,
    val name: String,
    val blocks: List<WorkoutBlock>
) {
    val intervals: List<Interval> by lazy {
        blocks.flatMap { block -> List(block.repeat) { block.intervals }.flatten() }
    }

    fun repeatInfo(flatIndex: Int): Pair<Int, Int>? {
        var offset = 0
        for (block in blocks) {
            val count = block.repeat * block.intervals.size
            if (flatIndex < offset + count) {
                if (block.repeat <= 1 || block.intervals.isEmpty()) return null
                return (flatIndex - offset) / block.intervals.size + 1 to block.repeat
            }
            offset += count
        }
        return null
    }

    /**
     * Позиция повторения для голосового анонса следующего интервала.
     * Непустая только если интервал [flatIndex] — ПЕРВЫЙ в блоке с числом повторов > 1:
     * «первый из десяти», «третий из пяти»; на последнем повторе — «последний».
     * В блоке из нескольких интервалов позиция — номер цикла повтора; внутри цикла не дублируется.
     */
    fun repeatAnnouncement(flatIndex: Int): String? {
        var offset = 0
        for (block in blocks) {
            val size = block.intervals.size
            if (size == 0) continue
            val count = block.repeat * size
            if (flatIndex < offset + count) {
                if (block.repeat <= 1) return null
                val inBlock = flatIndex - offset
                if (inBlock % size != 0) return null
                val cycle = inBlock / size + 1
                return if (cycle == block.repeat) {
                    "последний"
                } else {
                    "${RuNumerals.ordinal(cycle)} из ${RuNumerals.cardinalGenitive(block.repeat)}"
                }
            }
            offset += count
        }
        return null
    }
}

data class Interval(
    val id: String,
    val name: String,
    val durationSeconds: Int?,
    val goal: Goal?
)

/**
 * Тренировка для кнопки «Начать запись» на мониторе: один блок, один интервал
 * без ограничения по времени и без цели — запись идёт, пока её не остановят.
 */
fun quickRecordingWorkout(): Workout = Workout(
    id = QUICK_RECORDING_ID,
    name = "Свободная запись",
    blocks = listOf(
        WorkoutBlock(
            repeat = 1,
            intervals = listOf(Interval(QUICK_RECORDING_ID + "-0", "Запись", null, null))
        )
    )
)

const val QUICK_RECORDING_ID = "quick-recording"

sealed interface Goal {
    data class HeartRate(val minBpm: Int, val maxBpm: Int) : Goal
    data class Pace(val minSecPerKm: Int, val maxSecPerKm: Int) : Goal
    data class Speed(val minKmh: Float, val maxKmh: Float) : Goal
}

fun Goal.describe(withUnits: Boolean = true): String {
    val base = when (this) {
        is Goal.HeartRate -> "Пульс $minBpm–$maxBpm"
        is Goal.Pace -> "Темп ${PaceFormat.format(minSecPerKm)}–${PaceFormat.format(maxSecPerKm)}"
        is Goal.Speed -> "Скорость ${PaceFormat.decimal(minKmh, 1)}–${PaceFormat.decimal(maxKmh, 1)}"
    }
    if (!withUnits) return base
    return base + when (this) {
        is Goal.HeartRate -> " уд/мин"
        is Goal.Pace -> " /км"
        is Goal.Speed -> " км/ч"
    }
}

fun Interval.durationDescription(): String =
    durationSeconds?.let { "Длительность ${PaceFormat.format(it)}" } ?: "До нажатия кнопки"