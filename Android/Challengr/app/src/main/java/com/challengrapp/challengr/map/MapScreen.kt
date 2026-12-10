package com.challengrapp.challengr.map

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.challengrapp.challengr.R
import com.challengrapp.challengr.auth.AuthManager
import com.challengrapp.challengr.net.GameSocket
import com.challengrapp.challengr.net.PlayerApi
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrGradient
import com.challengrapp.challengr.ui.theme.ChallengrRed
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Point

/** Feste Neigung wie auf iOS */
private const val PITCH = 55.0
private const val ZOOM = 16.5
/** Zoom ca. 200 m … 2,5 km Sichtweite */
private const val MIN_ZOOM = 14.0
private const val MAX_ZOOM = 18.0
/** Sprite-Sheets: 16 Bilder nebeneinander (iOS `GameCharacter.mapSheetFrames`) */
private const val SHEET_FRAMES = 16

/**
 * Cartoon-Karte (Phase 1): Stil `ToonMapStyle.json` wie iOS, eigene Figur am Standort,
 * Spieler bleibt mittig, Position geht per PUT an den Server, WebSocket ist verbunden.
 */
@Composable
fun MapScreen(playerId: String, playerName: String) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(hasLocationPermission(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermission = hasLocationPermission(context)
    }
    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    DisposableEffect(playerId) {
        GameSocket.connect()
        onDispose { GameSocket.disconnect() }
    }
    val connected by GameSocket.connected.collectAsStateWithLifecycle()

    var location by remember { mutableStateOf<Location?>(null) }
    var character by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(playerId) {
        character = runCatching { PlayerApi.player(playerId).character }.getOrNull()
    }
    LaunchedEffect(hasPermission) {
        if (!hasPermission) return@LaunchedEffect
        LocationTracker.updates(context).collect { loc ->
            location = loc
            runCatching { PlayerApi.updatePosition(playerId, playerName, loc.latitude, loc.longitude) }
        }
    }

    if (!hasPermission) {
        PermissionPrompt {
            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        return
    }

    Box(Modifier.fillMaxSize().background(Color(0xFFF7E7C6))) {
        ToonMap(location, character)
        Row(
            Modifier.fillMaxWidth().safeDrawingPadding().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.background(ChallengrDark.copy(alpha = 0.85f), RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).background(if (connected) Color(0xFF3DDC84) else ChallengrRed, CircleShape))
                Spacer(Modifier.padding(start = 8.dp))
                Text(playerName, color = Color.White, fontWeight = FontWeight.Bold)
            }
            TextButton(
                onClick = { AuthManager.logout() },
                modifier = Modifier.background(ChallengrDark.copy(alpha = 0.85f), RoundedCornerShape(20.dp)),
            ) {
                Text(stringResource(R.string.logout), color = ChallengrYellow, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ToonMap(location: Location?, character: String?) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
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
                m.setStyle(Style.Builder().fromUri("asset://ToonMapStyle.json")) { s ->
                    s.addSource(GeoJsonSource("me"))
                    s.addLayer(
                        SymbolLayer("me", "me").withProperties(
                            iconImage("me"),
                            iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                            iconAllowOverlap(true),
                            iconIgnorePlacement(true),
                            iconSize(1f),
                        )
                    )
                    style = s
                }
                map = m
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
            mapView.onDestroy()
        }
    }

    // Eigene Figur: erstes Bild aus dem Sprite-Sheet (Animation folgt in Phase 2)
    LaunchedEffect(style, character) {
        val s = style ?: return@LaunchedEffect
        s.addImage("me", firstFrame(context, character))
    }

    LaunchedEffect(map, style, location) {
        val m = map ?: return@LaunchedEffect
        val s = style ?: return@LaunchedEffect
        val loc = location ?: return@LaunchedEffect
        (s.getSource("me") as? GeoJsonSource)?.setGeoJson(Point.fromLngLat(loc.longitude, loc.latitude))
        val target = LatLng(loc.latitude, loc.longitude)
        if (!centered) {
            m.cameraPosition = CameraPosition.Builder().target(target).zoom(ZOOM).tilt(PITCH).build()
            centered = true
        } else {
            m.animateCamera(CameraUpdateFactory.newLatLng(target), 600)
        }
    }

    AndroidView({ mapView }, Modifier.fillMaxSize())
}

/** Server-ID der Figur → Sprite-Sheet (Namen wie iOS `GameCharacter.sceneName`), Standard „Junge“. */
private fun firstFrame(context: Context, character: String?): Bitmap {
    val name = when (character) {
        "maedchen" -> "maedchen"
        "sir-brecht" -> "sirbrecht"
        "ragnar" -> "ragnar"
        "hayato" -> "hayato"
        "kage" -> "kage"
        "kai" -> "kai"
        "merlo" -> "merlo"
        "lyra" -> "lyra"
        "kaeptn-rex" -> "rex"
        "crash-dummy" -> "dummy"
        "frost" -> "frost"
        "sir-brecht-blitz" -> "sirbrechtblitz"
        "kaeptn-rex-jaeger" -> "rexjaeger"
        "glitch" -> "glitch"
        else -> "junge"
    }
    val id = context.resources.getIdentifier("mapsheet_$name", "drawable", context.packageName)
    val sheet = BitmapFactory.decodeResource(context.resources, id)
    val w = sheet.width / SHEET_FRAMES
    return Bitmap.createBitmap(sheet, 0, 0, w, sheet.height)
}

private fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

@Composable
private fun PermissionPrompt(onAllow: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(ChallengrGradient).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("📍", style = androidx.compose.material3.MaterialTheme.typography.displayLarge)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.location_needed), color = Color.White, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onAllow,
            colors = ButtonDefaults.buttonColors(containerColor = ChallengrYellow, contentColor = ChallengrDark),
        ) {
            Text(stringResource(R.string.location_allow), fontWeight = FontWeight.Bold)
        }
    }
}
