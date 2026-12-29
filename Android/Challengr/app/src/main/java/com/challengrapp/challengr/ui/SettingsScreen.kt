package com.challengrapp.challengr.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.challengrapp.challengr.BuildConfig
import com.challengrapp.challengr.R
import com.challengrapp.challengr.auth.AuthManager
import com.challengrapp.challengr.battle.GameButton
import com.challengrapp.challengr.battle.QuietButton
import com.challengrapp.challengr.logic.MapVisibility
import com.challengrapp.challengr.net.BackendConfig
import com.challengrapp.challengr.net.BlockedPlayerDto
import com.challengrapp.challengr.net.PlayerApi
import com.challengrapp.challengr.net.SafetyApi
import com.challengrapp.challengr.push.Push
import com.challengrapp.challengr.sound.SoundEffect
import com.challengrapp.challengr.sound.Sounds
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrRed
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.launch

/** Einstellungen über der Karte: Töne, Sichtbarkeit, blockierte Spieler, Abmelden, Konto löschen. */
@Composable
fun SettingsScreen(playerId: String, onClose: () -> Unit) {
    FullScreenPage(R.string.settings, onClose) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SoundSection()
            if (Push.available) NotificationSection(playerId)
            VisibilitySection(playerId)
            BlockedSection()
            FeedbackSection()
            val uriHandler = LocalUriHandler.current
            GameButton(stringResource(R.string.privacy_read), QuietButton) { uriHandler.openUri(BackendConfig.privacyPolicyUrl) }
            GameButton(stringResource(R.string.logout), QuietButton) { AuthManager.logout() }
            DeleteAccountSection()
            Text(
                stringResource(R.string.settings_about, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun SectionTitle(text: Int, modifier: Modifier = Modifier) {
    Text(
        stringResource(text), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black,
        modifier = modifier.semantics { heading() },
    )
}

/** Mail ans Team, mit Version und Handy-Modell im Text (sichtbar und löschbar), damit man einen Fehler nachstellen kann. */
@Composable
private fun FeedbackSection() {
    val context = LocalContext.current
    val body = stringResource(R.string.feedback_body)
    var failed by remember { mutableStateOf(false) }
    Text(stringResource(R.string.feedback_text), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp))
    GameButton(stringResource(R.string.feedback), QuietButton) {
        val device = "Challengr ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}"
        val query = "subject=${Uri.encode("Challengr Feedback (Android)")}&body=${Uri.encode("$body\n\n\n$device")}"
        failed = try {
            context.startActivity(Intent(Intent.ACTION_SENDTO, "mailto:$SUPPORT_MAIL?$query".toUri()))
            false
        } catch (_: ActivityNotFoundException) {
            true
        }
    }
    if (failed) Text(stringResource(R.string.feedback_failed, SUPPORT_MAIL), color = ChallengrYellow, fontWeight = FontWeight.Bold)
}

private const val SUPPORT_MAIL = "challengrapp.official@gmail.com"

@Composable
private fun SoundSection() {
    SectionTitle(R.string.settings_sound)
    Column(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp))) {
        SwitchRow(R.string.settings_effects, Sounds.effectsEnabled) { Sounds.setEffects(it); Sounds.play(SoundEffect.CLICK) }
        SwitchRow(R.string.settings_music, Sounds.musicEnabled) { Sounds.setMusic(it); Sounds.play(SoundEffect.CLICK) }
    }
}

/** An heißt: gewünscht und vom System erlaubt. Verbietet es das System, führt der Schalter in dessen Einstellungen. */
@Composable
private fun NotificationSection(playerId: String) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(Push.active()) }
    // Zurück aus den System-Einstellungen: neu nachsehen
    LifecycleResumeEffect(Unit) {
        on = Push.active()
        if (on) Push.register(playerId)
        onPauseOrDispose {}
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        on = Push.active()
        if (granted) Push.register(playerId) else Push.openSystemSettings(context)
    }
    SectionTitle(R.string.settings_notifications, Modifier.padding(top = 16.dp))
    Column(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp))) {
        SwitchRow(R.string.settings_push, on) { wanted ->
            Sounds.play(SoundEffect.CLICK)
            Push.setWanted(wanted)
            on = Push.active()
            when {
                !wanted -> Push.unregister()
                on -> Push.register(playerId)
                Push.missingPermission() -> ask.launch(Push.PERMISSION)
                else -> Push.openSystemSettings(context)
            }
        }
    }
    Text(stringResource(R.string.settings_push_text), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
}

