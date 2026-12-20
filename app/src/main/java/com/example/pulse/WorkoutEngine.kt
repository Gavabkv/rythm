package com.example.pulse

import android.app.Application
import android.os.SystemClock
import com.example.pulse.backup.BackupManager
import com.example.pulse.backup.BackupScope
import com.example.pulse.service.WorkoutService
import com.example.pulse.location.DistanceAccumulator
import com.example.pulse.location.LocationFix
import com.example.pulse.voice.VoiceCoach
import com.example.pulse.voice.VoiceCoachLogic
import com.example.pulse.voice.InZonePraiseLogic
import com.example.pulse.voice.PraiseAverages
import com.example.pulse.voice.kilometerAnnouncement
import com.example.pulse.workout.Workout
import com.example.pulse.workout.WorkoutGuidance
import com.example.pulse.workout.WorkoutRecordingStore
import com.example.pulse.workout.CadenceMetronome
import com.example.pulse.workout.CadenceMetronomeLogic
import com.example.pulse.workout.HrZones
import com.example.pulse.workout.PaceFormat
import com.example.pulse.workout.RecordedSample
import com.example.pulse.workout.RecoveredRecording
import com.example.pulse.workout.RecordingJournal
import com.example.pulse.workout.WorkoutRepository
import com.example.pulse.workout.WorkoutStats
import com.example.pulse.workout.WorkoutStatsSnapshot
import com.example.pulse.workout.AutoPauseLogic
import com.example.pulse.workout.IntervalCountdownLogic
import com.example.pulse.workout.ZoneTime
import com.example.pulse.workout.describe
import com.example.pulse.workout.intervalGoalAnnouncement
import com.example.pulse.workout.encodeRecording
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Живёт в скоупе приложения: тренировка продолжается, даже если activity
 * уничтожена. Каждый сэмпл дополнительно пишется в журнал на диске,
 * поэтому убийство процесса не теряет запись целиком.
 */
