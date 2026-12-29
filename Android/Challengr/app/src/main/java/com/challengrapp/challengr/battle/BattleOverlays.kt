package com.challengrapp.challengr.battle

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.logic.BattleMode
import com.challengrapp.challengr.logic.BattleScreen
import com.challengrapp.challengr.logic.GameCharacter
import com.challengrapp.challengr.logic.Sticker
import com.challengrapp.challengr.logic.characterName
import com.challengrapp.challengr.logic.serverText
import com.challengrapp.challengr.map.FigureBadge
import com.challengrapp.challengr.net.ChallengeApi
import com.challengrapp.challengr.net.ChallengeDto
import com.challengrapp.challengr.net.LeagueApi
import com.challengrapp.challengr.net.PlayerApi
import com.challengrapp.challengr.net.NemesisDto
import com.challengrapp.challengr.net.PlayerDto
import com.challengrapp.challengr.net.RatedLeftDto
import com.challengrapp.challengr.ui.SafetyMenu
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Angetippter Spieler auf der Karte. */
@Composable
fun PlayerPopup(
    player: PlayerDto, ring: Color, nemesis: NemesisDto?, onLeague: (BattleMode) -> Unit, onFriendly: () -> Unit,
    /** `null`: schon befreundet, schon gefragt oder noch nicht bekannt */
    onAddFriend: (() -> Unit)?,
    stock: Map<Sticker, Int>, onEmote: (String) -> Unit, onSticker: (Sticker) -> Unit, onReport: () -> Unit, onBlock: () -> Unit, onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    // Tageslimit gegen diesen Spieler; ohne Antwort bleibt die Zeile leer
    val rated by produceState<RatedLeftDto?>(null, player.id) {
        value = try {
            LeagueApi.ratedLeft(player.id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    OverlayCard(onOutside = onClose) {
        Box(Modifier.fillMaxWidth()) {
            FigureBadge(GameCharacter.from(player.character), ring, 104.dp, Modifier.align(Alignment.Center))
            SafetyMenu(player.name, onReport, onBlock, Modifier.align(Alignment.TopEnd))
            if (onAddFriend != null) {
                val label = stringResource(R.string.friend_add, player.name)
                IconButton(onAddFriend, Modifier.align(Alignment.TopStart).semantics { contentDescription = label }) {
                    Text("👥", Modifier.clearAndSetSemantics {}, fontSize = 20.sp)
                    Text("+", Modifier.align(Alignment.TopEnd).clearAndSetSemantics {}, color = ChallengrYellow, fontSize = 18.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        GameText(player.name, 22.sp, weight = FontWeight.Black)
        val trophies = player.trophies?.let { " · $it 🏆" }.orEmpty()
        GameText(player.rankName.uppercase() + trophies, 14.sp, ring)
        if (nemesis != null) GameText("🔥 " + stringResource(R.string.nemesis_record, nemesisRecord(nemesis)), 14.sp, Color(0xFFFF9A4D))
        if (player.bounty == true) GameText(stringResource(R.string.player_bounty), 14.sp, Color(0xFFFF5A66))
        EmoteRow(stock, onEmoji = onEmote, onSticker = onSticker)
        val unrated = rated?.left == 0
        GameButton(stringResource(if (unrated) R.string.challenge_league_quiz_unrated else R.string.challenge_league_quiz), ChallengrYellow) {
            onLeague(BattleMode.RANKED_KNOWLEDGE)
        }
        GameButton(stringResource(if (unrated) R.string.challenge_league_reallife_unrated else R.string.challenge_league_reallife), ChallengrYellow) {
            onLeague(BattleMode.RANKED_REALLIFE)
        }
        // Platz ist immer da, damit die Knöpfe beim Laden nicht unter dem Finger wegrutschen
        GameText(
            when (val left = rated?.left) {
                null -> " "
                0 -> stringResource(R.string.rated_none)
                1 -> stringResource(R.string.rated_last)
                else -> stringResource(R.string.rated_left, left, rated?.limit ?: left)
            },
            13.sp, if (unrated) ChallengrYellow else Color.White.copy(alpha = 0.75f), FontWeight.Medium,
        )
        GameButton(stringResource(R.string.challenge_friendly), ChallengrGreen, onClick = onFriendly)
        GameButton(stringResource(R.string.close), QuietButton, onClick = onClose)
    }
}

/** Üben gegen den Dummy, wenn niemand in der Nähe ist (wie iOS `PracticeDialogView`). */
@Composable
fun PracticeCard(onStart: (BattleMode) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    OverlayCard(onOutside = onClose) {
        FigureBadge(GameCharacter.CRASH_DUMMY, Color.Gray, 104.dp)
        GameText(stringResource(R.string.practice_name), 22.sp, weight = FontWeight.Black)
        GameText(stringResource(R.string.practice_text), 14.sp, Color.White.copy(alpha = 0.8f), FontWeight.Medium)
        GameButton(stringResource(R.string.practice_quiz), ChallengrYellow) { onStart(BattleMode.RANKED_KNOWLEDGE) }
        GameButton(stringResource(R.string.practice_reallife), ChallengrYellow) { onStart(BattleMode.RANKED_REALLIFE) }
        GameButton(stringResource(R.string.close), QuietButton, onClick = onClose)
    }
}

/** Viele Spieler auf einem Fleck: einen auswählen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrowdSheet(players: List<PlayerDto>, ringOf: (PlayerDto) -> Color, onPick: (PlayerDto) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = ChallengrDark) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
            GameText(stringResource(R.string.crowd_title, players.size), 20.sp, weight = FontWeight.Black, modifier = Modifier.padding(bottom = 12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(players.sortedBy { it.name.lowercase() }, key = { it.id }) { player ->
                    ChoiceRow(selected = false, onClick = { onPick(player) }) {
                        FigureBadge(GameCharacter.from(player.character), ringOf(player), 44.dp)
                        Column {
                            Text(player.name, color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
                            Text(player.rankName.uppercase(), color = ringOf(player), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) ChallengrYellow else Color.White.copy(alpha = 0.1f))
            .selectable(selected, role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

private sealed interface Choices {
    data object Loading : Choices
    data object Failed : Choices
    data class Ready(val challenges: List<ChallengeDto>) : Choices
}

private sealed interface Pick {
    data object Quiz : Pick
    data class Challenge(val id: Long) : Pick
}

/** Friendly: Quiz-Show oder Challenge wählen und abschicken. Zeigt nur, was es auf Android schon gibt; Mutproben nur unter Freunden (sonst lehnt der Server ab). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendlySheet(ownId: String, opponent: PlayerDto, onSend: (BattleMode, Long?) -> Unit, onClose: () -> Unit) {
    var choices by remember { mutableStateOf<Choices>(Choices.Loading) }
    var attempt by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<Pick?>(null) }

    LaunchedEffect(attempt) {
        choices = Choices.Loading
        choices = try {
            coroutineScope {
                val friends = async { PlayerApi.friendIds(ownId) }
                val measured = async { ChallengeApi.category("iPhone") }
                val custom = async { ChallengeApi.category("Customer") }
                val dares = if (opponent.id in friends.await()) ChallengeApi.category("Mutprobe") else emptyList()
                Choices.Ready((measured.await() + dares + custom.await()).filter {
                    BattleScreen.forBattle(BattleMode.FRIENDLY, it.category, it.text) != BattleScreen.UNSUPPORTED
                })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Choices.Failed
        }
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ChallengrDark,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GameText("FRIENDLY", 22.sp, weight = FontWeight.Black)
            GameText(stringResource(R.string.friendly_against, opponent.name), 14.sp, Color.White.copy(alpha = 0.8f), FontWeight.Medium)
            // Braucht keine Liste vom Server, darum immer da
            ChoiceRow(selected == Pick.Quiz, onClick = { selected = Pick.Quiz }) {
                Text("🧠", fontSize = 20.sp)
                Text(stringResource(R.string.friendly_quiz), color = if (selected == Pick.Quiz) ChallengrDark else Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            when (val c = choices) {
                Choices.Loading -> CircularProgressIndicator(color = ChallengrYellow, modifier = Modifier.padding(24.dp))
                Choices.Failed -> {
                    GameText(stringResource(R.string.friendly_failed), color = ChallengrYellow)
                    GameButton(stringResource(R.string.retry), QuietButton) { attempt++ }
                }
                is Choices.Ready -> LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(c.challenges, key = { it.id }) { challenge ->
                        val picked = selected == Pick.Challenge(challenge.id)
                        ChoiceRow(picked, onClick = { selected = Pick.Challenge(challenge.id) }) {
                            Text(categoryEmoji(challenge.category), fontSize = 20.sp)
                            Text(serverText(challenge.text), color = if (picked) ChallengrDark else Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            }
            GameButton(stringResource(R.string.send), ChallengrGreen, enabled = selected != null) {
                when (val pick = selected) {
                    Pick.Quiz -> onSend(BattleMode.FRIENDLY_QUIZ, null)
                    is Pick.Challenge -> onSend(BattleMode.FRIENDLY, pick.id)
                    null -> {}
                }
            }
        }
    }
}

private fun categoryEmoji(category: String) = when (category) {
    "iPhone" -> "📱"
    "Mutprobe" -> "🔥"
    else -> "🤝"
}

@Composable
internal fun modeText(mode: BattleMode) = when (mode) {
    BattleMode.FRIENDLY -> "FRIENDLY"
    BattleMode.FRIENDLY_QUIZ -> stringResource(R.string.mode_friendly_quiz)
    BattleMode.RANKED_KNOWLEDGE -> stringResource(R.string.mode_ranked_quiz)
    BattleMode.RANKED_REALLIFE -> stringResource(R.string.mode_ranked_reallife)
}

/** Jemand fordert uns heraus. */
@Composable
fun IncomingCard(battle: BattleInfo, ring: Color, answering: Boolean, onAccept: () -> Unit, onDecline: () -> Unit) {
    BackHandler {} // erst antworten
    OverlayCard(onOutside = null) {
        GameText("CHALLENGE!", 26.sp, ChallengrYellow, FontWeight.Black)
        FigureBadge(battle.opponentCharacter, ring, 112.dp)
        GameText(battle.opponentName, 22.sp, weight = FontWeight.Black)
        GameText(modeText(battle.mode), 13.sp, if (battle.mode.isRanked) ChallengrYellow else Color(0xFF7BE093), FontWeight.Black)
        when (battle.ratedLeft) {
            0 -> GameText(stringResource(R.string.rated_none), 13.sp)
            1 -> GameText(stringResource(R.string.rated_last), 13.sp)
        }
        GameText(serverText(battle.text), modifier = Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp)).padding(12.dp))
        if (battle.screen == BattleScreen.UNSUPPORTED) {
            GameText(stringResource(R.string.unsupported_incoming), 14.sp, ChallengrYellow)
        } else {
            GameButton(stringResource(R.string.accept), ChallengrGreen, enabled = !answering, onClick = onAccept)
        }
        GameButton(stringResource(R.string.decline), QuietButton, enabled = !answering, onClick = onDecline)
    }
}

/** Wir haben herausgefordert und warten. */
@Composable
fun OutgoingCard(battle: BattleInfo, ring: Color, onCancel: () -> Unit) {
    OverlayCard(onOutside = null) {
        GameText(stringResource(R.string.request_sent), 22.sp, ChallengrYellow, FontWeight.Black)
        FigureBadge(battle.opponentCharacter, ring, 104.dp)
        GameText(stringResource(R.string.waiting_for, battle.opponentName))
        GameText(serverText(battle.text), 14.sp, Color.White.copy(alpha = 0.8f), FontWeight.Medium)
        CircularProgressIndicator(color = ChallengrYellow)
        GameButton(stringResource(R.string.cancel), QuietButton, onClick = onCancel)
    }
}

/** „7 : 6 für dich“ */
@Composable
private fun nemesisRecord(nemesis: NemesisDto): String {
    val score = "${nemesis.wins} : ${nemesis.losses}"
    return when {
        nemesis.wins == nemesis.losses -> stringResource(R.string.record_tied, score)
        nemesis.wins > nemesis.losses -> stringResource(R.string.record_own, score)
        else -> stringResource(R.string.record_other, score, nemesis.name)
    }
}

@Composable
fun noticeText(notice: Notice): String = when (notice) {
    Notice.Declined -> stringResource(R.string.notice_declined)
    Notice.Withdrawn -> stringResource(R.string.notice_withdrawn)
    Notice.Expired -> stringResource(R.string.notice_expired)
    Notice.NoAnswer -> stringResource(R.string.notice_no_answer)
    Notice.Abandoned -> stringResource(R.string.notice_abandoned)
    Notice.EndedWhileOffline -> stringResource(R.string.notice_ended_offline)
    Notice.Offline -> stringResource(R.string.notice_offline)
    Notice.OtherDevice -> stringResource(R.string.notice_other_device)
    Notice.Blocked -> stringResource(R.string.notice_blocked)
    is Notice.HotspotNear -> stringResource(R.string.notice_hotspot_near, notice.name)
    is Notice.CheckedIn -> stringResource(R.string.notice_checked_in, notice.name, notice.coins)
    is Notice.CheckinFailed -> stringResource(
        when (notice.code) {
            403 -> R.string.checkin_too_far
            409 -> R.string.checkin_already
            429 -> R.string.checkin_limit
            else -> R.string.checkin_failed
        }
    )
    is Notice.NemesisNear -> stringResource(R.string.notice_nemesis, notice.nemesis.name, nemesisRecord(notice.nemesis))
    is Notice.Announcement -> "📣 " + notice.text
    is Notice.Unlocked -> "🔓 " + stringResource(R.string.notice_unlocked, characterName(notice.character))
    is Notice.FriendAsked -> stringResource(R.string.notice_friend_asked, notice.name)
    Notice.FriendAskFailed -> stringResource(R.string.notice_friend_failed)
    is Notice.AutoDeclined -> stringResource(R.string.notice_auto_declined, notice.name)
    is Notice.Rejected -> if (notice.reason.isBlank()) stringResource(R.string.notice_not_possible) else serverText(notice.reason)
}
