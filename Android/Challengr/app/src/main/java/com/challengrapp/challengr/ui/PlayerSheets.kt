package com.challengrapp.challengr.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.battle.GameButton
import com.challengrapp.challengr.battle.GameText
import com.challengrapp.challengr.battle.QuietButton
import com.challengrapp.challengr.logic.GameCharacter
import com.challengrapp.challengr.logic.characterName
import com.challengrapp.challengr.logic.lore
import com.challengrapp.challengr.logic.rival
import com.challengrapp.challengr.logic.unlockText
import com.challengrapp.challengr.net.CharacterUnlockDto
import com.challengrapp.challengr.net.PlayerDto
import com.challengrapp.challengr.net.PlayerStatsDto
import com.challengrapp.challengr.net.ProfileApi
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import com.challengrapp.challengr.ui.theme.rankColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = ChallengrDark,
) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
    )
}

/** Steckbrief einer Figur mit ihrer Geschichte; freie Figuren lassen sich hier wählen (außer ohne `onChoose`). */
@Composable
fun FigureSheet(character: GameCharacter, unlock: CharacterUnlockDto, onChoose: (() -> Unit)?, onClose: () -> Unit) = Sheet(onClose) {
    val lore = character.lore
    Image(painterResource(character.figure), null, Modifier.size(180.dp).alpha(if (unlock.unlocked) 1f else 0.5f))
    GameText(characterName(character), 24.sp, weight = FontWeight.Black)
    GameText(stringResource(lore.tagline), 14.sp, Color.White.copy(alpha = 0.8f))
    GameText("„${stringResource(lore.motto)}“", 16.sp, ChallengrYellow)
    when {
        unlock.selected -> GameText(stringResource(R.string.figure_active), 15.sp, weight = FontWeight.Black)
        unlock.unlocked -> if (onChoose != null) GameButton(stringResource(R.string.figure_choose), ChallengrYellow, onClick = onChoose)
        else -> GameText("🔒 " + unlockText(unlock), 15.sp, weight = FontWeight.Black)
    }
    Text(stringResource(lore.chapter), Modifier.fillMaxWidth().padding(top = 8.dp), color = ChallengrYellow, fontWeight = FontWeight.Black, fontSize = 18.sp)
    Text(stringResource(lore.story), Modifier.fillMaxWidth(), color = Color.White, fontSize = 16.sp, lineHeight = 23.sp)
    character.rival?.let {
        Text(stringResource(R.string.figure_rival, characterName(it)), Modifier.fillMaxWidth(), color = Color.White.copy(alpha = 0.8f), fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

private val story = listOf(
    R.string.story_1_title to R.string.story_1_text, R.string.story_2_title to R.string.story_2_text,
    R.string.story_3_title to R.string.story_3_text, R.string.story_4_title to R.string.story_4_text,
)

/** Rahmengeschichte des Spiels (Texte wie iOS `ChallengrStory`). */
@Composable
fun StorySheet(onClose: () -> Unit) = Sheet(onClose) {
    GameText(stringResource(R.string.story_title), 24.sp, ChallengrYellow, FontWeight.Black)
    story.forEach { (title, text) ->
        Text(stringResource(title), Modifier.fillMaxWidth().padding(top = 8.dp), color = ChallengrYellow, fontWeight = FontWeight.Black, fontSize = 17.sp)
        Text(stringResource(text), Modifier.fillMaxWidth(), color = Color.White, fontSize = 16.sp, lineHeight = 23.sp)
    }
}

/** Profil eines Freundes: Figur, Rang und Zahlen (wie iOS `FriendProfileView`), dazu Melden und Blockieren. */
@Composable
fun FriendSheet(friend: PlayerDto, onReport: () -> Unit, onBlock: () -> Unit, onClose: () -> Unit) = Sheet(onClose) {
    var stats by remember { mutableStateOf<PlayerStatsDto?>(null) }
    // Klappt es nicht, bleiben Striche stehen; der Rest des Profils ist schon da
    LaunchedEffect(friend.id) { succeeds { stats = ProfileApi.stats(friend.id) } }
    val character = GameCharacter.from(friend.character)
    Image(painterResource(character.figure), null, Modifier.size(180.dp))
    GameText(friend.name, 24.sp, weight = FontWeight.Black)
    GameText("${friend.rankName.uppercase()} · ${friend.trophies ?: 0} 🏆", 15.sp, rankColor(friend.rankName))
    GameText("${characterName(character)} · ${stringResource(character.lore.tagline)}", 13.sp, Color.White.copy(alpha = 0.8f))
    val now = stats
    TileRow({ Tile(now?.let { "${it.totalChallenges}" } ?: "–", R.string.stat_battles, it) }, { Tile(now?.let { "${it.wonChallenges}" } ?: "–", R.string.stat_wins, it) })
    TileRow(
        { Tile(now?.takeIf { it.totalChallenges > 0 }?.let { "${it.winRate} %" } ?: "–", R.string.stat_win_rate, it) },
        { Tile("${maxOf(friend.highestTrophies, friend.trophies ?: 0)} 🏆", R.string.stat_record, it) },
    )
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GameButton(stringResource(R.string.report), QuietButton, Modifier.weight(1f), onClick = onReport)
        GameButton(stringResource(R.string.block), QuietButton, Modifier.weight(1f), onClick = onBlock)
    }
}
