package com.challengrapp.challengr.logic

import java.time.Instant
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Tag und Nacht auf der Karte aus dem echten Sonnenstand (wie iOS `SkyCycle`).
 * Rein dekorativ: Auf Spielregeln, Trophäen oder Punkte hat die Tageszeit keinen Einfluss.
 */
object SkyCycle {
    /** Nur Debug-Builds: feste Nachtstärke für Screenshots */
    @Volatile var fixedNight: Double? = null

    /** Sonnenhöhe über dem Horizont in Grad (NOAA-Näherung, auf etwa ein Zehntelgrad genau). */
    fun sunElevation(at: Instant, place: GeoPoint): Double {
        val rad = PI / 180
        val n = at.toEpochMilli() / 86_400_000.0 + 2_440_587.5 - 2_451_545.0 // Tage seit J2000
        val meanLongitude = (280.460 + 0.985_647_4 * n) % 360
        val meanAnomaly = (357.528 + 0.985_600_3 * n) % 360 * rad
        val eclipticLongitude = (meanLongitude + 1.915 * sin(meanAnomaly) + 0.020 * sin(2 * meanAnomaly)) * rad
        val obliquity = (23.439 - 0.000_000_4 * n) * rad
        val rightAscension = atan2(cos(obliquity) * sin(eclipticLongitude), cos(eclipticLongitude))
        val declination = asin(sin(obliquity) * sin(eclipticLongitude))
        val siderealHours = (18.697_374_558 + 24.065_709_824_419_08 * n) % 24
        val hourAngle = (siderealHours * 15 + place.longitude) * rad - rightAscension
        val latitude = place.latitude * rad
        return asin(sin(latitude) * sin(declination) + cos(latitude) * cos(declination) * cos(hourAngle)) / rad
    }

    /** 0 = Tag, 1 = Nacht; wechselt zwischen 0° und −8° in 5-%-Stufen, damit die Karte nicht ständig neu gefärbt wird. */
    fun night(at: Instant, place: GeoPoint): Double = fixedNight ?: step(-sunElevation(at, place) / 8)

    /** Schein um die Figuren: kommt mit der Dämmerung und ist voll da, wenn die Karte dunkel ist. */
    fun glow(night: Double) = step((night - 0.2) / 0.6)

    private fun step(value: Double) = (value.coerceIn(0.0, 1.0) * 20).roundToInt() / 20.0
}
