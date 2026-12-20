package com.example.pulse.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import com.example.pulse.R
import com.example.pulse.location.GpsQualityConfig
import com.example.pulse.voice.RecoveryPhrases
import com.example.pulse.voice.VoiceCoachConfig
import com.example.pulse.voice.KilometerAnnouncementConfig
import com.example.pulse.workout.GpxExportOptions
import com.example.pulse.workout.GuidancePhrases
import com.example.pulse.workout.HighlightPhrases
import com.example.pulse.workout.HrZone
import com.example.pulse.workout.HrZones
import com.example.pulse.workout.IntervalGoalPhrases
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import kotlin.math.roundToInt

class AppSettings(private val context: Context) {

    private val prefs = context.getSharedPreferences("pulse_settings", Context.MODE_PRIVATE)

    /**
     * Строка из ресурсов в эффективной локали приложения (контекст движков не обёрнут
     * в attachBaseContext, поэтому собираем локализованный контекст здесь).
     * В юнит-тестах с фейковым контекстом возвращаем пустую строку вместо падения.
     */
    fun localizedString(resId: Int, vararg args: Any): String = try {
        val config = Configuration(context.resources.configuration)
        config.setLocale(effectiveLocale())
        val localized = context.createConfigurationContext(config)
        // Строки-шаблоны (%1$s…) запрашиваются без аргументов и форматируются вызывающим кодом:
        // getString(resId, *emptyArray()) бросает MissingFormatArgumentException, и шаблон
        // молча превращался в пустую строку (пустые километровые/отсчётные фразы).
        if (args.isEmpty()) localized.getString(resId) else localized.getString(resId, *args)
    } catch (_: Exception) {
        ""
    }

    fun guidancePhrases() = GuidancePhrases(
        noGoal = localizedString(R.string.guidance_no_goal),
        hrNoData = localizedString(R.string.guidance_hr_no_data),
        hrTooSlow = localizedString(R.string.guidance_hr_too_slow),
        hrTooFast = localizedString(R.string.guidance_hr_too_fast),
        hrInZone = localizedString(R.string.guidance_hr_in_zone),
        paceNoData = localizedString(R.string.guidance_pace_no_data),
        paceTooSlow = localizedString(R.string.guidance_pace_too_slow),
        paceTooFast = localizedString(R.string.guidance_pace_too_fast),
        paceInZone = localizedString(R.string.guidance_pace_in_zone),
        speedNoData = localizedString(R.string.guidance_speed_no_data),
        speedTooSlow = localizedString(R.string.guidance_speed_too_slow),
        speedTooFast = localizedString(R.string.guidance_speed_too_fast),
        speedInZone = localizedString(R.string.guidance_speed_in_zone)
    )

    fun intervalGoalPhrases() = IntervalGoalPhrases(
        currentHrTemplate = localizedString(R.string.goal_current_hr),
        currentPaceTemplate = localizedString(R.string.goal_current_pace),
        currentSpeedTemplate = localizedString(R.string.goal_current_speed),
        fallbackHrTemplate = localizedString(R.string.goal_fallback_hr),
        fallbackPaceTemplate = localizedString(R.string.goal_fallback_pace),
        fallbackSpeedTemplate = localizedString(R.string.goal_fallback_speed)
    )

    fun recoveryPhrases() = RecoveryPhrases(
        currentHrTemplate = localizedString(R.string.recovery_hr),
        currentPaceTemplate = localizedString(R.string.recovery_pace),
        currentSpeedTemplate = localizedString(R.string.recovery_speed)
    )

    fun highlightPhrases() = HighlightPhrases(
        distanceTemplate = localizedString(R.string.highlight_distance),
        timeTemplate = localizedString(R.string.highlight_time),
        avgPaceTemplate = localizedString(R.string.highlight_avg_pace),
        avgSpeedTemplate = localizedString(R.string.highlight_avg_speed),
        maxSpeedTemplate = localizedString(R.string.highlight_max_speed),
        avgHrTemplate = localizedString(R.string.highlight_avg_hr),
        kmPaceTemplate = localizedString(R.string.highlight_km_pace),
        kmSpeedTemplate = localizedString(R.string.highlight_km_speed),
        kmHrTemplate = localizedString(R.string.highlight_km_hr),
        scopePrefixTemplate = localizedString(R.string.highlight_scope_prefix),
        scopeYear = localizedString(R.string.highlight_scope_year),
        scopeMonth = localizedString(R.string.highlight_scope_month),
        scopeWeek = localizedString(R.string.highlight_scope_week),
        kmLabelTemplate = localizedString(R.string.highlight_km_label),
        kmUnit = localizedString(R.string.unit_km),
        paceUnit = localizedString(R.string.unit_pace),
        speedUnit = localizedString(R.string.unit_kmh),
        bpmUnit = localizedString(R.string.unit_bpm),
        minuteUnit = localizedString(R.string.unit_minute_short)
    )

    fun kilometerPhrases() = com.example.pulse.voice.KilometerPhrases(
        distanceTemplate = localizedString(R.string.km_distance_template),
        paceTemplate = localizedString(R.string.km_pace_template),
        paceRecordSuffix = localizedString(R.string.km_pace_record_suffix),
        hrTemplate = localizedString(R.string.km_hr_template),
        hrRecordSuffix = localizedString(R.string.km_hr_record_suffix),
        kmOne = localizedString(R.string.km_word_one),
        kmFew = localizedString(R.string.km_word_few),
        kmMany = localizedString(R.string.km_word_many),
        minuteOne = localizedString(R.string.minute_word_one),
        minuteFew = localizedString(R.string.minute_word_few),
        minuteMany = localizedString(R.string.minute_word_many),
        secondOne = localizedString(R.string.second_word_one),
        secondFew = localizedString(R.string.second_word_few),
        secondMany = localizedString(R.string.second_word_many),
        beatOne = localizedString(R.string.beat_word_one),
        beatFew = localizedString(R.string.beat_word_few),
        beatMany = localizedString(R.string.beat_word_many),
        useWords = effectiveLanguageCode() == "ru"
    )

    fun countdownPhrases() = com.example.pulse.workout.CountdownPhrases(
        labels = listOf(
            localizedString(R.string.countdown_label_3600),
            localizedString(R.string.countdown_label_1800),
            localizedString(R.string.countdown_label_600),
            localizedString(R.string.countdown_label_300),
            localizedString(R.string.countdown_label_120),
            localizedString(R.string.countdown_label_60),
            localizedString(R.string.countdown_label_30),
            localizedString(R.string.countdown_label_15),
            localizedString(R.string.countdown_label_10),
            localizedString(R.string.countdown_label_5),
            localizedString(R.string.countdown_label_4),
            localizedString(R.string.countdown_label_3),
            localizedString(R.string.countdown_label_2),
            localizedString(R.string.countdown_label_1)
        ),
        remainingTemplate = localizedString(R.string.countdown_remaining_template),
        nextIntervalTemplate = localizedString(R.string.countdown_next_template),
        repeatSuffixTemplate = localizedString(R.string.countdown_repeat_suffix)
    )

    private val _keepScreenOn = MutableStateFlow(prefs.getBoolean(KEY_KEEP_SCREEN_ON, false))
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    private val _voiceEnabled = MutableStateFlow(prefs.getBoolean(KEY_VOICE_ENABLED, true))
    val voiceEnabled: StateFlow<Boolean> = _voiceEnabled.asStateFlow()

    private val _voiceGuidanceVolumePercent = MutableStateFlow(prefs.getInt(KEY_VOICE_GUIDANCE_VOLUME_PERCENT, 100).coerceIn(0, 100))
    val voiceGuidanceVolumePercent: StateFlow<Int> = _voiceGuidanceVolumePercent.asStateFlow()

    private val _voiceKilometerVolumePercent = MutableStateFlow(prefs.getInt(KEY_VOICE_KILOMETER_VOLUME_PERCENT, 100).coerceIn(0, 100))
    val voiceKilometerVolumePercent: StateFlow<Int> = _voiceKilometerVolumePercent.asStateFlow()

