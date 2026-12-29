package com.challengrapp.challengr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.challengrapp.challengr.R
import com.challengrapp.challengr.auth.AuthManager
import com.challengrapp.challengr.auth.BanInfo
import com.challengrapp.challengr.battle.GameButton
import com.challengrapp.challengr.battle.QuietButton
import com.challengrapp.challengr.ui.theme.ChallengrGradient
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Gesperrtes Konto: bis wann und warum. Fragt jede Minute nach und geht von selbst weg, wenn die Sperre vorbei ist. */
@Composable
fun BannedScreen(ban: BanInfo) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                succeeds { AuthManager.checkBan() }
                delay(60_000)
            }
        }
    }
    Column(
        Modifier.fillMaxSize().background(ChallengrGradient).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(R.string.banned_title), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
        val until = ban.until
        when {
            until == null -> {}
            // Dauerhaft trägt das Dashboard als viele Jahre ein
            until.isAfter(Instant.now().plus(Duration.ofDays(365))) -> BanText(stringResource(R.string.banned_forever))
            else -> BanText(
                stringResource(
                    R.string.banned_until,
                    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, FormatStyle.SHORT).format(until.atZone(ZoneId.systemDefault())),
                )
            )
        }
        if (ban.reason.isNotBlank()) BanText(stringResource(R.string.banned_reason, ban.reason))
        GameButton(stringResource(R.string.logout), QuietButton, Modifier.padding(top = 24.dp)) { AuthManager.logout() }
        DeleteAccountSection()
    }
}

@Composable
private fun BanText(text: String) = Text(text, color = Color.White, fontSize = 17.sp, textAlign = TextAlign.Center)
