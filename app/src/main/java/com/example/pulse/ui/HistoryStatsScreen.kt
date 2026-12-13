package com.example.pulse.ui

import androidx.compose.ui.res.stringResource
import com.example.pulse.R

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.AvTimer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.pulse.HistoryEntry
import com.example.pulse.workout.ActivityRecord
import com.example.pulse.workout.HistoryStats
import com.example.pulse.workout.PaceFormat
import com.example.pulse.workout.RuNumerals
import com.example.pulse.workout.PeriodProgress
import com.example.pulse.workout.PeriodTotals
import com.example.pulse.workout.durationText
import com.example.pulse.workout.durationTile
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val NegativeDelta = Color(0xFFF0616D)
private val RussianLocale = Locale("ru")

internal fun HistoryEntry.toActivityRecord(): ActivityRecord = ActivityRecord(
    startedAt = startedAt,
    distanceMeters = stats.total.distanceMeters,
    elapsedMs = stats.total.elapsedMs,
    avgHr = stats.total.avgHr,
    avgCadence = stats.total.avgCadence
)

@Composable
fun HistoryStatsScreen(entries: List<HistoryEntry>, onBack: () -> Unit) {
    val nowMs = remember { System.currentTimeMillis() }
    val zone = remember { ZoneId.systemDefault() }
    val records = remember(entries) { entries.map { it.toActivityRecord() } }
    val overall = remember(records) { HistoryStats.totals(records) }
    val months = remember(records) { HistoryStats.byMonth(records, zone, nowMs) }
    val years = remember(records) { HistoryStats.byYear(records, zone, nowMs) }
    // В списках пропуски без тренировок не показываем: текущий период остаётся всегда.
    val visibleMonths = remember(months) {
        months.filterIndexed { index, month -> index == 0 || month.totals.workouts > 0 }
    }
    val visibleYears = remember(years) {
        years.filterIndexed { index, year -> index == 0 || year.totals.workouts > 0 }
    }
    val monthProgress = remember(records) { HistoryStats.monthProgress(records, zone, nowMs) }
    val yearProgress = remember(records) { HistoryStats.yearProgress(records, zone, nowMs) }
    val maxMonthDistance = visibleMonths.maxOfOrNull { it.totals.distanceMeters } ?: 0.0
    val maxYearDistance = visibleYears.maxOfOrNull { it.totals.distanceMeters } ?: 0.0

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.ui_nazad))
            }
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.ui_statistika), style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            if (entries.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.stats_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                return@LazyColumn
            }

            item {
            StatsSectionTitle(stringResource(R.string.stats_all_time))
            Row {
                MiniMetric(
                    Modifier.weight(1f),
                    stringResource(R.string.stats_distance),
                    PaceFormat.decimal(overall.distanceKm, 2),
                    stringResource(R.string.unit_km),
                    icon = Icons.Filled.Straighten
                )
                Spacer(Modifier.width(8.dp))
                val time = durationTile(overall.elapsedMs, stringResource(R.string.unit_minute_short))
                MiniMetric(Modifier.weight(1f), stringResource(R.string.stats_time), time.first, time.second, icon = Icons.Filled.Timer)
                Spacer(Modifier.width(8.dp))
                MiniMetric(
                    Modifier.weight(1f),
                    stringResource(R.string.stats_workouts),
                    overall.workouts.toString(),
                    stringResource(R.string.unit_pieces),
                    icon = Icons.Filled.FitnessCenter
                )
                Spacer(Modifier.width(8.dp))
                MiniMetric(
                    Modifier.weight(1f),
                    stringResource(R.string.ui_temp),
                    PaceFormat.paceValue(overall.avgPaceSecPerKm),
                    stringResource(R.string.unit_pace),
                    icon = Icons.Filled.AvTimer
                )
            }
            Spacer(Modifier.height(8.dp))
            Row {
                MiniMetric(
                    Modifier.weight(1f),
                    stringResource(R.string.ui_skorost),
                    PaceFormat.speedValue(overall.avgSpeedKmh),
                    stringResource(R.string.unit_kmh),
                    icon = Icons.Filled.Speed
                )
                Spacer(Modifier.width(8.dp))
                MiniMetric(
                    Modifier.weight(1f),
                    stringResource(R.string.ui_puls),
                    overall.avgHr?.toString() ?: "—",
                    if (overall.avgHr != null) stringResource(R.string.unit_bpm) else null,
                    icon = Icons.Filled.Favorite
                )
                Spacer(Modifier.width(8.dp))
                MiniMetric(
                    Modifier.weight(1f),
                    stringResource(R.string.ui_kadens),
                    overall.avgCadence?.toString() ?: "—",
                    if (overall.avgCadence != null) stringResource(R.string.unit_spm) else null,
                    icon = Icons.AutoMirrored.Filled.DirectionsRun
                )
                Spacer(Modifier.width(8.dp))
                MiniMetric(
                    Modifier.weight(1f),
                    stringResource(R.string.stats_avg_distance),
                    overall.avgDistanceKm?.let { PaceFormat.decimal(it, 2) } ?: "—",
                    if (overall.avgDistanceKm != null) stringResource(R.string.unit_km) else null,
                    icon = Icons.Filled.Route
                )
            }
        }

        item {
            StatsSectionTitle(stringResource(R.string.stats_this_month, monthTitle(months.first().year, months.first().month)))
            PeriodTiles(monthProgress.current)
            Spacer(Modifier.height(6.dp))
            ProgressComparison(monthProgress, stringResource(R.string.stats_last_month))
        }

        item {
            StatsSectionTitle(stringResource(R.string.stats_this_year, months.first().year))
            PeriodTiles(yearProgress.current)
            Spacer(Modifier.height(6.dp))
            ProgressComparison(yearProgress, stringResource(R.string.stats_last_year))
        }

        item { StatsSectionTitle(stringResource(R.string.stats_by_months)) }
        itemsIndexed(visibleMonths, key = { _, month -> "m${month.year}-${month.month}" }) { index, month ->
            PeriodRow(
                title = monthTitle(month.year, month.month),
                totals = month.totals,
                maxDistanceMeters = maxMonthDistance,
                deltaPercent = deltaTo(month.totals, visibleMonths.getOrNull(index + 1)?.totals)
            )
        }

        item { StatsSectionTitle(stringResource(R.string.stats_by_years)) }
        itemsIndexed(visibleYears, key = { _, year -> "y${year.year}" }) { index, year ->
            PeriodRow(
                title = year.year.toString(),
                totals = year.totals,
                maxDistanceMeters = maxYearDistance,
                deltaPercent = deltaTo(year.totals, visibleYears.getOrNull(index + 1)?.totals)
            )
        }
        }
    }
}