    private val _voiceOtherVolumePercent = MutableStateFlow(prefs.getInt(KEY_VOICE_OTHER_VOLUME_PERCENT, 100).coerceIn(0, 100))
    val voiceOtherVolumePercent: StateFlow<Int> = _voiceOtherVolumePercent.asStateFlow()

    private val _metronomeVolumePercent = MutableStateFlow(prefs.getInt(KEY_METRONOME_VOLUME_PERCENT, 100).coerceIn(0, 100))
    val metronomeVolumePercent: StateFlow<Int> = _metronomeVolumePercent.asStateFlow()

    // Заглушение чужой музыки (аудиофокус AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) по типам речи
    private val _duckGuidance = MutableStateFlow(prefs.getBoolean(KEY_DUCK_GUIDANCE, true))
    val duckGuidance: StateFlow<Boolean> = _duckGuidance.asStateFlow()
    private val _duckKilometer = MutableStateFlow(prefs.getBoolean(KEY_DUCK_KILOMETER, true))
    val duckKilometer: StateFlow<Boolean> = _duckKilometer.asStateFlow()
    // «прочие» сообщения разделены по типам; каждый — отдельный переключатель, по умолчанию вкл.
    private val _duckStartFinish = MutableStateFlow(prefs.getBoolean(KEY_DUCK_START_FINISH, true))
    val duckStartFinish: StateFlow<Boolean> = _duckStartFinish.asStateFlow()
    private val _duckInterval = MutableStateFlow(prefs.getBoolean(KEY_DUCK_INTERVAL, true))
    val duckInterval: StateFlow<Boolean> = _duckInterval.asStateFlow()
    private val _duckCountdown = MutableStateFlow(prefs.getBoolean(KEY_DUCK_COUNTDOWN, true))
    val duckCountdown: StateFlow<Boolean> = _duckCountdown.asStateFlow()
    private val _duckPause = MutableStateFlow(prefs.getBoolean(KEY_DUCK_PAUSE, true))
    val duckPause: StateFlow<Boolean> = _duckPause.asStateFlow()
    private val _duckPraise = MutableStateFlow(prefs.getBoolean(KEY_DUCK_PRAISE, true))
    val duckPraise: StateFlow<Boolean> = _duckPraise.asStateFlow()
    // Метроном — наоборот: по умолчанию НЕ глушит музыку
    private val _metronomeDuck = MutableStateFlow(prefs.getBoolean(KEY_METRONOME_DUCK, false))
    val metronomeDuck: StateFlow<Boolean> = _metronomeDuck.asStateFlow()

    private val _voiceFasterWord = MutableStateFlow(
        prefs.getString(KEY_VOICE_FASTER_WORD, null) ?: localizedString(R.string.default_faster_word)
    )
    val voiceFasterWord: StateFlow<String> = _voiceFasterWord.asStateFlow()

    private val _voiceSlowerWord = MutableStateFlow(
        prefs.getString(KEY_VOICE_SLOWER_WORD, null) ?: localizedString(R.string.default_slower_word)
    )
    val voiceSlowerWord: StateFlow<String> = _voiceSlowerWord.asStateFlow()

    private val _voicePraiseWord = MutableStateFlow(
        prefs.getString(KEY_VOICE_PRAISE_WORD, null) ?: localizedString(R.string.default_praise_word)
    )
    val voicePraiseWord: StateFlow<String> = _voicePraiseWord.asStateFlow()

    private val _voiceStartDelaySec = MutableStateFlow(prefs.getInt(KEY_VOICE_START_DELAY_SEC, 20))
    val voiceStartDelaySec: StateFlow<Int> = _voiceStartDelaySec.asStateFlow()

    private val _voiceRepeatSec = MutableStateFlow(prefs.getInt(KEY_VOICE_REPEAT_SEC, 10))
    val voiceRepeatSec: StateFlow<Int> = _voiceRepeatSec.asStateFlow()

    private val _voiceValueDelaySec = MutableStateFlow(prefs.getInt(KEY_VOICE_VALUE_DELAY_SEC, 30))
    val voiceValueDelaySec: StateFlow<Int> = _voiceValueDelaySec.asStateFlow()

    private val _voiceTargetDelaySec = MutableStateFlow(prefs.getInt(KEY_VOICE_TARGET_DELAY_SEC, 120))
    val voiceTargetDelaySec: StateFlow<Int> = _voiceTargetDelaySec.asStateFlow()

    private val _voiceOutOfZoneSec = MutableStateFlow(prefs.getInt(KEY_VOICE_OUT_OF_ZONE_SEC, 40))
    val voiceOutOfZoneSec: StateFlow<Int> = _voiceOutOfZoneSec.asStateFlow()

    private val _voiceRecoverySec = MutableStateFlow(prefs.getInt(KEY_VOICE_RECOVERY_SEC, 10))
    val voiceRecoverySec: StateFlow<Int> = _voiceRecoverySec.asStateFlow()

    private val _appLanguage = MutableStateFlow(prefs.getString(KEY_APP_LANGUAGE, AppLanguage.SYSTEM) ?: AppLanguage.SYSTEM)
    val appLanguage: StateFlow<String> = _appLanguage.asStateFlow()

    /** Итоговый язык приложения (явный выбор или системный) и его локаль. */
    fun effectiveLanguageCode(systemLanguage: String = java.util.Locale.getDefault().language): String =
        AppLanguage.resolve(prefs.getString(KEY_APP_LANGUAGE, AppLanguage.SYSTEM), systemLanguage)

    fun effectiveLocale(): java.util.Locale =
        AppLanguage.localeFor(effectiveLanguageCode())

    private val _kilometerAnnouncementConfig = MutableStateFlow(
        KilometerAnnouncementConfig(
            paceEnabled = prefs.getBoolean(KEY_KM_PACE_ENABLED, true),
            hrEnabled = prefs.getBoolean(KEY_KM_HR_ENABLED, false),
            distanceEnabled = prefs.getBoolean(KEY_KM_DISTANCE_ENABLED, false),
            recordsEnabled = prefs.getBoolean(KEY_KM_RECORDS_ENABLED, false)
        )
    )
    val kilometerAnnouncementConfig: StateFlow<KilometerAnnouncementConfig> = _kilometerAnnouncementConfig.asStateFlow()

    fun voiceCoachConfig() = VoiceCoachConfig(
        fasterWord = _voiceFasterWord.value,
        slowerWord = _voiceSlowerWord.value,
        praiseWords = _voicePraiseWord.value,
        startDelaySec = _voiceStartDelaySec.value,
        repeatSec = _voiceRepeatSec.value,
        valueDelaySec = _voiceValueDelaySec.value,
        targetDelaySec = _voiceTargetDelaySec.value,
        outOfZoneSec = _voiceOutOfZoneSec.value,
        recoveryConfirmSec = _voiceRecoverySec.value,
        metricHrWord = localizedString(R.string.metric_hr_word),
        metricPaceWord = localizedString(R.string.metric_pace_word),
        metricSpeedWord = localizedString(R.string.metric_speed_word),
        goalWord = localizedString(R.string.goal_word),
        praiseAvgHrTemplate = localizedString(R.string.praise_avg_hr),
        praiseAvgPaceTemplate = localizedString(R.string.praise_avg_pace),
        praiseAvgSpeedTemplate = localizedString(R.string.praise_avg_speed),
        praiseLast2MinTemplate = localizedString(R.string.praise_last2),
        praiseLast2MinWordTemplate = localizedString(R.string.praise_last2_word)
    )

    private val _age = MutableStateFlow(prefs.getInt(KEY_AGE, 0))
    val age: StateFlow<Int> = _age.asStateFlow()

    private val _hrZonesManual = MutableStateFlow(prefs.getString(KEY_HR_ZONES_MANUAL, null))
    val hrZonesManual: StateFlow<String?> = _hrZonesManual.asStateFlow()

    fun hrZones(): List<HrZone> =
        HrZones.parseManual(_hrZonesManual.value)
            ?: _age.value.takeIf { it > 0 }?.let { HrZones.fromAge(it) }
            ?: emptyList()

