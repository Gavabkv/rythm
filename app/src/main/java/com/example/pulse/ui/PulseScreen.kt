package com.example.pulse.ui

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.pulse.HistoryViewModel
import com.example.pulse.PulseViewModel
import com.example.pulse.WorkoutsViewModel

@Composable
fun PulseApp(pulseViewModel: PulseViewModel = viewModel()) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val workoutsViewModel: WorkoutsViewModel = viewModel(
        factory = WorkoutsViewModel.factory(app, pulseViewModel)
    )
    val historyViewModel: HistoryViewModel = viewModel()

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
    val keepScreenOn by pulseViewModel.settings.keepScreenOn.collectAsStateWithLifecycle()
    val showHr by pulseViewModel.settings.showHr.collectAsStateWithLifecycle()
    val showCadence by pulseViewModel.settings.showCadence.collectAsStateWithLifecycle()
    val showSpeed by pulseViewModel.settings.showSpeed.collectAsStateWithLifecycle()
    val showPace by pulseViewModel.settings.showPace.collectAsStateWithLifecycle()
    val showGraphs by pulseViewModel.settings.showGraphs.collectAsStateWithLifecycle()
    val track by workoutsViewModel.track.collectAsStateWithLifecycle()
    val trackStyle by pulseViewModel.settings.trackStyle.collectAsStateWithLifecycle()
    val mapDimPercent by pulseViewModel.settings.mapDimPercent.collectAsStateWithLifecycle()

    val corePermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= 31) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }.toTypedArray()
    }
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
            title = { Text("Нужны разрешения") },
            text = {
                Text(
                    "Для подключения к датчику пульса и записи GPS-трека разрешите Bluetooth и геолокацию. " +
                        "Уведомления нужны только для фонового режима тренировки — их можно разрешить позже в настройках."
                )
            },
            confirmButton = {
                TextButton(onClick = { onboardingLauncher.launch(corePermissions) }) {
                    Text("Разрешить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOnboarding = false }) { Text("Позже") }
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

    var tab by rememberSaveable { mutableStateOf(0) }
    var historyOpenFile by rememberSaveable { mutableStateOf<String?>(null) }
    val settingsStateHolder = rememberSaveableStateHolder()

    val savedFile by workoutsViewModel.savedFile.collectAsStateWithLifecycle()
    LaunchedEffect(savedFile) {
        val file = savedFile ?: return@LaunchedEffect
        historyOpenFile = file.name
        tab = 2
    }

    BackHandler(enabled = tab != 0) { tab = 0 }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.MonitorHeart, contentDescription = null) },
                    label = { Text("Монитор") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Filled.FitnessCenter, contentDescription = null) },
                    label = { Text("Тренировки") }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Filled.History, contentDescription = null) },
                    label = { Text("История") }
                )
                NavigationBarItem(
                    selected = tab == 3,
                    onClick = { tab = 3 },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text("Настройки") }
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
                0 -> {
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
                        onToggleHr = { pulseViewModel.settings.setShowHr(!showHr) },
                        onToggleCadence = { pulseViewModel.settings.setShowCadence(!showCadence) },
                        onToggleSpeed = { pulseViewModel.settings.setShowSpeed(!showSpeed) },
                        onTogglePace = { pulseViewModel.settings.setShowPace(!showPace) }
                    )
                }
                1 -> WorkoutsScreen(
                    pulseViewModel = pulseViewModel,
                    workoutsViewModel = workoutsViewModel
                )
                2 -> HistoryScreen(
                    viewModel = historyViewModel,
                    hrZones = pulseViewModel.settings.hrZones(),
                    trackStyle = trackStyle,
                    mapDimPercent = mapDimPercent,
                    openFileName = historyOpenFile,
                    onOpened = { historyOpenFile = null }
                )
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