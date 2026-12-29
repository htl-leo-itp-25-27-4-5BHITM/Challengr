package com.challengrapp.challengr.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.challengrapp.challengr.R
import com.challengrapp.challengr.battle.GameButton
import com.challengrapp.challengr.battle.QuietButton
import com.challengrapp.challengr.logic.FriendInvite
import com.challengrapp.challengr.logic.GameCharacter
import com.challengrapp.challengr.logic.ServerText
import com.challengrapp.challengr.logic.Sticker
import com.challengrapp.challengr.map.FigureBadge
import com.challengrapp.challengr.net.ApiException
import com.challengrapp.challengr.net.FriendsApi
import com.challengrapp.challengr.net.FriendsOverview
import com.challengrapp.challengr.net.PlayerApi
import com.challengrapp.challengr.net.PlayerDto
import com.challengrapp.challengr.sound.SoundEffect
import com.challengrapp.challengr.sound.Sounds
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import com.challengrapp.challengr.ui.theme.rankColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Ergebnis der Namenssuche; `players` ist `null`, wenn die Suche nicht geklappt hat. */
private class Found(val query: String, val players: List<PlayerDto>?)

/**
 * Freunde: Anfragen beantworten, Geschenke öffnen und schicken, Spieler suchen (wie iOS `FriendsListView`).
 * `nearby` sind die Spieler auf der Karte, `changes` zählt hoch, wenn der Server etwas zu Freunden meldet.
 */
