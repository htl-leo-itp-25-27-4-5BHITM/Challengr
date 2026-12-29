package com.challengrapp.challengr.logic

import com.challengrapp.challengr.net.BattleHistoryDto
import org.junit.Assert.assertEquals
import org.junit.Test

class TrophyHistoryTest {
    private fun battle(day: String, delta: Int, mode: String? = null) = BattleHistoryDto(1, "${day}T18:00:00", pointsDelta = delta, mode = mode)

    @Test
    fun `rueckwaerts vom aktuellen Stand, ein Punkt pro Tag, ohne Friendly`() {
        val battles = listOf(battle("2026-12-29", 30), battle("2026-12-29", -10), battle("2026-12-28", 99, "FRIENDLY"), battle("2026-12-27", 25))
        assertEquals(
            listOf(TrophyPoint(null, 55), TrophyPoint("2026-12-27", 80), TrophyPoint("2026-12-29", 100)),
            trophyHistory(battles, 100),
        )
    }

    @Test
    fun `ohne Liga-Battles leer, nie unter null`() {
        assertEquals(emptyList<TrophyPoint>(), trophyHistory(listOf(battle("2026-12-28", 0, "FRIENDLY")), 5))
        assertEquals(0, trophyHistory(listOf(battle("2026-12-28", 30)), 10).first().trophies)
    }
}
