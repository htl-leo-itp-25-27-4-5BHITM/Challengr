package com.challengrapp.challengr.map

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.challengrapp.challengr.logic.GameCharacter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/** Sprite-Sheets der Figuren, einmal geladen und dann im Speicher. */
object FigureSprites {
    /** Normale Bildhöhe; höhere Sheets (Merlos Hut) werden größer gezeichnet statt gestaucht */
    const val REFERENCE_HEIGHT = 217f
    private val cache = ConcurrentHashMap<GameCharacter, ImageBitmap>()

    fun cached(character: GameCharacter): ImageBitmap? = cache[character]

    suspend fun load(context: Context, character: GameCharacter): ImageBitmap = cache[character] ?: withContext(Dispatchers.IO) {
        cache.getOrPut(character) { BitmapFactory.decodeResource(context.resources, character.mapSheet).asImageBitmap() }
    }
}

@Composable
fun rememberFigure(character: GameCharacter): State<ImageBitmap?> {
    val context = LocalContext.current
    return produceState(FigureSprites.cached(character), character) { value = FigureSprites.load(context, character) }
}

/** Ein Bild der Animation, Füße mittig auf `feet`; `height` gilt für normal große Figuren. */
fun DrawScope.drawFigure(sheet: ImageBitmap, frame: Int, feet: Offset, height: Float) {
    val w = sheet.width / GameCharacter.SHEET_FRAMES
    val scale = height / FigureSprites.REFERENCE_HEIGHT
    val size = IntSize((w * scale).roundToInt(), (sheet.height * scale).roundToInt())
    drawImage(
        sheet,
        srcOffset = IntOffset(frame % GameCharacter.SHEET_FRAMES * w, 0),
        srcSize = IntSize(w, sheet.height),
        dstOffset = IntOffset((feet.x - size.width / 2f).roundToInt(), (feet.y - size.height).roundToInt()),
        dstSize = size,
        filterQuality = FilterQuality.Medium,
    )
}

/** Figur im Kreis mit Rangfarbe, für Popup und Anfragen. */
@Composable
fun FigureBadge(character: GameCharacter, ring: Color, size: Dp, modifier: Modifier = Modifier) {
    val sheet by rememberFigure(character)
    Canvas(
        modifier.size(size).clip(CircleShape).background(Color(0xFFF7E7C6)).border(4.dp, ring, CircleShape).padding(4.dp)
    ) {
        sheet?.let { drawFigure(it, 0, Offset(this.size.width / 2, this.size.height * 0.96f), this.size.height * 0.86f) }
    }
}
