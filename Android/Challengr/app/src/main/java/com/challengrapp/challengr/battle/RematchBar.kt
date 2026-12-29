package com.challengrapp.challengr.battle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.logic.BattleScreen
import com.challengrapp.challengr.logic.serverText
import com.challengrapp.challengr.net.LeagueApi
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** So lange wartet die App auf eine Antwort vom Server, bevor sie „Keine Verbindung“ zeigt. */
private const val ANSWER_TIMEOUT_MS = 8_000L

/** Fest unten im Ergebnis: Revanche und Weiter (wie iOS `RematchBar`). Ohne mögliche Revanche nur „Weiter“. */
@Composable
fun RematchBar(result: BattleResult, phase: RematchPhase?, answering: Boolean, battles: BattleController) {
    // Tageslimit gegen diesen Spieler; ohne Antwort bleibt die Zeile weg
    val ratedLeft by produceState<Int?>(null, result.battleId) {
        val target = result.rematch?.takeIf { it.mode.isRanked && !result.practice } ?: return@produceState
        value = try {
            LeagueApi.ratedLeft(target.opponentId).left
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    if (phase == RematchPhase.Sending) LaunchedEffect(Unit) { delay(ANSWER_TIMEOUT_MS); battles.rematchTimedOut() }

    Column(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (phase) {
            null -> {}
            // Eigener Text: sonst klingt es, als hätte das Battle eben nicht gezählt
            RematchPhase.Idle -> if (ratedLeft == 0) Line(stringResource(R.string.rematch_unrated)) else if (ratedLeft == 1) Line(stringResource(R.string.rematch_last_rated))
            RematchPhase.Sending -> BusyLine(stringResource(R.string.rematch_sending))
            RematchPhase.Waiting -> BusyLine(stringResource(R.string.waiting_for, result.opponentName))
            is RematchPhase.Closed -> Line(noticeText(phase.notice.notice))
            is RematchPhase.Incoming -> {
                GameText(stringResource(R.string.rematch_wanted, result.opponentName), 18.sp, ChallengrYellow, FontWeight.Black)
                GameText(serverText(phase.battle.text), 14.sp)
                RatedHint(phase.battle.ratedLeft)
                if (phase.battle.screen == BattleScreen.UNSUPPORTED) Line(stringResource(R.string.unsupported_incoming))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Buttons(phase, result.practice, answering, battles) }
    }
}

@Composable
private fun RowScope.Buttons(phase: RematchPhase?, practice: Boolean, answering: Boolean, battles: BattleController) {
    val half = Modifier.weight(1f)
    val next = stringResource(R.string.next)
    when {
        phase is RematchPhase.Incoming -> {
            if (phase.battle.screen != BattleScreen.UNSUPPORTED) {
                GameButton(stringResource(R.string.accept), ChallengrGreen, half, enabled = !answering, onClick = battles::accept)
            }
            GameButton(stringResource(R.string.decline), QuietButton, half, enabled = !answering, onClick = battles::decline)
        }
        phase == RematchPhase.Idle || phase is RematchPhase.Closed && phase.notice.canRetry -> {
            GameButton(stringResource(if (practice) R.string.practice_again else R.string.rematch), ChallengrYellow, half, onClick = battles::requestRematch)
            GameButton(next, QuietButton, half, onClick = battles::closeResult)
        }
        phase == RematchPhase.Waiting -> {
            GameButton(stringResource(R.string.cancel), QuietButton, half, onClick = battles::cancel)
            GameButton(next, QuietButton, half, onClick = battles::closeResult)
        }
        phase == RematchPhase.Sending -> GameButton(next, QuietButton, half, onClick = battles::closeResult)
        else -> GameButton(next, ChallengrYellow, half, onClick = battles::closeResult)
    }
}

@Composable
private fun RatedHint(left: Int?) {
    when (left) {
        0 -> Line(stringResource(R.string.rated_none))
        1 -> Line(stringResource(R.string.rated_last))
    }
}

@Composable
private fun Line(text: String) = GameText(text, 14.sp, Color.White.copy(alpha = 0.8f))

@Composable
private fun BusyLine(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
        Line(text)
    }
}
