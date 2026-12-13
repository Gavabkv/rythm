package com.example.pulse.ui

import androidx.compose.ui.res.stringResource
import com.example.pulse.R

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pulse.PulseViewModel
import com.example.pulse.WorkoutsViewModel
import com.example.pulse.backup.BackupScope
import com.example.pulse.ble.ConnectionState
import com.example.pulse.ble.HrDevice
import com.example.pulse.settings.TrackStyle
import com.example.pulse.voice.TtsStatus
import com.example.pulse.workout.HrZones
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val DEMO_TAPS_REQUIRED = 10
private const val DEMO_TAP_GAP_MS = 1000L

internal enum class SettingsPage(val titleRes: Int, val descriptionRes: Int, val parent: SettingsPage?) {
    ROOT(R.string.settings_page_root_title, R.string.settings_page_root_desc, null),
    SENSORS(R.string.settings_page_sensors_title, R.string.settings_page_sensors_desc, ROOT),
    HEART_RATE_SENSOR(R.string.settings_page_heart_rate_sensor_title, R.string.settings_page_heart_rate_sensor_desc, SENSORS),
    MEASUREMENTS(R.string.settings_page_measurements_title, R.string.settings_page_measurements_desc, SENSORS),
    GPS(R.string.settings_page_gps_title, R.string.settings_page_gps_desc, SENSORS),
    VOICE(R.string.settings_page_voice_title, R.string.settings_page_voice_desc, ROOT),
    VOICE_WORDS(R.string.settings_page_voice_words_title, R.string.settings_page_voice_words_desc, VOICE),
    VOICE_TIMING(R.string.settings_page_voice_timing_title, R.string.settings_page_voice_timing_desc, VOICE),
    VOICE_KILOMETERS(R.string.settings_page_voice_kilometers_title, R.string.settings_page_voice_kilometers_desc, VOICE),
    VOLUME(R.string.settings_page_volume_title, R.string.settings_page_volume_desc, VOICE),
    HR_ZONES(R.string.settings_page_hr_zones_title, R.string.settings_page_hr_zones_desc, ROOT),
    TRAINING(R.string.settings_page_training_title, R.string.settings_page_training_desc, ROOT),
    METRONOME(R.string.settings_page_metronome_title, R.string.settings_page_metronome_desc, TRAINING),
    DISPLAY(R.string.settings_page_display_title, R.string.settings_page_display_desc, ROOT),
    TRACK(R.string.settings_page_track_title, R.string.settings_page_track_desc, DISPLAY),
    MAP(R.string.settings_page_map_title, R.string.settings_page_map_desc, DISPLAY),
    LANGUAGE(R.string.settings_page_language_title, R.string.settings_page_language_desc, ROOT),
    ABOUT(R.string.settings_page_about_title, R.string.settings_page_about_desc, ROOT),
    BACKUP(R.string.settings_page_backup_title, R.string.settings_page_backup_desc, ABOUT);

    val children: List<SettingsPage>
        get() = entries.filter { it.parent == this }
}

