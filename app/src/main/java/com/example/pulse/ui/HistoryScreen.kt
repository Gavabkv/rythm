package com.example.pulse.ui

import androidx.compose.ui.res.stringResource
import com.example.pulse.R

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pulse.HistoryEntry
import com.example.pulse.HistoryViewModel
import com.example.pulse.SeriesPoint
import com.example.pulse.location.LocationFix
import com.example.pulse.settings.TrackStyle
import com.example.pulse.workout.HighlightWorkout
import com.example.pulse.workout.HistoryStats
import com.example.pulse.workout.HrZone
import com.example.pulse.workout.HrZones
import com.example.pulse.workout.PaceFormat
import com.example.pulse.workout.WorkoutHighlights
import com.example.pulse.workout.SavedRecording
import com.example.pulse.workout.SpeedTrack
import com.example.pulse.workout.ZoneTime
import com.example.pulse.workout.speedTrackPalette
import com.example.pulse.workout.speedTrackSegments
import com.example.pulse.voice.pickRandomWord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.views.MapView
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    hrZones: List<HrZone>,
    trackStyle: TrackStyle,
    mapDimPercent: Int = 0,
    praiseWords: String = "",
    highlightPhrases: com.example.pulse.workout.HighlightPhrases = com.example.pulse.workout.HighlightPhrases()
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val entriesLoaded by viewModel.loaded.collectAsStateWithLifecycle()
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
    var statsOpen by rememberSaveable { mutableStateOf(false) }
    val selected = entries.firstOrNull { it.file.name == selectedName }
    val effectivePraiseWords = praiseWords.ifBlank { stringResource(R.string.default_praise_word) }

    // Запись могла быть удалена при мёртвом процессе: сбрасываем висячий выбор,
    // иначе BackHandler молча съедает первый Back при видимом списке.
    LaunchedEffect(entriesLoaded, entries, selectedName) {
        if (entriesLoaded && selectedName != null && selected == null) {
            selectedName = null
        }
    }

    BackHandler(enabled = selected != null || statsOpen) {
        if (selectedName != null) selectedName = null else statsOpen = false
    }

    LaunchedEffect(selectedName) {
        if (selectedName == null) viewModel.refresh()
    }

    val entry = selected
    when {
        statsOpen -> HistoryStatsScreen(entries = entries, onBack = { statsOpen = false })
        entry == null -> HistoryList(
            entries = entries,
            onOpen = { selectedName = it.file.name },
            onOpenStats = { statsOpen = true }
        )
        else -> HistoryDetail(
            entry = entry,
            entries = entries,
            praiseWords = effectivePraiseWords,
            highlightPhrases = highlightPhrases,
            viewModel = viewModel,
            hrZones = hrZones,
            trackStyle = trackStyle,
            mapDimPercent = mapDimPercent,
            onBack = { selectedName = null }
        )
    }
}