@Composable
private fun SwitchRow(text: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(horizontal = 14.dp, vertical = 6.dp).heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(text), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
        Switch(on, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = ChallengrYellow, checkedThumbColor = ChallengrDark))
    }
}

/** Gilt sofort beim Antippen; bei einem Fehler springt die Auswahl zurück. */
@Composable
private fun VisibilitySection(playerId: String) {
    var choice by remember { mutableStateOf<MapVisibility?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(attempt) {
        loadFailed = false
        loaded = succeeds { choice = MapVisibility.chosenBy(PlayerApi.player(playerId)) }
        loadFailed = !loaded
    }

    SectionTitle(R.string.settings_visibility, Modifier.padding(top = 16.dp))
    if (loadFailed) LoadError { attempt++ }
    // Während des Speicherns gesperrt: Zwei Anfragen könnten sich überholen
    VisibilityOptions(choice, Modifier.alpha(if (loaded) 1f else 0.5f), enabled = loaded && !saving) { option ->
        if (option == choice) return@VisibilityOptions
        val before = choice
        choice = option
        saving = true
        saveFailed = false
        scope.launch {
            if (!saveVisibility(playerId, option)) {
                choice = before
                saveFailed = true
            }
            saving = false
        }
    }
    if (saveFailed) ErrorText(R.string.visibility_error)
    Text(stringResource(R.string.settings_visibility_text), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
}

@Composable
private fun BlockedSection() {
    var players by remember { mutableStateOf<List<BlockedPlayerDto>?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var unblocking by remember { mutableStateOf<String?>(null) }
    var unblockFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(attempt) {
        loadFailed = false
        loadFailed = !succeeds { players = SafetyApi.blocked() }
    }

    SectionTitle(R.string.blocked_players, Modifier.padding(top = 16.dp))
    val list = players
    when {
        loadFailed -> LoadError { attempt++ }
        list == null -> CircularProgressIndicator(color = ChallengrYellow)
        list.isEmpty() -> Text(stringResource(R.string.blocked_none), color = Color.White.copy(alpha = 0.8f))
        else -> list.forEach { player ->
            Row(
                Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp)).padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    player.name, color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                TextButton(
                    {
                        unblocking = player.id
                        unblockFailed = false
                        scope.launch {
                            if (succeeds { SafetyApi.unblock(player.id) }) players = players?.filter { it.id != player.id }
                            else unblockFailed = true
                            unblocking = null
                        }
                    },
                    enabled = unblocking == null,
                ) { Text(stringResource(R.string.unblock), color = ChallengrYellow, fontWeight = FontWeight.Bold) }
            }
        }
    }
    if (unblockFailed) ErrorText(R.string.visibility_error)
}

/** Nach dem Löschen wechselt die App von selbst zum Login. */
@Composable
internal fun DeleteAccountSection() {
    var asking by remember { mutableStateOf(false) }
    GameButton(stringResource(R.string.delete_account), ChallengrRed) { asking = true }
    Text(stringResource(R.string.delete_account_text), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
    if (asking) DeleteAccountDialog { asking = false }
}

/** Bleibt während des Löschens und bei einem Fehler offen. */
@Composable
private fun DeleteAccountDialog(onClose: () -> Unit) {
    var deleting by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!deleting) onClose() },
        title = { Text(stringResource(R.string.delete_account_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.delete_account_warning))
                if (failed) ErrorText(R.string.delete_account_failed)
            }
        },
        confirmButton = {
            TextButton(
                {
                    deleting = true
                    failed = false
                    scope.launch {
                        failed = !succeeds { AuthManager.deleteAccount() }
                        deleting = false
                    }
                },
                enabled = !deleting,
            ) { Text(stringResource(if (deleting) R.string.deleting else R.string.delete_account_confirm), color = ChallengrYellow) }
        },
        dismissButton = { TextButton(onClose, enabled = !deleting) { Text(stringResource(R.string.cancel), color = Color.White) } },
    )
}
