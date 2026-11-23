package com.example.pulse.ui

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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.pulse.R
import com.example.pulse.location.LocationFix
import com.example.pulse.settings.TrackStyle
import com.example.pulse.workout.ColoredTrackSegment
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker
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
}

@Composable
fun OsmMap(
    location: LocationFix?,
    modifier: Modifier = Modifier,
    track: List<LocationFix> = emptyList(),
    fitTrack: Boolean = false,
    fitViewportHeight: Dp? = null,
    gpsEnabled: Boolean = true,
    trackStyle: TrackStyle = TrackStyle(),
    coloredTrack: List<ColoredTrackSegment>? = null,
    onMapView: ((MapView) -> Unit)? = null
) {
    var mapView by remember { mutableStateOf<MapView?>(null) }
    var trackFitted by remember(track) { mutableStateOf(false) }
    // Пока пользователь не сдвинул карту, она сама следует за текущей точкой.
    var follow by remember { mutableStateOf(true) }
    val applied = remember { AppliedTrack() }
    var coloredApplied by remember { mutableStateOf<List<ColoredTrackSegment>?>(null) }
    val trackColor = trackStyle.lineColorArgb

    Box(modifier.clip(RoundedCornerShape(12.dp))) {
        AndroidView(
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(OsmTileSource)
                    setMultiTouchControls(true)
                    controller.setZoom(17.0)
                    controller.setCenter(GeoPoint(55.751244, 37.618423))
                    if (coloredTrack == null) {
                        val line = Polyline(this)
                        line.outlinePaint.color = trackColor
                        line.outlinePaint.strokeWidth = trackStyle.widthPx.toFloat()
                        overlays.add(line)
                    }
                    val marker = Marker(this)
                    marker.icon = ContextCompat.getDrawable(ctx, R.drawable.ic_location_dot)
                    marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    marker.isEnabled = false
                    overlays.add(marker)
                    overlays.add(CopyrightOverlay(ctx))
                    setOnTouchListener { _, event ->
                        // Любое перетаскивание пальцем — ручное управление: отключаем автопозиционирование.
                        if (event.actionMasked == MotionEvent.ACTION_MOVE) follow = false
                        false
                    }
                    mapView = this
                    onMapView?.invoke(this)
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                if (coloredTrack != null) {
                    // Разноцветный трек истории статичен: пересобираем его только при смене данных.
                    if (coloredTrack !== coloredApplied) {
                        view.overlays.removeAll { it is Polyline }
                        var index = 0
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
                    val line = view.overlays.filterIsInstance<Polyline>().firstOrNull()
                    if (line != null) {
                        // Трек только растёт — добавляем новые точки вместо полной пересборки.
                        val appendable = applied.count <= track.size &&
                            (applied.count == 0 || track[applied.count - 1] == applied.last)
                        if (appendable) {
                            for (i in applied.count until track.size) {
                                line.addPoint(GeoPoint(track[i].latitude, track[i].longitude))
                            }
                        } else {
                            line.setPoints(track.map { GeoPoint(it.latitude, it.longitude) })
                        }
                        applied.count = track.size
                        applied.last = track.lastOrNull()
                        line.outlinePaint.color = trackColor
                        line.outlinePaint.strokeWidth = trackStyle.widthPx.toFloat()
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
                        val visiblePx = fitViewportHeight?.let {
                            (it.value * view.resources.displayMetrics.density).toInt()
                        }
                        if (visiblePx != null && visiblePx in 1 until view.height) {
                            // Карта выше видимой части (низ скрыт под плитками): вписываем трек
                            // в верхнюю полосу, расширив бокс по широте во столько же раз.
                            val centerLat = (fitBox.latNorth + fitBox.latSouth) / 2
                            val halfLat = (fitBox.latNorth - fitBox.latSouth) / 2 *
                                (view.height.toFloat() / visiblePx)
                            view.zoomToBoundingBox(
                                BoundingBox(centerLat + halfLat, fitBox.lonEast, centerLat - halfLat, fitBox.lonWest),
                                false
                            )
                            view.controller.setCenter(
                                view.projection.fromPixels(view.width / 2, view.height - visiblePx / 2)
                            )
                        } else {
                            view.zoomToBoundingBox(fitBox, false)
                        }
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
                    contentDescription = "Центрировать на текущем положении",
                    tint = Color.Black
                )
            }
        }
        if (location == null && track.isEmpty()) {
            Text(
                if (gpsEnabled) "Ожидание GPS…" else "GPS выключен — включите геолокацию",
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
                Lifecycle.Event.ON_PAUSE -> mapView?.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView?.onDetach()
            mapView = null
        }
    }
}