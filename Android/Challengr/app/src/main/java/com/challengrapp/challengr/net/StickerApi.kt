package com.challengrapp.challengr.net

import kotlinx.serialization.Serializable

/** `count`: so oft noch verschickbar, `total`: so oft insgesamt bekommen */
@Serializable
data class StickerStockDto(val stickerId: String, val count: Int, val total: Int)

/** Album-Stufe: ab `found` gefundenen Stickern gibt es Coins, beim vollen Album den goldenen Rahmen. */
@Serializable
data class AlbumStageDto(val found: Int, val coins: Int = 0, val goldFrame: Boolean = false, val claimed: Boolean = false)

@Serializable
data class AlbumDto(val found: Int, val coins: Int, val packPrice: Int, val stages: List<AlbumStageDto> = emptyList())

@Serializable
data class StickerPackDto(val stickers: List<String>)

/** Sticker-Sammlung (wie iOS `StickerCollection`). */
object StickerApi {
    suspend fun stock(): List<StickerStockDto> = Api.json.decodeFromString(Api.get("api/stickers"))
    suspend fun album(): AlbumDto = Api.json.decodeFromString(Api.get("api/stickers/album"))
    suspend fun claimStage(found: Int): AlbumDto = Api.json.decodeFromString(Api.post("api/stickers/album/$found/claim", ""))
    /** Freunde, denen dieser Sticker im Album noch fehlt */
    suspend fun friendsMissing(stickerId: String): Set<String> = Api.json.decodeFromString(Api.get("api/stickers/$stickerId/friends-missing"))
    suspend fun buyPack(): StickerPackDto = Api.json.decodeFromString(Api.post("api/stickers/pack", ""))
}
