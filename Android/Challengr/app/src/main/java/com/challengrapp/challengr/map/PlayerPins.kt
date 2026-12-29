package com.challengrapp.challengr.map

import android.provider.Settings
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.animateValueAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.logic.GameCharacter
import com.challengrapp.challengr.battle.EmoteBubble
import com.challengrapp.challengr.battle.Emotes
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.challengrapp.challengr.R
import com.challengrapp.challengr.logic.CharacterTier
import com.challengrapp.challengr.logic.GeoPoint
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.delay
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlin.math.sin

/** Eine Figur auf der Karte: man selbst, ein Mitspieler oder ein Gedränge (`count`). */
data class FigurePin(
    val key: String,
    val at: GeoPoint,
    val character: GameCharacter,
    val ring: Color,
    val label: String,
    /** Versatz auf dem Bildschirm in dp (aufgefächerte Spieler), `dy` nach unten */
    val dx: Double = 0.0,
    val dy: Double = 0.0,
    val count: Int = 1,
    val own: Boolean = false,
    /** Emote-Blase über dem Kopf */
    val emote: Emotes.Bubble? = null,
    /** Trägt das Kopfgeld: rotes Leuchten und Schild */
    val bounty: Boolean = false,
    /** Volles Sticker-Album: goldener Ring */
    val goldFrame: Boolean = false,
    /** Stufe der Figur: Aura ab 3, Plakette ab 2 */
    val level: Int = 1,
    /** Erzfeind: Flamme am Pin */
    val nemesis: Boolean = false,
    val onClick: (() -> Unit)? = null,
)

private val PIN_WIDTH = 96.dp
private val PIN_HEIGHT = 112.dp
private val FIGURE_HEIGHT = 78.dp
/** Abstand der Füße vom unteren Rand, darunter liegt der Bodenring */
private val FEET = 16.dp
const val FRAME_MS = 83L // 12 Bilder pro Sekunde
/** Kreis auf dem Boden, passend zur gekippten Karte */
private const val GROUND = 0.5f
private val NightLight = Color(0xFFFFF5D6)
private val NemesisOrange = Color(0xFFFF731A)
private val BountyRed = Color(0xFFFF2938)
private val GoldRing = listOf(Color(0xFFFFE066), Color(0xFFD18C14), Color(0xFFFFF5AD), Color(0xFFC78010), Color(0xFFFFE066))

/** Alle Figuren über der Karte; weiter unten stehende verdecken die hinteren. */
@Composable
fun BoxScope.FigurePins(pins: List<FigurePin>, projector: MapProjector, glow: Float) {
    val clock = animationClock()
    pins.forEach { pin -> key(pin.key) { FigurePinView(pin, projector, clock, glow) } }
}

/** Welche Figur an dieser Stelle liegt (die vorderste zuerst); Tipps kommen von der Karte, damit Drehen und Zoomen auch auf Figuren geht. */
fun pinAt(tap: Offset, pins: List<FigurePin>, projector: MapProjector, density: Float): FigurePin? =
    pins.filter { it.onClick != null }
        .mapNotNull { pin ->
            val p = projector.toScreen(pin.at) ?: return@mapNotNull null
            val x = p.x + pin.dx.toFloat() * density
            val y = p.y + pin.dy.toFloat() * density
            val hit = (tap.x - x).absoluteValue <= 28 * density && tap.y in (y - 90 * density)..(y + 14 * density)
            if (hit) pin to y else null
        }
        .maxByOrNull { it.second }?.first

