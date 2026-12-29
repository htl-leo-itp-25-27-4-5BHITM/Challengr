package com.challengrapp.challengr.map

import android.graphics.PointF
import android.graphics.RectF
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.challengrapp.challengr.logic.GeoPoint
import com.challengrapp.challengr.ui.theme.ChallengrRed
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Feste Neigung wie auf iOS */
private const val PITCH = 55.0
private const val ZOOM = 16.5
/** Zoom ca. 200 m … 2,5 km Sichtweite */
private const val MIN_ZOOM = 14.0
private const val MAX_ZOOM = 18.0

/** Wo ein Punkt der Karte gerade auf dem Bildschirm liegt (in Pixeln der Karte). */
class MapProjector {
    internal var map by mutableStateOf<MapLibreMap?>(null)
    private var moves by mutableIntStateOf(0)

    internal fun moved() { moves++ }

    /** Beim Platzieren oder Zeichnen lesen: Dann folgt der Pin jeder Kamerabewegung ohne neue Komposition. */
    fun toScreen(point: GeoPoint): PointF? {
        moves
        return map?.projection?.toScreenLocation(LatLng(point.latitude, point.longitude))
    }
}

/**
 * Cartoon-Karte mit dem Stil `ToonMapStyle.json` wie iOS. Der Spieler bleibt mittig, die Karte lässt sich nur
 * drehen und zoomen. `hidden` = etwas liegt darüber, Screenreader überspringen die Karte. `pins` liegt als Compose-Schicht darüber; Tipps meldet `onTap` in Pixeln.
 */
@Composable
fun ToonMap(
    center: GeoPoint?, rangeMeters: Double, night: Double, hidden: Boolean, onTap: (Offset) -> Unit, onMapMissing: (Boolean) -> Unit, pins: @Composable BoxScope.(MapProjector) -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val projector = remember { MapProjector() }
    val currentOnTap by rememberUpdatedState(onTap)
    var style by remember { mutableStateOf<Style?>(null) }
    var centered by remember { mutableStateOf(false) }

    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).apply {
            onCreate(null)
            getMapAsync { m ->
                m.uiSettings.apply {
                    isTiltGesturesEnabled = false
                    // Spieler bleibt mittig: nur drehen und zoomen
                    isScrollGesturesEnabled = false
                    isCompassEnabled = false
                    isAttributionEnabled = true
                    isLogoEnabled = false
                }
                m.setMinZoomPreference(MIN_ZOOM)
                m.setMaxZoomPreference(MAX_ZOOM)
                m.addOnCameraMoveListener { projector.moved() }
                m.addOnCameraIdleListener { projector.moved() }
                m.addOnMapClickListener { at ->
                    val p = m.projection.toScreenLocation(at)
                    currentOnTap(Offset(p.x, p.y))
                    true
                }
                m.setStyle(Style.Builder().fromUri("asset://ToonMapStyle.json")) { s ->
                    addRangeLayers(s)
                    style = s
                }
                projector.map = m
            }
        }
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            projector.map = null
            mapView.onDestroy()
        }
    }

    LaunchedEffect(projector.map, style, center) {
        val m = projector.map ?: return@LaunchedEffect
        val s = style ?: return@LaunchedEffect
        val at = center ?: return@LaunchedEffect
        s.getSourceAs<GeoJsonSource>(RANGE)?.setGeoJson(circle(at, rangeMeters))
        val target = LatLng(at.latitude, at.longitude)
        if (!centered) {
            m.cameraPosition = CameraPosition.Builder().target(target).zoom(ZOOM).tilt(PITCH).build()
            centered = true
        } else {
            m.animateCamera(CameraUpdateFactory.newLatLng(target), 600)
        }
    }

    // Ist der Kartenserver weg, meldet MapLibre keinen Fehler, sondern zeigt eine leere Fläche: nachsehen (wie iOS `ToonMapHealth`)
    LaunchedEffect(style, centered) {
        val s = style ?: return@LaunchedEffect
        if (!centered) return@LaunchedEffect
        val layers = s.layers.filter { sourceOf(it) == "o" }.map { it.id }.toTypedArray()
        delay(8_000)
        var missing = 0
        while (true) {
            val m = projector.map ?: return@LaunchedEffect
            val box = RectF(0f, 0f, mapView.width.toFloat(), mapView.height.toFloat())
            if (m.queryRenderedFeatures(box, *layers).isNotEmpty()) { onMapMissing(false); return@LaunchedEffect }
            if (++missing >= 2) onMapMissing(true)
            delay(8_000)
        }
    }

    val dayColors = remember { ToonMapNight.dayColors(context.assets.open("ToonMapStyle.json").bufferedReader().use { it.readText() }) }
    LaunchedEffect(style, night) {
        val s = style ?: return@LaunchedEffect
        ToonMapNight.apply(night, dayColors, s)
        val range = ToonMapNight.rangeColor(night)
        s.getLayer("$RANGE-fill")?.setProperties(fillColor(range), fillOpacity(0.12f + 0.04f * night.toFloat()))
        s.getLayer("$RANGE-line")?.setProperties(lineColor(range), lineOpacity(0.8f + 0.2f * night.toFloat()), lineWidth(2.5f + night.toFloat()))
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView({ mapView }, Modifier.fillMaxSize()) {
            it.importantForAccessibility =
                if (hidden) View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
        if (centered) pins(projector)
    }
}

private fun sourceOf(layer: Layer): String? = when (layer) {
    is FillLayer -> layer.sourceId
    is LineLayer -> layer.sourceId
    is FillExtrusionLayer -> layer.sourceId
    else -> null
}

private const val RANGE = "challengr-range"

/** Reichweite: rot gestrichelter Kreis, unter den Gebäuden (wie iOS). */
private fun addRangeLayers(style: Style) {
    style.addSource(GeoJsonSource(RANGE))
    val red = ChallengrRed.toArgb()
    val layers = listOf<Layer>(
        FillLayer("$RANGE-fill", RANGE).withProperties(fillColor(red), fillOpacity(0.12f)),
        LineLayer("$RANGE-line", RANGE).withProperties(
            lineColor(red), lineOpacity(0.8f), lineWidth(2.5f), lineDasharray(arrayOf(4f, 2.4f)),
        ),
    )
    val buildings = style.getLayer("bld") != null
    layers.forEach { if (buildings) style.addLayerBelow(it, "bld") else style.addLayer(it) }
}

private fun circle(center: GeoPoint, radiusMeters: Double): Polygon {
    val ring = (0..64).map { i ->
        val angle = i % 64 / 64.0 * 2 * PI
        val p = center.offset(radiusMeters * cos(angle), radiusMeters * sin(angle))
        Point.fromLngLat(p.longitude, p.latitude)
    }
    return Polygon.fromLngLats(listOf(ring))
}
