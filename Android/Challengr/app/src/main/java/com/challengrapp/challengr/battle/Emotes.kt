package com.challengrapp.challengr.battle

import com.challengrapp.challengr.logic.Sticker
import com.challengrapp.challengr.net.StickerStockDto
import com.challengrapp.challengr.net.int
import com.challengrapp.challengr.net.string
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Emotes auf der Karte und im Battle: Emojis und gesammelte Sticker. Jeder Sticker lässt sich nur so oft schicken, wie man ihn hat.
 * Wer wem was schicken darf, entscheidet der Server (Blockierte, 1,5 s Abstand); er zählt auch den Bestand.
 */
class Emotes(private val ownId: String, private val scope: CoroutineScope, private val send: (JsonObject) -> Boolean) {
    data class Bubble(val emoji: String, val sticker: Sticker?, val number: Int)

    private val _visible = MutableStateFlow(emptyMap<String, Bubble>())
    /** Gerade sichtbare Blasen je Spieler-ID, die eigene eingeschlossen */
    val visible: StateFlow<Map<String, Bubble>> = _visible
    private val _stock = MutableStateFlow(emptyMap<Sticker, Int>())
    /** So oft lässt sich jeder Sticker noch schicken */
    val stock: StateFlow<Map<Sticker, Int>> = _stock
    private var count = 0

    /** `false` ohne Verbindung. Mit `battleId` nur an den Gegner in diesem Battle. */
    fun sendTo(playerId: String, emoji: String, battleId: Long? = null): Boolean = send(playerId, emoji, null, battleId)

    /** Der neue Bestand kommt vom Server, wenn der Sticker angekommen ist. */
    fun sendTo(playerId: String, sticker: Sticker, battleId: Long? = null): Boolean = send(playerId, null, sticker, battleId)

    private fun send(playerId: String, emoji: String?, sticker: Sticker?, battleId: Long?): Boolean {
        val sent = send(buildJsonObject {
            put("type", "send-emote")
            put("toId", playerId)
            emoji?.let { put("emoji", it) }
            sticker?.let { put("sticker", it.id) }
            battleId?.let { put("battleId", it) }
        })
        if (sent) show(ownId, emoji.orEmpty(), sticker)
        return sent
    }

    fun setStock(entries: List<StickerStockDto>) {
        _stock.value = entries.mapNotNull { entry -> Sticker.from(entry.stickerId)?.let { it to entry.count } }.toMap()
    }

    fun onMessage(json: JsonObject) {
        when (json.string("type")) {
            "emote" -> show(json.string("fromId") ?: return, json.string("emoji") ?: return, Sticker.from(json.string("sticker")))
            "sticker-stock" -> {
                val sticker = Sticker.from(json.string("sticker")) ?: return
                val left = json.int("count") ?: return
                _stock.update { it + (sticker to left) }
            }
        }
    }

    private fun show(playerId: String, emoji: String, sticker: Sticker?) {
        val bubble = Bubble(emoji, sticker, ++count)
        _visible.update { it + (playerId to bubble) }
        scope.launch {
            delay(if (sticker == null) VISIBLE_MS else STICKER_MS)
            // Inzwischen eine neue Blase? Dann bleibt die stehen
            _visible.update { if (it[playerId] == bubble) it - playerId else it }
        }
    }

    companion object {
        const val VISIBLE_MS = 2_500L
        /** Eine Runde der bewegten Sticker */
        const val STICKER_MS = 3_000L

        /** Erlaubt am Server (`GameSocket.EMOTES`); die häufigsten zuerst. */
        val CHOICES = listOf(
            "👋", "🔥", "😤", "💪", "👀", "🏆", "😂", "🥊", "😎", "🤝", "👏", "🙌", "😅", "🤔", "😱", "🥳", "🎉", "⚡", "🧠", "🏃", "👑", "🤯", "😴",
            "👍", "💯", "🎯", "🚀", "💥",
        )
    }
}