@Composable
private fun HistoryList(
    entries: List<HistoryEntry>,
    onOpen: (HistoryEntry) -> Unit,
    onOpenStats: () -> Unit
) {
    if (entries.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            Text(
                stringResource(R.string.history_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    val minuteUnit = stringResource(R.string.unit_minute_short)
    val paceUnit = stringResource(R.string.unit_pace)
    val speedUnit = stringResource(R.string.unit_kmh)
    val bpmUnit = stringResource(R.string.unit_bpm)
    val kmUnit = stringResource(R.string.unit_km)
    LazyColumn(Modifier.fillMaxSize()) {
        item { StatsEntryCard(entries = entries, onClick = onOpenStats) }
        items(entries, key = { it.file.name }) { entry ->
            Card(
                onClick = { onOpen(entry) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    EntryTitleRow(entry)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        metricsSummary(entry, minuteUnit, paceUnit, speedUnit, bpmUnit, kmUnit),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsEntryCard(entries: List<HistoryEntry>, onClick: () -> Unit) {
    val totals = remember(entries) { HistoryStats.totals(entries.map { it.toActivityRecord() }) }
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Insights,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.ui_statistika), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(
                    R.string.hist_total_format,
                    PaceFormat.decimal(totals.distanceKm, 2),
                    workoutsLabel(
                        totals.workouts,
                        stringResource(R.string.workout_word_one),
                        stringResource(R.string.workout_word_few),
                        stringResource(R.string.workout_word_many)
                    )
                ),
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
private fun EntryTitleRow(entry: HistoryEntry) {
    val name = entry.workoutName
    val nameStyle = MaterialTheme.typography.titleMedium
    val dateStyle = MaterialTheme.typography.bodySmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val variants = remember(entry.startedAt) {
        val date = Date(entry.startedAt)
        listOf("dd.MM.yyyy HH:mm", "dd.MM.yyyy", "dd.MM").map {
            SimpleDateFormat(it, Locale.getDefault()).format(date)
        }
    }
    BoxWithConstraints {
        val maxWidthPx = constraints.maxWidth.toFloat()
        val gapPx = with(density) { 8.dp.toPx() }
        // Замеры текста кэшируем по входу: без этого каждая строка списка
        // измеряла название и дату при каждой рекомпозиции.
        val fontScale = density.fontScale
        val minDatePx = remember(variants.last(), dateStyle, fontScale) {
            measurer.measure(variants.last(), dateStyle, softWrap = false, maxLines = 1)
                .size.width.toFloat()
        }
        val nameWidthPx = remember(name, nameStyle, fontScale) {
            measurer.measure(name, nameStyle, softWrap = false, maxLines = 1)
                .size.width.toFloat()
        }
        // Название ужимаем ровно настолько, чтобы влезла хотя бы короткая дата.
        val nameMaxPx = (maxWidthPx - gapPx - minDatePx).coerceAtLeast(0f)
        val dateSpacePx = (maxWidthPx - gapPx - nameWidthPx.coerceAtMost(nameMaxPx)).coerceAtLeast(0f)
        val dateText = remember(variants, dateSpacePx) {
            pickDateVariant(variants, dateSpacePx, measurer, dateStyle)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                style = nameStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .widthIn(max = with(density) { nameMaxPx.toDp() })
            )
            Spacer(Modifier.width(8.dp))
            Text(
                dateText,
                style = dateStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = with(density) { dateSpacePx.toDp() })
            )
        }
    }
}

private fun pickDateVariant(
    variants: List<String>,
    availablePx: Float,
    measurer: TextMeasurer,
    style: TextStyle
): String = variants.firstOrNull {
    measurer.measure(it, style, softWrap = false, maxLines = 1).size.width <= availablePx
} ?: variants.last()

private fun metricsSummary(
    entry: HistoryEntry,
    minuteUnit: String,
    paceUnit: String,
    speedUnit: String,
    bpmUnit: String,
    kmUnit: String
): String {
    val total = entry.stats.total
    return listOf(
        formatDistance(total.distanceMeters, kmUnit),
        "${PaceFormat.format((total.elapsedMs / 1000).toInt())} $minuteUnit",
        PaceFormat.paceText(total.avgPaceSecPerKm, paceUnit),
        PaceFormat.speedText(total.avgSpeedKmh, speedUnit),
        total.avgHr?.let { "$it $bpmUnit" } ?: "—"
    ).joinToString(" ")
}

/** Производные данные детали записи: считаются в фоне, а не в композиции на главном потоке. */
private data class DetailDerived(
    val track: List<LocationFix>,
    val speedTrack: SpeedTrack,
    val avgTempC: Float?,
    val zoneTimes: List<ZoneTime>,
    val hrPoints: List<SeriesPoint>,
    val cadencePoints: List<SeriesPoint>,
    val speedPoints: List<SeriesPoint>,
    val highlightText: String?
)

private fun computeDetailDerived(
    rec: SavedRecording,
    entries: List<HistoryEntry>,
    entry: HistoryEntry,
    praiseWords: String,
    hrZones: List<HrZone>,
    trackStyle: TrackStyle,
    highlightPhrases: com.example.pulse.workout.HighlightPhrases
): DetailDerived {
    val highlightText = run {
        val current = entry.toHighlightWorkout()
        val others = entries
            .filter { it.file.name != entry.file.name }
            .map { it.toHighlightWorkout() }
        WorkoutHighlights.detect(current, others, ZoneId.systemDefault(), highlightPhrases)
            ?.let { WorkoutHighlights.describe(it, pickRandomWord(praiseWords), highlightPhrases) }
    }
    val track = rec.samples.mapNotNull { sample ->
        val lat = sample.latitude ?: return@mapNotNull null
        val lon = sample.longitude ?: return@mapNotNull null
        LocationFix(lat, lon)
    }
    val speedTrack = speedTrackSegments(
        rec.samples,
        trackStyle.lineColorArgb,
        ((100 - trackStyle.transparencyPercent) * 255f / 100).roundToInt()
    )
    val temps = rec.samples.mapNotNull { it.tempC }
    return DetailDerived(
        track = track,
        speedTrack = speedTrack,
        avgTempC = if (temps.isEmpty()) null else temps.average().toFloat(),
        zoneTimes = HrZones.zoneTimes(rec.samples, hrZones, rec.periodMs),
        hrPoints = rec.samples.mapNotNull { s -> s.hr?.let { SeriesPoint(s.elapsedMs, it.toFloat()) } },
        cadencePoints = rec.samples.mapNotNull { s -> s.cadence?.let { SeriesPoint(s.elapsedMs, it.toFloat()) } },
        speedPoints = rec.samples.mapNotNull { s -> s.speedKmh?.let { SeriesPoint(s.elapsedMs, it) } },
        highlightText = highlightText
    )
}

@Composable
private fun HistoryDetail(
    entry: HistoryEntry,
    entries: List<HistoryEntry>,
    praiseWords: String,
    viewModel: HistoryViewModel,
    hrZones: List<HrZone>,
    trackStyle: TrackStyle,
    mapDimPercent: Int,
    highlightPhrases: com.example.pulse.workout.HighlightPhrases,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val exporting by viewModel.exporting.collectAsStateWithLifecycle()

    var recording by remember(entry.file) { mutableStateOf<SavedRecording?>(null) }
    var loadFailed by remember(entry.file) { mutableStateOf(false) }
    var derived by remember(entry.file) { mutableStateOf<DetailDerived?>(null) }
    LaunchedEffect(entry.file) {
        recording = viewModel.loadRecording(entry)
        loadFailed = recording == null
    }
    // Тяжёлые производные (трек, зоны, серии, рекорд) считаем в фоне:
    // в композиции на длинной записи это фризило открытие детали.
    LaunchedEffect(recording, hrZones, entries, praiseWords, trackStyle, highlightPhrases) {
        val r = recording ?: return@LaunchedEffect
        derived = withContext(Dispatchers.Default) {
            computeDetailDerived(r, entries, entry, praiseWords, hrZones, trackStyle, highlightPhrases)
        }
    }

    val rec = recording
    val derivedData = derived
    if (rec == null || derivedData == null) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.ui_nazad))
                }
                Spacer(Modifier.width(4.dp))
                Text(entry.workoutName, style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(24.dp))
            if (loadFailed) {
                Text(
                    stringResource(R.string.detail_load_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            }
        }
        return
    }

    var exportError by remember(rec) { mutableStateOf<String?>(null) }
    var capturing by remember(rec) { mutableStateOf(false) }
    var showDeleteDialog by remember(rec) { mutableStateOf(false) }
    var mapView by remember(rec) { mutableStateOf<MapView?>(null) }
    var contentWidthPx by remember(rec) { androidx.compose.runtime.mutableIntStateOf(0) }

    val track = derivedData.track
    val speedTrack = derivedData.speedTrack
    val avgTempC = derivedData.avgTempC
    val zoneTimes = derivedData.zoneTimes
    val hrPoints = derivedData.hrPoints
    val cadencePoints = derivedData.cadencePoints
    val speedPoints = derivedData.speedPoints
    val highlightText = derivedData.highlightText
    val graphEndMs = rec.samples.lastOrNull()?.elapsedMs ?: 0L
    val hasGraphData = hrPoints.isNotEmpty() || cadencePoints.isNotEmpty() || speedPoints.isNotEmpty()
    var graphState by rememberSaveable(rec.file.name, stateSaver = historyGraphSaver) {
        mutableStateOf(HistoryGraphState(GraphViewport(0L, graphEndMs.coerceAtLeast(1L))))
    }

    val screenshotAppName = stringResource(R.string.app_name)
    val screenshotFallbackName = stringResource(R.string.ui_trenirovka)

    fun takeScreenshot() {
        val act = activity ?: return
        if (capturing || contentWidthPx <= 0) return
        capturing = true
        scope.launch {
            try {
                // Даём карте дорисовать тайлы перед снимком.
                delay(600)
                val mapBitmap = mapView?.let { snapshotView(it) }?.asImageBitmap()
                val pageWidthPx = contentWidthPx + with(density) { 32.dp.roundToPx() }
                val bitmap = renderDetailPage(act, pageWidthPx) {
                    Box(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp)) {
                        DetailContent(
                            entry = entry,
                            zoneTimes = zoneTimes,
                            hrPoints = hrPoints,
                            cadencePoints = cadencePoints,
                            speedPoints = speedPoints,
                            graphEndMs = graphEndMs,
                            graphState = graphState,
                            onGraphChange = {},
                            hasGraphData = hasGraphData,
                            track = track,
                            speedTrack = speedTrack,
                            avgTempC = avgTempC,
                            highlightText = highlightText,
                            trackStyle = trackStyle,
                            mapDimPercent = mapDimPercent,
                            mapBitmap = mapBitmap,
                            exportError = null,
                            capturing = false,
                            exporting = false,
                            modifier = Modifier.fillMaxWidth(),
                            onMapView = {},
                            onBack = {},
                            onExportGpx = {},
                            onExportFit = {},
                            onExportAccel = null,
                            onScreenshot = {},
                            onDelete = {}
                        )
                    }
                }
                val ok = try {
                    withContext(Dispatchers.IO) {
                        savePngToGallery(
                            context,
                            bitmap,
                            screenshotFileName(entry.workoutName, entry.startedAt, screenshotAppName, screenshotFallbackName)
                        )
                    }
                } finally {
                    bitmap.recycle()
                    mapBitmap?.asAndroidBitmap()?.recycle()
                }
                Toast.makeText(
                    context,
                    if (ok) context.getString(R.string.toast_screenshot_saved) else context.getString(R.string.toast_screenshot_failed),
                    Toast.LENGTH_SHORT
                ).show()
            } catch (e: OutOfMemoryError) {
                Log.e("HistoryDetail", "screenshot OOM", e)
                Toast.makeText(context, context.getString(R.string.toast_screenshot_too_long), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e("HistoryDetail", "screenshot failed", e)
                Toast.makeText(context, context.getString(R.string.toast_screenshot_error), Toast.LENGTH_SHORT).show()
            } finally {
                capturing = false
            }
        }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            takeScreenshot()
        } else {
            Toast.makeText(context, context.getString(R.string.toast_no_storage_permission), Toast.LENGTH_SHORT).show()
        }
    }

    DetailContent(
        entry = entry,
        zoneTimes = zoneTimes,
        hrPoints = hrPoints,
        cadencePoints = cadencePoints,
        speedPoints = speedPoints,
        graphEndMs = graphEndMs,
        graphState = graphState,
        onGraphChange = { graphState = it },
        hasGraphData = hasGraphData,
        track = track,
        speedTrack = speedTrack,
        avgTempC = avgTempC,
        highlightText = highlightText,
        trackStyle = trackStyle,
        mapDimPercent = mapDimPercent,
        mapBitmap = null,
        exportError = exportError,
        capturing = capturing,
        exporting = exporting,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(
                rememberSaveable(entry.file.name, saver = ScrollState.Saver) { ScrollState(0) }
            )
            .onGloballyPositioned { contentWidthPx = it.size.width },
        onMapView = { mapView = it },
        onBack = onBack,
        onExportGpx = {
            viewModel.exportGpx(entry) { intent ->
                if (intent == null) {
                    exportError = context.getString(R.string.export_no_gps)
                } else {
                    exportError = null
                    context.startActivity(Intent.createChooser(intent, context.getString(R.string.ui_eksport_gpx)))
                }
            }
        },
        onExportFit = {
            viewModel.exportFit(entry) { intent ->
                if (intent == null) {
                    exportError = context.getString(R.string.export_no_data)
                } else {
                    exportError = null
                    context.startActivity(Intent.createChooser(intent, context.getString(R.string.ui_eksport_fit)))
                }
            }
        },
        onExportAccel = {
            if (!entry.hasAccel) {
                exportError = context.getString(R.string.export_no_accel)
            } else {
                viewModel.exportAccel(entry) { intent ->
                    if (intent == null) {
                        exportError = context.getString(R.string.export_accel_failed)
                    } else {
                        exportError = null
                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.ui_eksport_akselerometra_csv)))
                    }
                }
            }
        },
        onScreenshot = {
            if (Build.VERSION.SDK_INT < 29 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                takeScreenshot()
            }
        },
        onDelete = { showDeleteDialog = true }
    )

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.ui_udalit_trenirovku)) },
            text = { Text(stringResource(R.string.delete_record_text, entry.workoutName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.delete(entry)
                        onBack()
                    }
                ) { Text(stringResource(R.string.ui_udalit), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(stringResource(R.string.ui_otmena)) }
            }
        )
    }
}

