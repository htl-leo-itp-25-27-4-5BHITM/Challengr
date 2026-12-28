package com.challengrapp.challengr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.logic.MapVisibility
import com.challengrapp.challengr.net.PlayerApi
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrGradient
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.launch

/** Überschrift, Erklärung und die drei Stufen, ohne Vorauswahl – im Onboarding und als einmalige Frage gleich. */
@Composable
fun VisibilityPage(selection: MapVisibility?, onSelect: (MapVisibility) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("👀", fontSize = 48.sp)
        Text(
            stringResource(R.string.visibility_title), fontSize = 22.sp, fontWeight = FontWeight.Black,
            color = Color.White, textAlign = TextAlign.Center,
        )
        Text(stringResource(R.string.visibility_text), fontSize = 15.sp, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center)
        VisibilityOptions(selection, onSelect = onSelect)
    }
}

/** Die drei Stufen, auch in den Einstellungen. */
@Composable
fun VisibilityOptions(selection: MapVisibility?, modifier: Modifier = Modifier, enabled: Boolean = true, onSelect: (MapVisibility) -> Unit) {
    Column(modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MapVisibility.entries.forEach { option ->
            val selected = option == selection
            val shape = RoundedCornerShape(16.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(Color.White.copy(alpha = if (selected) 0.2f else 0.1f))
                    .border(2.dp, if (selected) ChallengrYellow else Color.Transparent, shape)
                    .selectable(selected = selected, enabled = enabled, role = Role.RadioButton) { onSelect(option) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(option.emoji, fontSize = 24.sp)
                Column {
                    Text(stringResource(option.title), color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                    Text(stringResource(option.explanation), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                }
            }
        }
    }
}

/** Fehler beim Speichern. Steht direkt über dem Knopf, im Scrollbereich sähe man ihn auf kleinen Schirmen nicht. */
@Composable
fun VisibilityError() {
    Text(
        stringResource(R.string.visibility_error), color = ChallengrYellow, fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
    )
}

/** Gelber Hauptknopf; auch inaktiv lesbar. */
@Composable
fun yellowButtonColors() = ButtonDefaults.buttonColors(
    containerColor = ChallengrYellow, contentColor = ChallengrDark,
    disabledContainerColor = ChallengrYellow.copy(alpha = 0.55f), disabledContentColor = ChallengrDark,
)

/** Speichert die Wahl; true = der Server hat sie übernommen. */
suspend fun saveVisibility(playerId: String, choice: MapVisibility): Boolean =
    succeeds { PlayerApi.setVisibility(playerId, choice) }

/** Einmalige Frage an bestehende Spieler. Bis zur Antwort gilt ihre bisherige Einstellung. */
@Composable
fun VisibilityQuestion(playerId: String, onFinish: () -> Unit) {
    var selection by remember { mutableStateOf<MapVisibility?>(null) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().background(ChallengrGradient).safeDrawingPadding().padding(24.dp)) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
            VisibilityPage(selection) { selection = it }
        }
        Spacer(Modifier.height(12.dp))
        if (failed) {
            VisibilityError()
            Spacer(Modifier.height(12.dp))
        }
        Button(
            onClick = {
                val choice = selection ?: return@Button
                saving = true
                scope.launch {
                    failed = !saveVisibility(playerId, choice)
                    saving = false
                    if (!failed) onFinish()
                }
            },
            enabled = selection != null && !saving,
            colors = yellowButtonColors(),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Text(stringResource(R.string.visibility_save), fontWeight = FontWeight.Black, fontSize = 18.sp)
        }
    }
}
