package com.example.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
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
    restore = {
        HistoryGraphState(GraphViewport(it[0] as Long, it[1] as Long), it[2] as Boolean,
            it[3] as Boolean, it[4] as Boolean, it[5] as Boolean)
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
    val names = listOf("Пульс", "Каденс", "Темп", "Скорость")
    val colors = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary,
        paceColor, MaterialTheme.colorScheme.tertiary)
    val shown = listOf(state.showHr, state.showCadence, state.showPace, state.showSpeed)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in 0..1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (index in row * 2..row * 2 + 1) {
                    FilterChip(
                        selected = shown[index],
                        onClick = {
                            onChange(when (index) {
                                0 -> state.copy(showHr = !state.showHr)
                                1 -> state.copy(showCadence = !state.showCadence)
                                2 -> state.copy(showPace = !state.showPace)
                                else -> state.copy(showSpeed = !state.showSpeed)
                            })
                        },
                        label = { Text(names[index]) },
                        leadingIcon = { Box(Modifier.size(8.dp).background(colors[index], CircleShape)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { onChange(state.copy(viewport = viewport.zoom(fullEndMs, 2.0))) },
                enabled = viewport.durationMs > minOf(5_000L, fullEndMs)
            ) { Icon(Icons.Filled.Add, contentDescription = "Увеличить график") }
            IconButton(
                onClick = { onChange(state.copy(viewport = viewport.zoom(fullEndMs, 0.5))) },
                enabled = viewport.durationMs < fullEndMs
            ) { Icon(Icons.Filled.Remove, contentDescription = "Уменьшить график") }
            OutlinedButton(
                onClick = { onChange(state.copy(viewport = GraphViewport(0L, fullEndMs))) },
                modifier = Modifier.weight(1f)
            ) { Text("Исходный масштаб") }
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
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Положение окна графика" }
            )
        }
        Text(
            "Два пальца — масштаб и сдвиг. Один палец — прокрутка страницы.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
