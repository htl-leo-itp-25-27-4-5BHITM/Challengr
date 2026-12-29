package com.challengrapp.challengr.battle

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrYellow

val ChallengrGreen = Color(0xFF2E9E4F)
private val CardShape = RoundedCornerShape(24.dp)

/** Tipps abfangen, damit sie nicht zur Karte darunter durchgehen. */
@Composable
fun Modifier.catchTaps(onTap: () -> Unit): Modifier {
    val current by rememberUpdatedState(onTap)
    return pointerInput(Unit) { detectTapGestures { current() } }
}

/** Dunkle Spielkarte über der abgedunkelten Karte. `onOutside` = Tipp daneben (`null`: nichts passiert, die Karte darunter bekommt ihn auch nicht). */
@Composable
fun OverlayCard(onOutside: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).catchTaps { onOutside?.invoke() }.safeDrawingPadding().padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 340.dp).fillMaxWidth()
                .background(ChallengrDark, CardShape)
                .border(1.dp, Color.White.copy(alpha = 0.18f), CardShape)
                .catchTaps {}
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun GameButton(text: String, color: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val content = if (color == ChallengrYellow) ChallengrDark else Color.White
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), // zwei nebeneinander, auch bei großer Schrift
        colors = ButtonDefaults.buttonColors(
            containerColor = color, contentColor = content,
            disabledContainerColor = color.copy(alpha = color.alpha * 0.5f), disabledContentColor = content.copy(alpha = 0.7f),
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
        Text(text, fontWeight = FontWeight.Black, fontSize = 17.sp, textAlign = TextAlign.Center)
    }
}

/** Zurückhaltender Knopf (Ablehnen, Abbrechen, Aufgeben) */
val QuietButton = Color.White.copy(alpha = 0.16f)

/** Name in einer Zeile: lange („Trainings-Dummy“) erst kleiner, dann abgekürzt. */
@Composable
internal fun FittingName(name: String, size: TextUnit, minSize: TextUnit) = BasicText(
    name, maxLines = 1, overflow = TextOverflow.Ellipsis,
    style = LocalTextStyle.current.copy(color = Color.White, fontSize = size, fontWeight = FontWeight.Black, textAlign = TextAlign.Center),
    autoSize = TextAutoSize.StepBased(minFontSize = minSize, maxFontSize = size, stepSize = 0.5.sp),
)

@Composable
fun GameText(text: String, size: TextUnit = 16.sp, color: Color = Color.White, weight: FontWeight = FontWeight.Bold, modifier: Modifier = Modifier) {
    Text(text, color = color, fontSize = size, lineHeight = size * 1.25f, fontWeight = weight, textAlign = TextAlign.Center, modifier = modifier)
}
