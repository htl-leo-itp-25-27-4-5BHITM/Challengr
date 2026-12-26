package com.challengrapp.challengr.logic

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class GeoPoint(val latitude: Double, val longitude: Double) {
    /** Entfernung in Metern (für kurze Strecken auf der Karte genau genug). */
    fun metersTo(other: GeoPoint): Double {
        val dy = (other.latitude - latitude) * METERS_PER_DEGREE
        val dx = (other.longitude - longitude) * METERS_PER_DEGREE * cos(Math.toRadians(latitude))
        return sqrt(dx * dx + dy * dy)
    }

    /** Punkt `east`/`north` Meter weiter. */
    fun offset(east: Double, north: Double) = GeoPoint(
        latitude + north / METERS_PER_DEGREE,
        longitude + east / (METERS_PER_DEGREE * cos(Math.toRadians(latitude))),
    )

    companion object {
        const val METERS_PER_DEGREE = 111_320.0
    }
}

/**
 * Gedränge auf der Karte (wie iOS `MapSpots`): Der Server rundet Positionen auf ~100 m, viele Spieler stehen
 * also auf demselben Punkt. Wenige werden aufgefächert, bei vielen gibt es eine Figur mit Zahl.
 */
object MapSpots {
    /** So nah = derselbe Fleck */
    const val SAME_SPOT_METERS = 25.0
    /** Bis so viele (ohne einen selbst) werden aufgefächert */
    const val FAN_LIMIT = 5
    /** Abstand der aufgefächerten Figuren vom Mittelpunkt, auf dem Bildschirm */
    const val FAN_RADIUS_DP = 46.0
    /** Die Karte ist gekippt: nach oben und unten wirkt derselbe Abstand kürzer */
    const val GROUND_RATIO = 0.6

    /**
     * Ein Pin auf der Karte: ein Spieler oder ein Gedränge (mehrere IDs).
     * Der Versatz gilt auf dem Bildschirm und bleibt beim Zoomen und Drehen gleich; `dy` zeigt nach unten.
     */
    data class Pin(val playerIds: List<String>, val at: GeoPoint, val dx: Double = 0.0, val dy: Double = 0.0) {
        val isCrowd get() = playerIds.size > 1
        /** Einzelne Spieler behalten ihren Pin, wenn sie in einen Fleck laufen; ein Gedränge gehört zu seinem Ort. */
        val key get() = if (isCrowd) "c-${at.latitude},${at.longitude}" else "p-${playerIds.first()}"
    }

    private class Spot(val center: GeoPoint, val own: Boolean, val ids: MutableList<String> = mutableListOf())

    fun layout(players: Map<String, GeoPoint>, own: GeoPoint?): List<Pin> {
        val spots = mutableListOf<Spot>()
        if (own != null) spots += Spot(own, own = true)
        // Nach ID, damit beim Aktualisieren nichts herumspringt
        for ((id, at) in players.toSortedMap()) {
            val spot = spots.firstOrNull { it.center.metersTo(at) <= SAME_SPOT_METERS }
                ?: Spot(at, own = false).also { spots += it }
            spot.ids += id
        }
        return spots.flatMap { spot ->
            val n = spot.ids.size
            when {
                n > FAN_LIMIT -> listOf(Pin(spot.ids, spot.center, dx = if (spot.own) FAN_RADIUS_DP else 0.0))
                n == 1 && !spot.own -> listOf(Pin(spot.ids, players.getValue(spot.ids.first())))
                else -> {
                    val radius = FAN_RADIUS_DP * max(1.0, n / 4.0)
                    spot.ids.mapIndexed { i, id ->
                        val angle = i.toDouble() / n * 2 * PI
                        Pin(listOf(id), spot.center, radius * cos(angle), -radius * sin(angle) * GROUND_RATIO)
                    }
                }
            }
        }
    }
}
