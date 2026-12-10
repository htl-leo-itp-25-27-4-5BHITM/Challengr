package com.challengrapp.challengr.net

import kotlinx.serialization.Serializable

@Serializable
data class PlayerRequestDto(
    val id: String? = null,
    val name: String,
    val keycloakId: String? = null,
    val latitude: Double,
    val longitude: Double,
)

@Serializable
data class PlayerDto(
    val id: String,
    val name: String,
    /** Eigenes Konto: genau; "nearby": gerundet (~50 m); fremdes Profil: null (Standortschutz) */
    val latitude: Double? = null,
    val longitude: Double? = null,
    val points: Int = 0,
    val rankName: String = "",
    /** Gewählte Spielfigur (z. B. "sir-brecht"); null bei Spielern ohne Wahl */
    val character: String? = null,
    val trophies: Int? = null,
)

/** Spieler anlegen, laden und Position schicken (wie iOS `PlayerLocationService`). */
object PlayerApi {
    suspend fun createPlayer(name: String, keycloakId: String): PlayerDto {
        val body = Api.json.encodeToString(PlayerRequestDto(name = name, keycloakId = keycloakId, latitude = 0.0, longitude = 0.0))
        return Api.json.decodeFromString(Api.post("api/players", body))
    }

    suspend fun player(id: String): PlayerDto = Api.json.decodeFromString(Api.get("api/players/$id"))

    /** PUT: nur Position/Name schicken, keine Punkte */
    suspend fun updatePosition(id: String, name: String, latitude: Double, longitude: Double) {
        Api.put("api/players/$id", Api.json.encodeToString(PlayerRequestDto(id, name, null, latitude, longitude)))
    }
}
