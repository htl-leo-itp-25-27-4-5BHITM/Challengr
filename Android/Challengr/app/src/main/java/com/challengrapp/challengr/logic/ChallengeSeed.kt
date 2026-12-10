package com.challengrapp.challengr.logic

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Gleicher „Zufall“ für beide Spieler eines Battles: aus der Battle-Nummer abgeleitet.
 * Bitgenau wie iOS `Logic/ChallengeSeed.swift` – iPhone und Android müssen dasselbe Land,
 * denselben Zielwinkel, dieselbe Zielzeit und dieselben Wartezeiten bekommen (Kreuztest in den Unit-Tests).
 */
class ChallengeSeed(battleId: Long, salt: ULong = 0u) {
    private var state: ULong = battleId.toULong() * GOLDEN + salt + 0x1234_5678u

    /** SplitMix64 – ULong läuft über wie Swift `&*`/`&+`. */
    fun next(): ULong {
        state += GOLDEN
        var z = state
        z = (z xor (z shr 30)) * 0xBF58_476D_1CE4_E5B9uL
        z = (z xor (z shr 27)) * 0x94D0_49BB_1331_11EBuL
        return z xor (z shr 31)
    }

    /** Wie Swift `int(in: lower..<upper)`. */
    fun int(lower: Int, upperExclusive: Int): Int =
        lower + (next() % (upperExclusive - lower).toULong()).toInt()

    /** Wie Swift `double(in: lower...upper)`. */
    fun double(lower: Double, upper: Double): Double =
        lower + (next() % 1_000_000uL).toDouble() / 1_000_000 * (upper - lower)

    companion object {
        private const val GOLDEN = 0x9E37_79B9_7F4A_7C15uL

        /** Zielwinkel der Kompass-Challenge */
        fun compassTarget(battleId: Long): Int = ChallengeSeed(battleId, 1u).int(0, 360)

        /** Land der Länder-Kompass-Challenge */
        fun country(battleId: Long): Country =
            Country.all[ChallengeSeed(battleId, 2u).int(0, Country.all.size)]

        /** Wartezeiten bis „grün“ im Reaktions-Test (3 Runden, 1,5–4 s) */
        fun reactionDelays(battleId: Long): List<Double> {
            val s = ChallengeSeed(battleId, 3u)
            return List(ReactionRules.ROUNDS) { s.double(1.5, 4.0) }
        }

        /** Zielzeit des Zeitgefühls (5–10 s) */
        fun timingTarget(battleId: Long): Int =
            listOf(5, 6, 7, 8, 10)[ChallengeSeed(battleId, 4u).int(0, 5)]
    }
}

/** Ein Land mit seiner Hauptstadt (dorthin zeigt man). Namen sind deutsche Schlüssel wie im iOS-Katalog. */
data class Country(
    val name: String,
    val flag: String,
    val capital: String,
    val latitude: Double,
    val longitude: Double,
) {
    /** Richtung (0° = Norden, 90° = Osten) vom Standort zur Hauptstadt – auf dem kürzesten Weg über die Erde. */
    fun bearing(fromLatitude: Double, fromLongitude: Double): Double {
        val p1 = Math.toRadians(fromLatitude)
        val p2 = Math.toRadians(latitude)
        val dl = Math.toRadians(longitude - fromLongitude)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    companion object {
        /** Reihenfolge exakt wie iOS – der Seed wählt per Index. */
        val all = listOf(
            Country("Italien", "🇮🇹", "Rom", 41.90, 12.50),
            Country("Frankreich", "🇫🇷", "Paris", 48.86, 2.35),
            Country("Spanien", "🇪🇸", "Madrid", 40.42, -3.70),
            Country("England", "🇬🇧", "London", 51.51, -0.13),
            Country("Deutschland", "🇩🇪", "Berlin", 52.52, 13.40),
            Country("Polen", "🇵🇱", "Warschau", 52.23, 21.01),
            Country("Griechenland", "🇬🇷", "Athen", 37.98, 23.73),
            Country("Türkei", "🇹🇷", "Ankara", 39.93, 32.86),
            Country("Schweden", "🇸🇪", "Stockholm", 59.33, 18.07),
            Country("Norwegen", "🇳🇴", "Oslo", 59.91, 10.75),
            Country("Island", "🇮🇸", "Reykjavík", 64.15, -21.94),
            Country("Portugal", "🇵🇹", "Lissabon", 38.72, -9.14),
            Country("Ägypten", "🇪🇬", "Kairo", 30.04, 31.24),
            Country("Marokko", "🇲🇦", "Rabat", 34.02, -6.83),
            Country("Südafrika", "🇿🇦", "Pretoria", -25.75, 28.19),
            Country("Kenia", "🇰🇪", "Nairobi", -1.29, 36.82),
            Country("USA", "🇺🇸", "Washington", 38.91, -77.04),
            Country("Kanada", "🇨🇦", "Ottawa", 45.42, -75.70),
            Country("Mexiko", "🇲🇽", "Mexiko-Stadt", 19.43, -99.13),
            Country("Brasilien", "🇧🇷", "Brasília", -15.79, -47.88),
            Country("Argentinien", "🇦🇷", "Buenos Aires", -34.60, -58.38),
            Country("Japan", "🇯🇵", "Tokio", 35.68, 139.69),
            Country("China", "🇨🇳", "Peking", 39.90, 116.41),
            Country("Indien", "🇮🇳", "Neu-Delhi", 28.61, 77.21),
            Country("Australien", "🇦🇺", "Canberra", -35.28, 149.13),
            Country("Russland", "🇷🇺", "Moskau", 55.76, 37.62),
            Country("Thailand", "🇹🇭", "Bangkok", 13.76, 100.50),
            Country("Saudi-Arabien", "🇸🇦", "Riad", 24.71, 46.68),
        )
    }
}

/** Kleinster Winkel zwischen zwei Richtungen (0–180°). */
fun angleBetween(a: Double, b: Double): Double {
    val d = abs(a - b) % 360
    return min(d, 360 - d)
}

/** Regeln des Reaktions-Tests. */
object ReactionRules {
    const val ROUNDS = 3
    /** Zu früh getippt oder gar nicht: diese Zeit zählt für die Runde */
    const val PENALTY_MS = 1000.0
    /** Wer nach so langer Zeit nicht tippt, bekommt die Strafzeit */
    const val MAX_WAIT_MS = 2000.0

    fun average(times: List<Double>): Double = if (times.isEmpty()) PENALTY_MS else times.sum() / times.size
}
