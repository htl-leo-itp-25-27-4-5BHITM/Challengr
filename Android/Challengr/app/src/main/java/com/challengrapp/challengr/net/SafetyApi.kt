package com.challengrapp.challengr.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/** Gründe wie am Server (`PlayerReport.Reason`), Reihenfolge wie iOS. */
enum class ReportReason { BELEIDIGUNG, UNPASSENDER_NAME, BELAESTIGUNG, BETRUG, SONSTIGES }

@Serializable
data class BlockedPlayerDto(val id: String, val name: String)

@Serializable
data class ReportRequestDto(val reason: String, val comment: String? = null)

/** Melden und Blockieren. Der Server setzt Blockierungen überall durch: Karte, Herausfordern, Freundschaft, Emotes. */
object SafetyApi {
    const val MAX_COMMENT = 500

    suspend fun block(playerId: String) {
        Api.post("api/safety/blocks/$playerId", "")
    }

    suspend fun unblock(playerId: String) {
        Api.delete("api/safety/blocks/$playerId")
    }

    suspend fun blocked(): List<BlockedPlayerDto> = Api.json.decodeFromString(Api.get("api/safety/blocks"))

    suspend fun report(playerId: String, reason: ReportReason, comment: String) {
        Api.post("api/safety/reports/$playerId", reportBody(reason, comment))
    }

    fun reportBody(reason: ReportReason, comment: String): String =
        Api.json.encodeToString(ReportRequestDto(reason.name, comment.trim().take(MAX_COMMENT).ifEmpty { null }))
}