class WorkoutEngine(
    private val app: Application,
    private val pulse: PulseEngine
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val journalExecutor = Executors.newSingleThreadExecutor()
    private val journalDispatcher = journalExecutor.asCoroutineDispatcher()

    private val repository = WorkoutRepository(app)
    val workouts = repository.workouts

    private val _runner = MutableStateFlow<RunnerState?>(null)
    val runner: StateFlow<RunnerState?> = _runner.asStateFlow()

    private val _now = MutableStateFlow(System.currentTimeMillis())
    val now: StateFlow<Long> = _now.asStateFlow()

    private var ticker: Job? = null
    private val voice = VoiceCoach(app, pulse.settings.effectiveLocale())
    private val voiceLogic = VoiceCoachLogic { pulse.settings.voiceCoachConfig() }
    private val praiseLogic = InZonePraiseLogic { pulse.settings.voiceCoachConfig() }
    private val recoveryLogic = com.example.pulse.voice.GoalRecoveryLogic(
        config = { pulse.settings.voiceCoachConfig() },
        phrases = { pulse.settings.recoveryPhrases() }
    )
    private val countdownLogic = IntervalCountdownLogic { pulse.settings.countdownPhrases() }
    private val autoPauseLogic = AutoPauseLogic()
    private val metronome = CadenceMetronome(app)
    private val metronomeLogic = CadenceMetronomeLogic()
    private val recordingStore = WorkoutRecordingStore(app)
    private val samples = mutableListOf<RecordedSample>()
    private val accumulator = WorkoutStats()
    private val distance = DistanceAccumulator()

    /** Был ли в тренировке хотя бы один GPS-фикс (иначе путь считаем по скорости). */
    private var hasGps = false

    /** Время последней принятой точки GPS: разрыв между участками. */
    private var lastGpsFixMs = 0L

    private val _stats = MutableStateFlow(accumulator.snapshot())
    val stats: StateFlow<WorkoutStatsSnapshot> = _stats.asStateFlow()

    private val _track = MutableStateFlow<List<LocationFix>>(emptyList())
    val track: StateFlow<List<LocationFix>> = _track.asStateFlow()

    private val _recording = MutableStateFlow<RecordingState>(RecordingState.Idle)
    val recording: StateFlow<RecordingState> = _recording.asStateFlow()

    private val _zoneTimes = MutableStateFlow<List<ZoneTime>>(emptyList())
    val zoneTimes: StateFlow<List<ZoneTime>> = _zoneTimes.asStateFlow()

    private val _recoveredRecordings = MutableStateFlow<List<RecoveredRecording>>(emptyList())
    val recoveredRecordings: StateFlow<List<RecoveredRecording>> = _recoveredRecordings.asStateFlow()

    val ttsStatus get() = voice.status

    private val backup = BackupManager(pulse.settings, repository, recordingStore)

    fun createBackup(out: OutputStream, scope: BackupScope = BackupScope.ALL) =
        backup.writeTo(out, scope)

    private val restoring = AtomicBoolean(false)

    fun restoreBackup(input: InputStream): BackupManager.RestoreResult {
        synchronized(restoring) {
            if (restoring.get()) {
                return BackupManager.RestoreResult(false, 0, pulse.settings.localizedString(com.example.pulse.R.string.engine_restore_in_progress))
            }
            if (_runner.value?.finished == false || _saving.value) {
                return BackupManager.RestoreResult(false, 0, pulse.settings.localizedString(com.example.pulse.R.string.engine_finish_first))
            }
            restoring.set(true)
        }
        return try {
            backup.readFrom(input)
        } finally {
            restoring.set(false)
        }
    }

    private var lastAnnouncedKm = 0
    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()
    private val _recordingError = MutableStateFlow<String?>(null)
    val recordingError: StateFlow<String?> = _recordingError.asStateFlow()
    val plansSaveError get() = repository.saveError
    val settings get() = pulse.settings
    private var exitAfterSave = false

    @Volatile
    private var journal: RecordingJournal? = null

    @Volatile
    private var journalWorkoutName: String? = null

    @Volatile
    private var journalStartedAt = 0L

    @Volatile
    private var journalPeriodMs = 0L

    @Volatile
    private var journalErrorReported = false

    /** Ошибка журнала видна пользователю один раз: молча потерянная тренировка хуже ложной тревоги. */
    private fun reportJournalError() {
        if (journalErrorReported) return
        journalErrorReported = true
        _recordingError.value =
            pulse.settings.localizedString(com.example.pulse.R.string.engine_journal_error)
    }

    /** Сырые отсчёты акселерометра копятся здесь и пачкой уходят в журнал. */
    private val accelLock = Any()
    private var accelBuffer: StringBuilder? = null

    private var praiseFrom = 0
    private var praiseHrSum = 0L
    private var praiseHrCount = 0
    private var praiseSpeedSum = 0.0
    private var praiseSpeedCount = 0
    private var praisePaceSum = 0.0
    private var praisePaceCount = 0

    init {
        journalExecutor.execute {
            val recovered = runCatching { RecordingJournal.recoverAll(recordingStore) }
                .getOrDefault(emptyList())
            if (recovered.isNotEmpty()) _recoveredRecordings.value = recovered
        }
        // на время любой фразы помощника метроном приглушается и возвращается после речи
        scope.launch { voice.speechActive.collect { metronome.setSuppressed(it) } }
        scope.launch {
            pulse.settings.appLanguage.collect { voice.setLanguage(pulse.settings.effectiveLocale()) }
        }
        // метроном приглушает фоновую музыку только если включено в настройках (по умолчанию выкл.)
        scope.launch { pulse.settings.metronomeDuck.collect { metronome.setDuckOthers(it) } }
        scope.launch { pulse.settings.metronomeClickMode.collect { metronome.setClickMode(it) } }
    }

    fun dismissRecoveredRecordings() {
        _recoveredRecordings.value = emptyList()
    }

    suspend fun awaitPersisted() = repository.awaitPersisted()

    fun save(workout: Workout) = repository.save(workout)

    fun delete(id: String) = repository.delete(id)

    fun exportWorkoutJson(workout: Workout): String = repository.exportWorkoutJson(workout)

    fun importWorkoutsJson(text: String): List<String>? = repository.importWorkoutsJson(text)

    fun start(workout: Workout) {
        val now = System.currentTimeMillis()
        synchronized(restoring) {
            if (_runner.value?.finished == false || _saving.value || restoring.get()) return
            _runner.value = RunnerState(workout, 0, now, now, false)
        }
        _recordingError.value = null
        exitAfterSave = false
        _now.value = now
        samples.clear()
        resetPraise()
        accumulator.reset()
        distance.reset()
        hasGps = false
        lastGpsFixMs = 0L
        _stats.value = accumulator.snapshot()
        _track.value = emptyList()
        _recording.value = RecordingState.Idle
        _zoneTimes.value = emptyList()
        lastAnnouncedKm = 0
        val dir = File(recordingStore.pendingDir, now.toString())
        val newJournal = RecordingJournal(dir)
        journal = newJournal
        journalWorkoutName = workout.name
        journalStartedAt = now
        journalErrorReported = false
        val periodMs = pulse.settings.sensorPeriodMs.value
        journalPeriodMs = periodMs
        journalExecutor.execute {
            runCatching { newJournal.open(workout.name, now, periodMs) }
                .onFailure { reportJournalError() }
        }
        synchronized(accelLock) { accelBuffer = StringBuilder() }
        pulse.setAccelListener(::onAccelSample)
        recordTick(now)
        voiceLogic.reset()
        praiseLogic.reset()
        recoveryLogic.reset()
        countdownLogic.reset()
        autoPauseLogic.reset()
        metronomeLogic.reset()
        pulse.setWorkoutActive(true)
        WorkoutService.start(app)
        voice.clear()
        say(
            pulse.settings.localizedString(
                com.example.pulse.R.string.voice_workout_started,
                intervalAnnouncement(_runner.value!!)
            ),
            duck = pulse.settings.duckStartFinish.value
        )
        if (ticker == null) {
            ticker = scope.launch {
                while (isActive) {
                    delay(pulse.settings.sensorPeriodMs.value)
                    val state = _runner.value ?: continue
                    if (state.finished) continue
                    val now = System.currentTimeMillis()
                    if (state.paused) {
                        if (state.autoPaused && pulse.settings.autoPauseEnabled.value &&
                            autoPauseLogic.onTick(
                                now, freshSpeedMps(now), pulse.cadence.value, paused = true
                            ) == false
                        ) {
                            resume(now)
                        }
                        continue
                    }
                    if (pulse.settings.autoPauseEnabled.value &&
                        autoPauseLogic.onTick(
                            now, freshSpeedMps(now), pulse.cadence.value, paused = false
                        ) == true
                    ) {
                        pause(now, auto = true)
                        continue
                    }
                    _now.value = now
                    recordTick(now)
                    val interval = state.workout.intervals[state.index]
                    val duration = interval.durationSeconds
                    if (duration != null &&
                        now - state.intervalStartedAt >= duration * 1000L
                    ) {
                        advance()
                        continue
                    }
                    val remainingSec = if (duration != null) {
                        duration - ((now - state.intervalStartedAt) / 1000).toInt()
                    } else {
                        null
                    }
                    // В последние 15 с звучит только отсчёт конца интервала, подсказки молчат.
                    val finalCountdown = remainingSec != null && remainingSec <= 15
                    // Исключённые блоки (разминка/заминка): нет подсказок по цели, похвалы и километровых сообщений.
                    val excludedFromStats = state.workout.isExcludedFromStats(state.index)
                    val pace = freshPaceSecPerKm(now)
                    val speedKmh = freshSpeedMps(now)?.times(3.6f)
                    val guidance = WorkoutGuidance.forGoal(
                        interval.goal, pulse.bpm.value, pace, speedKmh,
                        pulse.settings.guidancePhrases()
                    )
                    if (!finalCountdown && !excludedFromStats) {
                        voiceLogic.onTick(
                            now,
                            guidance.kind,
                            interval.goal,
                            pulse.bpm.value,
                            pace,
                            speedKmh
                        )?.let { say(it, pulse.settings.voiceGuidanceVolumePercent.value, pulse.settings.duckGuidance.value) }
                        praiseLogic.onTick(now, guidance.kind, interval.goal) {
                            windowAverages(now)
                        }?.let { say(it, duck = pulse.settings.duckPraise.value) }
                        recoveryLogic.onTick(
                            now, guidance.kind, interval.goal,
                            pulse.bpm.value, pace, speedKmh
                        )?.let { say(it, duck = pulse.settings.duckPraise.value) }
                    }
                    // Километр объявляем, как только достигнута граница, — и в последние 15 секунд
                    // интервала (лучше поздно, чем никогда), но не в исключённых блоках разминки/заминки,
                    // где дистанция в статистику не входит. Иначе «залипший» необъявленный километр
                    // терялся при паузе/следующем исключённом блоке.
                    if (!excludedFromStats) announceNewKm()
                    if (pulse.settings.voiceCountdownEnabled.value) {
                        val nextName = state.workout.intervals.getOrNull(state.index + 1)?.name
                        val nextRepeat = if (pulse.settings.effectiveLanguageCode() == "ru") {
                            state.workout.repeatAnnouncement(state.index + 1)
                        } else {
                            state.workout.repeatAnnouncement(
                                state.index + 1,
                                formatRepeat = { cycle, total ->
                                    pulse.settings.localizedString(
                                        com.example.pulse.R.string.repeat_of_format, cycle, total
                                    )
                                },
                                lastWord = pulse.settings.localizedString(com.example.pulse.R.string.repeat_last)
                            )
                        }
                        countdownLogic.onTick(now, state.intervalStartedAt, duration, nextName, nextRepeat)
                            ?.let { say(it, duck = pulse.settings.duckCountdown.value) }
                    }
                    val metronomeTarget = if (pulse.settings.metronomeEnabled.value) {
                        metronomeLogic.onTick(
                            SystemClock.elapsedRealtime(),
                            guidance.kind,
                            pulse.cadence10s.value,
                            pace,
                            speedKmh,
                            interval.goal,
                            pulse.settings.metronomeStepPercent.value
                        )
                    } else {
                        metronomeLogic.reset()
                        null
                    }
                    metronome.update(metronomeTarget, pulse.settings.metronomeVolumePercent.value / 100f)
                }
            }
        }
    }

    fun togglePause() {
        val state = _runner.value ?: return
        if (state.finished) return
        val now = System.currentTimeMillis()
        if (state.paused) resume(now) else pause(now, auto = false)
    }

    private fun pause(now: Long, auto: Boolean) {
        recordTick(now)
        journal?.let { j -> journalExecutor.execute { runCatching { j.sync() } } }
        // Пока тренировка на паузе, GPS продолжает обновляться. Забываем якорь,
        // иначе путь, пройденный за паузу, попадёт в дистанцию после продолжения.
        distance.markBreak()
        _now.value = now
        _runner.update { it?.copy(paused = true, autoPaused = auto, pausedAt = now) }
        voiceLogic.reset()
        praiseLogic.reset()
        recoveryLogic.reset()
        autoPauseLogic.reset()
        metronomeLogic.reset()
        metronome.update(null)
        voice.clear()
        say(
            if (auto) pulse.settings.localizedString(com.example.pulse.R.string.pause_auto_title)
            else pulse.settings.localizedString(com.example.pulse.R.string.ui_pauza),
            duck = pulse.settings.duckPause.value
        )
    }

    private fun resume(now: Long) {
        _runner.update { state ->
            if (state == null || !state.paused) {
                state
            } else {
                val delta = now - (state.pausedAt ?: now)
                state.copy(
                    paused = false,
                    autoPaused = false,
                    pausedAt = null,
                    pausedMs = state.pausedMs + delta,
                    intervalStartedAt = state.intervalStartedAt + delta
                )
            }
        }
        // В исключённом блоке (разминка/заминка) сэмпл не пишем, как и в recordTick:
        // одна точка после паузы иначе протягивала бы дистанцию через исключённый кусок.
        val resumedState = _runner.value
        val excludedFromStats = resumedState != null &&
            resumedState.workout.isExcludedFromStats(resumedState.index)
        if (!excludedFromStats) recordSample(now)
        accumulator.markResume(now)
        distance.markBreak()
        _now.value = now
        voiceLogic.reset()
        praiseLogic.reset()
        recoveryLogic.reset()
        autoPauseLogic.reset()
        voice.clear()
        say(pulse.settings.localizedString(com.example.pulse.R.string.voice_resume), duck = pulse.settings.duckPause.value)
    }

    private fun freshSpeedMps(now: Long): Float? {
        val sample = pulse.speed.value ?: return null
        if (now - sample.timestampMs > SPEED_MAX_AGE_MS) return null
        return sample.speedKmh / 3.6f
    }

    private fun freshPaceSecPerKm(now: Long): Int? {
        val sample = pulse.speed.value ?: return null
        if (now - sample.timestampMs > SPEED_MAX_AGE_MS) return null
        return sample.paceSecPerKm
    }

    private fun announceNewKm() {
        val splits = _stats.value.splits
        if (splits.size <= lastAnnouncedKm) return
        val config = pulse.settings.kilometerAnnouncementConfig.value
        for (index in lastAnnouncedKm until splits.size) {
            kilometerAnnouncement(
                splits[index], splits.subList(0, index), config,
                pulse.settings.kilometerPhrases()
            )?.let {
                say(it, pulse.settings.voiceKilometerVolumePercent.value, pulse.settings.duckKilometer.value)
            }
        }
        lastAnnouncedKm = splits.size
    }

    private fun resetPraise() {
        praiseFrom = 0
        praiseHrSum = 0L
        praiseHrCount = 0
        praiseSpeedSum = 0.0
        praiseSpeedCount = 0
        praisePaceSum = 0.0
        praisePaceCount = 0
    }

    private fun praiseAdd(sample: RecordedSample) {
        sample.hr?.let {
            praiseHrSum += it
            praiseHrCount++
        }
        sample.speedKmh?.takeIf { it > 0f }?.let {
            praiseSpeedSum += it
            praiseSpeedCount++
            praisePaceSum += 3600.0 / it
            praisePaceCount++
        }
    }

    private fun praiseRemove(sample: RecordedSample) {
        sample.hr?.let {
            praiseHrSum -= it
            praiseHrCount--
        }
        sample.speedKmh?.takeIf { it > 0f }?.let {
            praiseSpeedSum -= it
            praiseSpeedCount--
            praisePaceSum -= 3600.0 / it
            praisePaceCount--
        }
    }

    private fun windowAverages(nowMs: Long): PraiseAverages {
        val state = _runner.value ?: return PraiseAverages(null, null, null)
        val from = nowMs - state.startedAt - state.pausedMs - PRAISE_WINDOW_MS
        while (praiseFrom < samples.size && samples[praiseFrom].elapsedMs < from) {
            praiseRemove(samples[praiseFrom])
            praiseFrom++
        }
        return PraiseAverages(
            hr = if (praiseHrCount > 0) (praiseHrSum / praiseHrCount).toInt() else null,
            paceSecPerKm = if (praisePaceCount > 0) (praisePaceSum / praisePaceCount).roundToInt() else null,
            speedKmh = if (praiseSpeedCount > 0) (praiseSpeedSum / praiseSpeedCount).toFloat() else null
        )
    }

    private fun onAccelSample(timestampMs: Long, x: Float, y: Float, z: Float) {
        val ready = synchronized(accelLock) {
            val buffer = accelBuffer ?: return
            buffer.append(timestampMs)
                .append(',').append((x * 1000f).roundToInt())
                .append(',').append((y * 1000f).roundToInt())
                .append(',').append((z * 1000f).roundToInt())
                .append('\n')
            if (buffer.length >= ACCEL_MAX_CHARS) {
                buffer.toString().also { buffer.setLength(0) }
            } else {
                null
            }
        }
        if (ready != null) enqueueAccel(ready)
    }

    private fun flushAccel() {
        val pending = synchronized(accelLock) {
            val buffer = accelBuffer ?: return
            if (buffer.isEmpty()) return
            buffer.toString().also { buffer.setLength(0) }
        }
        enqueueAccel(pending)
    }

    private fun enqueueAccel(lines: String) {
        val target = journal ?: return
        journalExecutor.execute { runCatching { target.appendAccel(lines) } }
    }

    private fun stopAccel(flush: Boolean) {
        pulse.setAccelListener(null)
        val pending = synchronized(accelLock) {
            val text = if (flush) accelBuffer?.toString().orEmpty() else ""
            accelBuffer = null
            text
        }
        if (pending.isNotEmpty()) enqueueAccel(pending)
    }

    private fun recordTick(now: Long) {
        flushAccel()
        if (samples.lastOrNull()?.timestampMs == now) return
        // Исключённый блок (разминка/заминка): маршрут не пишется, дистанция и статистика
        // не накапливаются, сэмплы пульса/каденса не сохраняются. Метроном и автопауза работают.
        val state = _runner.value
        val excludedFromStats = state != null && state.workout.isExcludedFromStats(state.index)
        if (excludedFromStats) {
            // не тянем точки из исключённого участка в учитываемый; километры после разминки с нуля
            distance.markBreak()
            accumulator.markResume(now)
            _stats.value = accumulator.snapshot()
            return
        }
        val fix = pulse.location.value?.takeIf { it.isFresh(now) }
        var startsSegment = false
        if (fix != null) {
            hasGps = true
            val breakMs = min(
                pulse.settings.gpsQualityConfig().lossTimeoutMs,
                GPS_TRACK_GAP_MS
            )
            if (lastGpsFixMs > 0L && fix.timestampMs - lastGpsFixMs > breakMs) {
                // Разрыв сигнала: трек и путь делим на участки, неизвестное
                // расстояние между ними не начисляем.
                distance.markBreak()
                startsSegment = true
            }
            lastGpsFixMs = fix.timestampMs
        }
        recordSample(now, startsSegment)
        // Путь считаем по смещению координат, а не по интегралу скорости:
        // скорость между обновлениями GPS удерживается прежней и на остановках
        // и разворотах добавляла «фантомные» метры.
        val meters = fix?.let { distance.onFix(it.latitude, it.longitude, it.accuracyM, it.timestampMs) }
        accumulator.onTick(
            now,
            pulse.bpm.value,
            pulse.cadence.value,
            // Если GPS в этой тренировке уже был, разрыв сигнала даёт 0 м, а не
            // расчёт по скорости — иначе история и трек снова разойдутся.
            if (hasGps) meters ?: 0.0 else null,
            // Совсем без GPS (беговая дорожка) остаётся расчёт по скорости.
            freshSpeedMps(now)
        )
        _stats.value = accumulator.snapshot()
    }

    private fun recordSample(now: Long, startsSegment: Boolean = false) {
        val state = _runner.value ?: return
        val fix = pulse.location.value?.takeIf { it.isFresh(now) }
        val sample = RecordedSample(
            elapsedMs = now - state.startedAt - state.pausedMs,
            hr = pulse.bpm.value,
            latitude = fix?.latitude,
            longitude = fix?.longitude,
            speedKmh = freshSpeedMps(now)?.times(3.6f),
            cadence = pulse.cadence.value,
            timestampMs = now,
            tempC = pulse.ambientTemp.value,
            altitudeM = pulse.altitudeM.value
        )
        samples.add(sample)
        praiseAdd(sample)
        journal?.let { j ->
            journalExecutor.execute {
                runCatching { j.append(sample) }.onFailure {
                    // Одно повторное открытие с теми же метаданными (журнал при этом
                    // не затирается) и повторная запись сэмпла.
                    val name = journalWorkoutName
                    val recovered = name != null && runCatching {
                        j.open(name, journalStartedAt, journalPeriodMs)
                        j.append(sample)
                    }.isSuccess
                    if (!recovered) reportJournalError()
                }
            }
        }
        if (fix != null) appendTrack(fix, startsSegment)
    }

    private fun appendTrack(fix: LocationFix, startsSegment: Boolean) {
        val last = _track.value.lastOrNull()
        if (!startsSegment && last != null) {
            val dLat = (fix.latitude - last.latitude) * 111_320.0
            val dLon = (fix.longitude - last.longitude) * 111_320.0 *
                Math.cos(Math.toRadians(fix.latitude))
            if (dLat * dLat + dLon * dLon < TRACK_MIN_STEP_M * TRACK_MIN_STEP_M) return
        }
        _track.value = _track.value + if (startsSegment) fix.copy(startsSegment = true) else fix
    }

    fun saveRecording() {
        if (_recording.value !is RecordingState.Prompt || _saving.value) return
        persistRecording()
    }

    private fun persistRecording() {
        val state = _runner.value ?: return
        if (_saving.value) return
        _saving.value = true
        _recordingError.value = null
        val snapshot = samples.toList()
        val periodMs = pulse.settings.sensorPeriodMs.value
        val finishedJournal = journal
        scope.launch {
            val result = withContext(journalDispatcher) {
                runCatching {
                    val text = encodeRecording(
                        workoutName = state.workout.name,
                        startedAt = state.startedAt,
                        finishedAt = state.finishedAt ?: System.currentTimeMillis(),
                        periodMs = periodMs,
                        samples = snapshot
                    )
                    recordingStore.saveEncoded(state.startedAt, text).also { saved ->
                        finishedJournal?.let { j ->
                            runCatching { j.moveAccelTo(recordingStore.accelFile(saved)) }
                            runCatching { j.delete() }
                        }
                    }
                }
            }
            _saving.value = false
            val file = result.getOrNull()
            if (file == null) {
                exitAfterSave = false
                _recording.value = RecordingState.Prompt(snapshot.size)
                _recordingError.value = pulse.settings.localizedString(com.example.pulse.R.string.engine_save_failed)
                return@launch
            }
            journal = null
            samples.clear()
            resetPraise()
            _recording.value = RecordingState.Saved
            if (exitAfterSave) {
                exitAfterSave = false
                exit()
            }
        }
    }

    fun discardRecording() {
        if (_saving.value) return
        _recordingError.value = null
        samples.clear()
        resetPraise()
        stopAccel(flush = false)
        deleteJournal()
        _recording.value = RecordingState.Discarded
    }

    private fun deleteJournal() {
        val finishedJournal = journal ?: return
        journal = null
        journalExecutor.execute { runCatching { finishedJournal.delete() } }
    }

    private fun onFinished() {
        ticker?.cancel()
        ticker = null
        stopAccel(flush = true)
        journal?.let { j -> journalExecutor.execute { runCatching { j.sync() } } }
        _zoneTimes.value = HrZones.zoneTimes(
            samples,
            pulse.settings.hrZones(),
            pulse.settings.sensorPeriodMs.value
        )
        if (samples.isEmpty()) {
            deleteJournal()
            _recording.value = RecordingState.Idle
            return
        }
        if (_stats.value.total.distanceMeters > AUTO_SAVE_MIN_M) {
            persistRecording()
        } else {
            _recording.value = RecordingState.Prompt(samples.size)
        }
    }

    fun advance() {
        val state = _runner.value ?: return
        if (state.finished) return
        val now = System.currentTimeMillis()
        if (state.paused) resume(now)
        recordTick(now)
        var advanced: RunnerState? = null
        var finished = false
        _runner.update { current ->
            when {
                current == null || current.finished -> current
                current.index + 1 < current.workout.intervals.size -> {
                    val next = current.copy(
                        index = current.index + 1,
                        intervalStartedAt = System.currentTimeMillis()
                    )
                    advanced = next
                    next
                }
                else -> {
                    finished = true
                    current.copy(finished = true, finishedAt = System.currentTimeMillis())
                }
            }
        }
        voiceLogic.reset()
        praiseLogic.reset()
        recoveryLogic.reset()
        countdownLogic.reset()
        autoPauseLogic.reset()
        metronomeLogic.reset()
        metronome.update(null)
        voice.clear()
        val next = advanced
        if (next != null) {
            say(intervalAnnouncement(next), duck = pulse.settings.duckInterval.value)
            announceNewKm()
        } else if (finished) {
            say(pulse.settings.localizedString(com.example.pulse.R.string.workout_finished), duck = pulse.settings.duckStartFinish.value)
            announceNewKm()
            pulse.setWorkoutActive(false)
            WorkoutService.stop(app)
            onFinished()
        }
    }

    fun finish() {
        val wasRunning = _runner.value?.finished == false
        val now = System.currentTimeMillis()
        if (wasRunning && _runner.value?.paused == false) recordTick(now)
        _runner.update { state ->
            if (state == null || state.finished) {
                state
            } else {
                val extraPause = if (state.paused) now - (state.pausedAt ?: now) else 0L
                state.copy(
                    finished = true,
                    finishedAt = now,
                    paused = false,
                    pausedMs = state.pausedMs + extraPause,
                    pausedAt = null
                )
            }
        }
        voiceLogic.reset()
        praiseLogic.reset()
        recoveryLogic.reset()
        countdownLogic.reset()
        autoPauseLogic.reset()
        metronomeLogic.reset()
        metronome.update(null)
        voice.clear()
        if (wasRunning) {
            say(pulse.settings.localizedString(com.example.pulse.R.string.workout_finished), duck = pulse.settings.duckStartFinish.value)
            announceNewKm()
            pulse.setWorkoutActive(false)
            WorkoutService.stop(app)
            onFinished()
        }
    }

    fun exit() {
        if (_saving.value) {
            exitAfterSave = true
            return
        }
        if (_recording.value is RecordingState.Prompt) {
            exitAfterSave = true
            persistRecording()
            return
        }
        _runner.value = null
        ticker?.cancel()
        ticker = null
        samples.clear()
        resetPraise()
        accumulator.reset()
        distance.reset()
        hasGps = false
        lastGpsFixMs = 0L
        _stats.value = accumulator.snapshot()
        _track.value = emptyList()
        _recording.value = RecordingState.Idle
        _recordingError.value = null
        _zoneTimes.value = emptyList()
        lastAnnouncedKm = 0
        voiceLogic.reset()
        praiseLogic.reset()
        recoveryLogic.reset()
        countdownLogic.reset()
        autoPauseLogic.reset()
        metronomeLogic.reset()
        metronome.update(null)
        voice.clear()
        stopAccel(flush = false)
        deleteJournal()
        pulse.setWorkoutActive(false)
        WorkoutService.stop(app)
    }

    private fun intervalAnnouncement(state: RunnerState): String {
        val interval = state.workout.intervals[state.index]
        // исключённый блок — без цели: из голоса остаётся отсчёт времени
        val goal = if (state.workout.isExcludedFromStats(state.index)) null else interval.goal
        val goalText = goal?.let {
            // Текущее значение — из тех же свежих потоков, что и подсказки по ходу интервала.
            val now = System.currentTimeMillis()
            intervalGoalAnnouncement(
                goal = it,
                currentBpm = pulse.bpm.value,
                currentPaceSecPerKm = freshPaceSecPerKm(now),
                currentSpeedKmh = freshSpeedMps(now)?.times(3.6f),
                phrases = pulse.settings.intervalGoalPhrases()
            )
        }
        return if (goalText != null) "${interval.name}. $goalText" else interval.name
    }

    private fun say(
        text: String,
        volumePercent: Int = pulse.settings.voiceOtherVolumePercent.value,
        duck: Boolean = true
    ) {
        if (pulse.settings.voiceEnabled.value) voice.speak(text, volumePercent / 100f, duck)
    }

    companion object {
        const val SPEED_MAX_AGE_MS = 5_000L
        private const val TRACK_MIN_STEP_M = 2.0
        private const val GPS_TRACK_GAP_MS = 15_000L
        private const val AUTO_SAVE_MIN_M = 500.0
        private const val PRAISE_WINDOW_MS = 120_000L
        private const val ACCEL_MAX_CHARS = 64 * 1024
    }
}