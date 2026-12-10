package com.challengrapp.challengr.logic

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Kreuztest iPhone ↔ Android: `seed-ios.csv` kommt direkt aus dem iOS-Code (`tools/seed-tabelle.sh`).
 * Weicht ein Wert ab, bekämen die beiden Spieler eines Battles verschiedene Aufgaben.
 */
class ChallengeSeedTest {

    private val rows = javaClass.classLoader!!.getResource("seed-ios.csv")!!.readText()
        .lines().drop(1).filter { it.isNotBlank() }.map { it.split(";") }

    @Test
    fun tabelleVollstaendig() {
        assertEquals(105, rows.size)
    }

    @Test
    fun gleicheWerteWieIos() {
        for (r in rows) {
            val id = r[0].toLong()
            assertEquals("Kompass $id", r[1].toInt(), ChallengeSeed.compassTarget(id))
            assertEquals("Land $id", r[2].toInt(), Country.all.indexOf(ChallengeSeed.country(id)))
            val delays = ChallengeSeed.reactionDelays(id)
            for (i in 0 until 3) assertEquals("Reaktion $id/$i", r[3 + i].toDouble(), delays[i], 0.0)
            assertEquals("Zeitgefühl $id", r[6].toInt(), ChallengeSeed.timingTarget(id))
        }
    }

    @Test
    fun laenderlisteWieIos() {
        assertEquals(28, Country.all.size)
        assertEquals("Italien", Country.all.first().name)
        assertEquals("Saudi-Arabien", Country.all.last().name)
    }

    @Test
    fun richtungZurHauptstadt() {
        // Linz → Berlin liegt etwa im Norden
        val b = Country.all.first { it.name == "Deutschland" }.bearing(48.31, 14.29)
        assertEquals(353.0, b, 2.0)
        assertEquals(10.0, angleBetween(355.0, 5.0), 1e-9)
        assertEquals(180.0, angleBetween(0.0, 180.0), 1e-9)
    }
}