    private val _showHr = MutableStateFlow(prefs.getBoolean(KEY_SHOW_HR, true))
    val showHr: StateFlow<Boolean> = _showHr.asStateFlow()

    private val _showCadence = MutableStateFlow(prefs.getBoolean(KEY_SHOW_CADENCE, true))
    val showCadence: StateFlow<Boolean> = _showCadence.asStateFlow()

    private val _showSpeed = MutableStateFlow(prefs.getBoolean(KEY_SHOW_SPEED, true))
    val showSpeed: StateFlow<Boolean> = _showSpeed.asStateFlow()

    private val _showPace = MutableStateFlow(prefs.getBoolean(KEY_SHOW_PACE, true))
    val showPace: StateFlow<Boolean> = _showPace.asStateFlow()

    private val _showGraphs = MutableStateFlow(prefs.getBoolean(KEY_SHOW_GRAPHS, true))
    val showGraphs: StateFlow<Boolean> = _showGraphs.asStateFlow()

    private val _trackStyle = MutableStateFlow(
        TrackStyle(
            widthPx = prefs.getInt(KEY_TRACK_WIDTH_PX, 8).coerceIn(TrackStyle.MIN_WIDTH_PX, TrackStyle.MAX_WIDTH_PX),
            transparencyPercent = prefs.getInt(KEY_TRACK_TRANSPARENCY_PERCENT, 0).coerceIn(0, 100),
            color = prefs.getInt(KEY_TRACK_COLOR, 0xFFE5484D.toInt()) or 0xFF000000.toInt()
        )
    )
    val trackStyle: StateFlow<TrackStyle> = _trackStyle.asStateFlow()

    private val _mapDimPercent = MutableStateFlow(
        prefs.getInt(KEY_MAP_DIM_PERCENT, DEFAULT_MAP_DIM_PERCENT).coerceIn(0, MAX_MAP_DIM_PERCENT)
    )
    val mapDimPercent: StateFlow<Int> = _mapDimPercent.asStateFlow()

    private val _cadenceSmoothingSec = MutableStateFlow(prefs.getInt(KEY_CADENCE_SMOOTHING_SEC, 0))
    val cadenceSmoothingSec: StateFlow<Int> = _cadenceSmoothingSec.asStateFlow()

    private val _speedSmoothingSec = MutableStateFlow(prefs.getInt(KEY_SPEED_SMOOTHING_SEC, 10))
    val speedSmoothingSec: StateFlow<Int> = _speedSmoothingSec.asStateFlow()

    private val _demoUnlocked = MutableStateFlow(prefs.getBoolean(KEY_DEMO_UNLOCKED, false))
    val demoUnlocked: StateFlow<Boolean> = _demoUnlocked.asStateFlow()

    private val _sensorPeriodMs = MutableStateFlow(prefs.getLong(KEY_SENSOR_PERIOD_MS, 1000L))
    val sensorPeriodMs: StateFlow<Long> = _sensorPeriodMs.asStateFlow()

    private val _metronomeEnabled = MutableStateFlow(prefs.getBoolean(KEY_METRONOME_ENABLED, true))
    val metronomeEnabled: StateFlow<Boolean> = _metronomeEnabled.asStateFlow()

    // Шаг изменения метронома: варианты 2/3/4/5 %, по умолчанию 5 %; старые 8 % приводим к 5 %.
    private val _metronomeStepPercent = MutableStateFlow(sanitizeMetronomeStep(prefs.getInt(KEY_METRONOME_STEP_PERCENT, DEFAULT_METRONOME_STEP_PERCENT)))
    val metronomeStepPercent: StateFlow<Int> = _metronomeStepPercent.asStateFlow()

    // Режим щелчка метронома: «шаг» / «пара шагов» / «два тембра»; по умолчанию «шаг».
    private val _metronomeClickMode = MutableStateFlow(
        runCatching { com.example.pulse.workout.MetronomeClickMode.valueOf(prefs.getString(KEY_METRONOME_CLICK_MODE, com.example.pulse.workout.MetronomeClickMode.STEP.name)!!) }
            .getOrDefault(com.example.pulse.workout.MetronomeClickMode.STEP)
    )
    val metronomeClickMode: StateFlow<com.example.pulse.workout.MetronomeClickMode> = _metronomeClickMode.asStateFlow()

