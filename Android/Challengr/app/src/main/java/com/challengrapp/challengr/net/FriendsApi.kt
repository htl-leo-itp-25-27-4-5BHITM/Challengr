package com.challengrapp.challengr.net

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl

@Serializable
data class FriendRequestDto(val id: Long, val fromPlayerId: String, val toPlayerId: String)

@Serializable
data class FriendGiftDto(
    val id: Long,
    val fromPlayerId: String,
    /** Erst nach dem Öffnen gesetzt */
    val stickerId: String? = null,
)

@Serializable
private data class PlayerPairDto(val fromPlayerId: String, val toPlayerId: String)

@Serializable
private data class StickerGiftDto(val fromPlayerId: String, val toPlayerId: String, val stickerId: String)

/** Alles für die Freunde-Seite; Anfragen und Geschenke zusammen mit dem Absender. */
data class FriendsOverview(
    val friends: List<PlayerDto>,
    val requests: List<Pair<FriendRequestDto, PlayerDto>>,
    val gifts: List<Pair<FriendGiftDto, PlayerDto>>,
    /** Spieler, die eine offene Anfrage von mir haben */
    val asked: Set<String>,
)

/** Freunde, Anfragen und Geschenke (wie iOS `FriendsService`). */
object FriendsApi {
    suspend fun overview(ownId: String): FriendsOverview = coroutineScope {
        val friendIds = async { PlayerApi.friendIds(ownId) }
        val incoming = async { incoming(ownId) }
        val gifts = async { gifts(ownId) }
        val outgoing = async { asked(ownId) }
        val needed = friendIds.await() + incoming.await().map { it.fromPlayerId } + gifts.await().map { it.fromPlayerId }
        val players = needed.map { async { playerOrNull(it) } }.awaitAll().filterNotNull().associateBy { it.id }
        FriendsOverview(
            friends = friendIds.await().mapNotNull(players::get).sortedBy { it.name.lowercase() },
            requests = incoming.await().mapNotNull { r -> players[r.fromPlayerId]?.let { r to it } },
            gifts = gifts.await().mapNotNull { g -> players[g.fromPlayerId]?.let { g to it } },
            asked = outgoing.await(),
        )
    }

    /** Wem man keine Anfrage mehr schicken muss */
    suspend fun friendsAndAsked(ownId: String): Set<String> = coroutineScope {
        val friends = async { PlayerApi.friendIds(ownId) }
        friends.await() + asked(ownId)
    }

    private suspend fun asked(ownId: String): Set<String> =
        Api.json.decodeFromString<List<FriendRequestDto>>(Api.get("api/friends/requests/outgoing?playerId=$ownId")).map { it.toPlayerId }.toSet()

    /** Was auf Antwort wartet: Anfragen und Geschenke */
    suspend fun waiting(ownId: String): Int = coroutineScope {
        val gifts = async { gifts(ownId).size }
        incoming(ownId).size + gifts.await()
    }

    private suspend fun incoming(ownId: String): List<FriendRequestDto> =
        Api.json.decodeFromString(Api.get("api/friends/requests/incoming?playerId=$ownId"))

    private suspend fun gifts(ownId: String): List<FriendGiftDto> =
        Api.json.decodeFromString(Api.get("api/friends/gifts/incoming?playerId=$ownId"))

    /** Ein gelöschtes Konto soll nicht die ganze Liste verhindern; ohne Netz schlägt aber alles fehl. */
    private suspend fun playerOrNull(id: String): PlayerDto? = try {
        PlayerApi.player(id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        if (e.code == 404) null else throw e
    }

    /** Nach Namen suchen; der Server antwortet ab 2 Zeichen. */
    suspend fun search(query: String): List<PlayerDto> {
        val encoded = "https://x/".toHttpUrl().newBuilder().addQueryParameter("q", query).build().encodedQuery
        return Api.json.decodeFromString(Api.get("api/players/search?$encoded"))
    }

    suspend fun ask(ownId: String, playerId: String) {
        Api.post("api/friends/requests", Api.json.encodeToString(PlayerPairDto(ownId, playerId)))
    }

    suspend fun answer(requestId: Long, accept: Boolean) {
        Api.post("api/friends/requests/$requestId/${if (accept) "accept" else "decline"}", "")
    }

    suspend fun remove(ownId: String, friendId: String) {
        Api.delete("api/friends/remove?playerId=$ownId&friendId=$friendId")
    }

    /** Zufalls-Sticker, einmal pro Freund und Tag (sonst 429) */
    suspend fun sendGift(ownId: String, friendId: String) {
        Api.post("api/friends/gifts", Api.json.encodeToString(PlayerPairDto(ownId, friendId)))
    }

    /** Einen eigenen Sticker verschenken; kostet ihn aus der Sammlung (409, wenn keiner mehr da ist) */
    suspend fun giveSticker(ownId: String, friendId: String, stickerId: String) {
        Api.post("api/friends/gifts", Api.json.encodeToString(StickerGiftDto(ownId, friendId, stickerId)))
    }

    suspend fun friends(ownId: String): List<PlayerDto> = coroutineScope {
        PlayerApi.friendIds(ownId).map { async { playerOrNull(it) } }.awaitAll().filterNotNull().sortedBy { it.name.lowercase() }
    }

    suspend fun openGift(ownId: String, giftId: Long): FriendGiftDto =
        Api.json.decodeFromString(Api.post("api/friends/gifts/$giftId/claim?playerId=$ownId", ""))
}
