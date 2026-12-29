package com.challengrapp.challengr.logic

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Was dieses Handy messen kann. Beim App-Start gesetzt; billige Geräte haben keinen Kompass. */
object DeviceAbilities {
    @Volatile
    var hasCompass = true
}

/** Sprint: größte Luftlinie vom ersten Standort aus (wie iOS `SprintTrack`). */
data class SprintTrack(private val start: GeoPoint? = null, val meters: Double = 0.0) {
    /** Ungenaue Standorte zählen nicht: Ein Sprung von Funkzelle zu GPS wäre sonst ein Weltrekord. */
    fun add(at: GeoPoint, accuracyMeters: Float): SprintTrack = when {
        accuracyMeters > MAX_ACCURACY_METERS -> this
        start == null -> copy(start = at)
        else -> copy(meters = max(meters, start.metersTo(at)))
    }

    companion object {
        const val SECONDS = 15
        const val MAX_ACCURACY_METERS = 50f
        /** Sehr schnell für 15 s; nur für die Anzeige */
        const val STRONG_METERS = 75.0
    }
}

/**
 * Schüttel-Punkte wie iOS `MotionManager`: Summe der Beschleunigung über 0,2 g bei 100 Messungen pro Sekunde.
 * Android-Sensoren liefern verschieden schnell, darum zählt jede Messung so viel, wie Zeit vergangen ist.
 */
class ShakeScore {
    var total = 0.0
        private set
    /** Wie stark gerade geschüttelt wird (0 … 1), nur für die Anzeige */
    var intensity = 0.0
        private set
    private var firstNs: Long? = null
    private var lastNs = 0L

    /** Beschleunigung in m/s², Zeit vom Sensor in ns */
    fun add(timeNs: Long, x: Double, y: Double, z: Double) {
        val over = abs(sqrt(x * x + y * y + z * z) / EARTH - 1)
        val first = firstNs
        if (first == null) {
            firstNs = timeNs
            lastNs = timeNs
            return
        }
        if (timeNs <= lastNs || timeNs - first > SECONDS * 1_000_000_000L) return
        val ticks = min((timeNs - lastNs) / TICK_NS, MAX_TICKS)
        lastNs = timeNs
        if (over > THRESHOLD) total += over * ticks
        intensity = max(min(1.0, over / 2.5), intensity - 0.03 * ticks)
    }

    companion object {
        const val SECONDS = 10
        private const val EARTH = 9.80665
        private const val THRESHOLD = 0.2
        private const val TICK_NS = 10_000_000.0
        /** Setzt der Sensor kurz aus, zählt die Lücke höchstens so viel */
        private const val MAX_TICKS = 5.0
    }
}

/** Schrei-Challenge: Der lauteste Pegel in 10 Sekunden zählt (wie iOS `SoundMeter`), in dB unter Vollausschlag. */
class LoudnessScore {
    /** −60 … 0 dB; so geht der Wert auch an den Server */
    var loudest = SILENCE
        private set

    fun add(decibels: Double, sinceStartMs: Long) {
        // Am Anfang hört das Mikrofon noch den eigenen Startton
        if (sinceStartMs in IGNORED_MS..SECONDS * 1_000L) loudest = max(loudest, decibels.coerceIn(SILENCE, 0.0))
    }

    companion object {
        const val SECONDS = 10
        const val SILENCE = -60.0
        const val IGNORED_MS = 600L

        /** Durchschnittspegel (RMS) von 16-Bit-Messungen */
        fun decibels(samples: ShortArray, count: Int = samples.size): Double {
            if (count <= 0) return SILENCE
            var sum = 0.0
            for (i in 0 until count) sum += samples[i].toDouble() * samples[i]
            return (20 * log10(max(sqrt(sum / count), 1.0) / 32_768)).coerceIn(SILENCE, 0.0)
        }

        /** Anzeige 0–100 */
        fun points(decibels: Double): Int = ((decibels - SILENCE) / -SILENCE * 100).coerceIn(0.0, 100.0).roundToInt()
    }
}

/** Kompass und Länder-Kompass. */
object CompassRules {
    /** 10 s mit Anzeige, 10 s blind */
    const val SECONDS = 10
    const val COUNTRY_SECONDS = 15
    /** Ohne Messung zählt der schlechteste Wert */
    const val WORST = 180.0
    /** Ohne Standort von hier aus (wie iOS); die Spieler stehen ohnehin nah beieinander */
    val FALLBACK = GeoPoint(48.26832, 14.25138)

    /** Ganze Grad wie auf iOS, damit gleiche Richtungen gleich zählen */
    fun compassOff(heading: Double?, target: Int): Double = heading?.let { angleBetween(it.toInt().toDouble(), target.toDouble()) } ?: WORST

    fun countryOff(heading: Double?, target: Double): Double = heading?.let { angleBetween(it, target) } ?: WORST
}
