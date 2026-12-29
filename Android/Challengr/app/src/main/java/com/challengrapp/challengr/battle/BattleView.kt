package com.challengrapp.challengr.battle

import android.Manifest
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import com.challengrapp.challengr.logic.characterName
import com.challengrapp.challengr.logic.isRival
import com.challengrapp.challengr.logic.lore
import com.challengrapp.challengr.ui.StickerImage
import com.challengrapp.challengr.R
import com.challengrapp.challengr.logic.BattleScreen
import com.challengrapp.challengr.logic.ChallengeSeed
import com.challengrapp.challengr.logic.GeoPoint
import com.challengrapp.challengr.logic.LoudnessScore
import com.challengrapp.challengr.logic.ReactionRules
import com.challengrapp.challengr.logic.serverText
import com.challengrapp.challengr.map.FigureBadge
import com.challengrapp.challengr.sound.SoundEffect
import com.challengrapp.challengr.sound.Sounds
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrGradient
import com.challengrapp.challengr.ui.theme.ChallengrRed
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class Stage { INTRO, READY, RUNNING }

/** Laufendes Battle: Erklärung, „Bereit machen“, Challenge, dann warten auf den Gegner. */
@Composable
fun BattleView(battle: BattleInfo, state: BattleState, ownName: String, own: GeoPoint?, battles: BattleController) {
    var askSurrender by remember { mutableStateOf(false) }
    // Schon abgegeben (nach einem Neustart): nicht noch einmal spielen
    var stage by remember { mutableStateOf(if (battle.screen.isMeasured && !state.submitted) Stage.INTRO else Stage.RUNNING) }
    val restored = remember { state.submitted }

    KeepScreenOn()
    BackHandler { if (!state.submitted) askSurrender = true }

    Box(Modifier.fillMaxSize().background(ChallengrDark).background(ChallengrGradient).catchTaps {}) {
        when {
            battle.screen == BattleScreen.QUIZ -> QuizShow(battle, state.quiz, ownName, battles)
            restored -> Waiting(battle)
            battle.screen == BattleScreen.UNSUPPORTED -> Page {
                BattleHeader(battle)
                GameText(serverText(battle.text), 20.sp)
                GameText(stringResource(R.string.unsupported_running), color = ChallengrYellow)
            }
            stage == Stage.INTRO -> Intro(battle.screen) { stage = Stage.READY }
            stage == Stage.READY -> GetReady(battle.screen.intro.readySeconds) { stage = Stage.RUNNING }
            battle.screen == BattleScreen.REACTION -> ReactionChallenge(battle, battles)
            battle.screen == BattleScreen.TIMING -> TimingChallenge(battle, battles)
            battle.screen == BattleScreen.SPRINT -> SprintChallenge(battle, battles)
            battle.screen == BattleScreen.SHAKE -> ShakeChallenge(battle, battles)
            battle.screen == BattleScreen.LOUDNESS -> LoudnessChallenge(battle, battles)
            battle.screen == BattleScreen.COMPASS -> CompassChallenge(battle, own, battles)
            battle.screen == BattleScreen.COUNTRY -> CountryChallenge(battle, own, battles)
            else -> GenericChallenge(battle, state, battles)
        }
        if (!state.submitted) {
            TextButton(
                onClick = { askSurrender = true },
                modifier = Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(8.dp)
                    .background(ChallengrDark.copy(alpha = 0.6f), RoundedCornerShape(20.dp)),
            ) { Text(stringResource(R.string.surrender), color = Color.White, fontWeight = FontWeight.Bold) }
        }
    }

    if (askSurrender) {
        AlertDialog(
            onDismissRequest = { askSurrender = false },
            title = { Text(stringResource(R.string.surrender_title)) },
            text = { Text(stringResource(R.string.surrender_text)) },
            confirmButton = {
                TextButton({ askSurrender = false; battles.surrender() }) { Text(stringResource(R.string.surrender), color = ChallengrYellow) }
            },
            dismissButton = { TextButton({ askSurrender = false }) { Text(stringResource(R.string.keep_playing), color = Color.White) } },
        )
    }
}

/** Beim Lesen, Laufen oder Warten tippt man länger nicht. Ginge der Bildschirm aus, wäre man bald offline und verpasst das Ergebnis. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
internal fun Page(footer: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val small = isSmallScreen()
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(start = 24.dp, end = 24.dp, top = if (small) 56.dp else 64.dp, bottom = if (small) 16.dp else 64.dp)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (small) 12.dp else 20.dp, Alignment.CenterVertically),
            content = content,
        )
        // Bleibt auch bei großer Schrift und kleinem Display sichtbar
        footer?.let { Box(Modifier.padding(top = 12.dp)) { it() } }
    }
}

/** Kleine Handys, z. B. 360 × 640 dp */
@Composable
internal fun isSmallScreen() = LocalConfiguration.current.screenHeightDp < 700

