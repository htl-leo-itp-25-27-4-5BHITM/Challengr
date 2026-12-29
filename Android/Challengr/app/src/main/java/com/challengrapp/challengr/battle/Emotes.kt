package com.challengrapp.challengr.battle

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
 * Emotes auf der Karte und im Battle. Android schickt nur Emojis; für Sticker vom iPhone liefert der Server ein Ersatz-Emoji mit.
 * Wer wem was schicken darf, entscheidet der Server (Blockierte, 1,5 s Abstand).
 */
class Emotes(private val ownId: String, private val scope: CoroutineScope, private val send: (JsonObject) -> Boolean) {
    data class Bubble(val emoji: String, val number: Int)

    private val _visible = MutableStateFlow(emptyMap<String, Bubble>())
    /** Gerade sichtbare Blasen je Spieler-ID, die eigene eingeschlossen */
    val visible: StateFlow<Map<String, Bubble>> = _visible
    private var count = 0

    /** `false` ohne Verbindung. */
    fun sendTo(playerId: String, emoji: String): Boolean {
        val sent = send(buildJsonObject { put("type", "send-emote"); put("toId", playerId); put("emoji", emoji) })
        if (sent) show(ownId, emoji)
        return sent
    }

    fun onMessage(json: JsonObject) {
        if (json.string("type") != "emote") return
        show(json.string("fromId") ?: return, json.string("emoji") ?: return)
    }

    private fun show(playerId: String, emoji: String) {
        val bubble = Bubble(emoji, ++count)
        _visible.update { it + (playerId to bubble) }
        scope.launch {
            delay(VISIBLE_MS)
            // Inzwischen eine neue Blase? Dann bleibt die stehen
            _visible.update { if (it[playerId] == bubble) it - playerId else it }
        }
    }

    companion object {
        const val VISIBLE_MS = 2_500L

        /** Erlaubt am Server (`GameSocket.EMOTES`); die häufigsten zuerst. */
        val CHOICES = listOf(
            "👋", "🔥", "😤", "💪", "👀", "🏆", "😂", "🥊", "😎", "🤝", "👏", "🙌", "😅", "🤔", "😱", "🥳", "🎉", "⚡", "🧠", "🏃", "👑", "🤯", "😴",
            "👍", "💯", "🎯", "🚀", "💥",
        )
    }
}