@Composable
private fun FigurePinView(pin: FigurePin, projector: MapProjector, clock: LongState, glow: Float) {
    // Spieler gleiten zur neuen Position statt zu springen. Relativ zum Startpunkt gerechnet, weil die Animation nur Float kann.
    val origin = remember { pin.at }
    val at by animateValueAsState(pin.at, remember(origin) { converter(origin) }, tween(800), label = "position")
    val sheet by rememberFigure(pin.character)
    val seed = remember(pin.key) { pin.key.hashCode().absoluteValue % GameCharacter.SHEET_FRAMES }

    val bountyText = stringResource(R.string.bounty_tag)
    val nemesisText = stringResource(R.string.nemesis)
    val levelText = stringResource(R.string.character_level, pin.level)

    Box(
        Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(placeable.width, placeable.height) {
                    val p = projector.toScreen(at) ?: return@layout
                    val x = p.x + pin.dx.dp.toPx()
                    val y = p.y + pin.dy.dp.toPx()
                    placeable.place(
                        (x - placeable.width / 2f).roundToInt(),
                        (y - placeable.height + FEET.toPx()).roundToInt(),
                        zIndex = y,
                    )
                }
            }
            .size(PIN_WIDTH, PIN_HEIGHT)
            .clearAndSetSemantics {
                contentDescription = listOfNotNull(pin.label, bountyText.takeIf { pin.bounty }, nemesisText.takeIf { pin.nemesis }, levelText.takeIf { pin.level > 1 }, pin.emote?.let { it.sticker?.label ?: it.emoji }).joinToString(", ")
                pin.onClick?.let { click ->
                    role = Role.Button
                    onClick { click(); true }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val now = clock.longValue
            val feet = Offset(size.width / 2, size.height - FEET.toPx())
            if (pin.own) {
                // Radar-Wellen um die eigene Figur
                for (i in 0..1) {
                    val phase = (now % 2_000 / 2_000f + i * 0.5f) % 1f
                    groundRing(feet, 50.dp.toPx() + 46.dp.toPx() * phase, SolidColor(pin.ring.copy(alpha = 0.8f * (1 - phase))), 3.dp.toPx())
                }
            }
            val pulse = (sin(now / 1_000f * 3) + 1) / 2
            // Lichtfleck am Boden, damit Figuren auf der dunklen Karte auffallen
            if (glow > 0) groundGlow(feet, 46.dp.toPx(), NightLight.copy(alpha = 0.7f * glow))
            CharacterTier.of(pin.level)?.let { groundGlow(feet, (44 + 5 * pulse).dp.toPx(), Color(it.color).copy(alpha = 0.75f)) }
            if (pin.bounty) groundGlow(feet, (42 + 8 * pulse).dp.toPx(), BountyRed.copy(alpha = 0.6f + 0.3f * pulse))
            val shadow = Size(42.dp.toPx(), 42.dp.toPx() * GROUND)
            drawOval(Color.Black.copy(alpha = 0.3f), Offset(feet.x - shadow.width / 2, feet.y - shadow.height / 2), shadow)
            when {
                pin.bounty -> groundRing(feet, 54.dp.toPx(), SolidColor(BountyRed), 5.dp.toPx())
                pin.goldFrame -> groundRing(feet, 54.dp.toPx(), Brush.sweepGradient(GoldRing, feet), 5.dp.toPx())
                else -> groundRing(feet, 54.dp.toPx(), SolidColor(pin.ring), 3.dp.toPx())
            }
            sheet?.let { drawFigure(it, (now / FRAME_MS).toInt() + seed, feet.copy(y = feet.y + 5.dp.toPx()), FIGURE_HEIGHT.toPx()) }
        }
        if (pin.emote != null) {
            EmoteBubble(pin.emote, 26.sp, 64.dp, Modifier.align(Alignment.TopCenter))
        } else if (pin.bounty) {
            Text(
                "👑 $bountyText", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp, maxLines = 1, softWrap = false,
                modifier = Modifier.align(Alignment.TopCenter).background(BountyRed, RoundedCornerShape(50))
                    .border(1.dp, Color.White, RoundedCornerShape(50)).padding(horizontal = 7.dp, vertical = 3.dp),
            )
        } else if (pin.count > 1) {
            Text(
                "👥 ${pin.count}",
                color = ChallengrDark, fontWeight = FontWeight.Black, fontSize = 13.sp,
                modifier = Modifier.align(Alignment.TopCenter)
                    .background(ChallengrYellow, RoundedCornerShape(50))
                    .border(2.dp, Color.White, RoundedCornerShape(50))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
        if (pin.nemesis) {
            Text(
                "🔥", fontSize = 13.sp,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 8.dp)
                    .background(NemesisOrange, CircleShape).border(1.5.dp, Color.White, CircleShape).padding(3.dp),
            )
        }
        if (pin.level > 1) {
            val tier = CharacterTier.of(pin.level)
            Text(
                "${pin.level}", color = if (tier == null) Color.White else ChallengrDark, fontWeight = FontWeight.Black, fontSize = 11.sp, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 8.dp).widthIn(min = 20.dp)
                    .background(tier?.let { Color(it.color) } ?: Color.Black.copy(alpha = 0.6f), CircleShape).border(1.5.dp, Color.White, CircleShape).padding(vertical = 1.dp),
            )
        }
    }
}

private fun DrawScope.groundGlow(center: Offset, radius: Float, color: Color) = scale(1f, GROUND, center) {
    drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), center, radius), radius, center)
}

private fun DrawScope.groundRing(center: Offset, width: Float, color: Brush, stroke: Float) {
    val size = Size(width, width * GROUND)
    drawOval(color, Offset(center.x - size.width / 2, center.y - size.height / 2), size, style = Stroke(stroke))
}

/** Gemeinsame Uhr für alle Figuren, 12-mal pro Sekunde; steht, wenn Animationen am Gerät ausgeschaltet sind. */
@Composable
fun animationClock(): LongState {
    val resolver = LocalContext.current.contentResolver
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val time = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        if (Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return@LaunchedEffect
        // Im Hintergrund anhalten, spart Akku
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                time.longValue += FRAME_MS
                delay(FRAME_MS)
            }
        }
    }
    return time
}

private fun converter(origin: GeoPoint) = TwoWayConverter<GeoPoint, AnimationVector2D>(
    convertToVector = {
        AnimationVector2D(((it.latitude - origin.latitude) * 1e5).toFloat(), ((it.longitude - origin.longitude) * 1e5).toFloat())
    },
    convertFromVector = { GeoPoint(origin.latitude + it.v1 / 1e5, origin.longitude + it.v2 / 1e5) },
)
