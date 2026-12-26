package com.challengrapp.challengr.net

import kotlinx.serialization.Serializable

/** Wie viele gewertete Liga-Battles ein Paar heute noch hat (0 = das nächste zählt nicht). */
@Serializable
data class RatedLeftDto(val left: Int, val limit: Int)

object LeagueApi {
    suspend fun ratedLeft(opponentId: String): RatedLeftDto = Api.json.decodeFromString(Api.get("api/league/rated-left/$opponentId"))
}
