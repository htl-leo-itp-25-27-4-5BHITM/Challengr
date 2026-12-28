package com.challengrapp.challengr.logic

import com.challengrapp.challengr.R
import com.challengrapp.challengr.net.PlayerDto

/** Wer den Spieler auf der Karte sieht (wie iOS `MapVisibility`). Namen wie am Server. */
enum class MapVisibility(val emoji: String, val title: Int, val explanation: Int) {
    EVERYONE("👥", R.string.visibility_everyone, R.string.visibility_everyone_text),
    FRIENDS("🤝", R.string.visibility_friends, R.string.visibility_friends_text),
    NOBODY("🙈", R.string.visibility_nobody, R.string.visibility_nobody_text);

    companion object {
        /** Bestehende Spieler einmal fragen: der Server kennt noch keine bewusste Wahl. */
        fun needsAnswer(me: PlayerDto): Boolean = me.visibility == null

        /** Bewusste Wahl des Spielers; `null` = noch keine, dann ist in den Einstellungen nichts markiert. */
        fun chosenBy(me: PlayerDto): MapVisibility? = entries.firstOrNull { it.name == me.visibility }
    }
}
