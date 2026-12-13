package com.example.pulse.ui

import androidx.compose.ui.res.stringResource
import com.example.pulse.R

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.pulse.HistoryViewModel
import com.example.pulse.PulseViewModel
import com.example.pulse.WorkoutsViewModel
import com.example.pulse.workout.quickRecordingWorkout

@Composable
fun PulseApp(pulseViewModel: PulseViewModel = viewModel()) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val workoutsViewModel: WorkoutsViewModel = viewModel(
        factory = WorkoutsViewModel.factory(app, pulseViewModel)
    )
    val historyViewModel: HistoryViewModel = viewModel()

    // Потоки монитора подписаны внутри MonitorTab: иначе каждый тик сенсоров
    // рекомпонует весь PulseApp, включая невидимые вкладки.
    val keepScreenOn by pulseViewModel.settings.keepScreenOn.collectAsStateWithLifecycle()
    val runner by workoutsViewModel.runner.collectAsStateWithLifecycle()
    val trackStyle by pulseViewModel.settings.trackStyle.collectAsStateWithLifecycle()
    val mapDimPercent by pulseViewModel.settings.mapDimPercent.collectAsStateWithLifecycle()
    val praiseWords by pulseViewModel.settings.voicePraiseWord.collectAsStateWithLifecycle()

    val corePermissions = remember { corePermissions() }
    var showOnboarding by rememberSaveable {
        mutableStateOf(
            corePermissions.any {
                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
        )
    }
    val onboardingLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        showOnboarding = false
        pulseViewModel.tryAutoConnect()
    }
    if (showOnboarding) {
        AlertDialog(
            onDismissRequest = { showOnboarding = false },
            title = { Text(stringResource(R.string.ui_nuzhny_razresheniya)) },
            text = {
                Text(stringResource(R.string.onboarding_text))
            },
            confirmButton = {
                TextButton(onClick = { onboardingLauncher.launch(corePermissions) }) {
                    Text(stringResource(R.string.ui_razreshit))
                }
            },
            dismissButton = {
                TextButton(onClick = { showOnboarding = false }) { Text(stringResource(R.string.ui_pozzhe)) }
            }
        )
    }

    val activity = context as? Activity
    LaunchedEffect(keepScreenOn) {
        val window = activity?.window ?: return@LaunchedEffect
        if (keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var tab by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    val settingsStateHolder = rememberSaveableStateHolder()

    var pendingQuickStart by rememberSaveable { mutableStateOf(false) }
    var warnQuickStart by rememberSaveable { mutableStateOf(false) }

    fun permissionGranted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    // Возврат из системных настроек с выданными разрешениями закрывает онбординг.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                corePermissions.all { permissionGranted(it) }
            ) {
                showOnboarding = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val quickRecordingName = stringResource(R.string.quick_recording_name)
    val quickRecordingIntervalName = stringResource(R.string.quick_recording_interval)

    fun startQuickRecording() {
        workoutsViewModel.start(quickRecordingWorkout(quickRecordingName, quickRecordingIntervalName))
        tab = 1
    }

    val quickStartLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val start = pendingQuickStart
        pendingQuickStart = false
        if (!start) return@rememberLauncherForActivityResult
        val btOk = Build.VERSION.SDK_INT < 31 ||
            permissionGranted(Manifest.permission.BLUETOOTH_CONNECT)
        if (!btOk && !permissionGranted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            warnQuickStart = true
        } else {
            startQuickRecording()
        }
    }

    fun requestQuickRecording() {
        val missing = corePermissions.filterNot { permissionGranted(it) }
        if (missing.isEmpty()) {
            startQuickRecording()
        } else {
            pendingQuickStart = true
            quickStartLauncher.launch(missing.toTypedArray())
        }
    }

    if (warnQuickStart) {
        AlertDialog(
            onDismissRequest = { warnQuickStart = false },
            title = { Text(stringResource(R.string.ui_net_dostupa_k_datchikam)) },
            text = {
                Text(stringResource(R.string.warn_no_sensors_text))
            },
            confirmButton = {
                TextButton(onClick = {
                    warnQuickStart = false
                    startQuickRecording()
                }) { Text(stringResource(R.string.ui_nachat)) }
            },
            dismissButton = {
                TextButton(onClick = { warnQuickStart = false }) { Text(stringResource(R.string.ui_otmena)) }
            }
        )
    }

    // Сводку после финиша не закрываем принудительно: пользователь сам
    // решает, когда вернуться к списку тренировок.
    val recovered by workoutsViewModel.recoveredRecordings.collectAsStateWithLifecycle()
    LaunchedEffect(recovered) {
        if (recovered.isNotEmpty()) historyViewModel.refresh()
    }
    if (recovered.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { workoutsViewModel.dismissRecoveredRecordings() },
            title = {
                Text(
                    if (recovered.size == 1) stringResource(R.string.recovered_title_one)
                    else stringResource(R.string.recovered_title_many)
                )
            },
            text = {
                Text(
                    stringResource(
                        R.string.recovered_text,
                        recovered.joinToString(", ") { it.workoutName }
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { workoutsViewModel.dismissRecoveredRecordings() }) {
                    Text(stringResource(R.string.ui_ponyatno))
                }
            }
        )
    }

    val updateController = (app as com.example.pulse.PulseApplication).updateController
    val updateState by updateController.state.collectAsStateWithLifecycle()
    val updateScope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(Unit) { updateController.checkOnLaunch() }
    when (val update = updateState) {
        is com.example.pulse.update.UpdateState.Available -> AlertDialog(
            onDismissRequest = { updateController.dismiss(update.info) },
            title = { Text(stringResource(R.string.update_available_title, update.info.versionName)) },
            text = {
                Text(
                    update.info.notes.ifBlank { stringResource(R.string.update_default_notes) },
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    updateScope.launch { updateController.download(update.info) }
                }) { Text(stringResource(R.string.update_now)) }
            },
            dismissButton = {
                TextButton(onClick = { updateController.dismiss(update.info) }) {
                    Text(stringResource(R.string.ui_pozzhe))
                }
            }
        )
        is com.example.pulse.update.UpdateState.Downloading -> AlertDialog(
            onDismissRequest = {},
            title = {
                Text(
                    stringResource(
                        R.string.update_downloading_format,
                        ((update.fraction ?: 0f) * 100).toInt()
                    )
                )
            },
            text = {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { update.fraction ?: 0f },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {}
        )
        is com.example.pulse.update.UpdateState.Downloaded -> AlertDialog(
            onDismissRequest = { updateController.dismiss(update.info) },
            title = { Text(stringResource(R.string.update_ready_title, update.info.versionName)) },
            text = { Text(stringResource(R.string.update_install_hint)) },
            confirmButton = {
                TextButton(onClick = { updateController.install(update.file) }) {
                    Text(stringResource(R.string.update_install))
                }
            },
            dismissButton = {
                TextButton(onClick = { updateController.dismiss(update.info) }) {
                    Text(stringResource(R.string.ui_pozzhe))
                }
            }
        )
        com.example.pulse.update.UpdateState.Failed -> AlertDialog(
            onDismissRequest = { updateController.acknowledgeFailure() },
            title = { Text(stringResource(R.string.update_failed_title)) },
            confirmButton = {
                TextButton(onClick = { updateController.acknowledgeFailure() }) {
                    Text(stringResource(R.string.ui_ponyatno))
                }
            }
        )
        else -> Unit
    }

    BackHandler(enabled = tab != 0) { tab = 0 }

    // Итоговая сводка — часть вкладки «Тренировки»: уходя с неё, тренировку закрываем,
    // чтобы при возврате открывался список, а не сводка завершённой тренировки.
    // Незаписанные данные при этом сохраняются (exit сам дописывает запись).
    LaunchedEffect(tab, runner?.finished) {
        if (tab != 1 && runner?.finished == true) workoutsViewModel.exit()
    }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.MonitorHeart, contentDescription = null) },
                    label = { Text(stringResource(R.string.ui_monitor)) }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Filled.FitnessCenter, contentDescription = null) },
                    label = { Text(stringResource(R.string.ui_trenirovki)) }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Filled.History, contentDescription = null) },
                    label = { Text(stringResource(R.string.ui_istoriya)) }
                )
                NavigationBarItem(
                    selected = tab == 3,
                    onClick = { tab = 3 },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text(stringResource(R.string.ui_nastroyki)) }
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .padding(horizontal = 16.dp)
                .padding(top = if (tab != 3) 12.dp else 0.dp)
        ) {
            when (tab) {
                0 -> MonitorTab(
                    pulseViewModel = pulseViewModel,
                    workoutsViewModel = workoutsViewModel,
                    recordingActive = runner != null,
                    onStartRecording = {
                        if (runner != null) tab = 1 else requestQuickRecording()
                    }
                )
                1 -> WorkoutsScreen(
                    pulseViewModel = pulseViewModel,
                    workoutsViewModel = workoutsViewModel
                )
                2 -> {
                    val ageForZones by pulseViewModel.settings.age.collectAsStateWithLifecycle()
                    val manualZones by pulseViewModel.settings.hrZonesManual.collectAsStateWithLifecycle()
                    val appLanguage by pulseViewModel.settings.appLanguage.collectAsStateWithLifecycle()
                    val hrZones = remember(ageForZones, manualZones) {
                        pulseViewModel.settings.hrZones()
                    }
                    val highlightPhrases = remember(appLanguage) {
                        pulseViewModel.settings.highlightPhrases()
                    }
                    HistoryScreen(
                        viewModel = historyViewModel,
                        hrZones = hrZones,
                        trackStyle = trackStyle,
                        mapDimPercent = mapDimPercent,
                        praiseWords = praiseWords,
                        highlightPhrases = highlightPhrases
                    )
                }
                else -> settingsStateHolder.SaveableStateProvider("settings") {
                    SettingsScreen(
                        viewModel = pulseViewModel,
                        workoutsViewModel = workoutsViewModel,
                        onRestored = { historyViewModel.refresh() }
                    )
                }
            }
        }
    }
}

