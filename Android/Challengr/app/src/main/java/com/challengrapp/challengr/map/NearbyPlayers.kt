package com.challengrapp.challengr.map

import android.util.Log
import com.challengrapp.challengr.net.GameSocket
import com.challengrapp.challengr.net.PlayerApi
import com.challengrapp.challengr.net.PlayerDto
import com.challengrapp.challengr.net.string
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Spieler in der Nähe laden: alle 4 s, nach einer Bewegungsmeldung vom Server sofort (höchstens alle 2 s). Wie iOS. */
object NearbyPlayers {
    const val RADIUS_METERS = 200.0
    private const val POLL_MS = 4_000L
    private const val MIN_GAP_MS = 2_000L

    /** Läuft, bis der Aufrufer abbricht. Bei einem Netzfehler bleibt der letzte Stand stehen. */
    suspend fun poll(ownId: String, onUpdate: (List<PlayerDto>) -> Unit): Unit = coroutineScope {
        val moved = Channel<Unit>(Channel.CONFLATED)
        launch {
            GameSocket.messages.collect { if (it.string("type") == "player-position-updated") moved.trySend(Unit) }
        }
        while (true) {
            try {
                onUpdate(PlayerApi.nearby(RADIUS_METERS).filter { it.id != ownId && it.latitude != null && it.longitude != null })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("NearbyPlayers", "Laden fehlgeschlagen: ${e.message}")
            }
            delay(MIN_GAP_MS)
            withTimeoutOrNull(POLL_MS - MIN_GAP_MS) { moved.receive() }
        }
    }
}
