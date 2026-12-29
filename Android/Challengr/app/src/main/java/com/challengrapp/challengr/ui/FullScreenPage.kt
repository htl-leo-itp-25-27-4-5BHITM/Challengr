package com.challengrapp.challengr.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.battle.GameButton
import com.challengrapp.challengr.battle.QuietButton
import com.challengrapp.challengr.battle.catchTaps
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrGradient

/** Seite über der Karte (Einstellungen, Profil, Rangliste): Titel, Schließen, darunter der Inhalt. */
@Composable
fun FullScreenPage(title: Int, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onClose)
    // Der Verlauf ist leicht durchsichtig, darunter läge sonst die Karte
    Column(Modifier.fillMaxSize().background(ChallengrDark).background(ChallengrGradient).catchTaps {}.safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(title), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.semantics { heading() },
            )
            IconButton(onClose) { Icon(Icons.Default.Close, stringResource(R.string.close), tint = Color.White) }
        }
        content()
    }
}

@Composable
fun LoadError(onRetry: () -> Unit) {
    ErrorText(R.string.settings_load_failed)
    GameButton(stringResource(R.string.retry), QuietButton, onClick = onRetry)
}

/** Eingabefeld: Rot sähe beim Tippen wie ein Fehler aus */
@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = ChallengrYellow,
    focusedBorderColor = ChallengrYellow, focusedLabelColor = ChallengrYellow,
    unfocusedBorderColor = Color.White.copy(alpha = 0.5f), unfocusedLabelColor = Color.White.copy(alpha = 0.8f),
)