@Composable
private fun BattleHeader(battle: BattleInfo) {
    FigureBadge(battle.opponentCharacter, ChallengrYellow, 104.dp)
    GameText(stringResource(R.string.against, battle.opponentName), 20.sp, weight = FontWeight.Black)
}

@Composable
private fun Waiting(battle: BattleInfo) = Page {
    BattleHeader(battle)
    GameText(stringResource(R.string.waiting_for, battle.opponentName))
}

private class IntroText(val title: Int, val steps: List<Int>, val goal: Int, val readySeconds: Int = 3, val warning: Int? = null)

/** Gleiche Texte und Zeiten wie iOS `ChallengeIntro`. */
private val BattleScreen.intro: IntroText
    get() = when (this) {
        BattleScreen.SPRINT -> IntroText(
            R.string.sprint_title, listOf(R.string.sprint_step1, R.string.sprint_step2, R.string.sprint_step3), R.string.sprint_goal, readySeconds = 5,
        )
        BattleScreen.COMPASS -> IntroText(
            R.string.compass_title,
            listOf(R.string.compass_step1, R.string.compass_step2, R.string.compass_step3, R.string.compass_step4), R.string.compass_goal,
        )
        BattleScreen.COUNTRY -> IntroText(
            R.string.country_title, listOf(R.string.country_step1, R.string.country_step2, R.string.country_step3), R.string.country_goal,
        )
        BattleScreen.SHAKE -> IntroText(R.string.shake_title, listOf(R.string.shake_step1, R.string.shake_step2), R.string.shake_goal)
        BattleScreen.LOUDNESS -> IntroText(
            R.string.loudness_title, listOf(R.string.loudness_step1, R.string.loudness_step2, R.string.loudness_step3), R.string.loudness_goal,
            readySeconds = 5, warning = R.string.loudness_warning,
        )
        BattleScreen.REACTION -> IntroText(
            R.string.reaction_title, listOf(R.string.reaction_step1, R.string.reaction_step2, R.string.reaction_step3), R.string.reaction_goal,
        )
        BattleScreen.TIMING -> IntroText(
            R.string.timing_title, listOf(R.string.timing_step1, R.string.timing_step2, R.string.timing_step3), R.string.timing_goal,
        )
        BattleScreen.QUIZ, BattleScreen.GENERIC, BattleScreen.UNSUPPORTED -> error("$this hat keine Erklärung")
    }

/** Erklärung vor der Challenge; startet nach 20 s von selbst. */
@Composable
private fun Intro(screen: BattleScreen, onStart: () -> Unit) {
    val context = LocalContext.current
    // Solange die Mikrofon-Frage offen ist, steht die Uhr; sonst liefe die Messung unter dem Dialog ab
    var asking by remember { mutableStateOf(screen == BattleScreen.LOUDNESS && !Microphone.isAllowed(context)) }
    if (asking) AskForMicrophone { asking = false }
    var left by remember { mutableIntStateOf(20) }
    LaunchedEffect(asking) {
        if (asking) return@LaunchedEffect
        while (left > 0) { delay(1_000); left-- }
        onStart()
    }
    val intro = screen.intro
    Page(footer = { GameButton(stringResource(R.string.lets_go) + " ($left)", ChallengrYellow, onClick = onStart) }) {
        GameText(stringResource(R.string.how_it_works), 14.sp, ChallengrYellow, FontWeight.Black)
        GameText(stringResource(intro.title), 30.sp, weight = FontWeight.Black)
        intro.steps.forEachIndexed { i, step ->
            Row(
                Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp)).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${i + 1}", color = ChallengrYellow, fontWeight = FontWeight.Black, fontSize = 22.sp)
                Text(stringResource(step), color = Color.White, fontSize = 16.sp)
            }
        }
        intro.warning?.let { GameText("⚠️ " + stringResource(it), 14.sp) }
        GameText(stringResource(intro.goal), color = ChallengrYellow)
    }
}

@Composable
private fun AskForMicrophone(onAnswer: () -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onAnswer() }
    LaunchedEffect(Unit) { launcher.launch(Manifest.permission.RECORD_AUDIO) }
}

