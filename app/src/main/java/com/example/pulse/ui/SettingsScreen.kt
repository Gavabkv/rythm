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
            InfoCard(stringResource(R.string.sensor_connected_to, state.deviceName))
            OutlinedButton(onClick = viewModel::disconnect, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ui_otklyuchitsya))
            }
            Spacer(Modifier.height(8.dp))
        }
        is ConnectionState.Connecting -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.sensor_connecting, state.deviceName))
            }
            Spacer(Modifier.height(8.dp))
        }
        is ConnectionState.Failed -> InfoCard(state.message, isError = true)
        ConnectionState.Disconnected -> {
            val remembered = viewModel.settings.lastDeviceAddress
            if (remembered != null) {
                InfoCard(
                    stringResource(R.string.sensor_remembered, viewModel.settings.lastDeviceName ?: remembered)
                )
            }
        }
    }
    if (connection !is ConnectionState.Connected) {
        when {
            !granted -> {
                InfoCard(stringResource(R.string.sensor_perm_needed))
                Button(onClick = { permissionLauncher.launch(allPermissions) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ui_razreshit))
                }
            }
            bluetoothManager.adapter == null -> InfoCard(stringResource(R.string.bt_unsupported))
            !btEnabled -> {
                InfoCard(stringResource(R.string.bt_off))
                Button(
                    onClick = { enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.ui_vklyuchit_bluetooth)) }
            }
            !locationEnabled -> {
                InfoCard(stringResource(R.string.location_needed_ble))
                Button(
                    onClick = { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.ui_vklyuchit_geolokatsiyu)) }
            }
            else -> {
                Button(
                    onClick = { if (scanning) viewModel.stopScan() else viewModel.startScan() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (scanning) stringResource(R.string.scan_stop) else stringResource(R.string.scan_start)) }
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
                        stringResource(R.string.devices_not_found),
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
        title = stringResource(R.string.ui_chastota_obnovleniya_datchikov),
        description = stringResource(R.string.ui_kak_chasto_obnovlyayutsya_pokazateli_eto_zhe_zna),
        options = listOf(1000L to stringResource(R.string.chip_1hz), 500L to stringResource(R.string.chip_2hz), 200L to stringResource(R.string.chip_5hz)),
        selected = sensorPeriodMs,
        onSelect = viewModel.settings::setSensorPeriodMs
    )
    ChipSetting(
        title = stringResource(R.string.ui_sglazhivanie_kadensa),
        description = stringResource(R.string.ui_mgnovennoe_znachenie_ili_srednee_za_poslednie_10),
        options = listOf(0 to stringResource(R.string.chip_instant), 10 to stringResource(R.string.chip_10s), 20 to stringResource(R.string.chip_20s)),
        selected = cadenceSmoothingSec,
        onSelect = viewModel.settings::setCadenceSmoothingSec
    )
    ChipSetting(
        title = stringResource(R.string.ui_sglazhivanie_skorosti_i_tempa),
        description = stringResource(R.string.ui_temp_schitaetsya_iz_sglazhennoy_skorosti_poetomu),
        options = listOf(0 to stringResource(R.string.chip_instant), 10 to stringResource(R.string.chip_10s), 20 to stringResource(R.string.chip_20s)),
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
        title = stringResource(R.string.ui_kontrol_kachestva_gps),
        description = stringResource(R.string.ui_ne_zapisyvat_koordinaty_skorost_i_put_po_netochn),
        checked = enabled,
        onCheckedChange = viewModel.settings::setGpsQualityEnabled
    )
    if (enabled) {
        ChipSetting(
            title = stringResource(R.string.ui_tochnost_dlya_zapisi),
            description = stringResource(R.string.ui_tochki_s_pogreshnostyu_huzhe_vybrannogo_radiusa) +
                stringResource(R.string.gps_accuracy_hint2),
            options = listOf(15 to stringResource(R.string.chip_15m), 25 to stringResource(R.string.chip_25m), 40 to stringResource(R.string.chip_40m)),
            selected = accuracy,
            onSelect = viewModel.settings::setGpsMaxAccuracyM
        )
        ChipSetting(
            title = stringResource(R.string.ui_poterya_signala),
            description = stringResource(R.string.ui_esli_tochnyh_tochek_net_dolshe_etogo_vremeni_per) +
                stringResource(R.string.gps_loss_hint2),
            options = listOf(10 to stringResource(R.string.chip_10s), 15 to stringResource(R.string.chip_15s), 30 to stringResource(R.string.chip_30s)),
            selected = lossTimeout,
            onSelect = viewModel.settings::setGpsLossTimeoutSec
        )
        SettingSwitch(
            title = stringResource(R.string.ui_zashchita_ot_podmeny_koordinat),
            description = stringResource(R.string.ui_otbrasyvat_skachki_do_kotoryh_nevozmozhno_dobrat) +
                stringResource(R.string.gps_teleport_hint2),
            checked = teleportProtection,
            onCheckedChange = viewModel.settings::setGpsTeleportProtection
        )
        if (teleportProtection) {
            ChipSetting(
                title = stringResource(R.string.ui_dopustimyy_skachok),
                description = stringResource(R.string.ui_skachok_schitaetsya_podmenoy_esli_ego_skorost_vy) +
                    stringResource(R.string.gps_jump_hint2),
                options = listOf(30 to stringResource(R.string.chip_30kmh), 50 to stringResource(R.string.chip_50kmh), 80 to stringResource(R.string.chip_80kmh)),
                selected = jumpSpeed,
                onSelect = viewModel.settings::setGpsJumpSpeedKmh
            )
        }
        InfoCard(
            stringResource(R.string.gps_signal_loss_card)
        )
    } else {
        InfoCard(
            stringResource(R.string.gps_disabled_card),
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
        title = stringResource(R.string.ui_golosovoy_pomoshchnik),
        description = stringResource(R.string.ui_google_tts_anonsy_intervalov_i_podskazki_kogda_v),
        checked = enabled,
        onCheckedChange = viewModel.settings::setVoiceEnabled
    )
    if (ttsStatus == TtsStatus.MISSING_RU_DATA) {
        InfoCard(stringResource(R.string.tts_missing_data), isError = true)
        Button(
            onClick = {
                try {
                    context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(context, context.getString(R.string.tts_open_settings_hint), Toast.LENGTH_LONG).show()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.ui_ustanovit_golosovye_dannye)) }
    } else if (ttsStatus == TtsStatus.FAILED) {
        InfoCard(stringResource(R.string.tts_init_failed), isError = true)
    }
    SettingSwitch(
        title = stringResource(R.string.ui_opoveshchat_o_kontse_intervala),
        description = stringResource(R.string.ui_golosom_za_1_chas_30_10_5_2_minuty_1_minutu_i_30),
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
        stringResource(R.string.volume_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(16.dp))
    VolumeSlider(
        title = stringResource(R.string.ui_bystree_medlennee),
        description = stringResource(R.string.ui_podskazki_vne_tseli_vklyuchaya_tekushchee_znache),
        value = guidance,
        onChange = viewModel.settings::setVoiceGuidanceVolumePercent
    )
    VolumeSlider(
        title = stringResource(R.string.ui_kilometry_i_rekordy),
        description = stringResource(R.string.ui_rasstoyanie_sredniy_temp_puls_za_kilometr_i_soob),
        value = kilometer,
        onChange = viewModel.settings::setVoiceKilometerVolumePercent
    )
    VolumeSlider(
        title = stringResource(R.string.ui_ostalnye_soobshcheniya_pomoshchnika),
        description = stringResource(R.string.ui_nachalo_i_konets_trenirovki_intervaly_otschyot_p),
        value = other,
        onChange = viewModel.settings::setVoiceOtherVolumePercent
    )
    VolumeSlider(
        title = stringResource(R.string.ui_metronom),
        description = stringResource(R.string.ui_gromkost_ritma_shagov),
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
        stringResource(R.string.duck_header_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    SettingSwitch(
        title = stringResource(R.string.ui_bystree_medlennee),
        description = stringResource(R.string.ui_podskazki_po_tseli_zaglushayut_ostalnye_zvuki),
        checked = duckGuidance,
        onCheckedChange = viewModel.settings::setDuckGuidance
    )
    SettingSwitch(
        title = stringResource(R.string.ui_rezultaty_na_kazhdom_kilometre),
        description = stringResource(R.string.ui_kilometrovye_soobshcheniya_zaglushayut_ostalnye),
        checked = duckKilometer,
        onCheckedChange = viewModel.settings::setDuckKilometer
    )
    SettingSwitch(
        title = stringResource(R.string.ui_start_finish),
        description = stringResource(R.string.ui_nachalo_i_konets_trenirovki_zaglushayut_ostalnye),
        checked = duckStartFinish,
        onCheckedChange = viewModel.settings::setDuckStartFinish
    )
    SettingSwitch(
        title = stringResource(R.string.ui_intervaly),
        description = stringResource(R.string.ui_obyavlenie_nachala_intervala_zaglushaet_ostalnye),
        checked = duckInterval,
        onCheckedChange = viewModel.settings::setDuckInterval
    )
    SettingSwitch(
        title = stringResource(R.string.ui_otschyot),
        description = stringResource(R.string.ui_obratnyy_otschyot_do_kontsa_intervala_zaglushaet),
        checked = duckCountdown,
        onCheckedChange = viewModel.settings::setDuckCountdown
    )
    SettingSwitch(
        title = stringResource(R.string.ui_pauza),
        description = stringResource(R.string.ui_soobshcheniya_o_pauze_i_prodolzhenii_zaglushayut),
        checked = duckPause,
        onCheckedChange = viewModel.settings::setDuckPause
    )
    SettingSwitch(
        title = stringResource(R.string.ui_pohvala),
        description = stringResource(R.string.ui_pohvala_za_uderzhanie_tseli_i_rekordy_zaglushayu),
        checked = duckPraise,
        onCheckedChange = viewModel.settings::setDuckPraise
    )
}

@Composable
private fun VolumeSlider(title: String, description: String, value: Int, onChange: (Int) -> Unit) {
    // Во время драга двигаем только локальное значение: запись в настройки — на отпускании,
    // иначе каждое событие слайдера пишет SharedPreferences и эмитит Flow.
    var local by remember(value) { mutableStateOf(value.toFloat()) }
    val volumeDescription = stringResource(R.string.volume_of, title)
    Text("$title: ${local.roundToInt()}%", style = MaterialTheme.typography.titleSmall)
    Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Slider(
        value = local,
        onValueChange = { local = it },
        onValueChangeFinished = { onChange(local.roundToInt()) },
        valueRange = 0f..100f,
        steps = 99,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = volumeDescription }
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
        stringResource(R.string.voice_words_hint),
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
        stringResource(R.string.voice_praise_hint),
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
        title = stringResource(R.string.ui_pervaya_podskazka_cherez_s),
        description = stringResource(R.string.ui_skolko_sekund_vne_tseli_dolzhno_proyti_chtoby_po),
        value = startDelay,
        onChange = viewModel.settings::setVoiceStartDelaySec
    )
    SecondsSetting(
        title = stringResource(R.string.ui_povtoryat_kazhdye_s),
        description = stringResource(R.string.ui_interval_mezhdu_podskazkami_poka_vy_vne_tseli_ne),
        value = repeatDelay,
        onChange = viewModel.settings::setVoiceRepeatSec,
        minValue = 5
    )
    SecondsSetting(
        title = stringResource(R.string.ui_tekushchee_znachenie_cherez_s),
        description = stringResource(R.string.ui_posle_etogo_vremeni_k_slovu_dobavlyaetsya_tekush),
        value = valueDelay,
        onChange = viewModel.settings::setVoiceValueDelaySec
    )
    SecondsSetting(
        title = stringResource(R.string.ui_granitsa_tseli_cherez_s),
        description = stringResource(R.string.ui_posle_etogo_vremeni_proiznositsya_tekushchee_zna),
        value = targetDelay,
        onChange = viewModel.settings::setVoiceTargetDelaySec
    )
    SecondsSetting(
        title = stringResource(R.string.ui_vne_tseli_dolshe_s),
        description = stringResource(R.string.ui_skolko_sekund_podryad_mozhno_byt_vne_tseli_chtob),
        value = outOfZone,
        onChange = viewModel.settings::setVoiceOutOfZoneSec
    )
    SecondsSetting(
        title = stringResource(R.string.ui_v_norme_dlya_obyavleniya_s),
        description = stringResource(R.string.ui_skolko_sekund_nuzhno_proderzhatsya_v_tselevoy_zo),
        value = recovery,
        onChange = viewModel.settings::setVoiceRecoverySec
    )
}

@Composable
private fun KilometerVoiceSettings(viewModel: PulseViewModel) {
    val config by viewModel.settings.kilometerAnnouncementConfig.collectAsStateWithLifecycle()
    SettingSwitch(
        title = stringResource(R.string.ui_obshchee_rasstoyanie),
        description = stringResource(R.string.ui_obyavlyat_proydennoe_rasstoyanie_po_zavershenii),
        checked = config.distanceEnabled,
        onCheckedChange = viewModel.settings::setKmDistanceEnabled
    )
    SettingSwitch(
        title = stringResource(R.string.ui_sredniy_temp_za_kilometr),
        description = stringResource(R.string.ui_obyavlyat_sredniy_temp_poslednego_polnogo_kilome),
        checked = config.paceEnabled,
        onCheckedChange = viewModel.settings::setKmPaceEnabled
    )
    SettingSwitch(
        title = stringResource(R.string.ui_sredniy_puls_za_kilometr),
        description = stringResource(R.string.ui_obyavlyat_sredniy_puls_poslednego_polnogo_kilome),
        checked = config.hrEnabled,
        onCheckedChange = viewModel.settings::setKmHrEnabled
    )
    SettingSwitch(
        title = stringResource(R.string.ui_otmechat_luchshie_rezultaty),
        description = stringResource(R.string.ui_dobavlyat_pohvalu_esli_temp_bystree_ili_puls_niz),
        checked = config.recordsEnabled,
        onCheckedChange = viewModel.settings::setKmRecordsEnabled
    )
    if (config.recordsEnabled) {
        InfoCard(stringResource(R.string.km_records_info))
    }
}

@Composable
private fun MetronomeSettings(viewModel: PulseViewModel) {
    val enabled by viewModel.settings.metronomeEnabled.collectAsStateWithLifecycle()
    val stepPercent by viewModel.settings.metronomeStepPercent.collectAsStateWithLifecycle()
    val clickMode by viewModel.settings.metronomeClickMode.collectAsStateWithLifecycle()
    SettingSwitch(
        title = stringResource(R.string.ui_metronom_kadensa),
        description = stringResource(R.string.ui_dlya_vseh_tseley_pulsa_tempa_i_skorosti_vklyucha),
        checked = enabled,
        onCheckedChange = viewModel.settings::setMetronomeEnabled
    )
    val metronomeDuck by viewModel.settings.metronomeDuck.collectAsStateWithLifecycle()
    SettingSwitch(
        title = stringResource(R.string.ui_priglushat_fonovuyu_muzyku_vo_vremya_shchelchkov),
        description = stringResource(R.string.ui_shchelchki_zaglushayut_chuzhuyu_muzyku_cherez_au),
        checked = metronomeDuck,
        onCheckedChange = viewModel.settings::setMetronomeDuck
    )
    Spacer(Modifier.height(8.dp))
    ChipSetting(
        title = stringResource(R.string.ui_maksimalnyy_shag_izmeneniya),
        description = stringResource(R.string.ui_naskolko_tselevoy_kadens_mozhet_otlichatsya_ot_t),
        options = listOf(2 to "2%", 3 to "3%", 4 to "4%", 5 to "5%"),
        selected = stepPercent,
        onSelect = viewModel.settings::setMetronomeStepPercent
    )
    Spacer(Modifier.height(8.dp))
    ChipSetting(
        title = stringResource(R.string.ui_shchelchok_na_kazhdyy_shag_kazhduyu_nogu),
        description = stringResource(R.string.ui_shag_odin_shchelchok_na_shag_para_shagov_vdvoe_r),
        options = listOf(
            com.example.pulse.workout.MetronomeClickMode.STEP to stringResource(R.string.click_mode_step),
            com.example.pulse.workout.MetronomeClickMode.PAIR to stringResource(R.string.click_mode_pair),
            com.example.pulse.workout.MetronomeClickMode.TWO_TONES to stringResource(R.string.click_mode_two_tones)
        ),
        selected = clickMode,
        onSelect = viewModel.settings::setMetronomeClickMode
    )
}

@Composable
private fun TrainingSettings(viewModel: PulseViewModel) {
    val autoPause by viewModel.settings.autoPauseEnabled.collectAsStateWithLifecycle()
    SettingSwitch(
        title = stringResource(R.string.ui_avtopauza),
        description = stringResource(R.string.ui_trenirovka_sama_priostanavlivaetsya_kogda_vy_sto),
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
    SectionTitle(stringResource(R.string.background_work_title))
    InfoCard(
        if (batteryExempt) {
            stringResource(R.string.bg_exempt_text)
        } else {
            stringResource(R.string.bg_not_exempt_text)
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
        stringResource(R.string.bg_oem_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun DisplaySettings(viewModel: PulseViewModel) {
    val showGraphs by viewModel.settings.showGraphs.collectAsStateWithLifecycle()
    val keepScreenOn by viewModel.settings.keepScreenOn.collectAsStateWithLifecycle()
    SettingSwitch(
        title = stringResource(R.string.ui_pokazyvat_grafiki_na_glavnom_ekrane),
        description = stringResource(R.string.ui_esli_vyklyucheno_na_glavnom_ekrane_tolko_karta_v),
        checked = showGraphs,
        onCheckedChange = viewModel.settings::setShowGraphs
    )
    SettingSwitch(
        title = stringResource(R.string.ui_ne_vyklyuchat_ekran),
        description = stringResource(R.string.ui_ekran_ostayotsya_vklyuchyonnym_poka_prilozhenie),
        checked = keepScreenOn,
        onCheckedChange = viewModel.settings::setKeepScreenOn
    )
}

private val trackColors = listOf(
    R.string.color_red to 0xFFE5484D.toInt(),
    R.string.color_blue to 0xFF2878E0.toInt(),
    R.string.color_green to 0xFF269E62.toInt(),
    R.string.color_orange to 0xFFFF8A26.toInt(),
    R.string.color_purple to 0xFF9755D9.toInt(),
    R.string.color_cyan to 0xFF00B8C8.toInt(),
    R.string.color_yellow to 0xFFFFD43B.toInt(),
    R.string.color_white to 0xFFFFFFFF.toInt()
)

@Composable
private fun TrackSettings(viewModel: PulseViewModel) {
    val style by viewModel.settings.trackStyle.collectAsStateWithLifecycle()
    Text(stringResource(R.string.ui_predprosmotr), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    val trackPreviewDescription = stringResource(R.string.ui_primer_linii_treka)
    Card(Modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(88.dp).semantics {
                contentDescription = trackPreviewDescription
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
    val trackWidthDescription = stringResource(R.string.track_width_desc)
    Text(stringResource(R.string.track_width_label, localWidth.roundToInt()), style = MaterialTheme.typography.titleSmall)
    Slider(
        value = localWidth,
        onValueChange = { localWidth = it },
        onValueChangeFinished = { viewModel.settings.setTrackWidthPx(localWidth.roundToInt()) },
        valueRange = TrackStyle.MIN_WIDTH_PX.toFloat()..TrackStyle.MAX_WIDTH_PX.toFloat(),
        steps = TrackStyle.MAX_WIDTH_PX - TrackStyle.MIN_WIDTH_PX - 1,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = trackWidthDescription }
    )
    var localTransparency by remember(style.transparencyPercent) { mutableStateOf(style.transparencyPercent.toFloat()) }
    val trackTransparencyDescription = stringResource(R.string.track_transparency_desc)
    Text(stringResource(R.string.track_transparency_label, localTransparency.roundToInt()), style = MaterialTheme.typography.titleSmall)
    Slider(
        value = localTransparency,
        onValueChange = { localTransparency = it },
        onValueChangeFinished = { viewModel.settings.setTrackTransparencyPercent(localTransparency.roundToInt()) },
        valueRange = 0f..100f,
        steps = 19,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = trackTransparencyDescription }
    )
    Text(
        stringResource(R.string.track_transparency_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(16.dp))
    val colorName = trackColors.firstOrNull { it.second == style.color }?.first
        ?.let { stringResource(it) }
        ?: String.format(Locale.US, "#%06X", style.color and 0x00FFFFFF)
    Text(stringResource(R.string.track_color_label, colorName), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        trackColors.chunked(4).forEach { colors ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                colors.forEach { (name, argb) ->
                    val selected = style.color == argb
                    val colorDescription = stringResource(R.string.track_color_desc, stringResource(name))
                    val color = Color(argb)
                    Box(
                        Modifier.size(48.dp)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { viewModel.settings.setTrackColor(argb) }
                            )
                            .semantics { contentDescription = colorDescription }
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
    val mapPreviewDescription = stringResource(R.string.ui_primer_zatemneniya_karty)
    Card(Modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(88.dp).semantics {
                contentDescription = mapPreviewDescription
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
    val mapDimDescription = stringResource(R.string.map_dim_desc)
    Text(stringResource(R.string.map_dim_label, localDim.roundToInt()), style = MaterialTheme.typography.titleSmall)
    Slider(
        value = localDim,
        onValueChange = { localDim = it },
        onValueChangeFinished = { viewModel.settings.setMapDimPercent(localDim.roundToInt()) },
        valueRange = 0f..90f,
        steps = 8,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = mapDimDescription }
    )
    Text(
        stringResource(R.string.map_dim_hint),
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
            Toast.makeText(context, context.getString(R.string.backup_open_write_failed), Toast.LENGTH_LONG).show()
        } else {
            workoutsViewModel.createBackup(out, scope) { ok ->
                val message = if (ok) {
                    when (scope) {
                        BackupScope.ALL -> context.getString(R.string.backup_saved_all)
                        BackupScope.SETTINGS -> context.getString(R.string.backup_saved_settings)
                        BackupScope.WORKOUTS -> context.getString(R.string.backup_saved_workouts)
                    }
                } else {
                    context.getString(R.string.backup_save_failed)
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
            Toast.makeText(context, context.getString(R.string.toast_open_file_failed), Toast.LENGTH_LONG).show()
        } else {
            workoutsViewModel.importWorkout(input) { names ->
                val message = when {
                    names == null -> context.getString(R.string.import_failed_unrecognized)
                    names.size == 1 -> context.getString(R.string.import_added_one, names.first())
                    else -> context.getString(R.string.import_added_many, names.size)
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
        stringResource(R.string.backup_info_card)
    )
    Button(
        onClick = { launchCreate(BackupScope.ALL) },
        enabled = !backupBusy,
        modifier = Modifier.fillMaxWidth()
    ) { Text(if (backupBusy) stringResource(R.string.backup_wait) else stringResource(R.string.backup_create)) }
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
    SectionTitle(stringResource(R.string.ui_eksport_gpx))
    Text(
        stringResource(R.string.gpx_export_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    SettingSwitch(
        title = stringResource(R.string.ui_puls),
        description = stringResource(R.string.ui_puls_v_kazhdoy_tochke_treka_gpxtpxhr),
        checked = exportHr,
        onCheckedChange = { settings.setGpxExportHr(it) }
    )
    SettingSwitch(
        title = stringResource(R.string.ui_kadens),
        description = stringResource(R.string.ui_shagi_v_minutu_gpxtpxcad),
        checked = exportCadence,
        onCheckedChange = { settings.setGpxExportCadence(it) }
    )
    SettingSwitch(
        title = stringResource(R.string.ui_temperatura),
        description = stringResource(R.string.ui_temperatura_vozduha_s_datchika_gpxtpxatemp),
        checked = exportTemperature,
        onCheckedChange = { settings.setGpxExportTemperature(it) }
    )
    SettingSwitch(
        title = stringResource(R.string.ui_vysota),
        description = stringResource(R.string.ui_vysota_nad_urovnem_morya_ele),
        checked = exportAltitude,
        onCheckedChange = { settings.setGpxExportAltitude(it) }
    )
    SettingSwitch(
        title = stringResource(R.string.ui_skorost),
        description = stringResource(R.string.ui_skorost_v_tochke_treka_speed),
        checked = exportSpeed,
        onCheckedChange = { settings.setGpxExportSpeed(it) }
    )
    Spacer(Modifier.height(16.dp))
    Text(
        stringResource(R.string.share_plan_hint),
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
                Text(stringResource(R.string.restore_dialog_text))
            },
            confirmButton = {
                TextButton(onClick = {
                    val uri = restoreUri
                    restoreUri = null
                    if (uri != null) {
                        val input = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
                        if (input == null) {
                            Toast.makeText(context, context.getString(R.string.toast_open_file_failed), Toast.LENGTH_LONG).show()
                        } else {
                            workoutsViewModel.restoreBackup(input) { result ->
                                val message = if (result.ok) {
                                    when (result.scope) {
                                        BackupScope.SETTINGS -> context.getString(R.string.restore_settings_done)
                                        BackupScope.WORKOUTS ->
                                            context.getString(R.string.restore_workouts_done, result.recordingsAdded)
                                        else ->
                                            context.getString(R.string.restore_all_done, result.recordingsAdded)
                                    }
                                } else {
                                    result.error ?: context.getString(R.string.restore_failed)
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
            title = stringResource(R.string.ui_demorezhim_bez_datchika),
            description = stringResource(R.string.ui_simulyatsiya_pulsa_i_kadensa_dlya_proverki_prilo),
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
                Toast.makeText(context, context.getString(R.string.demo_unlocked), Toast.LENGTH_SHORT).show()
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
                        demoUnlocked -> stringResource(R.string.demo_unlocked)
                        versionTaps > 0 -> stringResource(R.string.demo_taps_left, DEMO_TAPS_REQUIRED - versionTaps)
                        else -> stringResource(R.string.app_name)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(versionName, style = MaterialTheme.typography.titleSmall)
        }
    }
    Spacer(Modifier.height(8.dp))
    Card(
        onClick = {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Gavabkv/rythm"))
                )
            }
        },
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.about_github_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    "github.com/Gavabkv/rythm",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
                Text(device.name ?: stringResource(R.string.sensor_unknown_device), style = MaterialTheme.typography.titleMedium)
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
        stringResource(R.string.hr_zones_formula),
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
        Text(stringResource(R.string.max_hr_format, HrZones.maxHrForAge(age)), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
    }
    SettingSwitch(
        title = stringResource(R.string.ui_zadat_zony_vruchnuyu),
        description = stringResource(R.string.ui_esli_vy_znaete_svoi_zony_luchshe_chem_po_formule),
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
                Text("${zone.number} · ${localizedZoneName(zone.number)}", style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f))
                Text("${zone.minBpm}–${zone.maxBpm}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}
