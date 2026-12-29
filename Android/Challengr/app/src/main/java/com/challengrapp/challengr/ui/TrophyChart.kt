package com.challengrapp.challengr.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.logic.TrophyPoint
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlin.math.roundToInt

/** Trophäenverlauf im Profil. Antippen oder Ziehen zeigt oben den Stand an diesem Tag. */
@Composable
internal fun TrophyChart(points: List<TrophyPoint>) {
    var picked by remember(points) { mutableStateOf<Int?>(null) }
    val shown = points[picked ?: points.lastIndex]
    val min = points.minOf { it.trophies }
    val max = points.maxOf { it.trophies }
    val summary = stringResource(R.string.trophy_chart_summary, points.first().trophies, points.last().trophies)
    fun index(x: Float, width: Int, pad: Float) = ((x - pad) / (width - 2 * pad) * points.lastIndex).roundToInt().coerceIn(points.indices)

    Column(
        Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp)).padding(12.dp)
            .semantics(mergeDescendants = true) { contentDescription = summary },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("${dayText(shown.day)} · ${shown.trophies} 🏆", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                AxisText("$max")
                if (min != max) AxisText("$min")
            }
            Canvas(
                Modifier.weight(1f).fillMaxHeight()
                    .pointerInput(points) { detectTapGestures { picked = index(it.x, size.width, 8.dp.toPx()) } }
                    .pointerInput(points) { detectHorizontalDragGestures { change, _ -> picked = index(change.position.x, size.width, 8.dp.toPx()) } }
            ) {
                val pad = 8.dp.toPx()
                fun at(i: Int) = Offset(
                    pad + (size.width - 2 * pad) * i / points.lastIndex,
                    pad + (size.height - 2 * pad) * if (min == max) 0f else (max - points[i].trophies).toFloat() / (max - min),
                )
                listOf(pad, size.height - pad).forEach { drawLine(Color.White.copy(alpha = 0.15f), Offset(0f, it), Offset(size.width, it), 1.dp.toPx()) }
                picked?.let { drawLine(Color.White.copy(alpha = 0.4f), Offset(at(it).x, 0f), Offset(at(it).x, size.height), 1.dp.toPx()) }
                val line = Path().apply { points.indices.forEach { i -> at(i).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
                drawPath(line, ChallengrYellow, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(ChallengrYellow, 5.dp.toPx(), at(picked ?: points.lastIndex))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            AxisText(dayText(points.first().day))
            AxisText(dayText(points.last().day))
        }
    }
}

@Composable
private fun AxisText(text: String) = Text(text, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)

@Composable
private fun dayText(day: String?) = day?.let(::shortDay) ?: stringResource(R.string.trophy_chart_start)

/** `2026-12-29…` → `29.12.` */
internal fun shortDay(date: String) = date.take(10).split("-").let { if (it.size == 3) "${it[2].toInt()}.${it[1].toInt()}." else "" }
