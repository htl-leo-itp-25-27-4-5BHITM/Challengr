package com.challengrapp.challengr.map

import kotlinx.coroutines.flow.first
import android.location.LocationManager
import android.content.IntentFilter
import android.content.BroadcastReceiver
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.challengrapp.challengr.R
import com.challengrapp.challengr.battle.BattleController
import com.challengrapp.challengr.battle.BattleSounds
import com.challengrapp.challengr.battle.BattleView
import com.challengrapp.challengr.battle.CrowdSheet
import com.challengrapp.challengr.battle.EmoteBubble
import com.challengrapp.challengr.battle.EmoteRow
import com.challengrapp.challengr.battle.Emotes
import com.challengrapp.challengr.battle.FriendlySheet
import com.challengrapp.challengr.battle.GameButton
import com.challengrapp.challengr.battle.IncomingCard
import com.challengrapp.challengr.battle.Notice
import com.challengrapp.challengr.battle.PracticeCard
import com.challengrapp.challengr.battle.OutgoingCard
import com.challengrapp.challengr.battle.PlayerPopup
import com.challengrapp.challengr.battle.ResultView
import com.challengrapp.challengr.battle.noticeText
import com.challengrapp.challengr.logic.BattleMode
import com.challengrapp.challengr.logic.GameCharacter
import com.challengrapp.challengr.logic.GeoPoint
import com.challengrapp.challengr.logic.HotspotRules
import com.challengrapp.challengr.logic.HotspotState
import com.challengrapp.challengr.logic.PracticeBot
import com.challengrapp.challengr.logic.SkyCycle
import com.challengrapp.challengr.logic.Sticker
import com.challengrapp.challengr.logic.MapSpots
import com.challengrapp.challengr.net.ApiException
import com.challengrapp.challengr.net.GameSocket
import com.challengrapp.challengr.net.HotspotApi
import com.challengrapp.challengr.net.HotspotDto
import com.challengrapp.challengr.net.NemesisApi
import com.challengrapp.challengr.net.NewsApi
import com.challengrapp.challengr.net.NemesisDto
import com.challengrapp.challengr.net.PlayerApi
import com.challengrapp.challengr.net.FriendsApi
import com.challengrapp.challengr.net.PlayerDto
import com.challengrapp.challengr.net.QuestApi
import com.challengrapp.challengr.net.StickerApi
import com.challengrapp.challengr.net.string
import com.challengrapp.challengr.logic.PushKind
import com.challengrapp.challengr.push.Push
import com.challengrapp.challengr.sound.SoundEffect
import com.challengrapp.challengr.sound.Sounds
import com.challengrapp.challengr.ui.BlockDialog
import com.challengrapp.challengr.ui.FriendsScreen
import com.challengrapp.challengr.ui.LeaderboardScreen
import com.challengrapp.challengr.ui.QuestsScreen
import com.challengrapp.challengr.ui.StickerScreen
import com.challengrapp.challengr.ui.TrophyRoadScreen
import com.challengrapp.challengr.ui.ProfileScreen
import com.challengrapp.challengr.ui.ReportSheet
import com.challengrapp.challengr.ui.SettingsScreen
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrGradient
import com.challengrapp.challengr.ui.theme.ChallengrRed
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import com.challengrapp.challengr.ui.theme.rankColor
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

/**
 * Startseite: Cartoon-Karte mit eigener Figur und den Spielern in der Nähe, darüber Herausfordern und Battles.
 * `onLightMap` meldet, ob die helle Karte frei liegt (dunkle Symbole in der Statusleiste).
 */
