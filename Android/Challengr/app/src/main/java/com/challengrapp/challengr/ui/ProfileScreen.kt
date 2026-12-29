package com.challengrapp.challengr.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.battle.GameButton
import com.challengrapp.challengr.battle.GameText
import com.challengrapp.challengr.battle.QuietButton
import com.challengrapp.challengr.logic.GameCharacter
import com.challengrapp.challengr.logic.characterName
import com.challengrapp.challengr.logic.serverText
import com.challengrapp.challengr.logic.unlockText
import com.challengrapp.challengr.net.ApiException
import com.challengrapp.challengr.net.CharacterUnlockDto
import com.challengrapp.challengr.net.PlayerDto
import com.challengrapp.challengr.net.ProfileApi
import com.challengrapp.challengr.sound.SoundEffect
import com.challengrapp.challengr.sound.Sounds
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import com.challengrapp.challengr.ui.theme.rankColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch

/** Eigenes Profil: Name, Rang, Trophäen und Figur wählen. `me` ist `null`, solange das Konto noch lädt. */
@Composable
fun ProfileScreen(playerId: String, me: PlayerDto?, name: String, onChanged: (PlayerDto) -> Unit, onLeaderboard: () -> Unit, onTrophyRoad: () -> Unit, onStickers: () -> Unit, onClose: () -> Unit) {
    var figures by remember { mutableStateOf<List<CharacterUnlockDto>?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    var looking by remember { mutableStateOf<String?>(null) }
    var readingStory by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(attempt) {
        loadFailed = false
        loadFailed = !succeeds { figures = ProfileApi.characters(playerId) }
    }
    // Figuren, die diese App noch nicht kennt, fehlen lieber, als falsch auszusehen
    val shown = figures.orEmpty().mapNotNull { unlock -> GameCharacter.entries.firstOrNull { it.serverId == unlock.id }?.let { it to unlock } }
    val selected = shown.firstOrNull { it.second.selected }?.first ?: GameCharacter.from(me?.character)

    FullScreenPage(R.string.profile, onClose) {
        LazyVerticalGrid(
            GridCells.Adaptive(100.dp), Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(painterResource(selected.figure), characterName(selected), Modifier.size(200.dp))
                    GameText(name, 24.sp, weight = FontWeight.Black)
                    if (me != null) GameText("${me.rankName.uppercase()} · ${me.trophies ?: 0} 🏆", 15.sp, rankColor(me.rankName))
                    GameButton(stringResource(R.string.trophy_road), ChallengrYellow, onClick = onTrophyRoad)
                    GameButton(stringResource(R.string.leaderboard), ChallengrYellow, onClick = onLeaderboard)
                    GameButton(stringResource(R.string.stickers), ChallengrYellow, onClick = onStickers)
                    GameButton(stringResource(R.string.rename), QuietButton) { renaming = true }
                    ProfileStatsSection(playerId, me?.trophies)
                    GameText(stringResource(R.string.profile_figure), 18.sp, weight = FontWeight.Black, modifier = Modifier.padding(top = 12.dp))
                    GameButton(stringResource(R.string.story_open), QuietButton) { readingStory = true }
                    if (saveFailed) ErrorText(R.string.visibility_error)
                    if (loadFailed) LoadError { attempt++ } else if (figures == null) CircularProgressIndicator(color = ChallengrYellow)
                }
            }
            items(shown, key = { it.second.id }) { (character, unlock) ->
                // Während des Speicherns gesperrt: Zwei Anfragen könnten sich überholen
                FigureTile(character, unlock, character == selected) { Sounds.play(SoundEffect.CLICK); looking = unlock.id }
            }
        }
    }
    shown.firstOrNull { it.second.id == looking }?.let { (character, unlock) ->
        FigureSheet(character, unlock, onClose = { looking = null }, onChoose = {
            looking = null
            // Zwei Anfragen könnten sich überholen
            if (saving) return@FigureSheet
            val before = figures
            figures = figures?.map { it.copy(selected = it.id == unlock.id) }
            saving = true
            saveFailed = false
            Sounds.play(SoundEffect.CLICK)
            scope.launch(NonCancellable) { // auch wenn die Seite zugeht: Karte und Name sollen stimmen
                if (!succeeds { onChanged(ProfileApi.selectCharacter(playerId, unlock.id)) }) {
                    figures = before
                    saveFailed = true
                }
                saving = false
            }
        })
    }
    if (readingStory) StorySheet { readingStory = false }
    if (renaming) RenameDialog(playerId, name, onRenamed = { onChanged(it); renaming = false }, onClose = { renaming = false })
}

@Composable
private fun FigureTile(character: GameCharacter, unlock: CharacterUnlockDto, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    // Geheime Figur: erst zeigen, wenn sie frei ist
    val secret = unlock.requirement == "SECRET" && !unlock.unlocked
    Column(
        Modifier.clip(shape).background(Color.White.copy(alpha = if (selected) 0.2f else 0.1f))
            .then(if (selected) Modifier.border(3.dp, ChallengrYellow, shape) else Modifier)
            .semantics { this.selected = selected }.clickable(enabled = !secret, role = Role.Button, onClick = onClick)
            .fillMaxWidth().padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (secret) GameText("❓", 48.sp, modifier = Modifier.padding(vertical = 12.dp))
        else Image(painterResource(character.figure), null, Modifier.size(84.dp).alpha(if (unlock.unlocked) 1f else 0.4f))
        GameText(if (secret) "???" else characterName(character).replace("-", "-\u200B"), 14.sp, weight = FontWeight.Black)
        if (!unlock.unlocked && !secret) GameText("🔒 " + unlockText(unlock), 12.sp, Color.White.copy(alpha = 0.8f))
    }
}

/** Bleibt bei einem Fehler offen und zeigt den Grund vom Server (vergeben, zu kurz, nicht erlaubt). */
@Composable
private fun RenameDialog(playerId: String, name: String, onRenamed: (PlayerDto) -> Unit, onClose: () -> Unit) {
    var text by remember { mutableStateOf(name) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!saving) onClose() },
        title = { Text(stringResource(R.string.rename)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(text, { text = it.take(20) }, label = { Text(stringResource(R.string.rename_new)) }, singleLine = true, enabled = !saving, colors = fieldColors())
                Text(stringResource(R.string.rename_rules), fontSize = 13.sp)
                error?.let { if (it.isEmpty()) ErrorText(R.string.visibility_error) else Text(serverText(it), color = ChallengrYellow, fontWeight = FontWeight.Bold) }
            }
        },
        confirmButton = {
            TextButton(
                {
                    saving = true
                    error = null
                    scope.launch(NonCancellable) {
                        try {
                            onRenamed(ProfileApi.rename(playerId, text.trim()))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = (e as? ApiException)?.reason.orEmpty()
                        }
                        saving = false
                    }
                },
                enabled = !saving && text.isNotBlank() && text.trim() != name,
            ) { Text(stringResource(R.string.save), color = ChallengrYellow) }
        },
        dismissButton = { TextButton(onClose, enabled = !saving) { Text(stringResource(R.string.cancel), color = Color.White) } },
    )
}
