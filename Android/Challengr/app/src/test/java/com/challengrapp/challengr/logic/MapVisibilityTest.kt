package com.challengrapp.challengr.logic

import com.challengrapp.challengr.net.Api
import com.challengrapp.challengr.net.PlayerDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapVisibilityTest {
    private fun me(extra: String): PlayerDto = Api.json.decodeFromString("""{"id":"a","name":"Mia"$extra}""")

    @Test
    fun askOnlyPlayersWithoutAChoice() {
        assertTrue(MapVisibility.needsAnswer(me(",\"invisible\":true,\"visibility\":null")))
        assertTrue(MapVisibility.needsAnswer(me("")))
        assertFalse(MapVisibility.needsAnswer(me(",\"visibility\":\"FRIENDS\"")))
    }

    @Test
    fun settingsShowOnlyAConsciousChoice() {
        assertEquals(MapVisibility.FRIENDS, MapVisibility.chosenBy(me(",\"visibility\":\"FRIENDS\"")))
        assertEquals(null, MapVisibility.chosenBy(me("")))
    }

    @Test
    fun namesMatchTheServer() {
        assertEquals(listOf("EVERYONE", "FRIENDS", "NOBODY"), MapVisibility.entries.map { it.name })
    }
}
