package com.challengrapp.challengr.net

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
data class LeaderboardRowDto(
    val place: Int,
    val playerId: String,
    val name: String,
    val trophies: Int,
    val rankName: String = "",
    val character: String? = null,
    val me: Boolean = false,
    /** Trägt das Kopfgeld */
    val bounty: Boolean? = null,
)

/** Top 10 aller Spieler (`school`), Freunde samt einem selbst und der eigene Platz. */
@Serializable
data class LeaderboardDto(
    val school: List<LeaderboardRowDto>,
    val friends: List<LeaderboardRowDto>,
    val me: LeaderboardRowDto? = null,
    val totalPlayers: Int = 0,
) {
    /** Dann braucht es keine eigene Zeile unter der Liste. */
    val meIsInTop get() = school.any { it.me }
}

/** Eine Figur mit Freischalt-Stand; `requirement` wie `CharacterCatalog.Requirement` am Server. */
@Serializable
data class CharacterUnlockDto(
    val id: String,
    val requirement: String = "",
    val required: Int = 0,
    val progress: Int = 0,
    val unlocked: Boolean = false,
    val selected: Boolean = false,
)

/** Ein fertiges Battle aus dem eigenen Verlauf, neuestes zuerst. */
@Serializable
data class BattleHistoryDto(
    val id: Long,
    /** Ortszeit des Servers, z. B. `2026-12-29T18:03:11` */
    val createdAt: String,
    val challengeText: String = "",
    val opponentName: String = "",
    /** `null` bei Unentschieden oder Konflikt */
    val winnerName: String? = null,
    val pointsDelta: Int = 0,
    val won: Boolean = false,
    val mode: String? = null,
)

@Serializable
data class PlayerStatsDto(val totalChallenges: Int = 0, val wonChallenges: Int = 0) {
    val winRate get() = if (totalChallenges == 0) 0 else (wonChallenges * 100.0 / totalChallenges).roundToInt()
}

@Serializable
data class RankDto(val name: String, val min: Int)

/** Eigenes Profil und Rangliste. */
object ProfileApi {
    suspend fun leaderboard(): LeaderboardDto = Api.json.decodeFromString(Api.get("api/leaderboard"))

    suspend fun battles(playerId: String): List<BattleHistoryDto> = Api.json.decodeFromString(Api.get("api/players/$playerId/battles"))

    /** Auch für andere Spieler */
    suspend fun stats(playerId: String): PlayerStatsDto = Api.json.decodeFromString(Api.get("api/players/$playerId/stats"))

    /** Tage in Folge mit einem Battle */
    suspend fun streak(playerId: String): Int = Api.get("api/players/$playerId/streak").trim().toInt()

    suspend fun ranks(): List<RankDto> = Api.json.decodeFromString<List<RankDto>>(Api.get("api/ranks")).sortedBy { it.min }

    suspend fun characters(playerId: String): List<CharacterUnlockDto> =
        Api.json.decodeFromString(Api.get("api/players/$playerId/characters"))

    suspend fun selectCharacter(playerId: String, character: String): PlayerDto =
        Api.json.decodeFromString(Api.put("api/players/$playerId/character", Api.json.encodeToString(mapOf("character" to character))))

    /** Der Server prüft den Namen; bei 400 und 409 steht der Grund in `ApiException.reason`. */
    suspend fun rename(playerId: String, name: String): PlayerDto =
        Api.json.decodeFromString(Api.put("api/players/$playerId/name", Api.json.encodeToString(mapOf("name" to name))))
}