/** Kurz warten: Beim Reaktions-Test würde man sonst zu früh tippen, beim Sprint sucht man freie Bahn. */
@Composable
private fun GetReady(seconds: Int, onDone: () -> Unit) {
    var left by remember { mutableIntStateOf(seconds) }
    LaunchedEffect(Unit) {
        while (left > 0) {
            if (left <= 3) Sounds.play(SoundEffect.COUNTDOWN_TICK)
            delay(1_000)
            left--
        }
        Sounds.play(SoundEffect.COUNTDOWN_GO)
        onDone()
    }
    Page {
        GameText(stringResource(R.string.get_ready), 24.sp, ChallengrYellow, FontWeight.Black)
        GameText("$left", 120.sp, weight = FontWeight.Black)
    }
}

/** Mutprobe oder Community-Challenge: keine Messung. Schaffen es beide, ist es unentschieden. */
@Composable
private fun GenericChallenge(battle: BattleInfo, state: BattleState, battles: BattleController) = Page {
    BattleHeader(battle)
    GameText(serverText(battle.text), 24.sp, weight = FontWeight.Black)
    if (state.opponentFinished) GameText(stringResource(R.string.opponent_done, battle.opponentName), color = ChallengrYellow)
    if (state.submitted) {
        GameText(stringResource(R.string.waiting_for, battle.opponentName))
    } else {
        GameButton(stringResource(R.string.done_button), ChallengrGreen) { battles.finished() }
    }
}

/** Messwert abgeben; ohne Verbindung jede Sekunde neu, bis er draußen ist. Vorher kurz den eigenen Wert zeigen. */
@Composable
internal fun SubmitMetric(battles: BattleController, type: String, field: String, value: Double, showMs: Long) {
    LaunchedEffect(Unit) {
        delay(showMs)
        while (!battles.submitMetric(type, field, value)) delay(1_000)
    }
}

private sealed interface Reaction {
    data object Wait : Reaction
    data object Go : Reaction
    data object TooEarly : Reaction
    data class Hit(val ms: Double) : Reaction
    data object Done : Reaction
}