@Composable
fun FriendsScreen(ownId: String, nearby: List<PlayerDto>, changes: Int, onOpen: (PlayerDto) -> Unit, onWaiting: (Int) -> Unit, onBlocked: (String) -> Unit, onClose: () -> Unit) {
    var data by remember { mutableStateOf<FriendsOverview?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var opened by remember { mutableStateOf<Pair<Sticker?, String>?>(null) }
    var removing by remember { mutableStateOf<PlayerDto?>(null) }
    var viewing by remember { mutableStateOf<PlayerDto?>(null) }
    var reporting by remember { mutableStateOf<PlayerDto?>(null) }
    var blocking by remember { mutableStateOf<PlayerDto?>(null) }
    var query by remember { mutableStateOf("") }
    var showingCode by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<Found?>(null) }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    val load = suspend {
        loadFailed = false
        loadFailed = !succeeds {
            val new = FriendsApi.overview(ownId)
            data = new
            onWaiting(new.requests.size + new.gifts.size)
        }
    }
    LaunchedEffect(attempt, changes) { load() }
    LaunchedEffect(query) {
        val text = query.trim()
        if (text.length < 2) { found = null; return@LaunchedEffect }
        delay(400) // nicht bei jedem Buchstaben fragen
        var players: List<PlayerDto>? = null
        succeeds { players = FriendsApi.search(text) }
        found = Found(text, players)
    }
    // Treffer kommen oben dazu; ohne das bliebe die Liste bei der ersten alten Zeile stehen
    val listState = rememberLazyListState()
    LaunchedEffect(found) { if (found != null) listState.scrollToItem(0) }
    // Eine Aktion nach der anderen, danach den Stand vom Server holen
    val run = { action: suspend () -> Unit ->
        busy = true
        message = null
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val known = (e as? ApiException)?.reason?.let(ServerText::resource)
                message = resources.getString(known ?: R.string.friends_action_failed)
            }
            load() // erst danach wieder tippen lassen, sonst ginge dieselbe Anfrage zweimal
            busy = false
        }
        Unit
    }
    val ask = { player: PlayerDto ->
        run {
            FriendsApi.ask(ownId, player.id)
            Sounds.play(SoundEffect.CHALLENGE_SENT)
            message = resources.getString(R.string.friends_asked_info, player.name)
        }
    }
    val askByCode = { code: String ->
        val id = FriendInvite.parse(code)
        when {
            id == null -> message = resources.getString(R.string.friend_qr_invalid)
            id == ownId -> message = resources.getString(R.string.friend_qr_own)
            data?.friends.orEmpty().any { it.id == id } -> message = resources.getString(R.string.friends_already)
            else -> run {
                try {
                    val player = PlayerApi.player(id)
                    FriendsApi.ask(ownId, id)
                    Sounds.play(SoundEffect.CHALLENGE_SENT)
                    message = resources.getString(R.string.friends_asked_info, player.name)
                } catch (e: ApiException) {
                    if (e.code != 404) throw e
                    message = resources.getString(R.string.friend_qr_invalid) // Konto gelöscht
                }
            }
        }
    }

    FullScreenPage(R.string.friends, onClose) {
        val focus = LocalFocusManager.current
        OutlinedTextField(
            query, { query = it.take(20) }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            label = { Text(stringResource(R.string.friends_search)) }, singleLine = true, colors = fieldColors(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { focus.clearFocus() },
        )
        message?.let {
            Text(
                it, Modifier.padding(horizontal = 20.dp, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                color = ChallengrYellow, fontWeight = FontWeight.Bold,
            )
        }
        val current = data
        if (current == null) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(20.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                if (loadFailed) LoadError { attempt++ } else CircularProgressIndicator(color = ChallengrYellow)
            }
            return@FullScreenPage
        }
        val friendIds = current.friends.map { it.id }.toSet()
        val requestIds = current.requests.map { it.second.id }.toSet()
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp), listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item("qr") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GameButton(stringResource(R.string.friend_qr_show), QuietButton, Modifier.weight(1f)) { showingCode = true }
                    GameButton(stringResource(R.string.friend_qr_scan), QuietButton, Modifier.weight(1f), !busy) {
                        message = null
                        scanFriendCode(context, lifecycle, askByCode) { message = resources.getString(R.string.friend_qr_failed) }
                    }
                }
            }
            val results = found
            if (results != null) {
                item("search") { SectionTitle(stringResource(R.string.friends_results)) }
                if (results.players.isNullOrEmpty()) item("search-empty") {
                    Note(if (results.players == null) stringResource(R.string.friends_search_failed) else stringResource(R.string.friends_search_empty, results.query))
                }
                items(results.players.orEmpty(), key = { "s-${it.id}" }) { player ->
                    PlayerPanel(player) {
                        when (player.id) {
                            in friendIds -> Note(stringResource(R.string.friends_already))
                            in requestIds -> Note(stringResource(R.string.friends_asked_you))
                            else -> AskButton(player, player.id in current.asked, busy, ask)
                        }
                    }
                }
            }
            if (current.requests.isNotEmpty()) item("requests") { SectionTitle(stringResource(R.string.friends_requests)) }
            items(current.requests, key = { "r-${it.first.id}" }) { (request, player) ->
                PlayerPanel(player, highlight = true) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GameButton(stringResource(R.string.friends_accept), ChallengrYellow, Modifier.weight(1f), !busy) {
                            run { FriendsApi.answer(request.id, true); Sounds.play(SoundEffect.FRIEND_ACCEPTED) }
                        }
                        GameButton(stringResource(R.string.friends_decline), QuietButton, Modifier.weight(1f), !busy) {
                            run { FriendsApi.answer(request.id, false) }
                        }
                    }
                }
            }
            if (current.gifts.isNotEmpty()) item("gifts") { SectionTitle(stringResource(R.string.friends_gifts)) }
            items(current.gifts, key = { "g-${it.first.id}" }) { (gift, player) ->
                PlayerPanel(player, highlight = true) {
                    GameButton(stringResource(R.string.friends_open_gift), ChallengrYellow, enabled = !busy) {
                        run {
                            opened = Sticker.from(FriendsApi.openGift(ownId, gift.id).stickerId) to player.name
                            Sounds.play(SoundEffect.GIFT_CLAIMED)
                        }
                    }
                }
            }
            item("friends") { SectionTitle(stringResource(R.string.friends_yours, current.friends.size)) }
            if (loadFailed) item("failed") { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { LoadError { attempt++ } } }
            if (current.friends.isEmpty()) item("friends-empty") { Note(stringResource(R.string.friends_empty)) }
            items(current.friends, key = { "f-${it.id}" }) { friend ->
                val here = nearby.firstOrNull { it.id == friend.id }
                PlayerPanel(friend, menu = { FriendMenu(friend) { removing = friend } }, onOpen = { viewing = friend }) {
                    if (here != null) GameButton(stringResource(R.string.friends_challenge), ChallengrYellow) { onOpen(here) }
                    GameButton(stringResource(R.string.friends_send_gift), QuietButton, enabled = !busy) {
                        run {
                            try {
                                FriendsApi.sendGift(ownId, friend.id)
                                Sounds.play(SoundEffect.GIFT_SENT)
                                message = resources.getString(R.string.friends_gift_sent, friend.name)
                            } catch (e: ApiException) {
                                if (e.code != 429) throw e
                                message = resources.getString(R.string.friends_gift_today)
                            }
                        }
                    }
                }
            }
            val others = nearby.filter { it.id !in friendIds && it.id !in requestIds && it.id != ownId }
            if (others.isNotEmpty()) item("nearby") { SectionTitle(stringResource(R.string.friends_nearby)) }
            items(others, key = { "n-${it.id}" }) { player -> PlayerPanel(player) { AskButton(player, player.id in current.asked, busy, ask) } }
        }
    }
    if (showingCode) FriendQrScreen(ownId) { showingCode = false }
    opened?.let { (sticker, from) ->
        if (sticker != null) StickerDialog(sticker, stringResource(R.string.sticker_from_friend, from)) { opened = null }
    }
    viewing?.let { friend -> FriendSheet(friend, { viewing = null; reporting = friend }, { viewing = null; blocking = friend }) { viewing = null } }
    reporting?.let { player -> ReportSheet(player) { reporting = null } }
    blocking?.let { player -> BlockDialog(player, onBlocked = { blocking = null; onBlocked(player.id); attempt++ }) { blocking = null } }
    removing?.let { friend ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.friends_remove_title, friend.name)) },
            confirmButton = {
                TextButton({ removing = null; run { FriendsApi.remove(ownId, friend.id) } }) { Text(stringResource(R.string.friends_remove), color = ChallengrYellow) }
            },
            dismissButton = { TextButton({ removing = null }) { Text(stringResource(R.string.cancel), color = Color.White) } },
        )
    }
}

