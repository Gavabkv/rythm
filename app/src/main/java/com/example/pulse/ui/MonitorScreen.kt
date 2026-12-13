package com.example.pulse.ui

import androidx.compose.ui.res.stringResource
import com.example.pulse.R

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulse.MapCameraState
import com.example.pulse.PulseViewModel
import com.example.pulse.SeriesPoint
import com.example.pulse.ble.ConnectionState
import com.example.pulse.location.LocationFix
import com.example.pulse.location.SpeedSample
import com.example.pulse.settings.TrackStyle
import com.example.pulse.workout.PaceFormat
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun MonitorLive(
    bpm: Int?,
    cadence: Int?,
    speed: SpeedSample?,
    location: LocationFix?,
    hrPoints: List<SeriesPoint>,
    cadencePoints: List<SeriesPoint>,
    speedPoints: List<SeriesPoint>,
    showHr: Boolean,
    showCadence: Boolean,
    showSpeed: Boolean,
    showPace: Boolean,
    showGraphs: Boolean,
    track: List<LocationFix>,
    trackStyle: TrackStyle,
    mapDimPercent: Int,
    connection: ConnectionState,
    gpsEnabled: Boolean,
    ambientTemp: Float?,
    mapCamera: MapCameraState? = null,
    onMapCameraChange: (MapCameraState) -> Unit = {},
    onToggleHr: () -> Unit,
    onToggleCadence: () -> Unit,
    onToggleSpeed: () -> Unit,
    onTogglePace: () -> Unit,
    recordingActive: Boolean,
    onStartRecording: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        SensorStatusRow(connection, ambientTemp)
        Spacer(Modifier.height(6.dp))
        OsmMap(
            location = location,
            track = track,
            trackStyle = trackStyle,
            mapDimPercent = mapDimPercent,
            gpsEnabled = gpsEnabled,
            camera = mapCamera,
            onCameraChange = onMapCameraChange,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
        if (showGraphs) {
            Spacer(Modifier.height(8.dp))
            CombinedGraph(
                hrPoints = hrPoints,
                cadencePoints = cadencePoints,
                speedPoints = speedPoints,
                showHr = showHr,
                showCadence = showCadence,
                showSpeed = showSpeed,
                showPace = showPace,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.ui_puls),
                    value = bpm?.toString() ?: "—",
                    unit = stringResource(R.string.unit_bpm),
                    active = showHr,
                    onClick = onToggleHr
                ) { PulsingHeart(bpm, showHr) }
                MetricTile(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.ui_kadens),
                    value = cadence?.toString() ?: "—",
                    unit = stringResource(R.string.unit_spm),
                    active = showCadence,
                    onClick = onToggleCadence
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.DirectionsRun,
                        contentDescription = null,
                        tint = if (showCadence) MaterialTheme.colorScheme.secondary else disabledColor(),
                        modifier = Modifier.size(28.dp)
                    )
                }
                MetricTile(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.ui_temp),
                    value = PaceFormat.paceValue(speed?.paceSecPerKm),
                    unit = stringResource(R.string.unit_pace),
                    active = showPace,
                    onClick = onTogglePace
                ) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = null,
                        tint = if (showPace) paceColor else disabledColor(),
                        modifier = Modifier.size(28.dp)
                    )
                }
                MetricTile(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.ui_skorost),
                    value = PaceFormat.speedValue(speed?.speedKmh),
                    unit = stringResource(R.string.unit_kmh),
                    active = showSpeed,
                    onClick = onToggleSpeed
                ) {
                    Icon(
                        imageVector = Icons.Filled.Speed,
                        contentDescription = null,
                        tint = if (showSpeed) MaterialTheme.colorScheme.tertiary else disabledColor(),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onStartRecording,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = if (recordingActive) Icons.Filled.PlayArrow else Icons.Filled.FiberManualRecord,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (recordingActive) stringResource(R.string.record_to_workout) else stringResource(R.string.record_start_new)
            )
        }
    }
}

internal val paceColor = Color(0xFFFFA657)