@Composable
private fun StatsSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)
    )
}

@Composable
private fun PeriodTiles(totals: PeriodTotals) {
    Row {
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.stats_distance),
            PaceFormat.decimal(totals.distanceKm, 2),
            stringResource(R.string.unit_km),
            icon = Icons.Filled.Straighten
        )
        Spacer(Modifier.width(8.dp))
        val time = durationTile(totals.elapsedMs, stringResource(R.string.unit_minute_short))
        MiniMetric(Modifier.weight(1f), stringResource(R.string.stats_time), time.first, time.second, icon = Icons.Filled.Timer)
        Spacer(Modifier.width(8.dp))
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.stats_workouts),
            totals.workouts.toString(),
            stringResource(R.string.unit_pieces),
            icon = Icons.Filled.FitnessCenter
        )
        Spacer(Modifier.width(8.dp))
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.ui_temp),
            PaceFormat.paceValue(totals.avgPaceSecPerKm),
            stringResource(R.string.unit_pace),
            icon = Icons.Filled.AvTimer
        )
    }
}

@Composable
private fun ProgressComparison(progress: PeriodProgress, previousLabel: String) {
    val previous = progress.previous
    val previousText = if (previous.workouts == 0) {
        stringResource(R.string.stats_prev_none, previousLabel)
    } else {
        stringResource(
            R.string.stats_prev_format,
            previousLabel,
            PaceFormat.decimal(previous.distanceKm, 2),
            workoutsLabel(
                previous.workouts,
                stringResource(R.string.workout_word_one),
                stringResource(R.string.workout_word_few),
                stringResource(R.string.workout_word_many)
            ),
            PaceFormat.paceText(previous.avgPaceSecPerKm, stringResource(R.string.unit_pace))
        )
    }
    Text(
        previousText,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    val positiveColor = MaterialTheme.colorScheme.tertiary
    val neutralColor = MaterialTheme.colorScheme.onSurfaceVariant
    val distanceDelta = progress.distanceDeltaPercent
    val paceDelta = progress.paceDeltaSec
    if (distanceDelta == null && paceDelta == null) {
        Text(
            stringResource(R.string.stats_no_dynamics),
            style = MaterialTheme.typography.bodySmall,
            color = neutralColor
        )
        return
    }
    val text = buildAnnotatedString {
        fun part(label: String, color: Color) {
            if (length > 0) append("  ·  ")
            withStyle(SpanStyle(color = color, fontWeight = FontWeight.Medium)) { append(label) }
        }
        distanceDelta?.let { d ->
            val label = when {
                d > 0 -> stringResource(R.string.stats_distance_up, d)
                d < 0 -> stringResource(R.string.stats_distance_down, d)
                else -> stringResource(R.string.stats_distance_same)
            }
            part(label, when {
                d > 0 -> positiveColor
                d < 0 -> NegativeDelta
                else -> neutralColor
            })
        }
        paceDelta?.let { p ->
            val label = when {
                p > 0 -> stringResource(R.string.stats_pace_faster, p)
                p < 0 -> stringResource(R.string.stats_pace_slower, -p)
                else -> stringResource(R.string.stats_pace_same)
            }
            part(label, when {
                p > 0 -> positiveColor
                p < 0 -> NegativeDelta
                else -> neutralColor
            })
        }
    }
    Text(text, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun PeriodRow(
    title: String,
    totals: PeriodTotals,
    maxDistanceMeters: Double,
    deltaPercent: Int?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        androidx.compose.foundation.layout.Column(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (totals.workouts == 0) {
                    Text(
                        "—",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        stringResource(R.string.km_value_format, PaceFormat.decimal(totals.distanceKm, 2)),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (deltaPercent != null) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (deltaPercent > 0) "+$deltaPercent %" else "$deltaPercent %",
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                deltaPercent > 0 -> MaterialTheme.colorScheme.tertiary
                                deltaPercent < 0 -> NegativeDelta
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                if (totals.workouts == 0) {
                    stringResource(R.string.stats_no_workouts)
                } else {
                    stringResource(
                        R.string.period_subtitle_format,
                        workoutsLabel(
                            totals.workouts,
                            stringResource(R.string.workout_word_one),
                            stringResource(R.string.workout_word_few),
                            stringResource(R.string.workout_word_many)
                        ),
                        durationText(totals.elapsedMs, stringResource(R.string.unit_minute_short)),
                        PaceFormat.paceText(totals.avgPaceSecPerKm, stringResource(R.string.unit_pace))
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(3.dp))
            ) {
                val fraction = if (maxDistanceMeters > 0) {
                    (totals.distanceMeters / maxDistanceMeters).toFloat().coerceIn(0f, 1f)
                } else {
                    0f
                }
                if (fraction > 0f) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp))
                    )
                }
            }
        }
    }
}

private fun deltaTo(current: PeriodTotals, previous: PeriodTotals?): Int? {
    if (previous == null || previous.distanceMeters < 100.0) return null
    return ((current.distanceMeters - previous.distanceMeters) / previous.distanceMeters * 100).roundToInt()
}

private fun monthTitle(year: Int, month: Int): String {
    val name = Month.of(month).getDisplayName(TextStyle.FULL_STANDALONE, java.util.Locale.getDefault())
    return name.replaceFirstChar { it.titlecase(java.util.Locale.getDefault()) } + " " + year
}

internal fun workoutsLabel(
    count: Int,
    one: String = "тренировка",
    few: String = "тренировки",
    many: String = "тренировок"
): String = "$count ${RuNumerals.pluralForm(count, one, few, many)}"