@Composable
private fun DetailContent(
    entry: HistoryEntry,
    zoneTimes: List<ZoneTime>,
    hrPoints: List<SeriesPoint>,
    cadencePoints: List<SeriesPoint>,
    speedPoints: List<SeriesPoint>,
    graphEndMs: Long,
    graphState: HistoryGraphState,
    onGraphChange: (HistoryGraphState) -> Unit,
    hasGraphData: Boolean,
    track: List<LocationFix>,
    speedTrack: SpeedTrack,
    avgTempC: Float?,
    highlightText: String?,
    trackStyle: TrackStyle,
    mapDimPercent: Int,
    mapBitmap: ImageBitmap?,
    exportError: String?,
    capturing: Boolean,
    exporting: Boolean,
    modifier: Modifier = Modifier,
    onMapView: (MapView) -> Unit,
    onBack: () -> Unit,
    onExportGpx: () -> Unit,
    onExportFit: () -> Unit,
    onExportAccel: (() -> Unit)?,
    onScreenshot: () -> Unit,
    onDelete: () -> Unit
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.ui_nazad))
            }
            Spacer(Modifier.width(4.dp))
            Text(entry.workoutName, style = MaterialTheme.typography.titleLarge)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatDate(entry.startedAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (track.size >= 2) {
                speedTrack.minSpeedKmh?.let { min ->
                    Spacer(Modifier.width(8.dp))
                    SpeedTrackLegend(min, speedTrack.maxSpeedKmh ?: min)
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        if (track.size >= 2) {
            if (mapBitmap != null) {
                Image(
                    bitmap = mapBitmap,
                    contentDescription = stringResource(R.string.ui_marshrut),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(MAP_HEIGHT)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                OsmMap(
                    location = null,
                    track = track,
                    trackStyle = trackStyle,
                    coloredTrack = speedTrack.segments,
                    fitTrack = true,
                    mapDimPercent = mapDimPercent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(MAP_HEIGHT),
                    onMapView = onMapView
                )
            }
        } else {
            Text(
                stringResource(R.string.route_not_recorded),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        highlightText?.let {
            Spacer(Modifier.height(12.dp))
            HighlightCard(it)
        }
        Spacer(Modifier.height(12.dp))
        StatsTiles(entry, avgTempC)
        Spacer(Modifier.height(12.dp))
        SplitsTable(entry.stats, live = false)

        if (zoneTimes.any { it.seconds > 0 }) {
            Spacer(Modifier.height(12.dp))
            ZoneTimesCard(zoneTimes)
        }

        if (graphEndMs > 0 && hasGraphData) {
            Spacer(Modifier.height(12.dp))
            HistoryGraph(
                hrPoints = hrPoints,
                cadencePoints = cadencePoints,
                speedPoints = speedPoints,
                fullEndMs = graphEndMs,
                state = graphState,
                onChange = onGraphChange
            )
        }

        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth()) {
            Button(
                onClick = onExportGpx,
                enabled = !exporting,
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.ui_eksport_gpx)) }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onExportFit,
                enabled = !exporting,
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.ui_eksport_fit)) }
        }
        onExportAccel?.let { exportAccel ->
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = exportAccel,
                enabled = !exporting,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.ui_eksport_akselerometra_csv)) }
        }
        exportError?.let { message ->
            Spacer(Modifier.height(4.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onScreenshot,
            enabled = !capturing,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (capturing) stringResource(R.string.screenshot_preparing) else stringResource(R.string.screenshot_make)) }
        Spacer(Modifier.height(8.dp))
        TextButton(
            onClick = onDelete,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
        ) { Text(stringResource(R.string.ui_udalit_trenirovku_2)) }
        Spacer(Modifier.height(16.dp))
    }
}

