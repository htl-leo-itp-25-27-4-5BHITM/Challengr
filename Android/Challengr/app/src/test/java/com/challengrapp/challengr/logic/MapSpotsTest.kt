package com.challengrapp.challengr.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapSpotsTest {
    private val me = GeoPoint(48.3069, 14.2858)
    private val far = me.offset(east = 100.0, north = 0.0)

    @Test
    fun `Entfernung passt zum Versatz`() {
        assertEquals(100.0, me.metersTo(far), 0.1)
        assertEquals(50.0, me.metersTo(me.offset(30.0, 40.0)), 0.1)
    }

    @Test
    fun `Ein Spieler allein steht genau an seinem Punkt`() {
        assertEquals(listOf(MapSpots.Pin(listOf("a"), far)), MapSpots.layout(mapOf("a" to far), me))
    }

    @Test
    fun `Wer auf dem eigenen Fleck steht, rutscht neben die eigene Figur`() {
        val pin = MapSpots.layout(mapOf("a" to me.offset(5.0, 5.0)), me).single()
        assertEquals(me, pin.at)
        assertEquals(MapSpots.FAN_RADIUS_DP, pin.dx, 0.001)
    }

    @Test
    fun `Bis fuenf Spieler werden aufgefaechert`() {
        val pins = MapSpots.layout(("a".."e").associateWithPoint(far), me)
        assertEquals(5, pins.size)
        assertEquals(5, pins.map { it.dx to it.dy }.toSet().size)
        assertTrue(pins.none { it.isCrowd })
    }

    @Test
    fun `Ab sechs gibt es eine Figur mit Zahl`() {
        val pin = MapSpots.layout(("a".."f").associateWithPoint(far), me).single()
        assertTrue(pin.isCrowd)
        assertEquals(6, pin.playerIds.size)
        assertEquals(0.0, pin.dx, 0.0)
        // auf dem eigenen Fleck daneben, sonst verdeckt sie die eigene Figur
        assertNotEquals(0.0, MapSpots.layout(("a".."f").associateWithPoint(me), me).single().dx, 0.0)
    }

    @Test
    fun `Unbekannte Figur faellt auf den Standard zurueck`() {
        assertEquals(GameCharacter.LYRA, GameCharacter.from("lyra"))
        assertEquals(GameCharacter.JUNGE, GameCharacter.from("neu-und-unbekannt"))
        assertEquals(GameCharacter.JUNGE, GameCharacter.from(null))
    }

    private fun ClosedRange<String>.associateWithPoint(p: GeoPoint) =
        (start.first()..endInclusive.first()).associate { it.toString() to p }
}
