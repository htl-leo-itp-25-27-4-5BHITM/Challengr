package com.challengrapp.challengr.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SensorRulesTest {
    private val start = GeoPoint(48.3069, 14.2858)

    @Test
    fun `Sprint zaehlt die groesste Luftlinie vom Start, nicht den Weg`() {
        val track = SprintTrack()
            .add(start, 5f)
            .add(start.offset(40.0, 0.0), 5f)
            .add(start.offset(10.0, 0.0), 5f)
        assertEquals(40.0, track.meters, 0.1)
    }

    @Test
    fun `Sprint ignoriert ungenaue Standorte, auch als Start`() {
        val track = SprintTrack()
            .add(start.offset(0.0, 900.0), 2_000f)
            .add(start, 5f)
            .add(start.offset(0.0, 900.0), 2_000f)
        assertEquals(0.0, track.meters, 0.0)
    }

    /** `g` = Gesamtbeschleunigung, so lange und so schnell gemessen wie angegeben */
    private fun shake(g: Double, stepMs: Long, untilMs: Long): Double {
        val score = ShakeScore()
        for (ms in 0..untilMs step stepMs) score.add(ms * 1_000_000, 0.0, g * 9.80665, 0.0)
        return score.total
    }

    @Test
    fun `Schuetteln gibt bei schnellen und langsamen Sensoren gleich viele Punkte`() {
        assertEquals(1_000.0, shake(2.0, stepMs = 10, untilMs = 10_000), 0.1)
        assertEquals(1_000.0, shake(2.0, stepMs = 5, untilMs = 10_000), 0.1)
        assertEquals(1_000.0, shake(2.0, stepMs = 20, untilMs = 10_000), 0.1)
    }

    @Test
    fun `Ruhig halten gibt nichts, nach 10 Sekunden zaehlt nichts mehr`() {
        assertEquals(0.0, shake(1.1, stepMs = 10, untilMs = 10_000), 0.0)
        assertEquals(1_000.0, shake(2.0, stepMs = 10, untilMs = 15_000), 0.1)
    }

    @Test
    fun `Eine Sensor-Luecke zaehlt hoechstens 50 ms`() {
        val score = ShakeScore()
        score.add(0, 0.0, 0.0, 2 * 9.80665)
        score.add(3_000_000_000, 0.0, 0.0, 2 * 9.80665)
        assertEquals(5.0, score.total, 0.001)
    }

    @Test
    fun `Kompass rechnet mit ganzen Grad ueber Norden hinweg, ohne Messung zaehlt der schlechteste Wert`() {
        assertEquals(20.0, CompassRules.compassOff(350.9, 10), 0.0)
        assertEquals(180.0, CompassRules.compassOff(null, 10), 0.0)
        assertEquals(19.5, CompassRules.countryOff(350.5, 10.0), 0.001)
        assertEquals(180.0, CompassRules.countryOff(null, 10.0), 0.0)
    }

    @Test
    fun `Lautstaerke zaehlt der lauteste Moment, ohne den Startton`() {
        assertEquals(-60.0, LoudnessScore.decibels(ShortArray(100)), 0.0)
        assertEquals(0.0, LoudnessScore.decibels(ShortArray(100) { Short.MIN_VALUE }), 0.001)
        assertEquals(-6.02, LoudnessScore.decibels(ShortArray(100) { if (it % 2 == 0) 16_384 else -16_384 }), 0.01)
        assertEquals(listOf(0, 50, 100), listOf(-60.0, -30.0, 0.0).map(LoudnessScore::points))
        val score = LoudnessScore()
        score.add(-3.0, 100) // Startton
        assertEquals(-60.0, score.loudest, 0.0)
        score.add(-20.0, 1_000)
        score.add(-35.0, 5_000)
        score.add(-1.0, 10_500) // zu spät
        assertEquals(-20.0, score.loudest, 0.0)
    }

    @Test
    fun `Ohne Kompass-Sensor meldet die App die Kompass-Challenges nicht`() {
        assertTrue("compass" in AppFeatures.all && "country" in AppFeatures.all)
        try {
            DeviceAbilities.hasCompass = false
            assertEquals("quiz,sprint,loudness,shake,reaction,timing", AppFeatures.header)
            assertEquals(BattleScreen.UNSUPPORTED, BattleScreen.forBattle(BattleMode.FRIENDLY, "iPhone", "Länder-Kompass: Zeig"))
            assertEquals(BattleScreen.SHAKE, BattleScreen.forBattle(BattleMode.FRIENDLY, "iPhone", "Shake-Challenge: Schüttle"))
        } finally {
            DeviceAbilities.hasCompass = true
        }
    }
}