private val MAP_HEIGHT = 220.dp

@Composable
private fun StatsTiles(entry: HistoryEntry, avgTempC: Float?) {
    TotalsRow(entry.stats.total)
    Spacer(Modifier.height(12.dp))
    AverageMetrics(entry.stats.total)
    Spacer(Modifier.height(12.dp))
    Row {
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.tile_step),
            entry.stats.total.avgStrideMeters?.let { PaceFormat.decimal(it, 2) } ?: "—",
            stringResource(R.string.unit_meter),
            icon = Icons.AutoMirrored.Filled.DirectionsWalk
        )
        Spacer(Modifier.width(8.dp))
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.ui_temperatura),
            avgTempC?.let { PaceFormat.decimal(it, 1) } ?: "—",
            "°C",
            icon = Icons.Filled.Thermostat
        )
        Spacer(Modifier.width(8.dp))
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.tile_elevation_gain),
            entry.stats.elevation?.gainM?.roundToInt()?.toString() ?: "—",
            stringResource(R.string.unit_meter),
            icon = Icons.Filled.Terrain
        )
        Spacer(Modifier.width(8.dp))
        MiniMetric(
            Modifier.weight(1f),
            stringResource(R.string.tile_elevation_loss),
            entry.stats.elevation?.lossM?.roundToInt()?.toString() ?: "—",
            stringResource(R.string.unit_meter),
            icon = Icons.Filled.TrendingDown
        )
    }
}

