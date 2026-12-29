package com.challengrapp.challengr.battle

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.challengrapp.challengr.R
import com.challengrapp.challengr.logic.ChallengeSeed
import com.challengrapp.challengr.logic.CompassRules
import com.challengrapp.challengr.logic.Country
import com.challengrapp.challengr.logic.GeoPoint
import com.challengrapp.challengr.logic.LoudnessScore
import com.challengrapp.challengr.logic.ShakeScore
import com.challengrapp.challengr.logic.SprintTrack
import com.challengrapp.challengr.map.LocationTracker
import com.challengrapp.challengr.net.PlayerApi
import com.challengrapp.challengr.sound.SoundEffect
import com.challengrapp.challengr.sound.Sounds
import com.challengrapp.challengr.ui.succeeds
import com.challengrapp.challengr.ui.theme.ChallengrRed
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Restsekunden nach echter Uhr. `onEnd` läuft genau einmal. */
@Composable
private fun countdown(seconds: Int, onEnd: () -> Unit): Int {
    var left by remember { mutableIntStateOf(seconds) }
    val end by rememberUpdatedState(onEnd)
    LaunchedEffect(Unit) {
        val stopAt = SystemClock.elapsedRealtime() + seconds * 1_000L
        while (true) {
            val ms = stopAt - SystemClock.elapsedRealtime()
            if (ms <= 0) break
            left = ((ms + 999) / 1_000).toInt()
            delay(ms - (left - 1) * 1_000L)
        }
        left = 0
        end()
    }
    return left
}

/** Ring, der mit der Zeit leer wird, darunter die Sekunden. */
@Composable
private fun TimeRing(left: Int, total: Int, content: @Composable () -> Unit) {
    val part by animateFloatAsState(left.toFloat() / total, tween(1_000, easing = LinearEasing), label = "Zeit")
    val color = if (left <= 3) ChallengrRed else ChallengrYellow
    Box(Modifier.size(ringSize()), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(5.dp)) {
            val stroke = Stroke(10.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(Color.White.copy(alpha = 0.15f), style = stroke)
            drawArc(color, -90f, 360f * part, useCenter = false, style = stroke)
        }
        content()
    }
    GameText("$left", 32.sp, color, FontWeight.Black)
}

@Composable
private fun ringSize() = if (isSmallScreen()) 190.dp else 264.dp

@Composable
private fun RingValue(label: String, value: String, unit: String? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        GameText(label, if (isSmallScreen()) 11.sp else 14.sp, ChallengrYellow, FontWeight.Black, Modifier.widthIn(max = ringSize() - 56.dp))
        GameText(value, if (isSmallScreen()) 42.sp else 60.sp, weight = FontWeight.Black)
        unit?.let { GameText(it, if (isSmallScreen()) 12.sp else 16.sp, modifier = Modifier.widthIn(max = ringSize() - 56.dp)) }
    }
}

/** Kurzer Stoß, wenn es losgeht oder aufhört: Beim Laufen und Schütteln schaut niemand aufs Display. */
@Composable
private fun Buzz(key: Any, done: Boolean) {
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(key) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (done) Sounds.play(SoundEffect.COUNTDOWN_GO) // fertig; den Start hört man schon vom Countdown
    }
}

/** 15 Sekunden so weit wie möglich vom Startpunkt weg (Luftlinie), wie iOS `SprintChallengeView`. */
@Composable
internal fun SprintChallenge(battle: BattleInfo, battles: BattleController) {
    val context = LocalContext.current
    var track by remember { mutableStateOf(SprintTrack()) }
    var done by remember { mutableStateOf(false) }
    val precise = remember { hasPreciseLocation(context) }
    LaunchedEffect(done) {
        if (!done) LocationTracker.updates(context, intervalMs = 1_000, minMeters = 0f).collect {
            track = track.add(GeoPoint(it.latitude, it.longitude), it.accuracy)
        }
    }
    Buzz(done, done)
    val meters = stringResource(R.string.meters, track.meters)
    Page {
        if (done) {
            Finished(battle, stringResource(R.string.sprint_distance), meters)
            SubmitMetric(battles, "sprint-result", "distance", track.meters, showMs = 0)
        } else {
            GameText(stringResource(R.string.sprint_run), 48.sp, weight = FontWeight.Black)
            val left = countdown(SprintTrack.SECONDS) { done = true }
            TimeRing(left, SprintTrack.SECONDS) { RingValue(stringResource(R.string.sprint_distance), meters) }
            GameText(stringResource(R.string.sprint_hint), 18.sp)
        }
        if (!precise) GameText(stringResource(R.string.sprint_precise), 14.sp, ChallengrYellow)
    }
}

