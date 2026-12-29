package com.challengrapp.challengr.logic

import com.challengrapp.challengr.net.HotspotDto
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/** Was das Fenster zum Hotspot zeigt. */
sealed interface HotspotState {
    data object CheckedIn : HotspotState
    data object InRange : HotspotState
    data class TooFar(val meters: Int) : HotspotState
    data object NoLocation : HotspotState

    companion object {
        fun of(hotspot: HotspotDto, own: GeoPoint?): HotspotState {
            if (hotspot.checkedInToday) return CheckedIn
            if (own == null) return NoLocation
            val meters = own.metersTo(hotspot.at)
            return if (meters <= hotspot.radiusMeters) InRange else TooFar(meters.roundToInt())
        }
    }
}

/** Zeiten und Abstände wie iOS `HotspotSchedule`. */
object HotspotRules {
    private val zone = ZoneId.of("Europe/Vienna")
    private const val RELOAD_SECONDS = 120L
    private const val RELOAD_METERS = 400.0

    /** Ab Mitternacht österreichischer Zeit geht der nächste Check-in, wie am Server. */
    fun nextCheckin(now: Instant): Instant = now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()

    /** Stunden und Minuten bis zum nächsten Check-in. */
    fun remaining(now: Instant): Pair<Int, Int> = Duration.between(now, nextCheckin(now)).let { (it.toHours()).toInt() to (it.toMinutes() % 60).toInt() }

    /** Nach 2 Minuten (der Server holt neue Gegenden im Hintergrund), nach 400 m Weg oder nach Mitternacht. */
    fun shouldReload(loadedAt: Instant, from: GeoPoint?, now: Instant, own: GeoPoint?): Boolean =
        Duration.between(loadedAt, now).seconds > RELOAD_SECONDS || now >= nextCheckin(loadedAt) ||
            (from == null) != (own == null) || (from != null && own != null && from.metersTo(own) > RELOAD_METERS)
}
