package com.example.pulse.ui

import androidx.compose.ui.res.stringResource
import com.example.pulse.R

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.pulse.SeriesPoint
import com.example.pulse.workout.PaceFormat
import kotlin.math.roundToLong

internal data class GraphViewport(val startMs: Long, val endMs: Long) {
    val durationMs: Long get() = endMs - startMs

    fun zoom(fullEndMs: Long, factor: Double, anchor: Double = 0.5): GraphViewport {
        val span = (durationMs / factor).roundToLong().coerceIn(minOf(5_000L, fullEndMs), fullEndMs)
        val position = anchor.coerceIn(0.0, 1.0)
        val start = (startMs + durationMs * position - span * position).roundToLong()
            .coerceIn(0L, fullEndMs - span)
        return GraphViewport(start, start + span)
    }

    fun pan(fullEndMs: Long, fraction: Double): GraphViewport {
        val start = (startMs + (durationMs * fraction).roundToLong()).coerceIn(0L, fullEndMs - durationMs)
        return GraphViewport(start, start + durationMs)
    }
}

internal data class HistoryGraphState(
    val viewport: GraphViewport,
    val showHr: Boolean = true,
    val showCadence: Boolean = true,
    val showPace: Boolean = true,
    val showSpeed: Boolean = true
)

internal val historyGraphSaver = listSaver<HistoryGraphState, Any>(
    save = { listOf(it.viewport.startMs, it.viewport.endMs, it.showHr, it.showCadence, it.showPace, it.showSpeed) },
    restore = { list ->
        // Битый/старый saved state после обновления приложения: не падаем, а начинаем с дефолта.
        if (list.size != 6) return@listSaver null
        val start = list[0] as? Long ?: return@listSaver null
        val end = list[1] as? Long ?: return@listSaver null
        if (start < 0 || end <= start) return@listSaver null
        HistoryGraphState(
            GraphViewport(start, end),
            list[2] as? Boolean ?: true,
            list[3] as? Boolean ?: true,
            list[4] as? Boolean ?: true,
            list[5] as? Boolean ?: true
        )
    }
)

@Composable
internal fun HistoryGraph(
    hrPoints: List<SeriesPoint>,
    cadencePoints: List<SeriesPoint>,
    speedPoints: List<SeriesPoint>,
    fullEndMs: Long,
    state: HistoryGraphState,
    onChange: (HistoryGraphState) -> Unit
) {
    val viewport = state.viewport
    val latestState by rememberUpdatedState(state)
    val latestOnChange by rememberUpdatedState(onChange)
    val names = listOf(
        stringResource(R.string.ui_puls), stringResource(R.string.ui_kadens),
        stringResource(R.string.ui_temp), stringResource(R.string.ui_skorost)
    )
    val colors = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary,
        paceColor, MaterialTheme.colorScheme.tertiary)
    val shown = listOf(state.showHr, state.showCadence, state.showPace, state.showSpeed)
    val windowPositionDescription = stringResource(R.string.graph_window_position)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (index in 0..3) {
                val selected = shown[index]
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .toggleable(
                            value = selected,
                            role = androidx.compose.ui.semantics.Role.Checkbox
                        ) {
                            onChange(when (index) {
                                0 -> state.copy(showHr = !state.showHr)
                                1 -> state.copy(showCadence = !state.showCadence)
                                2 -> state.copy(showPace = !state.showPace)
                                else -> state.copy(showSpeed = !state.showSpeed)
                            })
                        }
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(8.dp).background(colors[index], CircleShape))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        names[index],
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }
        }
        CombinedGraph(
            hrPoints = hrPoints,
            cadencePoints = cadencePoints,
            speedPoints = speedPoints,
            showHr = state.showHr,
            showCadence = state.showCadence,
            showPace = state.showPace,
            showSpeed = state.showSpeed,
            fixedStartMs = viewport.startMs,
            fixedEndMs = viewport.endMs,
            showLegend = false,
            modifier = Modifier.fillMaxWidth().height(220.dp),
            plotModifier = Modifier.pointerInput(fullEndMs) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var gestureState = latestState
                    var transforming = false
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2) {
                            transforming = true
                            val plotWidth = (size.width - 98.dp.toPx()).coerceAtLeast(1f)
                            val anchor = ((event.calculateCentroid().x - 88.dp.toPx()) / plotWidth).coerceIn(0f, 1f)
                            val window = gestureState.viewport
                                .zoom(fullEndMs, event.calculateZoom().toDouble(), anchor.toDouble())
                                .pan(fullEndMs, -event.calculatePan().x / plotWidth.toDouble())
                            gestureState = gestureState.copy(viewport = window)
                            latestOnChange(gestureState)
                        }
                        if (transforming) event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            }
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(32.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZoomButton(
                icon = Icons.Filled.Remove,
                description = stringResource(R.string.ui_umenshit_grafik),
                enabled = viewport.durationMs < fullEndMs,
                onClick = { onChange(state.copy(viewport = viewport.zoom(fullEndMs, 0.5))) }
            )
            OutlinedButton(
                onClick = { onChange(state.copy(viewport = GraphViewport(0L, fullEndMs))) },
                modifier = Modifier.weight(1f).height(32.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) { Text(stringResource(R.string.ui_ishodnyy_masshtab)) }
            ZoomButton(
                icon = Icons.Filled.Add,
                description = stringResource(R.string.ui_uvelichit_grafik),
                enabled = viewport.durationMs > minOf(5_000L, fullEndMs),
                onClick = { onChange(state.copy(viewport = viewport.zoom(fullEndMs, 2.0))) }
            )
        }
        Text(
            "${PaceFormat.format((viewport.startMs / 1000).toInt())} — ${PaceFormat.format((viewport.endMs / 1000).toInt())}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (viewport.durationMs < fullEndMs) {
            Slider(
                value = viewport.startMs.toFloat(),
                onValueChange = {
                    val start = it.roundToLong().coerceIn(0L, fullEndMs - viewport.durationMs)
                    onChange(state.copy(viewport = GraphViewport(start, start + viewport.durationMs)))
                },
                valueRange = 0f..(fullEndMs - viewport.durationMs).toFloat(),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = windowPositionDescription }
            )
        }
        Text(
            stringResource(R.string.graph_touch_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ZoomButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f)
        )
    }
}
