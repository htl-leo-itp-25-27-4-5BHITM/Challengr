package com.challengrapp.challengr.net

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Serializable
data class QuestTaskDto(
    val id: String,
    /** Deutscher Text vom Server, siehe `ServerText` */
    val title: String,
    val target: Int,
    val progress: Int = 0,
    val coins: Int = 0,
    val claimed: Boolean = false,
    /** Bringt beim Abholen zusätzlich einen Sticker */
    val sticker: Boolean = false,
) {
    val done get() = progress >= target
    val claimable get() = done && !claimed
}

@Serializable
data class QuestEventDto(
    val id: String,
    val title: String,
    val subtitle: String = "",
    /** Letzter Tag, z. B. „2027-01-06“ (Wiener Zeit) */
    val endsOn: String,
    val active: Boolean = false,
    val rewardCharacter: String? = null,
    val rewardCoins: Int = 0,
    val tasks: List<QuestTaskDto> = emptyList(),
    val completed: Boolean = false,
    val claimed: Boolean = false,
) {
    val claimable get() = completed && !claimed
    /** Das Event läuft bis Mitternacht nach dem letzten Tag. */
    val end: Instant get() = LocalDate.parse(endsOn).plusDays(1).atStartOfDay(ZoneId.of("Europe/Vienna")).toInstant()
}

@Serializable
data class QuestBoardDto(
    val coins: Int = 0,
    val resetsAt: String,
    val daily: List<QuestTaskDto> = emptyList(),
    val events: List<QuestEventDto> = emptyList(),
    /** Nur direkt nach dem Abholen: der Sticker, den es dazu gab */
    val claimedSticker: String? = null,
) {
    val claimable get() = daily.count { it.claimable } + events.count { it.claimable }
}

/** Tagesaufgaben und Events (wie iOS `QuestService`). */
object QuestApi {
    suspend fun board(): QuestBoardDto = Api.json.decodeFromString(Api.get("api/quests"))
    suspend fun claimDaily(taskId: String): QuestBoardDto = Api.json.decodeFromString(Api.post("api/quests/daily/$taskId/claim", ""))
    suspend fun claimEvent(eventId: String): QuestBoardDto = Api.json.decodeFromString(Api.post("api/quests/events/$eventId/claim", ""))
}
