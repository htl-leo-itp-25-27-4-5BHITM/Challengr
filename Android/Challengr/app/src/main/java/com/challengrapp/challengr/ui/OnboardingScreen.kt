package com.challengrapp.challengr.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.logic.MapVisibility
import com.challengrapp.challengr.net.BackendConfig
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrGradient
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.launch

private data class Step(val emoji: String, val title: Int, val text: Int)

private val steps = listOf(
    Step("📍", R.string.onboarding_nearby_title, R.string.onboarding_nearby_text),
    Step("⚡", R.string.onboarding_modes_title, R.string.onboarding_modes_text),
    Step("🏆", R.string.onboarding_trophies_title, R.string.onboarding_trophies_text),
)

/**
 * Einmal nach dem ersten Login (wie iOS `OnboardingView`): drei Erklär-Seiten,
 * dann Datenschutz + Alter ab 14 und wer den Spieler auf der Karte sieht – die letzten zwei Seiten kann man nicht überspringen.
 */
@Composable
fun OnboardingScreen(playerId: String, onFinish: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    var ageConfirmed by remember { mutableStateOf(false) }
    var visibility by remember { mutableStateOf<MapVisibility?>(null) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val privacyPage = steps.size
    val visibilityPage = privacyPage + 1

    Column(Modifier.fillMaxSize().background(ChallengrGradient).safeDrawingPadding().padding(24.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (page < privacyPage) {
                TextButton(onClick = { page = privacyPage }) {
                    Text(stringResource(R.string.onboarding_skip), color = Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.Bold)
                }
            }
        }
        Column(
            // Jede Seite beginnt oben, auch wenn die vorige gescrollt war
            Modifier.weight(1f).fillMaxWidth().verticalScroll(remember(page) { ScrollState(0) }),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (page < privacyPage) {
                val step = steps[page]
                Text(step.emoji, fontSize = 72.sp)
                Spacer(Modifier.height(24.dp))
                Text(stringResource(step.title), fontSize = 26.sp, fontWeight = FontWeight.Black, color = Color.White, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(step.text), fontSize = 17.sp, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center)
            } else if (page == privacyPage) {
                PrivacyPage(ageConfirmed) { ageConfirmed = it }
            } else {
                VisibilityPage(visibility) { visibility = it }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (failed) {
            VisibilityError()
            Spacer(Modifier.height(12.dp))
        }
        Button(
            onClick = {
                val choice = visibility
                if (page < visibilityPage) {
                    page++
                } else if (choice != null) {
                    saving = true
                    scope.launch {
                        failed = !saveVisibility(playerId, choice)
                        saving = false
                        if (!failed) onFinish()
                    }
                }
            },
            enabled = when (page) {
                privacyPage -> ageConfirmed
                visibilityPage -> visibility != null && !saving
                else -> true
            },
            colors = yellowButtonColors(),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Text(
                stringResource(if (page < visibilityPage) R.string.onboarding_next else R.string.onboarding_start),
                fontWeight = FontWeight.Black, fontSize = 18.sp,
            )
        }
    }
}

@Composable
private fun PrivacyPage(ageConfirmed: Boolean, onAgeChange: (Boolean) -> Unit) {
    val uriHandler = LocalUriHandler.current
    Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("🛡️", fontSize = 48.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        Text(
            stringResource(R.string.privacy_title), fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        listOf(
            "📍" to R.string.privacy_location,
            "🙈" to R.string.privacy_invisible,
            "📷" to R.string.privacy_sensors,
            "🗑️" to R.string.privacy_delete,
        ).forEach { (icon, text) ->
            Row(verticalAlignment = Alignment.Top) {
                Text(icon, fontSize = 20.sp)
                Spacer(Modifier.padding(start = 10.dp))
                Text(stringResource(text), color = Color.White, fontSize = 15.sp)
            }
        }
        TextButton(onClick = { uriHandler.openUri(BackendConfig.privacyPolicyUrl) }) {
            Text(stringResource(R.string.privacy_read), color = ChallengrYellow, fontWeight = FontWeight.Bold)
        }
        Row(
            Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
                .toggleable(ageConfirmed, role = Role.Checkbox, onValueChange = onAgeChange).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Checkbox(
                checked = ageConfirmed, onCheckedChange = null,
                colors = CheckboxDefaults.colors(checkedColor = ChallengrYellow, checkmarkColor = ChallengrDark, uncheckedColor = Color.White),
            )
            Text(stringResource(R.string.privacy_age), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
    }
}