@Composable
private fun AskButton(player: PlayerDto, asked: Boolean, busy: Boolean, onAsk: (PlayerDto) -> Unit) {
    if (asked) Note(stringResource(R.string.friends_asked))
    else GameButton(stringResource(R.string.friends_add), ChallengrYellow, enabled = !busy) { onAsk(player) }
}

@Composable
private fun PlayerPanel(player: PlayerDto, highlight: Boolean = false, menu: @Composable () -> Unit = {}, onOpen: (() -> Unit)? = null, actions: @Composable () -> Unit) {
    Panel(highlight) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).then(if (onOpen == null) Modifier else Modifier.clickable(onClickLabel = stringResource(R.string.profile), role = Role.Button, onClick = onOpen)),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                FigureBadge(GameCharacter.from(player.character), rankColor(player.rankName), 48.dp)
                Column(Modifier.weight(1f)) {
                    Text(player.name, color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${player.rankName.uppercase()} · ${player.trophies ?: 0} 🏆", color = rankColor(player.rankName), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            menu()
        }
        actions()
    }
}

@Composable
private fun FriendMenu(friend: PlayerDto, onRemove: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    IconButton({ open = true }) {
        Icon(Icons.Default.MoreVert, stringResource(R.string.friends_menu, friend.name), tint = Color.White)
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.friends_remove)) }, { open = false; onRemove() })
        }
    }
}
