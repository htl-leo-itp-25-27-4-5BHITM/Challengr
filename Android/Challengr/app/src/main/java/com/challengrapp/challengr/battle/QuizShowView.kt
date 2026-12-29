package com.challengrapp.challengr.battle

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.map.FRAME_MS
import com.challengrapp.challengr.map.animationClock
import com.challengrapp.challengr.map.drawFigure
import com.challengrapp.challengr.map.rememberFigure
import com.challengrapp.challengr.net.QuizApi
import com.challengrapp.challengr.net.QuizReportReason
import com.challengrapp.challengr.sound.SoundEffect
import com.challengrapp.challengr.sound.Sounds
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrRed
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin

private val QuizPurple = Color(0xFFAF52DE)
private val QuizGreen = Color(0xFF3DDC84)
/** Rot mit genug Kontrast auf dem dunklen Hintergrund */
private val QuizWarning = Color(0xFFFF6B6B)
private val AnswerColors = listOf(ChallengrRed, Color(0xFF1F6FD6), Color(0xFF9A6B00), Color(0xFF7A3DB8))
private const val LETTERS = "ABCD"

/** Quiz-Show wie iOS `QuizShowView`: Studio mit beiden Figuren, Frage, vier Antworten, Auflösung. Der Server gibt den Takt vor. */
@Composable
fun QuizShow(battle: BattleInfo, quiz: QuizState, ownName: String, battles: BattleController) {
    val haptic = LocalHapticFeedback.current
    val question = quiz.question
    val reveal = quiz.reveal
    // Melden liegt hier und nicht an der Karte: Der Dialog bleibt offen, wenn die nächste Frage kommt
    val scope = rememberCoroutineScope()
    var reporting by remember { mutableStateOf<Long?>(null) }
    var reported by remember { mutableStateOf(emptySet<Long>()) }
    LaunchedEffect(reveal) {
        if (reveal != null) {
            haptic.performHapticFeedback(if (reveal.own.points > 0) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
            Sounds.play(if (reveal.own.points > 0) SoundEffect.CORRECT else SoundEffect.CHALLENGE_CLOSED)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val small = maxHeight < 700.dp
        Column(
            // Scrollen ist nur der Rückfall für sehr große Schrift
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = if (small) 6.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (small) 8.dp else 14.dp),
        ) {
            // Rechts oben liegt „Aufgeben“ (BattleView)
            Box(Modifier.fillMaxWidth().heightIn(min = if (small) 56.dp else 64.dp).padding(end = 116.dp), contentAlignment = Alignment.CenterStart) {
                question?.let { RoundHeader(it) }
            }
            Studio(
                battle, quiz, ownName, compact = small && question != null,
                height = if (question == null) (if (small) 260.dp else 340.dp) else (if (small) 92.dp else 210.dp),
            )
            if (question == null) {
                QuizIntro()
            } else {
                Countdown(quiz, battles.now)
                // key statt AnimatedContent: Text und Antworten müssen immer zur selben Frage gehören
                key(question.round) {
                    QuestionCard(question, small, question.id in reported) { reporting = question.id }
                }
                Answers(question, quiz, battle.opponentName, battles)
                Status(quiz, battle.opponentName, battles.now)
            }
        }
    }

    reporting?.let { id ->
        ReportDialog(onClose = { reporting = null }) { reason ->
            reporting = null
            scope.launch {
                try {
                    QuizApi.report(id, reason)
                    reported = reported + id
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Fahne bleibt stehen, man kann es nochmal versuchen
                }
            }
        }
    }
}

@Composable
private fun QuizIntro() {
    GameText(stringResource(R.string.quiz_title), 44.sp, ChallengrYellow, FontWeight.Black)
    GameText(stringResource(R.string.quiz_rules), 16.sp, Color.White.copy(alpha = 0.85f))
    CircularProgressIndicator(color = ChallengrYellow)
    GameText(stringResource(R.string.quiz_soon), 14.sp, Color.White.copy(alpha = 0.75f), FontWeight.Medium)
}

@Composable
private fun RoundHeader(question: QuizQuestion) {
    // Links oben liegt 💬 (MapScreen)
    Column(Modifier.padding(start = 44.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        GameText(stringResource(R.string.quiz_round, question.round, question.rounds), 14.sp, weight = FontWeight.Black)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (round in 1..question.rounds) {
                val color = when {
                    round < question.round -> ChallengrYellow
                    round == question.round -> Color.White
                    else -> Color.White.copy(alpha = 0.25f)
                }
                Box(Modifier.size(if (round == question.round) 26.dp else 14.dp, 6.dp).background(color, CircleShape))
            }
        }
    }
}

// Studio

@Composable
private fun Studio(battle: BattleInfo, quiz: QuizState, ownName: String, compact: Boolean, height: Dp) {
    val shape = RoundedCornerShape(24.dp)
    val clock = animationClock()
    val own by rememberFigure(battle.ownCharacter)
    val opponent by rememberFigure(battle.opponentCharacter)
    val reveal = quiz.reveal
    // Flaches Studio: Figuren in die Mitte, sonst verdecken die Schilder die Köpfe
    val ownX = if (compact) 0.42f else 0.27f
    val deskWidth = if (compact) 0.14f else 0.34f
    Box(
        Modifier.fillMaxWidth().height(height).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF2A0F4A), Color(0xFF5B2A86), Color(0xFF1B0A2E))))
            .border(2.dp, QuizPurple.copy(alpha = 0.7f), shape),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val now = clock.longValue
            spotlight(size.width * ownX, now, ChallengrYellow)
            spotlight(size.width * (1 - ownX), now + 2_000, QuizPurple)
            contestant(own, size.width * ownX, size.width * deskWidth, now, ChallengrYellow, reveal?.let { it.own.points > 0 }, quiz.ownAnswer != null)
            contestant(opponent, size.width * (1 - ownX), size.width * deskWidth, now + 5 * FRAME_MS, QuizWarning, reveal?.let { it.opponent.points > 0 }, quiz.opponentAnswered)
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            ScoreSign(ownName, quiz.ownScore, reveal?.own?.points, reveal == null && quiz.ownAnswer != null, ChallengrYellow)
            ScoreSign(battle.opponentName, quiz.opponentScore, reveal?.opponent?.points, reveal == null && quiz.opponentAnswered, QuizWarning)
        }
    }
}

