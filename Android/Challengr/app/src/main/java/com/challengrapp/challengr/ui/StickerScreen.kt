package com.challengrapp.challengr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.battle.GameButton
import com.challengrapp.challengr.battle.GameText
import com.challengrapp.challengr.logic.Sticker
import com.challengrapp.challengr.net.AlbumDto
import com.challengrapp.challengr.net.FriendsApi
import com.challengrapp.challengr.net.PlayerDto
import com.challengrapp.challengr.net.StickerApi
import com.challengrapp.challengr.net.StickerStockDto
import com.challengrapp.challengr.sound.SoundEffect
import com.challengrapp.challengr.sound.Sounds
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Sticker-Album mit Belohnungs-Stufen und Sticker-Paket (wie iOS `StickerHub`). */
@Composable
fun StickerScreen(ownId: String, onClose: () -> Unit) {
    var stock by remember { mutableStateOf<Map<Sticker, StickerStockDto>>(emptyMap()) }
    var album by remember { mutableStateOf<AlbumDto?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var actionFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf<Sticker?>(null) }
    var giving by remember { mutableStateOf<Sticker?>(null) }
    var given by remember { mutableStateOf<String?>(null) }
    var pack by remember { mutableStateOf<List<Sticker>?>(null) }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val load = suspend {
        coroutineScope {
            val entries = async { StickerApi.stock() }
            album = StickerApi.album()
            stock = entries.await().mapNotNull { entry -> Sticker.from(entry.stickerId)?.let { it to entry } }.toMap()
        }
    }
    LaunchedEffect(attempt) {
        loadFailed = false
        loadFailed = !succeeds { load() }
    }
    val run = { action: suspend () -> Unit ->
        busy = true
        actionFailed = false
        given = null
        scope.launch {
            actionFailed = !succeeds { action() }
            succeeds { load() } // auch nach einem Fehler: Vielleicht kam die Antwort nur nicht an
            busy = false
        }
        Unit
    }

    FullScreenPage(R.string.stickers, onClose) {
        given?.let {
            Text(
                it, Modifier.padding(horizontal = 20.dp, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                color = ChallengrYellow, fontWeight = FontWeight.Bold,
            )
        }
        LazyVerticalGrid(
            GridCells.Adaptive(92.dp), Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val current = album
                    if (loadFailed) LoadError { attempt++ } else if (current == null) CircularProgressIndicator(color = ChallengrYellow)
                    if (current != null) {
                        GameText(stringResource(R.string.stickers_found, current.found, Sticker.entries.size), 18.sp, weight = FontWeight.Black)
                        if (actionFailed) ErrorText(R.string.friends_action_failed)
                        current.stages.forEach { stage ->
                            val ready = !stage.claimed && current.found >= stage.found
                            val reward = if (stage.goldFrame) stringResource(R.string.stickers_gold_frame) else stringResource(R.string.quests_reward, stage.coins)
                            Panel(ready) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        stringResource(R.string.stickers_stage, stage.found, reward), Modifier.weight(1f),
                                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                                    )
                                    if (stage.claimed) Text("✅")
                                }
                                if (ready) GameButton(stringResource(R.string.event_claim), ChallengrYellow, enabled = !busy) {
                                    run { StickerApi.claimStage(stage.found); Sounds.play(SoundEffect.GIFT_CLAIMED) }
                                }
                            }
                        }
                        Panel(false) {
                            Text(stringResource(R.string.stickers_pack), color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                            Note(stringResource(R.string.stickers_pack_text))
                            val missing = current.packPrice - current.coins
                            if (missing > 0) Note(stringResource(R.string.stickers_pack_missing, missing))
                            else GameButton(stringResource(R.string.stickers_pack_buy, current.packPrice, current.coins), ChallengrYellow, enabled = !busy) {
                                run {
                                    pack = StickerApi.buyPack().stickers.mapNotNull { Sticker.from(it) }
                                    Sounds.play(SoundEffect.GIFT_CLAIMED)
                                }
                            }
                        }
                        Note(stringResource(R.string.stickers_how))
                    }
                }
            }
            if (album != null) items(Sticker.entries, key = { it.id }) { sticker ->
                val entry = stock[sticker]
                StickerTile(sticker, entry?.count ?: 0, found = (entry?.total ?: 0) > 0) { shown = sticker }
            }
        }
    }
    shown?.let { sticker ->
        StickerDialog(
            sticker, sticker.label, title = R.string.stickers,
            onGive = { shown = null; giving = sticker }.takeIf { (stock[sticker]?.count ?: 0) > 0 && !busy },
        ) { shown = null }
    }
    giving?.let { sticker ->
        GiveStickerDialog(ownId, sticker, onPick = { friend -> giving = null; run { FriendsApi.giveSticker(ownId, friend.id, sticker.id); given = resources.getString(R.string.stickers_given, sticker.label, friend.name); Sounds.play(SoundEffect.GIFT_SENT) } }) {
            giving = null
        }
    }
    pack?.let { new ->
        AlertDialog(
            onDismissRequest = { pack = null }, containerColor = ChallengrDark,
            title = { Text(stringResource(R.string.stickers_pack)) },
            text = {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    new.forEach { StickerImage(it, Modifier.weight(1f, fill = false).size(84.dp), animated = true) }
                }
            },
            confirmButton = { TextButton({ pack = null }) { Text(stringResource(R.string.sticker_nice), color = ChallengrYellow) } },
        )
    }
}

/** Freund aussuchen; wem der Sticker noch fehlt, steht oben und ist markiert. */
@Composable
private fun GiveStickerDialog(ownId: String, sticker: Sticker, onPick: (PlayerDto) -> Unit, onClose: () -> Unit) {
    var friends by remember { mutableStateOf<List<PlayerDto>?>(null) }
    var missing by remember { mutableStateOf(emptySet<String>()) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(sticker) {
        failed = !succeeds {
            missing = StickerApi.friendsMissing(sticker.id)
            friends = FriendsApi.friends(ownId).sortedByDescending { it.id in missing }
        }
    }
    AlertDialog(
        onDismissRequest = onClose, containerColor = ChallengrDark,
        title = { Text(stringResource(R.string.stickers_give_title, sticker.label)) },
        text = {
            val list = friends
            LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    failed -> item { ErrorText(R.string.settings_load_failed) }
                    list == null -> item { CircularProgressIndicator(color = ChallengrYellow) }
                    list.isEmpty() -> item { Note(stringResource(R.string.friends_empty)) }
                }
                items(list.orEmpty(), key = { it.id }) { friend ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.1f))
                            .clickable(role = Role.Button) { onPick(friend) }.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(friend.name, color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
                        if (friend.id in missing) Text(stringResource(R.string.stickers_give_missing), color = ChallengrYellow, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.cancel), color = Color.White) } },
    )
}

@Composable
private fun StickerTile(sticker: Sticker, count: Int, found: Boolean, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.clip(shape).background(Color.White.copy(alpha = if (found) 0.12f else 0.05f))
            .then(if (found) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier.semantics(mergeDescendants = true) {})
            .fillMaxWidth().padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (found) StickerImage(sticker, Modifier.size(72.dp)) else GameText("❔", 44.sp, Color.White.copy(alpha = 0.4f), modifier = Modifier.padding(vertical = 8.dp))
        GameText(if (found) "×$count" else "???", 14.sp, Color.White.copy(alpha = if (found) 1f else 0.6f), FontWeight.Black)
    }
}
