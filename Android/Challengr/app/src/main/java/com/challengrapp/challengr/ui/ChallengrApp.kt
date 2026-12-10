package com.challengrapp.challengr.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.challengrapp.challengr.auth.AuthManager
import com.challengrapp.challengr.auth.AuthPhase
import com.challengrapp.challengr.map.MapScreen

/** Ablauf wie iOS `ContentView`: Lade-Screen → Login → einmal Onboarding → Karte. */
@Composable
fun ChallengrApp() {
    val auth by AuthManager.state.collectAsStateWithLifecycle()
    val prefs = LocalContext.current.getSharedPreferences("app", Context.MODE_PRIVATE)
    var onboardingDone by remember { mutableStateOf(prefs.getBoolean("onboardingDone", false)) }

    LaunchedEffect(Unit) {
        if (AuthManager.state.value.phase == AuthPhase.RESTORING) AuthManager.restoreSession()
    }

    when {
        auth.phase == AuthPhase.RESTORING -> LoadingScreen()
        auth.phase != AuthPhase.LOGGED_IN || auth.playerId == null -> LoginScreen(auth)
        !onboardingDone -> OnboardingScreen {
            prefs.edit { putBoolean("onboardingDone", true) }
            onboardingDone = true
        }
        else -> MapScreen(auth.playerId!!, auth.playerName)
    }
}
