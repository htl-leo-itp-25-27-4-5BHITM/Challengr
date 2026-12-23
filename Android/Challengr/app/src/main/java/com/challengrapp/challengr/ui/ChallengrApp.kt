package com.challengrapp.challengr.ui

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.edit
import androidx.core.view.WindowCompat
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
        auth.phase == AuthPhase.RESTORING -> LoadingScreen()
        auth.phase != AuthPhase.LOGGED_IN || auth.playerId == null -> LoginScreen(auth)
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
                DisposableEffect(Unit) {
                    onMap = true
                    onDispose { onMap = false }
                }
                MapScreen(playerId, auth.playerName)
            }
        }
    }
}

/** Uhrzeit und Symbole oben: dunkel auf der hellen Karte, sonst weiß – unabhängig vom System-Design. */
@Composable
private fun StatusBarIcons(dark: Boolean) {
    val view = LocalView.current
    LaunchedEffect(dark) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = dark
    }
}