@Composable
fun SettingsScreen(
    viewModel: PulseViewModel,
    workoutsViewModel: WorkoutsViewModel,
    onRestored: () -> Unit
) {
    var page by rememberSaveable { mutableStateOf(SettingsPage.ROOT) }
    val pageStates = rememberSaveableStateHolder()
    val focusManager = LocalFocusManager.current
    fun navigate(destination: SettingsPage) {
        focusManager.clearFocus()
        page = destination
    }
    BackHandler(enabled = page.parent != null) {
        page.parent?.let { navigate(it) }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            page.parent?.let { parent ->
                IconButton(onClick = { navigate(parent) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(parent.titleRes))
                }
                Spacer(Modifier.width(4.dp))
            }
            Column(Modifier.weight(1f)) {
                page.parent?.let { parent ->
                    Text(stringResource(parent.titleRes), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(stringResource(page.titleRes), style = MaterialTheme.typography.headlineSmall)
            }
        }
        pageStates.SaveableStateProvider(page.name) {
            Column(
                Modifier.weight(1f).fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            ) {
                Text(
                    stringResource(page.descriptionRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                val childrenFirst = page == SettingsPage.TRAINING ||
                    page == SettingsPage.DISPLAY || page == SettingsPage.ABOUT
                if (childrenFirst) {
                    page.children.forEach { child ->
                        SettingsCategoryCard(child, onClick = { navigate(child) })
                    }
                }
                when (page) {
                    SettingsPage.ROOT, SettingsPage.SENSORS -> Unit
                    SettingsPage.VOICE -> VoiceSettings(viewModel, workoutsViewModel)
                    SettingsPage.VOICE_WORDS -> VoiceWordsSettings(viewModel)
                    SettingsPage.VOICE_TIMING -> VoiceTimingSettings(viewModel)
                    SettingsPage.VOICE_KILOMETERS -> KilometerVoiceSettings(viewModel)
                    SettingsPage.VOLUME -> VolumeSettings(viewModel)
                    SettingsPage.METRONOME -> MetronomeSettings(viewModel)
                    SettingsPage.TRAINING -> TrainingSettings(viewModel)
                    SettingsPage.HEART_RATE_SENSOR -> HeartRateSensorSettings(viewModel)
                    SettingsPage.MEASUREMENTS -> MeasurementSettings(viewModel)
                    SettingsPage.GPS -> GpsSettings(viewModel)
                    SettingsPage.HR_ZONES -> HrZonesSection(viewModel)
                    SettingsPage.DISPLAY -> DisplaySettings(viewModel)
                    SettingsPage.TRACK -> TrackSettings(viewModel)
                    SettingsPage.MAP -> MapSettings(viewModel)
                    SettingsPage.LANGUAGE -> LanguageSettings(viewModel)
                    SettingsPage.BACKUP -> BackupSettings(viewModel, workoutsViewModel, onRestored)
                    SettingsPage.ABOUT -> {
                        AboutSettings(viewModel)
                        BackgroundWorkSettings()
                    }
                }
                if (!childrenFirst) {
                    page.children.forEach { child ->
                        SettingsCategoryCard(child, onClick = { navigate(child) })
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SettingsCategoryCard(page: SettingsPage, onClick: () -> Unit) {
    val icon = when (page) {
        SettingsPage.ROOT -> Icons.Filled.Settings
        SettingsPage.VOICE -> Icons.AutoMirrored.Filled.VolumeUp
        SettingsPage.VOICE_WORDS -> Icons.Filled.FormatQuote
        SettingsPage.VOICE_TIMING -> Icons.Filled.Timer
        SettingsPage.VOICE_KILOMETERS -> Icons.Filled.Route
        SettingsPage.VOLUME -> Icons.AutoMirrored.Filled.VolumeUp
        SettingsPage.METRONOME -> Icons.Filled.MusicNote
        SettingsPage.TRAINING -> Icons.AutoMirrored.Filled.DirectionsRun
        SettingsPage.SENSORS -> Icons.Filled.Tune
        SettingsPage.HEART_RATE_SENSOR -> Icons.Filled.Bluetooth
        SettingsPage.MEASUREMENTS -> Icons.Filled.Speed
        SettingsPage.GPS -> Icons.Filled.LocationOn
        SettingsPage.HR_ZONES -> Icons.Filled.Favorite
        SettingsPage.DISPLAY -> Icons.Filled.PhoneAndroid
        SettingsPage.TRACK -> Icons.Filled.Route
        SettingsPage.MAP -> Icons.Filled.Map
        SettingsPage.BACKUP -> Icons.Filled.Backup
        SettingsPage.LANGUAGE -> Icons.Filled.Language
        SettingsPage.ABOUT -> Icons.Filled.Info
    }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(page.titleRes), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(page.descriptionRes), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Filled.ChevronRight, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HeartRateSensorSettings(viewModel: PulseViewModel) {
    val context = LocalContext.current
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val scanning by viewModel.scanning.collectAsStateWithLifecycle()
    val connection by viewModel.connection.collectAsStateWithLifecycle()
    val corePermissions = remember { corePermissions() }
    val allPermissions = remember {
        if (Build.VERSION.SDK_INT >= 33) corePermissions + Manifest.permission.POST_NOTIFICATIONS
        else corePermissions
    }
    fun checkGranted() = corePermissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
    var granted by remember { mutableStateOf(checkGranted()) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        granted = checkGranted()
        viewModel.tryAutoConnect()
    }
    val bluetoothManager = remember {
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    }
    val locationManager = remember {
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }
    fun bluetoothEnabled() = runCatching { bluetoothManager.adapter?.isEnabled == true }.getOrDefault(false)
    var btEnabled by remember { mutableStateOf(bluetoothEnabled()) }
    var locationEnabled by remember { mutableStateOf(LocationManagerCompat.isLocationEnabled(locationManager)) }
    val enableBtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        btEnabled = bluetoothEnabled()
        viewModel.tryAutoConnect()
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = checkGranted()
                btEnabled = bluetoothEnabled()
                locationEnabled = LocationManagerCompat.isLocationEnabled(locationManager)
                viewModel.tryAutoConnect()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    when (val state = connection) {
        is ConnectionState.Connected -> {
            InfoCard("Подключён: ${state.deviceName}")
            OutlinedButton(onClick = viewModel::disconnect, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ui_otklyuchitsya))
            }
            Spacer(Modifier.height(8.dp))
        }
        is ConnectionState.Connecting -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text("Подключение к ${state.deviceName}…")
            }
            Spacer(Modifier.height(8.dp))
        }
        is ConnectionState.Failed -> InfoCard(state.message, isError = true)
        ConnectionState.Disconnected -> {
            val remembered = viewModel.settings.lastDeviceAddress
            if (remembered != null) {
                InfoCard(
                    "Запомнен датчик «${viewModel.settings.lastDeviceName ?: remembered}». " +
                        "Приложение подключается к нему автоматически."
                )
            }
        }
    }
    if (connection !is ConnectionState.Connected) {
        when {
            !granted -> {
                InfoCard("Для поиска датчиков и GPS нужны разрешения Bluetooth и геолокации. Уведомления — только для фонового режима тренировки.")
                Button(onClick = { permissionLauncher.launch(allPermissions) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ui_razreshit))
                }
            }
            bluetoothManager.adapter == null -> InfoCard("Bluetooth не поддерживается на этом устройстве. Доступен демо-режим.")
            !btEnabled -> {
                InfoCard("Bluetooth выключен.")
                Button(
                    onClick = { enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.ui_vklyuchit_bluetooth)) }
            }
            !locationEnabled -> {
                InfoCard("Для поиска BLE-устройств и работы GPS нужно включить геолокацию.")
                Button(
                    onClick = { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.ui_vklyuchit_geolokatsiyu)) }
            }
            else -> {
                Button(
                    onClick = { if (scanning) viewModel.stopScan() else viewModel.startScan() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (scanning) "Остановить поиск" else "Искать датчики") }
                Spacer(Modifier.height(8.dp))
                if (scanning) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.ui_ishchem_ustroystva_s_profilem_heart_rate), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                devices.forEach { device ->
                    DeviceCard(device = device, onClick = { viewModel.connect(device.address) })
                }
                if (!scanning && devices.isEmpty()) {
                    Text(
                        "Датчики не найдены. Включите датчик и переведите его в режим сопряжения, затем повторите поиск.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun MeasurementSettings(viewModel: PulseViewModel) {
    val sensorPeriodMs by viewModel.settings.sensorPeriodMs.collectAsStateWithLifecycle()
    val cadenceSmoothingSec by viewModel.settings.cadenceSmoothingSec.collectAsStateWithLifecycle()
    val speedSmoothingSec by viewModel.settings.speedSmoothingSec.collectAsStateWithLifecycle()
    ChipSetting(
        title = "Частота обновления датчиков",
        description = "Как часто обновляются показатели; это же значение используется при записи тренировок",
        options = listOf(1000L to "1 Гц", 500L to "2 Гц", 200L to "5 Гц"),
        selected = sensorPeriodMs,
        onSelect = viewModel.settings::setSensorPeriodMs
    )
    ChipSetting(
        title = "Сглаживание каденса",
        description = "Мгновенное значение или среднее за последние 10–20 секунд",
        options = listOf(0 to "Мгновенный", 10 to "10 с", 20 to "20 с"),
        selected = cadenceSmoothingSec,
        onSelect = viewModel.settings::setCadenceSmoothingSec
    )
    ChipSetting(
        title = "Сглаживание скорости и темпа",
        description = "Темп считается из сглаженной скорости, поэтому выбросы GPS не дёргают подсказки и метроном",
        options = listOf(0 to "Мгновенный", 10 to "10 с", 20 to "20 с"),
        selected = speedSmoothingSec,
        onSelect = viewModel.settings::setSpeedSmoothingSec
    )
}

@Composable
private fun GpsSettings(viewModel: PulseViewModel) {
    val enabled by viewModel.settings.gpsQualityEnabled.collectAsStateWithLifecycle()
    val accuracy by viewModel.settings.gpsMaxAccuracyM.collectAsStateWithLifecycle()
    val lossTimeout by viewModel.settings.gpsLossTimeoutSec.collectAsStateWithLifecycle()
    val teleportProtection by viewModel.settings.gpsTeleportProtection.collectAsStateWithLifecycle()
    val jumpSpeed by viewModel.settings.gpsJumpSpeedKmh.collectAsStateWithLifecycle()
    SettingSwitch(
        title = "Контроль качества GPS",
        description = "Не записывать координаты, скорость и путь по неточным или недостоверным точкам",
        checked = enabled,
        onCheckedChange = viewModel.settings::setGpsQualityEnabled
    )
    if (enabled) {
        ChipSetting(
            title = "Точность для записи",
            description = "Точки с погрешностью хуже выбранного радиуса игнорируются. " +
                "Пока точных точек нет, путь и скорость не записываются",
            options = listOf(15 to "15 м", 25 to "25 м", 40 to "40 м"),
            selected = accuracy,
            onSelect = viewModel.settings::setGpsMaxAccuracyM
        )
        ChipSetting(
            title = "Потеря сигнала",
            description = "Если точных точек нет дольше этого времени, первая точка после перерыва " +
                "начинает новый участок: неизвестное расстояние в путь не попадёт",
            options = listOf(10 to "10 с", 15 to "15 с", 30 to "30 с"),
            selected = lossTimeout,
            onSelect = viewModel.settings::setGpsLossTimeoutSec
        )
        SettingSwitch(
            title = "Защита от подмены координат",
            description = "Отбрасывать скачки, до которых невозможно добраться с текущей скоростью. " +
                "Запись возобновится, когда GPS вернётся к нормальному месту",
            checked = teleportProtection,
            onCheckedChange = viewModel.settings::setGpsTeleportProtection
        )
        if (teleportProtection) {
            ChipSetting(
                title = "Допустимый скачок",
                description = "Скачок считается подменой, если его скорость выше запаса, " +
                    "но не ниже этого предела. Обычная средняя скорость тоже учитывается",
                options = listOf(30 to "30 км/ч", 50 to "50 км/ч", 80 to "80 км/ч"),
                selected = jumpSpeed,
                onSelect = viewModel.settings::setGpsJumpSpeedKmh
            )
        }
        InfoCard(
            "При потере сигнала пульс, каденс и время продолжают записываться, " +
                "а путь и скорость — нет. Разрыв не соединяется с новым участком."
        )
    } else {
        InfoCard(
            "Все точки GPS записываются как есть. На старте возможен завышенный темп, " +
                "а при глушении сигнала в путь попадёт скачок координат.",
            isError = true
        )
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun VoiceSettings(viewModel: PulseViewModel, workoutsViewModel: WorkoutsViewModel) {
    val context = LocalContext.current
    val enabled by viewModel.settings.voiceEnabled.collectAsStateWithLifecycle()
    val countdownEnabled by viewModel.settings.voiceCountdownEnabled.collectAsStateWithLifecycle()
    val ttsStatus by workoutsViewModel.ttsStatus.collectAsStateWithLifecycle()
    SettingSwitch(
        title = "Голосовой помощник",
        description = "Google TTS: анонсы интервалов и подсказки, когда вы вне цели интервала",
        checked = enabled,
        onCheckedChange = viewModel.settings::setVoiceEnabled
    )
    if (ttsStatus == TtsStatus.MISSING_RU_DATA) {
        InfoCard("Для голосовых подсказок не установлены русские голосовые данные синтезатора речи.", isError = true)
        Button(
            onClick = {
                try {
                    context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(context, "Откройте настройки TTS и установите русский язык", Toast.LENGTH_LONG).show()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.ui_ustanovit_golosovye_dannye)) }
    } else if (ttsStatus == TtsStatus.FAILED) {
        InfoCard("Не удалось инициализировать синтезатор речи. Голосовые подсказки недоступны.", isError = true)
    }
    SettingSwitch(
        title = "Оповещать о конце интервала",
        description = "Голосом за 1 час, 30, 10, 5, 2 минуты, 1 минуту и 30 секунд до конца интервала с таймером",
        checked = countdownEnabled,
        onCheckedChange = viewModel.settings::setVoiceCountdownEnabled
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun VolumeSettings(viewModel: PulseViewModel) {
    val guidance by viewModel.settings.voiceGuidanceVolumePercent.collectAsStateWithLifecycle()
    val kilometer by viewModel.settings.voiceKilometerVolumePercent.collectAsStateWithLifecycle()
    val other by viewModel.settings.voiceOtherVolumePercent.collectAsStateWithLifecycle()
    val metronome by viewModel.settings.metronomeVolumePercent.collectAsStateWithLifecycle()
    Text(
        "0% — без звука, 100% — полный уровень. Итоговая громкость также зависит от системной громкости телефона.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(16.dp))
    VolumeSlider(
        title = "Быстрее / медленнее",
        description = "Подсказки вне цели, включая текущее значение и границу цели",
        value = guidance,
        onChange = viewModel.settings::setVoiceGuidanceVolumePercent
    )
    VolumeSlider(
        title = "Километры и рекорды",
        description = "Расстояние, средний темп, пульс за километр и сообщения о лучших результатах",
        value = kilometer,
        onChange = viewModel.settings::setVoiceKilometerVolumePercent
    )
    VolumeSlider(
        title = "Остальные сообщения помощника",
        description = "Начало и конец тренировки, интервалы, отсчёт, пауза и похвала за удержание цели",
        value = other,
        onChange = viewModel.settings::setVoiceOtherVolumePercent
    )
    VolumeSlider(
        title = "Метроном",
        description = "Громкость ритма шагов",
        value = metronome,
        onChange = viewModel.settings::setMetronomeVolumePercent
    )

    // Подписки поднимаем наверх один раз, а не инлайн в каждом свитче.
    val duckGuidance by viewModel.settings.duckGuidance.collectAsStateWithLifecycle()
    val duckKilometer by viewModel.settings.duckKilometer.collectAsStateWithLifecycle()
    val duckStartFinish by viewModel.settings.duckStartFinish.collectAsStateWithLifecycle()
    val duckInterval by viewModel.settings.duckInterval.collectAsStateWithLifecycle()
    val duckCountdown by viewModel.settings.duckCountdown.collectAsStateWithLifecycle()
    val duckPause by viewModel.settings.duckPause.collectAsStateWithLifecycle()
    val duckPraise by viewModel.settings.duckPraise.collectAsStateWithLifecycle()
    Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.ui_priglushenie_drugoy_muzyki), style = MaterialTheme.typography.titleSmall)
    Text(
        "Что заглушать, пока звучит этот тип сообщений (аудиофокус). По умолчанию включено; на время речи метроном всегда приглушается.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    SettingSwitch(
        title = "Быстрее / медленнее",
        description = "Подсказки по цели заглушают остальные звуки",
        checked = duckGuidance,
        onCheckedChange = viewModel.settings::setDuckGuidance
    )
    SettingSwitch(
        title = "Результаты на каждом километре",
        description = "Километровые сообщения заглушают остальные звуки",
        checked = duckKilometer,
        onCheckedChange = viewModel.settings::setDuckKilometer
    )
    SettingSwitch(
        title = "Старт / финиш",
        description = "Начало и конец тренировки заглушают остальные звуки",
        checked = duckStartFinish,
        onCheckedChange = viewModel.settings::setDuckStartFinish
    )
    SettingSwitch(
        title = "Интервалы",
        description = "Объявление начала интервала заглушает остальные звуки",
        checked = duckInterval,
        onCheckedChange = viewModel.settings::setDuckInterval
    )
    SettingSwitch(
        title = "Отсчёт",
        description = "Обратный отсчёт до конца интервала заглушает остальные звуки",
        checked = duckCountdown,
        onCheckedChange = viewModel.settings::setDuckCountdown
    )
    SettingSwitch(
        title = "Пауза",
        description = "Сообщения о паузе и продолжении заглушают остальные звуки",
        checked = duckPause,
        onCheckedChange = viewModel.settings::setDuckPause
    )
    SettingSwitch(
        title = "Похвала",
        description = "Похвала за удержание цели и рекорды заглушают остальные звуки",
        checked = duckPraise,
        onCheckedChange = viewModel.settings::setDuckPraise
    )
}

@Composable
private fun VolumeSlider(title: String, description: String, value: Int, onChange: (Int) -> Unit) {
    // Во время драга двигаем только локальное значение: запись в настройки — на отпускании,
    // иначе каждое событие слайдера пишет SharedPreferences и эмитит Flow.
    var local by remember(value) { mutableStateOf(value.toFloat()) }
    Text("$title: ${local.roundToInt()}%", style = MaterialTheme.typography.titleSmall)
    Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Slider(
        value = local,
        onValueChange = { local = it },
        onValueChangeFinished = { onChange(local.roundToInt()) },
        valueRange = 0f..100f,
        steps = 99,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Громкость: $title" }
    )
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun VoiceWordsSettings(viewModel: PulseViewModel) {
    val faster by viewModel.settings.voiceFasterWord.collectAsStateWithLifecycle()
    val slower by viewModel.settings.voiceSlowerWord.collectAsStateWithLifecycle()
    val praise by viewModel.settings.voicePraiseWord.collectAsStateWithLifecycle()
    Text(stringResource(R.string.ui_slova_podskazok), style = MaterialTheme.typography.titleSmall)
    Text(
        "Что произносить, когда нужно бежать быстрее или медленнее. Можно несколько слов через запятую — помощник каждый раз выбирает случайное",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = faster,
        onValueChange = viewModel.settings::setVoiceFasterWord,
        label = { Text(stringResource(R.string.ui_bystree)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = slower,
        onValueChange = viewModel.settings::setVoiceSlowerWord,
        label = { Text(stringResource(R.string.ui_medlennee)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(12.dp))
    Text(stringResource(R.string.ui_slovo_pohvaly), style = MaterialTheme.typography.titleSmall)
    Text(
        "Что говорить, когда вы долго держитесь в цели интервала. Можно несколько обращений через запятую — помощник каждый раз выбирает случайное",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = praise,
        onValueChange = viewModel.settings::setVoicePraiseWord,
        label = { Text(stringResource(R.string.ui_pohvala)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun VoiceTimingSettings(viewModel: PulseViewModel) {
    val startDelay by viewModel.settings.voiceStartDelaySec.collectAsStateWithLifecycle()
    val repeatDelay by viewModel.settings.voiceRepeatSec.collectAsStateWithLifecycle()
    val valueDelay by viewModel.settings.voiceValueDelaySec.collectAsStateWithLifecycle()
    val targetDelay by viewModel.settings.voiceTargetDelaySec.collectAsStateWithLifecycle()
    val outOfZone by viewModel.settings.voiceOutOfZoneSec.collectAsStateWithLifecycle()
    val recovery by viewModel.settings.voiceRecoverySec.collectAsStateWithLifecycle()
    SecondsSetting(
        title = "Первая подсказка через, с",
        description = "Сколько секунд вне цели должно пройти, чтобы помощник начал говорить",
        value = startDelay,
        onChange = viewModel.settings::setVoiceStartDelaySec
    )
    SecondsSetting(
        title = "Повторять каждые, с",
        description = "Интервал между подсказками, пока вы вне цели (не меньше 5 с)",
        value = repeatDelay,
        onChange = viewModel.settings::setVoiceRepeatSec,
        minValue = 5
    )
    SecondsSetting(
        title = "Текущее значение через, с",
        description = "После этого времени к слову добавляется текущий пульс, темп или скорость — просто цифры, без единиц",
        value = valueDelay,
        onChange = viewModel.settings::setVoiceValueDelaySec
    )
    SecondsSetting(
        title = "Граница цели через, с",
        description = "После этого времени произносится текущее значение и ближайшая граница цели, к которой нужно стремиться",
        value = targetDelay,
        onChange = viewModel.settings::setVoiceTargetDelaySec
    )
    SecondsSetting(
        title = "Вне цели дольше, с",
        description = "Сколько секунд подряд можно быть вне цели, чтобы потом услышать возврат в норму (0 — сразу)",
        value = outOfZone,
        onChange = viewModel.settings::setVoiceOutOfZoneSec
    )
    SecondsSetting(
        title = "В норме для объявления, с",
        description = "Сколько секунд нужно продержаться в целевой зоне после долгого отклонения, чтобы услышать текущее значение (0 — сразу)",
        value = recovery,
        onChange = viewModel.settings::setVoiceRecoverySec
    )
}

@Composable
private fun KilometerVoiceSettings(viewModel: PulseViewModel) {
    val config by viewModel.settings.kilometerAnnouncementConfig.collectAsStateWithLifecycle()
    SettingSwitch(
        title = "Общее расстояние",
        description = "Объявлять пройденное расстояние по завершении каждого полного километра",
        checked = config.distanceEnabled,
        onCheckedChange = viewModel.settings::setKmDistanceEnabled
    )
    SettingSwitch(
        title = "Средний темп за километр",
        description = "Объявлять средний темп последнего полного километра",
        checked = config.paceEnabled,
        onCheckedChange = viewModel.settings::setKmPaceEnabled
    )
    SettingSwitch(
        title = "Средний пульс за километр",
        description = "Объявлять средний пульс последнего полного километра, если есть данные датчика",
        checked = config.hrEnabled,
        onCheckedChange = viewModel.settings::setKmHrEnabled
    )
    SettingSwitch(
        title = "Отмечать лучшие результаты",
        description = "Добавлять похвалу, если темп быстрее или пульс ниже, чем на всех предыдущих полных километрах. Сравниваются только включённые выше показатели",
        checked = config.recordsEnabled,
        onCheckedChange = viewModel.settings::setKmRecordsEnabled
    )
    if (config.recordsEnabled) {
        InfoCard("На первом километре озвучиваются выбранные показатели без сообщения о рекорде. Сравнение начинается со второго полного километра. Если в предыдущих километрах нет данных показателя, рекорд для него не объявляется.")
    }
}

@Composable
private fun MetronomeSettings(viewModel: PulseViewModel) {
    val enabled by viewModel.settings.metronomeEnabled.collectAsStateWithLifecycle()
    val stepPercent by viewModel.settings.metronomeStepPercent.collectAsStateWithLifecycle()
    val clickMode by viewModel.settings.metronomeClickMode.collectAsStateWithLifecycle()
    SettingSwitch(
        title = "Метроном каденса",
        description = "Для всех целей — пульса, темпа и скорости: включается, если показатель вне цели больше минуты подряд, выключается после минуты подряд внутри цели. При пульсе ниже цели повышает каденс, выше — снижает; между коррекциями в одну сторону выдерживает 30 секунд",
        checked = enabled,
        onCheckedChange = viewModel.settings::setMetronomeEnabled
    )
    val metronomeDuck by viewModel.settings.metronomeDuck.collectAsStateWithLifecycle()
    SettingSwitch(
        title = "Приглушать фоновую музыку во время щелчков",
        description = "Щелчки заглушают чужую музыку через аудиофокус. По умолчанию выключено — щелчки просто подмешиваются; на время речи помощника щелчки всегда приглушаются и возвращаются после",
        checked = metronomeDuck,
        onCheckedChange = viewModel.settings::setMetronomeDuck
    )
    Spacer(Modifier.height(8.dp))
    ChipSetting(
        title = "Максимальный шаг изменения",
        description = "Насколько целевой каденс может отличаться от текущего — чтобы бежать ровно, без рывков",
        options = listOf(2 to "2%", 3 to "3%", 4 to "4%", 5 to "5%"),
        selected = stepPercent,
        onSelect = viewModel.settings::setMetronomeStepPercent
    )
    Spacer(Modifier.height(8.dp))
    ChipSetting(
        title = "Щелчок на каждый шаг / каждую ногу",
        description = "«шаг» — один щелчок на шаг; «пара шагов» — вдвое реже, каждый раз на одну и ту же ногу; «два тембра» — щелчок на каждый шаг, левая и правая нога звучат по-разному",
        options = listOf(
            com.example.pulse.workout.MetronomeClickMode.STEP to "шаг",
            com.example.pulse.workout.MetronomeClickMode.PAIR to "пара шагов",
            com.example.pulse.workout.MetronomeClickMode.TWO_TONES to "два тембра"
        ),
        selected = clickMode,
        onSelect = viewModel.settings::setMetronomeClickMode
    )
}

@Composable
private fun TrainingSettings(viewModel: PulseViewModel) {
    val autoPause by viewModel.settings.autoPauseEnabled.collectAsStateWithLifecycle()
    SettingSwitch(
        title = "Автопауза",
        description = "Тренировка сама приостанавливается, когда вы стоите, и продолжается, когда вы снова двигаетесь",
        checked = autoPause,
        onCheckedChange = viewModel.settings::setAutoPauseEnabled
    )
}

@Composable
private fun LanguageSettings(viewModel: PulseViewModel) {
    val context = LocalContext.current
    val current by viewModel.settings.appLanguage.collectAsStateWithLifecycle()
    val options = listOf(com.example.pulse.settings.AppLanguage.SYSTEM) +
        com.example.pulse.settings.AppLanguage.SUPPORTED
    Column(Modifier.selectableGroup()) {
        options.forEach { code ->
            val label = if (code == com.example.pulse.settings.AppLanguage.SYSTEM) {
                stringResource(R.string.language_system)
            } else {
                com.example.pulse.settings.AppLanguage.LABELS.getValue(code)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .selectable(selected = code == current, role = Role.RadioButton) {
                        if (code != current) {
                            viewModel.settings.setAppLanguage(code)
                            (context as? android.app.Activity)?.recreate()
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = code == current, onClick = null)
                Spacer(Modifier.width(12.dp))
                Text(label, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun BackgroundWorkSettings() {
    val context = LocalContext.current
    val powerManager = remember { context.getSystemService(PowerManager::class.java) }
    var batteryExempt by remember {
        mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName))
    }
    // Уведомления нужны фоновому сервису тренировки; после выдачи core-разрешений
    // запросить их можно только здесь, поэтому держим отдельную кнопку.
    var notificationsGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val notificationsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notificationsGranted = granted }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryExempt = powerManager.isIgnoringBatteryOptimizations(context.packageName)
                notificationsGranted = Build.VERSION.SDK_INT < 33 ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    SectionTitle("Работа в фоне")
    InfoCard(
        if (batteryExempt) {
            "Приложение уже в исключениях оптимизации батареи. Во время тренировки работает фоновый сервис, датчики продолжают писать данные с выключенным экраном."
        } else {
            "Чтобы приложение могло долго работать с выключенным экраном, добавьте его в исключения оптимизации батареи. Во время тренировки также запускается фоновый сервис."
        }
    )
    if (!batteryExempt) {
        Button(
            onClick = {
                val intent = Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}")
                )
                try {
                    context.startActivity(intent)
                } catch (e: ActivityNotFoundException) {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}")))
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.ui_dobavit_v_isklyucheniya_batarei)) }
        Spacer(Modifier.height(8.dp))
    }
    if (!notificationsGranted) {
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                if (Build.VERSION.SDK_INT >= 33) {
                    notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.ui_razreshit_uvedomleniya)) }
        Spacer(Modifier.height(8.dp))
    }
    Text(
        "На устройствах Xiaomi, Huawei и других также разрешите автозапуск и фоновую работу в настройках производителя — система может ограничивать приложения помимо стандартной оптимизации батареи.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun DisplaySettings(viewModel: PulseViewModel) {
    val showGraphs by viewModel.settings.showGraphs.collectAsStateWithLifecycle()
    val keepScreenOn by viewModel.settings.keepScreenOn.collectAsStateWithLifecycle()
    SettingSwitch(
        title = "Показывать графики на главном экране",
        description = "Если выключено, на главном экране только карта во всю высоту",
        checked = showGraphs,
        onCheckedChange = viewModel.settings::setShowGraphs
    )
    SettingSwitch(
        title = "Не выключать экран",
        description = "Экран остаётся включённым, пока приложение открыто",
        checked = keepScreenOn,
        onCheckedChange = viewModel.settings::setKeepScreenOn
    )
}

private val trackColors = listOf(
    "Красный" to 0xFFE5484D.toInt(),
    "Синий" to 0xFF2878E0.toInt(),
    "Зелёный" to 0xFF269E62.toInt(),
    "Оранжевый" to 0xFFFF8A26.toInt(),
    "Фиолетовый" to 0xFF9755D9.toInt(),
    "Бирюзовый" to 0xFF00B8C8.toInt(),
    "Жёлтый" to 0xFFFFD43B.toInt(),
    "Белый" to 0xFFFFFFFF.toInt()
)

@Composable
private fun TrackSettings(viewModel: PulseViewModel) {
    val style by viewModel.settings.trackStyle.collectAsStateWithLifecycle()
    Text(stringResource(R.string.ui_predprosmotr), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    Card(Modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(88.dp).semantics {
                contentDescription = "Пример линии трека"
            }
        ) {
            val cell = 12.dp.toPx()
            drawRect(Color(0xFFE3E6E9))
            for (row in 0..(size.height / cell).toInt()) {
                for (column in 0..(size.width / cell).toInt()) {
                    if ((row + column) % 2 == 0) {
                        drawRect(
                            Color(0xFFF8F9FA),
                            topLeft = Offset(column * cell, row * cell),
                            size = Size(cell, cell)
                        )
                    }
                }
            }
            val path = Path().apply {
                moveTo(size.width * 0.08f, size.height * 0.72f)
                lineTo(size.width * 0.3f, size.height * 0.3f)
                lineTo(size.width * 0.65f, size.height * 0.65f)
                lineTo(size.width * 0.92f, size.height * 0.22f)
            }
            drawPath(path, Color(style.lineColorArgb), style = Stroke(width = style.widthPx.toFloat()))
        }
    }
    Spacer(Modifier.height(16.dp))
    var localWidth by remember(style.widthPx) { mutableStateOf(style.widthPx.toFloat()) }
    Text("Толщина: ${localWidth.roundToInt()} пикс.", style = MaterialTheme.typography.titleSmall)
    Slider(
        value = localWidth,
        onValueChange = { localWidth = it },
        onValueChangeFinished = { viewModel.settings.setTrackWidthPx(localWidth.roundToInt()) },
        valueRange = TrackStyle.MIN_WIDTH_PX.toFloat()..TrackStyle.MAX_WIDTH_PX.toFloat(),
        steps = TrackStyle.MAX_WIDTH_PX - TrackStyle.MIN_WIDTH_PX - 1,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Толщина линии трека" }
    )
    var localTransparency by remember(style.transparencyPercent) { mutableStateOf(style.transparencyPercent.toFloat()) }
    Text("Прозрачность: ${localTransparency.roundToInt()}%", style = MaterialTheme.typography.titleSmall)
    Slider(
        value = localTransparency,
        onValueChange = { localTransparency = it },
        onValueChangeFinished = { viewModel.settings.setTrackTransparencyPercent(localTransparency.roundToInt()) },
        valueRange = 0f..100f,
        steps = 19,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Прозрачность линии трека" }
    )
    Text(
        "0% — непрозрачная линия, 100% — полностью скрытая.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(16.dp))
    val colorName = trackColors.firstOrNull { it.second == style.color }?.first
        ?: String.format(Locale.US, "#%06X", style.color and 0x00FFFFFF)
    Text("Цвет: $colorName", style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        trackColors.chunked(4).forEach { colors ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                colors.forEach { (name, argb) ->
                    val selected = style.color == argb
                    val color = Color(argb)
                    Box(
                        Modifier.size(48.dp)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { viewModel.settings.setTrackColor(argb) }
                            )
                            .semantics { contentDescription = "Цвет линии трека: $name" }
                            .border(
                                2.dp,
                                if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                CircleShape
                            )
                            .padding(6.dp)
                            .background(color, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = if (color.luminance() > 0.5f) Color.Black else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapSettings(viewModel: PulseViewModel) {
    val dim by viewModel.settings.mapDimPercent.collectAsStateWithLifecycle()
    val style by viewModel.settings.trackStyle.collectAsStateWithLifecycle()
    Text(stringResource(R.string.ui_predprosmotr), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    Card(Modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(88.dp).semantics {
                contentDescription = "Пример затемнения карты"
            }
        ) {
            val cell = 12.dp.toPx()
            drawRect(Color(0xFFE3E6E9))
            for (row in 0..(size.height / cell).toInt()) {
                for (column in 0..(size.width / cell).toInt()) {
                    if ((row + column) % 2 == 0) {
                        drawRect(
                            Color(0xFFF8F9FA),
                            topLeft = Offset(column * cell, row * cell),
                            size = Size(cell, cell)
                        )
                    }
                }
            }
            drawRect(Color.Black.copy(alpha = dim / 100f))
            val path = Path().apply {
                moveTo(size.width * 0.08f, size.height * 0.72f)
                lineTo(size.width * 0.3f, size.height * 0.3f)
                lineTo(size.width * 0.65f, size.height * 0.65f)
                lineTo(size.width * 0.92f, size.height * 0.22f)
            }
            drawPath(path, Color(style.lineColorArgb), style = Stroke(width = style.widthPx.toFloat()))
        }
    }
    Spacer(Modifier.height(16.dp))
    var localDim by remember(dim) { mutableStateOf(dim.toFloat()) }
    Text("Затемнение карты: ${localDim.roundToInt()}%", style = MaterialTheme.typography.titleSmall)
    Slider(
        value = localDim,
        onValueChange = { localDim = it },
        onValueChangeFinished = { viewModel.settings.setMapDimPercent(localDim.roundToInt()) },
        valueRange = 0f..90f,
        steps = 8,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Затемнение карты" }
    )
    Text(
        "Подложка карты темнеет, а линия трека остаётся такой же яркой: 0% — карта как есть, " +
            "90% — почти скрыта.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun BackupSettings(
    viewModel: PulseViewModel,
    workoutsViewModel: WorkoutsViewModel,
    onRestored: () -> Unit
) {
    val context = LocalContext.current
    val settings = viewModel.settings
    val backupBusy by workoutsViewModel.backupBusy.collectAsStateWithLifecycle()
    val exportHr by settings.gpxExportHr.collectAsStateWithLifecycle()
    val exportCadence by settings.gpxExportCadence.collectAsStateWithLifecycle()
    val exportTemperature by settings.gpxExportTemperature.collectAsStateWithLifecycle()
    val exportAltitude by settings.gpxExportAltitude.collectAsStateWithLifecycle()
    val exportSpeed by settings.gpxExportSpeed.collectAsStateWithLifecycle()
    var restoreUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pendingScope by rememberSaveable { mutableStateOf(BackupScope.ALL) }
    val createBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val scope = pendingScope
        val out = runCatching { context.contentResolver.openOutputStream(uri) }.getOrNull()
        if (out == null) {
            Toast.makeText(context, "Не удалось открыть файл для записи", Toast.LENGTH_LONG).show()
        } else {
            workoutsViewModel.createBackup(out, scope) { ok ->
                val message = if (ok) {
                    when (scope) {
                        BackupScope.ALL -> "Резервная копия сохранена"
                        BackupScope.SETTINGS -> "Копия настроек сохранена"
                        BackupScope.WORKOUTS -> "Копия тренировок сохранена"
                    }
                } else {
                    "Не удалось сохранить копию"
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) restoreUri = uri }
    val importWorkoutLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val input = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
        if (input == null) {
            Toast.makeText(context, "Не удалось открыть файл", Toast.LENGTH_LONG).show()
        } else {
            workoutsViewModel.importWorkout(input) { names ->
                val message = when {
                    names == null -> "Не удалось импортировать тренировку: файл не распознан"
                    names.size == 1 -> "Добавлена тренировка «${names.first()}»"
                    else -> "Добавлено тренировок: ${names.size}"
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val launchCreate = { scope: BackupScope ->
        pendingScope = scope
        val prefix = when (scope) {
            BackupScope.ALL -> "ritm_backup"
            BackupScope.SETTINGS -> "ritm_settings"
            BackupScope.WORKOUTS -> "ritm_workouts"
        }
        createBackupLauncher.launch("${prefix}_$stamp.zip")
    }
    InfoCard(
        "Полная копия содержит настройки и все тренировки: планы, историю записей и сырые данные датчиков. " +
            "Можно сохранить только настройки или только тренировки. При восстановлении приложение само " +
            "определит, что лежит в файле: планы и настройки будут заменены, записи истории добавятся к существующим."
    )
    Button(
        onClick = { launchCreate(BackupScope.ALL) },
        enabled = !backupBusy,
        modifier = Modifier.fillMaxWidth()
    ) { Text(if (backupBusy) "Подождите…" else "Создать резервную копию") }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        onClick = { launchCreate(BackupScope.SETTINGS) },
        enabled = !backupBusy,
        modifier = Modifier.fillMaxWidth()
    ) { Text(stringResource(R.string.ui_kopiya_tolko_nastroek)) }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        onClick = { launchCreate(BackupScope.WORKOUTS) },
        enabled = !backupBusy,
        modifier = Modifier.fillMaxWidth()
    ) { Text(stringResource(R.string.ui_kopiya_tolko_trenirovok)) }
    Spacer(Modifier.height(12.dp))
    OutlinedButton(
        onClick = { restoreBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
        enabled = !backupBusy,
        modifier = Modifier.fillMaxWidth()
    ) { Text(stringResource(R.string.ui_vosstanovit_iz_kopii)) }
    Spacer(Modifier.height(16.dp))
    SectionTitle("Экспорт GPX")
    Text(
        "Выберите, какие параметры попадут в GPX-файл при экспорте тренировки. " +
            "Координаты и время записываются всегда; переключатели ниже управляют дополнительными полями.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    SettingSwitch(
        title = "Пульс",
        description = "Пульс в каждой точке трека (gpxtpx:hr).",
        checked = exportHr,
        onCheckedChange = { settings.setGpxExportHr(it) }
    )
    SettingSwitch(
        title = "Каденс",
        description = "Шаги в минуту (gpxtpx:cad).",
        checked = exportCadence,
        onCheckedChange = { settings.setGpxExportCadence(it) }
    )
    SettingSwitch(
        title = "Температура",
        description = "Температура воздуха с датчика (gpxtpx:atemp).",
        checked = exportTemperature,
        onCheckedChange = { settings.setGpxExportTemperature(it) }
    )
    SettingSwitch(
        title = "Высота",
        description = "Высота над уровнем моря (ele).",
        checked = exportAltitude,
        onCheckedChange = { settings.setGpxExportAltitude(it) }
    )
    SettingSwitch(
        title = "Скорость",
        description = "Скорость в точке трека (speed).",
        checked = exportSpeed,
        onCheckedChange = { settings.setGpxExportSpeed(it) }
    )
    Spacer(Modifier.height(16.dp))
    Text(
        "Отдельную тренировку можно передать файлом: значок «Поделиться» в списке тренировок. " +
            "Импорт добавляет планы к существующим и ничего не заменяет.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        onClick = {
            importWorkoutLauncher.launch(
                arrayOf("application/json", "text/plain", "application/octet-stream")
            )
        },
        enabled = !backupBusy,
        modifier = Modifier.fillMaxWidth()
    ) { Text(stringResource(R.string.ui_importirovat_trenirovku)) }
    if (restoreUri != null) {
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text(stringResource(R.string.ui_vosstanovit_iz_kopii_2)) },
            text = {
                Text(stringResource(R.string.ui_prilozhenie_vosstanovit_tolko_to_chto_est_v_kopi) +
                    "или и то и другое. Планы тренировок и настройки будут заменены данными из копии, " +
                    "записи истории добавятся к существующим.")
            },
            confirmButton = {
                TextButton(onClick = {
                    val uri = restoreUri
                    restoreUri = null
                    if (uri != null) {
                        val input = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
                        if (input == null) {
                            Toast.makeText(context, "Не удалось открыть файл", Toast.LENGTH_LONG).show()
                        } else {
                            workoutsViewModel.restoreBackup(input) { result ->
                                val message = if (result.ok) {
                                    when (result.scope) {
                                        BackupScope.SETTINGS -> "Настройки восстановлены"
                                        BackupScope.WORKOUTS ->
                                            "Тренировки восстановлены. Добавлено записей истории: ${result.recordingsAdded}"
                                        else ->
                                            "Восстановлено: настройки и тренировки. Добавлено записей истории: ${result.recordingsAdded}"
                                    }
                                } else {
                                    result.error ?: "Не удалось восстановить копию"
                                }
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                if (result.ok) onRestored()
                            }
                        }
                    }
                }) { Text(stringResource(R.string.ui_vosstanovit)) }
            },
            dismissButton = {
                TextButton(onClick = { restoreUri = null }) { Text(stringResource(R.string.ui_otmena)) }
            }
        )
    }
}

@Composable
private fun AboutSettings(viewModel: PulseViewModel) {
    val context = LocalContext.current
    val demoMode by viewModel.demoMode.collectAsStateWithLifecycle()
    val demoUnlocked by viewModel.settings.demoUnlocked.collectAsStateWithLifecycle()
    val versionName = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
    }
    var versionTaps by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    var lastVersionTapAt by rememberSaveable { androidx.compose.runtime.mutableLongStateOf(0L) }
    if (demoUnlocked) {
        SettingSwitch(
            title = "Демо-режим без датчика",
            description = "Симуляция пульса и каденса для проверки приложения",
            checked = demoMode,
            onCheckedChange = { if (it) viewModel.startDemo() else viewModel.exitDemo() }
        )
    }
    Card(
        onClick = {
            val now = System.currentTimeMillis()
            versionTaps = if (now - lastVersionTapAt > DEMO_TAP_GAP_MS) 1 else versionTaps + 1
            lastVersionTapAt = now
            if (!demoUnlocked && versionTaps >= DEMO_TAPS_REQUIRED) {
                versionTaps = 0
                viewModel.settings.setDemoUnlocked(true)
                Toast.makeText(context, "Демо-режим разблокирован", Toast.LENGTH_SHORT).show()
            }
        },
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.ui_versiya_prilozheniya), style = MaterialTheme.typography.titleSmall)
                Text(
                    when {
                        demoUnlocked -> "Демо-режим разблокирован"
                        versionTaps > 0 -> "Ещё ${DEMO_TAPS_REQUIRED - versionTaps} нажатий до демо-режима"
                        else -> "Ритм"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(versionName, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
}

@Composable
private fun SettingSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun <T> ChipSetting(
    title: String,
    description: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    Text(description, style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun SecondsSetting(
    title: String,
    description: String,
    value: Int,
    onChange: (Int) -> Unit,
    minValue: Int = 0
) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    Text(description, style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
    // Текст синхронизируем с внешним значением только без фокуса: иначе каждый
    // валидный ввод пересоздаёт поле и курсор прыгает.
    var focused by remember { mutableStateOf(false) }
    var textValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(value.toString()))
    }
    LaunchedEffect(value) {
        if (!focused && textValue.text.toIntOrNull() != value) {
            val newText = value.toString()
            textValue = TextFieldValue(newText, TextRange(newText.length))
        }
    }
    OutlinedTextField(
        value = textValue,
        onValueChange = {
            textValue = it
            it.text.toIntOrNull()?.let { parsed -> if (parsed in minValue..3600) onChange(parsed) }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
    )
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun InfoCard(text: String, isError: Boolean = false) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isError) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
            else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Text(text = text, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun DeviceCard(device: HrDevice, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(device.name ?: "Неизвестное устройство", style = MaterialTheme.typography.titleMedium)
                Text(device.address, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("${device.rssi} dBm", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HrZonesSection(viewModel: PulseViewModel) {
    val age by viewModel.settings.age.collectAsStateWithLifecycle()
    val manual by viewModel.settings.hrZonesManual.collectAsStateWithLifecycle()
    val manualZones = HrZones.parseManual(manual)
    val isManual = manualZones != null
    val zones = manualZones ?: if (age > 0) HrZones.fromAge(age) else emptyList()
    Text(stringResource(R.string.ui_vozrast), style = MaterialTheme.typography.titleSmall)
    Text(
        "Максимальный пульс = 205.8 − 0.685 × возраст. Зоны — проценты от него: 50–60, 60–70, 70–80, 80–90, 90–100",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))
    var ageFocused by remember { mutableStateOf(false) }
    var ageText by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(if (age > 0) age.toString() else ""))
    }
    LaunchedEffect(age) {
        if (!ageFocused && ageText.text.toIntOrNull() != age) {
            val newText = if (age > 0) age.toString() else ""
            ageText = TextFieldValue(newText, TextRange(newText.length))
        }
    }
    OutlinedTextField(
        value = ageText,
        onValueChange = {
            ageText = it
            it.text.toIntOrNull()?.let { parsed -> if (parsed in 0..120) viewModel.settings.setAge(parsed) }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().onFocusChanged { ageFocused = it.isFocused }
    )
    Spacer(Modifier.height(12.dp))
    if (!isManual && age > 0) {
        Text("МАКСЧСС ≈ ${HrZones.maxHrForAge(age)} уд/мин", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
    }
    SettingSwitch(
        title = "Задать зоны вручную",
        description = "Если вы знаете свои зоны лучше, чем по формуле — отредактируйте границы каждой зоны",
        checked = isManual,
        onCheckedChange = { on ->
            if (on) {
                val seed = zones.ifEmpty { HrZones.fromAge(if (age > 0) age else 30) }
                viewModel.settings.setHrZonesManual(HrZones.encodeManual(seed))
            } else {
                viewModel.settings.setHrZonesManual(null)
            }
        }
    )
    if (zones.isEmpty()) {
        Text(stringResource(R.string.ui_vvedite_vozrast_chtoby_rasschitat_zony_ili_zaday),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else if (isManual) {
        fun applyZones(updated: List<com.example.pulse.workout.HrZone>) {
            val fixed = updated.toMutableList()
            for (j in 1 until fixed.size) {
                val prev = fixed[j - 1]
                val cur = fixed[j]
                val min = maxOf(cur.minBpm, prev.minBpm).coerceAtMost(229)
                val max = maxOf(cur.maxBpm, prev.maxBpm, min + 1).coerceAtMost(230)
                fixed[j] = cur.copy(minBpm = min, maxBpm = max)
            }
            viewModel.settings.setHrZonesManual(HrZones.encodeManual(fixed))
        }
        zones.forEachIndexed { i, zone ->
            var minFocused by remember(i) { mutableStateOf(false) }
            var maxFocused by remember(i) { mutableStateOf(false) }
            var minText by rememberSaveable(stateSaver = TextFieldValue.Saver) {
                mutableStateOf(TextFieldValue(zone.minBpm.toString()))
            }
            var maxText by rememberSaveable(stateSaver = TextFieldValue.Saver) {
                mutableStateOf(TextFieldValue(zone.maxBpm.toString()))
            }
            LaunchedEffect(zone.minBpm) {
                if (!minFocused && minText.text.toIntOrNull() != zone.minBpm) {
                    val t = zone.minBpm.toString()
                    minText = TextFieldValue(t, TextRange(t.length))
                }
            }
            LaunchedEffect(zone.maxBpm) {
                if (!maxFocused && maxText.text.toIntOrNull() != zone.maxBpm) {
                    val t = zone.maxBpm.toString()
                    maxText = TextFieldValue(t, TextRange(t.length))
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 2.dp)
            ) {
                Text("${zone.number}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(20.dp))
                OutlinedTextField(
                    value = minText,
                    onValueChange = {
                        minText = it
                        it.text.toIntOrNull()?.let { parsed ->
                            val lower = if (i > 0) zones[i - 1].minBpm else 30
                            val v = parsed.coerceIn(30, 229).coerceAtLeast(lower)
                            val updated = zones.toMutableList()
                            updated[i] = zone.copy(minBpm = v, maxBpm = maxOf(zone.maxBpm, v + 1))
                            applyZones(updated)
                        }
                    },
                    label = { Text(stringResource(R.string.ui_ot)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).onFocusChanged { minFocused = it.isFocused }
                )
                OutlinedTextField(
                    value = maxText,
                    onValueChange = {
                        maxText = it
                        it.text.toIntOrNull()?.let { parsed ->
                            val v = parsed.coerceIn(31, 230).coerceAtLeast(zone.minBpm + 1)
                            val updated = zones.toMutableList()
                            updated[i] = zone.copy(maxBpm = v)
                            applyZones(updated)
                        }
                    },
                    label = { Text(stringResource(R.string.ui_do)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).onFocusChanged { maxFocused = it.isFocused }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { viewModel.settings.setHrZonesManual(null) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.ui_sbrosit_k_formule))
        }
    } else {
        zones.forEach { zone ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                Text("${zone.number} · ${zone.name}", style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f))
                Text("${zone.minBpm}–${zone.maxBpm}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}