@Composable
private fun SensorStatusRow(connection: ConnectionState, ambientTemp: Float?) {
    val (text, color) = when (connection) {
        is ConnectionState.Connected ->
            stringResource(R.string.sensor_connected, connection.deviceName) to MaterialTheme.colorScheme.tertiary
        is ConnectionState.Connecting ->
            stringResource(R.string.sensor_connecting, connection.deviceName) to MaterialTheme.colorScheme.primary
        is ConnectionState.Failed ->
            stringResource(R.string.sensor_connected, connection.message) to MaterialTheme.colorScheme.error
        ConnectionState.Disconnected ->
            stringResource(R.string.sensor_not_connected) to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Filled.Thermostat,
            contentDescription = stringResource(R.string.ui_temperatura_vozduha),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            ambientTemp?.let { "${PaceFormat.decimal(it, 1)} °C" } ?: "—",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun disabledColor(): Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)

@Composable
private fun MetricTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    unit: String,
    active: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val tileShownText = stringResource(R.string.tile_shown)
    val tileHiddenText = stringResource(R.string.tile_hidden)
    Card(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                contentDescription = label
                stateDescription = if (active) tileShownText else tileHiddenText
            }
            .toggleable(value = active, onValueChange = { onClick() }, role = Role.Checkbox),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(10.dp)) {
            icon()
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                fontSize = 26.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                color = if (active) MaterialTheme.colorScheme.onBackground else disabledColor()
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PulsingHeart(bpm: Int?, active: Boolean) {
    if (!active) {
        Icon(
            imageVector = Icons.Filled.Favorite,
            contentDescription = null,
            tint = disabledColor(),
            modifier = Modifier.size(28.dp)
        )
        return
    }
    val period = (60000 / (bpm ?: 72)).coerceIn(300, 2000)
    val transition = rememberInfiniteTransition(label = "heart")
    val scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(period, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )
    Icon(
        imageVector = Icons.Filled.Favorite,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .size(28.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
    )
}

private class SeriesSpec(
    val title: String,
    val points: List<SeriesPoint>,
    val color: Color,
    val minSpan: Float,
    val visible: Boolean,
    val format: (Float) -> String
)

@Composable
fun CombinedGraph(
    hrPoints: List<SeriesPoint>,
    cadencePoints: List<SeriesPoint>,
    speedPoints: List<SeriesPoint>,
    showHr: Boolean,
    showCadence: Boolean,
    showSpeed: Boolean,
    showPace: Boolean,
    modifier: Modifier = Modifier,
    fixedStartMs: Long? = null,
    fixedEndMs: Long? = null,
    showLegend: Boolean = true,
    plotModifier: Modifier = Modifier
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(fixedStartMs, fixedEndMs) {
        if (fixedStartMs != null) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(200)
        }
    }

    val textMeasurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
    val labelStyle = TextStyle(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 9.sp
    )
    val paceSpec = SeriesSpec(
        stringResource(R.string.graph_pace_title),
        remember(speedPoints) {
            speedPoints.mapNotNull { p ->
                if (p.value >= 2f) SeriesPoint(p.timestampMs, 60f / p.value) else null
            }
        },
        paceColor,
        2f,
        showPace
    ) { "%.1f".format(it) }
    val specs = listOf(
        SeriesSpec(stringResource(R.string.ui_puls), hrPoints, MaterialTheme.colorScheme.primary, 40f, showHr) { it.roundToInt().toString() },
        SeriesSpec(stringResource(R.string.ui_kadens), cadencePoints, MaterialTheme.colorScheme.secondary, 40f, showCadence) { it.roundToInt().toString() },
        paceSpec,
        SeriesSpec(stringResource(R.string.graph_speed_title), speedPoints, MaterialTheme.colorScheme.tertiary, 5f, showSpeed) { "%.1f".format(it) }
    )

    val minus60Label = stringResource(R.string.graph_minus_60)
    val minus30Label = stringResource(R.string.graph_minus_30)
    val nowLabel = stringResource(R.string.graph_now)
    val graphAllOffText = stringResource(R.string.graph_all_off)
    val graphNoDataText = stringResource(R.string.graph_no_data)
    val graphWaitingText = stringResource(R.string.graph_waiting)

    Column(modifier.fillMaxWidth()) {
        if (showLegend) Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            specs.forEach { spec ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .background(if (spec.visible) spec.color else disabledColor(), CircleShape)
                    )
                    Text(
                        text = spec.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (spec.visible) MaterialTheme.colorScheme.onSurfaceVariant else disabledColor()
                    )
                }
            }
        }
        Canvas(Modifier.weight(1f).fillMaxWidth().then(plotModifier)) {
            val windowStart = fixedStartMs ?: (nowMs - PulseViewModel.WINDOW_MS)
            val windowEnd = fixedEndMs ?: nowMs
            val windowMs = (windowEnd - windowStart).coerceAtLeast(1L)
            val visible = specs.map { spec ->
                if (spec.visible) spec.points.filter { it.timestampMs in windowStart..windowEnd } else emptyList()
            }

            val leftPad = 88.dp.toPx()
            val rightPad = 10.dp.toPx()
            val topPad = 6.dp.toPx()
            val bottomPad = 16.dp.toPx()
            val plotW = size.width - leftPad - rightPad
            val plotH = size.height - topPad - bottomPad
            if (plotW <= 0 || plotH <= 0) return@Canvas

            val ranges = specs.mapIndexed { i, spec ->
                val data = visible[i]
                val dataMin = data.minOfOrNull { it.value } ?: 0f
                val dataMax = data.maxOfOrNull { it.value } ?: spec.minSpan
                val pad = spec.minSpan * 0.25f
                var lo = (dataMin - pad).coerceAtLeast(0f)
                var hi = dataMax + pad
                if (hi - lo < spec.minSpan) {
                    val mid = (hi + lo) / 2f
                    lo = (mid - spec.minSpan / 2f).coerceAtLeast(0f)
                    hi = lo + spec.minSpan
                }
                lo to hi
            }

            fun x(t: Long) = leftPad + (t - windowStart).toFloat() / windowMs * plotW
            fun y(frac: Float) = topPad + plotH * (1f - frac)

            val gridSteps = 3
            val colWidth = 21.dp.toPx()
            for (i in 0..gridSteps) {
                val frac = i.toFloat() / gridSteps
                val gy = y(frac)
                drawLine(gridColor, Offset(leftPad, gy), Offset(size.width - rightPad, gy), 1f)
                specs.forEachIndexed { col, spec ->
                    if (!spec.visible) return@forEachIndexed
                    val (lo, hi) = ranges[col]
                    val value = lo + (hi - lo) * frac
                    val label = textMeasurer.measure(spec.format(value), labelStyle.copy(color = spec.color))
                    drawText(label, topLeft = Offset(col * colWidth, gy - label.size.height / 2f))
                }
            }

            val timeLabels = if (fixedStartMs != null) {
                listOf(
                    PaceFormat.format((windowStart / 1000).toInt()) to leftPad,
                    PaceFormat.format(((windowStart + windowMs / 2) / 1000).toInt()) to leftPad + plotW / 2,
                    PaceFormat.format((windowEnd / 1000).toInt()) to leftPad + plotW
                )
            } else {
                listOf(minus60Label to leftPad, minus30Label to leftPad + plotW / 2, nowLabel to leftPad + plotW)
            }
            for ((text, tx) in timeLabels) {
                val label = textMeasurer.measure(text, labelStyle)
                val clampedX = (tx - label.size.width / 2f)
                    .coerceIn(leftPad, size.width - rightPad - label.size.width)
                drawText(label, topLeft = Offset(clampedX, size.height - bottomPad + 4.dp.toPx()))
            }

            if (specs.indices.all { !specs[it].visible || visible[it].size < 2 }) {
                val hintText = when {
                    specs.none { it.visible } -> graphAllOffText
                    fixedStartMs != null -> graphNoDataText
                    else -> graphWaitingText
                }
                val hint = textMeasurer.measure(hintText, labelStyle)
                drawText(hint, topLeft = Offset(leftPad + 8.dp.toPx(), topPad + 4.dp.toPx()))
            } else {
                specs.forEachIndexed { i, spec ->
                    if (!spec.visible) return@forEachIndexed
                    val data = visible[i]
                    if (data.size < 2) return@forEachIndexed
                    val (lo, hi) = ranges[i]
                    fun vy(v: Float) = y((v - lo) / (hi - lo))
                    val path = Path()
                    data.forEachIndexed { index, p ->
                        val px = x(p.timestampMs)
                        val py = vy(p.value)
                        if (index == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    drawPath(
                        path,
                        color = spec.color,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    val last = data.last()
                    drawCircle(spec.color, radius = 3.dp.toPx(), center = Offset(x(last.timestampMs), vy(last.value)))
                }
            }
        }
    }
}
