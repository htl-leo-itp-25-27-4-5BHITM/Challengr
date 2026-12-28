package com.challengrapp.challengr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.battle.GameButton
import com.challengrapp.challengr.battle.GameText
import com.challengrapp.challengr.net.PlayerDto
import com.challengrapp.challengr.net.ReportReason
import com.challengrapp.challengr.net.SafetyApi
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Anfrage ohne Antwort; `false` bei Netz- oder Serverfehler. */
suspend fun succeeds(request: suspend () -> Unit): Boolean = try {
    request()
    true
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    false
}

/** „⋮“ an fremden Spielern: Melden oder Blockieren. */
@Composable
fun SafetyMenu(playerName: String, onReport: () -> Unit, onBlock: () -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton({ open = true }) {
            Icon(Icons.Default.MoreVert, stringResource(R.string.safety_options, playerName), tint = Color.White)
        }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.report)) }, { open = false; onReport() })
            DropdownMenuItem({ Text(stringResource(R.string.block)) }, { open = false; onBlock() })
        }
    }
}

/** Nachfrage vor dem Blockieren; bleibt bei einem Fehler offen. */
@Composable
fun BlockDialog(player: PlayerDto, onBlocked: () -> Unit, onClose: () -> Unit) {
    var sending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!sending) onClose() },
        title = { Text(stringResource(R.string.block_title, player.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.block_text))
                if (failed) ErrorText(R.string.block_failed)
            }
        },
        confirmButton = {
            TextButton(
                {
                    sending = true
                    failed = false
                    scope.launch {
                        failed = !succeeds { SafetyApi.block(player.id) }
                        sending = false
                        if (!failed) onBlocked()
                    }
                },
                enabled = !sending,
            ) { Text(stringResource(R.string.block), color = ChallengrYellow) }
        },
        dismissButton = { TextButton(onClose, enabled = !sending) { Text(stringResource(R.string.cancel), color = Color.White) } },
    )
}

/** Meldung mit Grund und optionalem Text, danach ein Danke im selben Blatt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportSheet(player: PlayerDto, onClose: () -> Unit) {
    var reason by remember { mutableStateOf(ReportReason.BELEIDIGUNG) }
    var comment by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ChallengrDark,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().imePadding().padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (sent) {
                Text("✅", fontSize = 44.sp)
                GameText(
                    stringResource(R.string.report_thanks), 18.sp, weight = FontWeight.Black,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                GameButton(stringResource(R.string.finish), ChallengrYellow, onClick = onClose)
                return@Column
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.report_title, player.name), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                Column(Modifier.selectableGroup()) {
                    ReportReason.entries.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(option == reason, role = Role.RadioButton) { reason = option },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(
                                option == reason, onClick = null,
                                colors = RadioButtonDefaults.colors(selectedColor = ChallengrYellow, unselectedColor = Color.White.copy(alpha = 0.6f)),
                            )
                            Text(stringResource(reasonText(option)), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    }
                }
                OutlinedTextField(
                    comment, { comment = it.take(SafetyApi.MAX_COMMENT) },
                    label = { Text(stringResource(R.string.report_comment)) },
                    placeholder = { Text(stringResource(R.string.report_comment_hint)) },
                    minLines = 2, maxLines = 5,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = ChallengrYellow,
                        focusedBorderColor = ChallengrYellow, focusedLabelColor = ChallengrYellow,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.5f), unfocusedLabelColor = Color.White.copy(alpha = 0.8f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.report_footer), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
            }
            if (failed) ErrorText(R.string.report_failed)
            GameButton(stringResource(R.string.report), ChallengrYellow, enabled = !sending) {
                sending = true
                failed = false
                scope.launch {
                    sent = succeeds { SafetyApi.report(player.id, reason, comment) }
                    failed = !sent
                    sending = false
                }
            }
        }
    }
}

@Composable
fun ErrorText(text: Int) {
    Text(
        stringResource(text), color = ChallengrYellow, fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

private fun reasonText(reason: ReportReason) = when (reason) {
    ReportReason.BELEIDIGUNG -> R.string.report_insult
    ReportReason.UNPASSENDER_NAME -> R.string.report_name
    ReportReason.BELAESTIGUNG -> R.string.report_harassment
    ReportReason.BETRUG -> R.string.report_cheating
    ReportReason.SONSTIGES -> R.string.report_other
}