private fun HistoryEntry.toHighlightWorkout(): HighlightWorkout =
    HighlightWorkout(startedAt = startedAt, total = stats.total, splits = stats.splits)

@Composable
private fun HighlightCard(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Star,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary
            )
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SpeedTrackLegend(minKmh: Float, maxKmh: Float) {
    val legendDescription = stringResource(
        R.string.legend_speed_range,
        PaceFormat.decimal(minKmh, 1),
        PaceFormat.decimal(maxKmh, 1)
    )
    Row(
        Modifier
            .semantics { contentDescription = legendDescription },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            stringResource(R.string.graph_speed_title),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(6.dp))
        Text(
            PaceFormat.decimal(minKmh, 1),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(4.dp))
        Box(
            Modifier
                .width(48.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Brush.horizontalGradient(speedTrackPalette().map { Color(it) }))
        )
        Spacer(Modifier.width(4.dp))
        Text(
            PaceFormat.decimal(maxKmh, 1),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun screenshotFileName(
    workoutName: String,
    startedAt: Long,
    appName: String,
    fallbackName: String
): String {
    val name = workoutName
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .ifBlank { fallbackName }
    val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault()).format(Date(startedAt))
    return "$appName $name $stamp.png"
}

private fun formatDate(timestampMs: Long): String =
    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(timestampMs))
