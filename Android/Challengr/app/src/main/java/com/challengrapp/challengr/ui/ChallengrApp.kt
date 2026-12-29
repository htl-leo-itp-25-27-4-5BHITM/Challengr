package com.challengrapp.challengr.ui

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.challengrapp.challengr.auth.AuthManager
import com.challengrapp.challengr.auth.AuthPhase
import com.challengrapp.challengr.logic.MapVisibility
import com.challengrapp.challengr.map.MapScreen
import com.challengrapp.challengr.net.PlayerApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Ablauf wie iOS `ContentView`: Lade-Screen → Login → einmal Onboarding → Karte. */
@Composable
fun ChallengrApp() {
    val auth by AuthManager.state.collectAsStateWithLifecycle()
    val prefs = LocalContext.current.getSharedPreferences("app", Context.MODE_PRIVATE)
    // Je Spieler: Ein zweites Konto am selben Handy muss Alter und Datenschutz selbst bestätigen
    val doneKey = "onboardingDone.${auth.playerId}"
    var onboardingDone by remember(auth.playerId) { mutableStateOf(prefs.getBoolean(doneKey, false)) }

    LaunchedEffect(Unit) {
        if (AuthManager.state.value.phase == AuthPhase.RESTORING) AuthManager.restoreSession()
    }

    // Alle Bildschirme vor der Karte haben einen dunklen Verlauf
    var onMap by remember { mutableStateOf(false) }
    StatusBarIcons(dark = onMap)

    when {
        auth.phase == AuthPhase.RESTORING -> LoadingScreen(auth.offline)
        auth.phase != AuthPhase.LOGGED_IN || auth.playerId == null -> LoginScreen(auth)
        auth.ban != null -> BannedScreen(auth.ban!!)
        !onboardingDone -> OnboardingScreen(auth.playerId!!) {
            prefs.edit { putBoolean(doneKey, true) }
            onboardingDone = true
        }
        else -> {
            val playerId = auth.playerId!!
            // Bestehende Spieler einmal fragen, wer sie auf der Karte sieht
            // `null` = noch nicht bekannt: Die Karte bleibt zu, sonst ginge der Standort schon vor der Antwort raus
            val answeredKey = "visibilityAnswered.$playerId"
            var askVisibility by remember(playerId) { mutableStateOf(if (prefs.getBoolean(answeredKey, false)) false else null) }
            var offline by remember { mutableStateOf(false) }
            LaunchedEffect(playerId) {
                while (askVisibility == null) {
                    try {
                        askVisibility = MapVisibility.needsAnswer(PlayerApi.player(playerId))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        offline = true
                        delay(3_000)
                    }
                }
            }
            LaunchedEffect(askVisibility) { if (askVisibility == false) prefs.edit { putBoolean(answeredKey, true) } }
            when (askVisibility) {
                null -> LoadingScreen(offline)
                true -> VisibilityQuestion(playerId) { askVisibility = false }
                false -> MapScreen(playerId, auth.playerName) { onMap = it }
            }
        }
    }
}

/** Uhrzeit und Symbole oben: dunkel auf der hellen Karte, sonst weiß – unabhängig vom System-Design. */
@Composable
private fun StatusBarIcons(dark: Boolean) {
    val view = LocalView.current
    val config = LocalConfiguration.current
    // Android setzt die Symbole nach jedem dieser Wechsel zurück
    LaunchedEffect(dark, config.uiMode, config.densityDpi, config.fontScale, config.screenHeightDp) {
        // Über enableEdgeToEdge, weil das die Symbole später selbst noch einmal setzt
        val clear = android.graphics.Color.TRANSPARENT
        val style = if (dark) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear)
        (view.context as? ComponentActivity)?.enableEdgeToEdge(style, style)
    }
}
