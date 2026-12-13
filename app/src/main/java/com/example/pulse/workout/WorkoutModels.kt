package com.example.pulse.workout

data class WorkoutBlock(
    val repeat: Int,
    val intervals: List<Interval>,
    /** Блок разминки/заминки: работает только как таймер, не попадает в статистику/маршрут/запись. */
    val excludedFromStats: Boolean = false
)

data class Workout(
    val id: String,
    val name: String,
    val blocks: List<WorkoutBlock>
) {
    val intervals: List<Interval> by lazy {
        blocks.flatMap { block -> List(block.repeat) { block.intervals }.flatten() }
    }

    /** Блок, содержащий интервал с плоским индексом [flatIndex], с учётом повторов. */
    fun blockOf(flatIndex: Int): WorkoutBlock? {
        var offset = 0
        for (block in blocks) {
            val count = block.repeat * block.intervals.size
            if (flatIndex < offset + count) return block
            offset += count
        }
        return null
    }

    /** Интервал внутри блока, исключённого из статистики (разминка/заминка). */
    fun isExcludedFromStats(flatIndex: Int): Boolean = blockOf(flatIndex)?.excludedFromStats == true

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
    fun repeatAnnouncement(
        flatIndex: Int,
        formatRepeat: (cycle: Int, total: Int) -> String = { cycle, total ->
            "${RuNumerals.ordinal(cycle)} из ${RuNumerals.cardinalGenitive(total)}"
        },
        lastWord: String = "последний"
    ): String? {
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
                    lastWord
                } else {
                    formatRepeat(cycle, block.repeat)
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
fun quickRecordingWorkout(
    name: String = "Свободная запись",
    intervalName: String = "Запись"
): Workout = Workout(
    id = QUICK_RECORDING_ID,
    name = name,
    blocks = listOf(
        WorkoutBlock(
            repeat = 1,
            intervals = listOf(Interval(QUICK_RECORDING_ID + "-0", intervalName, null, null))
        )
    )
)

const val QUICK_RECORDING_ID = "quick-recording"

sealed interface Goal {
    data class HeartRate(val minBpm: Int, val maxBpm: Int) : Goal
    data class Pace(val minSecPerKm: Int, val maxSecPerKm: Int) : Goal
    data class Speed(val minKmh: Float, val maxKmh: Float) : Goal
}

fun Goal.describe(
    withUnits: Boolean = true,
    phrases: IntervalGoalPhrases = IntervalGoalPhrases(),
    hrUnit: String = " уд/мин",
    paceUnit: String = " /км",
    speedUnit: String = " км/ч"
): String {
    val locale = java.util.Locale.getDefault()
    val base = when (this) {
        is Goal.HeartRate -> String.format(locale, phrases.fallbackHrTemplate, minBpm, maxBpm)
        is Goal.Pace -> String.format(
            locale, phrases.fallbackPaceTemplate,
            PaceFormat.format(minSecPerKm), PaceFormat.format(maxSecPerKm)
        )
        is Goal.Speed -> String.format(
            locale, phrases.fallbackSpeedTemplate,
            PaceFormat.decimal(minKmh, 1), PaceFormat.decimal(maxKmh, 1)
        )
    }
    if (!withUnits) return base
    return base + when (this) {
        is Goal.HeartRate -> hrUnit
        is Goal.Pace -> paceUnit
        is Goal.Speed -> speedUnit
    }
}

fun Interval.durationDescription(
    durationTemplate: String = "Длительность %1\$s",
    untilButton: String = "До нажатия кнопки"
): String = durationSeconds?.let {
    String.format(java.util.Locale.getDefault(), durationTemplate, PaceFormat.format(it))
} ?: untilButton

/**
 * Можно ли переключить флаг «не учитывать» у блока [index].
 * Исключать можно только ведущие (разминку) и замыкающие (заминку) блоки, не блок в середине;
 * пиктограмма показывается только на первом и последнем ещё не исключённых блоках;
 * при одном блоке нет; никогда не появляется, если после пометки не останется учитываемых блоков.
 */
fun canToggleExclusion(excluded: List<Boolean>, index: Int): Boolean {
    val n = excluded.size
    if (n < 2 || index < 0 || index >= n) return false
    val proposed = excluded.toMutableList().also { it[index] = !it[index] }
    if (proposed.all { it }) return false // должен остаться хотя бы один учитываемый блок
    var lead = 0
    while (lead < n && proposed[lead]) lead++
    var trail = 0
    while (trail < n - lead && proposed[n - 1 - trail]) trail++
    for (i in 0 until n) {
        if (proposed[i] != (i < lead || i >= n - trail)) return false
    }
    return true
}