/** Lichtkegel von oben, schwenkt langsam. */
private fun DrawScope.spotlight(x: Float, now: Long, color: Color) {
    val cone = Path().apply {
        moveTo(x, -20f)
        lineTo(x - size.width * 0.22f, size.height)
        lineTo(x + size.width * 0.22f, size.height)
        close()
    }
    rotate(sin(now / 900f) * 7f, Offset(x, 0f)) {
        drawPath(cone, Brush.verticalGradient(listOf(color.copy(alpha = 0.38f), Color.Transparent)))
    }
}

/** Figur hinter dem Pult: hüpft bei richtig, wird dunkler bei falsch; der Knopf am Pult leuchtet nach der Antwort. */
private fun DrawScope.contestant(sheet: ImageBitmap?, x: Float, deskWidth: Float, now: Long, color: Color, correct: Boolean?, answered: Boolean) {
    val desk = Size(deskWidth, (size.height * 0.24f).coerceAtMost(38.dp.toPx()))
    val top = size.height - desk.height
    val jump = if (correct == true) abs(sin(now / 170f)) * 12.dp.toPx() else 0f
    // Beine verschwinden hinter dem Pult
    val figure = (size.height * 0.62f).coerceAtMost(200.dp.toPx())
    sheet?.let { drawFigure(it, (now / FRAME_MS).toInt(), Offset(x, top + figure * 0.18f - jump), figure) }
    if (correct == false) drawRect(Color(0xFF1B0A2E).copy(alpha = 0.5f), Offset(x - deskWidth * 0.6f, 0f), Size(deskWidth * 1.2f, size.height))
    val left = Offset(x - desk.width / 2, top)
    drawRoundRect(Color(0xFF1B0A2E), left, Size(desk.width, desk.height * 1.5f), CornerRadius(10.dp.toPx()))
    drawRoundRect(color, left, Size(desk.width, 6.dp.toPx()), CornerRadius(3.dp.toPx()))
    val lamp = when (correct) {
        true -> QuizGreen
        false -> ChallengrRed
        null -> if (answered) color else Color.White.copy(alpha = 0.2f)
    }
    drawCircle(lamp, desk.height * 0.18f, Offset(x, top + desk.height * 0.58f))
}

