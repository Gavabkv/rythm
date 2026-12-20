package com.example.pulse.workout

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.CountDownLatch

class WorkoutRepository(context: Context) {

    private val appContext = context

    /** Строка в эффективной локали приложения (для демо-плана и ошибок сохранения). */
    private fun localizedString(resId: Int, vararg args: Any?): String = try {
        val prefs = appContext.getSharedPreferences("pulse_settings", Context.MODE_PRIVATE)
        val code = prefs.getString("app_language", com.example.pulse.settings.AppLanguage.SYSTEM)
        val resolved = com.example.pulse.settings.AppLanguage.resolve(
            code, java.util.Locale.getDefault().language
        )
        val config = android.content.res.Configuration(appContext.resources.configuration)
        config.setLocale(com.example.pulse.settings.AppLanguage.localeFor(resolved))
        val localized = appContext.createConfigurationContext(config)
        // Шаблоны без аргументов не форматируем — иначе MissingFormatArgumentException → пустая строка.
        if (args.isEmpty()) localized.getString(resId) else localized.getString(resId, *args)
    } catch (_: Exception) {
        try {
            if (args.isEmpty()) appContext.getString(resId) else appContext.getString(resId, *args)
        } catch (_: Exception) {
            // Юнит-тесты с фейковым контекстом без ресурсов: русские дефолты демо-плана.
            RUSSIAN_FALLBACKS[resId] ?: ""
        }
    }

    private companion object {
        val RUSSIAN_FALLBACKS = mapOf(
            com.example.pulse.R.string.sample_workout_name to "Интервальная тренировка",
            com.example.pulse.R.string.sample_interval_warmup to "Разминка",
            com.example.pulse.R.string.sample_interval_tempo to "Темповый отрезок",
            com.example.pulse.R.string.sample_interval_hr_zone to "Пульсовая зона",
            com.example.pulse.R.string.sample_interval_cooldown to "Заминка",
            com.example.pulse.R.string.plans_save_failed to
                "Не удалось сохранить планы тренировок. Проверьте свободное место."
        )
        const val MAX_REPEAT = 99
        const val MAX_BLOCKS = 1000
        const val MAX_INTERVALS_PER_BLOCK = 1000
        const val MAX_TOTAL_INTERVALS = 10000
    }

    private val file = File(context.filesDir, "workouts.json")
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _workouts = MutableStateFlow(load())
    val workouts: StateFlow<List<Workout>> = _workouts.asStateFlow()

    private val _saveError = MutableStateFlow<String?>(null)
    val saveError: StateFlow<String?> = _saveError.asStateFlow()

    @Synchronized
    fun save(workout: Workout) {
        _workouts.update { list -> list.filterNot { it.id == workout.id } + workout }
        persist()
    }

    @Synchronized
    fun delete(id: String) {
        _workouts.update { list -> list.filterNot { it.id == id } }
        persist()
    }

    @Synchronized
    fun exportJson(): String = encode(_workouts.value)

    @Synchronized
    fun exportWorkoutJson(workout: Workout): String = encode(listOf(workout))

