package com.challengrapp.challengr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.battle.GameText
import com.challengrapp.challengr.battle.modeText
import com.challengrapp.challengr.logic.BattleMode
import com.challengrapp.challengr.logic.ProfileBadge
import com.challengrapp.challengr.logic.ProfileStats
import com.challengrapp.challengr.logic.trophyHistory
import com.challengrapp.challengr.net.BattleHistoryDto
import com.challengrapp.challengr.net.ProfileApi
import com.challengrapp.challengr.ui.theme.ChallengrYellow

/** Zahlen, Badges und letzte Battles im eigenen Profil (wie iOS `UserProfileView`). */
@Composable
fun ProfileStatsSection(playerId: String, trophies: Int?) {
    var battles by remember { mutableStateOf<List<BattleHistoryDto>?>(null) }
    var streak by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var showAll by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        failed = false
        failed = !succeeds {
            streak = ProfileApi.streak(playerId)
            battles = ProfileApi.battles(playerId)
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val list = battles
        if (list == null) {
            if (failed) LoadError { attempt++ } else CircularProgressIndicator(color = ChallengrYellow)
            return@Column
        }
        if (list.isEmpty()) {
            GameText(stringResource(R.string.profile_no_battles), color = Color.White.copy(alpha = 0.8f))
            return@Column
        }
        val stats = remember(list) { ProfileStats(list) }
        TileRow({ Tile("$streak 🔥", R.string.stat_streak, it) }, { Tile("${stats.battles}", R.string.stat_battles, it) })
        TileRow({ Tile("${stats.wins}", R.string.stat_wins, it) }, { Tile("${stats.winRate} %", R.string.stat_win_rate, it) })
        val history = remember(list, trophies) { trophies?.let { trophyHistory(list, it) }.orEmpty() }
        if (history.isNotEmpty()) {
            Title(R.string.trophy_chart)
            TrophyChart(history)
        }
        Title(R.string.badges)
        ProfileBadge.entries.chunked(2).forEach { (left, right) -> TileRow({ BadgeTile(left, stats, it) }, { BadgeTile(right, stats, it) }) }
        Title(R.string.profile_battles)
        (if (showAll) list.take(50) else list.take(5)).forEach { BattleRow(it) }
        if (!showAll && list.size > 5) TextButton({ showAll = true }) { Text(stringResource(R.string.show_more), color = ChallengrYellow, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun Title(text: Int) = GameText(stringResource(text), 18.sp, weight = FontWeight.Black, modifier = Modifier.padding(top = 12.dp))

@Composable
internal fun TileRow(left: @Composable (Modifier) -> Unit, right: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { left(Modifier.weight(1f)); right(Modifier.weight(1f)) }
}

private val tileShape = RoundedCornerShape(16.dp)

@Composable
internal fun Tile(value: String, label: Int, modifier: Modifier) {
    Column(
        modifier.background(Color.White.copy(alpha = 0.1f), tileShape).padding(12.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GameText(value, 22.sp, ChallengrYellow, FontWeight.Black)
        GameText(stringResource(label), 13.sp, Color.White.copy(alpha = 0.85f))
    }
}

/** Offene Badges zeigen, was noch fehlt. */
@Composable
private fun BadgeTile(badge: ProfileBadge, stats: ProfileStats, modifier: Modifier) {
    val earned = badge.isEarned(stats)
    Column(
        modifier.heightIn(min = 104.dp).background(Color.White.copy(alpha = 0.1f), tileShape).padding(12.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        GameText(if (earned) badge.emoji else "🔒", 26.sp, modifier = Modifier.alpha(if (earned) 1f else 0.6f))
        GameText(stringResource(badge.title), 15.sp, weight = FontWeight.Black)
        GameText(
            stringResource(badge.goalText) + if (earned) " ✅" else " · ${badge.progress(stats)}/${badge.goal}",
            12.sp, Color.White.copy(alpha = 0.8f),
        )
    }
}

@Composable
private fun BattleRow(battle: BattleHistoryDto) {
    val mode = BattleMode.from(battle.mode)
    val result = stringResource(
        when {
            battle.won -> R.string.history_win
            battle.winnerName == null -> R.string.history_draw
            else -> R.string.history_loss
        }
    )
    Row(
        Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.1f), tileShape).padding(12.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(if (battle.won) "👑" else if (battle.winnerName == null) "🤝" else "💥", fontSize = 22.sp)
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.history_against, result, battle.opponentName), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text("${shortDay(battle.createdAt)} · ${modeText(mode).removePrefix("🏆 ")}", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (mode.isRanked && battle.winnerName != null) Text(
            if (battle.pointsDelta == 0) stringResource(R.string.history_unrated) else "%+d 🏆".format(battle.pointsDelta),
            color = if (battle.pointsDelta > 0) ChallengrYellow else Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp,
        )
    }
}