@Composable
private fun ScoreSign(name: String, score: Int, roundPoints: Int?, answered: Boolean, color: Color) {
    val shape = RoundedCornerShape(12.dp)
    val shown by animateIntAsState(score, tween(600), label = "Punkte")
    val answeredText = stringResource(R.string.quiz_answered, name)
    val pointsText = stringResource(R.string.quiz_points, score)
    Column(
        Modifier.width(112.dp).background(Color.Black.copy(alpha = 0.6f), shape).border(1.5.dp, color.copy(alpha = 0.8f), shape)
            .padding(horizontal = 6.dp, vertical = 5.dp)
            .clearAndSetSemantics { contentDescription = "$name, $pointsText" + if (answered) ", $answeredText" else "" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            if (answered) "$name ✓" else name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            GameText("$shown", 22.sp, color, FontWeight.Black)
            roundPoints?.let { GameText("+$it", 13.sp, if (it > 0) QuizGreen else Color.White.copy(alpha = 0.6f), FontWeight.Black) }
        }
    }
}

// Frage

@Composable
private fun Countdown(quiz: QuizState, now: () -> Long) {
    var left by remember { mutableLongStateOf(quiz.remainingMs(now())) }
    LaunchedEffect(quiz.deadline, quiz.reveal) {
        do {
            left = quiz.remainingMs(now())
            delay(50)
        } while (left > 0)
    }
    val seconds = ((left + 999) / 1_000).toInt()
    val fraction = left.toFloat() / (quiz.question?.limitMs ?: 1L).coerceAtLeast(1)
    val label = stringResource(R.string.quiz_seconds_left, seconds)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 24.dp).clearAndSetSemantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Canvas(Modifier.weight(1f).height(10.dp)) {
            val radius = CornerRadius(size.height / 2)
            drawRoundRect(Color.White.copy(alpha = 0.15f), cornerRadius = radius)
            drawRoundRect(if (fraction > 0.33f) ChallengrYellow else QuizWarning, size = Size(size.width * fraction.coerceIn(0f, 1f), size.height), cornerRadius = radius)
        }
        GameText(if (quiz.reveal == null) "$seconds" else " ", 18.sp, if (seconds <= 5) QuizWarning else Color.White, FontWeight.Black, Modifier.widthIn(min = 28.dp))
    }
}

@Composable
private fun QuestionCard(question: QuizQuestion, small: Boolean, reported: Boolean, onReport: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val pop = remember { Animatable(0.8f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(0.7f, 350f)) }
    Box(Modifier.fillMaxWidth().scale(pop.value).background(Color.White, shape).border(3.dp, QuizPurple, shape)) {
        GameText(
            question.text, if (small) 17.sp else 20.sp, ChallengrDark, FontWeight.Black,
            Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 40.dp, vertical = if (small) 12.dp else 22.dp),
        )
        if (question.id > 0) ReportButton(reported, onReport, Modifier.align(Alignment.TopEnd))
    }
}

/** Kleine Fahne: Frage melden, landet im Dashboard. */
@Composable
private fun ReportButton(reported: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val label = stringResource(if (reported) R.string.quiz_reported else R.string.quiz_report)
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(enabled = !reported, onClickLabel = label, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(if (reported) "✓" else "⚑", color = QuizPurple, fontSize = 18.sp, fontWeight = FontWeight.Black, modifier = Modifier.clearAndSetSemantics {}) }
}

@Composable
private fun ReportDialog(onClose: () -> Unit, onPick: (QuizReportReason) -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.quiz_report_title)) },
        text = {
            Column {
                QuizReportReason.entries.forEach { reason ->
                    TextButton({ onPick(reason) }) { Text(stringResource(reasonText(reason)), color = Color.White) }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.cancel), color = ChallengrYellow) } },
    )
}

private fun reasonText(reason: QuizReportReason) = when (reason) {
    QuizReportReason.FALSCHE_ANTWORT -> R.string.quiz_report_wrong
    QuizReportReason.UNKLAR -> R.string.quiz_report_unclear
    QuizReportReason.TIPPFEHLER -> R.string.quiz_report_typo
    QuizReportReason.SONSTIGES -> R.string.quiz_report_other
}

