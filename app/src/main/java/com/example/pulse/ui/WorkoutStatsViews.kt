package com.example.pulse.ui

import androidx.compose.ui.res.stringResource
import com.example.pulse.R

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.AvTimer
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulse.workout.PaceFormat
import com.example.pulse.workout.SegmentView
import com.example.pulse.workout.WorkoutStatsSnapshot
import com.example.pulse.workout.ZoneTime

@Composable
fun TotalsRow(segment: SegmentView) {
    Row {
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.stats_time),
            PaceFormat.format((segment.elapsedMs / 1000).toInt()),
            icon = Icons.Filled.Timer
        )
        Spacer(Modifier.width(8.dp))
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.stats_distance),
            PaceFormat.decimal(segment.distanceMeters / 1000.0, 2),
            stringResource(R.string.unit_km),
            icon = Icons.Filled.Straighten
        )
        Spacer(Modifier.width(8.dp))
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.ui_temp),
            PaceFormat.paceValue(segment.avgPaceSecPerKm),
            stringResource(R.string.unit_pace),
            icon = Icons.Filled.AvTimer
        )
        Spacer(Modifier.width(8.dp))
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.ui_skorost),
            PaceFormat.speedValue(segment.avgSpeedKmh),
            stringResource(R.string.unit_kmh),
            icon = Icons.Filled.Speed
        )
    }
}

@Composable
fun AverageMetrics(segment: SegmentView) {
    Row {
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.stats_avg_hr),
            segment.avgHr?.toString() ?: "—",
            if (segment.avgHr != null) stringResource(R.string.unit_bpm) else null,
            icon = Icons.Filled.Favorite
        )
        Spacer(Modifier.width(8.dp))
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.stats_avg_cadence),
            segment.avgCadence?.toString() ?: "—",
            if (segment.avgCadence != null) stringResource(R.string.unit_spm) else null,
            icon = Icons.AutoMirrored.Filled.DirectionsRun
        )
        Spacer(Modifier.width(8.dp))
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.stats_max),
            PaceFormat.speedValue(segment.maxSpeedKmh),
            stringResource(R.string.unit_kmh),
            icon = Icons.Filled.Bolt
        )
        Spacer(Modifier.width(8.dp))
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.stats_moving_avg),
            PaceFormat.speedValue(segment.avgMovingSpeedKmh),
            stringResource(R.string.unit_kmh),
            icon = Icons.Filled.TrendingUp
        )
    }
}

@Composable
fun SplitsTable(stats: WorkoutStatsSnapshot, live: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.splits_title),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        if (live) {
            Text(
                stringResource(R.string.current_km_format, stats.currentKmNumber, stats.currentKm.distanceMeters.toInt()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    Spacer(Modifier.height(4.dp))
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(8.dp)) {
            SplitRow(
                stringResource(R.string.split_km_header),
                stringResource(R.string.stats_time),
                stringResource(R.string.ui_puls),
                stringResource(R.string.ui_kadens),
                stringResource(R.string.ui_temp),
                stringResource(R.string.ui_skorost),
                header = true
            )
            val current = stats.currentKm
            if (current.elapsedMs > 0 || current.distanceMeters > 0) {
                SplitRow(
                    stats.currentKmNumber.toString(),
                    PaceFormat.format((current.elapsedMs / 1000).toInt()),
                    current.avgHr?.toString() ?: "—",
                    current.avgCadence?.toString() ?: "—",
                    PaceFormat.paceValue(current.avgPaceSecPerKm),
                    PaceFormat.speedValue(current.avgSpeedKmh),
                    highlight = live
                )
            }
            for (split in stats.splits.asReversed()) {
                SplitRow(
                    split.number.toString(),
                    PaceFormat.format((split.stats.elapsedMs / 1000).toInt()),
                    split.stats.avgHr?.toString() ?: "—",
                    split.stats.avgCadence?.toString() ?: "—",
                    PaceFormat.paceValue(split.stats.avgPaceSecPerKm),
                    PaceFormat.speedValue(split.stats.avgSpeedKmh)
                )
            }
        }
    }
}

@Composable
private fun SplitRow(
    km: String,
    time: String,
    hr: String,
    cadence: String,
    pace: String,
    speed: String,
    header: Boolean = false,
    highlight: Boolean = false
) {
    val style = if (header) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall
    val color = when {
        header -> MaterialTheme.colorScheme.onSurfaceVariant
        highlight -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (highlight) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                else Modifier
            )
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(km, Modifier.width(36.dp), style = style, color = color)
        Text(time, Modifier.width(56.dp), style = style, color = color)
        Text(hr, Modifier.width(48.dp), style = style, color = color)
        Text(cadence, Modifier.width(56.dp), style = style, color = color)
        Text(pace, Modifier.width(56.dp), style = style, color = color)
        Text(speed, Modifier.width(56.dp), style = style, color = color)
    }
}

@Composable
fun MiniMetric(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    unit: String? = null,
    icon: ImageVector? = null
) {
    val iconPainter = icon?.let { rememberVectorPainter(it) }
    val iconTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .wrapContentHeight(Alignment.CenterVertically)
                // Иконка-водяной знак рисуется фоном: она крупнее плитки,
                // свисает к правому нижнему углу и обрезается краем карточки,
                // но не участвует в раскладке — текст остаётся по центру.
                .drawBehind {
                    val painter = iconPainter ?: return@drawBehind
                    val side = 64.dp.toPx()
                    val overflow = side * 0.22f
                    translate(
                        left = size.width - side + overflow,
                        top = size.height - side + overflow
                    ) {
                        with(painter) {
                            draw(Size(side, side), colorFilter = ColorFilter.tint(iconTint))
                        }
                    }
                }
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Row {
                Text(
                    value,
                    modifier = Modifier.alignByBaseline(),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                if (unit != null) {
                    Spacer(Modifier.width(3.dp))
                    Text(
                        unit,
                        modifier = Modifier.alignByBaseline(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

fun formatDistance(meters: Double, kmUnit: String = "км"): String =
    "${PaceFormat.decimal(meters / 1000.0, 2)} $kmUnit"

@Composable
fun localizedZoneName(number: Int): String = stringResource(
    when (number) {
        1 -> R.string.zone_name_1
        2 -> R.string.zone_name_2
        3 -> R.string.zone_name_3
        4 -> R.string.zone_name_4
        else -> R.string.zone_name_5
    }
)

@Composable
fun ZoneTimesCard(zoneTimes: List<ZoneTime>) {
    val max = zoneTimes.maxOf { it.seconds }.coerceAtLeast(1L)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.ui_vremya_v_pulsovyh_zonah), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            zoneTimes.forEach { zt ->
                Column(Modifier.padding(vertical = 3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${zt.zone.number} — ${localizedZoneName(zt.zone.number)} (${zt.zone.minBpm}-${zt.zone.maxBpm})",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            PaceFormat.format(zt.seconds.toInt()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .fillMaxWidth((zt.seconds.toFloat() / max).coerceIn(0.02f, 1f))
                            .height(10.dp)
                            .background(zoneColor(zt.zone.number), RoundedCornerShape(3.dp))
                    )
                }
            }
        }
    }
}

private fun zoneColor(number: Int): Color = when (number) {
    1 -> Color(0xFF4FC3F7)
    2 -> Color(0xFF81C784)
    3 -> Color(0xFFFFD54F)
    4 -> Color(0xFFFFB74D)
    else -> Color(0xFFE57373)
}