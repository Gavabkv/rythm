package com.example.pulse.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pulse.PulseViewModel
import com.example.pulse.WorkoutsViewModel
import com.example.pulse.workout.Workout

private sealed interface WorkoutsNav {
    data object List : WorkoutsNav
    data class Editor(val workoutId: String?) : WorkoutsNav
}

private val navSaver = Saver<WorkoutsNav, String>(
    save = { nav ->
        when (nav) {
            WorkoutsNav.List -> "list"
            is WorkoutsNav.Editor -> "editor:${nav.workoutId ?: ""}"
        }
    },
    restore = { raw ->
        if (raw == "list") WorkoutsNav.List
        else WorkoutsNav.Editor(raw.removePrefix("editor:").ifEmpty { null })
    }
)

@Composable
fun WorkoutsScreen(
    pulseViewModel: PulseViewModel,
    workoutsViewModel: WorkoutsViewModel
) {
    val context = LocalContext.current
    var nav by rememberSaveable(stateSaver = navSaver) { mutableStateOf<WorkoutsNav>(WorkoutsNav.List) }
    val workouts by workoutsViewModel.workouts.collectAsStateWithLifecycle()
    val runner by workoutsViewModel.runner.collectAsStateWithLifecycle()
    val plansSaveError by workoutsViewModel.plansSaveError.collectAsStateWithLifecycle()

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
    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    fun hasBt() = Build.VERSION.SDK_INT < 31 || granted(Manifest.permission.BLUETOOTH_CONNECT)
    fun hasLocation() = granted(Manifest.permission.ACCESS_FINE_LOCATION)

    var pendingRunId by rememberSaveable { mutableStateOf<String?>(null) }
    var warnRunId by rememberSaveable { mutableStateOf<String?>(null) }

    fun startWorkout(id: String) {
        workouts.find { it.id == id }?.let { workoutsViewModel.start(it) }
    }

    val runPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val id = pendingRunId ?: return@rememberLauncherForActivityResult
        pendingRunId = null
        if (!hasBt() && !hasLocation()) {
            warnRunId = id
        } else {
            startWorkout(id)
        }
    }

    if (runner != null) {
        WorkoutRunner(
            pulseViewModel = pulseViewModel,
            workoutsViewModel = workoutsViewModel,
            onExit = { workoutsViewModel.exit() }
        )
        return
    }

    BackHandler(enabled = nav is WorkoutsNav.Editor) { nav = WorkoutsNav.List }

    when (val current = nav) {
        WorkoutsNav.List -> WorkoutsList(
            workouts = workouts,
            onNew = { nav = WorkoutsNav.Editor(null) },
            onEdit = { nav = WorkoutsNav.Editor(it) },
            onRun = { id ->
                val missing = corePermissions.filterNot { granted(it) }
                when {
                    missing.isEmpty() -> startWorkout(id)
                    else -> {
                        pendingRunId = id
                        runPermissionLauncher.launch(missing.toTypedArray())
                    }
                }
            },
            onDelete = workoutsViewModel::delete,
            onExport = { id ->
                workouts.find { it.id == id }?.let { workout ->
                    workoutsViewModel.exportPlan(workout) { intent ->
                        if (intent == null) {
                            Toast.makeText(context, "Не удалось подготовить файл тренировки", Toast.LENGTH_LONG).show()
                        } else {
                            context.startActivity(Intent.createChooser(intent, "Поделиться тренировкой"))
                        }
                    }
                }
            },
            saveError = plansSaveError
        )
        is WorkoutsNav.Editor -> WorkoutEditor(
            workout = workouts.find { it.id == current.workoutId },
            onSave = {
                workoutsViewModel.save(it)
                nav = WorkoutsNav.List
            },
            onCancel = { nav = WorkoutsNav.List }
        )
    }

    val warnId = warnRunId
    if (warnId != null) {
        AlertDialog(
            onDismissRequest = { warnRunId = null },
            title = { Text("Нет доступа к датчикам") },
            text = {
                Text(
                    "Без разрешений на Bluetooth и геолокацию тренировка будет записана " +
                        "без пульса, каденса и GPS-трека. Всё равно начать?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    warnRunId = null
                    startWorkout(warnId)
                }) { Text("Начать") }
            },
            dismissButton = {
                TextButton(onClick = { warnRunId = null }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun WorkoutsList(
    workouts: List<Workout>,
    onNew: () -> Unit,
    onEdit: (String) -> Unit,
    onRun: (String) -> Unit,
    onDelete: (String) -> Unit,
    onExport: (String) -> Unit,
    saveError: String?
) {
    var deleteId by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        LazyColumn(Modifier.weight(1f)) {
            items(workouts, key = { it.id }) { workout ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(workout.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                intervalsLabel(workout.intervals.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onExport(workout.id) }, modifier = Modifier.size(40.dp)) {
                            Icon(
                                Icons.Filled.Share,
                                contentDescription = "Поделиться тренировкой",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onRun(workout.id) }, modifier = Modifier.size(40.dp)) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "Запустить",
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        IconButton(onClick = { onEdit(workout.id) }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Filled.Edit, contentDescription = "Редактировать")
                        }
                        IconButton(onClick = { deleteId = workout.id }, modifier = Modifier.size(40.dp)) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "Удалить",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            if (workouts.isEmpty()) {
                item {
                    Text(
                        "Тренировок пока нет. Создайте первую.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = onNew, modifier = Modifier.fillMaxWidth()) {
            Text("Создать план тренировки")
        }
    }

    val toDelete = workouts.find { it.id == deleteId }
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text("Удалить тренировку?") },
            text = { Text(toDelete.name) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(toDelete.id)
                    deleteId = null
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { deleteId = null }) { Text("Отмена") }
            }
        )
    }
}

private fun intervalsLabel(count: Int): String {
    val mod10 = count % 10
    val mod100 = count % 100
    val word = when {
        mod10 == 1 && mod100 != 11 -> "интервал"
        mod10 in 2..4 && mod100 !in 12..14 -> "интервала"
        else -> "интервалов"
    }
    return "$count $word"
}