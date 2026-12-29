package com.challengrapp.challengr.logic

import com.challengrapp.challengr.net.HotspotDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class HotspotRulesTest {
    private val spot = HotspotDto("h", "Park", 48.30, 14.28, radiusMeters = 60.0)
    private val there = GeoPoint(48.30, 14.28)

    @Test
    fun `Einchecken geht nur im Umkreis und einmal am Tag`() {
        assertEquals(HotspotState.InRange, HotspotState.of(spot, there.offset(0.0, 59.0)))
        assertEquals(HotspotState.TooFar(61), HotspotState.of(spot, there.offset(0.0, 61.0)))
        assertEquals(HotspotState.NoLocation, HotspotState.of(spot, null))
        assertEquals(HotspotState.CheckedIn, HotspotState.of(spot.copy(checkedInToday = true), null))
    }

    @Test
    fun `Naechster Check-in ab Mitternacht in Wien, auch bei der Zeitumstellung`() {
        assertEquals(Instant.parse("2026-12-29T23:00:00Z"), HotspotRules.nextCheckin(Instant.parse("2026-12-29T12:00:00Z")))
        assertEquals(10 to 30, HotspotRules.remaining(Instant.parse("2026-12-29T12:30:00Z")))
        // 28.03.2027: Umstellung auf Sommerzeit, der Tag hat 23 Stunden
        assertEquals(Instant.parse("2027-03-28T22:00:00Z"), HotspotRules.nextCheckin(Instant.parse("2027-03-27T23:30:00Z")))
    }

    @Test
    fun `Neu laden nach zwei Minuten, 400 Metern oder Mitternacht`() {
        val t = Instant.parse("2026-12-29T22:59:00Z")
        assertFalse(HotspotRules.shouldReload(t, there, t.plusSeconds(30), there.offset(300.0, 0.0)))
        assertTrue(HotspotRules.shouldReload(t, there, t.plusSeconds(30), there.offset(410.0, 0.0)))
        assertTrue(HotspotRules.shouldReload(t, there, t.plusSeconds(121), there))
        assertTrue(HotspotRules.shouldReload(t, there, t.plusSeconds(61), there))
        assertTrue(HotspotRules.shouldReload(t, null, t.plusSeconds(5), there))
    }
}
