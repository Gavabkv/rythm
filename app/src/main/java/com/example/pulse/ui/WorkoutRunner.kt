package com.example.pulse.ui

import androidx.compose.ui.res.stringResource
import com.example.pulse.R

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pulse.PulseViewModel
import com.example.pulse.RecordingState
import com.example.pulse.WorkoutsViewModel
import com.example.pulse.workout.Guidance
import com.example.pulse.workout.GuidanceKind
import com.example.pulse.workout.PaceFormat
import com.example.pulse.workout.WorkoutGuidance
import com.example.pulse.workout.describe
import com.example.pulse.workout.durationDescription

@Composable
fun WorkoutRunner(
    pulseViewModel: PulseViewModel,
    workoutsViewModel: WorkoutsViewModel,
    onExit: () -> Unit
) {
    val runner by workoutsViewModel.runner.collectAsStateWithLifecycle()
    val now by workoutsViewModel.now.collectAsStateWithLifecycle()
    val recording by workoutsViewModel.recording.collectAsStateWithLifecycle()
    val saving by workoutsViewModel.saving.collectAsStateWithLifecycle()
    val recordingError by workoutsViewModel.recordingError.collectAsStateWithLifecycle()
    val stats by workoutsViewModel.stats.collectAsStateWithLifecycle()
    val zoneTimes by workoutsViewModel.zoneTimes.collectAsStateWithLifecycle()
    val bpm by pulseViewModel.bpm.collectAsStateWithLifecycle()
    val cadence by pulseViewModel.cadence.collectAsStateWithLifecycle()
    val speed by pulseViewModel.speed.collectAsStateWithLifecycle()
    val appLanguage by pulseViewModel.settings.appLanguage.collectAsStateWithLifecycle()
    val guidancePhrases = androidx.compose.runtime.remember(appLanguage) {
        pulseViewModel.settings.guidancePhrases()
    }
    val intervalGoalPhrases = androidx.compose.runtime.remember(appLanguage) {
        pulseViewModel.settings.intervalGoalPhrases()
    }
    val durationLabelTemplate = stringResource(R.string.duration_label_format)
    val untilButtonText = stringResource(R.string.editor_until_button)
    val bpmUnitText = stringResource(R.string.unit_bpm)
    val paceUnitText = stringResource(R.string.unit_pace)
    val speedUnitText = stringResource(R.string.unit_kmh)

    var showFinishDialog by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        pulseViewModel.setRunnerVisible(true)
        onDispose { pulseViewModel.setRunnerVisible(false) }
    }

    val state = runner ?: return

    Column(
        Modifier
            .fillMaxSize()
            .padding(vertical = 8.dp)
    ) {
        if (state.finished) {
            Spacer(Modifier.height(24.dp))
            Text(
                stringResource(R.string.workout_finished),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            TotalsRow(stats.total)
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                AverageMetrics(stats.total)
                Spacer(Modifier.height(12.dp))
                SplitsTable(stats, live = false)
                if (zoneTimes.any { it.seconds > 0 }) {
                    Spacer(Modifier.height(16.dp))
                    ZoneTimesCard(zoneTimes)
                }
                Spacer(Modifier.height(16.dp))
                when (val rec = recording) {
                    is RecordingState.Prompt -> Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(stringResource(R.string.ui_sohranit_trenirovku), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.runner_samples_info, rec.samples),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            Row {
                                Button(
                                    onClick = workoutsViewModel::saveRecording,
                                    enabled = !saving,
                                    modifier = Modifier.weight(1f)
                                ) { Text(stringResource(R.string.ui_sohranit)) }
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = { showDiscardDialog = true },
                                    enabled = !saving,
                                    modifier = Modifier.weight(1f)
                                ) { Text(stringResource(R.string.ui_ne_sohranyat)) }
                            }
                        }
                    }
                    RecordingState.Saved -> Text(
                        stringResource(R.string.runner_saved),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    RecordingState.Discarded -> Text(
                        stringResource(R.string.runner_not_saved),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    RecordingState.Idle -> {}
                }
                if (saving) {
                    Text(stringResource(R.string.ui_sohranenie_trenirovki), style = MaterialTheme.typography.bodyMedium)
                }
                recordingError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    if (recording is RecordingState.Prompt) showExitDialog = true else onExit()
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.ui_k_spisku_trenirovok))
            }
        } else if (state.workout.intervals.getOrNull(state.index) == null) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    stringResource(R.string.runner_damaged),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = onExit, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ui_k_spisku_trenirovok))
                }
            }
        } else {
            val interval = state.workout.intervals[state.index]
            val intervalElapsedSec = ((now - state.intervalStartedAt) / 1000).toInt().coerceAtLeast(0)
            // исключённый блок (разминка/заминка): только название + таймер, без показателей/цели/сплитов
            val excludedFromStats = state.workout.isExcludedFromStats(state.index)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            state.workout.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        val repeat = state.workout.repeatInfo(state.index)
                        Text(
                            if (repeat != null) {
                                stringResource(R.string.runner_repeat_format, repeat.first, repeat.second, state.index + 1, state.workout.intervals.size)
                            } else {
                                stringResource(R.string.runner_interval_format, state.index + 1, state.workout.intervals.size)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(interval.name, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (excludedFromStats) {
                            interval.durationDescription(durationLabelTemplate, untilButtonText)
                        } else {
                            listOfNotNull(
                                interval.goal?.describe(
                                    phrases = intervalGoalPhrases,
                                    hrUnit = " $bpmUnitText",
                                    paceUnit = " $paceUnitText",
                                    speedUnit = " $speedUnitText"
                                ),
                                interval.durationDescription(durationLabelTemplate, untilButtonText)
                            ).joinToString(" · ")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (excludedFromStats) {
                // исключённый блок — только таймер; для «до нажатия кнопки» показываем прошедшее время
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    val duration = interval.durationSeconds
                    HeaderTimer(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        if (duration != null) stringResource(R.string.timer_remaining) else stringResource(R.string.stats_time),
                        PaceFormat.format(
                            if (duration != null) (duration - intervalElapsedSec).coerceAtLeast(0)
                            else intervalElapsedSec
                        )
                    )
                }
            } else {
            // Общие показатели тренировки — крупно: ради них чаще всего и смотрят экран.
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    HeaderTimer(
                        Modifier.weight(1f),
                        stringResource(R.string.stats_time),
                        PaceFormat.format((stats.total.elapsedMs / 1000).toInt())
                    )
                    HeaderTimer(
                        Modifier.weight(1f),
                        stringResource(R.string.runner_distance_label),
                        PaceFormat.decimal(stats.total.distanceMeters / 1000.0, 2)
                    )
                    interval.durationSeconds?.let { duration ->
                        HeaderTimer(
                            Modifier.weight(1f),
                            stringResource(R.string.timer_remaining),
                            PaceFormat.format((duration - intervalElapsedSec).coerceAtLeast(0))
                        )
                    }
                }
            }
            }
            Spacer(Modifier.height(12.dp))

            val freshSpeed = speed
                ?.takeIf { now - it.timestampMs <= WorkoutsViewModel.SPEED_MAX_AGE_MS }
            val freshPace = freshSpeed?.paceSecPerKm
            if (!excludedFromStats) {
                if (state.paused) {
                    PauseBanner(auto = state.autoPaused)
                } else {
                    GuidanceCard(
                        WorkoutGuidance.forGoal(
                            interval.goal, bpm, freshPace, freshSpeed?.speedKmh,
                            guidancePhrases
                        )
                    )
                }
                Spacer(Modifier.height(12.dp))

                Row {
                    MiniMetric(Modifier.weight(1f), stringResource(R.string.ui_puls), bpm?.toString() ?: "—", stringResource(R.string.unit_bpm))
                    Spacer(Modifier.width(4.dp))
                    MiniMetric(Modifier.weight(1f), stringResource(R.string.ui_kadens), cadence?.toString() ?: "—", stringResource(R.string.unit_spm))
                    Spacer(Modifier.width(4.dp))
                    MiniMetric(Modifier.weight(1f), stringResource(R.string.ui_temp), PaceFormat.paceValue(freshPace), stringResource(R.string.unit_pace))
                    Spacer(Modifier.width(4.dp))
                    MiniMetric(Modifier.weight(1f), stringResource(R.string.ui_skorost), PaceFormat.speedValue(freshSpeed?.speedKmh), stringResource(R.string.unit_kmh))
                }

                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    AverageMetrics(stats.total)
                    Spacer(Modifier.height(12.dp))
                    SplitsTable(stats, live = true)
                }
                Spacer(Modifier.height(8.dp))
            } else {
                Spacer(Modifier.height(8.dp))
            }
            Row {
                OutlinedButton(
                    onClick = workoutsViewModel::togglePause,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (state.paused) stringResource(R.string.btn_resume) else stringResource(R.string.ui_pauza))
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = workoutsViewModel::advance,
                    enabled = state.index + 1 < state.workout.intervals.size,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.ui_zavershit_interval))
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showFinishDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.ui_zavershit_trenirovku))
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showFinishDialog) {
        AlertDialog(
            onDismissRequest = { showFinishDialog = false },
            title = { Text(stringResource(R.string.ui_zavershit_trenirovku_2)) },
            text = { Text(stringResource(R.string.ui_trenirovka_budet_ostanovlena_i_otkroetsya_itogov)) },
            confirmButton = {
                TextButton(onClick = {
                    showFinishDialog = false
                    workoutsViewModel.finish()
                }) { Text(stringResource(R.string.ui_zavershit)) }
            },
            dismissButton = {
                TextButton(onClick = { showFinishDialog = false }) { Text(stringResource(R.string.ui_otmena)) }
            }
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(stringResource(R.string.ui_ne_sohranyat_trenirovku)) },
            text = { Text(stringResource(R.string.ui_zapis_budet_udalena_bez_vozmozhnosti_vosstanovle)) },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    workoutsViewModel.discardRecording()
                    onExit()
                }) { Text(stringResource(R.string.ui_ne_sohranyat)) }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text(stringResource(R.string.ui_otmena)) }
            }
        )
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text(stringResource(R.string.ui_sohranit_trenirovku)) },
            text = { Text(stringResource(R.string.ui_zapis_eshchyo_ne_sohranena_sohranit_eyo_pered_vy)) },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false
                    workoutsViewModel.saveRecording()
                    onExit()
                }) { Text(stringResource(R.string.ui_sohranit_i_vyyti)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showExitDialog = false
                        workoutsViewModel.discardRecording()
                        onExit()
                    }) { Text(stringResource(R.string.ui_vyyti_bez_sohraneniya)) }
                    TextButton(onClick = { showExitDialog = false }) { Text(stringResource(R.string.ui_otmena)) }
                }
            }
        )
    }
}

@Composable
private fun HeaderTimer(modifier: Modifier = Modifier, label: String, value: String) {
    Column(modifier) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            fontSize = 30.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun GuidanceCard(guidance: Guidance) {
    val accent = when (guidance.kind) {
        GuidanceKind.IN_ZONE -> MaterialTheme.colorScheme.tertiary
        GuidanceKind.TOO_FAST -> MaterialTheme.colorScheme.primary
        GuidanceKind.TOO_SLOW -> Color(0xFFFFA657)
        GuidanceKind.NO_DATA, GuidanceKind.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.15f))
    ) {
        Text(
            guidance.text,
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.titleMedium,
            color = accent
        )
    }
}

@Composable
private fun PauseBanner(auto: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.15f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                if (auto) stringResource(R.string.pause_auto_title) else stringResource(R.string.ui_pauza),
                style = MaterialTheme.typography.titleMedium,
                color = accent
            )
            Text(
                if (auto) stringResource(R.string.pause_auto_text)
                else stringResource(R.string.pause_manual_text),
                style = MaterialTheme.typography.bodySmall,
                color = accent
            )
        }
    }
}

