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

/** Ablauf wie iOS `ContentView`: Lade-Screen → Login → einmal Onboarding → Karte. */
@Composable
fun ChallengrApp() {
    val auth by AuthManager.state.collectAsStateWithLifecycle()
    val prefs = LocalContext.current.getSharedPreferences("app", Context.MODE_PRIVATE)
    var onboardingDone by remember { mutableStateOf(prefs.getBoolean("onboardingDone", false)) }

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
            prefs.edit { putBoolean("onboardingDone", true) }
            onboardingDone = true
        }
        else -> {
            val playerId = auth.playerId!!
            // Bestehende Spieler einmal fragen, wer sie auf der Karte sieht
            var askVisibility by remember(playerId) { mutableStateOf(false) }
            LaunchedEffect(playerId) {
                askVisibility = try {
                    MapVisibility.needsAnswer(PlayerApi.player(playerId))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false // ohne Netz beim nächsten Start
                }
            }
            if (askVisibility) {
                VisibilityQuestion(playerId) { askVisibility = false }
            } else {
                MapScreen(playerId, auth.playerName) { onMap = it }
            }
        }
    }
}

/** Uhrzeit und Symbole oben: dunkel auf der hellen Karte, sonst weiß – unabhängig vom System-Design. */
@Composable
private fun StatusBarIcons(dark: Boolean) {
    val view = LocalView.current
    // Auch nach einem Wechsel zwischen hellem und dunklem System neu setzen
    LaunchedEffect(dark, LocalConfiguration.current.uiMode) {
        // Über enableEdgeToEdge, weil das die Symbole später selbst noch einmal setzt
        val clear = android.graphics.Color.TRANSPARENT
        val style = if (dark) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear)
        (view.context as? ComponentActivity)?.enableEdgeToEdge(style, style)
    }
}
