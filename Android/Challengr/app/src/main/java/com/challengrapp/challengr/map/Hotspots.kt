package com.challengrapp.challengr.map

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.battle.ChallengrGreen
import com.challengrapp.challengr.battle.GameButton
import com.challengrapp.challengr.battle.GameText
import com.challengrapp.challengr.battle.OverlayCard
import com.challengrapp.challengr.battle.QuietButton
import com.challengrapp.challengr.logic.GeoPoint
import com.challengrapp.challengr.logic.HotspotRules
import com.challengrapp.challengr.logic.HotspotState
import com.challengrapp.challengr.net.HotspotDto
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.delay
import java.time.Instant
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

private val HotspotDto.emoji
    get() = when (category) {
        "park" -> "🌳"
        "museum" -> "🏛️"
        "fountain" -> "⛲"
        "library" -> "📚"
        "monument" -> "🗿"
        "castle" -> "🏰"
        "theatre" -> "🎭"
        "viewpoint" -> "🔭"
        "zoo" -> "🐾"
        "stadium" -> "🏟️"
        "attraction" -> "⭐"
        else -> if (isLandmark) "📍" else "🎓"
    }

private val HotspotDto.kindText
    get() = when (category) {
        "park" -> R.string.place_park
        "museum" -> R.string.place_museum
        "fountain" -> R.string.place_fountain
        "library" -> R.string.place_library
        "square" -> R.string.place_square
        "monument" -> R.string.place_monument
        "castle" -> R.string.place_castle
        "theatre" -> R.string.place_theatre
        "viewpoint" -> R.string.place_viewpoint
        "zoo" -> R.string.place_zoo
        "stadium" -> R.string.place_stadium
        else -> if (isLandmark) R.string.place_attraction else R.string.place_hotspot
    }

/** Orte zum Einchecken, unter den Figuren. Feste Hotspots sind größer als Orte aus OpenStreetMap, damit die Karte ruhig bleibt. */
@Composable
fun BoxScope.HotspotPins(hotspots: List<HotspotDto>, own: GeoPoint?, projector: MapProjector, onClick: (HotspotDto) -> Unit) {
    hotspots.forEach { hotspot -> key(hotspot.id) { HotspotPin(hotspot, HotspotState.of(hotspot, own) == HotspotState.InRange, projector) { onClick(hotspot) } } }
}

/** Welcher Hotspot an dieser Stelle liegt; Figuren gehen vor (`pinAt`). */
fun hotspotAt(tap: Offset, hotspots: List<HotspotDto>, own: GeoPoint?, projector: MapProjector, density: Float): HotspotDto? =
    hotspots.mapNotNull { hotspot ->
        val p = projector.toScreen(hotspot.at) ?: return@mapNotNull null
        // Im Umkreis steht „TIPPEN“ darüber und gehört dazu
        val height = if (HotspotState.of(hotspot, own) == HotspotState.InRange) 106 else 78
        val hit = (tap.x - p.x).absoluteValue <= 28 * density && tap.y in (p.y - height * density)..(p.y + 10 * density)
        if (hit) hotspot to p.y else null
    }.maxByOrNull { it.second }?.first

@Composable
private fun HotspotPin(hotspot: HotspotDto, inRange: Boolean, projector: MapProjector, onClick: () -> Unit) {
    val label = stringResource(if (hotspot.checkedInToday) R.string.hotspot_label_done else R.string.hotspot_label, hotspot.name)
    val size = if (hotspot.isLandmark) 38.dp else 50.dp
    val color = if (hotspot.checkedInToday) Color(0xFF9A9A9A) else ChallengrYellow
    Column(
        Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(placeable.width, placeable.height) {
                val p = projector.toScreen(hotspot.at) ?: return@layout
                // Immer hinter den Figuren, untereinander nach Tiefe
                placeable.place((p.x - placeable.width / 2f).roundToInt(), (p.y - placeable.height).roundToInt(), zIndex = p.y - 100_000f)
            }
        }.clearAndSetSemantics {
            contentDescription = label
            role = Role.Button
            onClick { onClick(); true }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (inRange) Text(
            stringResource(R.string.hotspot_tap), color = ChallengrDark, fontWeight = FontWeight.Black, fontSize = 11.sp,
            modifier = Modifier.background(Color.White, CircleShape).border(1.5.dp, ChallengrDark, CircleShape).padding(horizontal = 7.dp, vertical = 2.dp),
        )
        Box(Modifier.size(size).background(color, CircleShape).border(3.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Text(if (hotspot.checkedInToday) "✅" else hotspot.emoji, fontSize = if (hotspot.isLandmark) 18.sp else 24.sp)
        }
        Box(Modifier.size(5.dp, 18.dp).alpha(0.8f).background(color))
        Box(Modifier.size(24.dp, 10.dp).background(color.copy(alpha = 0.6f), CircleShape))
    }
}

/** Fenster zum Ort: wer heute schon da war und Einchecken, wenn man im Umkreis steht. */
@Composable
fun HotspotPopup(hotspot: HotspotDto, own: GeoPoint?, busy: Boolean, onCheckin: () -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    OverlayCard(onOutside = onClose) {
        GameText(hotspot.emoji, 52.sp)
        GameText(hotspot.name, 22.sp, weight = FontWeight.Black)
        GameText(stringResource(hotspot.kindText) + " · " + stringResource(R.string.hotspot_daily), 13.sp, ChallengrYellow, FontWeight.Black)
        GameText(
            if (hotspot.checkinsToday > 0) stringResource(R.string.hotspot_visits, hotspot.checkinsToday) else stringResource(R.string.hotspot_no_visits),
            14.sp, Color.White.copy(alpha = 0.8f), FontWeight.Medium,
        )
        when (val state = HotspotState.of(hotspot, own)) {
            HotspotState.CheckedIn -> {
                GameText("✅ " + stringResource(R.string.hotspot_done))
                val now by produceState(Instant.now()) { while (true) { delay(15_000); value = Instant.now() } }
                val (hours, minutes) = HotspotRules.remaining(now)
                GameText(stringResource(R.string.hotspot_again, hours, minutes), 14.sp, Color.White.copy(alpha = 0.8f))
            }
            HotspotState.InRange -> GameButton(stringResource(R.string.hotspot_checkin), ChallengrGreen, enabled = !busy, onClick = onCheckin)
            is HotspotState.TooFar -> GameText(stringResource(R.string.hotspot_too_far, state.meters))
            HotspotState.NoLocation -> GameText(stringResource(R.string.hotspot_no_location))
        }
        GameButton(stringResource(R.string.close), QuietButton, onClick = onClose)
        // Quellenangabe, die OpenStreetMap verlangt
        if (hotspot.isLandmark) GameText(stringResource(R.string.hotspot_osm), 11.sp, Color.White.copy(alpha = 0.6f), FontWeight.Medium)
    }
}