@Composable
fun MapScreen(playerId: String, playerName: String, onLightMap: (Boolean) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var hasPermission by remember { mutableStateOf(hasLocationPermission(context)) }
    var precise by remember { mutableStateOf(hasPreciseLocation(context)) }
    var locationOn by remember { mutableStateOf(LocationTracker.isOn(context)) }
    /** Über den Knopf gefragt: Zeigt Android den Dialog nicht mehr, bleiben nur die Einstellungen */
    var askedByButton by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermission = hasLocationPermission(context)
        precise = hasPreciseLocation(context)
        val refused = !precise && context.findActivity()?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_FINE_LOCATION) } == false
        if (askedByButton && refused) openAppSettings(context)
        askedByButton = false
    }
    val askPermission = {
        permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    // Zurück aus den Einstellungen des Handys: neu nachsehen
    LifecycleResumeEffect(Unit) {
        hasPermission = hasLocationPermission(context)
        precise = hasPreciseLocation(context)
        locationOn = LocationTracker.isOn(context)
        onPauseOrDispose {}
    }
    // Standort über die Schnelleinstellungen an- oder ausgeschaltet: dabei bleibt die App im Vordergrund
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(received: Context, intent: Intent) { locationOn = LocationTracker.isOn(context) }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(LocationManager.MODE_CHANGED_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    LaunchedEffect(Unit) { if (!hasPermission) askPermission() }

    val practiceName = stringResource(R.string.practice_name)
    val battles = remember(playerId) { BattleController(playerId, practiceName, SystemClock::elapsedRealtime, GameSocket::send) }
    val battle by battles.state.collectAsStateWithLifecycle()
    LaunchedEffect(battles) {
        var check: Job? = null
        GameSocket.messages.collect { message ->
            battles.onMessage(message)
            if (message.string("type") == GameSocket.OPENED_TYPE) {
                check?.cancel()
                check = launch { delay(4_000); battles.dropUnconfirmed() }
            }
        }
    }
    val emoteScope = rememberCoroutineScope()
    val emotes = remember(playerId) { Emotes(playerId, emoteScope, GameSocket::send) }
    val bubbles by emotes.visible.collectAsStateWithLifecycle()
    LaunchedEffect(emotes) { GameSocket.messages.collect(emotes::onMessage) }
    LaunchedEffect(battles) {
        val sounds = BattleSounds()
        var before = battles.state.value
        battles.state.collect { now ->
            sounds.next(before, now)?.let(Sounds::play)
            before = now
        }
    }
    // Nur verbunden, solange die App offen ist: Mit offenem WebSocket gilt man am Server als aktiv und bleibt auf fremden Karten
    LifecycleStartEffect(playerId) {
        GameSocket.start()
        onStopOrDispose { if (battles.state.value.running != null) GameSocket.stopSoon() else GameSocket.disconnect() }
    }
    DisposableEffect(playerId) { onDispose { GameSocket.disconnect() } } // abgemeldet oder gesperrt: sofort
    val replaced by GameSocket.replaced.collectAsStateWithLifecycle()
    LaunchedEffect(replaced) { if (replaced) battles.notify(Notice.OtherDevice) }
    val connected by GameSocket.connected.collectAsStateWithLifecycle()

    var own by remember { mutableStateOf<GeoPoint?>(null) }
    var me by remember { mutableStateOf<PlayerDto?>(null) }
    // Nach dem Umbenennen bleibt der Login-Name der alte
    val shownName = me?.name ?: playerName
    var players by remember { mutableStateOf(emptyList<PlayerDto>()) }
    var playersLoaded by remember { mutableStateOf(false) }
    var nemesis by remember { mutableStateOf<NemesisDto?>(null) }
    LaunchedEffect(playerId, battle.result == null) {
        // Nach jedem Ergebnis neu: Trophäen und Rang können sich geändert haben
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            me = untilLoaded { PlayerApi.player(playerId) }
            loadOrNull { nemesis = NemesisApi.load() }
        }
    }
    LaunchedEffect(hasPermission) {
        if (!hasPermission) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch {
                LocationTracker.updates(context).conflate().collect { loc ->
                    own = GeoPoint(loc.latitude, loc.longitude)
                    loadOrNull { PlayerApi.updatePosition(playerId, playerName, loc.latitude, loc.longitude) }
                }
            }
            NearbyPlayers.poll(playerId) { players = it; playersLoaded = true }
        }
    }

    // Mitteilungen erst nach dem Standort fragen, sonst stehen zwei System-Fragen auf einmal da
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Push.register(playerId) }
    LaunchedEffect(playerId, hasPermission) {
        if (!hasPermission) return@LaunchedEffect
        if (Push.shouldAsk()) askNotifications.launch(Push.PERMISSION) else Push.register(playerId)
    }

    DisposableEffect(Unit) { onDispose { onLightMap(false) } }

    var selected by remember { mutableStateOf<PlayerDto?>(null) }
    var crowd by remember { mutableStateOf<List<PlayerDto>?>(null) }
    var friendlyAgainst by remember { mutableStateOf<PlayerDto?>(null) }
    var page by remember { mutableStateOf<MapPage?>(null) }
    var hotspots by remember { mutableStateOf(emptyList<HotspotDto>()) }
    var selectedHotspot by remember { mutableStateOf<String?>(null) }
    var checkingIn by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(playerId) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var loadedAt = Instant.EPOCH
            var from: GeoPoint? = null
            while (true) {
                if (HotspotRules.shouldReload(loadedAt, from, Instant.now(), own)) {
                    loadOrNull { HotspotApi.hotspots() }?.let { hotspots = it; loadedAt = Instant.now(); from = own }
                }
                delay(5_000)
            }
        }
    }
    // Zahlen an den Knöpfen: beim Öffnen der App, nach jedem Battle und wenn der Server etwas meldet
    var claimable by remember { mutableIntStateOf(0) }
    var friendsWaiting by remember { mutableIntStateOf(0) }
    var friendChanges by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        GameSocket.messages.collect { if (it.string("type") in FRIEND_MESSAGES) friendChanges++ }
    }
    LaunchedEffect(playerId, battle.result == null, page == null) {
        if (page == null) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { claimable = untilLoaded { QuestApi.board() }.claimable }
    }
    LaunchedEffect(playerId, friendChanges) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { friendsWaiting = untilLoaded { FriendsApi.waiting(playerId) } }
    }
    val inBattle = battle.running != null || battle.result != null
    val stock by emotes.stock.collectAsStateWithLifecycle()
    LaunchedEffect(selected?.id, inBattle) {
        if (selected != null || inBattle) loadOrNull { StickerApi.stock() }?.let(emotes::setStock)
    }
    val near = hotspots.firstOrNull { HotspotState.of(it, own) == HotspotState.InRange }
    val announced = remember { mutableSetOf<String>() }
    // Nicht mitten im Battle, z. B. beim Sprint an einem Hotspot vorbei
    LaunchedEffect(near?.id, inBattle) {
        if (near != null && !inBattle && announced.add(near.id)) battles.notify(Notice.HotspotNear(near.name))
    }
    val checkIn = { hotspot: HotspotDto ->
        own?.let { at ->
            checkingIn = true
            scope.launch {
                try {
                    val result = HotspotApi.checkin(hotspot.id, playerId, at)
                    Sounds.play(SoundEffect.CORRECT)
                    battles.notify(Notice.CheckedIn(hotspot.name, result.points))
                    selectedHotspot = null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Sounds.play(SoundEffect.CHALLENGE_CLOSED)
                    battles.notify(Notice.CheckinFailed((e as? ApiException)?.code ?: 0))
                }
                checkingIn = false
                loadOrNull { HotspotApi.hotspots() }?.let { hotspots = it }
            }
        }
        Unit
    }
    // Zum Hinzufügen direkt aus dem Popup: wer schon Freund ist oder eine offene Anfrage hat
    var befriended by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(selected?.id, friendChanges) {
        if (selected != null) loadOrNull { FriendsApi.friendsAndAsked(playerId) }?.let { befriended = it }
    }
    val addFriend = { player: PlayerDto ->
        befriended = befriended.orEmpty() + player.id
        Sounds.play(SoundEffect.TAP)
        scope.launch {
            val sent = loadOrNull { FriendsApi.ask(playerId, player.id); true } == true
            if (!sent) befriended = befriended.orEmpty() - player.id
            battles.notify(if (sent) Notice.FriendAsked(player.name) else Notice.FriendAskFailed)
        }
        Unit
    }
    LaunchedEffect(playerId) {
        val news = loadOrNull { NewsApi.newAnnouncement(context) } ?: return@LaunchedEffect
        val notice = Notice.Announcement(news.text)
        delay(1_500)
        while (true) {
            // Erst wenn Platz ist; als gesehen gilt sie, wenn keine andere Meldung sie gleich verdrängt
            battles.state.first { it.notice == null && it.incoming == null && it.running == null && it.result == null }
            battles.notify(notice)
            delay(2_500)
            if (battles.state.value.notice?.second == notice) break
        }
        NewsApi.announcementSeen(context, news.id)
    }
    // Beim Öffnen und nach jedem Battle; im Ergebnis läge die Meldung über „Weiter“
    LaunchedEffect(playerId, battle.running == null && battle.result == null) {
        if (battle.running != null || battle.result != null) return@LaunchedEffect
        loadOrNull { NewsApi.newlyUnlocked(context, playerId) }?.let {
            Sounds.play(SoundEffect.WIN)
            battles.notify(Notice.Unlocked(it))
        }
    }
    var mapMissing by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf<PlayerDto?>(null) }
    var blocking by remember { mutableStateOf<PlayerDto?>(null) }
    val interrupted = battle.incoming != null || battle.running != null
    LaunchedEffect(interrupted) {
        // Anfrage oder Battle kommt dazwischen: offene Fenster zu
        if (interrupted) { selected = null; crowd = null; friendlyAgainst = null; page = null; selectedHotspot = null }
    }
    // Tipp auf eine Mitteilung; eine Herausforderung kommt nach dem Verbinden von selbst
    val tapped by Push.tapped.collectAsStateWithLifecycle()
    LaunchedEffect(tapped) {
        if (tapped != null && !interrupted && tapped != PushKind.CHALLENGE) page = MapPage.FRIENDS
        Push.tapped.value = null
    }
    LaunchedEffect(battle.running != null) {
        // Eine Anfrage allein schließt das Melden nicht, sonst wäre der getippte Text weg
        if (battle.running != null) { reporting = null; blocking = null }
    }

    // Etwas liegt über der Karte: Screenreader überspringen sie, die Symbole der Statusleiste werden weiß
    val underneath = interrupted || page != null || selected != null || hotspots.any { it.id == selectedHotspot } || battle.outgoing != null || battle.result != null
    // Kommt der Erzfeind neu in den Umkreis, eine Meldung; war er beim Öffnen schon da, keine
    val nemesisHere = if (playersLoaded) nemesis?.let { n -> players.any { it.id == n.playerId } } else null
    var nemesisWasHere by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(nemesisHere) {
        if (nemesisHere == null) return@LaunchedEffect
        if (nemesisHere && nemesisWasHere == false && !underneath) nemesis?.let { battles.notify(Notice.NemesisNear(it)) }
        nemesisWasHere = nemesisHere
    }
    val night by produceState(0.0, own != null) {
        while (true) {
            value = SkyCycle.night(Instant.now(), own ?: DEFAULT_PLACE)
            delay(60_000)
        }
    }
    LaunchedEffect(underneath, night >= 0.5) { onLightMap(!underneath && night < 0.5) }

    val pins = figurePins(own, me, players, nemesis?.playerId, bubbles, onPlayer = { selected = it }, onCrowd = { crowd = it })
    val projector = remember { mutableStateOf<MapProjector?>(null) }
    val density = LocalDensity.current.density

    Box(Modifier.fillMaxSize().background(Color(0xFFF7E7C6))) {
        ToonMap(
            own, NearbyPlayers.RADIUS_METERS, night, hidden = underneath,
            onTap = { tap ->
                projector.value?.let {
                    val pin = pinAt(tap, pins, it, density)
                    if (pin != null) pin.onClick?.invoke() else selectedHotspot = hotspotAt(tap, hotspots, own, it, density)?.id
                }
            },
            onMapMissing = { mapMissing = it },
        ) {
            projector.value = it
            Box(if (underneath) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize()) {
                HotspotPins(hotspots, own, it) { hotspot -> selectedHotspot = hotspot.id }
                FigurePins(pins, it, SkyCycle.glow(night).toFloat())
            }
        }
        Box(if (underneath) Modifier.clearAndSetSemantics {} else Modifier) { TopBar(shownName, me?.trophies, connected, claimable, friendsWaiting) { page = it } }
        if (!underneath) LocationHint(
            when {
                !hasPermission -> MapHint.NO_PERMISSION
                !locationOn -> MapHint.LOCATION_OFF
                !precise -> MapHint.IMPRECISE
                own == null -> MapHint.SEARCHING
                mapMissing -> MapHint.MAP_MISSING
                else -> null
            },
            onAsk = { askedByButton = true; askPermission() },
            onSwitchOn = { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
        )

        selected?.let { player ->
            PlayerPopup(
                player, rankColor(player.rankName), nemesis?.takeIf { it.playerId == player.id }, stock = stock,
                onLeague = { mode -> battles.challenge(player.id, mode, null); selected = null },
                onFriendly = { friendlyAgainst = player; selected = null },
                onEmote = { emoji ->
                    if (emotes.sendTo(player.id, emoji)) Sounds.play(SoundEffect.TAP) else battles.notify(Notice.Offline)
                    selected = null
                },
                onSticker = { sticker ->
                    if (emotes.sendTo(player.id, sticker)) Sounds.play(SoundEffect.TAP) else battles.notify(Notice.Offline)
                    selected = null
                },
                onAddFriend = { addFriend(player) }.takeIf { befriended?.contains(player.id) == false },
                onReport = { reporting = player }, onBlock = { blocking = player }, onClose = { selected = null },
            )
        }
        hotspots.firstOrNull { it.id == selectedHotspot }?.let { hotspot ->
            HotspotPopup(hotspot, own, checkingIn, { checkIn(hotspot) }) { selectedHotspot = null }
        }
        when (page) {
            MapPage.PROFILE -> ProfileScreen(playerId, me, shownName, { me = it }, { page = MapPage.LEADERBOARD }, { page = MapPage.TROPHY_ROAD }, { page = MapPage.STICKERS }) { page = null }
            MapPage.TROPHY_ROAD -> TrophyRoadScreen(playerId, me) { page = MapPage.PROFILE }
            MapPage.LEADERBOARD -> LeaderboardScreen { page = null }
            MapPage.STICKERS -> StickerScreen(playerId) { page = null }
            MapPage.QUESTS -> QuestsScreen({ claimable = it.claimable }) { page = null }
            MapPage.FRIENDS -> FriendsScreen(playerId, players, friendChanges, { selected = it; page = null }, { friendsWaiting = it }, { id -> players = players.filter { it.id != id } }) { page = null }
            MapPage.SETTINGS -> SettingsScreen(playerId) { page = null }
            MapPage.PRACTICE -> PracticeCard(
                onStart = { battles.challenge(PracticeBot.ID, it, null); Sounds.play(SoundEffect.CHALLENGE_SENT); page = null }, onClose = { page = null },
            )
            null -> {}
        }
        reporting?.let { player -> ReportSheet(player) { reporting = null } }
        blocking?.let { player ->
            BlockDialog(
                player,
                onBlocked = {
                    blocking = null
                    selected = null
                    players = players.filter { it.id != player.id }
                    battles.notify(Notice.Blocked)
                },
                onClose = { blocking = null },
            )
        }
        crowd?.let { list ->
            CrowdSheet(list, { rankColor(it.rankName) }, onPick = { crowd = null; selected = it }, onClose = { crowd = null })
        }
        friendlyAgainst?.let { player ->
            FriendlySheet(
                playerId, player,
                onSend = { mode, challengeId -> battles.challenge(player.id, mode, challengeId); friendlyAgainst = null },
                onClose = { friendlyAgainst = null },
            )
        }

        val ringOf = { id: String -> rankColor(players.firstOrNull { it.id == id }?.rankName) }
        val running = battle.running
        val result = battle.result
        val incoming = battle.incoming
        val outgoing = battle.outgoing
        when {
            running != null -> key(running.id) { BattleView(running, battle, shownName, own, battles) }
            result != null -> ResultView(result, battle, shownName, battles)
        }
        // Im Ergebnis steht die Revanche unten in der Leiste; alles andere kommt nach „Weiter“
        if (running == null && result == null) {
            when {
                incoming != null -> IncomingCard(incoming, ringOf(incoming.opponentId), battle.answering, battles::accept, battles::decline)
                outgoing != null -> OutgoingCard(outgoing, ringOf(outgoing.opponentId), battles::cancel)
            }
        }
        // Im Battle liegt die Karte darunter: Auswahl und Blasen oben links, rechts ist „Aufgeben“
        if (running != null) BattleEmotes(
            stock, bubbles[running.opponentId]?.let { it to running.opponentName } ?: bubbles[playerId]?.let { it to stringResource(R.string.you) },
            onEmoji = { if (emotes.sendTo(running.opponentId, it, running.id)) Sounds.play(SoundEffect.TAP) },
            onSticker = { if (emotes.sendTo(running.opponentId, it, running.id)) Sounds.play(SoundEffect.TAP) },
        )
        battle.notice?.let { (number, notice) ->
            LaunchedEffect(number) { delay(if (notice is Notice.Announcement) 8_000 else 4_000); battles.noticeShown(number) }
            Text(
                noticeText(notice), color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 64.dp, start = 24.dp, end = 24.dp)
                    .background(ChallengrDark, RoundedCornerShape(20.dp)).padding(horizontal = 18.dp, vertical = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** Man selbst und die Spieler in der Nähe, am selben Fleck aufgefächert oder zusammengefasst. */
@Composable
private fun figurePins(
    own: GeoPoint?, me: PlayerDto?, players: List<PlayerDto>, nemesisId: String?, emotes: Map<String, Emotes.Bubble>, onPlayer: (PlayerDto) -> Unit, onCrowd: (List<PlayerDto>) -> Unit,
): List<FigurePin> {
    val spots = remember(players, own) {
        MapSpots.layout(players.associate { it.id to GeoPoint(it.latitude ?: 0.0, it.longitude ?: 0.0) }, own)
    }
    val byId = players.associateBy { it.id }
    val others = spots.map { spot ->
        val here = spot.playerIds.mapNotNull(byId::get)
        val first = here.first()
        FigurePin(
            key = spot.key, at = spot.at, dx = spot.dx, dy = spot.dy,
            character = GameCharacter.from(first.character),
            ring = if (spot.isCrowd) Color.White else rankColor(first.rankName),
            label = if (spot.isCrowd) stringResource(R.string.crowd_title, here.size) else "${first.name}, ${first.rankName}",
            count = here.size,
            emote = here.firstNotNullOfOrNull { emotes[it.id] },
            nemesis = here.any { it.id == nemesisId }, bounty = here.any { it.bounty == true }, goldFrame = !spot.isCrowd && first.goldFrame, level = if (spot.isCrowd) 1 else first.characterLevel,
            onClick = { if (spot.isCrowd) onCrowd(here) else onPlayer(first) },
        )
    }
    if (own == null) return others
    return others + FigurePin(
        "me", own, GameCharacter.from(me?.character), rankColor(me?.rankName), stringResource(R.string.you), own = true,
        emote = me?.let { emotes[it.id] }, bounty = me?.bounty == true, goldFrame = me?.goldFrame == true, level = me?.characterLevel ?: 1,
    )
}

/** Für den Sonnenstand, solange der Standort fehlt */
private val DEFAULT_PLACE = GeoPoint(48.268, 14.251)

/** Nachrichten, nach denen Anfragen, Geschenke oder die Freundesliste anders aussehen */
private val FRIEND_MESSAGES = setOf("friend-request-created", "friend-request-updated", "friend-removed", "gift-received")

/** Seiten, die über der Karte aufgehen */
private enum class MapPage { PROFILE, TROPHY_ROAD, LEADERBOARD, STICKERS, QUESTS, FRIENDS, PRACTICE, SETTINGS }

@Composable
private fun TopBar(playerName: String, trophies: Int?, connected: Boolean, claimable: Int, friendsWaiting: Int, onOpen: (MapPage) -> Unit) {
    Row(
        Modifier.fillMaxWidth().safeDrawingPadding().padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            Modifier.weight(1f, fill = false).clip(RoundedCornerShape(24.dp)).background(ChallengrDark.copy(alpha = 0.85f))
                .clickable(onClickLabel = stringResource(R.string.profile), role = Role.Button) { onOpen(MapPage.PROFILE) }
                .heightIn(min = 48.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).background(if (connected) Color(0xFF3DDC84) else ChallengrRed, CircleShape))
            Spacer(Modifier.padding(start = 8.dp))
            Text(playerName, Modifier.weight(1f, fill = false), color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (trophies != null) Text(" · $trophies 🏆", color = ChallengrYellow, fontWeight = FontWeight.Black, maxLines = 1)
        }
        Column(Modifier.padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val round = Modifier.background(ChallengrDark.copy(alpha = 0.85f), CircleShape)
            IconButton({ onOpen(MapPage.SETTINGS) }, round) {
                Icon(Icons.Default.SettingsIcon, stringResource(R.string.settings), tint = ChallengrYellow)
            }
            EmojiButton("🏆", stringResource(R.string.leaderboard), 0) { onOpen(MapPage.LEADERBOARD) }
            EmojiButton(
                "📋", if (claimable > 0) stringResource(R.string.quests_waiting, claimable) else stringResource(R.string.quests), claimable,
            ) { onOpen(MapPage.QUESTS) }
            EmojiButton(
                "👥", if (friendsWaiting > 0) stringResource(R.string.friends_waiting, friendsWaiting) else stringResource(R.string.friends), friendsWaiting,
            ) { onOpen(MapPage.FRIENDS) }
            EmojiButton("🥊", stringResource(R.string.practice), 0) { onOpen(MapPage.PRACTICE) }
        }
    }
}

/** „💬“ im Battle: klappt die Auswahl auf; daneben die letzte Blase. */
@Composable
private fun BoxScope.BattleEmotes(stock: Map<Sticker, Int>, bubble: Pair<Emotes.Bubble, String>?, onEmoji: (String) -> Unit, onSticker: (Sticker) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(R.string.emotes)
    Column(Modifier.align(Alignment.TopStart).safeDrawingPadding().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButton({ open = !open }, Modifier.background(ChallengrDark.copy(alpha = 0.6f), CircleShape).semantics { contentDescription = label }) {
            Text(if (open) "✖️" else "💬", Modifier.clearAndSetSemantics {}, fontSize = 20.sp)
        }
        if (open) EmoteRow(
            stock, Modifier.background(ChallengrDark, RoundedCornerShape(28.dp)).padding(6.dp),
            onEmoji = { onEmoji(it); open = false }, onSticker = { onSticker(it); open = false },
        ) else bubble?.let { (shown, from) ->
            EmoteBubble(shown, 36.sp, 96.dp)
            Text(
                from, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 120.dp).background(ChallengrDark, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/** Runder Knopf auf der Karte; `waiting` als rote Zahl, wenn etwas zu holen ist. */
@Composable
private fun EmojiButton(emoji: String, label: String, waiting: Int, onClick: () -> Unit) {
    Box {
        IconButton(
            { Sounds.play(SoundEffect.CLICK); onClick() },
            Modifier.background(ChallengrDark.copy(alpha = 0.85f), CircleShape).semantics { contentDescription = label },
        ) { Text(emoji, Modifier.clearAndSetSemantics {}, fontSize = 20.sp) }
        if (waiting > 0) Text(
            "$waiting", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.TopEnd).widthIn(min = 20.dp).background(ChallengrRed, CircleShape).padding(horizontal = 5.dp, vertical = 1.dp)
                .clearAndSetSemantics {},
        )
    }
}

/** Versucht es alle 5 s, bis es klappt (App ohne Netz gestartet). */
private suspend fun <T : Any> untilLoaded(load: suspend () -> T): T {
    while (true) {
        loadOrNull(load)?.let { return it }
        delay(5_000)
    }
}

/** `null` bei Netz- oder Serverfehler; der nächste Versuch kommt von selbst. */
private suspend fun <T> loadOrNull(load: suspend () -> T): T? = try {
    load()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Log.w("MapScreen", "Anfrage fehlgeschlagen: ${e.message}")
    null
}

private fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun hasPreciseLocation(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun openAppSettings(context: Context) =
    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))

private enum class MapHint(val text: Int, val button: Int? = null) {
    NO_PERMISSION(R.string.location_needed, R.string.location_allow),
    LOCATION_OFF(R.string.location_off, R.string.location_switch_on),
    IMPRECISE(R.string.location_imprecise, R.string.location_allow),
    SEARCHING(R.string.location_searching),
    MAP_MISSING(R.string.map_missing),
}

/** Warum die Karte gerade nicht (richtig) funktioniert, unten über der Karte. Alles andere bleibt bedienbar. */
@Composable
private fun BoxScope.LocationHint(hint: MapHint?, onAsk: () -> Unit, onSwitchOn: () -> Unit) {
    if (hint == null) return
    // Die Suche dauert meist nur einen Moment: nicht bei jedem Start aufblitzen
    if (hint == MapHint.SEARCHING) {
        var waited by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { delay(3_000); waited = true }
        if (!waited) return
    }
    Column(
        Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(20.dp).widthIn(max = 420.dp).fillMaxWidth()
            .background(ChallengrDark.copy(alpha = 0.92f), RoundedCornerShape(20.dp)).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(hint.text), color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        hint.button?.let { GameButton(stringResource(it), ChallengrYellow, onClick = if (hint == MapHint.LOCATION_OFF) onSwitchOn else onAsk) }
    }
}