/** 3 Runden: rot, dann grün, sofort tippen. Zeiten und Strafen wie iOS `ReactionChallengeView`; gezählt wird auch hier beim Loslassen. */
@Composable
private fun ReactionChallenge(battle: BattleInfo, battles: BattleController) {
    val delays = remember { ChallengeSeed.reactionDelays(battle.id) }
    var times by remember { mutableStateOf(emptyList<Double>()) }
    var phase by remember { mutableStateOf<Reaction>(Reaction.Wait) }
    var greenAt by remember { mutableStateOf(0L) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(phase) {
        when (phase) {
            Reaction.Wait -> {
                delay((delays[times.size] * 1_000).toLong())
                greenAt = SystemClock.elapsedRealtime()
                phase = Reaction.Go
            }
            Reaction.Go -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                delay(ReactionRules.MAX_WAIT_MS.toLong())
                times = times + ReactionRules.PENALTY_MS
                phase = Reaction.Hit(ReactionRules.PENALTY_MS)
            }
            Reaction.TooEarly, is Reaction.Hit -> {
                delay(if (phase == Reaction.TooEarly) 1_200 else 1_000)
                phase = if (times.size < ReactionRules.ROUNDS) Reaction.Wait else Reaction.Done
            }
            Reaction.Done -> {}
        }
    }

    val color = when (phase) {
        Reaction.Wait -> ChallengrRed
        Reaction.Go -> ChallengrGreen
        Reaction.TooEarly -> Color(0xFFD9730D)
        else -> Color.Transparent
    }
    Box(
        Modifier.fillMaxSize().background(color).clickable(
            remember { MutableInteractionSource() }, indication = null, enabled = phase != Reaction.Done,
        ) {
            when (phase) {
                Reaction.Wait -> { times = times + ReactionRules.PENALTY_MS; phase = Reaction.TooEarly }
                Reaction.Go -> {
                    val ms = (SystemClock.elapsedRealtime() - greenAt).toDouble()
                    times = times + ms
                    phase = Reaction.Hit(ms)
                    Sounds.play(SoundEffect.CLICK)
                }
                else -> {}
            }
        }
    ) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            when (val p = phase) {
                Reaction.Wait -> Headline(R.string.reaction_wait, R.string.reaction_wait_hint)
                Reaction.Go -> Headline(R.string.reaction_go, R.string.reaction_go_hint)
                Reaction.TooEarly -> Headline(R.string.reaction_early, R.string.reaction_early_hint)
                is Reaction.Hit -> GameText("${p.ms.toInt()} ms", 56.sp, weight = FontWeight.Black)
                Reaction.Done -> {
                    val average = ReactionRules.average(times)
                    GameText(stringResource(R.string.reaction_average), 16.sp, ChallengrYellow, FontWeight.Black)
                    GameText("${average.toInt()} ms", 56.sp, weight = FontWeight.Black)
                    GameText(stringResource(R.string.waiting_for, battle.opponentName))
                    SubmitMetric(battles, "reaction-result", "ms", average, showMs = 2_500)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(ReactionRules.ROUNDS) { i ->
                    GameText(
                        times.getOrNull(i)?.let { "${it.toInt()} ms" } ?: "–", 16.sp,
                        modifier = Modifier.weight(1f).background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(12.dp)).padding(vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Headline(title: Int, hint: Int) {
    GameText(stringResource(title), 48.sp, weight = FontWeight.Black)
    GameText(stringResource(hint), 18.sp)
}

/** Start tippen, nach genau X Sekunden stoppen, ohne Uhr. Die laufende Zeit nie zeigen. */
@Composable
private fun TimingChallenge(battle: BattleInfo, battles: BattleController) {
    val target = remember { ChallengeSeed.timingTarget(battle.id) }
    var startedAt by remember { mutableStateOf<Long?>(null) }
    var elapsedMs by remember { mutableStateOf<Long?>(null) }
    val stop = { startedAt?.let { if (elapsedMs == null) { elapsedMs = SystemClock.elapsedRealtime() - it; Sounds.play(SoundEffect.COUNTDOWN_GO) } }; Unit }

    // Wer gar nicht stoppt: nach der dreifachen Zielzeit automatisch
    LaunchedEffect(startedAt) {
        if (startedAt != null) {
            delay(target * 3_000L)
            stop()
        }
    }

    Page {
        GameText(stringResource(R.string.timing_target, target), 28.sp, weight = FontWeight.Black)
        val elapsed = elapsedMs
        if (elapsed == null) {
            val running = startedAt != null
            GameText(stringResource(if (running) R.string.timing_count else R.string.timing_no_clock), 16.sp)
            Button(
                onClick = { if (running) stop() else { startedAt = SystemClock.elapsedRealtime(); Sounds.play(SoundEffect.CLICK) } },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (running) ChallengrRed else ChallengrYellow,
                    contentColor = if (running) Color.White else ChallengrDark,
                ),
                modifier = Modifier.size(220.dp),
            ) { Text(stringResource(if (running) R.string.timing_stop else R.string.timing_start), fontWeight = FontWeight.Black, fontSize = 36.sp) }
        } else {
            val offMs = abs(elapsed - target * 1_000L).toDouble()
            GameText(stringResource(R.string.timing_your_time), 16.sp, ChallengrYellow, FontWeight.Black)
            GameText(stringResource(R.string.seconds, elapsed / 1000.0), 56.sp, weight = FontWeight.Black)
            GameText(stringResource(R.string.timing_off, offMs / 1000.0), 20.sp)
            GameText(stringResource(R.string.waiting_for, battle.opponentName))
            SubmitMetric(battles, "timing-result", "ms", offMs, showMs = 3_000)
        }
    }
}

/** Ergebnis aus Sicht des eigenen Spielers. */
@Composable
fun ResultView(result: BattleResult, state: BattleState, ownName: String, battles: BattleController) {
    BackHandler(onBack = battles::closeResult)
    val won = result.outcome == Outcome.WIN
    val title = stringResource(
        when (result.outcome) {
            Outcome.WIN -> R.string.result_win
            Outcome.LOSS -> R.string.result_loss
            Outcome.DRAW -> R.string.result_draw
            Outcome.CONFLICT -> R.string.result_conflict
        }
    )
    val ownValue = result.metric?.let { metricText(it.key, it.own) }
    val opponentValue = result.metric?.let { metricText(it.key, it.opponent) }
    val share = ResultShareContent(
        result.outcome, title, if (result.practice) stringResource(R.string.practice_result) else modeText(result.mode).removePrefix("🏆 "), ownName, result.ownCharacter, result.opponentCharacter,
        result.shareTrophies, ownValue, opponentValue,
    )
    Box(Modifier.fillMaxSize().background(ChallengrDark).background(ChallengrGradient).catchTaps {}) {
        Page(footer = { RematchBar(result, state.rematchPhase, state.answering, battles) }) {
            GameText(title, 40.sp, if (won) ChallengrYellow else Color.White, FontWeight.Black)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Side(ownName, won, ownValue, Modifier.weight(1f)) {
                    FigureBadge(result.ownCharacter, if (won) ChallengrYellow else Color.Gray, 112.dp)
                }
                Side(result.opponentName, result.outcome == Outcome.LOSS, opponentValue, Modifier.weight(1f)) {
                    FigureBadge(result.opponentCharacter, if (result.outcome == Outcome.LOSS) ChallengrYellow else Color.Gray, 112.dp)
                }
            }
            GameText(
                when {
                    result.practice -> stringResource(R.string.practice_result)
                    !result.mode.isRanked -> stringResource(R.string.result_friendly)
                    result.rated == false -> stringResource(R.string.result_unrated)
                    else -> "%+d 🏆".format(result.trophyDelta)
                },
                18.sp,
            )
            if (result.ownCharacter.isRival(result.opponentCharacter)) GameText("⚔️ " + stringResource(R.string.rival_duel), 15.sp, ChallengrYellow, FontWeight.Black)
            if (result.outcome == Outcome.LOSS) {
                // Für dasselbe Battle immer derselbe Spruch
                val lines = result.opponentCharacter.lore.victory
                GameText("„${stringResource(lines[(result.battleId % lines.size).toInt()])}“", 16.sp, Color.White.copy(alpha = 0.85f))
            }
            Rewards(result)
        }
        ShareButton(share, Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(8.dp))
    }
}

/** Was es zum Ergebnis dazugab; meistens nichts. */
@Composable
private fun Rewards(result: BattleResult) {
    if (result.bountyBonus > 0) RewardRow(stringResource(R.string.reward_bounty, result.bountyBonus), null) { Text("👑", fontSize = 32.sp) }
    result.levelUp?.let { level ->
        RewardRow(stringResource(R.string.reward_level, characterName(result.ownCharacter), level), null) {
            Image(painterResource(result.ownCharacter.figure), null, Modifier.size(52.dp))
        }
    }
    result.sticker?.let { sticker ->
        RewardRow(stringResource(R.string.reward_sticker), stringResource(R.string.reward_sticker_text, sticker.label)) { StickerImage(sticker, Modifier.size(56.dp), animated = true) }
    }
    result.secret?.let { figure ->
        RewardRow(stringResource(R.string.reward_secret), stringResource(R.string.notice_unlocked, characterName(figure))) {
            Image(painterResource(figure.figure), null, Modifier.size(56.dp))
        }
    }
}

@Composable
private fun RewardRow(title: String, text: String?, picture: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp)).border(2.dp, ChallengrYellow, RoundedCornerShape(16.dp))
            .padding(12.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        picture()
        Column {
            Text(title, color = ChallengrYellow, fontWeight = FontWeight.Black, fontSize = 17.sp)
            text?.let { Text(it, color = Color.White, fontSize = 14.sp) }
        }
    }
}

@Composable
private fun ShareButton(content: ResultShareContent, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    IconButton(
        onClick = {
            busy = true
            scope.launch {
                try {
                    ResultShare.share(context, content)
                } catch (e: IOException) {
                    Log.w("ResultShare", "Bild konnte nicht gespeichert werden", e) // Speicher voll
                }
                busy = false
            }
        },
        modifier = modifier.background(ChallengrDark.copy(alpha = 0.6f), CircleShape),
        enabled = !busy,
    ) { Icon(Icons.Default.Share, stringResource(R.string.share_result), tint = Color.White) }
}

@Composable
private fun Side(name: String, winner: Boolean, value: String?, modifier: Modifier, figure: @Composable () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GameText(if (winner) "👑" else " ", 28.sp)
        figure()
        FittingName(name, 17.sp, minSize = 10.sp)
        value?.let { GameText(it, 20.sp, ChallengrYellow, FontWeight.Black) }
    }
}

/** Messwerte, die es auf Android gibt; andere ohne Anzeige. */
@Composable
private fun metricText(key: String, value: Double): String? = when (key) {
    "reaction" -> "${value.toInt()} ms"
    "quiz" -> stringResource(R.string.quiz_points, value.toInt())
    "timing" -> stringResource(R.string.timing_off, value / 1000)
    "sprint" -> stringResource(R.string.meters, value)
    "shake" -> stringResource(R.string.points, value.toInt())
    "loudness" -> stringResource(R.string.loudness_points, LoudnessScore.points(value))
    "compass", "country" -> stringResource(R.string.degrees_off, value.roundToInt())
    else -> null
}
