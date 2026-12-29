package com.challengrapp.challengr.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.battle.GameText
import com.challengrapp.challengr.logic.GameCharacter
import com.challengrapp.challengr.logic.TrophyRoad
import com.challengrapp.challengr.logic.characterName
import com.challengrapp.challengr.net.CharacterUnlockDto
import com.challengrapp.challengr.net.PlayerDto
import com.challengrapp.challengr.net.ProfileApi
import com.challengrapp.challengr.net.RankDto
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import com.challengrapp.challengr.ui.theme.rankColor

/** Alle Ränge mit der Figur, die es dort gibt, höchster oben (einfacher als iOS `TrophyRoadView`). */
@Composable
fun TrophyRoadScreen(playerId: String, me: PlayerDto?, onClose: () -> Unit) {
    var ranks by remember { mutableStateOf<List<RankDto>?>(null) }
    var figures by remember { mutableStateOf(emptyList<CharacterUnlockDto>()) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var looking by remember { mutableStateOf<CharacterUnlockDto?>(null) }
    LaunchedEffect(attempt) {
        failed = false
        failed = !succeeds {
            figures = ProfileApi.characters(playerId)
            ranks = ProfileApi.ranks()
        }
    }
    val trophies = me?.trophies ?: 0
    FullScreenPage(R.string.trophy_road, onClose) {
        val list = ranks
        if (list == null) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(20.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                if (failed) LoadError { attempt++ } else CircularProgressIndicator(color = ChallengrYellow)
            }
            return@FullScreenPage
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GameText("$trophies 🏆", 34.sp, weight = FontWeight.Black, modifier = Modifier.fillMaxWidth())
                    NextRank(TrophyRoad(list, trophies))
                    GameText(
                        stringResource(R.string.trophy_record, maxOf(me?.highestTrophies ?: 0, trophies)), 14.sp, Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            items(list.reversed(), key = { it.name }) { rank ->
                val unlock = figures.firstOrNull { it.requirement == "TROPHIES" && it.required == rank.min }
                RankRow(rank, reached = trophies >= rank.min, current = rank == list.lastOrNull { it.min <= trophies }, unlock) { looking = unlock }
            }
        }
    }
    looking?.let { unlock -> unlock.figure?.let { FigureSheet(it, unlock, onChoose = null, onClose = { looking = null }) } }
}

/** Balken bis zum nächsten Rang, auch im Profil. */
@Composable
fun NextRank(road: TrophyRoad) {
    val next = road.next
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(road.progress).background(ChallengrYellow, CircleShape))
        }
        GameText(
            if (next == null) stringResource(R.string.trophy_top) else stringResource(R.string.trophy_next, road.missing, next.name.uppercase()),
            14.sp, modifier = Modifier.fillMaxWidth(),
        )
    }
}

private val CharacterUnlockDto.figure get() = GameCharacter.entries.firstOrNull { it.serverId == id }

@Composable
private fun RankRow(rank: RankDto, reached: Boolean, current: Boolean, unlock: CharacterUnlockDto?, onFigure: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val figure = unlock?.figure
    Row(
        Modifier.fillMaxWidth().background(Color.White.copy(alpha = if (current) 0.2f else 0.1f), shape)
            .then(if (current) Modifier.border(2.dp, ChallengrYellow, shape) else Modifier)
            .then(if (figure != null) Modifier.clip(shape).clickable(role = Role.Button, onClickLabel = stringResource(R.string.figure_details), onClick = onFigure) else Modifier)
            .padding(12.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (reached) "✅" else "🔒", fontSize = 20.sp)
        Column(Modifier.weight(1f)) {
            Text(rank.name.uppercase(), color = rankColor(rank.name), fontWeight = FontWeight.Black, fontSize = 18.sp)
            Text("${rank.min} 🏆", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (figure != null) Text(characterName(figure), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
        }
        // Einmal frei bleibt frei, auch nach dem Abrutschen
        if (figure != null) Image(painterResource(figure.figure), null, Modifier.size(64.dp).alpha(if (unlock.unlocked) 1f else 0.4f))
    }
}
