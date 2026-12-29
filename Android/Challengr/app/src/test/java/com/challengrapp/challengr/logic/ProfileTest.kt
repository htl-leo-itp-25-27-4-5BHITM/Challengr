package com.challengrapp.challengr.logic

import com.challengrapp.challengr.net.Api
import com.challengrapp.challengr.net.CharacterUnlockDto
import com.challengrapp.challengr.net.LeaderboardDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileTest {
    private fun row(me: Boolean) =
        """{"place":1,"playerId":"a","name":"Mia","trophies":120,"rankName":"Scrapper","character":null,"me":$me,"bounty":false}"""

    @Test
    fun `Rangliste mit und ohne eigenen Platz in der Top 10`() {
        val inTop: LeaderboardDto = Api.json.decodeFromString("""{"school":[${row(true)}],"friends":[],"me":${row(true)},"totalPlayers":1}""")
        assertTrue(inTop.meIsInTop)
        val below: LeaderboardDto = Api.json.decodeFromString("""{"school":[${row(false)}],"friends":[],"me":null,"totalPlayers":40}""")
        assertFalse(below.meIsInTop)
        assertNull(below.me)
    }

    @Test
    fun `Figuren vom Server samt Feldern, die Android nicht braucht`() {
        val unlock: CharacterUnlockDto = Api.json.decodeFromString(
            """{"id":"ragnar","name":"Ragnar","requirement":"WINS","required":3,"progress":1,"unlocked":false,"selected":false,"level":0,"levelWins":0,"nextLevelWins":3}"""
        )
        assertEquals(CharacterUnlockDto("ragnar", "WINS", 3, 1), unlock)
        assertEquals(GameCharacter.RAGNAR, GameCharacter.from(unlock.id))
    }

    @Test
    fun `Aura nach Stufe`() {
        assertEquals(
            listOf(null, CharacterTier.BRONZE, CharacterTier.BRONZE, CharacterTier.SILVER, CharacterTier.SILVER, CharacterTier.GOLD),
            listOf(2, 3, 5, 6, 9, 10).map(CharacterTier::of),
        )
    }
}
