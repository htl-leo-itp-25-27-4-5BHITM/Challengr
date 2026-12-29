package com.challengrapp.challengr.battle

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.logic.Sticker
import com.challengrapp.challengr.ui.StickerImage
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrYellow

/** Auswahl zum Schicken: zuerst die eigenen Sticker mit Anzahl, dann die Emojis. */
@Composable
fun EmoteRow(stock: Map<Sticker, Int>, modifier: Modifier = Modifier, onEmoji: (String) -> Unit, onSticker: (Sticker) -> Unit) {
    val cell = Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(stock.filterValues { it > 0 }.toList(), key = { it.first.id }) { (sticker, count) ->
            val label = stringResource(R.string.sticker_send, sticker.label, count)
            Box(
                Modifier.size(52.dp, 48.dp).clip(CircleShape).clickable { onSticker(sticker) }
                    .clearAndSetSemantics { contentDescription = label; role = Role.Button; onClick { onSticker(sticker); true } },
                contentAlignment = Alignment.Center,
            ) {
                StickerImage(sticker, Modifier.size(46.dp))
                Text(
                    "$count", color = ChallengrDark, fontSize = 11.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.BottomEnd).background(ChallengrYellow, CircleShape).padding(horizontal = 5.dp),
                )
            }
        }
        items(Emotes.CHOICES) { emoji ->
            Box(cell.clickable(role = Role.Button) { onEmoji(emoji) }, contentAlignment = Alignment.Center) { Text(emoji, fontSize = 24.sp) }
        }
    }
}

/** Blase über einer Figur oder am Rand vom Battle. */
@Composable
fun EmoteBubble(bubble: Emotes.Bubble, emojiSize: TextUnit, stickerSize: Dp, modifier: Modifier = Modifier) {
    val live = modifier.semantics { liveRegion = LiveRegionMode.Polite }
    if (bubble.sticker != null) StickerImage(bubble.sticker, live.size(stickerSize), animated = true)
    else Text(bubble.emoji, live.background(Color.White, CircleShape).border(2.dp, ChallengrDark, CircleShape).padding(6.dp), fontSize = emojiSize)
}
