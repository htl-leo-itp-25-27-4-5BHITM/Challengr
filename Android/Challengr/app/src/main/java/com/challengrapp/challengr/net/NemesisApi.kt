package com.challengrapp.challengr.net

import kotlinx.serialization.Serializable

/** Erzfeind: der Gegner mit den meisten Battles (ab 3), mit Bilanz aus eigener Sicht. */
@Serializable
data class NemesisDto(val playerId: String, val name: String, val wins: Int = 0, val losses: Int = 0)

object NemesisApi {
    /** `null` ohne Erzfeind (204, leere Antwort) */
    suspend fun load(): NemesisDto? = Api.get("api/nemesis").takeIf { it.isNotBlank() }?.let { Api.json.decodeFromString(it) }
}
