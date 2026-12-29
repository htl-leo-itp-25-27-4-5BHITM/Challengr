package com.challengrapp.challengr.ui

import android.animation.ValueAnimator
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import com.challengrapp.challengr.logic.Sticker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Sticker-Bild. Seltene bewegen sich mit `animated` (ab Android 9, nicht bei ausgeschalteten Animationen), sonst steht das Bild. */
@Composable
fun StickerImage(sticker: Sticker, modifier: Modifier = Modifier, animated: Boolean = false) {
    val context = LocalContext.current
    val moving by produceState<Drawable?>(null, sticker, animated) {
        val file = sticker.animation
        value = if (animated && file != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && ValueAnimator.areAnimatorsEnabled()) {
            withContext(Dispatchers.IO) { runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.resources, file)) }.getOrNull() }
        } else null
    }
    val drawable = moving
    if (drawable == null) {
        Image(painterResource(sticker.image), sticker.label, modifier)
    } else {
        AndroidView(
            { ImageView(it) }, modifier.semantics { contentDescription = sticker.label },
            update = { view ->
                if (view.drawable !== drawable) view.setImageDrawable(drawable)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) (drawable as? AnimatedImageDrawable)?.start()
            },
        )
    }
}