private fun hasPreciseLocation(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** 10 Sekunden so stark wie möglich, wie iOS `ShakeChallengeView`. */
@Composable
internal fun ShakeChallenge(battle: BattleInfo, battles: BattleController) {
    val context = LocalContext.current
    val score = remember { ShakeScore() }
    var points by remember { mutableIntStateOf(0) }
    var intensity by remember { mutableDoubleStateOf(0.0) }
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(done) {
        if (!done) MotionSensors.acceleration(context).collect {
            score.add(it.timeNs, it.x, it.y, it.z)
            points = score.total.toInt()
            intensity = score.intensity
        }
    }
    Buzz(done, done)
    Page {
        if (done) {
            Finished(battle, stringResource(R.string.shake_score), stringResource(R.string.points, points))
            SubmitMetric(battles, "shake-result", "shakes", points.toDouble(), showMs = 0)
        } else {
            GameText(stringResource(R.string.shake_now), 48.sp, weight = FontWeight.Black)
            val left = countdown(ShakeScore.SECONDS) { done = true }
            TimeRing(left, ShakeScore.SECONDS) {
                // Leuchtet umso heller, je stärker man schüttelt
                Canvas(Modifier.size(ringSize() - 40.dp)) { drawCircle(ChallengrRed.copy(alpha = (intensity * 0.7).toFloat())) }
                RingValue(stringResource(R.string.shake_score), "$points", stringResource(R.string.shake_points))
            }
            GameText(stringResource(R.string.shake_hint), 18.sp)
        }
    }
}

/** 10 Sekunden so laut wie möglich, der lauteste Moment zählt. Wie iOS `LoudnessChallengeView`. */
@Composable
internal fun LoudnessChallenge(battle: BattleInfo, battles: BattleController) {
    val context = LocalContext.current
    val score = remember { LoudnessScore() }
    var points by remember { mutableIntStateOf(0) }
    var levels by remember { mutableStateOf(emptyList<Float>()) }
    var done by remember { mutableStateOf(false) }
    val allowed = remember { Microphone.isAllowed(context) }
    var record by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(Unit) {
        succeeds {
            val best = PlayerApi.bestLoudness(battles.ownId)
            if (!done) record = best // danach könnte es schon der neue Wert sein
        }
    }
    LaunchedEffect(done) {
        // Das Ergebnis kann den Bildschirm sofort schließen, der Rekord soll trotzdem ankommen
        if (done && score.loudest > LoudnessScore.SILENCE) withContext(NonCancellable) {
            succeeds { PlayerApi.saveLoudness(battles.ownId, score.loudest) }
        }
    }
    LaunchedEffect(done) {
        if (done) return@LaunchedEffect
        Sounds.setRecording(true)
        try {
            val start = SystemClock.elapsedRealtime()
            Microphone.levels(context).collect {
                score.add(it, SystemClock.elapsedRealtime() - start)
                points = LoudnessScore.points(score.loudest)
                levels = (levels + LoudnessScore.points(it) / 100f).takeLast(WAVE_BARS)
            }
        } finally {
            Sounds.setRecording(false)
        }
    }
    Buzz(done, done)
    val value = stringResource(R.string.loudness_points, points)
    Page {
        if (done) {
            Finished(battle, stringResource(R.string.loudness_score), value)
            SubmitMetric(battles, "loudness-result", "loudness", score.loudest, showMs = 0)
        } else {
            GameText(stringResource(R.string.loudness_now), 48.sp, weight = FontWeight.Black)
            val left = countdown(LoudnessScore.SECONDS) {
                Sounds.setRecording(false) // vor dem Schlusston
                done = true
            }
            TimeRing(left, LoudnessScore.SECONDS) {
                RingValue(stringResource(R.string.loudness_score), "$points", stringResource(R.string.loudness_unit))
            }
            if (allowed) LoudnessWave(levels) else NoMicrophone()
            GameText(stringResource(R.string.loudness_hint), 18.sp)
        }
        record?.let {
            if (done && score.loudest > it) GameText(stringResource(R.string.loudness_new_record), 16.sp, ChallengrYellow, FontWeight.Black)
            else GameText(stringResource(R.string.loudness_record, LoudnessScore.points(it)), 14.sp)
        }
        if (done && !allowed) NoMicrophone()
    }
}

@Composable
private fun NoMicrophone() = GameText(stringResource(R.string.loudness_no_microphone), 14.sp, ChallengrYellow)

private const val WAVE_BARS = 40

/** Verlauf der Lautstärke, Balken wachsen von der Mitte nach oben und unten. */
@Composable
private fun LoudnessWave(levels: List<Float>) {
    Canvas(Modifier.fillMaxWidth().height(if (isSmallScreen()) 36.dp else 56.dp)) {
        val step = size.width / WAVE_BARS
        repeat(WAVE_BARS) { i ->
            val half = maxOf(2.dp.toPx(), size.height / 2 * (levels.getOrNull(i) ?: 0f)) - step * 0.3f
            val x = step * (i + 0.5f)
            drawLine(
                if (i < levels.size) ChallengrYellow else Color.White.copy(alpha = 0.2f),
                Offset(x, center.y - maxOf(half, 0f)), Offset(x, center.y + maxOf(half, 0f)), step * 0.6f, StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun Finished(battle: BattleInfo, label: String, value: String) {
    GameText(stringResource(R.string.finished), 40.sp, weight = FontWeight.Black)
    GameText(label, 16.sp, ChallengrYellow, FontWeight.Black)
    GameText(value, if (isSmallScreen()) 38.sp else 56.sp, weight = FontWeight.Black)
    GameText(stringResource(R.string.waiting_for, battle.opponentName))
}

/** Aktuelle Richtung; `null`, bis der Sensor etwas meldet. */
@Composable
private fun headingState(at: GeoPoint): State<Double?> {
    val context = LocalContext.current
    return produceState<Double?>(null) { MotionSensors.heading(context, at).collect { value = it } }
}

/** 10 s mit Anzeige ausrichten, 10 s blind zum Zielwinkel drehen, dann Auflösung. Wie iOS `CompassChallengeView`. */
@Composable
internal fun CompassChallenge(battle: BattleInfo, own: GeoPoint?, battles: BattleController) {
    val target = remember { ChallengeSeed.compassTarget(battle.id) }
    val heading by headingState(remember { own ?: CompassRules.FALLBACK })
    var blind by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var frozen by remember { mutableStateOf<Double?>(null) }
    Buzz(blind to done, done)
    Page {
        when {
            done -> {
                val yours = frozen?.toInt()?.toDouble()
                CompassReveal(yours, target.toDouble(), CompassRules.compassOff(frozen, target))
                GameText(stringResource(R.string.waiting_for, battle.opponentName))
                SubmitMetric(battles, "compass-result", "distance", CompassRules.compassOff(frozen, target), showMs = 3_000)
            }
            // eigener Schlüssel, damit Uhr und Ring für den zweiten Teil neu anfangen
            else -> key(blind) {
                GameText(stringResource(if (blind) R.string.compass_turn else R.string.compass_orient), 34.sp, weight = FontWeight.Black)
                val left = countdown(CompassRules.SECONDS) {
                    if (blind) { frozen = heading; done = true } else blind = true
                }
                TimeRing(left, CompassRules.SECONDS) {
                    if (blind) RingValue(stringResource(R.string.compass_target), "$target°") else CompassRose(heading)
                }
                GameText(stringResource(if (blind) R.string.compass_turn_hint else R.string.compass_orient_hint), 18.sp)
            }
        }
    }
}

/** Zum Land drehen und „Hier!“ tippen, nach 15 s automatisch. Wie iOS `CountryCompassView`. */
@Composable
internal fun CountryChallenge(battle: BattleInfo, own: GeoPoint?, battles: BattleController) {
    val from = remember { own ?: CompassRules.FALLBACK }
    val country = remember { ChallengeSeed.country(battle.id) }
    val target = remember { country.bearing(from.latitude, from.longitude) }
    val index = Country.all.indexOf(country)
    val name = stringArrayResource(R.array.countries)[index]
    val capital = stringResource(R.string.country_capital, stringArrayResource(R.array.capitals)[index])
    val heading by headingState(from)
    var done by remember { mutableStateOf(false) }
    var frozen by remember { mutableStateOf<Double?>(null) }
    val lock = { if (!done) { frozen = heading; done = true } }
    Buzz(done, done)
    Page(footer = if (done) null else { { GameButton(stringResource(R.string.country_here), ChallengrYellow, onClick = lock) } }) {
        GameText(name.uppercase(), 34.sp, weight = FontWeight.Black)
        if (done) {
            GameText(capital, 18.sp)
            val off = CompassRules.countryOff(frozen, target)
            CompassReveal(frozen, target, off)
            GameText(stringResource(R.string.waiting_for, battle.opponentName))
            SubmitMetric(battles, "country-result", "deviation", off, showMs = 3_500)
        } else {
            val left = countdown(CompassRules.COUNTRY_SECONDS, lock)
            TimeRing(left, CompassRules.COUNTRY_SECONDS) {
                Column(Modifier.padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    GameText(country.flag, if (isSmallScreen()) 56.sp else 88.sp)
                    GameText(capital, 16.sp)
                }
            }
            GameText(stringResource(R.string.country_hint, name), 16.sp)
        }
    }
}

/** Drehende Windrose: oben steht, wohin man schaut. Die Buchstaben bleiben aufrecht. */
@Composable
private fun CompassRose(heading: Double?) {
    val now = heading ?: 0.0
    val text = heading?.let { "${it.toInt()}°" } ?: "–"
    val points = listOf(0 to "N", 90 to stringResource(R.string.compass_east), 180 to "S", 270 to "W")
    val side = ringSize() - 28.dp
    val letters = side * 0.33f
    Box(Modifier.size(side).clearAndSetSemantics { contentDescription = text }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            repeat(36) { i ->
                val main = i % 9 == 0
                rotate((i * 10 - now).toFloat()) {
                    drawLine(
                        Color.White.copy(alpha = if (main) 0.9f else 0.35f),
                        Offset(center.x, 2.dp.toPx()), Offset(center.x, (if (main) 16 else 9).dp.toPx()), 2.dp.toPx(), StrokeCap.Round,
                    )
                }
            }
        }
        points.forEach { (degrees, letter) ->
            val angle = Math.toRadians(degrees - now)
            Column(
                Modifier.offset(letters * sin(angle).toFloat(), letters * -cos(angle).toFloat()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GameText(letter, 22.sp, if (degrees == 0) ChallengrRed else Color.White, FontWeight.Black)
                GameText("$degrees°", 12.sp, Color.White.copy(alpha = 0.75f))
            }
        }
        GameText(text, if (isSmallScreen()) 28.sp else 44.sp, ChallengrYellow, FontWeight.Black)
    }
}

/** Auflösung: eigene Richtung gelb, die richtige grün, darunter der Abstand. */
@Composable
private fun CompassReveal(yours: Double?, target: Double, off: Double) {
    GameText("N", 18.sp, ChallengrRed, FontWeight.Black)
    Canvas(Modifier.size(200.dp)) {
        drawCircle(Color.Black.copy(alpha = 0.35f))
        drawCircle(Color.White.copy(alpha = 0.25f), style = Stroke(2.dp.toPx()))
        fun needle(degrees: Double, color: Color) = rotate(degrees.toFloat()) {
            drawLine(color, center, Offset(center.x, 6.dp.toPx()), 6.dp.toPx(), StrokeCap.Round)
        }
        needle(target, ChallengrGreen)
        yours?.let { needle(it, ChallengrYellow) }
        drawCircle(Color.White, 5.dp.toPx())
    }
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        GameText("● " + stringResource(R.string.compass_right) + " ${target.toInt()}°", 15.sp, ChallengrGreen)
        GameText("● " + stringResource(R.string.you) + (yours?.let { " ${it.toInt()}°" } ?: " –"), 15.sp, ChallengrYellow)
    }
    GameText(stringResource(R.string.degrees_off, off.roundToInt()), 40.sp, if (off < 20) ChallengrGreen else Color.White, FontWeight.Black)
}
