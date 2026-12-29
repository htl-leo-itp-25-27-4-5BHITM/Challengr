package com.challengrapp.challengr.net

import com.challengrapp.challengr.logic.MapVisibility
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
    /** Eigenes Konto: genau; "nearby": gerundet (~100 m); fremdes Profil: null (Standortschutz) */
    val latitude: Double? = null,
    val longitude: Double? = null,
    val points: Int = 0,
    val rankName: String = "",
    /** Gewählte Spielfigur (z. B. "sir-brecht"); null bei Spielern ohne Wahl */
    val character: String? = null,
    val trophies: Int? = null,
    /** Persönlicher Rekord */
    val highestTrophies: Int = 0,
    /** Gewählte Stufe (`MapVisibility`), nur beim eigenen Konto; null = noch nie gefragt */
    val visibility: String? = null,
    /** Trägt das Kopfgeld (leuchtet rot auf der Karte) */
    val bounty: Boolean? = null,
    /** Volles Sticker-Album */
    val goldFrame: Boolean = false,
    /** Stufe der gewählten Figur, 1–10 */
    val characterLevel: Int = 1,
)

@Serializable
data class FriendDto(val playerId: String)

@Serializable
data class VisibilityRequestDto(val visibility: String, val invisible: Boolean)

@Serializable
private data class LoudnessBestDto(val bestLoudness: Double? = null)

/** Spieler anlegen, laden und Position schicken (wie iOS `PlayerLocationService`). */
object PlayerApi {
    suspend fun createPlayer(name: String, keycloakId: String): PlayerDto {
        val body = Api.json.encodeToString(PlayerRequestDto(name = name, keycloakId = keycloakId, latitude = 0.0, longitude = 0.0))
        return Api.json.decodeFromString(Api.post("api/players", body))
    }

    /** Der Server sucht um die gespeicherte eigene Position und schickt höchstens die 30 nächsten. */
    suspend fun nearby(radiusMeters: Double): List<PlayerDto> =
        Api.json.decodeFromString(Api.get("api/players/nearby?radius=$radiusMeters"))

    suspend fun friendIds(ownId: String): Set<String> =
        Api.json.decodeFromString<List<FriendDto>>(Api.get("api/friends/list?playerId=$ownId")).map { it.playerId }.toSet()

    suspend fun player(id: String): PlayerDto = Api.json.decodeFromString(Api.get("api/players/$id"))

    /**
     * Wer mich auf der Karte sieht. Kennt der Server die Stufe nicht, gilt das als Fehler;
     * "invisible" geht mit, damit ein älterer Server dann eher zu wenig als zu viel zeigt.
     */
    suspend fun setVisibility(id: String, choice: MapVisibility) {
        val body = Api.json.encodeToString(VisibilityRequestDto(choice.name, choice != MapVisibility.EVERYONE))
        val me: PlayerDto = Api.json.decodeFromString(Api.put("api/players/$id/visibility", body))
        if (me.visibility != choice.name) throw ApiException(200, "Sichtbarkeit nicht übernommen")
    }

    /** Lautester je gemessener Wert in dB, `null` ohne Rekord */
    suspend fun bestLoudness(id: String): Double? =
        Api.json.decodeFromString<LoudnessBestDto>(Api.get("api/players/$id/loudness-best")).bestLoudness

    /** Der Server behält nur den besseren Wert. */
    suspend fun saveLoudness(id: String, decibels: Double) {
        Api.put("api/players/$id/loudness-best", Api.json.encodeToString(LoudnessBestDto(decibels)))
    }

    /** Eigenes Konto endgültig löschen (Login und Spieldaten). Nochmal löschen ist für den Server kein Fehler. */
    suspend fun deleteOwnAccount() {
        Api.delete("api/players/me")
    }

    /** PUT: nur Position/Name schicken, keine Punkte */
    suspend fun updatePosition(id: String, name: String, latitude: Double, longitude: Double) {
        Api.put("api/players/$id", Api.json.encodeToString(PlayerRequestDto(id, name, null, latitude, longitude)))
    }
}