@Composable
private fun Answers(question: QuizQuestion, quiz: QuizState, opponentName: String, battles: BattleController) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        question.choices.withIndex().chunked(2).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (index, text) ->
                    Answer(index, text, quiz, opponentName, Modifier.weight(1f).fillMaxHeight()) { battles.answerQuiz(index) }
                }
            }
        }
    }
}

@Composable
private fun Answer(index: Int, text: String, quiz: QuizState, opponentName: String, modifier: Modifier, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val reveal = quiz.reveal
    // In der Auflösung gilt, was beim Server angekommen ist
    val mine = (reveal?.own?.index ?: quiz.ownAnswer) == index
    val opponents = reveal?.opponent?.index == index
    val correct = reveal?.correctIndex == index
    val color = when {
        correct -> ChallengrGreen
        reveal != null && mine -> ChallengrRed
        reveal != null -> Color(0xFF4A3A55)
        else -> AnswerColors[index % AnswerColors.size]
    }
    val dimmed = !mine && !correct && !opponents && (reveal != null || quiz.ownAnswer != null)
    val scale by animateFloatAsState(if (correct) 1.03f else 1f, spring(0.5f, 400f), label = "richtig")
    val shape = RoundedCornerShape(16.dp)
    val letter = LETTERS[index % LETTERS.length]
    val label = listOfNotNull(
        stringResource(R.string.quiz_choice, letter.toString(), text),
        if (correct) stringResource(R.string.quiz_choice_correct) else null,
        if (mine) stringResource(R.string.quiz_choice_by, stringResource(R.string.you)) else null,
        if (opponents) stringResource(R.string.quiz_choice_by, opponentName) else null,
    ).joinToString(", ")

    Column(
        modifier.scale(scale).alpha(if (dimmed) 0.55f else 1f).clip(shape).background(color)
            .then(if (mine || correct) Modifier.border(3.dp, Color.White, shape) else Modifier)
            .clickable(enabled = reveal == null && quiz.ownAnswer == null, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                Sounds.play(SoundEffect.TAP)
                onClick()
            }
            .semantics(mergeDescendants = true) { contentDescription = label }
            .heightIn(min = 68.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Row(
            Modifier.clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(26.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                Text(if (correct) "✓" else if (reveal != null && mine) "✗" else "$letter", color = color, fontWeight = FontWeight.Black, fontSize = 14.sp)
            }
            // Lange Wörter („Malakofftorte“) mit Trennstrich statt mitten im Wort umbrechen
            Text(
                text, color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp, lineHeight = 18.sp,
                style = LocalTextStyle.current.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph),
            )
        }
        // Wer was gewählt hat; der Platz ist immer da, damit bei der Auflösung nichts springt
        Row(Modifier.heightIn(min = 18.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (reveal != null && mine) PickChip(stringResource(R.string.you), Modifier)
            if (opponents) PickChip(opponentName, Modifier.weight(1f, fill = false))
        }
    }
}

@Composable
private fun PickChip(name: String, modifier: Modifier) {
    Text(
        name, color = ChallengrDark, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.background(Color.White, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun Status(quiz: QuizState, opponentName: String, now: () -> Long) {
    var timeUp by remember { mutableStateOf(false) }
    LaunchedEffect(quiz.deadline, quiz.reveal) {
        timeUp = false
        delay(quiz.remainingMs(now()))
        timeUp = true
    }
    val reveal = quiz.reveal
    Box(Modifier.heightIn(min = 32.dp).semantics { liveRegion = LiveRegionMode.Polite }, contentAlignment = Alignment.Center) {
        when {
            reveal != null && reveal.own.points > 0 -> GameText(stringResource(R.string.quiz_correct, reveal.own.points), 26.sp, QuizGreen, FontWeight.Black)
            reveal != null -> GameText(stringResource(if (reveal.own.index < 0) R.string.quiz_too_slow else R.string.quiz_wrong), 26.sp, QuizWarning, FontWeight.Black)
            quiz.ownAnswer != null && quiz.opponentAnswered -> GameText(stringResource(R.string.quiz_both_answered))
            timeUp -> GameText(stringResource(R.string.quiz_time_up))
            quiz.ownAnswer != null -> GameText(stringResource(R.string.waiting_for, opponentName))
            else -> GameText(stringResource(R.string.quiz_hint), 14.sp, Color.White.copy(alpha = 0.8f), FontWeight.Medium)
        }
    }
}
