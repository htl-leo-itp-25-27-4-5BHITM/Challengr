package com.challengrapp.challengr.net

import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import kotlin.math.min
import kotlin.math.pow

/**
 * Verbindung zu `/ws/game` (wie iOS `GameSocketService`): Login per Token beim Upgrade,
 * Nachrichten sind flaches JSON mit `type`. Ping alle 10 s (OkHttp), Neuverbindung mit 1, 2, 4 … 30 s Pause.
 */
object GameSocket {
    private val handler = Handler(Looper.getMainLooper())
    private var socket: WebSocket? = null
    private var wanted = false
    private var attempt = 0

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    private val _messages = MutableSharedFlow<JsonObject>(extraBufferCapacity = 64)
    val messages: SharedFlow<JsonObject> = _messages

    /**
     * Kommt nach jedem (Neu-)Verbinden vor allen Server-Nachrichten: Der Server liefert danach
     * offene Anfragen und laufende Battles neu.
     */
    const val OPENED_TYPE = "socket-opened"
    private val OPENED = JsonObject(mapOf("type" to JsonPrimitive(OPENED_TYPE)))

    fun connect() {
        wanted = true
        if (socket != null) return
        val request = Request.Builder().url(BackendConfig.gameWebSocketUrl).build()
        socket = Api.client.newWebSocket(request, Listener())
    }

    fun disconnect() {
        wanted = false
        handler.removeCallbacksAndMessages(null)
        socket?.close(1000, null)
        socket = null
        _connected.value = false
    }

    /** Nachricht schicken; `false`, wenn gerade keine Verbindung besteht. */
    fun send(message: JsonObject): Boolean = socket?.send(message.toString()) ?: false

    private fun scheduleReconnect() {
        socket = null
        _connected.value = false
        if (!wanted) return
        attempt = min(attempt + 1, 6)
        val delay = min(2.0.pow(attempt - 1), 30.0)
        handler.postDelayed({ if (wanted) connect() }, (delay * 1000).toLong())
    }

    private class Listener : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            handler.post {
                if (socket !== webSocket) return@post
                attempt = 0
                _connected.value = true
                _messages.tryEmit(OPENED)
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val message = try {
                Api.json.parseToJsonElement(text).jsonObject
            } catch (e: Exception) {
                Log.w("GameSocket", "Nachricht nicht lesbar: $text")
                return
            }
            handler.post { if (socket === webSocket) _messages.tryEmit(message) }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            handler.post { if (socket === webSocket) scheduleReconnect() }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            Log.w("GameSocket", "Verbindung verloren: ${t.message}")
            handler.post { if (socket === webSocket) scheduleReconnect() }
        }
    }
}
