package com.challengrapp.challengr.logic

import com.challengrapp.challengr.net.BattleHistoryDto
import com.challengrapp.challengr.net.RankDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileStatsTest {
    private var id = 0L
    private fun battle(winner: String?) = BattleHistoryDto(++id, "2026-12-29T18:00:00", winnerName = winner, won = winner == "ich")

    @Test
    fun `Zahlen und Siegesserie, Unentschieden unterbricht sie nicht`() {
        val stats = ProfileStats(listOf("ich", null, "ich", "mia", "ich").map(::battle))
        assertEquals(listOf(5, 3, 60, 2), listOf(stats.battles, stats.wins, stats.winRate, stats.winStreak))
        assertEquals(0, ProfileStats(emptyList()).winRate)
    }

    @Test
    fun `Badges wie am Server`() {
        val stats = ProfileStats(listOf("ich", "ich", "mia", "ich").map(::battle))
        assertEquals(listOf(ProfileBadge.FIRST_WIN, ProfileBadge.WINS_3), ProfileBadge.entries.filter { it.isEarned(stats) })
        assertEquals(4, ProfileBadge.BATTLES_5.progress(stats))
        assertFalse(ProfileBadge.WIN_STREAK_3.isEarned(stats))
        assertEquals(2, ProfileBadge.WIN_STREAK_3.progress(stats))
        assertTrue(ProfileBadge.FIRST_WIN.isEarned(stats))
    }

    @Test
    fun `Weg zum naechsten Rang`() {
        val ranks = listOf(RankDto("Quitter", 0), RankDto("Punchbag", 100), RankDto("Scrapper", 200))
        val road = TrophyRoad(ranks, 150)
        assertEquals("Scrapper", road.next?.name)
        assertEquals(50, road.missing)
        assertEquals(0.5f, road.progress, 0.001f)
        assertEquals(0f, TrophyRoad(ranks, 100).progress, 0.001f)
        val top = TrophyRoad(ranks, 2500)
        assertNull(top.next)
        assertEquals(1f, top.progress, 0.001f)
    }
}
