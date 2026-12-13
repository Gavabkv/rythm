package com.example.pulse.ui

import androidx.compose.ui.res.stringResource

import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.pulse.MapCameraState
import com.example.pulse.R
import com.example.pulse.location.LocationFix
import com.example.pulse.settings.TrackStyle
import com.example.pulse.workout.ColoredTrackSegment
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polyline

// The standard tile.openstreetmap.org server blocks this network's IP range,
// so tiles come from the OpenStreetMap France mirror (same OSM data).
private object OsmTileSource : OnlineTileSourceBase(
    "OpenStreetMap",
    0, 19, 256, ".png",
    arrayOf(
        "https://a.tile.openstreetmap.fr/osmfr/",
        "https://b.tile.openstreetmap.fr/osmfr/",
        "https://c.tile.openstreetmap.fr/osmfr/"
    ),
    "© OpenStreetMap contributors"
) {
    override fun getTileURLString(pMapTileIndex: Long): String =
        baseUrl + MapTileIndex.getZoom(pMapTileIndex) + "/" +
            MapTileIndex.getX(pMapTileIndex) + "/" +
            MapTileIndex.getY(pMapTileIndex) + mImageFilenameEnding
}

private class AppliedTrack {
    var count = 0
    var last: LocationFix? = null
    val lines = ArrayList<Polyline>()
    /** Ссылки на последние применённые данные: update без изменений пропускаем целиком. */
    var trackRef: List<LocationFix>? = null
    var coloredRef: List<ColoredTrackSegment>? = null
    var locationRef: LocationFix? = null
    var styleKey: Int = 0
}

/** Затемняет тайлы карты, не трогая линию трека: рисуется до полилиний. */
private class DimOverlay : Overlay() {
    var dimPercent = 0
    private val paint = Paint().apply {
        color = android.graphics.Color.BLACK
        style = Paint.Style.FILL
    }

    override fun draw(canvas: Canvas, projection: Projection) {
        if (dimPercent <= 0) return
        paint.alpha = dimPercent * 255 / 100
        canvas.drawRect(0f, 0f, projection.intrinsicScreenRect.width().toFloat(),
            projection.intrinsicScreenRect.height().toFloat(), paint)
    }
}

