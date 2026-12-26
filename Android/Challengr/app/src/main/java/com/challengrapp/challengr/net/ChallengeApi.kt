package com.challengrapp.challengr.net

import kotlinx.serialization.Serializable

/** Wählbare Challenge; `text` und `category` immer auf Deutsch. */
@Serializable
data class ChallengeDto(val id: Long, val text: String, val category: String)

object ChallengeApi {
    /** Kategorie wie am Server: "iPhone" (gemessen), "Mutprobe", "Customer". */
    suspend fun category(name: String): List<ChallengeDto> = Api.json.decodeFromString(Api.get("api/challenges/$name"))
}