    private val _autoPauseEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_PAUSE_ENABLED, true))
    val autoPauseEnabled: StateFlow<Boolean> = _autoPauseEnabled.asStateFlow()

    private val _voiceCountdownEnabled = MutableStateFlow(prefs.getBoolean(KEY_VOICE_COUNTDOWN_ENABLED, true))
    val voiceCountdownEnabled: StateFlow<Boolean> = _voiceCountdownEnabled.asStateFlow()

    private val _gpsQualityEnabled = MutableStateFlow(prefs.getBoolean(KEY_GPS_QUALITY_ENABLED, true))
    val gpsQualityEnabled: StateFlow<Boolean> = _gpsQualityEnabled.asStateFlow()

    private val _gpsMaxAccuracyM = MutableStateFlow(
        prefs.getInt(KEY_GPS_MAX_ACCURACY_M, 25).coerceIn(
            GpsQualityConfig.MIN_ACCURACY_M.toInt(),
            GpsQualityConfig.MAX_ACCURACY_M.toInt()
        )
    )
    val gpsMaxAccuracyM: StateFlow<Int> = _gpsMaxAccuracyM.asStateFlow()

    private val _gpsLossTimeoutSec = MutableStateFlow(
        prefs.getInt(KEY_GPS_LOSS_TIMEOUT_SEC, 15).coerceIn(
            (GpsQualityConfig.MIN_LOSS_TIMEOUT_MS / 1000).toInt(),
            (GpsQualityConfig.MAX_LOSS_TIMEOUT_MS / 1000).toInt()
        )
    )
    val gpsLossTimeoutSec: StateFlow<Int> = _gpsLossTimeoutSec.asStateFlow()

    private val _gpsTeleportProtection = MutableStateFlow(prefs.getBoolean(KEY_GPS_TELEPORT_PROTECTION, true))
    val gpsTeleportProtection: StateFlow<Boolean> = _gpsTeleportProtection.asStateFlow()

    private val _gpsJumpSpeedKmh = MutableStateFlow(
        prefs.getInt(KEY_GPS_JUMP_SPEED_KMH, 50).coerceIn(
            GpsQualityConfig.MIN_JUMP_SPEED_KMH.toInt(),
            GpsQualityConfig.MAX_JUMP_SPEED_KMH.toInt()
        )
    )
    val gpsJumpSpeedKmh: StateFlow<Int> = _gpsJumpSpeedKmh.asStateFlow()

    private val _gpxExportHr = MutableStateFlow(prefs.getBoolean(KEY_GPX_EXPORT_HR, true))
    val gpxExportHr: StateFlow<Boolean> = _gpxExportHr.asStateFlow()

    private val _gpxExportCadence = MutableStateFlow(prefs.getBoolean(KEY_GPX_EXPORT_CADENCE, true))
    val gpxExportCadence: StateFlow<Boolean> = _gpxExportCadence.asStateFlow()

    private val _gpxExportTemperature = MutableStateFlow(prefs.getBoolean(KEY_GPX_EXPORT_TEMPERATURE, true))
    val gpxExportTemperature: StateFlow<Boolean> = _gpxExportTemperature.asStateFlow()

    private val _gpxExportAltitude = MutableStateFlow(prefs.getBoolean(KEY_GPX_EXPORT_ALTITUDE, true))
    val gpxExportAltitude: StateFlow<Boolean> = _gpxExportAltitude.asStateFlow()

    private val _gpxExportSpeed = MutableStateFlow(prefs.getBoolean(KEY_GPX_EXPORT_SPEED, true))
    val gpxExportSpeed: StateFlow<Boolean> = _gpxExportSpeed.asStateFlow()

    /** Настройки читаются из prefs напрямую: история экспортирует из другого экземпляра. */
    fun gpxExportOptions() = GpxExportOptions(
        hr = prefs.getBoolean(KEY_GPX_EXPORT_HR, true),
        cadence = prefs.getBoolean(KEY_GPX_EXPORT_CADENCE, true),
        temperature = prefs.getBoolean(KEY_GPX_EXPORT_TEMPERATURE, true),
        altitude = prefs.getBoolean(KEY_GPX_EXPORT_ALTITUDE, true),
        speed = prefs.getBoolean(KEY_GPX_EXPORT_SPEED, true)
    )

    fun gpsQualityConfig() = GpsQualityConfig(
        enabled = _gpsQualityEnabled.value,
        maxAccuracyM = _gpsMaxAccuracyM.value.toFloat(),
        lossTimeoutMs = _gpsLossTimeoutSec.value * 1000L,
        teleportProtection = _gpsTeleportProtection.value,
        minAllowedSpeedKmh = _gpsJumpSpeedKmh.value.toFloat()
    )

    val lastDeviceAddress: String?
        get() = prefs.getString(KEY_DEVICE_ADDRESS, null)

    val lastDeviceName: String?
        get() = prefs.getString(KEY_DEVICE_NAME, null)

    fun setKeepScreenOn(value: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, value).apply()
        _keepScreenOn.value = value
    }

    fun setVoiceEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_VOICE_ENABLED, value).apply()
        _voiceEnabled.value = value
    }

    fun setVoiceGuidanceVolumePercent(value: Int) {
        val volume = value.coerceIn(0, 100)
        prefs.edit().putInt(KEY_VOICE_GUIDANCE_VOLUME_PERCENT, volume).apply()
        _voiceGuidanceVolumePercent.value = volume
    }

    fun setVoiceKilometerVolumePercent(value: Int) {
        val volume = value.coerceIn(0, 100)
        prefs.edit().putInt(KEY_VOICE_KILOMETER_VOLUME_PERCENT, volume).apply()
        _voiceKilometerVolumePercent.value = volume
    }

    fun setVoiceOtherVolumePercent(value: Int) {
        val volume = value.coerceIn(0, 100)
        prefs.edit().putInt(KEY_VOICE_OTHER_VOLUME_PERCENT, volume).apply()
        _voiceOtherVolumePercent.value = volume
    }

    fun setDuckGuidance(value: Boolean) {
        prefs.edit().putBoolean(KEY_DUCK_GUIDANCE, value).apply()
        _duckGuidance.value = value
    }

    fun setDuckKilometer(value: Boolean) {
        prefs.edit().putBoolean(KEY_DUCK_KILOMETER, value).apply()
        _duckKilometer.value = value
    }

    fun setDuckStartFinish(value: Boolean) {
        prefs.edit().putBoolean(KEY_DUCK_START_FINISH, value).apply()
        _duckStartFinish.value = value
    }

    fun setDuckInterval(value: Boolean) {
        prefs.edit().putBoolean(KEY_DUCK_INTERVAL, value).apply()
        _duckInterval.value = value
    }

    fun setDuckCountdown(value: Boolean) {
        prefs.edit().putBoolean(KEY_DUCK_COUNTDOWN, value).apply()
        _duckCountdown.value = value
    }

    fun setDuckPause(value: Boolean) {
        prefs.edit().putBoolean(KEY_DUCK_PAUSE, value).apply()
        _duckPause.value = value
    }

    fun setDuckPraise(value: Boolean) {
        prefs.edit().putBoolean(KEY_DUCK_PRAISE, value).apply()
        _duckPraise.value = value
    }

    fun setMetronomeDuck(value: Boolean) {
        prefs.edit().putBoolean(KEY_METRONOME_DUCK, value).apply()
        _metronomeDuck.value = value
    }

    fun setMetronomeVolumePercent(value: Int) {
        val volume = value.coerceIn(0, 100)
        prefs.edit().putInt(KEY_METRONOME_VOLUME_PERCENT, volume).apply()
        _metronomeVolumePercent.value = volume
    }

    fun setVoiceFasterWord(value: String) {
        prefs.edit().putString(KEY_VOICE_FASTER_WORD, value).apply()
        _voiceFasterWord.value = value
    }

    fun setVoiceSlowerWord(value: String) {
        prefs.edit().putString(KEY_VOICE_SLOWER_WORD, value).apply()
        _voiceSlowerWord.value = value
    }

    fun setVoicePraiseWord(value: String) {
        prefs.edit().putString(KEY_VOICE_PRAISE_WORD, value).apply()
        _voicePraiseWord.value = value
    }

    fun setAge(value: Int) {
        prefs.edit().putInt(KEY_AGE, value).apply()
        _age.value = value
    }

    fun setHrZonesManual(value: String?) {
        prefs.edit().putString(KEY_HR_ZONES_MANUAL, value).apply()
        _hrZonesManual.value = value
    }

    fun setVoiceStartDelaySec(value: Int) {
        prefs.edit().putInt(KEY_VOICE_START_DELAY_SEC, value).apply()
        _voiceStartDelaySec.value = value
    }

    fun setVoiceRepeatSec(value: Int) {
        prefs.edit().putInt(KEY_VOICE_REPEAT_SEC, value).apply()
        _voiceRepeatSec.value = value
    }

    fun setVoiceValueDelaySec(value: Int) {
        prefs.edit().putInt(KEY_VOICE_VALUE_DELAY_SEC, value).apply()
        _voiceValueDelaySec.value = value
    }

    fun setVoiceTargetDelaySec(value: Int) {
        prefs.edit().putInt(KEY_VOICE_TARGET_DELAY_SEC, value).apply()
        _voiceTargetDelaySec.value = value
    }

    fun setVoiceOutOfZoneSec(value: Int) {
        prefs.edit().putInt(KEY_VOICE_OUT_OF_ZONE_SEC, value).apply()
        _voiceOutOfZoneSec.value = value
    }

    fun setVoiceRecoverySec(value: Int) {
        prefs.edit().putInt(KEY_VOICE_RECOVERY_SEC, value).apply()
        _voiceRecoverySec.value = value
    }

    fun setAppLanguage(code: String) {
        val allowed = if (AppLanguage.isAllowed(code)) code else AppLanguage.SYSTEM
        prefs.edit().putString(KEY_APP_LANGUAGE, allowed).apply()
        _appLanguage.value = allowed
    }

    fun setKmPaceEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_KM_PACE_ENABLED, value).apply()
        _kilometerAnnouncementConfig.update { it.copy(paceEnabled = value) }
    }

    fun setKmHrEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_KM_HR_ENABLED, value).apply()
        _kilometerAnnouncementConfig.update { it.copy(hrEnabled = value) }
    }

    fun setKmDistanceEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_KM_DISTANCE_ENABLED, value).apply()
        _kilometerAnnouncementConfig.update { it.copy(distanceEnabled = value) }
    }

    fun setKmRecordsEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_KM_RECORDS_ENABLED, value).apply()
        _kilometerAnnouncementConfig.update { it.copy(recordsEnabled = value) }
    }

    fun setShowHr(value: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_HR, value).apply()
        _showHr.value = value
    }

    fun setShowCadence(value: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_CADENCE, value).apply()
        _showCadence.value = value
    }

    fun setShowSpeed(value: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_SPEED, value).apply()
        _showSpeed.value = value
    }

    fun setShowPace(value: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_PACE, value).apply()
        _showPace.value = value
    }

    fun setShowGraphs(value: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_GRAPHS, value).apply()
        _showGraphs.value = value
    }

    fun setTrackWidthPx(value: Int) {
        val width = value.coerceIn(TrackStyle.MIN_WIDTH_PX, TrackStyle.MAX_WIDTH_PX)
        prefs.edit().putInt(KEY_TRACK_WIDTH_PX, width).apply()
        _trackStyle.update { it.copy(widthPx = width) }
    }

    fun setTrackTransparencyPercent(value: Int) {
        val transparency = value.coerceIn(0, 100)
        prefs.edit().putInt(KEY_TRACK_TRANSPARENCY_PERCENT, transparency).apply()
        _trackStyle.update { it.copy(transparencyPercent = transparency) }
    }

    fun setTrackColor(value: Int) {
        val color = value or 0xFF000000.toInt()
        prefs.edit().putInt(KEY_TRACK_COLOR, color).apply()
        _trackStyle.update { it.copy(color = color) }
    }

    fun setMapDimPercent(value: Int) {
        val percent = value.coerceIn(0, MAX_MAP_DIM_PERCENT)
        prefs.edit().putInt(KEY_MAP_DIM_PERCENT, percent).apply()
        _mapDimPercent.value = percent
    }

    fun setCadenceSmoothingSec(value: Int) {
        prefs.edit().putInt(KEY_CADENCE_SMOOTHING_SEC, value).apply()
        _cadenceSmoothingSec.value = value
    }

    fun setSpeedSmoothingSec(value: Int) {
        prefs.edit().putInt(KEY_SPEED_SMOOTHING_SEC, value).apply()
        _speedSmoothingSec.value = value
    }

    fun setDemoUnlocked(value: Boolean) {
        prefs.edit().putBoolean(KEY_DEMO_UNLOCKED, value).apply()
        _demoUnlocked.value = value
    }

    fun setSensorPeriodMs(value: Long) {
        prefs.edit().putLong(KEY_SENSOR_PERIOD_MS, value).apply()
        _sensorPeriodMs.value = value
    }

    fun setMetronomeEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_METRONOME_ENABLED, value).apply()
        _metronomeEnabled.value = value
    }

    fun setMetronomeStepPercent(value: Int) {
        val step = sanitizeMetronomeStep(value)
        prefs.edit().putInt(KEY_METRONOME_STEP_PERCENT, step).apply()
        _metronomeStepPercent.value = step
    }

    fun setMetronomeClickMode(mode: com.example.pulse.workout.MetronomeClickMode) {
        prefs.edit().putString(KEY_METRONOME_CLICK_MODE, mode.name).apply()
        _metronomeClickMode.value = mode
    }

    fun setAutoPauseEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_PAUSE_ENABLED, value).apply()
        _autoPauseEnabled.value = value
    }

    fun setVoiceCountdownEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_VOICE_COUNTDOWN_ENABLED, value).apply()
        _voiceCountdownEnabled.value = value
    }

    fun setGpsQualityEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_GPS_QUALITY_ENABLED, value).apply()
        _gpsQualityEnabled.value = value
    }

    fun setGpsMaxAccuracyM(value: Int) {
        val accuracy = value.coerceIn(
            GpsQualityConfig.MIN_ACCURACY_M.toInt(),
            GpsQualityConfig.MAX_ACCURACY_M.toInt()
        )
        prefs.edit().putInt(KEY_GPS_MAX_ACCURACY_M, accuracy).apply()
        _gpsMaxAccuracyM.value = accuracy
    }

    fun setGpsLossTimeoutSec(value: Int) {
        val seconds = value.coerceIn(
            (GpsQualityConfig.MIN_LOSS_TIMEOUT_MS / 1000).toInt(),
            (GpsQualityConfig.MAX_LOSS_TIMEOUT_MS / 1000).toInt()
        )
        prefs.edit().putInt(KEY_GPS_LOSS_TIMEOUT_SEC, seconds).apply()
        _gpsLossTimeoutSec.value = seconds
    }

    fun setGpsTeleportProtection(value: Boolean) {
        prefs.edit().putBoolean(KEY_GPS_TELEPORT_PROTECTION, value).apply()
        _gpsTeleportProtection.value = value
    }

    fun setGpsJumpSpeedKmh(value: Int) {
        val speed = value.coerceIn(
            GpsQualityConfig.MIN_JUMP_SPEED_KMH.toInt(),
            GpsQualityConfig.MAX_JUMP_SPEED_KMH.toInt()
        )
        prefs.edit().putInt(KEY_GPS_JUMP_SPEED_KMH, speed).apply()
        _gpsJumpSpeedKmh.value = speed
    }

    fun setGpxExportHr(value: Boolean) {
        prefs.edit().putBoolean(KEY_GPX_EXPORT_HR, value).apply()
        _gpxExportHr.value = value
    }

    fun setGpxExportCadence(value: Boolean) {
        prefs.edit().putBoolean(KEY_GPX_EXPORT_CADENCE, value).apply()
        _gpxExportCadence.value = value
    }

    fun setGpxExportTemperature(value: Boolean) {
        prefs.edit().putBoolean(KEY_GPX_EXPORT_TEMPERATURE, value).apply()
        _gpxExportTemperature.value = value
    }

    fun setGpxExportAltitude(value: Boolean) {
        prefs.edit().putBoolean(KEY_GPX_EXPORT_ALTITUDE, value).apply()
        _gpxExportAltitude.value = value
    }

    fun setGpxExportSpeed(value: Boolean) {
        prefs.edit().putBoolean(KEY_GPX_EXPORT_SPEED, value).apply()
        _gpxExportSpeed.value = value
    }

    @SuppressLint("ApplySharedPref")
    fun rememberDevice(address: String, name: String) {
        // commit(): адрес переподключения не должен теряться при убийстве процесса сразу после записи.
        prefs.edit()
            .putString(KEY_DEVICE_ADDRESS, address)
            .putString(KEY_DEVICE_NAME, name)
            .commit()
    }

    @SuppressLint("ApplySharedPref")
    fun forgetDevice() {
        prefs.edit()
            .remove(KEY_DEVICE_ADDRESS)
            .remove(KEY_DEVICE_NAME)
            .commit()
    }

    init {
        // миграция: сохранённый шаг 8 % приводим к 5 % при загрузке
        if (prefs.getInt(KEY_METRONOME_STEP_PERCENT, DEFAULT_METRONOME_STEP_PERCENT) != _metronomeStepPercent.value) {
            prefs.edit().putInt(KEY_METRONOME_STEP_PERCENT, _metronomeStepPercent.value).apply()
        }
    }

    fun exportJson(): JSONObject {
        val kilometerConfig = _kilometerAnnouncementConfig.value
        val style = _trackStyle.value
        return JSONObject()
            .put(KEY_KEEP_SCREEN_ON, _keepScreenOn.value)
            .put(KEY_VOICE_ENABLED, _voiceEnabled.value)
            .put(KEY_VOICE_GUIDANCE_VOLUME_PERCENT, _voiceGuidanceVolumePercent.value)
            .put(KEY_VOICE_KILOMETER_VOLUME_PERCENT, _voiceKilometerVolumePercent.value)
            .put(KEY_VOICE_OTHER_VOLUME_PERCENT, _voiceOtherVolumePercent.value)
            .put(KEY_METRONOME_VOLUME_PERCENT, _metronomeVolumePercent.value)
            .put(KEY_DUCK_GUIDANCE, _duckGuidance.value)
            .put(KEY_DUCK_KILOMETER, _duckKilometer.value)
            .put(KEY_DUCK_START_FINISH, _duckStartFinish.value)
            .put(KEY_DUCK_INTERVAL, _duckInterval.value)
            .put(KEY_DUCK_COUNTDOWN, _duckCountdown.value)
            .put(KEY_DUCK_PAUSE, _duckPause.value)
            .put(KEY_DUCK_PRAISE, _duckPraise.value)
            .put(KEY_METRONOME_DUCK, _metronomeDuck.value)
            .put(KEY_VOICE_FASTER_WORD, _voiceFasterWord.value)
            .put(KEY_VOICE_SLOWER_WORD, _voiceSlowerWord.value)
            .put(KEY_VOICE_PRAISE_WORD, _voicePraiseWord.value)
            .put(KEY_VOICE_START_DELAY_SEC, _voiceStartDelaySec.value)
            .put(KEY_VOICE_REPEAT_SEC, _voiceRepeatSec.value)
            .put(KEY_VOICE_VALUE_DELAY_SEC, _voiceValueDelaySec.value)
            .put(KEY_VOICE_TARGET_DELAY_SEC, _voiceTargetDelaySec.value)
            .put(KEY_VOICE_OUT_OF_ZONE_SEC, _voiceOutOfZoneSec.value)
            .put(KEY_VOICE_RECOVERY_SEC, _voiceRecoverySec.value)
            .put(KEY_APP_LANGUAGE, _appLanguage.value)
            .put(KEY_VOICE_COUNTDOWN_ENABLED, _voiceCountdownEnabled.value)
            .put(KEY_GPS_QUALITY_ENABLED, _gpsQualityEnabled.value)
            .put(KEY_GPS_MAX_ACCURACY_M, _gpsMaxAccuracyM.value)
            .put(KEY_GPS_LOSS_TIMEOUT_SEC, _gpsLossTimeoutSec.value)
            .put(KEY_GPS_TELEPORT_PROTECTION, _gpsTeleportProtection.value)
            .put(KEY_GPS_JUMP_SPEED_KMH, _gpsJumpSpeedKmh.value)
            .put(KEY_GPX_EXPORT_HR, _gpxExportHr.value)
            .put(KEY_GPX_EXPORT_CADENCE, _gpxExportCadence.value)
            .put(KEY_GPX_EXPORT_TEMPERATURE, _gpxExportTemperature.value)
            .put(KEY_GPX_EXPORT_ALTITUDE, _gpxExportAltitude.value)
            .put(KEY_GPX_EXPORT_SPEED, _gpxExportSpeed.value)
            .put(KEY_KM_PACE_ENABLED, kilometerConfig.paceEnabled)
            .put(KEY_KM_HR_ENABLED, kilometerConfig.hrEnabled)
            .put(KEY_KM_DISTANCE_ENABLED, kilometerConfig.distanceEnabled)
            .put(KEY_KM_RECORDS_ENABLED, kilometerConfig.recordsEnabled)
            .put(KEY_SHOW_HR, _showHr.value)
            .put(KEY_SHOW_CADENCE, _showCadence.value)
            .put(KEY_SHOW_SPEED, _showSpeed.value)
            .put(KEY_SHOW_PACE, _showPace.value)
            .put(KEY_SHOW_GRAPHS, _showGraphs.value)
            .put(KEY_TRACK_WIDTH_PX, style.widthPx)
            .put(KEY_TRACK_TRANSPARENCY_PERCENT, style.transparencyPercent)
            .put(KEY_TRACK_COLOR, style.color)
            .put(KEY_MAP_DIM_PERCENT, _mapDimPercent.value)
            .put(KEY_CADENCE_SMOOTHING_SEC, _cadenceSmoothingSec.value)
            .put(KEY_SPEED_SMOOTHING_SEC, _speedSmoothingSec.value)
            .put(KEY_DEMO_UNLOCKED, _demoUnlocked.value)
            .put(KEY_SENSOR_PERIOD_MS, _sensorPeriodMs.value)
            .put(KEY_METRONOME_ENABLED, _metronomeEnabled.value)
            .put(KEY_METRONOME_STEP_PERCENT, _metronomeStepPercent.value)
            .put(KEY_METRONOME_CLICK_MODE, _metronomeClickMode.value.name)
            .put(KEY_AUTO_PAUSE_ENABLED, _autoPauseEnabled.value)
            .put(KEY_AGE, _age.value)
            .apply {
                _hrZonesManual.value?.let { put(KEY_HR_ZONES_MANUAL, it) }
                lastDeviceAddress?.let { put(KEY_DEVICE_ADDRESS, it) }
                lastDeviceName?.let { put(KEY_DEVICE_NAME, it) }
            }
    }

    fun validateJson(obj: JSONObject): Boolean = runCatching { validatedImport(obj) }.isSuccess

    private fun validatedImport(obj: JSONObject): JSONObject {
        val values = exportJson()
        for (key in values.keys().asSequence().toList()) {
            if (!obj.has(key)) continue
            val value = when (values.get(key)) {
                is Boolean -> obj.getBoolean(key)
                is Int -> obj.getInt(key)
                is Long -> obj.getLong(key)
                else -> obj.getString(key)
            }
            values.put(key, value)
        }
        values.remove(KEY_HR_ZONES_MANUAL)
        values.remove(KEY_DEVICE_ADDRESS)
        values.remove(KEY_DEVICE_NAME)
        if (obj.has(KEY_HR_ZONES_MANUAL)) {
            val rawZones = obj.getString(KEY_HR_ZONES_MANUAL)
            // Битые ручные зоны не импортируем: откат к зонам по возрасту безопаснее мусора.
            if (com.example.pulse.workout.HrZones.parseManual(rawZones) != null) {
                values.put(KEY_HR_ZONES_MANUAL, rawZones)
            }
        }
        if (obj.has(KEY_DEVICE_ADDRESS) && obj.has(KEY_DEVICE_NAME)) {
            val address = obj.getString(KEY_DEVICE_ADDRESS)
            // Адрес BLE-датчика — MAC-адрес; всё остальное из копии не принимаем.
            if (BLE_ADDRESS_REGEX.matches(address)) {
                values.put(KEY_DEVICE_ADDRESS, address)
                values.put(KEY_DEVICE_NAME, obj.getString(KEY_DEVICE_NAME).take(MAX_DEVICE_NAME_LENGTH))
            }
        }
        values.put(KEY_TRACK_WIDTH_PX, values.getInt(KEY_TRACK_WIDTH_PX).coerceIn(TrackStyle.MIN_WIDTH_PX, TrackStyle.MAX_WIDTH_PX))
        values.put(KEY_TRACK_TRANSPARENCY_PERCENT, values.getInt(KEY_TRACK_TRANSPARENCY_PERCENT).coerceIn(0, 100))
        values.put(KEY_TRACK_COLOR, values.getInt(KEY_TRACK_COLOR) or 0xFF000000.toInt())
        values.put(KEY_MAP_DIM_PERCENT, values.getInt(KEY_MAP_DIM_PERCENT).coerceIn(0, MAX_MAP_DIM_PERCENT))
        for (key in listOf(KEY_VOICE_GUIDANCE_VOLUME_PERCENT, KEY_VOICE_KILOMETER_VOLUME_PERCENT, KEY_VOICE_OTHER_VOLUME_PERCENT, KEY_METRONOME_VOLUME_PERCENT)) {
            values.put(key, values.getInt(key).coerceIn(0, 100))
        }
        // Значения из копии приводим к тем же дискретным опциям, что и UI:
        // период записи только 200/500/1000 мс, сглаживание только 0/10/20 с.
        fun nearestLong(value: Long, allowed: List<Long>): Long =
            allowed.minByOrNull { kotlin.math.abs(it - value) } ?: value
        fun nearestInt(value: Int, allowed: List<Int>): Int =
            allowed.minByOrNull { kotlin.math.abs(it - value) } ?: value
        values.put(
            KEY_SENSOR_PERIOD_MS,
            nearestLong(values.getLong(KEY_SENSOR_PERIOD_MS), listOf(200L, 500L, 1000L))
        )
        if (values.has(KEY_AGE)) {
            values.put(KEY_AGE, values.getInt(KEY_AGE).coerceIn(0, 120))
        }
        // Длинные строки из чужой копии обрезаем, а не тащим в SharedPreferences целиком.
        for (key in listOf(KEY_VOICE_FASTER_WORD, KEY_VOICE_SLOWER_WORD, KEY_VOICE_PRAISE_WORD)) {
            if (values.has(key)) {
                values.put(key, values.getString(key).take(MAX_IMPORT_STRING_LENGTH))
            }
        }
        values.put(
            KEY_GPS_MAX_ACCURACY_M,
            values.getInt(KEY_GPS_MAX_ACCURACY_M).coerceIn(
                GpsQualityConfig.MIN_ACCURACY_M.toInt(),
                GpsQualityConfig.MAX_ACCURACY_M.toInt()
            )
        )
        values.put(
            KEY_GPS_LOSS_TIMEOUT_SEC,
            values.getInt(KEY_GPS_LOSS_TIMEOUT_SEC).coerceIn(
                (GpsQualityConfig.MIN_LOSS_TIMEOUT_MS / 1000).toInt(),
                (GpsQualityConfig.MAX_LOSS_TIMEOUT_MS / 1000).toInt()
            )
        )
        values.put(
            KEY_GPS_JUMP_SPEED_KMH,
            values.getInt(KEY_GPS_JUMP_SPEED_KMH).coerceIn(
                GpsQualityConfig.MIN_JUMP_SPEED_KMH.toInt(),
                GpsQualityConfig.MAX_JUMP_SPEED_KMH.toInt()
            )
        )
        values.put(KEY_METRONOME_STEP_PERCENT, sanitizeMetronomeStep(values.getInt(KEY_METRONOME_STEP_PERCENT)))
        values.put(
            KEY_CADENCE_SMOOTHING_SEC,
            nearestInt(values.getInt(KEY_CADENCE_SMOOTHING_SEC), listOf(0, 10, 20))
        )
        values.put(
            KEY_SPEED_SMOOTHING_SEC,
            nearestInt(values.getInt(KEY_SPEED_SMOOTHING_SEC), listOf(0, 10, 20))
        )
        // Задержки голоса: UI допускает 0..3600 с, повтор подсказок — не чаще раза в 5 с.
        values.put(KEY_VOICE_START_DELAY_SEC, values.getInt(KEY_VOICE_START_DELAY_SEC).coerceIn(0, MAX_VOICE_DELAY_SEC))
        values.put(KEY_VOICE_REPEAT_SEC, values.getInt(KEY_VOICE_REPEAT_SEC).coerceIn(MIN_VOICE_REPEAT_SEC, MAX_VOICE_DELAY_SEC))
        values.put(KEY_VOICE_VALUE_DELAY_SEC, values.getInt(KEY_VOICE_VALUE_DELAY_SEC).coerceIn(0, MAX_VOICE_DELAY_SEC))
        values.put(KEY_VOICE_TARGET_DELAY_SEC, values.getInt(KEY_VOICE_TARGET_DELAY_SEC).coerceIn(0, MAX_VOICE_DELAY_SEC))
        values.put(KEY_VOICE_OUT_OF_ZONE_SEC, values.getInt(KEY_VOICE_OUT_OF_ZONE_SEC).coerceIn(0, MAX_VOICE_DELAY_SEC))
        values.put(KEY_VOICE_RECOVERY_SEC, values.getInt(KEY_VOICE_RECOVERY_SEC).coerceIn(0, MAX_VOICE_DELAY_SEC))
        if (values.has(KEY_APP_LANGUAGE) && !AppLanguage.isAllowed(values.getString(KEY_APP_LANGUAGE))) {
            values.put(KEY_APP_LANGUAGE, AppLanguage.SYSTEM)
        }
        return values
    }

    fun importJson(obj: JSONObject) {
        val values = validatedImport(obj)
        val previous = prefs.all
        val editor = prefs.edit()
        for (key in values.keys()) {
            when (val value = values.get(key)) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is String -> editor.putString(key, value)
            }
        }
        for (key in listOf(KEY_HR_ZONES_MANUAL, KEY_DEVICE_ADDRESS, KEY_DEVICE_NAME)) {
            if (!values.has(key)) editor.remove(key)
        }
        if (!editor.commit()) {
            val rollback = prefs.edit().clear()
            for ((key, value) in previous) {
                when (value) {
                    is Boolean -> rollback.putBoolean(key, value)
                    is Int -> rollback.putInt(key, value)
                    is Long -> rollback.putLong(key, value)
                    is Float -> rollback.putFloat(key, value)
                    is String -> rollback.putString(key, value)
                }
            }
            val error = java.io.IOException("Не удалось сохранить настройки")
            if (!rollback.commit()) error.addSuppressed(java.io.IOException("Не удалось сохранить исходные настройки"))
            throw error
        }
        _keepScreenOn.value = values.getBoolean(KEY_KEEP_SCREEN_ON)
        _voiceEnabled.value = values.getBoolean(KEY_VOICE_ENABLED)
        _voiceGuidanceVolumePercent.value = values.getInt(KEY_VOICE_GUIDANCE_VOLUME_PERCENT)
        _voiceKilometerVolumePercent.value = values.getInt(KEY_VOICE_KILOMETER_VOLUME_PERCENT)
        _voiceOtherVolumePercent.value = values.getInt(KEY_VOICE_OTHER_VOLUME_PERCENT)
        _metronomeVolumePercent.value = values.getInt(KEY_METRONOME_VOLUME_PERCENT)
        _duckGuidance.value = values.getBoolean(KEY_DUCK_GUIDANCE)
        _duckKilometer.value = values.getBoolean(KEY_DUCK_KILOMETER)
        _duckStartFinish.value = values.getBoolean(KEY_DUCK_START_FINISH)
        _duckInterval.value = values.getBoolean(KEY_DUCK_INTERVAL)
        _duckCountdown.value = values.getBoolean(KEY_DUCK_COUNTDOWN)
        _duckPause.value = values.getBoolean(KEY_DUCK_PAUSE)
        _duckPraise.value = values.getBoolean(KEY_DUCK_PRAISE)
        _metronomeDuck.value = values.getBoolean(KEY_METRONOME_DUCK)
        _voiceFasterWord.value = values.getString(KEY_VOICE_FASTER_WORD)
        _voiceSlowerWord.value = values.getString(KEY_VOICE_SLOWER_WORD)
        _voicePraiseWord.value = values.getString(KEY_VOICE_PRAISE_WORD)
        _voiceStartDelaySec.value = values.getInt(KEY_VOICE_START_DELAY_SEC)
        _voiceRepeatSec.value = values.getInt(KEY_VOICE_REPEAT_SEC)
        _voiceValueDelaySec.value = values.getInt(KEY_VOICE_VALUE_DELAY_SEC)
        _voiceTargetDelaySec.value = values.getInt(KEY_VOICE_TARGET_DELAY_SEC)
        _voiceOutOfZoneSec.value = values.getInt(KEY_VOICE_OUT_OF_ZONE_SEC)
        _voiceRecoverySec.value = values.getInt(KEY_VOICE_RECOVERY_SEC)
        _appLanguage.value = values.getString(KEY_APP_LANGUAGE)
        _voiceCountdownEnabled.value = values.getBoolean(KEY_VOICE_COUNTDOWN_ENABLED)
        _gpsQualityEnabled.value = values.getBoolean(KEY_GPS_QUALITY_ENABLED)
        _gpsMaxAccuracyM.value = values.getInt(KEY_GPS_MAX_ACCURACY_M)
        _gpsLossTimeoutSec.value = values.getInt(KEY_GPS_LOSS_TIMEOUT_SEC)
        _gpsTeleportProtection.value = values.getBoolean(KEY_GPS_TELEPORT_PROTECTION)
        _gpsJumpSpeedKmh.value = values.getInt(KEY_GPS_JUMP_SPEED_KMH)
        _gpxExportHr.value = values.getBoolean(KEY_GPX_EXPORT_HR)
        _gpxExportCadence.value = values.getBoolean(KEY_GPX_EXPORT_CADENCE)
        _gpxExportTemperature.value = values.getBoolean(KEY_GPX_EXPORT_TEMPERATURE)
        _gpxExportAltitude.value = values.getBoolean(KEY_GPX_EXPORT_ALTITUDE)
        _gpxExportSpeed.value = values.getBoolean(KEY_GPX_EXPORT_SPEED)
        _kilometerAnnouncementConfig.value = KilometerAnnouncementConfig(
            values.getBoolean(KEY_KM_PACE_ENABLED), values.getBoolean(KEY_KM_HR_ENABLED),
            values.getBoolean(KEY_KM_DISTANCE_ENABLED), values.getBoolean(KEY_KM_RECORDS_ENABLED)
        )
        _showHr.value = values.getBoolean(KEY_SHOW_HR)
        _showCadence.value = values.getBoolean(KEY_SHOW_CADENCE)
        _showSpeed.value = values.getBoolean(KEY_SHOW_SPEED)
        _showPace.value = values.getBoolean(KEY_SHOW_PACE)
        _showGraphs.value = values.getBoolean(KEY_SHOW_GRAPHS)
        _trackStyle.value = TrackStyle(values.getInt(KEY_TRACK_WIDTH_PX), values.getInt(KEY_TRACK_TRANSPARENCY_PERCENT), values.getInt(KEY_TRACK_COLOR))
        _mapDimPercent.value = values.getInt(KEY_MAP_DIM_PERCENT)
        _cadenceSmoothingSec.value = values.getInt(KEY_CADENCE_SMOOTHING_SEC)
        _speedSmoothingSec.value = values.getInt(KEY_SPEED_SMOOTHING_SEC)
        _demoUnlocked.value = values.getBoolean(KEY_DEMO_UNLOCKED)
        _sensorPeriodMs.value = values.getLong(KEY_SENSOR_PERIOD_MS)
        _metronomeEnabled.value = values.getBoolean(KEY_METRONOME_ENABLED)
        _metronomeStepPercent.value = sanitizeMetronomeStep(values.getInt(KEY_METRONOME_STEP_PERCENT))
        _metronomeClickMode.value = runCatching {
            com.example.pulse.workout.MetronomeClickMode.valueOf(values.getString(KEY_METRONOME_CLICK_MODE))
        }.getOrDefault(com.example.pulse.workout.MetronomeClickMode.STEP)
        _autoPauseEnabled.value = values.getBoolean(KEY_AUTO_PAUSE_ENABLED)
        _age.value = values.getInt(KEY_AGE)
        _hrZonesManual.value = if (values.has(KEY_HR_ZONES_MANUAL)) values.getString(KEY_HR_ZONES_MANUAL) else null
    }

    private companion object {
        const val DEFAULT_MAP_DIM_PERCENT = 35
        const val MAX_MAP_DIM_PERCENT = 90
        /** Пределы импорта из резервной копии — те же, что у полей в UI. */
        const val MAX_IMPORT_STRING_LENGTH = 200
        const val MAX_DEVICE_NAME_LENGTH = 128
        const val MAX_VOICE_DELAY_SEC = 3600
        const val MIN_VOICE_REPEAT_SEC = 5
        val BLE_ADDRESS_REGEX = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$")
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        const val KEY_VOICE_ENABLED = "voice_enabled"
        const val KEY_VOICE_GUIDANCE_VOLUME_PERCENT = "voice_guidance_volume_percent"
        const val KEY_VOICE_KILOMETER_VOLUME_PERCENT = "voice_kilometer_volume_percent"
        const val KEY_VOICE_OTHER_VOLUME_PERCENT = "voice_other_volume_percent"
        const val KEY_METRONOME_VOLUME_PERCENT = "metronome_volume_percent"
        const val KEY_DUCK_GUIDANCE = "duck_guidance"
        const val KEY_DUCK_KILOMETER = "duck_kilometer"
        const val KEY_DUCK_START_FINISH = "duck_start_finish"
        const val KEY_DUCK_INTERVAL = "duck_interval"
        const val KEY_DUCK_COUNTDOWN = "duck_countdown"
        const val KEY_DUCK_PAUSE = "duck_pause"
        const val KEY_DUCK_PRAISE = "duck_praise"
        const val KEY_METRONOME_DUCK = "metronome_duck"
        const val KEY_VOICE_FASTER_WORD = "voice_faster_word"
        const val KEY_VOICE_SLOWER_WORD = "voice_slower_word"
        const val KEY_VOICE_PRAISE_WORD = "voice_praise_word"
        const val KEY_VOICE_START_DELAY_SEC = "voice_start_delay_sec"
        const val KEY_VOICE_REPEAT_SEC = "voice_repeat_sec"
        const val KEY_VOICE_VALUE_DELAY_SEC = "voice_value_delay_sec"
        const val KEY_VOICE_TARGET_DELAY_SEC = "voice_target_delay_sec"
        const val KEY_VOICE_OUT_OF_ZONE_SEC = "voice_out_of_zone_sec"
        const val KEY_VOICE_RECOVERY_SEC = "voice_recovery_sec"
        const val KEY_APP_LANGUAGE = "app_language"
        const val KEY_SHOW_HR = "show_hr"
        const val KEY_SHOW_CADENCE = "show_cadence"
        const val KEY_SHOW_SPEED = "show_speed"
        const val KEY_SHOW_PACE = "show_pace"
        const val KEY_SHOW_GRAPHS = "show_graphs"
        const val KEY_TRACK_WIDTH_PX = "track_width_px"
        const val KEY_TRACK_TRANSPARENCY_PERCENT = "track_transparency_percent"
        const val KEY_TRACK_COLOR = "track_color"
        const val KEY_MAP_DIM_PERCENT = "map_dim_percent"
        const val KEY_CADENCE_SMOOTHING_SEC = "cadence_smoothing_sec"
        const val KEY_SPEED_SMOOTHING_SEC = "speed_smoothing_sec"
        const val KEY_DEMO_UNLOCKED = "demo_unlocked"
        const val KEY_SENSOR_PERIOD_MS = "sensor_period_ms"
        const val KEY_METRONOME_ENABLED = "metronome_enabled"
        const val KEY_METRONOME_STEP_PERCENT = "metronome_step_percent"
        const val KEY_METRONOME_CLICK_MODE = "metronome_click_mode"
        const val KEY_AUTO_PAUSE_ENABLED = "auto_pause_enabled"
        const val KEY_VOICE_COUNTDOWN_ENABLED = "voice_countdown_enabled"
        const val KEY_GPS_QUALITY_ENABLED = "gps_quality_enabled"
        const val KEY_GPS_MAX_ACCURACY_M = "gps_max_accuracy_m"
        const val KEY_GPS_LOSS_TIMEOUT_SEC = "gps_loss_timeout_sec"
        const val KEY_GPS_TELEPORT_PROTECTION = "gps_teleport_protection"
        const val KEY_GPS_JUMP_SPEED_KMH = "gps_jump_speed_kmh"
        const val KEY_GPX_EXPORT_HR = "gpx_export_hr"
        const val KEY_GPX_EXPORT_CADENCE = "gpx_export_cadence"
        const val KEY_GPX_EXPORT_TEMPERATURE = "gpx_export_temperature"
        const val KEY_GPX_EXPORT_ALTITUDE = "gpx_export_altitude"
        const val KEY_GPX_EXPORT_SPEED = "gpx_export_speed"
        const val KEY_KM_PACE_ENABLED = "km_pace_enabled"
        const val KEY_KM_HR_ENABLED = "km_hr_enabled"
        const val KEY_KM_DISTANCE_ENABLED = "km_distance_enabled"
        const val KEY_KM_RECORDS_ENABLED = "km_records_enabled"
        const val KEY_DEVICE_ADDRESS = "device_address"
        const val KEY_DEVICE_NAME = "device_name"
        const val KEY_AGE = "age"
        const val KEY_HR_ZONES_MANUAL = "hr_zones_manual"

        const val DEFAULT_METRONOME_STEP_PERCENT = 5
        val METRONOME_STEP_OPTIONS = listOf(2, 3, 4, 5)

        /** Шаг метронома 2–5 %; старые сохранённые 8 % приводим к 5 %. */
        fun sanitizeMetronomeStep(value: Int): Int = when (value) {
            in METRONOME_STEP_OPTIONS -> value
            else -> DEFAULT_METRONOME_STEP_PERCENT
        }
    }
}

data class TrackStyle(
    val widthPx: Int = 8,
    val transparencyPercent: Int = 0,
    val color: Int = 0xFFE5484D.toInt()
) {
    val lineColorArgb: Int
        get() = (((100 - transparencyPercent) * 255f / 100).roundToInt() shl 24) or (color and 0x00FFFFFF)

    companion object {
        const val MIN_WIDTH_PX = 1
        const val MAX_WIDTH_PX = 20
    }
}