    /**
     * Добавляет тренировки из файла, не трогая существующие. Принимает массив
     * тренировок или один объект; импортированные планы получают новые id.
     * Возвращает названия добавленных или null, если файл не распознан.
     */
    @Synchronized
    fun importWorkoutsJson(text: String): List<String>? {
        val workouts = runCatching {
            val trimmed = text.removePrefix("\uFEFF").trim()
            decode(if (trimmed.startsWith("[")) trimmed else "[$trimmed]")
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return null
        val imported = workouts.map { it.copy(id = UUID.randomUUID().toString()) }
        _workouts.update { it + imported }
        persist()
        return imported.map { it.name }
    }

    fun validateJson(text: String): Boolean = runCatching { decode(text) }.isSuccess

    fun importJson(text: String, applySettings: () -> Unit = {}): Boolean {
        // Дожидаемся запланированной записи вне монитора, иначе она перезапишет восстановленный файл.
        awaitPersistedBlocking()
        return synchronized(this) {
        val decoded = runCatching { decode(text) }.getOrNull() ?: return false
        var rollback: File? = null
        var replaced = false
        var keepRollback = false
        return try {
            if (file.exists()) {
                rollback = File.createTempFile("workouts-rollback.", ".json", file.parentFile)
                file.copyTo(rollback, overwrite = true)
            }
            atomicWrite(file, encode(decoded))
            replaced = true
            applySettings()
            _workouts.value = decoded
            _saveError.value = null
            true
        } catch (error: Exception) {
            if (replaced) {
                try {
                    val previous = rollback
                    if (previous != null) {
                        Files.move(previous.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    } else {
                        check(file.delete()) { "Не удалось отменить восстановление планов" }
                    }
                } catch (rollbackError: Exception) {
                    keepRollback = true
                    error.addSuppressed(rollbackError)
                    throw error
                }
            }
            _saveError.value = localizedString(com.example.pulse.R.string.plans_save_failed)
            if (error.suppressed.isNotEmpty()) throw error
            false
        } finally {
            if (!keepRollback) rollback?.delete()
        }
        }
    }

    @Volatile
    private var persistLatch = CountDownLatch(0)

    private fun persist() {
        val latch = CountDownLatch(1)
        persistLatch = latch
        ioScope.launch {
            synchronized(this@WorkoutRepository) {
                _saveError.value = runCatching { atomicWrite(file, encode(_workouts.value)) }
                    .exceptionOrNull()?.let { localizedString(com.example.pulse.R.string.plans_save_failed) }
            }
            latch.countDown()
        }
    }

    /** Ждёт завершения последней запланированной записи планов на диск. */
    suspend fun awaitPersisted() {
        withContext(Dispatchers.IO) { persistLatch.await() }
    }

    private fun awaitPersistedBlocking() {
        persistLatch.await()
    }

    private fun load(): List<Workout> {
        if (!file.exists()) {
            val sample = listOf(sampleWorkout())
            runCatching { atomicWrite(file, encode(sample)) }
            return sample
        }
        val text = runCatching { file.readText() }.getOrNull()
        if (text == null) {
            // Нечитаемый файл не трогаем: он может быть целым, а чтение временно недоступно.
            return listOf(sampleWorkout())
        }
        runCatching { decode(text) }.getOrNull()?.let { return it }
        // Повреждённый файл откладываем в .bak, а не затираем: оригинал заменяем сэмплом
        // только после успешной копии, иначе данные можно потерять безвозвратно.
        val backedUp = runCatching {
            file.copyTo(File(file.parentFile, "workouts.json.bak"), overwrite = true)
            true
        }.getOrDefault(false)
        val sample = listOf(sampleWorkout())
        if (backedUp) {
            runCatching { atomicWrite(file, encode(sample)) }
        }
        return sample
    }

    private fun encode(workouts: List<Workout>): String {
        val array = JSONArray()
        for (workout in workouts) {
            val blocks = JSONArray()
            for (block in workout.blocks) {
                val intervals = JSONArray()
                for (interval in block.intervals) {
                    val obj = JSONObject()
                        .put("id", interval.id)
                        .put("name", interval.name)
                    interval.durationSeconds?.let { obj.put("durationSeconds", it) }
                    interval.goal?.let { obj.put("goal", encodeGoal(it)) }
                    intervals.put(obj)
                }
                blocks.put(
                    JSONObject()
                        .put("repeat", block.repeat)
                        .put("intervals", intervals)
                        .put("excludedFromStats", block.excludedFromStats)
                )
            }
            array.put(
                JSONObject()
                    .put("id", workout.id)
                    .put("name", workout.name)
                    .put("blocks", blocks)
            )
        }
        return array.toString()
    }

    private fun encodeGoal(goal: Goal): JSONObject = when (goal) {
        is Goal.HeartRate -> JSONObject().put("type", "hr").put("min", goal.minBpm).put("max", goal.maxBpm)
        is Goal.Pace -> JSONObject().put("type", "pace").put("min", goal.minSecPerKm).put("max", goal.maxSecPerKm)
        is Goal.Speed -> JSONObject().put("type", "speed").put("min", goal.minKmh.toDouble()).put("max", goal.maxKmh.toDouble())
    }

    private fun decode(text: String): List<Workout> {
        val array = JSONArray(text)
        return (0 until array.length()).map { i ->
            val obj = array.getJSONObject(i)
            val blocks = if (obj.has("blocks")) {
                val blocksJson = obj.getJSONArray("blocks")
                require(blocksJson.length() in 1..MAX_BLOCKS) { "Invalid blocks count" }
                (0 until blocksJson.length()).map { j ->
                    val blockObj = blocksJson.getJSONObject(j)
                    val repeat = blockObj.optInt("repeat", 1)
                    require(repeat in 1..MAX_REPEAT) { "Invalid repeat" }
                    WorkoutBlock(
                        repeat = repeat,
                        intervals = decodeIntervals(blockObj.getJSONArray("intervals")),
                        excludedFromStats = blockObj.optBoolean("excludedFromStats", false)
                    )
                }
            } else {
                listOf(WorkoutBlock(1, decodeIntervals(obj.getJSONArray("intervals"))))
            }
            require(blocks.isNotEmpty()) { "Workout has no blocks" }
            val totalIntervals = blocks.sumOf { it.repeat * it.intervals.size }
            require(totalIntervals in 1..MAX_TOTAL_INTERVALS) { "Invalid total intervals" }
            Workout(obj.getString("id"), obj.getString("name"), blocks)
        }
    }

    private fun decodeIntervals(intervalsJson: JSONArray): List<Interval> {
        require(intervalsJson.length() in 1..MAX_INTERVALS_PER_BLOCK) { "Invalid intervals count" }
        return (0 until intervalsJson.length()).map { j ->
            val intervalObj = intervalsJson.getJSONObject(j)
            val durationSeconds = if (intervalObj.has("durationSeconds")) intervalObj.getInt("durationSeconds") else null
            require(durationSeconds == null || durationSeconds > 0) { "Invalid durationSeconds" }
            Interval(
                id = intervalObj.getString("id"),
                name = intervalObj.getString("name"),
                durationSeconds = durationSeconds,
                goal = if (intervalObj.has("goal")) decodeGoal(intervalObj.getJSONObject("goal")) else null
            )
        }
    }

    private fun decodeGoal(obj: JSONObject): Goal = when (obj.getString("type")) {
        "hr" -> {
            val min = obj.getInt("min")
            val max = obj.getInt("max")
            require(min in 30..230 && max in 30..230 && min <= max) { "Invalid HR goal" }
            Goal.HeartRate(min, max)
        }
        "pace" -> {
            val min = obj.getInt("min")
            val max = obj.getInt("max")
            require(PaceFormat.isValidGoalRange(min, max)) { "Invalid pace goal" }
            Goal.Pace(min, max)
        }
        "speed" -> {
            val min = obj.getDouble("min").toFloat()
            val max = obj.getDouble("max").toFloat()
            require(min.isFinite() && max.isFinite() && min > 0f && max <= 60f && min <= max) { "Invalid speed goal" }
            Goal.Speed(min, max)
        }
        else -> throw IllegalArgumentException("Unknown goal type")
    }

    private fun sampleWorkout(): Workout = Workout(
        id = UUID.randomUUID().toString(),
        name = localizedString(com.example.pulse.R.string.sample_workout_name),
        blocks = listOf(
            WorkoutBlock(
                repeat = 1,
                intervals = listOf(
                    Interval(
                        UUID.randomUUID().toString(),
                        localizedString(com.example.pulse.R.string.sample_interval_warmup),
                        60, null
                    ),
                    Interval(
                        UUID.randomUUID().toString(),
                        localizedString(com.example.pulse.R.string.sample_interval_tempo),
                        null, Goal.Pace(300, 360)
                    ),
                    Interval(
                        UUID.randomUUID().toString(),
                        localizedString(com.example.pulse.R.string.sample_interval_hr_zone),
                        null, Goal.HeartRate(130, 150)
                    ),
                    Interval(
                        UUID.randomUUID().toString(),
                        localizedString(com.example.pulse.R.string.sample_interval_cooldown),
                        null, null
                    )
                )
            )
        )
    )
}