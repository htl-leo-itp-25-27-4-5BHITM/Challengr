package com.challengrapp.challengr.battle

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
    LaunchedEffect(reveal) {
        if (reveal != null) {
            haptic.performHapticFeedback(if (reveal.own.points > 0) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val small = maxHeight < 700.dp
        Column(
            // Scrollen ist nur der Rückfall für sehr große Schrift
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (small) 10.dp else 14.dp),
        ) {
            // Rechts oben liegt „Aufgeben“ (BattleView)
            Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(end = 116.dp), contentAlignment = Alignment.CenterStart) {
                question?.let { RoundHeader(it) }
            }
            Studio(
                battle, quiz, ownName,
                height = if (question == null) (if (small) 260.dp else 340.dp) else (if (small) 150.dp else 210.dp),
            )
            if (question == null) {
                QuizIntro()
            } else {
                Countdown(quiz, battles.now)
                AnimatedContent(
                    question, contentKey = { it.round }, label = "Frage",
                    transitionSpec = { (scaleIn(spring(0.75f, 300f), 0.7f) + fadeIn()) togetherWith fadeOut(tween(120)) },
                ) { shown -> QuestionCard(shown) }
                Answers(question, quiz, battle.opponentName, battles)
                Status(quiz, battle.opponentName, battles.now)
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
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
private fun Studio(battle: BattleInfo, quiz: QuizState, ownName: String, height: Dp) {
    val shape = RoundedCornerShape(24.dp)
    val clock = animationClock()
    val own by rememberFigure(battle.ownCharacter)
    val opponent by rememberFigure(battle.opponentCharacter)
    val reveal = quiz.reveal
    Box(
        Modifier.fillMaxWidth().height(height).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF2A0F4A), Color(0xFF5B2A86), Color(0xFF1B0A2E))))
            .border(2.dp, QuizPurple.copy(alpha = 0.7f), shape),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val now = clock.longValue
            spotlight(size.width * 0.27f, now, ChallengrYellow)
            spotlight(size.width * 0.73f, now + 2_000, QuizPurple)
            contestant(own, size.width * 0.27f, now, ChallengrYellow, reveal?.let { it.own.points > 0 }, quiz.ownAnswer != null)
            contestant(opponent, size.width * 0.73f, now + 5 * FRAME_MS, QuizWarning, reveal?.let { it.opponent.points > 0 }, quiz.opponentAnswered)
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
private fun DrawScope.contestant(sheet: ImageBitmap?, x: Float, now: Long, color: Color, correct: Boolean?, answered: Boolean) {
    val desk = Size(size.width * 0.34f, 38.dp.toPx())
    val top = size.height - desk.height
    val jump = if (correct == true) abs(sin(now / 170f)) * 12.dp.toPx() else 0f
    // Beine verschwinden hinter dem Pult
    val figure = (size.height * 0.62f).coerceAtMost(200.dp.toPx())
    sheet?.let { drawFigure(it, (now / FRAME_MS).toInt(), Offset(x, top + figure * 0.18f - jump), figure) }
    if (correct == false) drawRect(Color(0xFF1B0A2E).copy(alpha = 0.5f), Offset(x - size.width * 0.23f, 0f), Size(size.width * 0.46f, size.height))
    val left = Offset(x - desk.width / 2, top)
    drawRoundRect(Color(0xFF1B0A2E), left, Size(desk.width, desk.height * 1.5f), CornerRadius(10.dp.toPx()))
    drawRoundRect(color, left, Size(desk.width, 6.dp.toPx()), CornerRadius(3.dp.toPx()))
    val lamp = when (correct) {
        true -> QuizGreen
        false -> ChallengrRed
        null -> if (answered) color else Color.White.copy(alpha = 0.2f)
    }
    drawCircle(lamp, 7.dp.toPx(), Offset(x, top + 22.dp.toPx()))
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
private fun QuestionCard(question: QuizQuestion) {
    val shape = RoundedCornerShape(24.dp)
    Box(Modifier.fillMaxWidth().background(Color.White, shape).border(3.dp, QuizPurple, shape)) {
        GameText(
            question.text, 20.sp, ChallengrDark, FontWeight.Black,
            Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 40.dp, vertical = 22.dp),
        )
        if (question.id > 0) ReportButton(question.id, Modifier.align(Alignment.TopEnd))
    }
}

/** Kleine Fahne: Frage melden, landet im Dashboard. */
@Composable
private fun ReportButton(questionId: Long, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    var reported by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val label = stringResource(if (reported) R.string.quiz_reported else R.string.quiz_report)
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(enabled = !reported, role = Role.Button) { open = true }
            .clearAndSetSemantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(if (reported) "✓" else "⚑", color = QuizPurple, fontSize = 18.sp, fontWeight = FontWeight.Black) }

    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.quiz_report_title)) },
            text = {
                Column {
                    QuizReportReason.entries.forEach { reason ->
                        TextButton(
                            onClick = {
                                open = false
                                scope.launch {
                                    try {
                                        QuizApi.report(questionId, reason)
                                        reported = true
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        // Fahne bleibt stehen, man kann es nochmal versuchen
                                    }
                                }
                            },
                        ) { Text(stringResource(reasonText(reason)), color = Color.White) }
                    }
                }
            },
            confirmButton = { TextButton({ open = false }) { Text(stringResource(R.string.cancel), color = ChallengrYellow) } },
        )
    }
}

private fun reasonText(reason: QuizReportReason) = when (reason) {
    QuizReportReason.FALSCHE_ANTWORT -> R.string.quiz_report_wrong
    QuizReportReason.UNKLAR -> R.string.quiz_report_unclear
    QuizReportReason.TIPPFEHLER -> R.string.quiz_report_typo
    QuizReportReason.SONSTIGES -> R.string.quiz_report_other
}

@Composable
private fun Answers(question: QuizQuestion, quiz: QuizState, opponentName: String, battles: BattleController) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
    val dimmed = !mine && !correct && (reveal != null || quiz.ownAnswer != null)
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
                onClick()
            }
            .semantics(mergeDescendants = true) { contentDescription = label }
            .heightIn(min = 76.dp).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Row(
            Modifier.clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(26.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                Text(if (correct) "✓" else if (reveal != null && mine) "✗" else "$letter", color = color, fontWeight = FontWeight.Black, fontSize = 14.sp)
            }
            Text(text, color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp, lineHeight = 18.sp)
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
    Box(Modifier.heightIn(min = 40.dp).semantics { liveRegion = LiveRegionMode.Polite }, contentAlignment = Alignment.Center) {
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
