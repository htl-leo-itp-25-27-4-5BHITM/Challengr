package com.challengrapp.challengr.net

import com.challengrapp.challengr.logic.GeoPoint
import kotlinx.serialization.Serializable

/** Check-in-Punkt: fest (`school`), aus dem Dashboard (`custom`) oder aus OpenStreetMap (`landmark`, dann mit `category`). */
@Serializable
data class HotspotDto(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double,
    val points: Int = 0,
    val checkedInToday: Boolean = false,
    val checkinsToday: Int = 0,
    val kind: String? = null,
    val category: String? = null,
) {
    val at get() = GeoPoint(latitude, longitude)
    val isLandmark get() = kind == "landmark"
}

@Serializable
data class CheckinRequestDto(val playerId: String, val latitude: Double, val longitude: Double)

@Serializable
data class CheckinResultDto(val points: Int, val firstOfDay: Boolean = false)

object HotspotApi {
    suspend fun hotspots(): List<HotspotDto> = Api.json.decodeFromString(Api.get("api/hotspots"))

    /** Fehler: 403 zu weit weg, 409 heute schon eingecheckt, 429 Tageslimit für Orte. */
    suspend fun checkin(hotspotId: String, playerId: String, at: GeoPoint): CheckinResultDto = Api.json.decodeFromString(
        Api.post("api/hotspots/$hotspotId/checkin", Api.json.encodeToString(CheckinRequestDto(playerId, at.latitude, at.longitude)))
    )
}
