package com.challengrapp.challengr.logic

import com.challengrapp.challengr.net.BattleHistoryDto

/** Stand am Ende eines Tages mit Liga-Battles; `day` ist `null` für den Stand vor dem ersten. */
data class TrophyPoint(val day: String?, val trophies: Int)

private val friendly = setOf(BattleMode.FRIENDLY.name, BattleMode.FRIENDLY_QUIZ.name)

/**
 * Trophäenverlauf aus den eigenen Battles, rückwärts vom aktuellen Stand gerechnet, damit er zur Anzeige im Profil passt
 * (wie iOS `TrophyHistory`). Friendly-Battles zählen nicht, alte Battles ohne Spielart schon.
 */
fun trophyHistory(battles: List<BattleHistoryDto>, current: Int): List<TrophyPoint> {
    val changes = battles.filter { it.mode !in friendly }.groupBy { it.createdAt.take(10) }
        .mapValues { (_, day) -> day.sumOf { it.pointsDelta } }
    if (changes.isEmpty()) return emptyList()
    var running = current
    val points = changes.keys.sortedDescending().map { day -> TrophyPoint(day, running).also { running -= changes.getValue(day) } }
    return (points + TrophyPoint(null, running.coerceAtLeast(0))).reversed()
}
