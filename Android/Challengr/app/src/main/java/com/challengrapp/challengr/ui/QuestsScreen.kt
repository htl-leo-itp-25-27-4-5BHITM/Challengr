package com.challengrapp.challengr.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.battle.GameButton
import com.challengrapp.challengr.battle.GameText
import com.challengrapp.challengr.logic.GameCharacter
import com.challengrapp.challengr.logic.Sticker
import com.challengrapp.challengr.logic.characterName
import com.challengrapp.challengr.logic.serverText
import com.challengrapp.challengr.net.QuestApi
import com.challengrapp.challengr.net.QuestBoardDto
import com.challengrapp.challengr.net.QuestEventDto
import com.challengrapp.challengr.net.QuestTaskDto
import com.challengrapp.challengr.sound.SoundEffect
import com.challengrapp.challengr.sound.Sounds
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.battle.ChallengrGreen
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/** Tagesaufgaben und Events auf einer Seite (wie iOS `QuestsView`). `onBoard` hält die Zahl am Karten-Knopf aktuell. */
@Composable
fun QuestsScreen(onBoard: (QuestBoardDto) -> Unit, onClose: () -> Unit) {
    var board by remember { mutableStateOf<QuestBoardDto?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var claiming by remember { mutableStateOf(false) }
    var claimFailed by remember { mutableStateOf(false) }
    var reward by remember { mutableStateOf<Sticker?>(null) }
    val scope = rememberCoroutineScope()
    val now by produceState(Instant.now()) {
        while (true) { delay(30_000); value = Instant.now() }
    }
    val show = { new: QuestBoardDto -> board = new; onBoard(new) }
    // Um Mitternacht (Wien) gibt es neue Aufgaben
    val expired = board?.let { now >= Instant.parse(it.resetsAt) } == true
    LaunchedEffect(attempt, expired) {
        loadFailed = false
        loadFailed = !succeeds { show(QuestApi.board()) }
    }
    val claim = { request: suspend () -> QuestBoardDto ->
        claiming = true
        claimFailed = false
        scope.launch {
            claimFailed = !succeeds {
                val new = request()
                show(new)
                Sounds.play(SoundEffect.GIFT_CLAIMED)
                reward = Sticker.from(new.claimedSticker)
            }
            // Vielleicht kam nur die Antwort nicht an, dann ist die Belohnung schon da
            if (claimFailed) succeeds { show(QuestApi.board()) }
            claiming = false
        }
        Unit
    }

    FullScreenPage(R.string.quests, onClose) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val current = board
            if (loadFailed) LoadError { attempt++ }
            if (current == null) {
                if (!loadFailed) CircularProgressIndicator(Modifier.padding(32.dp), color = ChallengrYellow)
                return@Column
            }
            GameText(stringResource(R.string.quests_coins, current.coins), 18.sp, ChallengrYellow, FontWeight.Black)
            if (claimFailed) ErrorText(R.string.quests_claim_failed)
            SectionTitle(stringResource(R.string.quests_daily))
            Note(stringResource(R.string.quests_reset, durationText(now, Instant.parse(current.resetsAt))))
            current.daily.forEach { task ->
                Panel(task.claimable, Modifier.alpha(if (task.claimed) 0.6f else 1f)) {
                    TaskLine(task)
                    when {
                        task.claimed -> Note(stringResource(R.string.quests_claimed))
                        task.done -> GameButton(rewardText(task), ChallengrYellow, enabled = !claiming) { claim { QuestApi.claimDaily(task.id) } }
                        else -> Note(rewardText(task))
                    }
                }
            }
            current.events.forEach { event -> EventCard(event, now, claiming) { claim { QuestApi.claimEvent(event.id) } } }
        }
    }
    reward?.let { StickerDialog(it, stringResource(R.string.sticker_from_quest)) { reward = null } }
}

@Composable
private fun rewardText(task: QuestTaskDto) =
    stringResource(if (task.sticker) R.string.quests_reward_sticker else R.string.quests_reward, task.coins)

@Composable
private fun EventCard(event: QuestEventDto, now: Instant, claiming: Boolean, onClaim: () -> Unit) {
    val character = GameCharacter.entries.firstOrNull { it.serverId == event.rewardCharacter }
    SectionTitle(serverText(event.title))
    Panel(event.claimable) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (character != null) Image(painterResource(character.figure), null, Modifier.size(92.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(serverText(event.subtitle), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Note(if (event.active) stringResource(R.string.event_ends, durationText(now, event.end)) else stringResource(R.string.event_over))
                val coins = stringResource(R.string.quests_reward, event.rewardCoins).takeIf { event.rewardCoins > 0 }
                val reward = listOfNotNull(character?.let { characterName(it) }, coins)
                if (reward.isNotEmpty()) Note(stringResource(R.string.event_reward, reward.joinToString(" ")))
            }
        }
        event.tasks.forEach { TaskLine(it) }
        when {
            event.claimed -> Note(stringResource(R.string.event_claimed))
            event.completed -> GameButton(stringResource(R.string.event_claim), ChallengrYellow, enabled = !claiming, onClick = onClaim)
            !event.active -> Note(stringResource(R.string.event_missed))
        }
    }
}

@Composable
private fun TaskLine(task: QuestTaskDto) {
    val progress = task.progress.coerceIn(0, task.target)
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(serverText(task.title), Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
            Text(if (task.done) "✅" else "$progress/${task.target}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        LinearProgressIndicator(
            { progress.toFloat() / task.target.coerceAtLeast(1) }, Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).clearAndSetSemantics {},
            color = if (task.done) ChallengrGreen else ChallengrYellow, trackColor = Color.White.copy(alpha = 0.15f), drawStopIndicator = {},
        )
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(top = 12.dp).semantics { heading() }, color = Color.White, fontWeight = FontWeight.Black, fontSize = 19.sp)
}

@Composable
internal fun Note(text: String) {
    Text(text, Modifier.fillMaxWidth(), color = Color.White.copy(alpha = 0.8f), fontWeight = FontWeight.Bold, fontSize = 14.sp)
}

/** Kasten auf einer Seite; gelber Rand, wenn etwas wartet. */
@Composable
internal fun Panel(highlight: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.1f), shape)
            .then(if (highlight) Modifier.border(2.dp, ChallengrYellow, shape) else Modifier).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

/** Ein neuer Sticker, groß gezeigt. */
@Composable
internal fun StickerDialog(sticker: Sticker, text: String, title: Int = R.string.sticker_new, onGive: (() -> Unit)? = null, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose, containerColor = ChallengrDark,
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StickerImage(sticker, Modifier.size(180.dp), animated = true)
                GameText(text)
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(if (title == R.string.sticker_new) R.string.sticker_nice else R.string.close), color = ChallengrYellow) } },
        dismissButton = onGive?.let { give -> { TextButton(give) { Text(stringResource(R.string.stickers_give), color = Color.White) } } },
    )
}

/** „3 Tage 4 Std“, am letzten Tag „4 Std 12 Min“ */
@Composable
private fun durationText(now: Instant, end: Instant): String {
    val left = Duration.between(now, end).coerceAtLeast(Duration.ZERO)
    return if (left.toDays() > 0) stringResource(R.string.duration_days, left.toDays().toInt(), (left.toHours() % 24).toInt())
    else stringResource(R.string.duration_hours, left.toHours().toInt(), (left.toMinutes() % 60).toInt())
}
