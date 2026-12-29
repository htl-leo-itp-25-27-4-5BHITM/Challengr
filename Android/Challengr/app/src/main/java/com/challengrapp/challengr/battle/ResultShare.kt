package com.challengrapp.challengr.battle

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withRotation
import androidx.core.graphics.withScale
import com.challengrapp.challengr.R
import com.challengrapp.challengr.logic.GameCharacter
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrRed
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Inhalt des Bildes zum Teilen (wie iOS `ResultShareContent`). Der Name des Gegners fehlt mit Absicht: Viele Spieler sind
 * minderjährig, und das Bild landet außerhalb der App. Zu sehen ist nur seine Figur.
 */
data class ResultShareContent(
    val outcome: Outcome,
    val title: String,
    val modeText: String,
    val ownName: String,
    val ownCharacter: GameCharacter,
    val opponentCharacter: GameCharacter,
    /** `null`, wenn es um keine Trophäen ging */
    val trophies: Int?,
    val ownValue: String?,
    val opponentValue: String?,
)

/** Trophäen fürs Bild: nur aus einem gewerteten Liga-Battle und nur, wenn sich etwas geändert hat. */
val BattleResult.shareTrophies: Int? get() = trophyDelta.takeIf { mode.isRanked && rated != false && it != 0 }

object ResultShare {
    private const val WIDTH = 1080
    private const val HEIGHT = 1350
    private val black = Typeface.create("sans-serif-black", Typeface.NORMAL)

    /** Bild zeichnen und das Teilen-Fenster von Android öffnen. */
    suspend fun share(context: Context, content: ResultShareContent) {
        val file = withContext(Dispatchers.IO) {
            File(context.cacheDir, "share").apply { mkdirs() }.resolve("Challengr.png").also { file ->
                file.outputStream().use { draw(context, content).compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri) // Vorschau im Teilen-Fenster
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, null))
    }

    private fun draw(context: Context, c: ResultShareContent): Bitmap {
        val bitmap = createBitmap(WIDTH, HEIGHT)
        val canvas = Canvas(bitmap)
        val accent = if (c.outcome == Outcome.WIN || c.outcome == Outcome.DRAW) ChallengrYellow else ChallengrRed
        background(canvas, accent)

        // Trophäen hier oben: Zwischen den Figuren verdeckt sie sonst ein hoher Helm
        val trophies = c.trophies?.let { " · %+d 🏆".format(it) }.orEmpty()
        text(canvas, c.modeText + trophies, WIDTH / 2f, 120f, 42f, Color.White.copy(alpha = 0.85f), WIDTH - 120f)
        canvas.withRotation(-3f, WIDTH / 2f, 230f) {
            text(this, c.title, WIDTH / 2f, 270f, 138f, if (c.outcome == Outcome.DRAW) Color.White else accent, WIDTH - 120f, glow = accent)
        }

        // Verlierer zuerst: Der Sieger steht vorne
        val sides = listOf(true, false).sortedByDescending { own -> c.loses(own) }
        sides.forEach { own -> figure(context, canvas, c, own) }
        listOf(true, false).forEach { own -> caption(context, canvas, c, own) }
        footer(context, canvas)
        return bitmap
    }

    private fun ResultShareContent.wins(own: Boolean) = outcome == if (own) Outcome.WIN else Outcome.LOSS
    private fun ResultShareContent.loses(own: Boolean) = outcome == if (own) Outcome.LOSS else Outcome.WIN
    private fun centerX(own: Boolean) = if (own) 300f else 780f

    private fun background(canvas: Canvas, accent: Color) {
        canvas.drawColor(ChallengrDark.toArgb())
        val paint = Paint()
        paint.shader = LinearGradient(
            0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(),
            intArrayOf(0xFF140009.toInt(), 0xFF2E0514.toInt(), ChallengrRed.copy(alpha = 0.6f).toArgb()), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
        paint.shader = RadialGradient(
            WIDTH / 2f, HEIGHT * 0.42f, 810f, accent.copy(alpha = 0.42f).toArgb(), accent.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
    }

    private fun figure(context: Context, canvas: Canvas, c: ResultShareContent, own: Boolean) {
        val loses = c.loses(own)
        val size = (if (loses) 435f else 570f) + if (c.ownValue == null) 105f else 0f
        val bottom = if (c.ownValue == null) 1060f else 940f
        val x = centerX(own)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (loses) {
            paint.alpha = 217
            paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.55f) })
        }
        val picture = BitmapFactory.decodeResource(context.resources, (if (own) c.ownCharacter else c.opponentCharacter).figure)
        // Die eigene Figur steht links und schaut gespiegelt zum Gegner
        canvas.withScale(if (own) -1f else 1f, 1f, x, 0f) {
            drawBitmap(picture, null, RectF(x - size / 2, bottom - size, x + size / 2, bottom), paint)
        }
    }

    private fun caption(context: Context, canvas: Canvas, c: ResultShareContent, own: Boolean) {
        val x = centerX(own)
        val value = if (own) c.ownValue else c.opponentValue
        val y = if (c.ownValue == null) 1130f else 1010f
        val name = (if (c.wins(own)) "👑 " else "") + if (own) c.ownName else context.getString(R.string.share_opponent)
        val paint = textPaint(51f, if (c.wins(own)) ChallengrYellow else Color.White).fitTo(name, 380f)
        val half = paint.measureText(name) / 2 + 30f
        canvas.drawRoundRect(
            RectF(x - half, y - 60f, x + half, y + 24f), 42f, 42f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.Black.copy(alpha = 0.55f).toArgb() },
        )
        canvas.drawText(name, x, y, paint)
        if (value != null) text(canvas, value, x, 1125f, 72f, if (c.wins(own)) Color(0xFF63D98A) else Color.White, 440f)
    }

    private fun footer(context: Context, canvas: Canvas) {
        val logo = BitmapFactory.decodeResource(context.resources, R.drawable.app_logo)
        canvas.drawBitmap(logo, null, RectF(60f, 1215f, 150f, 1305f), Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.drawText("CHALLENGR", 174f, 1277f, textPaint(48f, Color.White).apply { textAlign = Paint.Align.LEFT; letterSpacing = 0.08f })
        val dare = context.getString(R.string.share_dare)
        canvas.drawText(dare, 1020f, 1277f, textPaint(48f, ChallengrYellow).fitTo(dare, 430f).apply { textAlign = Paint.Align.RIGHT })
    }

    private fun text(canvas: Canvas, text: String, x: Float, y: Float, size: Float, color: Color, maxWidth: Float, glow: Color? = null) {
        val paint = textPaint(size, color).fitTo(text, maxWidth)
        glow?.let { paint.setShadowLayer(42f, 0f, 0f, it.copy(alpha = 0.7f).toArgb()) }
        canvas.drawText(text, x, y, paint)
    }

    private fun textPaint(size: Float, color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = black
        textSize = size
        this.color = color.toArgb()
        textAlign = Paint.Align.CENTER
    }

    /** Zu breiter Text wird kleiner statt abgeschnitten. */
    private fun Paint.fitTo(text: String, maxWidth: Float) = apply {
        val width = measureText(text)
        if (width > maxWidth) textSize *= maxWidth / width
    }
}
