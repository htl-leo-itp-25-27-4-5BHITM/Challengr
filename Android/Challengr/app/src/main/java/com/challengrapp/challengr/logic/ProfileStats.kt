package com.challengrapp.challengr.logic

import com.challengrapp.challengr.R
import com.challengrapp.challengr.net.BattleHistoryDto
import com.challengrapp.challengr.net.RankDto
import kotlin.math.roundToInt

/** Zahlen im eigenen Profil, aus dem Verlauf gezählt (Regeln wie `computeProfile` am Server). */
class ProfileStats(battles: List<BattleHistoryDto>) {
    val battles = battles.size
    val wins = battles.count { it.won }
    val winRate = if (battles.isEmpty()) 0 else (wins * 100.0 / battles.size).roundToInt()

    /** Siege in Folge bis jetzt; Unentschieden unterbrechen nicht */
    val winStreak = battles.filter { it.winnerName != null }.takeWhile { it.won }.size
}

enum class ProfileBadge(val emoji: String, val title: Int, val goalText: Int, val goal: Int, private val value: (ProfileStats) -> Int) {
    FIRST_WIN("⭐", R.string.badge_first_win, R.string.badge_first_win_goal, 1, ProfileStats::wins),
    WINS_3("🔥", R.string.badge_wins_3, R.string.badge_wins_3_goal, 3, ProfileStats::wins),
    BATTLES_5("⚡", R.string.badge_battles_5, R.string.badge_battles_5_goal, 5, ProfileStats::battles),
    WIN_STREAK_3("👑", R.string.badge_win_streak_3, R.string.badge_win_streak_3_goal, 3, ProfileStats::winStreak);

    fun progress(stats: ProfileStats) = value(stats).coerceAtMost(goal)
    fun isEarned(stats: ProfileStats) = value(stats) >= goal
}

/** Weg zum nächsten Rang. `ranks` nach Trophäen sortiert. */
class TrophyRoad(ranks: List<RankDto>, private val trophies: Int) {
    private val current = ranks.lastOrNull { it.min <= trophies }

    /** `null` beim höchsten Rang */
    val next = ranks.firstOrNull { it.min > trophies }
    val missing = next?.let { it.min - trophies } ?: 0

    /** 0…1 zwischen diesem und dem nächsten Rang */
    val progress: Float
        get() {
            val from = current?.min ?: 0
            val to = next?.min ?: return 1f
            return ((trophies - from).toFloat() / (to - from)).coerceIn(0f, 1f)
        }
}