/** Вкладка монитора: подписки на сенсоры живут здесь, а не в корне, чтобы тики не рекомпонули остальные вкладки. */
@Composable
private fun MonitorTab(
    pulseViewModel: PulseViewModel,
    workoutsViewModel: WorkoutsViewModel,
    recordingActive: Boolean,
    onStartRecording: () -> Unit
) {
    val bpm by pulseViewModel.bpm.collectAsStateWithLifecycle()
    val cadence by pulseViewModel.cadence.collectAsStateWithLifecycle()
    val speed by pulseViewModel.speed.collectAsStateWithLifecycle()
    val location by pulseViewModel.location.collectAsStateWithLifecycle()
    val connection by pulseViewModel.connection.collectAsStateWithLifecycle()
    val gpsEnabled by pulseViewModel.gpsEnabled.collectAsStateWithLifecycle()
    val ambientTemp by pulseViewModel.ambientTemp.collectAsStateWithLifecycle()
    val hrPoints by pulseViewModel.hrPoints.collectAsStateWithLifecycle()
    val cadencePoints by pulseViewModel.cadencePoints.collectAsStateWithLifecycle()
    val speedPoints by pulseViewModel.speedPoints.collectAsStateWithLifecycle()
    val showHr by pulseViewModel.settings.showHr.collectAsStateWithLifecycle()
    val showCadence by pulseViewModel.settings.showCadence.collectAsStateWithLifecycle()
    val showSpeed by pulseViewModel.settings.showSpeed.collectAsStateWithLifecycle()
    val showPace by pulseViewModel.settings.showPace.collectAsStateWithLifecycle()
    val showGraphs by pulseViewModel.settings.showGraphs.collectAsStateWithLifecycle()
    val track by workoutsViewModel.track.collectAsStateWithLifecycle()
    val trackStyle by pulseViewModel.settings.trackStyle.collectAsStateWithLifecycle()
    val mapDimPercent by pulseViewModel.settings.mapDimPercent.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        pulseViewModel.setMonitorVisible(true)
        onDispose { pulseViewModel.setMonitorVisible(false) }
    }
    MonitorLive(
        bpm = bpm,
        cadence = cadence,
        speed = speed,
        location = location,
        hrPoints = hrPoints,
        cadencePoints = cadencePoints,
        speedPoints = speedPoints,
        showHr = showHr,
        showCadence = showCadence,
        showSpeed = showSpeed,
        showPace = showPace,
        showGraphs = showGraphs,
        track = track,
        trackStyle = trackStyle,
        mapDimPercent = mapDimPercent,
        connection = connection,
        gpsEnabled = gpsEnabled,
        ambientTemp = ambientTemp,
        mapCamera = pulseViewModel.mapCamera,
        onMapCameraChange = { pulseViewModel.mapCamera = it },
        onToggleHr = { pulseViewModel.settings.setShowHr(!showHr) },
        onToggleCadence = { pulseViewModel.settings.setShowCadence(!showCadence) },
        onToggleSpeed = { pulseViewModel.settings.setShowSpeed(!showSpeed) },
        onTogglePace = { pulseViewModel.settings.setShowPace(!showPace) },
        recordingActive = recordingActive,
        onStartRecording = onStartRecording
    )
}