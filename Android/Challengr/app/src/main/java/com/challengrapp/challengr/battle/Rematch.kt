package com.challengrapp.challengr.battle

import com.challengrapp.challengr.logic.BattleMode

/** Gegen wen und womit es noch einmal geht: gleicher Gegner, gleiche Spielart, im Friendly dieselbe Challenge (wie iOS `RematchTarget`). */
data class RematchTarget(
    val opponentId: String,
    val mode: BattleMode,
    /** Nur im Friendly gesetzt. In der Liga wählt der Server. */
    val challengeId: Long?,
) {
    /** Beide tippen gleichzeitig: Der Server lässt nur eine Anfrage zu. Will der andere genau dasselbe, gilt sie als angenommen. */
    fun matches(request: BattleInfo) =
        request.opponentId == opponentId && request.mode == mode && (challengeId == null || challengeId == request.challengeId)
}

/** Daraus wurde nichts; steht im Ergebnis statt oben auf der Karte. */
data class RematchNotice(val notice: Notice, val canRetry: Boolean)

/** Was unten im Ergebnis-Bildschirm steht. */
sealed interface RematchPhase {
    data object Idle : RematchPhase
    /** Abgeschickt, der Server hat noch nicht geantwortet */
    data object Sending : RematchPhase
    /** Der Gegner hat die Anfrage und überlegt */
    data object Waiting : RematchPhase
    data class Incoming(val battle: BattleInfo) : RematchPhase
    data class Closed(val notice: RematchNotice) : RematchPhase
}

/** `null` = keine Revanche möglich. Eine Anfrage des Gegners geht vor, dann die eigene, dann die letzte Absage. */
val BattleState.rematchPhase: RematchPhase?
    get() {
        val target = result?.rematch ?: return null
        return when {
            incoming?.opponentId == target.opponentId -> RematchPhase.Incoming(incoming)
            outgoing?.opponentId == target.opponentId -> RematchPhase.Waiting
            rematchSent -> RematchPhase.Sending
            rematchNotice != null -> RematchPhase.Closed(rematchNotice)
            else -> RematchPhase.Idle
        }
    }
