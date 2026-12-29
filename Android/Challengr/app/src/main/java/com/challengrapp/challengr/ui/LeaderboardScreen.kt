package com.challengrapp.challengr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.battle.GameText
import com.challengrapp.challengr.logic.GameCharacter
import com.challengrapp.challengr.map.FigureBadge
import com.challengrapp.challengr.net.LeaderboardDto
import com.challengrapp.challengr.net.LeaderboardRowDto
import com.challengrapp.challengr.net.ProfileApi
import com.challengrapp.challengr.sound.SoundEffect
import com.challengrapp.challengr.sound.Sounds
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import com.challengrapp.challengr.ui.theme.rankColor

/** Top 10 und Freunde, darunter immer der eigene Platz (wie iOS `LeaderboardView`). */
@Composable
fun LeaderboardScreen(onClose: () -> Unit) {
    var board by remember { mutableStateOf<LeaderboardDto?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var friends by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        failed = false
        failed = !succeeds { board = ProfileApi.leaderboard() }
    }

    FullScreenPage(R.string.leaderboard, onClose) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).background(Color.White.copy(alpha = 0.1f), CircleShape).padding(4.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Tab(R.string.leaderboard_top, !friends, Modifier.weight(1f)) { friends = false }
            Tab(R.string.leaderboard_friends, friends, Modifier.weight(1f)) { friends = true }
        }
        val current = board
        if (current == null) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(20.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                if (failed) LoadError { attempt++ } else CircularProgressIndicator(color = ChallengrYellow)
            }
            return@FullScreenPage
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(if (friends) current.friends else current.school, key = { it.playerId }) { LeaderboardRow(it) }
            if (friends && current.friends.size <= 1) item {
                GameText(stringResource(R.string.leaderboard_no_friends), color = Color.White.copy(alpha = 0.8f), modifier = Modifier.fillMaxWidth().padding(16.dp))
            }
        }
        if (!friends && current.me != null && !current.meIsInTop) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(R.string.leaderboard_own_place, current.totalPlayers),
                    color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, fontWeight = FontWeight.Black,
                )
                LeaderboardRow(current.me)
            }
        }
    }
}

@Composable
private fun Tab(text: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(CircleShape).background(if (selected) ChallengrYellow else Color.Transparent)
            .selectable(selected, role = Role.Tab) { Sounds.play(SoundEffect.CLICK); onClick() }.heightIn(min = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(text), color = if (selected) ChallengrDark else Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
    }
}

@Composable
private fun LeaderboardRow(row: LeaderboardRowDto) {
    val medal = when (row.place) {
        1 -> ChallengrYellow
        2 -> Color(0xFFC7C7C7)
        3 -> Color(0xFFCC8040)
        else -> null
    }
    val shape = RoundedCornerShape(16.dp)
    val name = if (row.me) stringResource(R.string.leaderboard_you, row.name) else row.name
    val label = stringResource(R.string.leaderboard_row, row.place, name, row.rankName, row.trophies)
    Row(
        Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.1f), shape)
            .then(if (row.me) Modifier.border(2.dp, ChallengrYellow, shape) else Modifier)
            .padding(10.dp).clearAndSetSemantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.widthIn(min = 34.dp).background(medal ?: Color.Transparent, CircleShape).padding(4.dp), contentAlignment = Alignment.Center) {
            Text("${row.place}", color = if (medal == null) Color.White else ChallengrDark, fontWeight = FontWeight.Black, fontSize = 16.sp, textAlign = TextAlign.Center)
        }
        FigureBadge(GameCharacter.from(row.character), rankColor(row.rankName), 44.dp)
        Column(Modifier.weight(1f)) {
            Text(name, color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                row.rankName.uppercase() + if (row.bounty == true) " 👑" else "",
                color = rankColor(row.rankName), fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1,
            )
        }
        Text("${row.trophies} 🏆", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
    }
}