@Composable
fun OsmMap(
    location: LocationFix?,
    modifier: Modifier = Modifier,
    track: List<LocationFix> = emptyList(),
    fitTrack: Boolean = false,
    mapDimPercent: Int = 0,
    gpsEnabled: Boolean = true,
    trackStyle: TrackStyle = TrackStyle(),
    coloredTrack: List<ColoredTrackSegment>? = null,
    camera: MapCameraState? = null,
    onCameraChange: ((MapCameraState) -> Unit)? = null,
    onMapView: ((MapView) -> Unit)? = null
) {
    var mapView by remember { mutableStateOf<MapView?>(null) }
    var trackFitted by remember(track) { mutableStateOf(false) }
    // Пока пользователь не сдвинул карту, она сама следует за текущей точкой.
    var follow by remember { mutableStateOf(camera?.follow ?: true) }
    val applied = remember { AppliedTrack() }
    var coloredApplied by remember { mutableStateOf<List<ColoredTrackSegment>?>(null) }
    val trackColor = trackStyle.lineColorArgb

    Box(modifier.clip(RoundedCornerShape(12.dp))) {
        AndroidView(
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(OsmTileSource)
                    setMultiTouchControls(true)
                    controller.setZoom(camera?.zoom ?: 17.0)
                    controller.setCenter(
                        camera?.let { GeoPoint(it.latitude, it.longitude) }
                            ?: GeoPoint(55.751244, 37.618423)
                    )
                    // Слой затемнения добавляем первым, чтобы полилинии рисовались поверх него.
                    overlays.add(DimOverlay())
                    val marker = Marker(this)
                    marker.icon = ContextCompat.getDrawable(ctx, R.drawable.ic_location_dot)
                    marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    marker.isEnabled = false
                    overlays.add(marker)
                    overlays.add(CopyrightOverlay(ctx))
                    setOnTouchListener { clickedView, event ->
                        // Любое перетаскивание пальцем — ручное управление: отключаем автопозиционирование.
                        if (event.actionMasked == MotionEvent.ACTION_MOVE) follow = false
                        if (event.actionMasked == MotionEvent.ACTION_UP) clickedView.performClick()
                        false
                    }
                    mapView = this
                    onMapView?.invoke(this)
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                // Тики сенсоров рекомпонуют экран с теми же данными: не перестраиваем и не инвалидируем зря.
                val styleKey = trackColor * 31 + trackStyle.widthPx * 131 + mapDimPercent
                if (track === applied.trackRef && coloredTrack === applied.coloredRef &&
                    location === applied.locationRef && styleKey == applied.styleKey &&
                    !fitTrack
                ) {
                    return@AndroidView
                }
                val styleChanged = styleKey != applied.styleKey
                applied.trackRef = track
                applied.coloredRef = coloredTrack
                applied.locationRef = location
                applied.styleKey = styleKey
                view.overlays.filterIsInstance<DimOverlay>().firstOrNull()?.let { dim ->
                    if (dim.dimPercent != mapDimPercent) {
                        dim.dimPercent = mapDimPercent
                        view.invalidate()
                    }
                }
                if (coloredTrack != null) {
                    // Разноцветный трек истории статичен: пересобираем его только при смене данных или стиля.
                    if (coloredTrack !== coloredApplied || styleChanged) {
                        view.overlays.removeAll { it is Polyline }
                        // Вставляем поверх слоя затемнения, иначе он приглушит и трек.
                        var index = view.overlays.indexOfFirst { it is DimOverlay }.let {
                            if (it >= 0) it + 1 else 0
                        }
                        for (segment in coloredTrack) {
                            if (segment.points.size < 2) continue
                            val line = Polyline(view)
                            line.setPoints(segment.points.map { GeoPoint(it.latitude, it.longitude) })
                            line.outlinePaint.color = segment.colorArgb
                            line.outlinePaint.strokeWidth = trackStyle.widthPx.toFloat()
                            // Ниже маркера и копирайта, как и обычная линия.
                            view.overlays.add(index++, line)
                        }
                        coloredApplied = coloredTrack
                    }
                } else {
                    // Трек может состоять из нескольких участков: разрыв GPS
                    // не соединяем прямой линией.
                    val appendable = applied.count in 1..track.size &&
                        applied.lines.isNotEmpty() &&
                        track[applied.count - 1] == applied.last &&
                        track.subList(applied.count, track.size).none { it.startsSegment }
                    if (appendable) {
                        val line = applied.lines.last()
                        for (i in applied.count until track.size) {
                            line.addPoint(GeoPoint(track[i].latitude, track[i].longitude))
                        }
                    } else {
                        view.overlays.removeAll { it is Polyline }
                        applied.lines.clear()
                        var line: Polyline? = null
                        for (point in track) {
                            if (line == null || point.startsSegment) {
                                line = Polyline(view).apply {
                                    outlinePaint.color = trackColor
                                    outlinePaint.strokeWidth = trackStyle.widthPx.toFloat()
                                }
                                // Поверх слоя затемнения, ниже маркера и копирайта.
                                val index = view.overlays.indexOfFirst { it is DimOverlay }.let {
                                    if (it >= 0) it + 1 else 0
                                }
                                view.overlays.add(index, line)
                                applied.lines.add(line)
                            }
                            line.addPoint(GeoPoint(point.latitude, point.longitude))
                        }
                    }
                    applied.count = track.size
                    applied.last = track.lastOrNull()
                    applied.lines.forEach {
                        it.outlinePaint.color = trackColor
                        it.outlinePaint.strokeWidth = trackStyle.widthPx.toFloat()
                    }
                }
                if (fitTrack && !trackFitted && track.size >= 2) {
                    trackFitted = true
                    fun fit() {
                        if (view.width == 0 || view.height == 0) {
                            view.post { fit() }
                            return
                        }
                        var box = BoundingBox.fromGeoPoints(track.map { GeoPoint(it.latitude, it.longitude) })
                        val minSpan = 0.0015
                        if (box.latNorth - box.latSouth < minSpan) {
                            val c = (box.latNorth + box.latSouth) / 2
                            box = BoundingBox(c + minSpan / 2, box.lonEast, c - minSpan / 2, box.lonWest)
                        }
                        if (box.lonEast - box.lonWest < minSpan) {
                            val c = (box.lonEast + box.lonWest) / 2
                            box = BoundingBox(box.latNorth, c + minSpan / 2, box.latSouth, c - minSpan / 2)
                        }
                        val fitBox = box.increaseByScale(1.3f)
                        view.zoomToBoundingBox(fitBox, false)
                        view.invalidate()
                    }
                    view.post { fit() }
                }
                val marker = view.overlays.filterIsInstance<Marker>().firstOrNull()
                if (location != null && marker != null) {
                    val point = GeoPoint(location.latitude, location.longitude)
                    marker.position = point
                    marker.isEnabled = true
                    if (!fitTrack && follow) view.controller.setCenter(point)
                } else {
                    // Нет достоверного фикса — старую точку не показываем.
                    marker?.isEnabled = false
                }
                view.invalidate()
            }
        )
        if (!fitTrack && !follow && location != null) {
            // Белая кнопка в стиле штатных кнопок масштаба osmdroid.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .clickable {
                        follow = true
                        mapView?.controller?.setCenter(GeoPoint(location.latitude, location.longitude))
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.MyLocation,
                    contentDescription = stringResource(R.string.ui_tsentrirovat_na_tekushchem_polozhenii),
                    tint = Color.Black
                )
            }
        }
        if (location == null && track.isEmpty()) {
            Text(
                if (gpsEnabled) stringResource(R.string.map_waiting_gps) else stringResource(R.string.map_gps_off),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .background(
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView?.onResume()
                Lifecycle.Event.ON_PAUSE -> {
                    // Сохраняем камеру ещё на паузе: при убийстве процесса в фоне onDispose может не случиться.
                    if (!fitTrack) {
                        mapView?.let { view ->
                            val center = view.mapCenter
                            onCameraChange?.invoke(
                                MapCameraState(view.zoomLevelDouble, center.latitude, center.longitude, follow)
                            )
                        }
                    }
                    mapView?.onPause()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!fitTrack) {
                mapView?.let { view ->
                    val center = view.mapCenter
                    onCameraChange?.invoke(
                        MapCameraState(view.zoomLevelDouble, center.latitude, center.longitude, follow)
                    )
                }
            }
            mapView?.onDetach()
            mapView = null
        }
    }
}
